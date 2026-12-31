package com.mrchess.app.ui

import android.content.Context
import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.app.data.Connectivity
import com.mrchess.app.data.SettingsRepository
import com.mrchess.app.data.EngineProvider
import com.mrchess.core.engine.Score
import com.mrchess.core.engine.SearchLimit
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import com.mrchess.core.tv.LichessTv
import com.mrchess.core.tv.TvChannel
import com.mrchess.core.tv.TvEvent
import com.mrchess.core.tv.TvFrame
import com.mrchess.core.tv.TvGame
import com.mrchess.core.tv.TvLine
import com.mrchess.core.tv.TvPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class TvUiState(
    val channel: TvChannel = TvChannel.BLITZ,
    /** Best ongoing games of [channel], highest rated first. */
    val games: List<TvGame> = emptyList(),
    val loadingGames: Boolean = false,
    /** True: following the channel's featured game (it switches to the next one by itself). */
    val featured: Boolean = true,
    val gameId: String? = null,
    val white: TvPlayer? = null,
    val black: TvPlayer? = null,
    val frame: TvFrame? = null,
    /** The game so far, "1. e4 e5" per entry; empty until the first moves are known. */
    val moves: List<String> = emptyList(),
    /** Evaluation of the position on the board, White's view; null while the first one is worked out. */
    val eval: Score? = null,
    /** Side at the bottom of the board. */
    val bottom: Side = Side.WHITE,
    val connecting: Boolean = false,
    /** Set when the watched game is over. */
    val ended: String? = null,
    val error: String? = null,
)

/**
 * Lichess TV spectator: the featured game and the best ongoing games of the Bullet, Blitz, Rapid
 * and Classical channels, streamed live from Lichess's public API (no account, no auth). Streams
 * run only while the TV tab is on screen ([start] / [stop]).
 */
