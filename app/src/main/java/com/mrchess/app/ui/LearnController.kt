package com.mrchess.app.ui

import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.app.data.ProgressStore
import com.mrchess.core.learn.Chapter
import com.mrchess.core.learn.CustomOpening
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnAccess
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.Lesson
import com.mrchess.core.learn.OpeningDrill
import com.mrchess.core.learn.OpeningLine
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.OpeningMoves
import com.mrchess.core.learn.PracticeJudge
import com.mrchess.core.learn.PracticeTarget
import com.mrchess.core.review.OpeningBook
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** The three tabs of the Learn screen, styled like Play's Play Bot | Two Player | Play Online. [id] is persisted. */
enum class LearnTab(val id: String, val label: String) {
    FUNDAMENTALS("fundamentals", "Fundamentals"), OPENINGS("openings", "Openings"), ENDGAMES("endgames", "Endgames");

    val track: LearnTrack? get() = when (this) { FUNDAMENTALS -> LearnTrack.FUNDAMENTALS; ENDGAMES -> LearnTrack.ENDGAMES; OPENINGS -> null }

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: FUNDAMENTALS }
}

/** A lesson with board tasks in progress. */
data class LessonRun(
    val chapter: Chapter,
    val lesson: Lesson,
    val task: Int = 0,
    val position: Position = Position.fromFen(lesson.tasks[0].fen),
    val lastMove: Move? = null,
    val done: Boolean = false,
    /** Exercises answered with Show Solution and not yet solved by the player: the lesson isn't complete with them. */
    val shown: Set<Int> = emptySet(),
) {
    val current get() = lesson.tasks[task]
    val last: Boolean get() = task == lesson.tasks.lastIndex
    val key: String get() = chapter.key(lesson)
    val number: Int get() = chapter.lessons.indexOf(lesson) + 1
}

/** The "+ Add Opening" editor: moves entered on a mini-board or pasted as SAN / PGN. */
data class OpeningEditor(
    val id: String? = null,
    val side: Side = Side.WHITE,
    val name: String = "",
    val variation: String = "",
    val eco: String = "",
    val notes: String = "",
    val moves: List<String> = emptyList(),
    val pasted: String = "",
    val selected: Int? = null,
    val targets: Set<Int> = emptySet(),
    val error: String? = null,
) {
    val position: Position get() = moves.fold(Position.start()) { p, u -> p.play(Move.fromUci(u), validate = false) }
    val lastMove: Move? get() = moves.lastOrNull()?.let(Move::fromUci)
    val sanText: String get() = runCatching { OpeningMoves.toSan(moves).chunked(2).mapIndexed { i, m -> "${i + 1}. ${m.joinToString(" ")}" }.joinToString(" ") }.getOrDefault("")
    val opening: OpeningBook.Opening? get() = runCatching { OpeningBook.lookup(position) }.getOrNull()
}

data class LearnUiState(
    val tab: LearnTab = LearnTab.FUNDAMENTALS,
    /** Openings tab: White or Black repertoire. */
    val openingSide: Side = Side.WHITE,
    val lesson: LessonRun? = null,
    val drill: OpeningDrill? = null,
    /** Opening of the drill position, from the book (changes as the line goes deeper). */
    val drillOpening: OpeningBook.Opening? = null,
    /** The practice lesson being played against the bot in [LearnController.practice]. */
    val practiceLesson: Pair<Chapter, Lesson>? = null,
    val practiceDone: Boolean = false,
    val editor: OpeningEditor? = null,
    val selected: Int? = null,
    val targets: Set<Int> = emptySet(),
    val hintSquare: Int? = null,
    val message: String? = null,
    val good: Boolean? = null,
    val progress: LearnProgress = LearnProgress(),
    /** All sections are open: a paid plan, or the test code. */
    val unlocked: Boolean = false,
    /** Those sections were opened with the test code. */
    val byCode: Boolean = false,
    /** The locked section the player tapped: the unlock sheet is open. */
    val unlock: String? = null,
    val codeError: Boolean = false,
) {
    fun isOpen(c: Chapter) = unlocked || LearnAccess.isFree(c)
    fun isOpen(l: OpeningLine, side: Side) = unlocked || LearnAccess.isFree(l, side)

    val practice get() = practiceLesson?.second?.practice
    /** A board is on screen (the screen stays on). */
    val boardOpen: Boolean get() = lesson != null || drill != null || practiceLesson != null || editor != null
}

