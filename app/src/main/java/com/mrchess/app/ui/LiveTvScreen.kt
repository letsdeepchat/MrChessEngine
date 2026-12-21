package com.mrchess.app.ui

import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.mrchess.core.rules.Side
import com.mrchess.core.tv.LichessTv
import com.mrchess.core.tv.TvChannel
import com.mrchess.core.tv.TvFrame
import com.mrchess.core.tv.TvPlayer
import kotlinx.coroutines.delay

/** Live TV: top ongoing Lichess games by time control, watched move by move. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTvScreen(st: TvUiState, c: LiveTvController, menu: List<HeaderAction>) {
    // Stream only while this tab is on screen and the app is in the foreground.
    LifecycleStartEffect(c) {
        c.start()
        onStopOrDispose { c.stop() }
    }
    var menuOpen by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Live TV", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Surface(color = MrTokens.SemanticCrimson, contentColor = MrTokens.OnAccentDark, shape = RoundedCornerShape(50)) {
                Text("LIVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = c::flip) { Icon(Icons.Filled.SwapVert, "Flip board") }
            Column {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menu.forEach { a -> HeaderMenuItem(a) { menuOpen = false } }
                }
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            TvChannel.entries.forEachIndexed { i, ch ->
                SegmentedButton(
                    selected = st.channel == ch, onClick = { c.selectChannel(ch) },
                    shape = SegmentedButtonDefaults.itemShape(i, TvChannel.entries.size), icon = {},
                ) { Text(ch.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
            }
        }
        Spacer(Modifier.height(4.dp))

        // ---- the game being watched
        val frame = st.frame
        val top = st.bottom.opposite
        TvPlayerBar(if (top == Side.WHITE) st.white else st.black, top, frame)
        val status = when {
            st.error != null -> st.error
            st.ended != null -> st.ended
            st.connecting || frame == null -> "Connecting to Lichess…"
            st.featured -> "Featured ${st.channel.label.lowercase()} game · switches to the next one when it ends"
            else -> null
        }
        if (status != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (st.connecting && st.error == null) { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp); Spacer(Modifier.width(6.dp)) }
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
        if (frame != null) {
            ChessBoard(
                position = frame.position,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                flipped = st.bottom == Side.BLACK,
                lastMove = frame.lastMove,
                onTap = null,
            )
        } else {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {}
        }
        TvPlayerBar(if (st.bottom == Side.WHITE) st.white else st.black, st.bottom, frame)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!st.featured) {
                FilledTonalButton(onClick = c::watchFeatured, modifier = Modifier.weight(1f)) { Text("Back to featured game", maxLines = 1) }
            }
            st.gameId?.let { id ->
                IconButton(onClick = { runCatching { uri.openUri(LichessTv.watchUrl(id)) } }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open on Lichess") }
            }
        }

        // ---- best ongoing games of the channel
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Top ${st.channel.label.lowercase()} games now", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = c::refreshGames) { Icon(Icons.Filled.Refresh, "Refresh") }
        }
        if (st.loadingGames) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
        } else if (st.games.isEmpty()) {
            Text("No games listed right now.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        }
        st.games.forEach { g ->
            val watching = !st.featured && g.id == st.gameId
            Surface(
                color = if (watching) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp).heightIn(min = 52.dp).clickable { c.watch(g) },
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    TvName(g.white, Side.WHITE)
                    TvName(g.black, Side.BLACK)
                }
            }
        }
        Text(
            "Live games from lichess.org via its public API. Tap a game to watch it move by move.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun TvName(p: TvPlayer, side: Side) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = if (side == Side.WHITE) MrTokens.WhiteChip else MrTokens.BlackChip, shape = RoundedCornerShape(3.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MrTokens.BorderSubtle), modifier = Modifier.size(10.dp)) {}
        Spacer(Modifier.width(6.dp))
        p.title?.let { Text("$it ", color = MrTokens.AccentCoral, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium) }
        Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        p.rating?.let { Text("  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun TvPlayerBar(p: TvPlayer?, side: Side, frame: TvFrame?) {
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) { TvName(p ?: TvPlayer("…"), side) }
        TvClock(frame, side)
    }
}

/** Counts down locally between Lichess updates; only this text recomposes. */
@Composable
private fun TvClock(frame: TvFrame?, side: Side) {
    frame ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(frame) {
        while (true) { now = System.currentTimeMillis(); delay(250) }
    }
    val sec = frame.clock(side, now) ?: return
    val running = frame.position.sideToMove == side
    Surface(
        color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (running) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(LichessTv.formatClock(sec), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
