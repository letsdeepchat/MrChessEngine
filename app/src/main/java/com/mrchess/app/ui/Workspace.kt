package com.mrchess.app.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.ButtonLabel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import com.mrchess.app.ui.theme.MrChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import com.mrchess.app.ui.theme.MrSwitch
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrchess.app.audio.ChessVoiceNarrator
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.explain.Explanation
import com.mrchess.core.review.GamePhase
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.border
import com.mrchess.app.premium.QuotaStatus
import com.mrchess.app.ui.theme.ScrollHint
import com.mrchess.app.ui.theme.DropdownGroup
import com.mrchess.app.ui.theme.DropdownSelector
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.core.learn.TimerPreset
import com.mrchess.app.ui.theme.TNUM
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import androidx.compose.ui.graphics.compositeOver
import com.mrchess.core.rules.ClockPreset
import com.mrchess.core.rules.GameClock
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Piece
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlin.math.abs
import kotlin.math.roundToInt

// Floating cards and the review dialog use the elevated tokens.
internal val CardBg get() = MrTokens.BgElevated
internal val CardBorder get() = MrTokens.BorderSubtle
internal val CardText get() = MrTokens.TextPrimary
internal val CardMuted get() = MrTokens.TextSecondary

/** A one-tap icon + label button in the bar under the board. */
@Immutable
data class BarAction(val icon: ImageVector, val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** Colour choice in the New Game dialogs. [id] is persisted. */
enum class SideChoice(val id: String, val label: String) {
    WHITE("white", "Play White"), BLACK("black", "Play Black"), RANDOM("random", "Random");

    /** Value stored as `default_bot_color`: "WHITE", "BLACK" or "RANDOM". */
    val prefValue: String get() = name

    fun resolve(): Side = when (this) {
        WHITE -> Side.WHITE
        BLACK -> Side.BLACK
        RANDOM -> if (kotlin.random.Random.nextBoolean()) Side.WHITE else Side.BLACK
    }

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: WHITE
        fun byPrefValue(v: String?) = entries.firstOrNull { it.name == v } ?: byId(v)
    }
}

/** The Stockfish New Game defaults the player saved ([saved] = false: nothing saved yet). */
@Immutable
data class BotDefaults(val elo: Int = 1500, val color: SideChoice = SideChoice.WHITE, val saved: Boolean = false)

/** Everything a board screen needs from outside its own session. */
data class WorkspaceHooks(
    /** Opens this game in the Review tab ([fromMove1]: step through from move 1). */
    val onReview: (fromMove1: Boolean) -> Unit = {},
    /** Import: start a new import. Review: back to the saved games. */
    val onClose: () -> Unit = {},
    /** "+ New Game" from Import/Review: go to Play and open its New Game dialog. */
    val onNewGameElsewhere: () -> Unit = {},
    val botDefaults: BotDefaults = BotDefaults(),
    val onBotGameStarted: (elo: Int, color: SideChoice, saveAsDefault: Boolean) -> Unit = { _, _, _ -> },
    /** Open the New Game dialog now (requested from another tab). */
    val openNewGame: Boolean = false,
    val onNewGameOpened: () -> Unit = {},
    val onShare: (String) -> Unit = {},
    /** Optional control floated at the top of the space above the board (Play hub: Play Bot | Two Player | Play Online). */
    val topSlot: (@Composable () -> Unit)? = null,
    /** Replaces the default buttons of the bar under the board (Learn → Practice). */
    val actionsOverride: List<BarAction>? = null,
    /** ⋮ "Show Move Accuracy": live accuracy chips, board badges and the move strip's badges/scores. */
    val showAccuracy: Boolean = true,
    /** Move badges on the board and in the move strip; in Two Player they have their own switch. */
    val showBadges: Boolean = showAccuracy,
    /** Two Player: the "Badges" chip under the board; while [badgesLocked] switching it on opens the unlock sheet. */
    val onBadges: ((Boolean) -> Unit)? = null,
    val badgesLocked: Boolean = false,
    /** ⋮ "Show Move Hints": legal-move dots and capture discs for the picked-up piece. */
    val showMoveHints: Boolean = true,
    /** ⋮ "Move predictions": the pre-move quality chips (Play Bot and Two Player only). */
    val predictions: Boolean = false,
    /** ⋮ "Move timer" is on: its row keeps its place above the board even while nothing counts down. */
    val timerRow: Boolean = false,
    /** Today's reviews, for the badge in Game Summary. */
    val quota: QuotaStatus = QuotaStatus(null, null),
    val onUpgrade: () -> Unit = {},
    /** The player closed the summary of a finished game: the one place where a full-screen ad may appear. */
    val onSummaryLeft: () -> Unit = {},
    /** Play Bot and Two Player: the two dropdowns shown until the first move. */
    val setup: GameSetup? = null,
)

/** What the dropdowns under the Play boards read and write: the same stored settings as ⋮ and Settings. */
class GameSetup(
    /** null = the move timer is off. */
    val timer: TimerPreset?, val onTimer: (TimerPreset?) -> Unit, val onSeating: (TwoPlayerView) -> Unit,
    /** Two Player: the time control of the next game; null = untimed. */
    val clock: ClockPreset? = null, val onClock: (ClockPreset?) -> Unit = {},
)

/**
 * The board screen of Play Bot, Two Player, Import and Learn practice, in the shared [BoardScaffold]:
 * pop-ups float in an overlay layer, so the board never moves or resizes.
 */
