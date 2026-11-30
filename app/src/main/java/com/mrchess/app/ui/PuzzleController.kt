package com.mrchess.app.ui

import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.app.data.SettingsRepository
import com.mrchess.core.puzzle.Puzzle
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleRating
import com.mrchess.core.puzzle.PuzzleSession
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.puzzle.PuzzleTier
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Rating line shown above the puzzle board. */
data class PuzzleStats(val rating: Double, val played: Int, val solved: Int)

data class PuzzleUiState(
    val session: PuzzleSession? = null,
    val history: PuzzleHistory = PuzzleHistory(),
    val selected: Int? = null,
    val targets: Set<Int> = emptySet(),
    /** Square of the piece to move, after Hint. */
    val hintSquare: Int? = null,
    /** Whether this puzzle already changed the rating (only the first result counts). */
    val rated: Boolean = false,
    val ratingChange: Double? = null,
    val message: String? = null,
    val good: Boolean? = null,
    val loading: Boolean = true,
    /** Skill tier filter; null = "For you" (near the player's Elo across all tiers). */
    val tier: PuzzleTier? = null,
) {
    val stats: PuzzleStats get() = PuzzleStats(history.elo.toDouble(), history.attempts, history.solvedCount)
}

/**
 * Puzzles from the Lichess puzzle database (CC0), from Beginner (< 1000) to Grandmaster (2400+).
 * Each new puzzle is a random unsolved one near the player's puzzle Elo, inside the chosen skill
 * tier if any ([com.mrchess.core.puzzle.PuzzleSelector]);
 * missed puzzles come back after five others. The first attempt at each puzzle updates the Elo
 * (K = 32 for the first 10, then 16). History is saved synchronously, so a force-close never
 * replays the same puzzles. Fully offline; [onHistoryChanged] lets a signed-in account back it up.
 */
