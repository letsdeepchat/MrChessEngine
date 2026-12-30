package com.mrchess.app.ui

import android.content.Context
import androidx.compose.runtime.Immutable
import com.mrchess.app.audio.BoardSoundManager
import com.mrchess.app.data.EngineProvider
import com.mrchess.app.data.ReviewRepository
import com.mrchess.app.premium.ReviewQuota
import com.mrchess.core.TimelineAnnotator
import com.mrchess.core.engine.BotMoveController
import com.mrchess.core.engine.BotRequest
import com.mrchess.core.engine.EngineState
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.engine.SearchLimit
import com.mrchess.core.explain.Explanation
import com.mrchess.core.learn.MoveDeadlines
import com.mrchess.core.learn.ThinkTime
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.review.GameSummary
import com.mrchess.core.review.OpeningBook
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.GameResult
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SessionMode { PLAY_AI, TWO_PLAYER, IMPORT_ANALYSIS, POST_GAME_REVIEW }

/**
 * Move countdown for the side to move: [total] seconds for their [moveNumber]-th move, [left] of
 * them remaining. The mover's pieces are locked until it reaches 0 ([WorkspaceController.moveLocked]);
 * then "Time's up" shows, an alert sound plays and the pieces are free. It never plays or forfeits
 * a move. Moves 1–5 of each side are the opening phase ([book]): shown, but nothing counts down or locks.
 */
@Immutable
data class ThinkClock(val moveNumber: Int, val total: Int, val left: Int, val book: Boolean = false) {
    /** The last seconds of the move (or time is up): the badge turns red. */
    val urgent: Boolean get() = !book && left <= minOf(3, total / 2)
    val timeUp: Boolean get() = !book && left <= 0
}

/** How the 2 Player board faces the players. The board grid only turns in [SOLO_FLIP]. */
enum class TwoPlayerView(val label: String, val short: String, val detail: String) {
    /** Players sit opposite each other: Player 1's ranks stay at the bottom; every piece turns 180° on Player 2's turn. */
    OPPOSITE("Opposite Players (Piece Flip)", "Opposite", "All pieces turn to the player to move"),
    /** Players sit opposite each other: Player 1's pieces always upright, Player 2's always upside down. */
    TABLETOP_SPLIT("Tabletop Split", "Tabletop", "Each player's pieces face that player"),
    /** One player handing the phone over: the whole board turns 180° to the side to move. */
    SOLO_FLIP("Solo Pass & Play (Board Flip)", "Board flip", "The whole board turns after every move"),
}

/**
 * Everything one board screen shows. Immutable: every change is a new instance, and the heavy
 * parts (timeline, position) are shared between instances, so Compose can skip whatever did not
 * change.
 */
@Immutable
data class WorkspaceState(
    val mode: SessionMode,
    val timeline: GameTimeline = GameTimeline(),
    val userSide: Side = Side.WHITE,
    val elo: Int = 1500,
    val flipped: Boolean = false,
    /** Two Player only: how the board faces the two players. */
    val twoPlayerView: TwoPlayerView = TwoPlayerView.OPPOSITE,
    /** 2 Player: the colour of Player 1, who sits at the bottom edge. */
    val player1Side: Side = Side.WHITE,
    /** Free moves for both sides without engine replies (always on for import/review). */
    val analysisMode: Boolean = mode == SessionMode.IMPORT_ANALYSIS || mode == SessionMode.POST_GAME_REVIEW,
    val liveCoach: Boolean = false,
    val selected: Int? = null,
    val targets: Set<Int> = emptySet(),
    val pendingPromotion: Pair<Int, Int>? = null,
    val engineThinking: Boolean = false,
    val hint: Explanation? = null,
    val hintFen: String? = null,
    val hintLoading: Boolean = false,
    /** Whether the floating coach card is shown (dismissing it keeps Live coach running). */
    val cardOpen: Boolean = false,
    /** Index of a played move being inspected from the summary (board shows the position before it). */
    val insightIndex: Int? = null,
    /** Quality the player declared for the move they are about to make (pre-move prediction). */
    val prediction: MoveQuality? = null,
    val showSummary: Boolean = false,
    val annotating: Boolean = false,
    /** Today's reviews are used up: the game goes on, but accuracy, badges, hints, Summary and Review stay closed. */
    val insightsLocked: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    val title: String = "",
) {
    // Position, result and summary are cached on the timeline instance, so reading them on every
    // recomposition is free once computed.
    val position: Position get() = timeline.position
    /** FEN of the current position, exactly as stored (no re-serialisation). */
    val fen: String get() = timeline.fenAt(timeline.currentPly)
    /** Turn the board 180° after every move so the side to move is at the bottom. */
    val autoFlip: Boolean get() = mode == SessionMode.TWO_PLAYER && twoPlayerView == TwoPlayerView.SOLO_FLIP
    /** Players sit on opposite sides of the phone (the board grid never turns). */
    val tabletop: Boolean get() = mode == SessionMode.TWO_PLAYER && twoPlayerView != TwoPlayerView.SOLO_FLIP
    /** Rotation of White's / Black's piece icons in degrees (0 = upright for the bottom player). */
    val whitePieceRotation: Float get() = pieceRotation(Side.WHITE)
    val blackPieceRotation: Float get() = pieceRotation(Side.BLACK)
    /** True when the player at the top edge (Player 2) is to move. */
    val topPlayerToMove: Boolean get() = mode == SessionMode.TWO_PLAYER && position.sideToMove != player1Side

    private fun pieceRotation(side: Side): Float = when {
        mode != SessionMode.TWO_PLAYER -> 0f
        twoPlayerView == TwoPlayerView.OPPOSITE -> if (topPlayerToMove) 180f else 0f
        twoPlayerView == TwoPlayerView.TABLETOP_SPLIT -> if (side != player1Side) 180f else 0f
        else -> 0f
    }

    /** Board orientation a 2 Player game should have right now. */
    fun twoPlayerFlipped(): Boolean =
        if (twoPlayerView == TwoPlayerView.SOLO_FLIP) position.sideToMove == Side.BLACK else player1Side == Side.BLACK
    val result: GameResult get() = timeline.result
    val gameOver: Boolean get() = result != GameResult.ONGOING
    val currentHint: Explanation? get() = hint?.takeIf { hintFen == fen }
    val inspecting: Boolean get() = insightIndex != null && insightIndex == timeline.currentPly && insightIndex < timeline.nodes.size
    val summary: GameSummary get() = timeline.summary
    val engineToMove: Boolean
        get() = mode == SessionMode.PLAY_AI && !analysisMode && position.sideToMove != userSide
    val canMovePieces: Boolean get() = !engineThinking && !gameOver && !engineToMove
    /** A player is choosing a move in Play Bot / Two Player: the prediction chips can be offered. */
    val canPredict: Boolean
        get() = (mode == SessionMode.PLAY_AI || mode == SessionMode.TWO_PLAYER) && !analysisMode && canMovePieces && insightIndex == null
}