@Composable
fun UnifiedChessWorkspace(
    st: WorkspaceState,
    c: WorkspaceController,
    narrator: ChessVoiceNarrator,
    speaking: Boolean,
    menu: List<MenuGroup>,
    hooks: WorkspaceHooks = WorkspaceHooks(),
) {
    var showNewGame by remember { mutableStateOf(false) }
    var showNewGame2p by remember { mutableStateOf(false) }
    var confirmResign by remember { mutableStateOf(false) }
    LaunchedEffect(hooks.openNewGame) {
        if (hooks.openNewGame) {
            if (st.mode == SessionMode.PLAY_AI) showNewGame = true else if (st.mode == SessionMode.TWO_PLAYER) showNewGame2p = true
            hooks.onNewGameOpened()
        }
    }
    val onReview = { hooks.onReview(false) }
    val onClose = hooks.onClose
    val newGame: () -> Unit = {
        when (st.mode) {
            SessionMode.PLAY_AI -> showNewGame = true
            SessionMode.TWO_PLAYER -> showNewGame2p = true
            else -> hooks.onNewGameElsewhere()
        }
        Unit
    }
    // Back closes the floating coach card before anything else (Play root included).
    androidx.activity.compose.BackHandler(enabled = st.cardOpen && (st.currentHint != null || st.inspecting)) { c.dismissCard() }
    val hasMoves = st.timeline.nodes.isNotEmpty()
    val actions = hooks.actionsOverride ?: when (st.mode) {
        SessionMode.PLAY_AI, SessionMode.TWO_PLAYER -> listOf(
            BarAction(Icons.Filled.Add, "New Game") { newGame() },
            if (st.gameOver) BarAction(Icons.Filled.RestartAlt, "Restart") { c.restart() }
            else BarAction(Icons.Filled.Flag, "Resign", enabled = hasMoves) { confirmResign = true },
            BarAction(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = hasMoves) { c.undo() },
            BarAction(Icons.Filled.QueryStats, "Review", enabled = hasMoves, onClick = onReview),
        )
        SessionMode.IMPORT_ANALYSIS -> listOf(
            BarAction(Icons.Filled.Add, "New import", onClick = onClose),
            BarAction(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = hasMoves) { c.undo() },
            BarAction(Icons.Filled.QueryStats, "Review", enabled = hasMoves, onClick = onReview),
            BarAction(Icons.Filled.Assessment, "Summary", onClick = c::openSummary),
        )
        SessionMode.POST_GAME_REVIEW -> listOf(
            BarAction(Icons.AutoMirrored.Filled.ArrowBack, "Games", onClick = onClose),
            BarAction(Icons.Filled.Assessment, "Summary", onClick = c::openSummary),
            BarAction(Icons.Filled.Lightbulb, "Best move", enabled = !st.gameOver, onClick = c::requestHint),
            BarAction(Icons.Filled.SwapVert, "Flip", onClick = c::flip),
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hint = st.currentHint
        BoardScaffold(
            header = { Header(st, c, menu) },
            above = {
                hooks.topSlot?.let { slot -> Box(Modifier.fillMaxWidth().height(TabsH)) { slot() } }
                MoveStrip(st, c, hooks.showBadges)
                Spacer(Modifier.weight(1f))
                val clock by c.clock.collectAsState()
                clock?.takeIf { !st.gameOver }?.let { ClockRow(st, c, it, hooks) } ?: run {
                    Row(Modifier.fillMaxWidth().height(StatusRowH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (st.mode == SessionMode.TWO_PLAYER && st.gameOver && st.status != null) Unit // the status says it all
                        else if (st.mode == SessionMode.TWO_PLAYER) {
                            TwoPlayerTurnBadge(st, Modifier.weight(2f, fill = false))
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Text(st.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(8.dp))
                        }
                        StatusBadge(st, Modifier.weight(1f))
                        if (!st.cardOpen && (hint != null || st.inspecting)) Surface(
                            onClick = c::showCard, shape = RoundedCornerShape(50), color = CardBg, border = BorderStroke(1.dp, CardBorder),
                        ) { Text("Show coach", color = CardText, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium) }
                    }
                    ScoreRow(st, hooks.showAccuracy, hooks.onUpgrade, when {
                        clock != null -> ({ FinalClocks(clock!!) })
                        hooks.timerRow -> ({ ThinkTimer(st, c) })
                        else -> null
                    })
                }
            },
            meter = { ThrottledEvalBar(c, st.flipped, Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 4.dp).height(5.dp)) },
            below = {
                ActionBar(st, c)
                GameActionBar(actions)
                if (hooks.predictions && !st.insightsLocked && st.canPredict && (st.selected != null || st.prediction != null)) PredictionBar(st, c)
                else if (hooks.setup != null && !hasMoves && !st.gameOver && !st.analysisMode && (st.mode == SessionMode.PLAY_AI || st.mode == SessionMode.TWO_PLAYER)) GameSetupRow(st, c, hooks, hooks.setup)
                else ModeBar(st, c, hooks)
            },
        ) {
            val badgeNode = st.timeline.currentNode
            val inspectNode = if (st.inspecting) st.timeline.nodes[st.insightIndex!!] else null
            ChessBoard(
                position = st.position,
                modifier = Modifier.fillMaxSize(),
                flipped = st.flipped,
                lastMove = badgeNode?.move,
                selected = st.selected,
                targets = st.targets,
                showTargets = hooks.showMoveHints,
                dragLocked = c::moveLocked,
                onLockedDrag = c::nudgeLocked,
                arrow = inspectNode?.annotation?.bestMoveUci?.let { runCatching { Move.fromUci(it) }.getOrNull() }
                    ?: st.currentHint?.takeIf { st.cardOpen || st.liveCoach }?.move,
                altArrow = inspectNode?.move,
                badges = if (hooks.showBadges) boardBadges(st.timeline) else emptyList(),
                onTap = c::onSquareTap,
                whiteRotation = st.whitePieceRotation,
                blackRotation = st.blackPieceRotation,
            )
        }

        // ---- overlay layer (never affects layout) ----
        // Only while it has something to say, and below the mode tabs so they stay in reach.
        if (st.cardOpen && (st.inspecting || hint != null || st.hintLoading)) {
            val maxCard = maxOf(maxHeight * 0.42f, 220.dp)
            Box(Modifier.fillMaxWidth().padding(top = HeaderH + (if (hooks.topSlot != null) TabsH else 0.dp) + 4.dp, start = 10.dp, end = 10.dp)) {
                CoachCard(st, c, narrator, speaking, Modifier.heightIn(max = maxCard))
            }
        }
    }

    if (st.showSummary) SummaryDialog(
        st, c, hooks,
        onShare = { hooks.onShare(shareText(st)) },
        onNewGame = { c.closeSummary(); newGame() },
        onStartReview = {
            if (st.mode == SessionMode.PLAY_AI || st.mode == SessionMode.TWO_PLAYER) { c.closeSummary(); hooks.onReview(true) }
            else c.startReview()
        },
    )
    if (confirmResign) AlertDialog(
        onDismissRequest = { confirmResign = false },
        title = { Text(if (st.mode == SessionMode.PLAY_AI) "Resign this game?" else "${st.position.sideToMove.label} resigns?") },
        confirmButton = { DestructiveButton(onClick = { confirmResign = false; c.resign() }) { ButtonLabel("Resign") } },
        dismissButton = { SecondaryButton(onClick = { confirmResign = false }) { ButtonLabel("Cancel") } },
    )
    if (showNewGame) {
        val d = hooks.botDefaults
        NewGameDialog(
            initialElo = if (d.saved) d.elo else st.elo,
            initialColor = if (d.saved) d.color else if (st.userSide == Side.BLACK) SideChoice.BLACK else SideChoice.WHITE,
            onDismiss = { showNewGame = false },
        ) { choice, elo, save ->
            showNewGame = false
            c.newGame(choice.resolve(), elo)
            hooks.onBotGameStarted(elo, choice, save)
        }
    }
    if (showNewGame2p) TwoPlayerNewGameDialog(
        current = if (st.player1Side == Side.BLACK) SideChoice.BLACK else SideChoice.WHITE, clock = hooks.setup?.clock,
        onDismiss = { showNewGame2p = false },
    ) { choice, clock -> showNewGame2p = false; hooks.setup?.onClock?.invoke(clock); c.newTwoPlayerGame(choice.resolve()) }
    st.pendingPromotion?.let { PromotionDialog(st.position.sideToMove, c::choosePromotion) }
    st.error?.let { err -> AlertDialog(onDismissRequest = c::clearError, confirmButton = { GradientButton(onClick = c::clearError) { ButtonLabel("OK") } }, text = { Text(err) }) }
}

/**
 * Two Player turn and last-move badge, at the left of the turn bar under the mode switcher (never
 * on top of the board, the timer, the move arrows or the game buttons): the side-to-move's king glyph,
 * "P1 to move" and what the other player just played ("P2 Nf3"). In the tabletop seatings it
 * turns 180° on Player 2's turn, in place, so the player opposite can read it.
 */
@Composable
private fun TwoPlayerTurnBadge(st: WorkspaceState, modifier: Modifier) {
    val toMove = st.position.sideToMove
    val black = toMove == Side.BLACK
    fun player(side: Side) = if (side == st.player1Side) "P1" else "P2"
    val last = st.timeline.currentNode
    val text = when {
        st.gameOver -> "Game over"
        else -> "${player(toMove)} to move"
    }
    val lastText = last?.let { "${player(toMove.opposite)} ${it.san}" }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (black) MrTokens.BlackChip else MrTokens.WhiteChip,
        contentColor = if (black) MrTokens.BlackChipText else MrTokens.WhiteChipText,
        border = BorderStroke(1.dp, if (st.gameOver) MrTokens.BorderSubtle else MrTokens.AccentPrimary.copy(alpha = 0.7f)),
        modifier = modifier
            .semantics(mergeDescendants = true) { contentDescription = "$text${lastText?.let { ", last move $it" } ?: ""}" }
            .graphicsLayer { rotationZ = if (st.tabletop && st.topPlayerToMove && !st.gameOver) 180f else 0f },
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (black) "♚" else "♔", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (lastText != null && !st.gameOver) Text(
                " · $lastText", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(0.75f),
            )
        }
    }
}

