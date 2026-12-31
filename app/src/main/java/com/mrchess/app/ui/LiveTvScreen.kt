package com.mrchess.app.ui

import com.mrchess.core.engine.Score
import com.mrchess.app.ui.theme.tabular
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.TightButtonPadding
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.mrchess.app.ui.theme.ButtonLabel
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
fun LiveTvScreen(st: TvUiState, c: LiveTvController, menu: List<MenuGroup>, banner: @Composable () -> Unit = {}) {
    // Stream only while this tab is on screen and the app is in the foreground.
    LifecycleStartEffect(c) {
        c.start()
        onStopOrDispose { c.stop() }
    }
    val scope = rememberCoroutineScope()
    val panel = remember { PanelState() }
    val frame = st.frame
    val top = st.bottom.opposite
    BoardScaffold(
        header = {
            ScreenHeader("Live", menu = menu) {
                // Never "LIVE" over a board that has stopped moving.
                if (frame != null && !st.connecting && st.error == null) Surface(color = MrTokens.SemanticCrimson, contentColor = MrTokens.OnAccent, shape = RoundedCornerShape(50)) {
                    Text("LIVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
                IconButton(onClick = c::flip) { Icon(Icons.Filled.SwapVert, "Flip board") }
            }
        },
        above = {
            StickyTabs(TvChannel.entries, st.channel, TvChannel::label, onSelect = c::selectChannel)
            Row(Modifier.fillMaxWidth().height(StripH).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (st.connecting && st.error == null) { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp); Spacer(Modifier.width(6.dp)) }
                Text(
                    when {
                        st.error != null -> st.error
                        st.ended != null -> st.ended
                        st.connecting || frame == null -> "Connecting…"
                        st.featured -> "Featured ${st.channel.label.lowercase()} game · the next one follows by itself"
                        else -> "Watching a game you picked"
                    },
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            TvPlayerBar(if (top == Side.WHITE) st.white else st.black, top, frame)
        },
        meter = { LiveEvalBar(st.eval.takeIf { frame != null }, st.bottom == Side.BLACK) },
        below = {
            TvPlayerBar(if (st.bottom == Side.WHITE) st.white else st.black, st.bottom, frame)
            LiveMoves(st.moves)
        },
        panelState = panel,
        panel = {
            if (!st.featured) SecondaryButton(c::watchFeatured, Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentPadding = TightButtonPadding) { ButtonLabel("Back to featured game") }
            // ---- best ongoing games of the channel: last in the scrolling region
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Top ${st.channel.label} Games", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = c::refreshGames) { Icon(Icons.Filled.Refresh, "Refresh") }
            }
            if (st.loadingGames) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
            else if (st.games.isEmpty()) Text("No games listed right now.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
            st.games.forEach { g ->
                val watching = !st.featured && g.id == st.gameId
                Surface(
                    onClick = { c.watch(g); scope.launch { panel.collapse() } },
                    color = if (watching) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp).heightIn(min = 52.dp),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        TvName(g.white, Side.WHITE)
                        TvName(g.black, Side.BLACK)
                    }
                }
            }
            // Only while the list is pulled up over the board, never beside a visible one.
            if (panel.open) banner()
        },
    ) {
        if (frame != null) ChessBoard(position = frame.position, modifier = Modifier.fillMaxSize(), flipped = st.bottom == Side.BLACK, lastMove = frame.lastMove, onTap = null)
        else Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize().testTag("chessboard")) {}
    }
}

/** Who stands better, right above the board: White's share fills from White's side, with the score on the leader's part. */
@Composable
private fun LiveEvalBar(score: Score?, flipped: Boolean) {
    val shown by animateFloatAsState((score?.winningChances ?: 0.0).toFloat(), tween(350), label = "liveEval")
    val text = score?.let { s -> s.mate?.let { m -> if (m > 0) "M$m" else "-M${-m}" } ?: "%+.1f".format(java.util.Locale.US, (s.cp ?: 0) / 100.0) } ?: ""
    val whiteAhead = (score?.comparable ?: 0) >= 0
    Box(Modifier.fillMaxSize().testTag("liveEval").semantics(mergeDescendants = true) { contentDescription = if (score == null) "Evaluation" else "Evaluation $text" }) {
        EvalBar(shown.toDouble(), flipped, Modifier.fillMaxSize())
        // Sized by the bar, not by the phone's font size.
        val size = with(LocalDensity.current) { 10.dp.toSp() }
        Text(
            text, Modifier.align(if (whiteAhead != flipped) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 6.dp).clearAndSetSemantics {},
            color = if (whiteAhead) MrTokens.BoardInk else MrTokens.EvalWhite, fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        )
    }
}

/** The game so far on one line, "1. e4 e5  2. Nf3 Nc6 …", always scrolled to the newest move. */
@Composable
private fun LiveMoves(moves: List<String>) {
    val list = rememberLazyListState()
    LaunchedEffect(moves) { if (moves.isNotEmpty()) list.animateScrollToItem(moves.lastIndex) }
    LazyRow(
        Modifier.fillMaxWidth().height(StripH).testTag("liveMoves"), list, contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (moves.isEmpty()) item { Text("No moves yet", style = MaterialTheme.typography.labelMedium, color = MrTokens.TextMuted) }
        itemsIndexed(moves) { i, m ->
            val newest = i == moves.lastIndex
            Text(m, style = MaterialTheme.typography.labelLarge.tabular(), fontWeight = if (newest) FontWeight.Bold else FontWeight.Normal, color = if (newest) MrTokens.AccentPrimary else MrTokens.TextPrimary, maxLines = 1, softWrap = false)
        }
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
        color = Color.Transparent,
        contentColor = if (running) MrTokens.OnGradient else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(LichessTv.formatClock(sec), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.background(if (running) AccentBrush else SolidColor(MrTokens.BgSurface)).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