/**
 * State and engine work for one board session. All engine work for a session runs in one worker
 * coroutine in priority order (opponent move → coach hint → move-quality annotation), so it never
 * fights itself for the single Stockfish process; any user action cancels and reschedules it.
 */
class WorkspaceController(
    private val context: Context,
    private val scope: CoroutineScope,
    mode: SessionMode,
    private val sounds: BoardSoundManager,
    private val history: ReviewRepository,
    private val onSaved: () -> Unit = {},
    /** Run the [ThinkTime] move countdown in a local game (Play Bot and Two Player; not Learn practice). */
    private val thinkTime: Boolean = mode == SessionMode.PLAY_AI || mode == SessionMode.TWO_PLAYER,
    /** The ⋮ "Move timer" switch; off means no move ever waits. */
    private val timerEnabled: StateFlow<Boolean> = MutableStateFlow(true),
    /** The ⋮ "Timer Preset": seconds per move, from move 6. */
    private val timerPreset: StateFlow<TimerPreset> = MutableStateFlow(TimerPreset.DEFAULT),
    /** The stored "Live coach" switch, shared by every board. */
    private val coach: StateFlow<Boolean> = MutableStateFlow(false),
    private val setCoach: (Boolean) -> Unit = {},
    /** The daily review limit; null = this board is free of it (Learn). */
    private val quota: ReviewQuota? = null,
    /** "Show Move Accuracy": with it off a running game shows no insights and uses no review. */
    private val insightsOn: StateFlow<Boolean> = MutableStateFlow(true),
    /** The player asked for something locked. */
    private val onLocked: () -> Unit = {},
    /** A game played on this board has ended. */
    private val onGameEnded: () -> Unit = {},
) {
    private val _state = MutableStateFlow(WorkspaceState(mode, title = defaultTitle(mode, 1500)))
    val state: StateFlow<WorkspaceState> = _state
    private val s get() = _state.value

    private var worker: Job? = null
    private var active = false

    /**
     * The bot's moves (Play Bot and Learn practice only). Runs apart from the analysis worker so
     * hints and move badges can never delay or cancel the bot's reply.
     */
    private val bot: BotMoveController? =
        if (mode == SessionMode.PLAY_AI) BotMoveController(scope, EngineProvider.botEngine(context), compute = Dispatchers.Default, log = EngineProvider.botLog) else null
    /** Engine lifecycle for the thinking indicator. */
    val botEngineState: StateFlow<EngineState> = bot?.state ?: MutableStateFlow(EngineState.IDLE)
    /** Bumped on every new game, restart, side change, take-back and when the board leaves the screen. */
    private var sessionId = 0L
    /** "session|ply|fen" of the bot request in flight, so repeated reschedules coalesce into one. */
    private var botKey: String? = null
    /** The board is on screen; the move countdown only runs then. */
    private val onScreen = MutableStateFlow(false)
    private var hintRequested = false
    private var summaryWhenDone = false
    /** Room id of this game's history record, once it has been saved. */
    private var recordId: String? = null
    private var annotator: TimelineAnnotator? = null
    private val annotationDepth = if (mode == SessionMode.POST_GAME_REVIEW) 14 else 12

    private val _evalBar = MutableStateFlow(0f)
    /**
     * White's winning chances (−1..1) for the eval bar, in its own flow and at most every 250 ms,
     * so evaluation updates redraw only the bar, never the board or the top bar.
     */
    val evalBar: StateFlow<Float> = _evalBar

    private val _opening = MutableStateFlow<OpeningBook.Opening?>(null)
    /**
     * The opening of the line on the board (deepest book position up to the current move), named
     * in the background on every move so the header always shows where the game stands.
     */
    val opening: StateFlow<OpeningBook.Opening?> = _opening

    private val _think = MutableStateFlow<ThinkClock?>(null)
    /** Move countdown for the side to move; null when no move is due from a player. */
    val think: StateFlow<ThinkClock?> = _think
    private val _lockNudge = MutableStateFlow(false)
    /** True for a moment after the player tried to move while the countdown still locks the pieces. */
    val lockNudge: StateFlow<Boolean> = _lockNudge
    private var nudgeJob: Job? = null
    /** Bumped whenever the deadlines are cleared, so the running badge restarts together with the lock. */
    private val clockEpoch = MutableStateFlow(0)
    /** Deadline (elapsed-realtime ms) per position of this game, so browsing back and forth never resets a clock. */
    private val thinkDeadlines = MoveDeadlines(::now)

    /** [total] 0 = no countdown for this move (the opening phase, moves 1..[ThinkTime.BOOK_MOVES]). */
    private data class ThinkKey(val id: String, val moveNumber: Int, val total: Int, val epoch: Int)

    /**
     * The clock runs only for a player's move at the end of the line, while the board is on
     * screen, from the player's sixth move.
     */
    private fun thinkKey(st: WorkspaceState, shown: Boolean, preset: TimerPreset = timerPreset.value): ThinkKey? {
        if (!thinkTime || !shown || !timerEnabled.value || st.analysisMode || st.gameOver || st.engineToMove) return null
        if (st.mode != SessionMode.PLAY_AI && st.mode != SessionMode.TWO_PLAYER) return null
        if (!st.timeline.atEnd || st.insightIndex != null) return null
        val ply = st.timeline.currentPly
        val n = ThinkTime.moveNumberAtPly(ply)
        val total = preset.secondsFor(n) ?: 0
        return ThinkKey("$ply|${st.fen}|$total", n, total, clockEpoch.value)
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()

    private fun deadline(k: ThinkKey): Long = thinkDeadlines.deadline(k.id, k.total * 1000L)

    /**
     * True while the move countdown is running for the player to move (Play Bot and Two Player):
     * no human move is accepted until it reaches 0. Read from the clock itself, not from the badge,
     * so a tap can never slip in between a new turn and the badge's first tick, and nothing has to
     * be "released": no countdown (timer off, game over, new game, other screen) means no lock.
     */
    fun moveLocked(): Boolean {
        val k = thinkKey(s, onScreen.value) ?: return false
        return k.total > 0 && thinkDeadlines.remaining(k.id, k.total * 1000L) > 0
    }

    /** The player tried to move while locked: the timer badge says so for a moment. */
    fun nudgeLocked() {
        nudgeJob?.cancel()
        nudgeJob = scope.launch {
            _lockNudge.value = true
            delay(NUDGE_MS)
            _lockNudge.value = false
        }
    }

    /** Every move gets its full countdown again. Call it once the new position is in the state. */
    private fun resetClock() {
        thinkDeadlines.clear()
        clockEpoch.value++
    }

    // ------------------------------------------------------------------ daily review limit

    /** The game whose review is open on this board; it stays open past midnight. */
    private var openedGame: String? = null
    private val gameKey: String get() = s.timeline.tags[GAME_ID] ?: s.timeline.startFen

    /** Uses one of today's reviews for this game, unless it is open already. False (and locked) when none is left. */
    private fun openInsights(): Boolean {
        val key = gameKey
        val ok = quota == null || openedGame == key || quota.tryUse(key)
        if (ok) openedGame = key
        if (s.insightsLocked == ok) _state.update { it.copy(insightsLocked = !ok) }
        return ok
    }

    /**
     * Whether moves may be analysed now. The first moves of a game are free and don't count, so a game that
     * is abandoned at once costs nothing.
     */
    private fun mayAnnotate(): Boolean {
        val st = s
        if (quota == null || openedGame == gameKey) return true
        val playing = (st.mode == SessionMode.PLAY_AI || st.mode == SessionMode.TWO_PLAYER) && !st.gameOver && !st.showSummary
        if (playing && !insightsOn.value) return false
        if (playing && st.timeline.nodes.size < FREE_PLIES) {
            val ok = quota.allows(gameKey)
            if (s.insightsLocked == ok) _state.update { it.copy(insightsLocked = !ok) }
            return ok
        }
        return st.timeline.nodes.isNotEmpty() && openInsights()
    }

    init {
        // A new plan, a new day or the accuracy switch may open what was closed.
        quota?.let { q -> scope.launch { combine(q.status, insightsOn) { a, b -> a to b }.drop(1).collect { if (s.insightsLocked || worker?.isActive != true) reschedule() } } }
        scope.launch { coach.collect(::applyLiveCoach) }
        scope.launch {
            _state.map { st -> evalOf(st) }.distinctUntilChanged().conflate().collect { v ->
                _evalBar.value = v
                delay(EVAL_THROTTLE_MS)
            }
        }
        scope.launch {
            // Keyed on the moves (not their annotations) and the ply, so badges arriving never re-run it.
            _state.map { st -> st.timeline.nodes.map { it.uci } to st.timeline.currentPly }.distinctUntilChanged().collectLatest {
                val t = s.timeline
                _opening.value = withContext(Dispatchers.Default) { OpeningTracker.at(t) }
            }
        }
        scope.launch {
            // Switching the timer off and on again gives the current move its full time.
            timerEnabled.collect { on -> if (!on) resetClock() }
        }
        scope.launch {
            // The countdown only ever updates this badge (and, through the same deadlines, the
            // piece lock). It is never connected to the engine worker: running out of time cannot
            // make a move for anyone.
            combine(_state, timerEnabled, timerPreset, onScreen, clockEpoch) { st, _, preset, shown, _ -> thinkKey(st, shown, preset) }.distinctUntilChanged().collectLatest { k ->
                if (k == null) { _think.value = null; return@collectLatest }
                if (k.total == 0) { _think.value = ThinkClock(k.moveNumber, 0, 0, book = true); return@collectLatest }
                val end = deadline(k)
                var wasRunning = false
                while (true) {
                    val left = end - now()
                    _think.value = ThinkClock(k.moveNumber, k.total, ((left + 999) / 1000).toInt().coerceAtLeast(0))
                    if (left <= 0) {
                        // Time's up alert, once, only when the countdown ran out while on screen.
                        if (wasRunning) sounds.play(BoardSoundManager.Sfx.CHECK)
                        break
                    }
                    wasRunning = true
                    delay(minOf(left, 1000L - (left % 1000L)).coerceAtLeast(16L))
                }
            }
        }
    }

    private fun evalOf(st: WorkspaceState): Float {
        val score = if (st.inspecting) st.timeline.nodes[st.insightIndex!!].annotation?.evalBeforeWhite
            else st.currentHint?.scoreWhite ?: st.timeline.currentNode?.evalScore
        return (score?.winningChances ?: 0.0).toFloat()
    }

    // ------------------------------------------------------------------ lifecycle

    /**
     * The board came on screen ([a]) or left it (another tab, or the app went to the background).
     * Only the visible session may use the engine, and the move clock pauses while the board is
     * off screen and resumes with exactly the time it had left. Repeated calls with the same
     * value change nothing (they used to keep shrinking a paused clock).
     */
    fun setActive(a: Boolean) {
        if (a != onScreen.value) {
            thinkKey(s, shown = true)?.let { k ->
                if (!a) thinkDeadlines.pause(k.id) else thinkDeadlines.resume(k.id)
            }
        }
        val changed = a != active
        active = a
        onScreen.value = a
        when {
            !a -> { worker?.cancel(); if (changed) cancelBot() }
            // Already on screen: a repeated call must not cancel and restart a running search.
            !changed && (worker?.isActive == true || bot?.busy == true) -> Unit
            else -> { bot?.prewarm(); reschedule() }
        }
    }

    fun load(loaded: GameTimeline, title: String? = null, recordId: String? = null) {
        // Games from files have no id of their own: the same moves are the same game.
        val timeline = if (loaded.tags.containsKey(GAME_ID)) loaded else loaded.withTag(GAME_ID, gameIdOf(loaded))
        _state.update {
            it.copy(
                timeline = timeline, selected = null, targets = emptySet(), hint = null, hintFen = null,
                insightIndex = null, showSummary = false, status = null, title = title ?: it.title,
                flipped = timeline.tags["Black"] == "You",
            )
        }
        this.recordId = recordId
        resetClock()
        cancelBot()
        openedGame = null
        if (s.mode == SessionMode.POST_GAME_REVIEW) openInsights()
        // Review shows accuracy and the classification grid on screen: no summary pop-up over it.
        summaryWhenDone = false
        reschedule()
    }

    fun newGame(side: Side, elo: Int) {
        val engine = engineLabel(elo)
        val t = GameTimeline(tags = mapOf("White" to if (side == Side.WHITE) "You" else engine, "Black" to if (side == Side.BLACK) "You" else engine, GAME_ID to newGameId()))
        _state.value = WorkspaceState(
            mode = s.mode, timeline = t, userSide = side, elo = elo, flipped = side == Side.BLACK,
            liveCoach = s.liveCoach, cardOpen = s.liveCoach, twoPlayerView = s.twoPlayerView, title = defaultTitle(s.mode, elo),
        )
        recordId = null
        resetClock()
        summaryWhenDone = false
        // No separate "ucinewgame" coroutine any more: it raced the first search for the engine.
        cancelBot()
        bot?.prewarm()
        reschedule()
    }

    /** New 2 Player game; [player1] is the colour of the player at the bottom edge. */
    fun newTwoPlayerGame(player1: Side = s.player1Side) {
        val t = GameTimeline(tags = mapOf(
            "White" to if (player1 == Side.WHITE) "Player 1" else "Player 2",
            "Black" to if (player1 == Side.BLACK) "Player 1" else "Player 2", GAME_ID to newGameId(),
        ))
        _state.value = WorkspaceState(
            s.mode, timeline = t, twoPlayerView = s.twoPlayerView, player1Side = player1, flipped = player1 == Side.BLACK,
            liveCoach = s.liveCoach, cardOpen = s.liveCoach, title = "Two Player",
        )
        recordId = null
        resetClock()
        cancelBot()
        reschedule()
    }

    // ------------------------------------------------------------------ board input

    fun onSquareTap(sq: Int) {
        val st = s
        if (!st.canMovePieces) return
        val pos = st.position
        val sel = st.selected
        if (sel != null && sq in st.targets) {
            // Locked: keep the piece selected, so one tap plays the move once the countdown is over.
            if (moveLocked()) { nudgeLocked(); return }
            val piece = pos[sel]!!
            val promoRank = if (piece.side == Side.WHITE) 7 else 0
            if (piece.type == PieceType.PAWN && sq / 8 == promoRank) _state.update { it.copy(pendingPromotion = sel to sq) }
            else play(Move(sel, sq))
            return
        }
        val p = pos[sq]
        if (p != null && p.side == pos.sideToMove) {
            _state.update { it.copy(selected = sq, targets = pos.legalMoves().filter { m -> m.from == sq }.map { m -> m.to }.toSet()) }
        } else _state.update { it.copy(selected = null, targets = emptySet()) }
    }

    /** Pre-move prediction: tap a chip to declare it, tap it again to clear it. */
    fun setPrediction(q: MoveQuality?) {
        if (!s.canPredict) return
        _state.update { it.copy(prediction = if (it.prediction == q) null else q) }
    }

    fun choosePromotion(type: PieceType?) {
        val pp = s.pendingPromotion ?: return
        _state.update { it.copy(pendingPromotion = null, selected = if (type == null) null else it.selected) }
        if (type != null) play(Move(pp.first, pp.second, type))
    }

    fun playUci(uci: String) {
        val m = runCatching { Move.fromUci(uci) }.getOrNull() ?: return
        if (s.canMovePieces && s.position.isLegal(m)) play(m)
    }

    /**
     * Plays the player's move at the current ply; earlier plies branch (later moves are dropped).
     * Every human move (tap, drag, promotion, the coach's "Play" button) comes through here, so
     * this check is what enforces the countdown. The bot's moves are applied in [dispatchBot].
     */
    private fun play(m: Move) {
        if (moveLocked()) { nudgeLocked(); return }
        val t = s.timeline.play(m, prediction = s.prediction?.takeIf { s.canPredict })
        applyTimeline(t, playSound = true)
        if (s.mode == SessionMode.TWO_PLAYER && s.autoFlip) {
            // Let the move land visually, then turn the board to the player whose turn it is.
            scope.launch {
                delay(250)
                _state.update { if (it.autoFlip) it.copy(flipped = it.position.sideToMove == Side.BLACK) else it }
            }
        }
        if (s.gameOver && s.timeline.atEnd) onGameOver()
        reschedule()
    }

    private fun applyTimeline(t: GameTimeline, playSound: Boolean) {
        _state.update {
            it.copy(timeline = t, selected = null, targets = emptySet(), status = null, insightIndex = null, prediction = null)
        }
        if (playSound) t.currentNode?.let { sounds.playFor(it, s.gameOver) }
    }

    // ------------------------------------------------------------------ navigation

    fun toStart() = navigate(s.timeline.toStart())
    fun back() = navigate(s.timeline.back())
    fun forward() = navigate(s.timeline.forward(), sound = true)
    fun toEnd() = navigate(s.timeline.toEnd())
    fun goTo(ply: Int) = navigate(s.timeline.goTo(ply))

    private fun navigate(t: GameTimeline, sound: Boolean = false) {
        if (t.currentPly == s.timeline.currentPly) return
        applyTimeline(t, playSound = sound)
        if (s.mode == SessionMode.TWO_PLAYER && s.autoFlip) _state.update { it.copy(flipped = it.position.sideToMove == Side.BLACK) }
        reschedule()
    }

    /** From the summary: show the position before move [index] with the played and best moves. */
    fun inspect(index: Int) {
        if (s.mode == SessionMode.POST_GAME_REVIEW) {
            // Review shows the move itself (badge, both arrows, insight card) instead of the position before it.
            closeSummary()
            goTo(index + 1)
            return
        }
        _state.update {
            it.copy(timeline = it.timeline.goTo(index), insightIndex = index, cardOpen = true, showSummary = false, selected = null, targets = emptySet())
        }
        reschedule()
    }

    // ------------------------------------------------------------------ toggles & actions

    fun flip() = _state.update { it.copy(flipped = !it.flipped) }

    /** Two Player orientation. Only Solo Pass & Play turns the board grid. */
    fun setTwoPlayerView(v: TwoPlayerView) = _state.update { it.copy(twoPlayerView = v).let { n -> n.copy(flipped = n.twoPlayerFlipped()) } }

    /** Closes the summary and steps through the game from move 1 with the coach card open. */
    fun startReview() {
        summaryWhenDone = false
        if (s.timeline.nodes.isEmpty()) { closeSummary(); return }
        inspect(0)
    }

    /**
     * Takes back the last move (Play: your last move and the engine's reply, so it is your turn
     * again). Clears a resignation.
     */
    fun undo() {
        val t0 = s.timeline.toEnd().let { t -> t.copy(tags = t.tags - "Result" - "Termination") }
        if (t0.nodes.isEmpty()) return
        var target = t0.lastPly - 1
        if (s.mode == SessionMode.PLAY_AI && !s.analysisMode) {
            while (target > 0 && t0.positionAt(target).sideToMove != s.userSide) target--
        }
        val t = t0.copy(nodes = t0.nodes.take(target), currentPly = target)
        cancelBot()
        _state.update {
            it.copy(timeline = t, selected = null, targets = emptySet(), status = null, insightIndex = null, prediction = null,
                flipped = if (it.autoFlip) t.position.sideToMove == Side.BLACK else it.flipped)
        }
        resetClock() // after a take-back the move gets its full time again
        reschedule()
    }

    /** Resign (Play: you; Two Player: the side to move). */
    fun resign() {
        if (s.gameOver || (s.mode != SessionMode.PLAY_AI && s.mode != SessionMode.TWO_PLAYER)) return
        val loser = if (s.mode == SessionMode.PLAY_AI) s.userSide else s.position.sideToMove
        val who = if (s.mode == SessionMode.PLAY_AI) "You resigned" else "${loser.label} resigned"
        val t = s.timeline.toEnd().withTag("Result", if (loser == Side.WHITE) "0-1" else "1-0").withTag("Termination", who)
        _state.update { it.copy(timeline = t) }
        onGameOver()
        reschedule()
    }

    /** Same settings, fresh board. */
    fun restart() {
        // Debounce: a double tap on Restart starts one game, not two back-to-back bot requests.
        val t = now()
        if (t - lastRestartAt < RESTART_DEBOUNCE_MS) return
        lastRestartAt = t
        if (s.mode == SessionMode.TWO_PLAYER) newTwoPlayerGame() else newGame(s.userSide, s.elo)
    }
    private var lastRestartAt = 0L

    fun toggleAnalysisMode() {
        if (s.mode != SessionMode.PLAY_AI) return
        cancelBot()
        _state.update { it.copy(analysisMode = !it.analysisMode, prediction = null) }
        if (!s.analysisMode) _state.update { it.copy(userSide = if (it.engineToMove) it.position.sideToMove else it.userSide) }
        reschedule()
    }

    fun toggleLiveCoach() {
        val on = !s.liveCoach
        applyLiveCoach(on)
        setCoach(on)
    }

    private fun applyLiveCoach(on: Boolean) {
        if (s.liveCoach == on) return
        _state.update { it.copy(liveCoach = on, cardOpen = on || it.cardOpen) }
        reschedule()
    }

    /** "Best move + why": compute (if needed) and open the card. */
    fun requestHint() {
        if (!openInsights()) { onLocked(); return }
        _state.update { it.copy(cardOpen = true, insightIndex = null) }
        if (s.currentHint == null) { hintRequested = true; reschedule() }
    }

    fun dismissCard() = _state.update { it.copy(cardOpen = false) }
    fun showCard() = _state.update { it.copy(cardOpen = true) }
    /** Locked: the summary still opens, with the result and the way to unlock the rest. */
    fun openSummary() {
        if (s.timeline.nodes.isNotEmpty()) openInsights()
        _state.update { it.copy(showSummary = true) }
        reschedule()
    }
    fun closeSummary() = _state.update { it.copy(showSummary = false) }
    fun clearError() = _state.update { it.copy(error = null) }
    fun setElo(elo: Int) = _state.update { it.copy(elo = elo) }

    private fun onGameOver() {
        val st = s
        val reason = st.timeline.resultReasonAtCurrent() ?: st.timeline.tags["Termination"] ?: ""
        _state.update { it.copy(status = "Game over: ${st.result.pgn} $reason".trim()) }
        summaryWhenDone = true
        if (st.timeline.nodes.size >= 2) onGameEnded()
        if ((st.mode == SessionMode.PLAY_AI || st.mode == SessionMode.TWO_PLAYER) && st.timeline.nodes.size >= 2) saveHistory()
    }

    /** Saves (or updates) this game in the Review history with whatever analysis is done so far. */
    private fun saveHistory() {
        val t = s.timeline
        val mode = s.mode.name
        scope.launch(Dispatchers.IO) {
            runCatching { recordId = history.save(t, mode, recordId); onSaved() }
        }
    }

    // ------------------------------------------------------------------ engine worker

    private fun reschedule() {
        if (!active) return
        worker?.cancel()
        val st = s
        if (botToMove(st)) {
            // The bot's reply comes first; badges and hints resume once it has moved.
            dispatchBot(st)
            return
        }
        if (botKey != null) cancelBot()
        worker = scope.launch {
            try {
                runWork()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(engineThinking = false, hintLoading = false, annotating = false, error = "Engine error: ${e.message}") }
            }
        }
    }

    private suspend fun runWork() {
        val coach = EngineProvider.coach(context)
        val ann = annotator ?: TimelineAnnotator(coach, SearchLimit.Depth(annotationDepth)).also { annotator = it }
        // 0. Badge the newest moves of both sides first, before the engine answers and before any
        //    coach hint, so each side's latest badge and the live accuracy are filled in every turn
        //    (a fast player or Live coach used to keep this step waiting until the chips went
        //    stale). Consecutive moves share a position, so this is usually one or two searches.
        if (mayAnnotate()) annotateLatest(ann)
        else if (summaryWhenDone && s.insightsLocked) {
            summaryWhenDone = false
            _state.update { it.copy(showSummary = true) }
        }
        // 1. The opponent's move is played by [bot] (see dispatchBot), never from this worker.
        // 2. Coach hint for the current position.
        val now = s
        val hintAllowed = !now.gameOver && !(now.engineToMove && now.timeline.atEnd)
        if (hintAllowed && (hintRequested || now.liveCoach) && now.currentHint == null && !now.inspecting && openInsights()) {
            _state.update { it.copy(hintLoading = true) }
            val fen = now.fen
            val limit = if (now.analysisMode || now.mode != SessionMode.PLAY_AI) SearchLimit.MoveTime(1800) else SearchLimit.MoveTime(1200)
            val e = try {
                withContext(Dispatchers.Default) { coach.hint(now.position, limit) }
            } finally { _state.update { it.copy(hintLoading = false) } }
            hintRequested = false
            if (s.fen == fen) _state.update { it.copy(hint = e, hintFen = fen) }
        }
        // 3. Move-quality badges for every ply, White's and Black's alike: the move on the board
        //    and the two latest moves first (so a fast player never starves one side), then the
        //    rest of the game in order.
        val t0 = s.timeline
        val order = buildList {
            t0.currentNode?.let { add(t0.currentPly - 1) }
            if (t0.nodes.isNotEmpty()) add(t0.nodes.lastIndex)
            if (t0.nodes.size > 1) add(t0.nodes.lastIndex - 1)
            addAll(t0.nodes.indices)
        }.distinct().filter { t0.nodes[it].annotation == null }
        if (order.isNotEmpty() && mayAnnotate()) {
            _state.update { it.copy(annotating = true) }
            try {
                for (i in order) annotateOne(ann, i)
            } finally {
                _state.update { it.copy(annotating = false) }
            }
        }
        val allDone = s.timeline.nodes.isNotEmpty() && s.timeline.nodes.all { it.annotation != null }
        // Keep the history record's accuracy and badges up to date once analysis finishes.
        if (allDone && order.isNotEmpty() && (recordId != null || s.mode == SessionMode.POST_GAME_REVIEW)) saveHistory()
        if (summaryWhenDone && allDone) {
            summaryWhenDone = false
            _state.update { it.copy(showSummary = true) }
        }
    }

    // ------------------------------------------------------------------ bot

    private fun botToMove(st: WorkspaceState): Boolean =
        bot != null && st.engineToMove && st.timeline.atEnd && !st.gameOver

    /**
     * Asks the bot for its move in the current position. A request for the same session, ply and
     * position that is already in flight is not sent again, so repeated reschedules (lifecycle,
     * toggles, taps) coalesce into one search instead of cancelling and restarting it.
     */
    private fun dispatchBot(st: WorkspaceState) {
        val b = bot ?: return
        val sid = sessionId
        val key = "$sid|${st.timeline.currentPly}|${st.fen}"
        if (key == botKey && b.busy) return
        botKey = key
        _state.update { it.copy(engineThinking = true) }
        val timeline = st.timeline
        b.submit(BotRequest(sid, st.position, timeline.currentPly, EngineStrength.fromElo(st.elo))) { r ->
            if (botKey != key || r.sessionId != sessionId) return@submit // stale: a newer game or position
            botKey = null
            if (s.timeline !== timeline) {
                _state.update { it.copy(engineThinking = false) }
                reschedule()
                return@submit
            }
            val next = withContext(Dispatchers.Default) { timeline.play(r.move).also { it.position.legalMoves(); it.result } }
            if (botKey != null) return@submit // a newer request owns the thinking indicator
            if (sid != sessionId) return@submit // cancelled meanwhile (analysis mode, left the screen): asked again if still due
            if (s.timeline !== timeline) {
                // The line changed while the move was being applied: never leave "thinking" on
                // with nobody asking again (a silent return here used to stall the game).
                _state.update { it.copy(engineThinking = false) }
                reschedule()
                return@submit
            }
            _state.update { it.copy(engineThinking = false) }
            applyTimeline(next, playSound = true)
            if (s.gameOver) onGameOver()
            reschedule()
        }
    }

    /** Invalidates the running bot request (new game, restart, take-back, side change, leaving). */
    private fun cancelBot() {
        sessionId++
        botKey = null
        bot?.cancel()
        if (s.engineThinking) _state.update { it.copy(engineThinking = false) }
    }

    /** The board session is gone for good: stop the bot and any analysis. */
    fun dispose() {
        worker?.cancel()
        cancelBot()
        bot?.shutdown()
    }

    /** Annotates the move on the board and the newest move of each side, if they have no badge yet. */
    private suspend fun annotateLatest(ann: TimelineAnnotator) {
        val t = s.timeline
        if (t.nodes.isEmpty()) return
        val idx = listOf(t.currentPly - 1, t.nodes.lastIndex - 1, t.nodes.lastIndex)
            .filter { it >= 0 }.distinct().sorted().filter { t.nodes[it].annotation == null }
        if (idx.isEmpty()) return
        _state.update { it.copy(annotating = true) }
        try {
            for (i in idx) annotateOne(ann, i)
        } finally {
            _state.update { it.copy(annotating = false) }
        }
    }

    /** Classifies move [i] (unless it already has a badge) and stores it if the line is unchanged. */
    private suspend fun annotateOne(ann: TimelineAnnotator, i: Int) {
        val node = s.timeline.nodes.getOrNull(i) ?: return
        if (node.annotation != null) return
        val t = s.timeline
        val a = withContext(Dispatchers.Default) { ann.annotate(t, i) }
        _state.update { cur ->
            if (cur.timeline.nodes.getOrNull(i)?.uci == node.uci) cur.copy(timeline = cur.timeline.annotate(i, a)) else cur
        }
    }

    companion object {
        private const val EVAL_THROTTLE_MS = 250L
        private const val RESTART_DEBOUNCE_MS = 500L
        private const val NUDGE_MS = 1_200L
        /** PGN tag that tells one game from another for the daily review limit. */
        const val GAME_ID = "GameId"
        /** Half-moves of a new game that are analysed before it counts as one of today's reviews. */
        private const val FREE_PLIES = 4

        private fun newGameId() = java.util.UUID.randomUUID().toString()
        fun gameIdOf(t: GameTimeline) = java.util.UUID.nameUUIDFromBytes((t.startFen + t.nodes.joinToString(" ") { it.uci }).toByteArray()).toString()

        fun engineLabel(elo: Int) = if (elo >= 3200) "Engine (full)" else "Engine $elo"

        fun defaultTitle(mode: SessionMode, elo: Int) = when (mode) {
            SessionMode.PLAY_AI -> "vs ${eloLabel(elo)}"
            SessionMode.TWO_PLAYER -> "Two Player"
            SessionMode.IMPORT_ANALYSIS -> "Imported position"
            SessionMode.POST_GAME_REVIEW -> "Game review"
        }

        fun eloLabel(elo: Int) = when {
            elo >= 3200 -> "Engine full (3200+)"
            elo < 950 -> "Beginner bot (~800)"
            elo < EngineStrength.MIN_ELO -> "Casual bot (~1100)"
            else -> "Engine $elo"
        }

        /** First move index with a given quality for a side, for summary jumps. */
        fun firstIndex(st: WorkspaceState, side: Side, q: MoveQuality): Int? = st.summary.firstIndex[side]?.get(q)
    }
}