@Composable
internal fun Spinner() = CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)

/**
 * "Thinking…" / "Analysing…" / game status, in a fixed-height box that is always composed: the
 * spinner slot keeps its size and only fades, so nothing around it moves or re-measures.
 */
@Composable
private fun StatusBadge(st: WorkspaceState, modifier: Modifier) {
    val busy = st.engineThinking || st.hintLoading
    val text = when {
        st.engineThinking -> "Thinking…"
        st.hintLoading -> "Coach is analysing…"
        st.status != null -> st.status
        else -> ""
    }
    Row(modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).alpha(if (busy) 1f else 0f)) { if (busy) Spinner() }
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = if (busy) FontWeight.Normal else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The eval bar reads its own throttled flow, so engine updates recompose only this bar. */
@Composable
private fun ThrottledEvalBar(c: WorkspaceController, flipped: Boolean, modifier: Modifier) {
    val target by c.evalBar.collectAsState()
    val shown by animateFloatAsState(target, tween(250), label = "eval")
    EvalBar(shown.toDouble(), flipped, modifier)
}

/**
 * Board badges for the newest move of each side up to the move on the board, so White's and
 * Black's latest classifications both stay visible (the opponent's reply no longer wipes the
 * player's badge). The older one is left out when the newer move landed on the same square.
 */
internal fun boardBadges(t: com.mrchess.core.rules.GameTimeline): List<Pair<Int, MoveQuality>> {
    val newest = t.currentPly - 1
    if (newest < 0) return emptyList()
    val last = t.nodes[newest]
    val prev = t.nodes.getOrNull(newest - 1)
    return buildList {
        if (prev != null && prev.move.to != last.move.to) prev.moveQualityBadge?.let { add(prev.move.to to it) }
        last.moveQualityBadge?.let { add(last.move.to to it) }
    }
}

/**
 * White's and Black's accuracy in two halves of the same width, each value centred in its half, with
 * [middle] (the move timer, the review's progress) centred on the line between them.
 */
@Composable
internal fun ScoreRow(st: WorkspaceState, showAccuracy: Boolean, onUpgrade: () -> Unit, middle: (@Composable () -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(StatusRowH).tourSpot(TourSpot.SCORE).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun side(s: Side) = Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AccuracyChip(st, s) }
        when {
            showAccuracy && st.insightsLocked -> {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { LockedPill(onUpgrade) }
                middle?.let { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { it() } }
            }
            showAccuracy -> { side(Side.WHITE); middle?.invoke(); side(Side.BLACK) }
            middle != null -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { middle() }
        }
    }
}

/** "87.4%", or "–" until a side's first move is classified, so neither readout ever blinks out. */
private fun accuracyText(st: WorkspaceState, side: Side) = st.summary.accuracy(side)?.let { "%.1f%%".format(it) } ?: "–"

/** One side's live accuracy in a chip of fixed width: the figures stay centred whatever they are. */
@Composable
private fun AccuracyChip(st: WorkspaceState, side: Side) {
    val white = side == Side.WHITE
    val thinking = st.engineThinking && st.mode == SessionMode.PLAY_AI && !st.analysisMode && side == st.userSide.opposite
    Surface(
        color = if (white) MrTokens.WhiteChip else MrTokens.BlackChip,
        contentColor = if (white) MrTokens.WhiteChipText else MrTokens.BlackChipText,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, (if (white) MrTokens.WhiteSideAccent else MrTokens.BlackSideAccent).copy(alpha = 0.5f)),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${side.label} accuracy" },
    ) {
        Box(Modifier.widthIn(min = 92.dp), contentAlignment = Alignment.Center) {
            // The bot's spinner sits at the edge, outside the centred text.
            if (thinking) CircularProgressIndicator(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp).size(10.dp), strokeWidth = 1.5.dp, color = LocalContentColor.current)
            Text(
                "${if (white) "W" else "B"}  ${accuracyText(st, side)}", Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            )
        }
    }
}

// ---------------------------------------------------------------------------- chess clocks

/**
 * A timed Two Player game: both clocks like a scoreboard, White left and Black right, each with its
 * accuracy beneath, and pause between them. It takes the place of the two status rows, so the board stays
 * where it is. In the tabletop seatings the cards turn to the player opposite on their turn.
 */
@Composable
private fun ClockRow(st: WorkspaceState, c: WorkspaceController, k: ClockFace, hooks: WorkspaceHooks) {
    val turn = if (st.tabletop && st.topPlayerToMove) 180f else 0f
    Row(Modifier.fillMaxWidth().height(StatusRowH * 2 + StatusGap).tourSpot(TourSpot.SCORE).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        ClockCard(st, k, Side.WHITE, hooks, Modifier.weight(1f).graphicsLayer { rotationZ = turn })
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val coach = !st.cardOpen && (st.currentHint != null || st.inspecting)
            if (coach) Icon(Icons.Filled.Lightbulb, "Show coach", Modifier.size(28.dp).clip(CircleShape).clickable(onClick = c::showCard).padding(4.dp), tint = MrTokens.AccentPrimary)
            else if (st.hintLoading) Spinner()
            if (k.started) Icon(
                if (st.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (st.paused) "Resume the game" else "Pause the game",
                Modifier.size(if (coach) 28.dp else 36.dp).clip(CircleShape).background(if (st.paused) MrTokens.AccentPrimary else MrTokens.AccentPrimaryContainer).clickable(onClick = c::togglePause).padding(6.dp),
                tint = if (st.paused) MrTokens.OnAccent else MrTokens.AccentPrimaryLight,
            ) else if (!coach) Text(k.preset.id, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.Bold, color = MrTokens.TextSecondary, maxLines = 1, softWrap = false)
        }
        ClockCard(st, k, Side.BLACK, hooks, Modifier.weight(1f).graphicsLayer { rotationZ = turn })
    }
}

