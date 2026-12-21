package com.mrchess.app.ui

import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrchess.core.puzzle.PuzzleContext
import com.mrchess.core.puzzle.PuzzleRating
import com.mrchess.core.puzzle.PuzzleSession
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.puzzle.PuzzleTier
import com.mrchess.core.rules.Side
import kotlin.math.roundToInt

@Composable
fun PuzzleScreen(st: PuzzleUiState, c: PuzzleController, menu: List<HeaderAction>) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    if (showHistory) PuzzleHistoryDialog(st.history, onOpen = { showHistory = false; c.open(it) }, onDismiss = { showHistory = false })
    // The board is sized so that it and the Hint / Solution / Retry row fit on screen under
    // everything above it (1.15 drew it full width, so rank 1 and the buttons sat under the bottom
    // bar). Only the setup notes and the credit below the buttons need scrolling.
    var boardTop by remember { mutableIntStateOf(0) }
    var actionsH by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val viewport = maxHeight
    val fullWidth = maxWidth
    val density = LocalDensity.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ---- header: Elo estimate
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Puzzles", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                Text(
                    "Your Elo ${st.stats.rating.roundToInt()}" + if (st.stats.played < PuzzleRating.PROVISIONAL) "?" else "",
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            Column {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    (menu + HeaderAction("Reset puzzle rating") { confirmReset = true }).forEach { a ->
                        HeaderMenuItem(a) { menuOpen = false }
                    }
                }
            }
        }
        // ---- skill tiers: "For you" follows the player's Elo across every tier.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(selected = st.tier == null, onClick = { c.setTier(null) }, label = { Text("For you", maxLines = 1) })
            PuzzleTier.entries.forEach { t ->
                FilterChip(
                    selected = st.tier == t, onClick = { c.setTier(t) },
                    label = { Text("${t.label} · ${t.ratingLabel}", maxLines = 1) },
                )
            }
        }
        val stats = st.stats
        val tier = st.tier
        val tierLine = if (tier == null || st.session == null) null else remember(tier, st.history.solved) {
            val inTier = PuzzleSet.inTier(tier)
            "${tier.label}: solved ${inTier.count { it.id in st.history.solved }} of ${inTier.size}"
        }
        Text(
            if (stats.played == 0) "Pick a skill tier, or \"For you\" for puzzles near your rating. Your estimate starts at 1500 and moves with each first attempt."
            else "${PuzzleRating.title(stats.rating)} · solved ${stats.solved} of ${stats.played}" +
                (if (stats.played < PuzzleRating.PROVISIONAL) " · provisional until ${PuzzleRating.PROVISIONAL} puzzles" else "") +
                (tierLine?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Spacer(Modifier.height(4.dp))
        PuzzleProgress(st, c, onHistory = { showHistory = true })
        Spacer(Modifier.height(4.dp))

        if (st.tierComplete) {
            TierComplete(st, c)
            return@Column
        }
        val ses = st.session
        if (ses == null) {
            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            return@Column
        }
        // ---- status line
        val yourSide = ses.puzzle.solverSide
        val status = st.message ?: when (ses.state) {
            PuzzleSession.State.SETUP -> "Puzzle rated ${ses.puzzle.rating}: watch the opponent's move…"
            else -> "Puzzle rated ${ses.puzzle.rating} · ${yourSide.label} to move. Find the best move" +
                if (ses.puzzle.solverMoves > 1) " (${ses.puzzle.solverMoves} moves)." else "."
        }
        Surface(
            color = when (st.good) { true -> MrTokens.tonal(MrTokens.SemanticEmerald); false -> MrTokens.tonal(MrTokens.SemanticCrimson); null -> MrTokens.BgElevated },
            contentColor = when (st.good) { true -> MrTokens.SemanticEmerald; false -> MrTokens.SemanticCrimson; null -> MaterialTheme.colorScheme.onSurfaceVariant },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 44.dp),
        ) {
            Text(status, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
        }
        // ---- setting: the opening and phase the tactic comes from
        val context = remember(ses.puzzle.id) { PuzzleContext.of(ses.puzzle) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(
                context.opening?.let { "From the $it" } ?: "${context.phase} position (opening not recorded)",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text("${context.phase} · move ${context.moveNumber}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }

        // ---- board
        val boardSize = if (boardTop == 0) fullWidth else with(density) {
            (viewport - (boardTop + actionsH).toDp()).coerceIn(minOf(220.dp, fullWidth), fullWidth)
        }
        Box(
            Modifier.fillMaxWidth().onGloballyPositioned { boardTop = it.positionInParent().y.roundToInt() },
            contentAlignment = Alignment.Center,
        ) {
        ChessBoard(
            position = ses.position,
            modifier = Modifier.size(boardSize),
            flipped = yourSide == Side.BLACK,
            lastMove = ses.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
        }

        // ---- actions: icons only drop out when the labels would otherwise be cut ("Soluti").
        val perButton = (fullWidth - 28.dp) / 3
        val showIcons = perButton >= 112.dp * density.fontScale
        val pad = PaddingValues(horizontal = 6.dp)
        Row(Modifier.fillMaxWidth().padding(8.dp).onSizeChanged { actionsH = it.height + with(density) { 16.dp.roundToPx() } }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val playing = ses.state == PuzzleSession.State.YOUR_TURN || ses.state == PuzzleSession.State.OPPONENT_TURN
            OutlinedButton(onClick = c::hint, enabled = ses.state == PuzzleSession.State.YOUR_TURN && st.hintSquare == null, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = pad) {
                if (showIcons) { Icon(Icons.Filled.Lightbulb, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                Text("Hint", maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = c::showSolution, enabled = playing || ses.state == PuzzleSession.State.FAILED && ses.ply < ses.puzzle.moves.size, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = pad) {
                if (showIcons) { Icon(Icons.Filled.Visibility, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                Text("Solution", maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = c::retry, enabled = ses.state != PuzzleSession.State.SETUP, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = pad) {
                if (showIcons) { Icon(Icons.Filled.Replay, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                Text("Retry", maxLines = 1, softWrap = false)
            }
        }
        val done = ses.finished
        if (done) {
            FilledTonalButton(onClick = c::next, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text("Next puzzle"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
            }
            // The tactical idea, now that the puzzle is over (shown earlier it would give the answer away).
            val context = remember(ses.puzzle.id) { PuzzleContext.of(ses.puzzle) }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text("The setup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    (context.opening?.let { "This position arose from the $it, " } ?: "This position arose ") +
                        "in the ${context.phase.lowercase()} around move ${context.moveNumber}.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                context.themes.forEach { t ->
                    Text(
                        "• ${t.name.replaceFirstChar { it.uppercase() }}" + (t.explanation?.let { ": $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            TextButton(onClick = com.mrchess.app.ui.theme.rememberDebounced(action = c::next), modifier = Modifier.padding(horizontal = 4.dp)) { Text("Skip to another puzzle") }
        }
        Text(
            "Puzzle ${ses.puzzle.id} from the Lichess puzzle database (CC0). Only your first try at each puzzle changes your Elo; hints and solutions count as a miss.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset puzzle rating?") },
        text = { Text("Your Elo estimate goes back to 1500, your history is cleared and all puzzles become new again (also on your other devices).") },
        confirmButton = { Button(onClick = { confirmReset = false; c.resetRating() }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}


/** Solved, to retry, streak and solve accuracy, with Retry failed and History. */
@Composable
private fun PuzzleProgress(st: PuzzleUiState, c: PuzzleController, onHistory: () -> Unit) {
    val h = st.history
    val toRetry = h.toRetry.size
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PuzzleStat("Solved", h.solved.size.toString(), Modifier.weight(1f))
        PuzzleStat("To retry", toRetry.toString(), Modifier.weight(1f))
        PuzzleStat("Streak · best ${h.bestStreak}", h.streak.toString(), Modifier.weight(1.2f))
        PuzzleStat("Accuracy", h.solveAccuracy?.let { "${it.roundToInt()}%" } ?: "–", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = st.retryMode, onClick = { c.setRetryMode(!st.retryMode) }, enabled = toRetry > 0 || st.retryMode,
            label = { Text("Retry failed ($toRetry)") })
        val (solvedInTier, inTier) = remember(st.tier, h.solved) { PuzzleSet.progress(st.tier, h) }
        Text("${st.tier?.label ?: "All tiers"}: $solvedInTier / $inTier", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        TextButton(onClick = onHistory, enabled = h.records.isNotEmpty()) { Text("History") }
    }
}

@Composable
private fun PuzzleStat(label: String, value: String, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(Modifier.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun TierComplete(st: PuzzleUiState, c: PuzzleController) {
    val t = st.tier
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("🏆 ${t?.label ?: "Every"} tier complete!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "You have solved every puzzle ${if (t != null) "in ${t.label} (${t.ratingLabel})" else "in the set"}. Solved puzzles never repeat, " +
                    "so move on to a harder tier, retry the ones you missed, or reset this tier to play it again.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            if (t != null && t != PuzzleTier.entries.last()) Button(onClick = c::expandTier, modifier = Modifier.fillMaxWidth()) {
                Text("Go to ${PuzzleTier.entries[t.ordinal + 1].label}")
            }
            if (st.history.toRetry.isNotEmpty()) OutlinedButton(onClick = { c.setRetryMode(true) }, modifier = Modifier.fillMaxWidth()) {
                Text("Retry failed puzzles (${st.history.toRetry.size})")
            }
            if (t != null) TextButton(onClick = c::resetTier, modifier = Modifier.fillMaxWidth()) { Text("Reset ${t.label}'s solved list") }
        }
    }
}

@Composable
private fun PuzzleHistoryDialog(h: com.mrchess.core.puzzle.PuzzleHistory, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    var page by remember { mutableStateOf(1) }
    val list = h.historyList
    val fmt = remember { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Puzzle history (${list.size})") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                list.take(page * 30).forEach { r ->
                    Surface(onClick = { onOpen(r.id) }, shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (r.status) { com.mrchess.core.puzzle.PuzzleStatus.SOLVED -> "✅"; com.mrchess.core.puzzle.PuzzleStatus.FAILED -> "❌"; else -> "•" },
                                modifier = Modifier.width(26.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text("Rated ${r.rating} · ${r.themes.take(2).joinToString(", ").ifBlank { "puzzle" }}", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                Text(
                                    fmt.format(java.util.Date(r.lastAttemptedAt)) + " · ${r.attempts} attempt${if (r.attempts == 1) "" else "s"}" +
                                        (r.timeTakenMs?.let { " · ${it / 1000}s" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(if (r.status == com.mrchess.core.puzzle.PuzzleStatus.SOLVED) "Replay" else "Retry", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (list.size > page * 30) TextButton(onClick = { page++ }) { Text("Show more") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
