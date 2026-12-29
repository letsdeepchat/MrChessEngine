package com.mrchess.app.ui

import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.material3.OutlinedTextField
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

/** Play hub tabs at the top of the Play tab: Play Bot | Two Player | Play Online. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayHubTabs(mode: PlayMode, onChange: (PlayMode) -> Unit, modifier: Modifier = Modifier) {
    val modes = PlayMode.entries
    // 40 dp tall (the touch target still extends to 48 dp), so the Play Bot board keeps its full width.
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().heightIn(min = 40.dp)) {
        modes.forEachIndexed { i, m ->
            SegmentedButton(
                selected = mode == m, onClick = { onChange(m) }, shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                icon = {}, // no check mark: three labels must fit a phone's width
            ) { Text(m.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/**
 * Play Online in the same shell as Play Bot and Two Player: top bar with the opening and ⋮, move
 * strip, mode tabs, status rows, the board in the same place, and three docked rows of the same
 * height under it. The lobby shows the start position with the match controls docked below.
 */
@Composable
fun OnlineScreen(
    st: OnlineUiState, c: OnlineController, username: String, menu: List<HeaderAction>,
    onPlayMode: (PlayMode) -> Unit, onSignIn: (() -> Unit)?,
) {
    val t = st.timeline
    val opening by produceState<OpeningBook.Opening?>(null, t.nodes.size, t.startFen) { value = withContext(Dispatchers.Default) { OpeningTracker.at(t) } }
    val inGame = st.phase == OnlinePhase.PLAYING || st.phase == OnlinePhase.FINISHED
    val g = st.game.takeIf { inGame }
    val opp = st.opponentSide
    BoardScreenLayout(Modifier.fillMaxSize()) {
        ShellHeader(opening, t.nodes.isEmpty(), "Play Online" + if (inGame) " · ${TimeControl.byId(g?.timeControl ?: st.timeControl.id).label}" else "", emptyList(), menu)
        MoveStrip(t, showAccuracy = false, onGoTo = null)
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(StatusGap)) {
            Box(Modifier.fillMaxWidth()) { PlayHubTabs(PlayMode.ONLINE, onChange = onPlayMode) }
            if (g != null) PlayerBar("@${g.nameOf(opp)}", g.ratingOf(opp), opp, st)
            else Row(Modifier.fillMaxWidth().heightIn(min = StatusRowH * 2 + StatusGap), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("@$username", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Online rating ${st.rating}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (onSignIn != null && c.available) TextButton(onClick = onSignIn) { Text("Sign in to keep it", maxLines = 1) }
            }
        }
        Spacer(Modifier.height(12.dp)) // where the other modes have their eval bar
        ChessBoard(
            position = t.position,
            modifier = Modifier.fillMaxSize(),
            flipped = inGame && st.mySide == Side.BLACK,
            lastMove = t.currentNode?.move,
            selected = st.selected,
            targets = st.targets,
            onTap = if (inGame) c::onSquareTap else null,
        )
        if (g != null) {
            Box(Modifier.padding(horizontal = 8.dp)) { PlayerBar("@$username", g.ratingOf(st.mySide), st.mySide, st) }
            if (st.phase == OnlinePhase.FINISHED) FinishedButtons(st, c) else GameButtons(st, c)
            GameStatusRow(st)
        } else if (inGame) {
            WaitRow("Joining the game…", null)
            Spacer(Modifier.height(GameBarH)); Spacer(Modifier.height(BottomH))
        } else {
            val searching = st.phase != OnlinePhase.LOBBY
            TimeControlRow(st.timeControl, enabled = !searching && c.available, onPick = c::setTimeControl)
            RatingRow(st, c, enabled = !searching && c.available)
            when {
                !c.available -> Text(
                    "Online play needs the cloud build (Firebase).", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = BottomH).padding(horizontal = 12.dp, vertical = 10.dp),
                )
                searching -> WaitRow(searchText(st), c::cancelSearch)
                else -> MatchRow(st, c)
            }
        }
    }
    st.pendingPromotion?.let { PromotionDialog(st.timeline.position.sideToMove, c::choosePromotion) }
    st.message?.let { m ->
        AlertDialog(onDismissRequest = c::clearMessage, confirmButton = { TextButton(onClick = c::clearMessage) { Text("OK") } }, text = { Text(m) })
    }
}

/** The last docked row: as tall as the mode bar, whose switch has a 48 dp touch target. */
private val BottomH = 48.dp

private fun searchText(st: OnlineUiState): String {
    val r = st.searchRange
    return when {
        st.phase == OnlinePhase.CONNECTING -> "Connecting…"
        st.room != null -> "Waiting for your friend in room ${st.room.code}…"
        r == null || st.filter.delta == null -> "Searching (${st.timeControl.label})…"
        else -> "Searching ${r.first}–${r.last} (${st.timeControl.id})…"
    }
}

@Composable
private fun WaitRow(text: String, onCancel: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = BottomH).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

/**
 * Bullet | Blitz | Rapid | Classical (Total 45+30) in one row: the class above, the clock below.
 * Shared by the online lobby and the Challenge dialog. It has nothing to do with the Move timer.
 */
