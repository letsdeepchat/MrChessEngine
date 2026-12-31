package com.mrchess.app.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.MrTokens
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal val HeaderH = 48.dp
/** The sticky row under the header: Play's modes, Live's time controls, Learn's tabs, the puzzle tiers. */
internal val TabsH = 40.dp
internal val StripH = 36.dp
/** Gap between the status rows. */
internal val StatusGap = 3.dp
/** The evaluation bar (or empty space) right above the board. */
private val MeterH = 12.dp
/** Each of the three docked rows under the board. */
internal val DockRowH = 48.dp
/** Smallest board, for split screen and tiny windows. */
private val MinBoard = 160.dp
private val HandleH = 24.dp
/** px/s: a flick faster than this decides which way the panel goes. */
private const val SETTLE_SPEED = 300f

/**
 * On a small phone (360 × 640 dp with a button bar) the rows around the board leave it little room, so
 * everything is drawn up to 15 % smaller there and the board gains that space. Never with a large font.
 */
@Composable
internal fun FitSmallPhone(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val conf = LocalConfiguration.current
    val h = conf.screenHeightDp
    val scale = if (h in 480 until 620 && conf.screenWidthDp < h && density.fontScale <= 1.1f) (h / 668f).coerceIn(0.85f, 1f) else 1f
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
}

/** One status row above the board; it grows with the font, the same on every screen. */
internal fun Density.statusRowHeight(): Dp = 24.dp * fontScale.coerceAtLeast(1f)
internal val StatusRowH: Dp @Composable get() = LocalDensity.current.statusRowHeight()

/** Where the board goes, in px. Depends only on the window and the font size, never on a screen's content. */
internal data class BoardFrame(val left: Int, val top: Int, val size: Int)

/**
 * The one place that decides the board's position: as wide as the window allows and centred between
 * the header and the bottom bar, moved only as far as the reserved rows above (tabs, move strip, two
 * status rows, eval bar) and below (three docked rows) need. On short windows the board shrinks.
 */
internal fun Density.boardFrame(w: Int, h: Int): BoardFrame {
    val above = (HeaderH + TabsH + StripH + statusRowHeight() * 2 + StatusGap * 2 + MeterH).roundToPx()
    val below = (DockRowH * 3 + 4.dp * (fontScale - 1f).coerceAtLeast(0f) * 3).roundToPx()
    val size = minOf(w, maxOf(h - above - below, minOf(MinBoard.roundToPx(), h)))
    // In a window too short for everything the rows above give way first; buttons never do.
    val top = ((h - size) / 2).coerceAtLeast(above).coerceAtMost((h - below - size).coerceAtLeast(0))
    return BoardFrame((w - size) / 2, top, size)
}

/** How far a [BoardScaffold]'s panel is pulled up over the board. The board itself never moves. */
@Stable
class PanelState {
    internal var lift by mutableFloatStateOf(0f)
    internal var max = 0f

    /** Pulled up: the list covers the board. */
    val open by derivedStateOf { lift > 0f && lift >= max * 0.9f }

    internal suspend fun settle(open: Boolean) = animate(lift, if (open) max else 0f) { v, _ -> lift = v }
    suspend fun collapse() { if (lift > 0f) settle(false) }
    internal suspend fun toggle() = settle(lift < max / 2)
    internal fun drag(up: Float): Float { val was = lift; lift = (lift + up).coerceIn(0f, max); return lift - was }

    /** Scrolling up first pulls the panel up, then scrolls its content; scrolling down is the reverse. */
    internal val scroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource) =
            if (available.y < 0 && lift < max) Offset(0f, -drag(-available.y)) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
            if (available.y > 0 && lift > 0f) Offset(0f, -drag(-available.y)) else Offset.Zero
        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val v = consumed.y + available.y
            if (lift > 0f && lift < max) settle(if (abs(v) > SETTLE_SPEED) v < 0 else lift > max / 2)
            return Velocity.Zero
        }
    }
}

/**
 * The shell of every screen with a chessboard: Play (three modes), Learn, Review, Import, Puzzles and
 * Live. [boardFrame] fixes the board; everything else lives in a slot of fixed size around it, so no
 * content can push it:
 *
 *  - [header]: 48 dp, at the very top; [above]: from there to the eval bar; [meter]: that bar;
 *  - [below]: the docked rows under the board. Without a [panel] and [footer] it fills the rest;
 *  - [panel]: a scrolling region under them. It can be pulled up over the board to read long lists;
 *  - [footer]: pinned to the bottom edge.
 */
