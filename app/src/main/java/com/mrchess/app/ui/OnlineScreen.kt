package com.mrchess.app.ui

import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.ButtonLabel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.DropdownGroup
import com.mrchess.app.ui.theme.DropdownSelector
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.accentTint
import com.mrchess.core.online.MatchProposal
import androidx.compose.material3.OutlinedTextField
import android.os.SystemClock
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.core.online.RatingFilter
import com.mrchess.core.online.TimeControl
import com.mrchess.core.rules.Side
import com.mrchess.core.review.OpeningBook
import com.mrchess.core.review.OpeningTracker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.mrchess.app.ui.theme.TightButtonPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

/**
 * Play Online in the same shell as Play Bot and Two Player: top bar with the opening and ⋮, move
 * strip, mode tabs, status rows, the board in the same place, and three docked rows of the same
 * height under it. The lobby shows the start position with the match controls docked below.
 */
@Composable
fun OnlineScreen(
    st: OnlineUiState, c: OnlineController, username: String, menu: List<MenuGroup>,
    onPlayMode: (PlayMode) -> Unit, onSignIn: (() -> Unit)?,
    /** Left a finished game for the lobby. */
    onLeft: () -> Unit = {},
) {
    val t = st.timeline
    val opening by produceState<OpeningBook.Opening?>(null, t.nodes.size, t.startFen) { value = withContext(Dispatchers.Default) { OpeningTracker.at(t) } }
    val inGame = st.phase == OnlinePhase.PLAYING || st.phase == OnlinePhase.FINISHED
    val g = st.game.takeIf { inGame }
    val opp = st.opponentSide
    BoardScaffold(
        header = { ShellHeader(opening, t.nodes.isEmpty(), "Play Online" + if (inGame) " · ${TimeControl.byId(g?.timeControl ?: st.timeControl.id).label}" else "", menu) },
        above = {
            PlayHubTabs(PlayMode.ONLINE, onPlayMode)
            MoveStrip(t, showAccuracy = false, onGoTo = null)
            Spacer(Modifier.weight(1f))
            Box(Modifier.padding(horizontal = 8.dp)) {
                if (g != null) PlayerBar("@${g.nameOf(opp)}", g.ratingOf(opp), opp, st)
                else Row(Modifier.fillMaxWidth().height(StatusRowH * 2), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("@$username", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Online rating ${st.rating}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (onSignIn != null && c.available) SecondaryButton(onClick = onSignIn) { ButtonLabel("Sign in to keep it") }
                }
            }
        },
        below = {
            if (g != null) {
                Box(Modifier.padding(horizontal = 8.dp)) { PlayerBar("@$username", g.ratingOf(st.mySide), st.mySide, st) }
                if (st.phase == OnlinePhase.FINISHED) FinishedButtons(st, c, onLeft) else GameButtons(st, c)
                GameStatusRow(st)
            } else if (inGame) {
                WaitRow("Joining the game…", null)
            } else {
                val offer = st.proposal
                if (st.phase == OnlinePhase.PROPOSAL && offer != null) ProposalCard(offer, c)
                else {
                    MatchOptions(st, c, enabled = !st.phase.searching && c.available)
                    when {
                        !c.available -> LobbyNote("Online play needs the cloud build (Firebase).")
                        st.phase == OnlinePhase.CONNECTING -> { WaitRow("Signing in…", c::cancelSearch); LobbyNote("Connecting to the game server") }
                        st.phase.searching -> { WaitRow(searchText(st), c::cancelSearch); LobbyNote(searchNote(st)) }
                        st.phase == OnlinePhase.NO_MATCH -> EndedRow("No match found", "Nobody is waiting right now. Try again, or play the bot meanwhile.", "Search again", c)
                        st.phase == OnlinePhase.FAILED -> EndedRow("${st.failure?.title ?: "Network unavailable"}. Please retry", st.failure?.detail.orEmpty(), "Retry", c)
                        else -> { MatchRow(st, c); LobbyNote("You play someone near your rating; if nobody is, you choose whether to play anyone who is waiting.") }
                    }
                }
            }
        },
    ) {
        ChessBoard(
            position = t.position,
            modifier = Modifier.fillMaxSize(),
            flipped = inGame && st.mySide == Side.BLACK,
            lastMove = t.currentNode?.move,
            selected = st.selected,
            targets = st.targets,
            onTap = if (inGame) c::onSquareTap else null,
        )
    }
    st.pendingPromotion?.let { PromotionDialog(st.timeline.position.sideToMove, c::choosePromotion) }
    st.message?.let { m ->
        AlertDialog(onDismissRequest = c::clearMessage, confirmButton = { GradientButton(onClick = c::clearMessage) { ButtonLabel("OK") } }, text = { Text(m) })
    }
}

private fun searchText(st: OnlineUiState): String {
    val r = st.searchRange
    return when {
        st.room != null -> "Waiting for your friend in room ${st.room.code}…"
        r == null || st.filter.delta == null -> "Searching… ${st.timeControl.group.label}, any rating"
        else -> "Searching… ${st.timeControl.group.label}, ${r.first}–${r.last}"
    }
}

private fun searchNote(st: OnlineUiState) = when {
    st.room != null -> "Your friend has to open the same code."
    st.openToAny -> "Nobody in your range yet. Now also asking any player who is waiting."
    else -> "The rating range widens while you wait."
}

/** One quiet line (two at most) in the last docked row. */
@Composable
private fun LobbyNote(text: String) = Box(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The search ended without a game: what happened, the reason, and the way to try again. */
@Composable
private fun EndedRow(title: String, detail: String, retry: String, c: OnlineController) {
    var showDetail by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = DockRowH * 2).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClickLabel = "Show the full message") { showDetail = true }) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GradientButton(c::findMatch) { ButtonLabel(retry) }
            SecondaryButton(c::cancelSearch) { ButtonLabel("Close") }
        }
    }
    if (showDetail) AlertDialog(onDismissRequest = { showDetail = false }, title = { Text(title) }, text = { Text(detail) }, confirmButton = { GradientButton({ showDetail = false }) { ButtonLabel("OK") } })
}