class PuzzleController(
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val sounds: BoardSoundManager,
    private val onHistoryChanged: (PuzzleHistory) -> Unit = {},
) {
    private val _state = MutableStateFlow(PuzzleUiState(tier = settings.puzzleTier.value))
    val state: StateFlow<PuzzleUiState> = _state
    private val s get() = _state.value
    private var job: Job? = null

    init {
        scope.launch {
            settings.migratePuzzles()
            _state.update { it.copy(history = settings.puzzleHistory.value) }
            withContext(Dispatchers.Default) { PuzzleSet.all }
            next()
            settings.puzzleHistory.collect { h -> _state.update { it.copy(history = h) } }
        }
    }

    fun next() {
        val h = settings.puzzleHistory.value
        val exclude = s.session?.puzzle?.id
        val p = PuzzleSet.next(h, exclude = exclude, tier = s.tier)
            ?: PuzzleSet.next(h, exclude = exclude)?.also { _state.update { st -> st.copy(tier = null) }; settings.setPuzzleTier(null) }
            ?: return
        start(p, rated = false)
    }

    /** A skill tier chip was tapped: remember it and move on to a random puzzle from that tier. */
    fun setTier(t: PuzzleTier?) {
        if (t == s.tier) return
        settings.setPuzzleTier(t)
        _state.update { it.copy(tier = t) }
        next()
    }

    /**
     * The Puzzles tab was opened: a finished or untouched puzzle is replaced by a fresh pick; a
     * puzzle the player is in the middle of stays.
     */
    fun onOpened() {
        val ses = s.session ?: return
        val inProgress = !ses.finished && ses.ply > 1
        if (!inProgress) next()
    }

    private fun start(p: Puzzle, rated: Boolean) {
        job?.cancel()
        val session = PuzzleSession(p, failed = rated)
        _state.update {
            it.copy(session = session, selected = null, targets = emptySet(), hintSquare = null, rated = rated,
                ratingChange = if (rated) it.ratingChange else null, message = null, good = null, loading = false)
        }
        job = scope.launch {
            delay(700)
            opponentReply()
        }
    }

    private fun opponentReply() {
        val cur = s.session ?: return
        val m = cur.expected ?: return
        val before = cur.position
        _state.update { it.copy(session = cur.opponentMove()) }
        playSound(before, m)
    }

    fun retry() { s.session?.let { start(it.puzzle, rated = true) } }

    fun onSquareTap(sq: Int) {
        val ses = s.session ?: return
        if (ses.state != PuzzleSession.State.YOUR_TURN) return
        val pos = ses.position
        val sel = s.selected
        if (sel != null && sq in s.targets) {
            val piece = pos[sel]!!
            val lastRank = if (piece.side == Side.WHITE) 7 else 0
            val want = ses.expected
            val promo = if (piece.type == PieceType.PAWN && sq / 8 == lastRank)
                (want?.takeIf { it.from == sel && it.to == sq }?.promotion ?: PieceType.QUEEN) else null
            tryMove(Move(sel, sq, promo))
            return
        }
        val p = pos[sq]
        if (p != null && p.side == pos.sideToMove) {
            _state.update { it.copy(selected = sq, targets = pos.legalMoves().filter { m -> m.from == sq }.map { m -> m.to }.toSet()) }
        } else _state.update { it.copy(selected = null, targets = emptySet()) }
    }

    private fun tryMove(m: Move) {
        val ses = s.session ?: return
        val before = ses.position
        val (next, outcome) = ses.userMove(m)
        _state.update { it.copy(selected = null, targets = emptySet()) }
        when (outcome) {
            PuzzleSession.Outcome.IGNORED -> Unit
            PuzzleSession.Outcome.CORRECT -> {
                playSound(before, m)
                _state.update { it.copy(session = next, hintSquare = null, message = "Correct, keep going…", good = true) }
                job = scope.launch { delay(500); opponentReply() }
            }
            PuzzleSession.Outcome.SOLVED -> {
                playSound(before, m)
                _state.update { it.copy(session = next, hintSquare = null) }
                val change = rate(solved = true)
                _state.update {
                    it.copy(good = true, message = if (change != null) "Solved! " + delta(change) else "Solved (no rating change after a hint, retry or miss).")
                }
            }
            PuzzleSession.Outcome.WRONG -> {
                sounds.play(BoardSoundManager.Sfx.CHECK)
                val san = runCatching { before.toSan(m) }.getOrDefault(m.uci)
                val change = rate(solved = false)
                _state.update {
                    it.copy(session = next, good = false, message = "$san isn't the solution." + (change?.let { c -> " " + delta(c) } ?: "") +
                        " Retry, see the solution, or go to the next puzzle.")
                }
            }
        }
    }

    /** Shows the piece to move. Using a hint means this puzzle no longer counts as solved. */
    fun hint() {
        val ses = s.session ?: return
        if (ses.state != PuzzleSession.State.YOUR_TURN) return
        val change = rate(solved = false)
        _state.update {
            it.copy(session = ses.markAssisted(), hintSquare = ses.expected?.from, selected = null, targets = emptySet(), good = null,
                message = "Hint: move the highlighted piece." + (change?.let { c -> " (Counts as a miss: ${delta(c)})" } ?: ""))
        }
    }

    /** Plays out the rest of the solution, one move at a time. */
    fun showSolution() {
        val ses = s.session ?: return
        if (ses.state == PuzzleSession.State.SETUP) return
        val change = rate(solved = false)
        job?.cancel()
        job = scope.launch {
            var cur = ses.copy(state = PuzzleSession.State.FAILED, failed = true)
            _state.update { it.copy(session = cur, hintSquare = null, selected = null, targets = emptySet(), good = false,
                message = "Solution" + (change?.let { c -> " (${delta(c)})" } ?: "") + ":") }
            val sans = mutableListOf<String>()
            while (cur.ply < cur.puzzle.moves.size) {
                delay(700)
                val before = cur.position
                val m = Move.fromUci(cur.puzzle.moves[cur.ply])
                sans += runCatching { before.toSan(m) }.getOrDefault(m.uci)
                cur = cur.copy(ply = cur.ply + 1)
                playSound(before, m)
                _state.update { it.copy(session = cur, message = "Solution" + (change?.let { c -> " (${delta(c)})" } ?: "") + ": " + sans.joinToString(" ")) }
            }
        }
    }

    fun resetRating() { settings.resetPuzzleHistory(); onHistoryChanged(settings.puzzleHistory.value) }

    private fun rate(solved: Boolean): Double? {
        val ses = s.session ?: return null
        if (s.rated) return null
        val before = settings.puzzleHistory.value
        val clean = solved && !ses.failed
        val after = before.record(ses.puzzle, clean)
        settings.savePuzzleHistory(after) // commit(): on disk before the next frame
        onHistoryChanged(after)
        val change = (after.elo - before.elo).toDouble()
        _state.update { it.copy(rated = true, ratingChange = change, history = after) }
        return change
    }

    private fun delta(c: Double) = (if (c >= 0) "+" else "−") + "%.0f".format(kotlin.math.abs(c)) + " Elo"

    private fun playSound(before: Position, m: Move) {
        val after = runCatching { before.play(m, validate = false) }.getOrNull() ?: return
        sounds.play(
            when {
                after.isCheckmate -> BoardSoundManager.Sfx.GAME_END
                after.inCheck() -> BoardSoundManager.Sfx.CHECK
                before.isCastle(m) -> BoardSoundManager.Sfx.CASTLE
                before.capturedPiece(m) != null -> BoardSoundManager.Sfx.CAPTURE
                else -> BoardSoundManager.Sfx.MOVE
            },
        )
    }
}