@Composable
private fun ClockCard(st: WorkspaceState, k: ClockFace, side: Side, hooks: WorkspaceHooks, modifier: Modifier) {
    val white = side == Side.WHITE
    val active = k.toMove == side
    val low = active && k.started && k.ms(side) <= 20_000
    val player = if (side == st.player1Side) "P1" else "P2"
    val time = GameClock.format(k.ms(side))
    Surface(
        color = if (low) MrTokens.SemanticCrimson else if (white) MrTokens.WhiteChip else MrTokens.BlackChip,
        contentColor = if (low) MrTokens.OnAccent else if (white) MrTokens.WhiteChipText else MrTokens.BlackChipText,
        shape = RoundedCornerShape(12.dp),
        border = if (active) BorderStroke(2.5.dp, MrTokens.AccentPrimary) else BorderStroke(1.dp, MrTokens.BorderSubtle),
        modifier = modifier.fillMaxHeight().alpha(if (active || !k.started) 1f else 0.78f).testTag("clock-${side.label}")
            .semantics(mergeDescendants = true) { contentDescription = "${side.label} clock $time" + if (active) ", to move" else "" },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(time, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TNUM, lineHeight = 24.sp), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(
                "$player ${side.label}" + if (hooks.showAccuracy && !st.insightsLocked) " · ${accuracyText(st, side)}" else "",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TNUM, lineHeight = 14.sp), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** What both clocks showed when the game ended. */
@Composable
private fun FinalClocks(k: ClockFace) = Text(
    "${GameClock.format(k.whiteMs)} – ${GameClock.format(k.blackMs)}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TNUM), color = MrTokens.TextSecondary, maxLines = 1, softWrap = false,
)

/**
 * Pre-move prediction bar, in place of the mode bar while a player is choosing a move: tap the
 * quality you expect this move to get. The move strip then shows whether the engine agreed.
 */
@Composable
private fun PredictionBar(st: WorkspaceState, c: WorkspaceController) {
    Row(
        Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Predict", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        for (q in MovePoints.PREDICTABLE) {
            val on = st.prediction == q
            Surface(
                onClick = { c.setPrediction(q) },
                shape = RoundedCornerShape(50),
                color = if (on) Color(q.color) else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (on) Color(MoveQuality.GLYPH_COLOR) else MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, Color(q.color)),
                modifier = Modifier.weight(1f).heightIn(min = 38.dp).semantics { contentDescription = "Predict ${q.label}" + if (on) ", selected" else "" },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(q.symbol, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(q.label, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * Move countdown: "7s" with a draining ring; red in the last seconds, "Time's up" at 0. Before move 6
 * only a quiet "Move 6+" beside a clock says when it starts.
 * A lock shows while the countdown keeps the pieces locked, and trying to move then reads
 * "Wait 7s" for a moment. Reads its own flow, so the per-second tick redraws only this badge. In a tabletop Two Player game it turns to face the player at the top edge on their turn.
 */
@Composable
private fun ThinkTimer(st: WorkspaceState, c: WorkspaceController) {
    val clock by c.think.collectAsState()
    val k = clock ?: return
    if (k.book) {
        val from = com.mrchess.core.learn.ThinkTime.BOOK_MOVES + 1
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Move timer starts at move $from" }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Timer, null, Modifier.size(14.dp), tint = MrTokens.TextSecondary)
            Text(" Move $from+", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TNUM), color = MrTokens.TextSecondary, maxLines = 1, softWrap = false)
        }
        return
    }
    val nudged by c.lockNudge.collectAsState()
    val urgent = k.urgent
    // Steady badge: the colour changes when time runs low, nothing pulses or moves.
    val fg = MrTokens.OnAccent
    Surface(
        shape = RoundedCornerShape(50),
        color = if (urgent) MrTokens.SemanticCrimson else MrTokens.AccentPrimary,
        contentColor = fg,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Move timer, move ${k.moveNumber}" }
            .graphicsLayer { rotationZ = if (st.tabletop && st.topPlayerToMove) 180f else 0f },
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                progress = { k.left / k.total.toFloat() }, modifier = Modifier.size(12.dp), strokeWidth = 2.dp,
                color = fg, trackColor = fg.copy(alpha = 0.2f),
            )
            Spacer(Modifier.width(5.dp))
            if (!k.timeUp) { Icon(Icons.Filled.Lock, "Pieces locked", Modifier.size(12.dp)); Spacer(Modifier.width(3.dp)) }
            Text(
                when {
                    k.timeUp -> "Time's up"
                    nudged -> "Wait ${k.left}s"
                    else -> "${k.left}s"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TNUM), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------- header & strip

/** The game board's top bar: [ShellHeader] with Game Summary at the top of ⋮. */
@Composable
private fun Header(st: WorkspaceState, c: WorkspaceController, menu: List<MenuGroup>) {
    val opening by c.opening.collectAsState()
    ShellHeader(
        opening, st.timeline.currentPly == 0 && com.mrchess.core.review.OpeningBook.isStart(st.position), st.title,
        menu.withMatchRows(buildList {
            add(summaryRow(st, c::openSummary))
            if (st.mode == SessionMode.PLAY_AI) add(MenuRow("Analysis mode", "Play both sides yourself, the bot stays out", Icons.Filled.QueryStats, checked = st.analysisMode) { c.toggleAnalysisMode() })
        }),
    )
}

internal fun summaryRow(st: WorkspaceState, onClick: () -> Unit): MenuRow {
    val errors = Side.entries.sumOf { s -> listOf(MoveQuality.MISTAKE, MoveQuality.BLUNDER).sumOf { st.summary.count(s, it) } }
    return MenuRow("Game Summary", if (errors > 0) "Accuracy and $errors mistakes so far" else "Accuracy, opening and move quality", Icons.Filled.Assessment, onClick = onClick)
}

/**
 * The one top app bar of every board screen (Play Bot, Two Player, Play Online, Import, Review):
 * the ECO code and full opening name of the line on the board, wrapping to a second line, above
 * the session title, then ⋮.
 */
@Composable
internal fun ShellHeader(
    opening: com.mrchess.core.review.OpeningBook.Opening?, atStart: Boolean, title: String,
    menu: List<MenuGroup>, onBack: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = HeaderH).padding(start = if (onBack == null) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        else { com.mrchess.app.ui.theme.MrLogo(28.dp); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f)) {
            val openingText = opening?.name ?: if (atStart) "Starting position" else null
            if (openingText != null) {
                // Full "ECO Name: Variation" across the whole bar, wrapping at word boundaries onto
                // a second line when needed and stepping the font down rather than truncating; the
                // session title only shows underneath while the name fits on one line.
                val full = (opening?.let { "${it.eco} " } ?: "") + openingText
                var lines by remember { mutableStateOf(1) }
                var fontSp by remember(full) { mutableFloatStateOf(14f) }
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.padding(top = 2.dp).size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        full,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSp.sp, lineHeight = (fontSp + 3f).sp), fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        onTextLayout = {
                            lines = it.lineCount
                            if (it.hasVisualOverflow && fontSp > 10f) fontSp -= 1f
                        },
                    )
                }
                if (lines <= 1) Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        OverflowMenu(menu)
    }
}

@Composable
private fun MoveStrip(st: WorkspaceState, c: WorkspaceController, showAccuracy: Boolean) = MoveStrip(st.timeline, showAccuracy, c::goTo)

/** Horizontal move list, shared by every board screen; [onGoTo] null = display only (a live online game). */
@Composable
internal fun MoveStrip(t: com.mrchess.core.rules.GameTimeline, showAccuracy: Boolean, onGoTo: ((Int) -> Unit)?) {
    val list = rememberLazyListState()
    LaunchedEffect(t.currentPly, t.nodes.size) {
        if (t.nodes.isNotEmpty()) list.animateScrollToItem((t.currentPly - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = list,
        modifier = Modifier.fillMaxWidth().height(StripH),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (t.nodes.isEmpty()) item { Text("No moves yet", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        itemsIndexed(t.nodes, key = { i, n -> "$i:${n.uci}" }) { i, node ->
            MovePill(t.moveLabel(i), node.annotation, node.moveQualityBadge, active = i == t.currentPly - 1, showAccuracy, node.prediction) { onGoTo?.invoke(i + 1) }
        }
    }
}

/**
 * One move in the strip, White's or Black's: "2. Nf3 ★". Every class has its badge (Book,
 * Good and Forced included); the badge slot is reserved while the move is still being
 * classified, so pills don't change width when the badge arrives.
 */
@Composable
private fun MovePill(
    label: String, a: com.mrchess.core.review.MoveAnnotation?, quality: MoveQuality?, active: Boolean, showAccuracy: Boolean,
    prediction: MoveQuality? = null, onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        // Colour-coded by classification once the move has one.
        color = when {
            showAccuracy && quality != null -> Color(quality.color).copy(alpha = if (active) 0.38f else 0.14f).compositeOver(MrTokens.BgSurface)
            active -> MaterialTheme.colorScheme.primaryContainer
            else -> MrTokens.BgSurface
        },
        border = BorderStroke(1.dp, when {
            active -> MrTokens.AccentPrimaryLight
            showAccuracy && quality != null -> Color(quality.color).copy(alpha = 0.45f)
            else -> MrTokens.BorderSubtle
        }),
        modifier = Modifier.height(30.dp),
    ) {
        Row(Modifier.padding(start = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TNUM), fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            // Prediction result: 🎯 on a match, ✗ on a miss, the pending tag while classifying.
            if (prediction != null) Text(
                when {
                    a == null -> " ${prediction.symbol}?"
                    a.quality == prediction -> " 🎯"
                    else -> " ✗"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (a != null && a.quality != prediction) MrTokens.SemanticCrimson else MaterialTheme.colorScheme.primary,
            )
            if (!showAccuracy) return@Row
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                if (quality != null) QualityDot(quality, 18.dp)
                else Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50)))
            }
        }
    }
}

// ---------------------------------------------------------------------------- bars

@Composable
private fun ActionBar(st: WorkspaceState, c: WorkspaceController) {
    val t = st.timeline
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // What five 48 dp arrows leave; with very large fonts the short word keeps the label whole.
        val short = maxWidth - 12.dp - 48.dp * 5 < 98.dp * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // As tall as the arrows' icons and captions look, and only as wide as its label.
            GradientButton(onClick = c::requestHint, modifier = Modifier.tourSpot(TourSpot.BEST_MOVE), enabled = !st.gameOver, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), minHeight = 30.dp) {
                Icon(Icons.Filled.Lightbulb, null, Modifier.size(16.dp)); Spacer(Modifier.width(3.dp))
                Text(tr(if (short) "Hint" else "Best move"), maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            NavButton(Icons.Filled.FirstPage, "Start", t.canBack, c::toStart)
            NavButton(Icons.Filled.ChevronLeft, "Back", t.canBack, c::back)
            NavButton(Icons.Filled.ChevronRight, "Next", t.canForward, c::forward)
            NavButton(Icons.Filled.LastPage, "Latest", t.canForward, c::toEnd)
            NavButton(Icons.Filled.SwapVert, "Flip board", true, c::flip)
        }
    }
}

@Composable
private fun GameActionBar(actions: List<BarAction>) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { a ->
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = a.enabled, onClickLabel = a.label, onClick = a.onClick)
                    .alpha(if (a.enabled) 1f else 0.38f).padding(vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(a.icon, null, Modifier.size(22.dp))
                Text(tr(a.label), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun NavButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp).alpha(if (enabled) 1f else 0.38f)) {
        Icon(icon, label)
    }
}

/** The levels of the Level dropdown; the New Game dialog offers every step in between. */
private val BotLevels = listOf(
    DropdownGroup("Beginner", listOf(800, 1100)), DropdownGroup("Club player", listOf(1350, 1500, 1600, 1800)),
    DropdownGroup("Expert", listOf(2000, 2200, 2400)), DropdownGroup("Master", listOf(2600, 2800, 3000, 3200)),
)
private fun botLevel(elo: Int) = if (elo >= 3200) "Full strength" else "Elo $elo"

/** Two Player time controls by speed, as the dropdown and the New Game dialog list them. */
private val ClockChoices: List<DropdownGroup<ClockPreset?>> =
    ClockPreset.entries.groupBy { it.group }.map { (g, l) -> DropdownGroup<ClockPreset?>(g, l) } + DropdownGroup<ClockPreset?>("No clock", listOf(null))
internal fun clockLabel(p: ClockPreset?) = p?.label ?: "Untimed"

/** Until the first move: the bot's level and the move timer, or Two Player's time control and seating, side by side. */
@Composable
private fun GameSetupRow(st: WorkspaceState, c: WorkspaceController, hooks: WorkspaceHooks, setup: GameSetup) {
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (st.mode == SessionMode.PLAY_AI) DropdownSelector(
            "Level", st.elo, if (BotLevels.any { st.elo in it.items }) BotLevels else listOf(DropdownGroup("Your level", listOf(st.elo))) + BotLevels,
            ::botLevel, { elo ->
                val color = if (st.userSide == Side.BLACK) SideChoice.BLACK else SideChoice.WHITE
                c.newGame(color.resolve(), elo)
                hooks.onBotGameStarted(elo, color, true)
            }, Modifier.weight(1f),
        ) else {
            DropdownSelector<ClockPreset?>("Time control", setup.clock, ClockChoices, ::clockLabel, setup.onClock, Modifier.weight(1f))
            DropdownSelector("Seating", st.twoPlayerView, listOf(DropdownGroup(null, TwoPlayerView.entries)), TwoPlayerView::label, setup.onSeating, Modifier.weight(1f), short = TwoPlayerView::short)
        }
        if (st.mode == SessionMode.PLAY_AI) DropdownSelector<TimerPreset?>(
            "Move timer", setup.timer, listOf(DropdownGroup(null, listOf(null)), DropdownGroup("Time per move", TimerPreset.entries)),
            { it?.let { p -> "${p.label} · ${p.detail}" } ?: "Off" }, setup.onTimer, Modifier.weight(1f), short = { it?.label ?: "Off" },
        )
    }
}

