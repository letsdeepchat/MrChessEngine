package com.mrchess.app.ui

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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import com.mrchess.core.review.MovePoints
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
 * Game Review: accuracy comparison, the board with its side eval bar, badge and arrows, the coach's
 * insight card, the win-probability graph and the classification grid, over a docked playback bar.
 */
@Composable
fun ReviewScreen(
    st: WorkspaceState, c: WorkspaceController, narrator: ChessVoiceNarrator, speaking: Boolean,
    menu: List<HeaderAction>, hooks: WorkspaceHooks,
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
    val scroll = rememberScrollState()
    var heroHeight by remember { mutableIntStateOf(0) }
    val reduced = rememberReducedMotion()

    fun go(ply: Int) { auto = false; narrator.stop(); c.goTo(ply) }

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
    // Stepping through moves keeps the board in view: the accuracy card scrolls away above it.
    LaunchedEffect(t.currentPly) {
        if (t.currentPly > 0 && scroll.value < heroHeight) if (reduced) scroll.scrollTo(heroHeight) else scroll.animateScrollTo(heroHeight)
    }

    val own = buildList {
        add(HeaderAction("Game Summary", onClick = c::openSummary))
        add(HeaderAction("Best move in this position") { if (!st.gameOver) { auto = false; c.requestHint() } })
        add(HeaderAction("Live coach", checked = st.liveCoach) { c.toggleLiveCoach() })
        add(HeaderAction("Share review") { hooks.onShare(shareText(st)) })
    }
    Column(Modifier.fillMaxSize()) {
        ShellHeader(opening, t.currentPly == 0, st.title, own, menu, onBack = hooks.onClose)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // The whole board fits between the strip and the playback bar, whatever the window.
            val boardMax = maxOf(minOf(maxWidth - 24.dp, maxHeight - StripH - 8.dp), 160.dp)
            Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.onSizeChanged { heroHeight = it.height }) { AccuracyHero(st) }
                MoveStrip(t, hooks.showAccuracy, ::go)
                ReviewBoard(st, c, hooks, boardMax, eval, preview, step, retry) { retry = it }
                InsightCard(
                    st, narrator, speaking, retry, preview, step,
                    canShowLine = note?.bestExplanation != null,
                    onShowLine = { auto = false; retry = null; preview = if (preview == null) linePreview(t, index) else null },
                    onRetry = {
                        auto = false; preview = null
                        retry = if (retry == null) Retry(index, t.positionAt(index)) else null
                    },
                    onReveal = {
                        val r = retry; val best = note?.bestMoveUci?.let { Move.fromUci(it) }
                        if (r != null && best != null) retry = r.copy(position = t.positionAt(r.index).play(best), selected = null, solved = true, message = "The best move was ${note.bestMoveSan}.")
                    },
                    onStart = { go(1) },
                    onPlayHint = { c.playUci(it.uci) },
                )
                WinGraph(t, ::go)
                ClassificationGrid(st, ::go)
                Spacer(Modifier.height(12.dp))
            }
        }
        HorizontalDivider(color = MrTokens.BorderSubtle)
        val p = preview
        PlaybackBar(
            canBack = if (p != null) step > 0 else t.canBack,
            canForward = if (p != null) step < p.moves.size else t.canForward,
            auto = auto,
            onFirst = { if (p != null) step = 0 else go(0) },
            onBack = { if (p != null) step-- else { auto = false; c.back() } },
            onAuto = {
                preview = null; retry = null
                if (!auto && !t.canForward) c.toStart()
                auto = !auto
            },
            onForward = { if (p != null) step++ else { auto = false; c.forward() } },
            onLast = { if (p != null) step = p.moves.size else { auto = false; c.toEnd() } },
            onFlip = c::flip,
            onSummary = { auto = false; c.openSummary() },
        )
    }

    if (st.showSummary) SummaryDialog(
        st, c,
        onShare = { hooks.onShare(shareText(st)) },
        onNewGame = { c.closeSummary(); hooks.onNewGameElsewhere() },
        onStartReview = c::startReview,
    )
    st.pendingPromotion?.let { PromotionDialog(st.position.sideToMove, c::choosePromotion) }
    st.error?.let { err -> AlertDialog(onDismissRequest = c::clearError, confirmButton = { TextButton(onClick = c::clearError) { Text("OK") } }, text = { Text(err) }) }
}

// ---------------------------------------------------------------------------- accuracy card

