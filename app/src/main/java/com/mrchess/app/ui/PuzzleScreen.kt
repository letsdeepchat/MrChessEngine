package com.mrchess.app.ui

import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.foundation.layout.RowScope
import com.mrchess.app.ui.theme.ButtonKind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import com.mrchess.app.ui.theme.MrChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.mrchess.app.ui.theme.ButtonIconGap
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
fun PuzzleScreen(st: PuzzleUiState, c: PuzzleController, menu: List<MenuGroup>) {
    var confirmReset by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    if (showHistory) PuzzleHistoryDialog(st.history, onOpen = { showHistory = false; c.open(it) }, onDismiss = { showHistory = false })
    val ses = st.session
    BoardScaffold(
        header = {
            ScreenHeader("Puzzles", menu = menu.withMatchRows(listOf(
                MenuRow("Reset puzzle rating", "Back to 1500, all puzzles new again", Icons.Filled.Replay, destructive = true) { confirmReset = true },
            ))) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                    Text(
                        "Your Elo ${st.stats.rating.roundToInt()}" + if (st.stats.played < PuzzleRating.PROVISIONAL) "?" else "",
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                IconButton(onClick = { showHistory = true }, enabled = st.history.records.isNotEmpty()) { Icon(Icons.Filled.History, "Puzzle history") }
            }
        },
        above = {
            // Skill tiers: "For you" follows the player's Elo across every tier.
            Row(
                Modifier.fillMaxWidth().height(TabsH).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                MrChip(selected = st.tier == null, onClick = { c.setTier(null) }, label = { Text("For you", maxLines = 1) })
                PuzzleTier.entries.forEach { t -> MrChip(selected = st.tier == t, onClick = { c.setTier(t) }, label = { Text("${t.label} · ${t.ratingLabel}", maxLines = 1) }) }
            }
            Spacer(Modifier.weight(1f))
            if (ses != null && !st.tierComplete) PuzzleStatus(st, ses)
        },
        below = { if (ses != null && !st.tierComplete) PuzzleButtons(st, ses, c) },
        panel = {
            PuzzleProgress(st, c)
            if (ses != null && !st.tierComplete) PuzzleNotes(ses)
        },
    ) {
        when {
            st.tierComplete -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) { TierComplete(st, c) }
            ses == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> ChessBoard(
                position = ses.position,
                modifier = Modifier.fillMaxSize(),
                flipped = ses.puzzle.solverSide == Side.BLACK,
                lastMove = ses.lastMove,
                selected = st.selected ?: st.hintSquare,
                targets = st.targets,
                onTap = c::onSquareTap,
            )
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset puzzle rating?") },
        text = { Text("Your Elo estimate goes back to 1500, your history is cleared and all puzzles become new again (also on your other devices).") },
        confirmButton = { DestructiveButton(onClick = { confirmReset = false; c.resetRating() }) { ButtonLabel("Reset") } },
        dismissButton = { SecondaryButton(onClick = { confirmReset = false }) { ButtonLabel("Cancel") } },
    )
}