@Composable
private fun ModeBar(st: WorkspaceState, c: WorkspaceController, hooks: WorkspaceHooks) {
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        when (st.mode) {
            SessionMode.PLAY_AI -> MrChip(selected = st.analysisMode, onClick = c::toggleAnalysisMode, label = { Text("Analysis mode") })
            SessionMode.TWO_PLAYER -> hooks.onBadges?.let { set ->
                MrChip(selected = hooks.showBadges, onClick = { set(!hooks.showBadges) }, label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hooks.badgesLocked) { Icon(Icons.Filled.Lock, "Premium", Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
                        Text(tr("Move badges"), maxLines = 1)
                    }
                })
            }
            else -> Text("Analysis board", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f).widthIn(min = 8.dp))
        Row(
            Modifier.fillMaxHeight().toggleable(st.liveCoach, role = Role.Switch) { c.toggleLiveCoach() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("Live coach"), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            MrSwitch(checked = st.liveCoach, onCheckedChange = null)
        }
    }
}

// ---------------------------------------------------------------------------- coach card

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoachCard(st: WorkspaceState, c: WorkspaceController, narrator: ChessVoiceNarrator, speaking: Boolean, modifier: Modifier) {
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    val inspectIdx = st.insightIndex?.takeIf { st.inspecting }
    val node = inspectIdx?.let { st.timeline.nodes[it] }
    val hint = st.currentHint
    LaunchedEffect(Unit) { narrator.prepare() }
    Surface(
        color = CardBg, contentColor = CardText, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
            .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
            .alpha((1f - (abs(dx) / 600f) - (dy / 500f)).coerceIn(0.3f, 1f))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (abs(dx) > 160f) c.dismissCard(); dx = 0f },
                    onDragCancel = { dx = 0f },
                ) { _, d -> dx += d }
            },
    ) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 10.dp)) {
            // Header doubles as a swipe-down handle.
            Row(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (dy > 120f) c.dismissCard(); dy = 0f },
                        onDragCancel = { dy = 0f },
                    ) { _, d -> dy = (dy + d).coerceAtLeast(0f) }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val title = when {
                    node != null -> "${node.san} — ${node.moveQualityBadge?.label ?: "analysing…"}"
                    hint != null -> hint.headline
                    else -> "Analysing…"
                }
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 2)
                val evalText = node?.annotation?.evalBeforeWhite?.display() ?: hint?.scoreWhite?.display()
                evalText?.let {
                    Surface(color = MrTokens.BgSurface, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, CardBorder)) {
                        Text(it, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge, color = CardText)
                    }
                }
                val script = when {
                    node?.annotation != null -> ChessVoiceNarrator.script(node.annotation!!, node.san)
                    hint != null -> ChessVoiceNarrator.script(hint, st.position)
                    else -> emptyList()
                }
                IconButton(onClick = { narrator.toggle(script) }, enabled = script.isNotEmpty()) {
                    Icon(if (speaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp, if (speaking) "Stop reading" else "Read aloud", tint = CardText)
                }
                IconButton(onClick = { narrator.stop(); c.dismissCard() }) { Icon(Icons.Filled.Close, "Hide coach", tint = CardText) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(end = 8.dp)) {
                when {
                    node != null -> InsightBody(node.annotation, node.san)
                    hint != null -> HintBody(hint, st.position, onPlay = { c.playUci(it.uci) }, canPlay = st.canMovePieces)
                    else -> Text("The engine is analysing at full strength…", color = CardMuted)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HintBody(e: Explanation, pos: Position, onPlay: (Move) -> Unit, canPlay: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        e.tags.forEach { t -> TagChip(t.label) }
    }
    Spacer(Modifier.height(6.dp))
    e.reasons.filterNot { it.startsWith("Expected continuation") || it.contains("about as good") }.take(3).forEach {
        Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
    }
    Spacer(Modifier.height(6.dp))
    if (e.line.size > 1) Text("Expected continuation: ${e.lineText(pos, 3)}", style = MaterialTheme.typography.bodySmall, color = CardMuted)
    e.alternative?.let { a ->
        val s = if (pos.sideToMove == Side.WHITE) a.score else a.score.negate()
        Text(
            "2nd best: ${a.san} (${s.display()}), " + if (a.deltaCp > 0) "${"%.2f".format(a.deltaCp / 100.0)} worse" else "equal",
            style = MaterialTheme.typography.bodySmall, color = CardMuted,
        )
    }
    if (canPlay) SecondaryButton(onClick = { onPlay(e.move) }) { ButtonLabel("Play ${e.san}") }
}

@Composable
internal fun InsightBody(a: com.mrchess.core.review.MoveAnnotation?, san: String) {
    if (a == null) { Text("Classifying $san…", color = CardMuted); return }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = Color(a.quality.color), shape = RoundedCornerShape(6.dp)) {
            Text("${a.quality.symbol} ${a.quality.label}", color = Color(MoveQuality.GLYPH_COLOR), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("${a.evalBeforeWhite.display()} → ${a.evalAfterWhite.display()}", color = CardMuted, style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(6.dp))
    Text(a.rationale, style = MaterialTheme.typography.bodyMedium)
    a.bestExplanation?.let { b ->
        Spacer(Modifier.height(6.dp))
        Text("Green arrow: ${b.san} (best). Orange arrow: $san (played).", style = MaterialTheme.typography.bodySmall, color = CardMuted)
        if (b.line.size > 1) Text("Best line: ${b.line.take(4).joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = CardMuted)
    }
}

@Composable
private fun TagChip(text: String) {
    Surface(color = MrTokens.tonal(MrTokens.AccentPrimary), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(MrTokens.AccentPrimary)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = CardText, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

// ---------------------------------------------------------------------------- summary

/**
 * Engine Review: the game's header (players, result, opening), then the move classifications
 * from Brilliant to Blunder, then the overall Game Rating and accuracy, then accuracy per phase.
 */
@Composable
internal fun SummaryDialog(st: WorkspaceState, c: WorkspaceController, hooks: WorkspaceHooks, onShare: () -> Unit, onNewGame: () -> Unit, onStartReview: () -> Unit) {
    val sum = st.summary
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    val moves = st.timeline.nodes
    val opening = remember(moves.size, moves.lastOrNull()?.uci) { com.mrchess.core.review.OpeningTracker.ofGame(st.timeline) }
    val close = { c.closeSummary(); if (st.gameOver && st.mode != SessionMode.POST_GAME_REVIEW) hooks.onSummaryLeft() }
    val scroll = rememberScrollState()
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = CardBg, contentColor = CardText, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder), shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = maxH),
        ) {
            Box {
            Column(Modifier.verticalScroll(scroll).padding(16.dp)) {
                // ---- summary header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.QueryStats, null, Modifier.size(20.dp), tint = MrTokens.AccentPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Engine Review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = close) { Icon(Icons.Filled.Close, "Close", tint = CardText) }
                }
                val w = st.timeline.tags["White"] ?: "White"
                val b = st.timeline.tags["Black"] ?: "Black"
                Text("$w vs $b · ${st.timeline.toGame().result.pgn} · ${(moves.size + 1) / 2} moves", color = CardMuted, style = MaterialTheme.typography.bodySmall)
                Surface(color = MrTokens.BgSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(16.dp), tint = MrTokens.BlackSideAccent)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            opening?.let { "Opening: ${it.eco} ${it.name}" } ?: "Opening: not in the book",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (sum.total > 0) QuotaBadge(hooks.quota, Modifier.padding(top = 8.dp))
                if (st.insightsLocked) {
                    LockedCard("Accuracy, move quality and the step-by-step review of this game are locked.", hooks.onUpgrade, Modifier.padding(vertical = 10.dp))
                    SecondaryButton(onNewGame, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); ButtonLabel("New Game") }
                    return@Column
                }
                if (sum.total == 0) { Spacer(Modifier.height(8.dp)); Text("Play some moves first.", color = CardMuted); return@Column }
                if (sum.annotated < sum.total) Text("Analysed ${sum.annotated} of ${sum.total} moves…", color = CardMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))

                // ---- White / Black accuracy, side by side (the headline numbers)
                SectionTitle("Accuracy")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (side in Side.entries) {
                        AccuracyCard(st.timeline.tags[side.label] ?: side.label, side, sum.accuracy(side), Modifier.weight(1f))
                    }
                }

                // ---- move classifications (primary)
                SectionTitle("Move classifications")
                Row {
                    Spacer(Modifier.weight(1.4f))
                    for (side in Side.entries) Text(st.timeline.tags[side.label] ?: side.label, Modifier.weight(1f).padding(end = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                for (q in MoveQuality.SUMMARY) {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1.4f), verticalAlignment = Alignment.CenterVertically) {
                            QualityDot(q, 20.dp)
                            Text("  ${q.label}", fontWeight = FontWeight.SemiBold)
                        }
                        for (side in Side.entries) {
                            val n = sum.count(side, q)
                            val idx = sum.firstIndex[side]?.get(q)
                            Row(
                                Modifier.weight(1f).then(if (n > 0 && idx != null) Modifier.clickable { c.inspect(idx) } else Modifier),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    n.toString(),
                                    color = if (n > 0) MrTokens.readable(Color(q.color)) else CardMuted,
                                    fontWeight = if (n > 0) FontWeight.Bold else FontWeight.Normal,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM),
                                )
                            }
                        }
                    }
                }
                Text("Tap a count to jump to that move.", style = MaterialTheme.typography.bodySmall, color = CardMuted)

                // ---- predictions, when some were made
                val guesses = st.timeline.points
                if (Side.entries.any { guesses[it].guesses > 0 }) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = CardBorder)
                    SectionTitle("Predictions", top = 0.dp)
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("Correct", Modifier.weight(1.4f), color = CardMuted)
                        for (side in Side.entries) Text(guesses[side].let { if (it.guesses == 0) "–" else "${it.correct} of ${it.guesses}" }, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    }
                }

                // ---- game rating
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = CardBorder)
                SectionTitle("Game Rating", top = 0.dp)
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Game Rating", Modifier.weight(1.4f), fontWeight = FontWeight.SemiBold)
                    for (side in Side.entries) RatingPill(sum.gameRating(side, ratingBase(st.timeline, side))?.toString() ?: "–", side, Modifier.weight(1f))
                }
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Accuracy", Modifier.weight(1.4f), color = CardMuted)
                    for (side in Side.entries) RatingPill(sum.accuracy(side)?.let { "%.1f%%".format(it) } ?: "–", side, Modifier.weight(1f))
                }

                // ---- phase accuracy
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = CardBorder)
                SectionTitle("Phase Accuracy", top = 0.dp)
                for (p in GamePhase.entries) {
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label, Modifier.weight(1.4f), color = CardMuted)
                        for (side in Side.entries) {
                            val ph = sum.phase(side, p)
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                if (ph == null) Text("—", color = CardMuted)
                                else { Text("%.1f%% ".format(ph.accuracy), fontWeight = FontWeight.SemiBold); QualityDot(ph.badge, 16.dp) }
                            }
                        }
                    }
                }
                for ((label, badge) in listOf<Pair<String, (Side) -> MoveQuality?>>("Tactics" to sum::tacticsBadge, "Strategy" to sum::strategyBadge)) {
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1.4f), color = CardMuted)
                        for (side in Side.entries) {
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                val q = badge(side)
                                if (q == null) Text("—", color = CardMuted) else { QualityDot(q, 16.dp); Text(" ${q.label}", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); ButtonLabel("Share")
                    }
                    SecondaryButton(onClick = onNewGame, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); ButtonLabel("New Game")
                    }
                }
                Spacer(Modifier.height(8.dp))
                GradientButton(onStartReview, Modifier.fillMaxWidth()) { ButtonLabel("Start Review") }
            }
            ScrollHint(scroll)
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, top: androidx.compose.ui.unit.Dp = 10.dp) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CardMuted,
        modifier = Modifier.padding(top = top, bottom = 4.dp))
}