/** Someone outside the wanted range or clock is waiting too. The game starts only when both accept. */
@Composable
private fun ProposalCard(p: MatchProposal, c: OnlineController) {
    Surface(
        color = Color.Transparent, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AccentBrush),
        modifier = Modifier.fillMaxWidth().height(DockRowH * 3).padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(Modifier.background(accentTint(0.28f, MrTokens.BgSurface)).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Play @${p.opponent} (${p.opponentRating})?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${p.timeControl.group.label} ${p.timeControl.id} · " + if (p.accepted) "waiting for them to accept…" else "the closest player waiting now",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GradientButton({ c.answerProposal(true) }, Modifier.weight(1f), enabled = !p.accepted, loading = p.accepted, contentPadding = TightButtonPadding) { ButtonLabel(if (p.accepted) "Accepted" else "Accept") }
                SecondaryButton({ c.answerProposal(false) }, Modifier.weight(1.5f), enabled = !p.accepted, contentPadding = TightButtonPadding) { ButtonLabel("Decline / Keep Waiting") }
            }
        }
    }
}

@Composable
private fun WaitRow(text: String, onCancel: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onCancel != null) SecondaryButton(onClick = onCancel) { ButtonLabel("Cancel") }
    }
}

/** The lobby's controls form a 2×2 grid: four equal cells, 12 dp apart sideways and at least 8 dp up and down. */
private val LobbyCellH = 42.dp
@Composable
private fun LobbyRow(align: Alignment.Vertical, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = align, content = content)

