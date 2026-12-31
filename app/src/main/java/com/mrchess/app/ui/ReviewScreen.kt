package com.mrchess.app.ui

import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.ButtonLabel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Share
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonKind
import com.mrchess.app.ui.theme.TightButtonPadding
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrchess.app.audio.ChessVoiceNarrator
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.tabular
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val AUTO_STEP_MS = 1_200L

/** The engine's best line, stepped on the review board without touching the game. */
private class LinePreview(val positions: List<Position>, val moves: List<Move>, val sans: List<String>)

private fun linePreview(t: GameTimeline, index: Int): LinePreview? {
    val line = t.nodes.getOrNull(index)?.annotation?.bestExplanation?.line?.take(8) ?: return null
    val positions = mutableListOf(t.positionAt(index))
    val moves = mutableListOf<Move>()
    for (san in line) {
        val m = runCatching { positions.last().parseSan(san) }.getOrNull() ?: break
        moves += m
        positions += positions.last().play(m)
    }
    return if (moves.isEmpty()) null else LinePreview(positions, moves, line.take(moves.size))
}

/** "Retry Move": the position before the move, played again on the side; the game itself never changes. */
private data class Retry(val index: Int, val position: Position, val selected: Int? = null, val solved: Boolean = false, val message: String = "Find a better move.")

/**
 * Game Review in the shared [BoardScaffold]: the board with its eval bar, badge and arrows, the
 * verdict above it, and a scrolling panel under it with the insight, the win-probability graph, the
 * classification grid and the accuracy card, over a docked playback bar.
 */