@Composable
internal fun QualityDot(q: MoveQuality, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).background(Color(q.color), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
        // Sized by the dot, not by the phone's font size, and with its own line height: the symbol stays centred.
        val glyph = with(LocalDensity.current) { (size * 0.5f).toSp() }
        Text(q.symbol, color = Color(MoveQuality.GLYPH_COLOR), fontSize = glyph, lineHeight = glyph * 1.2f, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** White or dark rounded badge for ratings and accuracies. */
@Composable
private fun RatingPill(text: String, side: Side, modifier: Modifier) {
    Box(modifier) {
        Surface(
            color = if (side == Side.WHITE) MrTokens.WhiteChip else MrTokens.BlackChip,
            contentColor = if (side == Side.WHITE) MrTokens.WhiteChipText else MrTokens.BlackChipText,
            shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CardBorder),
        ) { Text(text, fontWeight = FontWeight.Bold, style = LocalTextStyle.current.copy(fontFeatureSettings = TNUM), modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) }
    }
}

/**
 * Headline accuracy for one side: big tabular percentage over a rounded progress bar, near white
 * for White and pastel blue for Black.
 */
@Composable
internal fun AccuracyCard(name: String, side: Side, accuracy: Double?, modifier: Modifier = Modifier) {
    val accent = if (side == Side.WHITE) MrTokens.WhiteSideAccent else MrTokens.BlackSideAccent
    Surface(
        color = Color.Transparent, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(Modifier.background(MrTokens.CardGradient).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(if (side == Side.WHITE) MrTokens.WhiteChip else MrTokens.BlackChip, RoundedCornerShape(3.dp)).border(1.dp, accent, RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(6.dp))
                Text("${side.label} accuracy", style = MaterialTheme.typography.labelMedium, color = MrTokens.TextSecondary, maxLines = 1)
            }
            Text(name, style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                accuracy?.let { "%.1f%%".format(it) } ?: "–",
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM),
                fontWeight = FontWeight.Bold, color = accent,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ((accuracy ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = accent, trackColor = accent.copy(alpha = 0.15f), strokeCap = StrokeCap.Round, gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

/** A side's known rating: an Elo tag, or the engine strength in an "Engine 2400" (before 1.9: "Stockfish 2400") player name. */
private fun knownElo(t: com.mrchess.core.rules.GameTimeline, side: Side): Int? {
    t.tags["${side.label}Elo"]?.toIntOrNull()?.let { return it }
    val name = t.tags[side.label] ?: return null
    if (!name.startsWith("Engine") && !name.startsWith("Stockfish")) return null
    return Regex("\\d{3,4}").find(name)?.value?.toIntOrNull() ?: 3200
}

/** Base for the game rating: the opponent's rating when known, else this side's own, else 1500. */
internal fun ratingBase(t: com.mrchess.core.rules.GameTimeline, side: Side): Int = knownElo(t, side.opposite) ?: knownElo(t, side) ?: 1500

/** Plain-text review for the Android share sheet. */
internal fun shareText(st: WorkspaceState): String {
    val sum = st.summary
    val t = st.timeline
    val w = t.tags["White"] ?: "White"
    val b = t.tags["Black"] ?: "Black"
    return buildString {
        appendLine("Mr. Chess · Engine Review")
        appendLine("$w vs $b · ${t.toGame().result.pgn}")
        com.mrchess.core.review.OpeningTracker.ofGame(t)?.let { appendLine("Opening: ${it.eco} ${it.name}") }
        appendLine("Accuracy: $w ${sum.accuracyWhite?.let { "%.1f%%".format(it) } ?: "–"} · $b ${sum.accuracyBlack?.let { "%.1f%%".format(it) } ?: "–"}")
        appendLine("Game rating: $w ${sum.gameRating(Side.WHITE, ratingBase(t, Side.WHITE)) ?: "–"} · $b ${sum.gameRating(Side.BLACK, ratingBase(t, Side.BLACK)) ?: "–"}")
        for (q in MoveQuality.SUMMARY) {
            val nw = sum.count(Side.WHITE, q); val nb = sum.count(Side.BLACK, q)
            if (nw + nb > 0) appendLine("${q.symbol} ${q.label}: $nw / $nb")
        }
        appendLine()
        append(t.toGame().toPgn())
    }
}

// ---------------------------------------------------------------------------- dialogs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewGameDialog(initialElo: Int, initialColor: SideChoice, onDismiss: () -> Unit, onStart: (SideChoice, Int, Boolean) -> Unit) {
    var elo by remember { mutableIntStateOf(initialElo) }
    var color by remember { mutableStateOf(initialColor) }
    var saveDefault by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New game") },
        text = {
            // Scrolls on short screens / large fonts so Start Match and Cancel always stay visible.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Opponent: ${WorkspaceController.eloLabel(elo)}")
                Slider(value = elo.toFloat(), onValueChange = { elo = (it / 50).roundToInt() * 50 }, valueRange = 800f..3200f, steps = (3200 - 800) / 50 - 1)
                Text("Slide fully right for the full-strength engine (3200+).", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth().clickable { saveDefault = !saveDefault }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = saveDefault, onCheckedChange = { saveDefault = it })
                    Text("Set as default Elo level and colour", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text("You play", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SideChoice.entries.forEach { ch ->
                        MrChip(color == ch, { color = ch }, { Text(ch.label.removePrefix("Play "), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }, Modifier.weight(1f).heightIn(min = 48.dp))
                    }
                }
            }
        },
        confirmButton = {
            val start = com.mrchess.app.ui.theme.rememberDebounced { onStart(color, elo, saveDefault) }
            GradientButton(onClick = start) { ButtonLabel("Start Match") }
        },
        dismissButton = { SecondaryButton(onClick = onDismiss) { ButtonLabel("Cancel") } },
    )
}

/** 2 Player: which colour Player 1 (bottom edge) plays. */
@Composable
fun TwoPlayerNewGameDialog(current: SideChoice, clock: ClockPreset?, onDismiss: () -> Unit, onStart: (SideChoice, ClockPreset?) -> Unit) {
    var color by remember { mutableStateOf(current) }
    var time by remember { mutableStateOf(clock) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New 2 Player game") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("Time control"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                DropdownSelector<ClockPreset?>("Time control", time, ClockChoices, ::clockLabel, { time = it }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Player 1 sits at the bottom edge. Player 2 sits opposite.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                SideChoice.entries.forEach { ch ->
                    Row(Modifier.fillMaxWidth().clickable { color = ch }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = color == ch, onClick = { color = ch })
                        Column {
                            Text(ch.label, fontWeight = FontWeight.SemiBold)
                            Text(
                                when (ch) {
                                    SideChoice.WHITE -> "Player 1 = White (bottom), Player 2 = Black (top)"
                                    SideChoice.BLACK -> "Player 1 = Black (bottom), Player 2 = White (top)"
                                    SideChoice.RANDOM -> "50/50 coin toss"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val start = com.mrchess.app.ui.theme.rememberDebounced { onStart(color, time) }
            GradientButton(onClick = start) { ButtonLabel("Start Match") }
        },
        dismissButton = { SecondaryButton(onClick = onDismiss) { ButtonLabel("Cancel") } },
    )
}

@Composable
fun PromotionDialog(side: Side, onChoose: (PieceType?) -> Unit) {
    AlertDialog(
        onDismissRequest = { onChoose(null) },
        title = { Text("Promote to") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { t ->
                    SecondaryButton(onClick = { onChoose(t) }, contentPadding = com.mrchess.app.ui.theme.TightButtonPadding, modifier = Modifier.weight(1f)) {
                        Text(Piece(t, side).glyph.toString() + "︎", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Suppress("unused")
private fun strengthLabel(elo: Int) = EngineStrength.fromElo(elo).label
