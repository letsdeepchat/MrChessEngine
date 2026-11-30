package com.mrchess.app.ui

import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.core.learn.ClassicBasics
import com.mrchess.core.learn.Lesson
import com.mrchess.core.learn.OpeningDrill
import com.mrchess.core.learn.OpeningLine
import com.mrchess.core.learn.PracticePosition
import com.mrchess.core.review.OpeningBook
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The three sections of the Learn tab. */
enum class LearnSection(val title: String, val blurb: String) {
    BASICS("Classic Basics", "How every piece moves, special moves, check and checkmate."),
    PRACTICE("Practice", "Classic endings and conversions to play out against the bot."),
    OPENINGS("Opening Practice", "Learn popular main lines move by move, as White or Black."),
}

/** A Classic Basics lesson in progress. */
data class LessonRun(
    val lesson: Lesson,
    val task: Int = 0,
    val position: Position = Position.fromFen(lesson.tasks[0].fen),
    val lastMove: Move? = null,
    val done: Boolean = false,
) {
    val current get() = lesson.tasks[task]
    val last: Boolean get() = task == lesson.tasks.lastIndex
}

data class LearnUiState(
    val section: LearnSection? = null,
    val lesson: LessonRun? = null,
    val drill: OpeningDrill? = null,
    /** Opening of the drill position, from the book (changes as the line goes deeper). */
    val drillOpening: OpeningBook.Opening? = null,
    /** The practice position being played against the bot in [LearnController.practice]. */
    val practice: PracticePosition? = null,
    val selected: Int? = null,
    val targets: Set<Int> = emptySet(),
    val hintSquare: Int? = null,
    val message: String? = null,
    val good: Boolean? = null,
    val completedLessons: Set<String> = emptySet(),
    val completedLines: Set<String> = emptySet(),
) {
    /** A board is on screen (the screen stays on). */
    val boardOpen: Boolean get() = lesson != null || drill != null || practice != null
}

/**
 * The Learn tab. Lessons and opening drills are checked move by move without the engine; Practice
 * positions are played against the bot in their own board session ([practice], no think time).
 */