@Composable
internal fun BoardScaffold(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    above: @Composable ColumnScope.() -> Unit,
    meter: @Composable () -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {},
    panelState: PanelState = remember { PanelState() },
    panel: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    board: @Composable () -> Unit,
) {
    val slot = Arrangement.spacedBy(StatusGap)
    Layout(
        content = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { header() }
            Column(Modifier.fillMaxSize().clipToBounds(), verticalArrangement = slot, content = above)
            Box(Modifier.fillMaxSize()) { meter() }
            Box(Modifier.fillMaxSize()) { board() }
            Column(Modifier.fillMaxWidth(), verticalArrangement = if (panel == null && footer == null) Arrangement.SpaceEvenly else Arrangement.Top, content = below)
            Box(Modifier.fillMaxWidth()) { footer?.invoke() }
            if (panel != null) Panel(panelState, panel)
        },
        modifier = modifier.fillMaxSize(),
    ) { ms, cons ->
        val w = cons.maxWidth
        val h = cons.maxHeight
        val f = boardFrame(w, h)
        val headerH = HeaderH.roundToPx()
        val meterH = MeterH.roundToPx()
        val bottom = f.top + f.size
        fun fixed(hh: Int) = Constraints.fixed(w, hh.coerceAtLeast(0))
        val head = ms[0].measure(fixed(headerH))
        val over = ms[1].measure(fixed(f.top - meterH - headerH))
        val bar = ms[2].measure(fixed(meterH))
        val squares = ms[3].measure(Constraints.fixed(f.size, f.size))
        val foot = ms[5].measure(Constraints(minWidth = w, maxWidth = w, maxHeight = h))
        val room = (h - bottom - foot.height).coerceAtLeast(0)
        val dock = ms[4].measure(if (panel == null && footer == null) fixed(room) else Constraints(minWidth = w, maxWidth = w, maxHeight = room))
        layout(w, h) {
            head.place(0, 0)
            over.place(0, headerH)
            bar.place(0, f.top - meterH)
            squares.place(f.left, f.top)
            dock.place(0, bottom)
            if (panel != null) {
                val base = room - dock.height
                panelState.max = (dock.height + f.size).toFloat()
                val lift = panelState.lift.roundToInt().coerceAtMost(dock.height + f.size)
                ms[6].measure(fixed(base + lift)).place(0, bottom + dock.height - lift, zIndex = 1f)
            }
            foot.place(0, h - foot.height, zIndex = 2f)
        }
    }
}

@Composable
private fun Panel(state: PanelState, content: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberScrollState()
    val lifted by remember { derivedStateOf { state.lift > state.max / 2 && state.lift > 0f } }
    val turn by animateFloatAsState(if (lifted) 180f else 0f, label = "panelChevron")
    // Typing into a field of the panel needs room above the keyboard; a field above the board does not.
    var focused by remember { mutableStateOf(false) }
    val typing = focused && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(typing) { if (typing) state.settle(true) }
    Surface(color = MrTokens.BgCanvas, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(
                Modifier.fillMaxWidth().height(HandleH)
                    .draggable(rememberDraggableState { d -> state.drag(-d) }, Orientation.Vertical, onDragStopped = { v -> state.settle(if (abs(v) > SETTLE_SPEED) v < 0 else state.lift > state.max / 2) })
                    .clickable(onClickLabel = if (lifted) "Show less" else "Show more") { scope.launch { if (lifted) list.animateScrollTo(0); state.toggle() } }
                    .semantics { contentDescription = "Details" },
                contentAlignment = Alignment.Center,
            ) {
                // ↓ while more is hidden below, ↑ to fold it away again, nothing when it all fits.
                if (lifted || list.canScrollForward) Box(
                    Modifier.size(44.dp, 20.dp).background(AccentBrush, RoundedCornerShape(50)), contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(20.dp).rotate(turn), tint = MrTokens.OnGradient) }
            }
            Column(Modifier.fillMaxWidth().weight(1f).onFocusChanged { focused = it.hasFocus }.nestedScroll(state.scroll).verticalScroll(list), content = content)
        }
    }
}