/** White against Black at a glance: accuracy, move points and the game's rating estimate. */
@Composable
private fun AccuracyHero(st: WorkspaceState) {
    val sum = st.summary
    val t = st.timeline
    Surface(
        color = Color.Transparent, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MrTokens.BorderSubtle),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(Modifier.background(MrTokens.CardGradient).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Game Review", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                Text(
                    when {
                        sum.total == 0 -> "No moves"
                        sum.annotated < sum.total -> "Engine Review ${sum.annotated}/${sum.total}…"
                        t.tags["Result"].let { it == null || it == "*" } && t.result == com.mrchess.core.rules.GameResult.ONGOING -> "Engine Review · unfinished"
                        else -> "Engine Review · ${t.toGame().result.pgn}"
                    },
                    style = MaterialTheme.typography.labelSmall, color = MrTokens.AccentPrimaryLight, maxLines = 1,
                )
            }
            if (sum.total > 0 && sum.annotated < sum.total) LinearProgressIndicator(
                progress = { sum.annotated / sum.total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
                color = MrTokens.AccentPrimary, trackColor = MrTokens.BorderSubtle, drawStopIndicator = {},
            )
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
    val points = st.timeline.points[side]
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
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            HeroBadge(if (points.byQuality.isEmpty()) "– pts" else "${MovePoints.signed(points.total)} pts", "${side.label} move points", Modifier.weight(1f))
            HeroBadge(rating?.let { "≈ $it" } ?: "≈ –", "${side.label} rating estimate for this game", Modifier.weight(1f))
        }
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
    st: WorkspaceState, c: WorkspaceController, hooks: WorkspaceHooks, size: androidx.compose.ui.unit.Dp, eval: Float,
    preview: LinePreview?, step: Int, retry: Retry?, onRetry: (Retry) -> Unit,
) {
    val t = st.timeline
    val node = t.currentNode
    val note = node?.annotation
    val hint = st.currentHint?.takeIf { st.cardOpen || st.liveCoach }
    fun move(uci: String?) = uci?.let { runCatching { Move.fromUci(it) }.getOrNull() }
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VerticalEvalBar(eval, st.flipped, Modifier.width(10.dp).height(size).clip(RoundedCornerShape(4.dp)).semantics { contentDescription = "Evaluation bar" })
        val mod = Modifier.size(size)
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

@Composable
private fun InsightCard(
    st: WorkspaceState, narrator: ChessVoiceNarrator, speaking: Boolean, retry: Retry?, preview: LinePreview?, step: Int,
    canShowLine: Boolean, onShowLine: () -> Unit, onRetry: () -> Unit, onReveal: () -> Unit, onStart: () -> Unit, onPlayHint: (Move) -> Unit,
) {
    val node = st.timeline.currentNode
    val note = node?.annotation
    val hint = st.currentHint?.takeIf { st.cardOpen || st.liveCoach }
    val accent = note?.let { Color(it.quality.color) } ?: MrTokens.AccentPrimary
    Surface(
        color = MrTokens.BgSurface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        // A minimum height keeps the graph below still while stepping through short comments.
        Column(Modifier.background(accent.copy(alpha = 0.07f)).heightIn(min = 148.dp).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note != null) { QualityDot(note.quality, 28.dp); Spacer(Modifier.width(8.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            node == null -> "Coach"
                            note == null -> "${node.san} · analysing…"
                            else -> "${node.san} is ${article(note.quality)}"
                        },
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2,
                    )
                    if (note != null) Text(
                        "${st.timeline.moveLabel(st.timeline.currentPly - 1).substringBefore(' ')} ${node.mover.label} · ${MovePoints.signed(MovePoints.of(note.quality))} pts",
                        style = MaterialTheme.typography.labelSmall, color = MrTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (note != null) {
                    Surface(color = MrTokens.BgElevated, shape = RoundedCornerShape(8.dp)) {
                        Text("${note.evalBeforeWhite.display()} → ${note.evalAfterWhite.display()}", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                    }
                    IconButton(onClick = { narrator.toggle(ChessVoiceNarrator.script(note, node.san)) }, modifier = Modifier.size(40.dp)) {
                        Icon(if (speaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp, if (speaking) "Stop reading" else "Read aloud")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            when {
                retry != null -> Text(retry.message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (retry.solved) MrTokens.SemanticEmerald else MrTokens.TextPrimary)
                preview != null -> Text(
                    "Best line: " + preview.sans.mapIndexed { i, s -> if (i == step - 1) "[$s]" else s }.joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                )
                node == null -> Text(
                    if (st.timeline.nodes.isEmpty()) "This game has no moves." else "Step through the game with the bar below, tap the graph, or tap a move to see what the engine thinks of it.",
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
            Spacer(Modifier.height(10.dp))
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
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
        // Two buttons share a 360 dp row: with large fonts the words matter more than the icon.
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f) { Icon(icon, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)) }
        Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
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
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    QualityDot(q, 22.dp); Spacer(Modifier.width(8.dp))
                    Text(q.label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (star) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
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
    ) { Text(n.toString(), style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Bold, color = if (n > 0) color else MrTokens.TextMuted) }
}

// ---------------------------------------------------------------------------- playback bar

@Composable
private fun PlaybackBar(
    canBack: Boolean, canForward: Boolean, auto: Boolean, onFirst: () -> Unit, onBack: () -> Unit, onAuto: () -> Unit,
    onForward: () -> Unit, onLast: () -> Unit, onFlip: () -> Unit, onSummary: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().background(MrTokens.BgNavSurface).heightIn(min = 54.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        PlaybackButton(Icons.Filled.FirstPage, "Start", canBack, Modifier.weight(1f), onFirst)
        PlaybackButton(Icons.Filled.ChevronLeft, "Back", canBack, Modifier.weight(1f), onBack)
        Surface(
            onClick = onAuto, shape = RoundedCornerShape(50), color = MrTokens.AccentPrimary, contentColor = MrTokens.OnAccentDark,
            modifier = Modifier.weight(1.45f).heightIn(min = 44.dp),
        ) {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (auto) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                Text(if (auto) "Stop" else "Auto", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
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
        Text(label, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false)
    }
}