@Composable
internal fun TimeControlRow(selected: TimeControl, enabled: Boolean, modifier: Modifier = Modifier, onPick: (TimeControl) -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (tc in TimeControl.entries) {
            val on = tc == selected
            val total = tc.group == TimeControl.Group.CLASSICAL
            Surface(
                onClick = { onPick(tc) }, enabled = enabled, selected = on, shape = RoundedCornerShape(10.dp),
                color = if (on) MrTokens.AccentPrimary else MrTokens.BgSurface,
                contentColor = if (on) MrTokens.OnAccentDark else MrTokens.TextPrimary,
                border = BorderStroke(1.dp, if (on) MrTokens.AccentPrimaryLight else MrTokens.BorderSubtle),
                modifier = Modifier.weight(if (total) 1.5f else 1f).heightIn(min = 42.dp).alpha(if (enabled) 1f else 0.5f)
                    .semantics { contentDescription = tc.label },
            ) {
                Column(Modifier.padding(horizontal = 1.dp, vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(tc.group.label, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
                    Text(tc.short, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun RatingRow(st: OnlineUiState, c: OnlineController, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = GameBarH).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Opponent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        RatingFilter.entries.forEach { f -> FilterChip(st.filter == f, { c.setFilter(f) }, { Text(f.label, maxLines = 1) }, enabled = enabled) }
    }
}

@Composable
private fun MatchRow(st: OnlineUiState, c: OnlineController) {
    var joining by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = BottomH).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = c::findMatch, modifier = Modifier.weight(1.3f).heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MrTokens.AccentPrimary, contentColor = MrTokens.OnAccentDark),
        ) { Text("Find Match", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        OutlinedButton(onClick = { joining = true }, modifier = Modifier.weight(1f).heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text("Join with code", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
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
                    Text("Time control of the challenge", style = MaterialTheme.typography.labelLarge)
                    TimeControl.entries.forEach { e ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { tc = e }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = tc == e, onClick = { tc = e }); Text(e.label)
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { joining = false; valid?.let { c.joinRoom(it, tc, null, rated = true) } }, enabled = valid != null) { Text("Join") } },
            dismissButton = { TextButton(onClick = { joining = false }) { Text("Cancel") } },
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
        color = when { running && low -> MrTokens.SemanticCrimson; running -> MrTokens.AccentPrimary; else -> MrTokens.BgElevated },
        contentColor = if (running) MrTokens.OnAccentDark else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(formatClock(ms), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 76.dp).padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 1, softWrap = false)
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
    Row(Modifier.fillMaxWidth().heightIn(min = GameBarH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            st.drawOfferedToMe -> {
                Button(onClick = c::acceptDraw, modifier = Modifier.weight(1f)) { Text("Accept draw") }
                OutlinedButton(onClick = c::declineDraw, modifier = Modifier.weight(1f)) { Text("Decline") }
            }
            st.canAbort -> OutlinedButton(onClick = c::abort, modifier = Modifier.weight(1f)) { Text("Abort") }
            else -> {
                OutlinedButton(onClick = { confirmResign = true }, modifier = Modifier.weight(1f)) { Text("Resign") }
                OutlinedButton(onClick = c::offerDraw, enabled = !st.drawOfferedByMe, modifier = Modifier.weight(1f)) {
                    Text(if (st.drawOfferedByMe) "Draw offered" else "Offer draw")
                }
            }
        }
    }
    if (confirmResign) AlertDialog(
        onDismissRequest = { confirmResign = false },
        title = { Text("Resign this game?") },
        confirmButton = { Button(onClick = { confirmResign = false; c.resign() }) { Text("Resign") } },
        dismissButton = { TextButton(onClick = { confirmResign = false }) { Text("Cancel") } },
    )
}

@Composable
private fun FinishedButtons(st: OnlineUiState, c: OnlineController) {
    Row(Modifier.fillMaxWidth().heightIn(min = GameBarH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val pad = PaddingValues(horizontal = 6.dp)
        Button(onClick = c::review, enabled = st.timeline.nodes.isNotEmpty(), contentPadding = pad, modifier = Modifier.weight(1.2f)) { Text("Engine Review", maxLines = 1, softWrap = false) }
        OutlinedButton(onClick = { c.leaveGame(); c.findMatch() }, contentPadding = pad, modifier = Modifier.weight(1f)) { Text("New match", maxLines = 1, softWrap = false) }
        TextButton(onClick = c::leaveGame, contentPadding = pad) { Text("Lobby", maxLines = 1) }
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
    Row(Modifier.fillMaxWidth().heightIn(min = BottomH).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = if (g.finished) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(g.termination?.takeIf { g.finished }?.let { "  · $it" } ?: "", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        st.ratingChange?.takeIf { g.finished }?.let { d ->
            Text("${st.rating} (${if (d >= 0) "+" else "−"}${kotlin.math.abs(d)})", fontWeight = FontWeight.Bold, maxLines = 1, color = if (d >= 0) MrTokens.SemanticEmerald else MrTokens.SemanticCrimson)
        }
    }
}