/** Opponent and time control side by side. */
@Composable
private fun MatchOptions(st: OnlineUiState, c: OnlineController, enabled: Boolean) {
    LobbyRow(Alignment.CenterVertically) {
        DropdownSelector("Opponent rating", st.filter, listOf(DropdownGroup("Around your ${st.rating}", RatingFilter.entries)), RatingFilter::label, c::setFilter, Modifier.weight(1f).height(LobbyCellH), enabled)
        TimeControlDropdown(st.timeControl, Modifier.weight(1f).height(LobbyCellH), enabled, c::setTimeControl)
    }
}

/** Bullet, Blitz, Rapid and Classical in one list. Also used by the challenge dialogs. It is not the Move timer. */
@Composable
internal fun TimeControlDropdown(value: TimeControl, modifier: Modifier = Modifier, enabled: Boolean = true, onPick: (TimeControl) -> Unit) = DropdownSelector(
    "Time control", value, TimeControl.Group.entries.map { g -> DropdownGroup(g.label, TimeControl.entries.filter { it.group == g }) },
    TimeControl::short, onPick, modifier, enabled, short = { if (it.group == TimeControl.Group.CLASSICAL) "Classical ${it.id}" else "${it.group.label} ${it.id}" },
)

@Composable
private fun MatchRow(st: OnlineUiState, c: OnlineController) {
    var joining by remember { mutableStateOf(false) }
    LobbyRow(Alignment.Bottom) {
        val cell = Modifier.weight(1f).height(LobbyCellH)
        GradientButton(c::findMatch, cell, contentPadding = TightButtonPadding) { ButtonLabel("Find Match") }
        SecondaryButton({ joining = true }, cell.semantics { contentDescription = "Join a friend's game with a code" }, contentPadding = TightButtonPadding) { ButtonLabel("Join") }
    }
    if (joining) {
        // A friend's challenge code (from a shared challenge or Profile → Challenge).
        var code by remember { mutableStateOf("") }
        var tc by remember { mutableStateOf(st.timeControl) }
        val valid = com.mrchess.core.social.ChallengeLink.normalizeCode(code)
        AlertDialog(
            onDismissRequest = { joining = false },
            title = { Text("Play a friend") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = code, onValueChange = { code = it.uppercase().filter(Char::isLetterOrDigit).take(6) }, singleLine = true,
                        label = { Text("Challenge code") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("The same time control as in the challenge", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    TimeControlDropdown(tc, Modifier.fillMaxWidth()) { tc = it }
                }
            },
            confirmButton = { GradientButton(onClick = { joining = false; valid?.let { c.joinRoom(it, tc, null, rated = true) } }, enabled = valid != null) { ButtonLabel("Join") } },
            dismissButton = { SecondaryButton(onClick = { joining = false }) { ButtonLabel("Cancel") } },
        )
    }
}

/** Name, rating and clock of one player; as tall as the two status rows of the other modes. */
@Composable
private fun PlayerBar(name: String, rating: Int, side: Side, st: OnlineUiState) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = if (side == Side.WHITE) MrTokens.WhiteChip else MrTokens.BlackChip, shape = RoundedCornerShape(4.dp), border = BorderStroke(1.dp, MrTokens.BorderSubtle), modifier = Modifier.size(14.dp)) {}
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("  ($rating)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Clock(st, side)
    }
}

/** A clock with its own ticker, so only this text recomposes ten times a second. */
@Composable
private fun Clock(st: OnlineUiState, side: Side) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val running = st.game?.let { !it.finished && it.sideToMove == side && st.turnStartedAt != null } == true
    LaunchedEffect(running, st.turnStartedAt) {
        now = SystemClock.elapsedRealtime()
        while (running) { delay(100); now = SystemClock.elapsedRealtime() }
    }
    val ms = st.clockMs(side, now)
    val low = ms < 20_000
    Surface(
        color = Color.Transparent,
        contentColor = if (running && low) MrTokens.OnAccentDark else if (running) MrTokens.OnGradient else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(formatClock(ms), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.background(when { running && low -> SolidColor(MrTokens.SemanticCrimson); running -> AccentBrush; else -> SolidColor(MrTokens.BgElevated) }).widthIn(min = 76.dp).padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 1, softWrap = false)
    }
}

