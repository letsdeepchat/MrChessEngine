package com.mrchess.app.ui

import android.content.Context
import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.app.data.Connectivity
import com.mrchess.app.data.SettingsRepository
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import com.mrchess.core.tv.LichessTv
import com.mrchess.core.tv.TvChannel
import com.mrchess.core.tv.TvEvent
import com.mrchess.core.tv.TvFrame
import com.mrchess.core.tv.TvGame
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
    private var listJob: Job? = null
    /** Player flipped the board: the bottom side no longer follows the feed's orientation. */
    private var userFlipped = false

    fun start() {
        if (streamJob?.isActive != true) connect()
        if (listJob?.isActive != true) startListRefresh()
    }

    fun stop() {
        streamJob?.cancel(); streamJob = null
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
        _state.update { it.copy(featured = false, gameId = g.id, white = g.white, black = g.black, frame = null, bottom = Side.WHITE, ended = null, error = null) }
        restartStream()
    }

    fun watchFeatured() {
        userFlipped = false
        _state.update { it.copy(featured = true, gameId = null, frame = null, ended = null, error = null) }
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
    private fun restartStream() { streamJob?.cancel(); connect() }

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
                    _state.update { it.copy(connecting = false, error = "Connection to Lichess lost, reconnecting…") }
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

    private fun onLine(line: String) {
        when (val ev = LichessTv.parseEvent(line, System.currentTimeMillis()) ?: return) {
            is TvEvent.Start -> _state.update {
                val bottom = if (it.featured && !userFlipped) ev.orientation else it.bottom
                it.copy(
                    gameId = ev.gameId.ifEmpty { it.gameId }, white = ev.white.orKeep(it.white), black = ev.black.orKeep(it.black),
                    frame = ev.frame ?: it.frame, bottom = bottom, connecting = false, ended = null, error = null,
                )
            }
            is TvEvent.Update -> {
                val before = s.frame?.position
                _state.update { it.copy(frame = ev.frame, connecting = false, error = null) }
                if (before != null) playSound(before, ev.frame.position)
            }
            is TvEvent.End -> _state.update {
                val who = when (ev.winner) { Side.WHITE -> "White wins"; Side.BLACK -> "Black wins"; null -> "Draw" }
                it.copy(ended = "$who (${ev.status})")
            }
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
                conn.setRequestProperty("User-Agent", "MrChessTrainer (Android)")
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
