package com.mrchess.core.engine

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.sync.Backoff
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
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
 * start (moves then come from the book or [BotFallback], and start-up is retried with backoff on
 * the next request) and `STOPPED` after [shutdown]. A delivered move is the "move applied" step:
 * the state returns to READY before [submit]'s callback runs.
 *
 * - A request never waits for the engine when it does not need it: the bot's book move (its very
 *   first move of a standard game) is played straight away, even while Stockfish is still
 *   starting. Before 1.14.3 every request, the book move included, was parked until start-up
 *   finished, and since Stockfish's start-up is deliberately non-cancellable the start-up timeout
 *   could not cut that wait short: on a cold start the first move hung for as long as Stockfish
 *   took to load (and then the whole game ran on fallback moves because ERROR was final).
 * - Waiting for start-up is bounded by [BotPacing.initTimeoutMs] with a *cancellable* await, so
 *   the bound holds even when the start-up itself cannot be interrupted. Past it the move comes
 *   from [BotFallback] and the engine keeps starting in the background.
 * - Every request gets a monotonic id. [cancel] (new game, restart, side flip, leaving the screen)
 *   invalidates all earlier ids and cancels the in-flight work, so a stale result is never
 *   delivered. A newer [submit] supersedes the older one the same way.
 * - Searches are bounded by [BotPacing.hardTimeoutMs]; a search that fails outright is retried
 *   once within that budget, then the bot plays a fast legal fallback, so the game never waits
 *   indefinitely. The bound holds even for a search that ignores cancellation.
 * - Only [cancel], [shutdown] or a newer [submit] may end a request without a move. The engine
 *   layer's own timeouts and a closed process also surface as [CancellationException]; those count
 *   as engine failures here (they used to end the request silently, with nobody asking again).
 */