class LearnController(
    private val scope: CoroutineScope,
    private val sounds: BoardSoundManager,
    val practice: WorkspaceController,
    private val onChanged: () -> Unit,
) {
    private val _state = MutableStateFlow(LearnUiState())
    val state: StateFlow<LearnUiState> = _state
    private val s get() = _state.value
    private var job: Job? = null

    fun open(section: LearnSection) = _state.update { it.copy(section = section) }

    /** Back: from a board to its list, from a list to the Learn home. */
    fun back() {
        job?.cancel()
        val st = s
        _state.update {
            if (st.boardOpen) it.copy(lesson = null, drill = null, practice = null, selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
            else it.copy(section = null)
        }
        onChanged()
    }

    // ------------------------------------------------------------------ Classic Basics

    fun startLesson(l: Lesson) = _state.update {
        it.copy(lesson = LessonRun(l), selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
    }

    fun nextTask() {
        val run = s.lesson ?: return
        if (run.last) {
            _state.update { it.copy(lesson = null, message = null, good = null, completedLessons = it.completedLessons + run.lesson.id) }
            return
        }
        val i = run.task + 1
        _state.update {
            it.copy(lesson = run.copy(task = i, position = Position.fromFen(run.lesson.tasks[i].fen), lastMove = null, done = false),
                selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
        }
    }

    fun retryTask() {
        val run = s.lesson ?: return
        _state.update {
            it.copy(lesson = run.copy(position = Position.fromFen(run.current.fen), lastMove = null, done = false),
                selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
        }
    }

    // ------------------------------------------------------------------ Opening Practice

    fun startDrill(line: OpeningLine, side: Side) {
        job?.cancel()
        _state.update {
            it.copy(drill = OpeningDrill(line, side), drillOpening = null, selected = null, targets = emptySet(), hintSquare = null,
                message = "Play the ${line.name} as ${side.label}.", good = null)
        }
        scheduleDrillReply()
    }

    fun restartDrill() { s.drill?.let { startDrill(it.line, it.userSide) } }

    private fun scheduleDrillReply() {
        val d = s.drill ?: return
        if (d.finished || d.userTurn) return
        job = scope.launch {
            delay(600)
            val cur = s.drill ?: return@launch
            val m = cur.expected ?: return@launch
            val before = cur.position
            val next = cur.opponentMove()
            playSound(before, m)
            _state.update { it.copy(drill = next, drillOpening = OpeningBook.lookup(next.position) ?: it.drillOpening) }
            if (next.finished) complete(next)
        }
    }

    fun drillHint() {
        val d = s.drill ?: return
        if (!d.userTurn) return
        _state.update { it.copy(hintSquare = d.expected?.from, selected = null, targets = emptySet(), message = "Hint: move the highlighted piece.", good = null) }
    }

    private fun complete(d: OpeningDrill) {
        _state.update {
            it.copy(message = "Line complete" + (if (d.misses == 0) " without a mistake!" else " (${d.misses} wrong tries).") + " " + d.line.idea,
                good = true, completedLines = it.completedLines + d.line.id)
        }
    }

    // ------------------------------------------------------------------ Practice

    fun startPractice(p: PracticePosition) {
        val t = GameTimeline(Position.fromFen(p.fen).toFen(), tags = mapOf(
            "White" to if (p.side == Side.WHITE) "You" else "Bot", "Black" to if (p.side == Side.BLACK) "You" else "Bot",
        ))
        practice.newGame(p.side, PRACTICE_ELO)
        practice.load(t, p.title)
        _state.update { it.copy(practice = p) }
        onChanged()
    }

    fun restartPractice() { s.practice?.let(::startPractice) }

    // ------------------------------------------------------------------ board input (lessons and drills)

    private val boardPosition: Position? get() = s.lesson?.position ?: s.drill?.position
    private val canMove: Boolean get() = s.lesson?.let { !it.done } ?: s.drill?.userTurn ?: false

    fun onSquareTap(sq: Int) {
        val pos = boardPosition ?: return
        if (!canMove) return
        val sel = s.selected
        if (sel != null && sq in s.targets) {
            val piece = pos[sel]!!
            val lastRank = if (piece.side == Side.WHITE) 7 else 0
            val promo = if (piece.type == PieceType.PAWN && sq / 8 == lastRank) PieceType.QUEEN else null
            tryMove(Move(sel, sq, promo))
            return
        }
        val p = pos[sq]
        if (p != null && p.side == pos.sideToMove) {
            _state.update { it.copy(selected = sq, targets = pos.legalMoves().filter { m -> m.from == sq }.map { m -> m.to }.toSet()) }
        } else _state.update { it.copy(selected = null, targets = emptySet()) }
    }

    private fun tryMove(m: Move) {
        _state.update { it.copy(selected = null, targets = emptySet()) }
        s.lesson?.let { run ->
            val task = run.current
            if (task.goal.accepts(run.position, m)) {
                playSound(run.position, m)
                _state.update {
                    it.copy(lesson = run.copy(position = run.position.play(m), lastMove = m, done = true), hintSquare = null, message = task.success, good = true)
                }
            } else {
                sounds.play(BoardSoundManager.Sfx.CHECK)
                _state.update { it.copy(message = "Not quite. ${task.hint}", good = false) }
            }
            return
        }
        val d = s.drill ?: return
        val before = d.position
        val (next, outcome) = d.userMove(m)
        when (outcome) {
            OpeningDrill.Outcome.IGNORED -> Unit
            OpeningDrill.Outcome.WRONG -> {
                sounds.play(BoardSoundManager.Sfx.CHECK)
                val san = runCatching { before.toSan(m) }.getOrDefault(m.uci)
                val tip = if (next.misses >= 2) " Tap Hint to see which piece moves." else " Try again."
                _state.update { it.copy(drill = next, message = "$san is not the main line.$tip", good = false) }
            }
            OpeningDrill.Outcome.CORRECT, OpeningDrill.Outcome.COMPLETE -> {
                playSound(before, m)
                val san = runCatching { before.toSan(m) }.getOrDefault(m.uci)
                _state.update {
                    it.copy(drill = next, hintSquare = null, message = "$san — correct.", good = true,
                        drillOpening = OpeningBook.lookup(next.position) ?: it.drillOpening)
                }
                if (outcome == OpeningDrill.Outcome.COMPLETE) complete(next) else scheduleDrillReply()
            }
        }
    }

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

    companion object {
        /** Practice bot strength: firm enough that the technique has to be right. */
        const val PRACTICE_ELO = 2000
        val lessons get() = ClassicBasics.lessons
    }
}