/** What to do now, over a quiet caption with the opening and phase the tactic comes from. */
@Composable
private fun PuzzleStatus(st: PuzzleUiState, ses: PuzzleSession) {
    val status = st.message ?: when (ses.state) {
        PuzzleSession.State.SETUP -> "Puzzle rated ${ses.puzzle.rating}: watch the opponent's move…"
        else -> "Puzzle rated ${ses.puzzle.rating} · ${ses.puzzle.solverSide.label} to move. Find the best move" +
            if (ses.puzzle.solverMoves > 1) " (${ses.puzzle.solverMoves} moves)." else "."
    }
    val context = remember(ses.puzzle.id) { PuzzleContext.of(ses.puzzle) }
    Surface(
        color = when (st.good) { true -> MrTokens.tonal(MrTokens.SemanticEmerald); false -> MrTokens.tonal(MrTokens.SemanticCrimson); null -> MrTokens.BgElevated },
        contentColor = when (st.good) { true -> MrTokens.SemanticEmerald; false -> MrTokens.SemanticCrimson; null -> MaterialTheme.colorScheme.onSurfaceVariant },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(status, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text(
                    (context.opening ?: "${context.phase} position") + " · move ${context.moveNumber}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Hint | Solution over Retry | Skip Puzzle: four equal buttons, 12 dp apart, each a 48 dp target. They sit
 * in the fixed area under the board, so no label or state can move it.
 */
@Composable
private fun PuzzleButtons(st: PuzzleUiState, ses: PuzzleSession, c: PuzzleController) {
    val playing = ses.state == PuzzleSession.State.YOUR_TURN || ses.state == PuzzleSession.State.OPPONENT_TURN
    // Icons only drop out when the labels would otherwise be cut.
    val icons = LocalDensity.current.fontScale <= 1.3f
    val next = com.mrchess.app.ui.theme.rememberDebounced(action = c::next)
    @Composable
    fun RowScope.action(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, kind: ButtonKind = ButtonKind.SECONDARY, onClick: () -> Unit) =
        GradientButton(onClick, Modifier.weight(1f), enabled, kind) {
            if (icons) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)) }
            ButtonLabel(label)
        }
    // The 48 dp targets include 2 dp above and below each 44 dp button: 8 dp here reads as 12.
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            action("Hint", Icons.Filled.Lightbulb, ses.state == PuzzleSession.State.YOUR_TURN && st.hintSquare == null, onClick = c::hint)
            action("Solution", Icons.Filled.Visibility, playing || ses.state == PuzzleSession.State.FAILED && ses.ply < ses.puzzle.moves.size, onClick = c::showSolution)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            action("Retry", Icons.Filled.Replay, ses.state != PuzzleSession.State.SETUP, onClick = c::retry)
            if (ses.finished) action("Next puzzle", Icons.AutoMirrored.Filled.ArrowForward, kind = ButtonKind.PRIMARY, onClick = c::next)
            else action("Skip Puzzle", Icons.Filled.SkipNext, onClick = next)
        }
    }
}

@Composable
private fun PuzzleNotes(ses: PuzzleSession) {
    // The tactical idea, once the puzzle is over (shown earlier it would give the answer away).
    if (ses.finished) {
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
    }
    Text(
        "Puzzle ${ses.puzzle.id} from the Lichess puzzle database (CC0). Only your first try at each puzzle changes your Elo; hints and solutions count as a miss.",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/**
 * One compact row: solved in this tier, to retry (tap to practise only those), streak and solve
 * accuracy.
 */
@Composable
private fun PuzzleProgress(st: PuzzleUiState, c: PuzzleController) {
    val h = st.history
    val toRetry = h.toRetry.size
    val (solvedInTier, inTier) = remember(st.tier, h.solved) { PuzzleSet.progress(st.tier, h) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PuzzleStat("Solved", "$solvedInTier/$inTier", Modifier.weight(1.2f))
        PuzzleStat(
            if (st.retryMode) "Retrying ✓" else "To retry", toRetry.toString(), Modifier.weight(1f),
            selected = st.retryMode, onClick = if (toRetry > 0 || st.retryMode) ({ c.setRetryMode(!st.retryMode) }) else null,
        )
        PuzzleStat("Streak · best ${h.bestStreak}", h.streak.toString(), Modifier.weight(1.1f))
        PuzzleStat("Accuracy", h.solveAccuracy?.let { "${it.roundToInt()}%" } ?: "–", Modifier.weight(1f))
    }
}

@Composable
private fun PuzzleStat(label: String, value: String, modifier: Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = if (selected) MrTokens.tonalBorder(MrTokens.AccentPrimary) else null,
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClickLabel = "Retry failed puzzles", onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
            if (t != null && t != PuzzleTier.entries.last()) GradientButton(onClick = c::expandTier, modifier = Modifier.fillMaxWidth()) {
                Text("Go to ${PuzzleTier.entries[t.ordinal + 1].label}")
            }
            if (st.history.toRetry.isNotEmpty()) SecondaryButton(onClick = { c.setRetryMode(true) }, modifier = Modifier.fillMaxWidth()) {
                Text("Retry failed puzzles (${st.history.toRetry.size})")
            }
            if (t != null) DestructiveButton(onClick = c::resetTier, modifier = Modifier.fillMaxWidth()) { ButtonLabel("Reset ${t.label}'s solved list") }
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
                if (list.size > page * 30) SecondaryButton(onClick = { page++ }) { ButtonLabel("Show more") }
            }
        },
        confirmButton = { SecondaryButton(onClick = onDismiss) { ButtonLabel("Close") } },
    )
}