class BotMoveController(
    private val scope: CoroutineScope,
    private val engine: BotEngine,
    private val pacing: BotPacing = BotPacing(),
    private val book: (Position, Int) -> Move? = BotOpenings::pick,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val random: Random = Random.Default,
    /** Where move generation, the book and the fallback run (the app keeps them off the main thread). */
    private val compute: CoroutineContext = EmptyCoroutineContext,
    /** Diagnostics (the app routes this to logcat). */
    private val log: (String) -> Unit = {},
) {
    private val lock = Any()
    private val _state = MutableStateFlow(EngineState.IDLE)
    val state: StateFlow<EngineState> = _state

    private var nextId = 0L
    /** Only the result of this request id may be delivered. */
    private var latestId = 0L
    private var inflight: Job? = null
    private var initJob: Deferred<Boolean>? = null
    /** Failed or timed-out start-ups in a row, and the earliest time the next attempt may run. */
    private var initFailures = 0
    private var retryAt = 0L

    /** Start the engine ahead of the first move (e.g. when the Play Bot screen opens). Cheap if already running. */
    fun prewarm() { synchronized(lock) { ensureInitLocked() } }

    /**
     * Asks for the bot's move; [onResult] runs once with it unless a newer request or [cancel]
     * supersedes this one. Returns the request id.
     */
    fun submit(request: BotRequest, onResult: suspend (BotMove) -> Unit): Long = synchronized(lock) {
        val id = ++nextId
        latestId = id
        inflight?.cancel()
        if (_state.value == EngineState.STOPPED) _state.value = EngineState.IDLE
        ensureInitLocked()
        inflight = scope.launch { run(id, request, onResult) }
        id
    }

    /** Cancels the running request; earlier ids are never delivered. */
    fun cancel() = synchronized(lock) {
        latestId = ++nextId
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

    val busy: Boolean get() = synchronized(lock) { inflight?.isActive == true }

    /** Starts the engine unless it is ready, already starting, stopped, or a failed start is still backing off. */
    private fun ensureInitLocked() {
        when (_state.value) {
            EngineState.READY, EngineState.THINKING, EngineState.STOPPED -> return
            EngineState.INITIALIZING -> if (initJob?.isActive == true) return
            EngineState.ERROR -> if (now() < retryAt) return
            EngineState.IDLE -> Unit
        }
        _state.value = EngineState.INITIALIZING
        val started = now()
        log("engine init: attempt ${initFailures + 1}")
        lateinit var job: Deferred<Boolean>
        job = scope.async(start = CoroutineStart.LAZY) {
            val ok = try {
                engine.init(); true
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive() // really cancelled: stop here
                log("engine init failed: ${e::class.simpleName}: ${e.message}")
                false
            } catch (e: Exception) {
                log("engine init failed: ${e::class.simpleName}: ${e.message}")
                false
            }
            synchronized(lock) {
                if (initJob === job && _state.value != EngineState.STOPPED) {
                    if (ok) {
                        initFailures = 0
                        log("engine ready after ${now() - started} ms")
                        _state.value = EngineState.READY
                    } else {
                        markInitFailedLocked()
                    }
                }
            }
            ok
        }
        initJob = job
        job.start()
    }

    private fun markInitFailedLocked() {
        initJob = null
        retryAt = now() + Backoff.delayMs(initFailures, random, base = 1_000, cap = 30_000)
        initFailures++
        _state.value = EngineState.ERROR
        log("engine unavailable (failure $initFailures); next start-up attempt in ${retryAt - now()} ms")
    }

    /**
     * True once the engine is ready, waiting at most [budgetMs] for a start-up in progress. The
     * wait itself is cancellable, so it is bounded even if the start-up is not.
     */
    private suspend fun awaitEngine(budgetMs: Long): Boolean {
        val job = synchronized(lock) {
            ensureInitLocked()
            when (_state.value) {
                EngineState.READY, EngineState.THINKING -> return true
                EngineState.INITIALIZING -> initJob
                else -> null
            }
        } ?: return false
        val ok = try {
            withTimeoutOrNull(budgetMs) { job.await() } ?: false
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // this request was cancelled
            false // only the start-up was
        }
        if (!ok) synchronized(lock) {
            // Timed out: give up on this start-up (a non-cancellable one finishes on its own and the
            // next attempt picks up the running process) and back off before trying again.
            if (initJob === job && job.isActive) {
                log("engine init timed out after $budgetMs ms")
                job.cancel()
                markInitFailedLocked()
            }
        }
        return ok
    }

    private suspend fun run(id: Long, req: BotRequest, onResult: suspend (BotMove) -> Unit) {
        val pos = req.position
        val start = now()
        val legal = withContext(compute) { pos.legalMoves() }
        if (legal.isEmpty()) { finish(id); return }
        var source = BotMoveSource.BOOK
        // 1. Book: needs no engine, so it never waits for start-up.
        var move: Move? = withContext(compute) { runCatching { book(pos, req.ply) }.getOrNull() }?.takeIf { it in legal }
        // 2. Engine, if it is (or becomes, within the start-up budget) ready.
        if (move == null && awaitEngine(pacing.initTimeoutMs)) {
            source = BotMoveSource.ENGINE
            move = searchWithRetry(id, req, legal)
        }
        // 3. Instant legal fallback.
        if (move == null) {
            source = BotMoveSource.FALLBACK
            move = withContext(compute) { BotFallback.move(pos, random) } ?: run { finish(id); return }
            log("request $id: fallback move ${move.uci}")
        }
        val elapsed = now() - start
        val beat = pacing.minBeatMs(req.ply)
        if (elapsed < beat) delay(beat - elapsed)
        if (finish(id)) onResult(BotMove(id, req.sessionId, move, source, now() - start))
    }

    /** Engine move within the hard timeout; a failed search is retried once while time remains. */
    private suspend fun searchWithRetry(id: Long, req: BotRequest, legal: List<Move>): Move? {
        val deadline = now() + pacing.hardTimeoutMs(req.strength)
        for (attempt in 1..2) {
            val left = deadline - now()
            if (left <= 0) break
            synchronized(lock) { if (id == latestId && _state.value == EngineState.READY) _state.value = EngineState.THINKING }
            // The search runs beside this request, so the wait for it can always be cut short, even
            // while the engine call is stuck in a clean-up that ignores cancellation.
            val search = scope.async {
                try {
                    engine.bestMove(req.position, req.strength, pacing.searchTimeMs(req.strength, req.ply))
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    log("request $id: search attempt $attempt failed: ${e::class.simpleName}: ${e.message}")
                    null
                } catch (e: Exception) {
                    log("request $id: search attempt $attempt failed: ${e::class.simpleName}: ${e.message}")
                    null
                }
            }
            val m = try {
                withTimeoutOrNull(left) { search.await() }
            } finally {
                search.cancel() // timed out, or this request was superseded: stop the engine
            }
            if (m == null) log("request $id: search attempt $attempt gave no move")
            if (m != null && m in legal) return m
            if (m != null) log("request $id: engine returned illegal move ${m.uci}")
        }
        return null
    }

    /** Ends request [id]; true if it is still the newest one (its move may be delivered). */
    private fun finish(id: Long): Boolean = synchronized(lock) {
        val current = id == latestId
        if (current) {
            inflight = null
            if (_state.value == EngineState.THINKING) _state.value = EngineState.READY
        }
        current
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