internal fun formatClock(ms: Long): String {
    val totalTenths = ms / 100
    val sec = totalTenths / 10
    return if (sec < 20) "%d:%02d.%d".format(sec / 60, sec % 60, totalTenths % 10) else "%d:%02d".format(sec / 60, sec % 60)
}

@Composable
private fun GameButtons(st: OnlineUiState, c: OnlineController) {
    var confirmResign by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            st.drawOfferedToMe -> {
                GradientButton(onClick = c::acceptDraw, modifier = Modifier.weight(1f)) { ButtonLabel("Accept draw") }
                SecondaryButton(onClick = c::declineDraw, modifier = Modifier.weight(1f)) { ButtonLabel("Decline") }
            }
            st.canAbort -> DestructiveButton(onClick = c::abort, modifier = Modifier.weight(1f)) { ButtonLabel("Abort") }
            else -> {
                DestructiveButton(onClick = { confirmResign = true }, modifier = Modifier.weight(1f)) { ButtonLabel("Resign") }
                SecondaryButton(onClick = c::offerDraw, enabled = !st.drawOfferedByMe, modifier = Modifier.weight(1f)) {
                    ButtonLabel(if (st.drawOfferedByMe) "Draw offered" else "Offer draw")
                }
            }
        }
    }
    if (confirmResign) AlertDialog(
        onDismissRequest = { confirmResign = false },
        title = { Text("Resign this game?") },
        confirmButton = { DestructiveButton(onClick = { confirmResign = false; c.resign() }) { ButtonLabel("Resign") } },
        dismissButton = { SecondaryButton(onClick = { confirmResign = false }) { ButtonLabel("Cancel") } },
    )
}

@Composable
private fun FinishedButtons(st: OnlineUiState, c: OnlineController, onLeft: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val pad = TightButtonPadding
        GradientButton(onClick = c::review, enabled = st.timeline.nodes.isNotEmpty(), contentPadding = pad, modifier = Modifier.weight(1.2f)) { ButtonLabel("Engine Review") }
        SecondaryButton(onClick = { c.leaveGame(); c.findMatch() }, contentPadding = pad, modifier = Modifier.weight(1f)) { ButtonLabel("New match") }
        SecondaryButton(onClick = { c.leaveGame(); onLeft() }, contentPadding = pad) { ButtonLabel("Lobby") }
    }
}

/** Whose move it is; after the game the result, how it ended and the rating change. */
@Composable
private fun GameStatusRow(st: OnlineUiState) {
    val g = st.game ?: return
    val result = g.result ?: "*"
    val text = when {
        g.finished -> when {
            result == "*" -> "Game aborted"
            result == "1/2-1/2" -> "Draw"
            (result == "1-0") == (st.mySide == Side.WHITE) -> "You won"
            else -> "You lost"
        }
        st.drawOfferedToMe -> "Your opponent offers a draw"
        g.moves.isEmpty() && st.mySide == Side.WHITE -> "You play White. Make the first move."
        g.moves.isEmpty() -> "You play Black. Waiting for White's first move…"
        st.sending -> "Sending…"
        st.myTurn -> "Your move"
        else -> "Opponent is thinking…"
    }
    Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = if (g.finished) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(g.termination?.takeIf { g.finished }?.let { "  · $it" } ?: "", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        st.ratingChange?.takeIf { g.finished }?.let { d ->
            Text("${st.rating} (${if (d >= 0) "+" else "−"}${kotlin.math.abs(d)})", fontWeight = FontWeight.Bold, maxLines = 1, color = if (d >= 0) MrTokens.SemanticEmerald else MrTokens.SemanticCrimson)
        }
    }
}