class LiveTvController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val sounds: BoardSoundManager,
) {
    private val _state = MutableStateFlow(TvUiState(channel = TvChannel.byKey(settings.tvChannel) ?: TvChannel.BLITZ))
    val state: StateFlow<TvUiState> = _state
    private val s get() = _state.value
    private var streamJob: Job? = null
    /** Featured game: the moves before we tuned in, from its game stream. */
    private var historyJob: Job? = null
    private var showJob: Job? = null
    private var line: TvLine? = null
    private var listJob: Job? = null
    /** Player flipped the board: the bottom side no longer follows the feed's orientation. */
    private var userFlipped = false
    private var evalJob: Job? = null

    fun start() {
        if (streamJob?.isActive != true) connect()
        if (evalJob?.isActive != true) evalJob = scope.launch {
            // One position at a time: the next move cancels the search of the last one.
            _state.map { it.frame }.distinctUntilChanged { a, b -> a?.position === b?.position }.collectLatest(::evaluate)
        }
        if (listJob?.isActive != true) startListRefresh()
    }

    fun stop() {
        streamJob?.cancel(); streamJob = null
        historyJob?.cancel(); showJob?.cancel(); evalJob?.cancel()
        listJob?.cancel(); listJob = null
        _state.update { it.copy(connecting = false) }
    }

    fun selectChannel(c: TvChannel) {
        if (c == s.channel && s.featured) return
        settings.tvChannel = c.key
        userFlipped = false
        _state.update { TvUiState(channel = c, featured = true) }
        restart()
    }

    fun watch(g: TvGame) {
        if (g.id == s.gameId && !s.featured && s.ended == null) return
        userFlipped = false
        _state.update { it.copy(featured = false, gameId = g.id, white = g.white, black = g.black, frame = null, moves = emptyList(), eval = null, bottom = Side.WHITE, ended = null, error = null) }
        restartStream()
    }

    fun watchFeatured() {
        userFlipped = false
        _state.update { it.copy(featured = true, gameId = null, frame = null, moves = emptyList(), eval = null, ended = null, error = null) }
        restartStream()
    }

    fun flip() {
        userFlipped = true
        _state.update { it.copy(bottom = it.bottom.opposite) }
    }

    fun refreshGames() {
        listJob?.cancel()
        startListRefresh()
    }

    private fun restart() { restartStream(); refreshGames() }
    private fun restartStream() { streamJob?.cancel(); historyJob?.cancel(); showJob?.cancel(); line = null; connect() }

    // ------------------------------------------------------------------ streaming

    private fun connect() {
        val featured = s.featured
        val url = if (featured) LichessTv.feedUrl(s.channel) else LichessTv.gameStreamUrl(s.gameId ?: return)
        streamJob = scope.launch {
            var backoff = 2_000L
            while (isActive) {
                if (!Connectivity.isOnline(context)) {
                    _state.update { it.copy(connecting = false, error = "You're offline. Live TV needs the internet.") }
                    delay(5_000)
                    continue
                }
                _state.update { it.copy(connecting = it.frame == null, error = null) }
                val completed = try {
                    streamLines(url) { line -> onLine(line); backoff = 2_000L }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(connecting = false, error = "Connection lost, reconnecting…") }
                    false
                }
                if (completed && !featured) {
                    // A game stream ends when the game does.
                    _state.update { it.copy(connecting = false, ended = it.ended ?: "Game over") }
                    sounds.play(BoardSoundManager.Sfx.GAME_END)
                    return@launch
                }
                // Exponential backoff with ±25 % jitter, so many phones never reconnect in lock-step.
                delay(if (completed) 1_000 else backoff + kotlin.random.Random.nextLong(-backoff / 4, backoff / 4 + 1))
                backoff = (backoff * 2).coerceAtMost(30_000)
            }
        }
    }

    private fun onLine(text: String) {
        when (val ev = LichessTv.parseEvent(text, System.currentTimeMillis()) ?: return) {
            is TvEvent.Start -> {
                val new = ev.gameId.isNotEmpty() && ev.gameId != s.gameId
                _state.update {
                    val bottom = if (it.featured && !userFlipped) ev.orientation else it.bottom
                    it.copy(
                        gameId = ev.gameId.ifEmpty { it.gameId }, white = ev.white.orKeep(it.white), black = ev.black.orKeep(it.black),
                        frame = ev.frame ?: it.frame, bottom = bottom, connecting = false, ended = null, error = null,
                        moves = if (new) emptyList() else it.moves, eval = if (new) null else it.eval,
                    )
                }
                // A game stream starts over from move 1 each time it connects.
                if (!s.featured) line = null
                else if (new || line == null) { line = ev.frame?.let { TvLine(it.position) }; loadHistory(ev.gameId) }
            }
            is TvEvent.Update -> {
                val f = ev.frame
                line = if (s.featured) line?.live(f) ?: TvLine(f.position) else line?.history(f) ?: TvLine(f.position)
                show(f)
            }
            is TvEvent.End -> _state.update {
                val who = when (ev.winner) { Side.WHITE -> "White wins"; Side.BLACK -> "Black wins"; null -> "Draw" }
                it.copy(ended = "$who (${ev.status})")
            }
        }
    }

    /**
     * Puts [f] on the board. A game stream first sends the whole game in one burst: only its last position is
     * shown, with one sound at most.
     */
    private fun show(f: TvFrame) {
        showJob?.cancel()
        showJob = scope.launch {
            if (!s.featured) delay(BURST_MS)
            val before = s.frame?.position
            _state.update { it.copy(frame = f, moves = line?.pairs().orEmpty(), connecting = false, error = null) }
            if (before != null) playSound(before, f.position)
        }
    }

    /** The featured game's earlier moves. Without them the list simply starts where we tuned in. */
    private fun loadHistory(id: String) {
        historyJob?.cancel()
        if (id.isEmpty()) return
        historyJob = scope.launch {
            val live = mutableListOf<TvFrame>().apply { s.frame?.let(::add) }
            var past: TvLine? = null
            try {
                streamLines(LichessTv.gameStreamUrl(id)) { l ->
                    val f = (LichessTv.parseEvent(l, System.currentTimeMillis()) as? TvEvent.Update)?.frame ?: return@streamLines
                    // From the first position on, the full line takes the place of the one that began in the middle.
                    val full = past
                    if (full == null) { past = live.fold(TvLine(f.position)) { a, x -> a.live(x) }; line = past }
                    else line = (line ?: full).history(f)
                    showMoves()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
    }

    private var movesJob: Job? = null
    private fun showMoves() {
        movesJob?.cancel()
        movesJob = scope.launch { delay(BURST_MS); _state.update { it.copy(moves = line?.pairs().orEmpty()) } }
    }

    /**
     * The evaluation of [f]: the stream's own if it has one, else the phone's engine, first quickly and then
     * a little deeper while the players think. Cancelled by the next move ([collectLatest]).
     */
    private suspend fun evaluate(f: TvFrame?) {
        f ?: return
        f.eval?.let { e -> _state.update { it.copy(eval = e) }; return }
        // The move list knows castling rights that the feed leaves out.
        val pos = line?.last?.takeIf { TvLine.same(it, f.position) } ?: f.position
        delay(EVAL_DEBOUNCE_MS)
        for (ms in EVAL_STEPS_MS) {
            val score = try {
                withContext(Dispatchers.Default) {
                    when {
                        pos.isCheckmate -> Score(mate = if (pos.sideToMove == Side.WHITE) -1 else 1)
                        pos.legalMoves().isEmpty() -> Score(cp = 0)
                        else -> EngineProvider.coach(context).analyse(pos, SearchLimit.MoveTime(ms), multiPv = 1).lines.firstOrNull()?.score?.let { if (pos.sideToMove == Side.WHITE) it else it.negate() }
                    }
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                null // no engine: the bar keeps its last value
            } ?: return
            if (s.frame === f) _state.update { it.copy(eval = score) }
        }
    }

    /** A game-stream header has no "?" placeholder names; keep what the list already showed. */
    private fun TvPlayer.orKeep(old: TvPlayer?) = if (name == "Anonymous" && old != null) old else this

    private fun playSound(before: Position, after: Position) {
        if (before.toFen().substringBefore(' ') == after.toFen().substringBefore(' ')) return
        val pieces = { p: Position -> (0 until 64).count { p[it] != null } }
        sounds.play(
            when {
                after.isCheckmate -> BoardSoundManager.Sfx.GAME_END
                after.inCheck() -> BoardSoundManager.Sfx.CHECK
                pieces(after) < pieces(before) -> BoardSoundManager.Sfx.CAPTURE
                else -> BoardSoundManager.Sfx.MOVE
            },
        )
    }

    private companion object {
        const val BURST_MS = 80L
        const val EVAL_DEBOUNCE_MS = 150L
        val EVAL_STEPS_MS = listOf(350L, 1_500L)
    }

    private fun startListRefresh() {
        val channel = s.channel
        listJob = scope.launch {
            while (isActive) {
                if (Connectivity.isOnline(context)) {
                    _state.update { it.copy(loadingGames = it.games.isEmpty()) }
                    val games = runCatching {
                        val out = mutableListOf<TvGame>()
                        streamLines(LichessTv.gamesUrl(channel), accept = "application/x-ndjson") { l -> LichessTv.parseGameLine(l)?.let(out::add) }
                        out.sortedByDescending { it.topRating }
                    }
                    games.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                    _state.update { st ->
                        if (st.channel != channel) st
                        else st.copy(games = games.getOrNull() ?: st.games, loadingGames = false)
                    }
                }
                delay(45_000)
            }
        }
    }

    /**
     * Reads an ndjson response line by line on the IO dispatcher. Cancelling the coroutine
     * disconnects the socket, which ends the blocking read at once.
     */
    private suspend fun streamLines(url: String, accept: String = "application/x-ndjson", onLine: (String) -> Unit) = coroutineScope {
        val conn = URL(url).openConnection() as HttpURLConnection
        val closer = launch(Dispatchers.IO) {
            try { awaitCancellation() } finally { conn.disconnect() }
        }
        try {
            withContext(Dispatchers.IO) {
                conn.connectTimeout = 15_000
                // Lichess streams send a blank keep-alive line every few seconds.
                conn.readTimeout = 90_000
                conn.setRequestProperty("Accept", accept)
                conn.setRequestProperty("User-Agent", "MrChess (Android)")
                val code = conn.responseCode
                if (code == 429) { delay(60_000); throw IOException("Rate limited by Lichess") }
                if (code !in 200..299) throw IOException("HTTP $code")
                conn.inputStream.bufferedReader().use { r ->
                    while (true) {
                        ensureActive()
                        val line = r.readLine() ?: break
                        if (line.isNotBlank()) withContext(Dispatchers.Main.immediate) { onLine(line) }
                    }
                }
            }
        } finally {
            closer.cancel()
        }
    }
}