@Composable
fun ReviewScreen(
    st: WorkspaceState, c: WorkspaceController, narrator: ChessVoiceNarrator, speaking: Boolean,
    menu: List<MenuGroup>, hooks: WorkspaceHooks,
) {
    val t = st.timeline
    val index = t.currentPly - 1
    val node = t.nodes.getOrNull(index)
    val note = node?.annotation
    val opening by c.opening.collectAsState()
    val eval by c.evalBar.collectAsState()
    var auto by remember { mutableStateOf(false) }
    var preview by remember(t.currentPly, t.nodes.size) { mutableStateOf<LinePreview?>(null) }
    var step by remember(preview) { mutableIntStateOf(0) }
    var retry by remember(t.currentPly, t.nodes.size) { mutableStateOf<Retry?>(null) }
    val scope = rememberCoroutineScope()
    val panel = remember { PanelState() }

    /** Shows [ply] on the board; the panel folds down so the board is in view. */
    fun go(ply: Int) { auto = false; narrator.stop(); c.goTo(ply); scope.launch { panel.collapse() } }

    // Back leaves the side board first, then the review (MainActivity's handler).
    BackHandler(enabled = preview != null || retry != null) { preview = null; retry = null }
    LaunchedEffect(auto, t.currentPly) {
        if (!auto) return@LaunchedEffect
        if (!t.canForward) { auto = false; return@LaunchedEffect }
        delay(AUTO_STEP_MS)
        c.forward()
    }
    LaunchedEffect(preview) {
        val p = preview ?: return@LaunchedEffect
        while (step < p.moves.size) { delay(850); if (step < p.moves.size) step++ }
    }
    val own = listOf(
        summaryRow(st, c::openSummary),
        MenuRow("Best move in this position", "The engine's choice and why", Icons.Filled.Lightbulb) { if (!st.gameOver) { auto = false; c.requestHint() } },
        MenuRow("Share review", "Accuracy, move quality and the PGN", Icons.Filled.Share) { hooks.onShare(shareText(st)) },
    )
    BoardScaffold(
        header = { ShellHeader(opening, t.currentPly == 0, st.title, menu.withMatchRows(own), onBack = hooks.onClose) },
        above = {
            MoveStrip(t, hooks.showAccuracy, ::go)
            Spacer(Modifier.weight(1f))
            ScoreRow(st, showAccuracy = true, hooks.onUpgrade) {
                Text(reviewStatus(st), style = MaterialTheme.typography.labelSmall, color = MrTokens.AccentPrimaryLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Verdict(st, narrator, speaking)
        },
        meter = { EvalBar(eval.toDouble(), st.flipped, Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 4.dp).height(5.dp)) },
        panelState = panel,
        panel = {
            if (st.insightsLocked) LockedCard("Accuracy, move quality and the engine's explanations of this game are locked.", hooks.onUpgrade, Modifier.padding(12.dp))
            else InsightCard(
                st, retry, preview, step,
                canShowLine = note?.bestExplanation != null,
                onShowLine = { auto = false; retry = null; preview = if (preview == null) linePreview(t, index) else null; scope.launch { panel.collapse() } },
                onRetry = {
                    auto = false; preview = null
                    retry = if (retry == null) Retry(index, t.positionAt(index)) else null
                    scope.launch { panel.collapse() }
                },
                onReveal = {
                    val r = retry; val best = note?.bestMoveUci?.let { Move.fromUci(it) }
                    if (r != null && best != null) retry = r.copy(position = t.positionAt(r.index).play(best), selected = null, solved = true, message = "The best move was ${note.bestMoveSan}.")
                },
                onStart = { go(1) },
                onPlayHint = { c.playUci(it.uci) },
            )
            if (!st.insightsLocked) {
                WinGraph(t) { ply -> auto = false; c.goTo(ply) }
                ClassificationGrid(st, ::go)
                AccuracyHero(st)
            }
            Spacer(Modifier.height(12.dp))
        },
        footer = {
            val p = preview
            fun fold() { scope.launch { panel.collapse() } }
            PlaybackBar(
                canBack = if (p != null) step > 0 else t.canBack,
                canForward = if (p != null) step < p.moves.size else t.canForward,
                auto = auto,
                onFirst = { if (p != null) step = 0 else go(0) },
                onBack = { fold(); if (p != null) step-- else { auto = false; c.back() } },
                onAuto = {
                    fold(); preview = null; retry = null
                    if (!auto && !t.canForward) c.toStart()
                    auto = !auto
                },
                onForward = { fold(); if (p != null) step++ else { auto = false; c.forward() } },
                onLast = { fold(); if (p != null) step = p.moves.size else { auto = false; c.toEnd() } },
                onFlip = c::flip,
                onSummary = { auto = false; c.openSummary() },
            )
        },
    ) { ReviewBoard(st, c, hooks, preview, step, retry) { retry = it } }

    if (st.showSummary) SummaryDialog(
        st, c, hooks,
        onShare = { hooks.onShare(shareText(st)) },
        onNewGame = { c.closeSummary(); hooks.onNewGameElsewhere() },
        onStartReview = c::startReview,
    )
    st.pendingPromotion?.let { PromotionDialog(st.position.sideToMove, c::choosePromotion) }
    st.error?.let { err -> AlertDialog(onDismissRequest = c::clearError, confirmButton = { GradientButton(onClick = c::clearError) { ButtonLabel("OK") } }, text = { Text(err) }) }
}

// ---------------------------------------------------------------------------- accuracy card

private fun reviewStatus(st: WorkspaceState): String {
    val sum = st.summary
    val t = st.timeline
    return when {
        sum.total == 0 -> "No moves"
        sum.annotated < sum.total -> "Analysing ${sum.annotated}/${sum.total}…"
        t.tags["Result"].let { it == null || it == "*" } && t.result == com.mrchess.core.rules.GameResult.ONGOING -> "Unfinished game"
        else -> "Result ${t.toGame().result.pgn}"
    }
}

/** White against Black at a glance: accuracy and the game's rating estimate. */
@Composable
private fun AccuracyHero(st: WorkspaceState) {
    Surface(
        color = Color.Transparent, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MrTokens.BorderSubtle),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(Modifier.background(MrTokens.CardGradient).padding(12.dp)) {
            Text("Accuracy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (side in Side.entries) HeroSide(st, side, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroSide(st: WorkspaceState, side: Side, modifier: Modifier) {
    val white = side == Side.WHITE
    val accent = if (white) MrTokens.WhiteSideAccent else MrTokens.BlackSideAccent
    val name = st.timeline.tags[side.label] ?: side.label
    val acc = st.summary.accuracy(side)
    val rating = st.summary.gameRating(side, ratingBase(st.timeline, side))
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(if (white) MrTokens.WhiteChip else MrTokens.BlackChip).border(1.5.dp, accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("♚\uFE0E", fontSize = 18.sp, color = if (white) MrTokens.WhiteChipText else MrTokens.BlackChipText) }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(side.label, style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted, maxLines = 1)
            }
        }
        Text(acc?.let { "%.1f%%".format(it) } ?: "–", style = MaterialTheme.typography.headlineSmall.tabular(), fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        LinearProgressIndicator(
            progress = { ((acc ?: 0.0) / 100).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(5.dp),
            color = accent, trackColor = accent.copy(alpha = 0.15f), gapSize = 0.dp, drawStopIndicator = {},
        )
        Spacer(Modifier.height(6.dp))
        HeroBadge(rating?.let { "Game rating ≈ $it" } ?: "Game rating –", "${side.label} rating estimate for this game", Modifier.fillMaxWidth())
    }
}

@Composable
private fun HeroBadge(text: String, description: String, modifier: Modifier) {
    Surface(color = MrTokens.BgElevated, shape = RoundedCornerShape(8.dp), modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Text(text, style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
    }
}

// ---------------------------------------------------------------------------- board

@Composable
private fun ReviewBoard(
    st: WorkspaceState, c: WorkspaceController, hooks: WorkspaceHooks,
    preview: LinePreview?, step: Int, retry: Retry?, onRetry: (Retry) -> Unit,
) {
    val t = st.timeline
    val node = t.currentNode
    val note = node?.annotation
    val hint = st.currentHint?.takeIf { st.cardOpen || st.liveCoach }
    fun move(uci: String?) = uci?.let { runCatching { Move.fromUci(it) }.getOrNull() }
    val mod = Modifier.fillMaxSize()
    when {
        preview != null -> ChessBoard(preview.positions[step.coerceIn(0, preview.moves.size)], mod, st.flipped, lastMove = preview.moves.getOrNull(step - 1), arrow = preview.moves.getOrNull(step))
        retry != null -> {
            val now by rememberUpdatedState(retry)
            ChessBoard(
                retry.position, mod, st.flipped, selected = retry.selected,
                targets = retry.selected?.let { s -> retry.position.legalMoves().filter { it.from == s }.map { it.to }.toSet() }.orEmpty(),
                onTap = if (retry.solved) null else ({ sq -> onRetry(tapRetry(now, sq, t)) }),
            )
        }
        else -> ChessBoard(
            st.position, mod, st.flipped, lastMove = node?.move, selected = st.selected, targets = st.targets,
            // Green: the engine's move. Orange: the move played, when it was a different one.
            arrow = if (hint != null) hint.move else move(note?.bestMoveUci),
            altArrow = if (hint == null && note?.bestMoveUci != null && note.bestMoveUci != node.uci) node.move else null,
            badges = if (hooks.showAccuracy && node != null && note != null) listOf(node.move.to to note.quality) else emptyList(),
            onTap = c::onSquareTap,
        )
    }
}

/** One tap in "Retry Move": pick a piece up or try a move; only the engine's move solves it. */
private fun tapRetry(r: Retry, sq: Int, t: GameTimeline): Retry {
    val node = t.nodes.getOrNull(r.index) ?: return r
    val note = node.annotation ?: return r
    val options = r.position.legalMoves().filter { it.from == r.selected && it.to == sq }
    if (options.isEmpty()) {
        val p = r.position[sq]
        return r.copy(selected = if (p != null && p.side == r.position.sideToMove && r.selected != sq) sq else null)
    }
    val m = options.firstOrNull { it.uci == note.bestMoveUci } ?: options.firstOrNull { it.promotion == PieceType.QUEEN } ?: options.first()
    val san = r.position.toSan(m)
    return when (m.uci) {
        note.bestMoveUci -> r.copy(position = r.position.play(m), selected = null, solved = true, message = "Correct! $san is the best move.")
        node.uci -> r.copy(selected = null, message = "$san is what was played. Look for something better.")
        else -> r.copy(selected = null, message = "$san is not the best move. Try again.")
    }
}

// ---------------------------------------------------------------------------- insight card

/** One line right above the board: the move's class, what the evaluation did, and the voice. */
@Composable
private fun Verdict(st: WorkspaceState, narrator: ChessVoiceNarrator, speaking: Boolean) {
    val node = st.timeline.currentNode
    val note = node?.annotation
    val accent = note?.let { Color(it.quality.color) } ?: MrTokens.AccentPrimary
    LaunchedEffect(Unit) { narrator.prepare() }
    Surface(
        color = accent.copy(alpha = 0.10f).compositeOver(MrTokens.BgSurface), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(40.dp),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (note != null) { QualityDot(note.quality, 24.dp); Spacer(Modifier.width(8.dp)) }
            Text(
                when {
                    node == null -> if (st.timeline.nodes.isEmpty()) "This game has no moves." else "Press Next to go through the game"
                    note == null -> "${node.san} · analysing…"
                    else -> "${node.san} is ${article(note.quality)}"
                },
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (note != null) {
                Text("${note.evalBeforeWhite.display()} → ${note.evalAfterWhite.display()}", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                IconButton(onClick = { narrator.toggle(ChessVoiceNarrator.script(note, node.san)) }, modifier = Modifier.size(40.dp)) {
                    Icon(if (speaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp, if (speaking) "Stop reading" else "Read aloud")
                }
            }
        }
    }
}

@Composable
private fun InsightCard(
    st: WorkspaceState, retry: Retry?, preview: LinePreview?, step: Int,
    canShowLine: Boolean, onShowLine: () -> Unit, onRetry: () -> Unit, onReveal: () -> Unit, onStart: () -> Unit, onPlayHint: (Move) -> Unit,
) {
    val node = st.timeline.currentNode
    val note = node?.annotation
    val hint = st.currentHint?.takeIf { st.cardOpen || st.liveCoach }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            // First, so the buttons are whole above the playback bar on every phone; the text below may scroll.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    node == null -> InsightButton("Start Review", Icons.Filled.PlayArrow, st.timeline.nodes.isNotEmpty(), Modifier.weight(1f), onStart)
                    retry != null -> {
                        InsightButton("Show answer", Icons.Filled.Route, !retry.solved, Modifier.weight(1f), onReveal)
                        InsightButton("Back to game", Icons.Filled.Replay, true, Modifier.weight(1f), onRetry)
                    }
                    else -> {
                        InsightButton(if (preview != null) "Back to game" else "Show Best Line", Icons.Filled.Route, preview != null || canShowLine, Modifier.weight(1f), onShowLine)
                        InsightButton("Retry Move", Icons.Filled.Replay, note?.bestMoveUci != null && note.bestMoveUci != node.uci, Modifier.weight(1f), onRetry)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                retry != null -> Text(retry.message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (retry.solved) MrTokens.SemanticEmerald else MrTokens.TextPrimary)
                preview != null -> Text(
                    "Best line: " + preview.sans.mapIndexed { i, s -> if (i == step - 1) "[$s]" else s }.joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                )
                node == null -> Text(
                    if (st.timeline.nodes.isEmpty()) "This game has no moves." else "Tap a move above or a point on the graph to see what the engine thinks of it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                note == null -> Text("The engine is still looking at this move.", style = MaterialTheme.typography.bodyMedium)
                else -> Text(note.rationale, style = MaterialTheme.typography.bodyMedium)
            }
            if (retry == null && preview == null && (hint != null || (st.hintLoading && st.cardOpen))) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MrTokens.BorderSubtle)
                if (hint == null) Text("Looking for the best move here…", style = MaterialTheme.typography.bodySmall)
                else {
                    Text(hint.headline, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    HintBody(hint, st.position, onPlay = onPlayHint, canPlay = st.canMovePieces)
                }
            }
    }
}

/** "a mistake", "the best move": the classification as a sentence ending. */
internal fun article(q: MoveQuality): String = when (q) {
    MoveQuality.BEST -> "the best move"
    MoveQuality.BOOK -> "a book move"
    MoveQuality.FORCED -> "forced"
    MoveQuality.EXCELLENT -> "excellent"
    MoveQuality.INACCURACY -> "an inaccuracy"
    MoveQuality.MISTAKE, MoveQuality.MISS, MoveQuality.BLUNDER -> "a ${q.label.lowercase()}"
    else -> "${q.label.lowercase()}"
}

@Composable
private fun InsightButton(label: String, icon: ImageVector, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    GradientButton(onClick, modifier, enabled, if (label == "Retry Move" || label == "Back to game") ButtonKind.SECONDARY else ButtonKind.PRIMARY, contentPadding = TightButtonPadding) {
        // Two buttons share a 360 dp row: with large fonts the words matter more than the icon.
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f) { Icon(icon, null, Modifier.size(17.dp)); Spacer(Modifier.width(ButtonIconGap)) }
        ButtonLabel(label)
    }
}

// ---------------------------------------------------------------------------- graph

/** White's winning chances over the game, with a coloured dot on every notable move; tap or drag to jump. */
@Composable
private fun WinGraph(t: GameTimeline, onGoTo: (Int) -> Unit) {
    if (t.nodes.isEmpty()) return
    val values = remember(t.nodes) {
        var last = 0f
        listOf(0f) + t.nodes.map { n -> n.evalScore?.winningChances?.toFloat()?.also { last = it } ?: last }
    }
    val goTo by rememberUpdatedState(onGoTo)
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Win probability", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val w = ((values[t.currentPly.coerceIn(values.indices)] + 1f) * 50).roundToInt()
            Text("White $w% · Black ${100 - w}%", style = MaterialTheme.typography.labelMedium.tabular(), color = MrTokens.TextSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(10.dp)).background(MrTokens.EvalBlack)
                .semantics { contentDescription = "Win probability graph, tap to jump to a move" }
                .pointerInput(values.size) {
                    fun ply(x: Float) = (x / size.width * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)
                    detectTapGestures { goTo(ply(it.x)) }
                }
                .pointerInput(values.size) {
                    detectHorizontalDragGestures { ch, _ -> ch.consume(); goTo((ch.position.x / size.width * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)) }
                },
        ) {
            val n = values.size - 1
            fun at(i: Int) = Offset(size.width * i / n, size.height * (1f - (values[i] + 1f) / 2f))
            val line = Path().apply { moveTo(0f, at(0).y); for (i in 1..n) lineTo(at(i).x, at(i).y) }
            val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(area, MrTokens.WhiteChip.copy(alpha = 0.88f))
            drawPath(line, MrTokens.AccentPrimary, style = Stroke(2.dp.toPx()))
            drawLine(MrTokens.TextMuted.copy(alpha = 0.6f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
            t.nodes.forEachIndexed { i, node ->
                val q = node.annotation?.quality ?: return@forEachIndexed
                if (q.isError || q == MoveQuality.BRILLIANT || q == MoveQuality.GREAT) {
                    val p = at(i + 1).let { Offset(it.x.coerceIn(5.dp.toPx(), size.width - 5.dp.toPx()), it.y.coerceIn(5.dp.toPx(), size.height - 5.dp.toPx())) }
                    drawCircle(MrTokens.BgCanvas, 5.dp.toPx(), p); drawCircle(Color(q.color), 3.8.dp.toPx(), p)
                }
            }
            val cur = at(t.currentPly.coerceIn(0, n))
            val x = cur.x.coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawRect(MrTokens.AccentPrimary, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

// ---------------------------------------------------------------------------- classification grid

/** Icon, gap and the longest label ("Inaccuracy"). */
private val ClassBlockW = 116.dp

/** Every class with White's and Black's counts; tapping a count steps through those moves. */
@Composable
private fun ClassificationGrid(st: WorkspaceState, onGoTo: (Int) -> Unit) {
    val t = st.timeline
    if (t.nodes.isEmpty()) return
    val sum = st.summary
    fun next(side: Side, q: MoveQuality): Int? {
        val hits = t.nodes.indices.filter { t.nodes[it].mover == side && t.nodes[it].annotation?.quality == q }.map { it + 1 }
        return hits.firstOrNull { it > t.currentPly } ?: hits.firstOrNull()
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("White", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(72.dp), maxLines = 1)
            Text("Moves", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("Black", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(72.dp), maxLines = 1)
        }
        for (q in MoveQuality.SUMMARY) {
            val color = Color(q.color)
            val star = q == MoveQuality.BRILLIANT
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = if (star) 0.22f else 0.08f))
                    .then(if (star) Modifier.border(1.5.dp, color, RoundedCornerShape(10.dp)) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CountCell(sum.count(Side.WHITE, q), "White", q, color) { next(Side.WHITE, q)?.let(onGoTo) }
                // One block of the same width in every row, so the icons stand in a straight column
                // whatever the label's length (each row used to centre its own icon and label).
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Row(Modifier.width(ClassBlockW * LocalDensity.current.fontScale.coerceAtLeast(1f)), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.testTag("classIcon")) { QualityDot(q, 22.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(q.label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (star) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    }
                }
                CountCell(sum.count(Side.BLACK, q), "Black", q, color) { next(Side.BLACK, q)?.let(onGoTo) }
            }
        }
        Text("Tap a count to step through those moves.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextMuted)
    }
}

@Composable
private fun CountCell(n: Int, side: String, q: MoveQuality, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.width(72.dp).heightIn(min = 40.dp).clickable(enabled = n > 0, onClickLabel = "Next ${q.label} by $side", onClick = onClick)
            .semantics { contentDescription = "$side: $n ${q.label}" },
        contentAlignment = Alignment.Center,
    ) { Text(n.toString(), style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Bold, color = if (n > 0) MrTokens.readable(color) else MrTokens.TextMuted) }
}

// ---------------------------------------------------------------------------- playback bar

@Composable
private fun PlaybackBar(
    canBack: Boolean, canForward: Boolean, auto: Boolean, onFirst: () -> Unit, onBack: () -> Unit, onAuto: () -> Unit,
    onForward: () -> Unit, onLast: () -> Unit, onFlip: () -> Unit, onSummary: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().background(MrTokens.BgNavSurface).heightIn(min = 52.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        PlaybackButton(Icons.Filled.FirstPage, "Start", canBack, Modifier.weight(1f), onFirst)
        PlaybackButton(Icons.Filled.ChevronLeft, "Back", canBack, Modifier.weight(1f), onBack)
        PlaybackButton(if (auto) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (auto) "Stop" else "Auto", true, Modifier.weight(1f), onAuto)
        PlaybackButton(Icons.Filled.ChevronRight, "Next", canForward, Modifier.weight(1f), onForward)
        PlaybackButton(Icons.Filled.LastPage, "End", canForward, Modifier.weight(1f), onLast)
        PlaybackButton(Icons.Filled.SwapVert, "Flip", true, Modifier.weight(1f), onFlip)
        PlaybackButton(Icons.Filled.Assessment, "Summary", true, Modifier.weight(1.35f), onSummary)
    }
}

@Composable
private fun PlaybackButton(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClickLabel = label, onClick = onClick).alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Text(tr(label), fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false)
    }
}
