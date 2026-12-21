package com.mrchess.core.engine

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

/** Lifecycle of the bot's engine, as seen by one board session. */
enum class EngineState { IDLE, INITIALIZING, READY, THINKING, STOPPED, ERROR }

/** The engine operations the bot needs; the app binds them to Stockfish, tests to fakes. */
interface BotEngine {
    /** Starts the engine process and applies threads / hash. Idempotent. */
    suspend fun init()
    /** The engine's move at [strength], searching about [moveTimeMs]; null if it has none. */
    suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move?
}

/** One "bot, play a move here" request. [sessionId] identifies the game it belongs to. */
data class BotRequest(val sessionId: Long, val position: Position, val ply: Int, val strength: EngineStrength)

enum class BotMoveSource { BOOK, ENGINE, FALLBACK }

data class BotMove(val requestId: Long, val sessionId: Long, val move: Move, val source: BotMoveSource, val elapsedMs: Long)

/**
 * Bot pacing, kept apart from player clocks and from coaching timers: opening moves feel brisk
 * (instant book + a short natural beat), later moves use the strength's think time, and every
 * search is bounded by a hard timeout so a game can never freeze.
 */
data class BotPacing(
    /** Plies counted as "opening" for pacing. */
    val openingPlies: Int = 12,
    /** Engine think-time cap during the opening. */
    val openingSearchCapMs: Long = 500,
    /** Natural beat before an opening move appears (book moves are otherwise instant). */
    val openingBeatMs: Long = 400,
    /** Natural beat later in the game (searches usually take longer than this anyway). */
    val laterBeatMs: Long = 250,
    val minHardTimeoutMs: Long = 4_000,
    val maxHardTimeoutMs: Long = 8_000,
    /** How long engine start-up may take before the bot plays a fallback move instead. */
    val initTimeoutMs: Long = 6_000,
) {
    fun searchTimeMs(strength: EngineStrength, ply: Int): Long =
        if (ply < openingPlies) minOf(strength.moveTimeMs, openingSearchCapMs) else strength.moveTimeMs

    /** Strict safety limit for one search, scaled by difficulty (4–8 s). */
    fun hardTimeoutMs(strength: EngineStrength): Long =
        (strength.moveTimeMs * 4 + 2_000).coerceIn(minHardTimeoutMs, maxHardTimeoutMs)

    fun minBeatMs(ply: Int): Long = if (ply < openingPlies) openingBeatMs else laterBeatMs
}

/**
 * Plays the bot's moves for one board session.
 *
 * State machine: `IDLE → INITIALIZING → READY ⇄ THINKING`, with `ERROR` when the engine cannot
 * start (moves then come from the book or [BotFallback]) and `STOPPED` after [shutdown].
 *
 * - A request made while the engine is still initialising is kept as a single coalesced pending
 *   request (a newer one replaces it) and fires as soon as the engine is READY.
 * - Every request gets a monotonic id. [cancel] (new game, restart, side flip, leaving the screen)
 *   invalidates all earlier ids and cancels the in-flight search, so a stale result is never
 *   delivered.
 * - Searches are bounded by [BotPacing.hardTimeoutMs]; on timeout or engine fault the bot plays a
 *   book move (opening) or a fast legal fallback, so the game never waits indefinitely.
 */