/**
 * The Learn tab: Fundamentals and Endgames chapter journeys, and the White / Black opening
 * repertoires with the player's own openings. Lessons and drills are checked move by move without
 * the engine; practice lessons are played against the bot in [practice] (no move timer). Every
 * completion, the last lesson of each journey, line mastery and custom openings are saved in the
 * per-account [ProgressStore] (and synced to the cloud by ProgressSync).
 */
class LearnController(
    private val scope: CoroutineScope,
    private val sounds: BoardSoundManager,
    private val store: ProgressStore,
    val practice: WorkspaceController,
    initialTab: LearnTab,
    private val onTabChanged: (LearnTab) -> Unit,
    private val onChanged: () -> Unit,
    /** A plan that includes all of Learn. */
    premium: Flow<Boolean>,
    unlockedByCode: Flow<Boolean>,
    private val setUnlockedByCode: (Boolean) -> Unit,
) {
    private val _state = MutableStateFlow(LearnUiState(tab = initialTab, progress = store.learn.value))
    val state: StateFlow<LearnUiState> = _state
    private val s get() = _state.value
    private var job: Job? = null
    private fun now() = System.currentTimeMillis()

    init {
        scope.launch { store.learn.collect { p -> _state.update { it.copy(progress = p) } } }
        scope.launch { combine(premium, unlockedByCode) { p, c -> p to c }.collect { (p, c) -> _state.update { it.copy(unlocked = p || c, byCode = c) } } }
        // Practice lessons complete when their goal is reached on the board.
        scope.launch {
            practice.state.map { it.timeline }.distinctUntilChanged().collect { t ->
                val (chapter, lesson) = s.practiceLesson ?: return@collect
                val p = lesson.practice ?: return@collect
                if (s.practiceDone) return@collect
                when (PracticeJudge.judge(p, t)) {
                    PracticeJudge.Verdict.ACHIEVED -> {
                        store.updateLearn { it.complete(chapter.key(lesson), now()) }
                        _state.update {
                            it.copy(practiceDone = true, good = true, message = if (p.target == PracticeTarget.WIN) "Goal reached: ${p.goal} Lesson complete!" else "Held! Lesson complete.")
                        }
                    }
                    PracticeJudge.Verdict.FAILED -> _state.update { it.copy(good = false, message = "Not this time. Tap Restart and try again. Tip: ${p.tip}") }
                    PracticeJudge.Verdict.PLAYING -> Unit
                }
            }
        }
    }

    fun setTab(t: LearnTab) {
        if (t == s.tab) return
        _state.update { it.copy(tab = t) }
        onTabChanged(t)
    }

    fun setOpeningSide(side: Side) = _state.update { it.copy(openingSide = side) }

    fun clearMessage() = _state.update { it.copy(message = null, good = null) }

    /** Back: from a board to its journey. */
    fun back() {
        job?.cancel()
        val st = s
        _state.update {
            if (st.boardOpen) it.copy(lesson = null, drill = null, practiceLesson = null, practiceDone = false, editor = null, selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
            else it
        }
        onChanged()
    }

    /** "Continue" on a journey: the exact next unfinished lesson. */
    fun continueTrack(track: LearnTrack) {
        val (c, l) = s.progress.nextLesson(track, s::isOpen) ?: return
        openLesson(c, l)
    }

    /** Opens the unlock sheet for a section that needs Premium. */
    fun askToUnlock(section: String) = _state.update { it.copy(unlock = section, codeError = false) }
    fun closeUnlock() = _state.update { it.copy(unlock = null, codeError = false) }

    /** The code typed into the unlock sheet; a wrong one only shows the error. */
    fun submitCode(input: String) {
        if (!LearnAccess.codeMatches(input)) { _state.update { it.copy(codeError = true) }; return }
        setUnlockedByCode(true)
        _state.update { it.copy(unlock = null, codeError = false, unlocked = true, byCode = true, message = "All Learn sections are open on this phone.", good = true) }
    }
    /** Testing: closes again what the code opened. */
    fun lockAgain() = setUnlockedByCode(false)

    fun resetProgress() {
        store.updateLearn { it.reset(now()) }
        _state.update { it.copy(message = "Learn progress is back to the start. Your own openings are kept.", good = null) }
    }

    fun openLesson(c: Chapter, l: Lesson) {
        if (!s.isOpen(c)) { askToUnlock(c.title); return }
        store.updateLearn { it.touch(c.track, c.key(l), now()) }
        if (l.practice != null) startPractice(c, l)
        else _state.update {
            it.copy(lesson = LessonRun(c, l), selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
        }
    }

    // ------------------------------------------------------------------ lessons with tasks

    fun nextTask() {
        val run = s.lesson ?: return
        if (run.last && run.shown.isNotEmpty()) {
            val i = run.shown.min()
            _state.update {
                it.copy(lesson = run.copy(task = i, position = Position.fromFen(run.lesson.tasks[i].fen), lastMove = null, done = false),
                    selected = null, targets = emptySet(), hintSquare = null, message = "Now solve it without the solution to complete the lesson.", good = null)
            }
            return
        }
        if (run.last) {
            store.updateLearn { it.complete(run.key, now()) }
            // Straight on to the next lesson of the chapter, or back to the journey when it is finished.
            val next = run.chapter.lessons.getOrNull(run.number)
            if (next != null && next.practice == null) {
                openLesson(run.chapter, next)
                _state.update { it.copy(message = "✓ ${run.lesson.title} complete. Next: ${next.title}.", good = true) }
            } else {
                _state.update { it.copy(lesson = null, message = "✓ ${run.lesson.title} complete!", good = true) }
            }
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

    fun lessonHint() {
        val run = s.lesson ?: return
        _state.update { it.copy(message = "Hint: ${run.current.hint}", good = null) }
    }

    /** Plays an accepted move of the exercise and explains it. */
    fun lessonSolution() {
        val run = s.lesson ?: return
        if (run.done) return
        val m = run.position.legalMoves().firstOrNull { run.current.goal.accepts(run.position, it) } ?: return
        val san = run.position.toSan(m)
        playSound(run.position, m)
        _state.update {
            it.copy(lesson = run.copy(position = run.position.play(m), lastMove = m, done = true, shown = run.shown + run.task), selected = null, targets = emptySet(),
                hintSquare = null, message = "Solution: $san. ${run.current.success}", good = null)
        }
    }

    val hasPreviousTask: Boolean get() = s.lesson?.let { it.task > 0 || previousLesson(it) != null } == true

    private fun previousLesson(run: LessonRun): Lesson? =
        run.chapter.lessons.take(run.number - 1).lastOrNull { it.practice == null }

    /** The exercise before this one; from a lesson's first exercise, the lesson before it in the section. */
    fun previousTask() {
        val run = s.lesson ?: return
        val to = if (run.task > 0) run.copy(task = run.task - 1) else LessonRun(run.chapter, previousLesson(run) ?: return)
        _state.update {
            it.copy(lesson = to.copy(position = Position.fromFen(to.current.fen), lastMove = null, done = false),
                selected = null, targets = emptySet(), hintSquare = null, message = null, good = null)
        }
    }

    // ------------------------------------------------------------------ practice lessons

    private fun startPractice(c: Chapter, l: Lesson) {
        val p = l.practice ?: return
        val t = GameTimeline(Position.fromFen(p.fen).toFen(), tags = mapOf(
            "White" to if (p.side == Side.WHITE) "You" else "Bot", "Black" to if (p.side == Side.BLACK) "You" else "Bot",
        ))
        practice.newGame(p.side, PRACTICE_ELO)
        practice.load(t, p.title)
        _state.update { it.copy(practiceLesson = c to l, practiceDone = false, message = p.goal + " " + p.tip, good = null) }
        onChanged()
    }

    fun restartPractice() { s.practiceLesson?.let { (c, l) -> startPractice(c, l) } }

    // ------------------------------------------------------------------ opening drills

    fun startDrill(line: OpeningLine, side: Side = line.side) {
        if (!s.isOpen(line, side)) { askToUnlock(line.family); return }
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

    /** Plays the main-line move for the player; the run then no longer counts as a clean one. */
    fun drillSolution() {
        val d = s.drill ?: return
        if (!d.userTurn) return
        val m = d.expected ?: return
        val before = d.position
        val (next, outcome) = d.copy(misses = d.misses + 1).userMove(m)
        playSound(before, m)
        _state.update {
            it.copy(drill = next, selected = null, targets = emptySet(), hintSquare = null, message = "Main line: ${before.toSan(m)}.", good = null,
                drillOpening = OpeningBook.lookup(next.position) ?: it.drillOpening)
        }
        if (outcome == OpeningDrill.Outcome.COMPLETE) complete(next) else scheduleDrillReply()
    }

    /** Back to the player's previous move of the line. */
    fun drillPrevious() {
        val to = s.drill?.previousTurn() ?: return
        job?.cancel()
        _state.update {
            it.copy(drill = to, drillOpening = to.line.moves.take(to.ply).fold(GameTimeline()) { t, u -> t.play(Move.fromUci(u)) }.let { t -> OpeningTracker.at(t) }, selected = null, targets = emptySet(), hintSquare = null,
                message = "Your move as ${to.userSide.label}.", good = null)
        }
    }

    /** The line after this one in the same repertoire (built-in lines, else the player's own). */
    val nextLine: OpeningLine? get() {
        val d = s.drill ?: return null
        val all = if (d.line.id.startsWith("custom:")) s.progress.customFor(d.userSide).map { it.toLine() } else OpeningCatalog.forSide(d.userSide)
        return all.getOrNull(all.indexOfFirst { it.id == d.line.id } + 1)
    }

    fun drillNextLine() { val d = s.drill ?: return; nextLine?.let { startDrill(it, d.userSide) } }

    private fun complete(d: OpeningDrill) {
        store.updateLearn { it.lineCompleted(d.line.id, d.userSide, d.misses, now()) }
        _state.update {
            it.copy(message = "Line complete" + (if (d.misses == 0) " without a mistake!" else " (${d.misses} wrong tries).") + " " + d.line.idea, good = true)
        }
    }

    // ------------------------------------------------------------------ custom openings

    fun newOpening(side: Side) = _state.update { it.copy(editor = OpeningEditor(side = side), message = null, good = null) }

    fun editOpening(o: CustomOpening) = _state.update {
        it.copy(editor = OpeningEditor(o.id, o.side, o.name, o.variation, o.eco, o.notes, o.moves, pasted = OpeningMoves.toSan(o.moves).joinToString(" ")))
    }

    fun updateEditor(f: (OpeningEditor) -> OpeningEditor) = _state.update { st -> st.editor?.let { st.copy(editor = f(it).copy(error = null)) } ?: st }

    /** Replaces the moves with the pasted SAN / PGN text, after checking every move is legal. */
    fun applyPasted() {
        val e = s.editor ?: return
        OpeningMoves.parse(e.pasted)
            .onSuccess { mv -> updateEditor { it.copy(moves = mv, selected = null, targets = emptySet()) } }
            .onFailure { ex -> _state.update { st -> st.copy(editor = e.copy(error = ex.message)) } }
    }

    fun editorUndo() = updateEditor { it.copy(moves = it.moves.dropLast(1), selected = null, targets = emptySet()) }
    fun editorClear() = updateEditor { it.copy(moves = emptyList(), selected = null, targets = emptySet()) }

    fun editorTap(sq: Int) {
        val e = s.editor ?: return
        val pos = e.position
        val sel = e.selected
        if (sel != null && sq in e.targets) {
            val piece = pos[sel]!!
            val lastRank = if (piece.side == Side.WHITE) 7 else 0
            val promo = if (piece.type == PieceType.PAWN && sq / 8 == lastRank) PieceType.QUEEN else null
            val m = Move(sel, sq, promo)
            if (pos.isLegal(m)) {
                playSound(pos, m)
                updateEditor { it.copy(moves = it.moves + m.uci, selected = null, targets = emptySet(), pasted = "") }
            }
            return
        }
        val p = pos[sq]
        updateEditor {
            if (p != null && p.side == pos.sideToMove) it.copy(selected = sq, targets = pos.legalMoves().filter { m -> m.from == sq }.map { m -> m.to }.toSet())
            else it.copy(selected = null, targets = emptySet())
        }
    }

    /** Saves the editor's opening; returns false (and shows why) when something is missing. */
    fun saveOpening(): Boolean {
        val e = s.editor ?: return false
        val error = when {
            e.name.isBlank() -> "Give the opening a name."
            e.moves.isEmpty() -> "Add at least one move: play it on the board or paste the moves."
            e.moves.size < 2 && e.side == Side.BLACK -> "A Black opening needs White's first move and your reply."
            else -> null
        }
        if (error != null) { _state.update { it.copy(editor = e.copy(error = error)) }; return false }
        val o = CustomOpening(
            id = e.id ?: UUID.randomUUID().toString(), side = e.side, name = e.name.trim(), variation = e.variation.trim(),
            eco = e.eco.trim().uppercase(), notes = e.notes.trim(), moves = e.moves,
        )
        store.updateLearn { it.saveCustom(o, now()) }
        _state.update { it.copy(editor = null, openingSide = o.side, message = "Saved “${o.title}” to My Openings.", good = true) }
        return true
    }

    fun deleteOpening(id: String) {
        store.updateLearn { it.deleteCustom(id, now()) }
        _state.update { it.copy(message = "Opening deleted.", good = null) }
    }

    fun closeEditor() = _state.update { it.copy(editor = null) }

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
                    it.copy(lesson = run.copy(position = run.position.play(m), lastMove = m, done = true, shown = run.shown - run.task), hintSquare = null, message = task.success, good = true)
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
        val chapters get() = Curriculum.all
    }
}