class BotMoveController(
    private val scope: CoroutineScope,
    private val engine: BotEngine,
    private val pacing: BotPacing = BotPacing(),
    private val book: (Position, Int) -> Move? = BotOpenings::pick,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val random: Random = Random.Default,
) {
    private class Pending(val id: Long, val request: BotRequest, val onResult: suspend (BotMove) -> Unit)

    private val lock = Any()
    private val _state = MutableStateFlow(EngineState.IDLE)
    val state: StateFlow<EngineState> = _state

    private var nextId = 0L
    /** Only the result of this request id may be delivered. */
    private var latestId = 0L
    private var pending: Pending? = null
    private var inflight: Job? = null
    private var initJob: Job? = null

    /** Start the engine ahead of the first move (e.g. when the Play Bot screen opens). Cheap if already running. */
    fun prewarm() = synchronized(lock) {
        if (_state.value == EngineState.IDLE || _state.value == EngineState.STOPPED) startInitLocked()
    }

    /**
     * Asks for the bot's move; [onResult] runs once with it unless a newer request or [cancel]
     * supersedes this one. Returns the request id.
     */
    fun submit(request: BotRequest, onResult: suspend (BotMove) -> Unit): Long = synchronized(lock) {
        val id = ++nextId
        latestId = id
        inflight?.cancel()
        inflight = null
        pending = Pending(id, request, onResult)
        when (_state.value) {
            EngineState.IDLE, EngineState.STOPPED -> startInitLocked()
            EngineState.INITIALIZING -> Unit // coalesced: fires when READY
            EngineState.READY, EngineState.THINKING, EngineState.ERROR -> launchPendingLocked()
        }
        id
    }

    /** Drops the pending request and cancels the running search; earlier ids are never delivered. */
    fun cancel() = synchronized(lock) {
        latestId = ++nextId
        pending = null
        inflight?.cancel()
        inflight = null
        if (_state.value == EngineState.THINKING) _state.value = EngineState.READY
    }

    fun shutdown() = synchronized(lock) {
        cancel()
        initJob?.cancel()
        initJob = null
        _state.value = EngineState.STOPPED
    }

    val busy: Boolean get() = synchronized(lock) { pending != null || inflight?.isActive == true }

    private fun startInitLocked() {
        if (initJob?.isActive == true) return
        _state.value = EngineState.INITIALIZING
        initJob = scope.launch {
            val ok = try {
                withTimeoutOrNull(pacing.initTimeoutMs) { engine.init(); true } ?: false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            synchronized(lock) {
                if (_state.value == EngineState.STOPPED) return@launch
                _state.value = if (ok) EngineState.READY else EngineState.ERROR
                launchPendingLocked()
            }
        }
    }

    private fun launchPendingLocked() {
        val p = pending ?: return
        pending = null
        if (_state.value == EngineState.READY) _state.value = EngineState.THINKING
        inflight = scope.launch { run(p) }
    }

    private suspend fun run(p: Pending) {
        val req = p.request
        val pos = req.position
        val legal = pos.legalMoves()
        if (legal.isEmpty()) { finish(p.id); return }
        val start = now()
        var source = BotMoveSource.BOOK
        var move: Move? = runCatching { book(pos, req.ply) }.getOrNull()?.takeIf { it in legal }
        if (move == null && _state.value != EngineState.ERROR) {
            source = BotMoveSource.ENGINE
            move = try {
                withTimeoutOrNull(pacing.hardTimeoutMs(req.strength)) {
                    engine.bestMove(pos, req.strength, pacing.searchTimeMs(req.strength, req.ply))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }?.takeIf { it in legal }
        }
        if (move == null) {
            source = BotMoveSource.FALLBACK
            move = BotFallback.move(pos, random) ?: run { finish(p.id); return }
        }
        val elapsed = now() - start
        val beat = pacing.minBeatMs(req.ply)
        if (elapsed < beat) delay(beat - elapsed)
        val deliver = synchronized(lock) {
            val current = p.id == latestId
            if (current) {
                inflight = null
                if (_state.value == EngineState.THINKING) _state.value = EngineState.READY
            }
            current
        }
        if (deliver) p.onResult(BotMove(p.id, req.sessionId, move, source, now() - start))
    }

    private fun finish(id: Long) = synchronized(lock) {
        if (id == latestId) {
            inflight = null
            if (_state.value == EngineState.THINKING) _state.value = EngineState.READY
        }
    }
}

/** A few main-line first moves, so the bot's opening move is instant and natural at every level. */
object BotOpenings {
    private val replies: Map<String, List<String>> = mapOf(
        "" to listOf("e2e4", "d2d4", "c2c4", "g1f3"),
        "e2e4" to listOf("e7e5", "c7c5", "e7e6", "c7c6"),
        "d2d4" to listOf("d7d5", "g8f6"),
        "c2c4" to listOf("e7e5", "g8f6", "c7c5"),
        "g1f3" to listOf("d7d5", "g8f6"),
    )

    /** A book move for the bot's very first move of a game from the standard start, else null. */
    fun pick(position: Position, ply: Int, random: Random = Random.Default): Move? {
        if (ply > 1) return null
        val start = Position.start()
        val key = when {
            ply == 0 && position.repetitionKey == start.repetitionKey -> ""
            ply == 1 -> start.legalMoves().firstOrNull { start.play(it).repetitionKey == position.repetitionKey }?.uci
            else -> null
        } ?: return null
        val list = replies[key] ?: return null
        return Move.fromUci(list[random.nextInt(list.size)])
    }
}

/**
 * Instant legal move when the engine is unavailable or too slow: mate in one, else the best
 * capture (victim value minus a little attacker value), else a check, else a developing move.
 */
object BotFallback {
    private fun value(t: PieceType) = when (t) {
        PieceType.PAWN -> 1; PieceType.KNIGHT -> 3; PieceType.BISHOP -> 3
        PieceType.ROOK -> 5; PieceType.QUEEN -> 9; PieceType.KING -> 0
    }

    fun move(pos: Position, random: Random = Random.Default): Move? {
        val legal = pos.legalMoves()
        if (legal.isEmpty()) return null
        legal.firstOrNull { pos.play(it, validate = false).isCheckmate }?.let { return it }
        val us = pos.sideToMove
        fun score(m: Move): Double {
            val after = pos.play(m, validate = false)
            var s = 0.0
            pos.capturedPiece(m)?.let { s += value(it.type) * 10 - value(pos[m.from]!!.type) }
            // Do not leave the moved piece hanging to a pawn.
            val moved = after[m.to]
            if (moved != null && moved.type != PieceType.PAWN) {
                val pawnAttack = after.attackersOf(m.to, us.opposite).any { after[it]?.type == PieceType.PAWN }
                if (pawnAttack) s -= value(moved.type) * 8
            }
            if (after.inCheck()) s += 2
            if (m.promotion == PieceType.QUEEN) s += 80
            // Mild preference for central development in quiet positions.
            val toFile = m.to % 8
            val toRank = m.to / 8
            if (toFile in 2..5 && toRank in 2..5) s += 0.5
            if (pos[m.from]?.type == PieceType.KING && !pos.isCastle(m)) s -= 1
            return s + random.nextDouble() * 0.3
        }
        return legal.maxByOrNull(::score)
    }
}
