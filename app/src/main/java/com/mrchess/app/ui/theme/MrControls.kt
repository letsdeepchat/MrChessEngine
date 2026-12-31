package com.mrchess.app.ui.theme

import com.mrchess.app.ui.tourSpot
import com.mrchess.app.ui.TourSpot
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrchess.app.R
import com.mrchess.app.ui.rememberReducedMotion
import com.mrchess.app.ui.tr
import kotlinx.coroutines.launch

/** The two-colour blend of buttons, tabs, chips, switches and the bottom bar's oval. */
val AccentBrush: Brush get() = Brush.horizontalGradient(MrTokens.ButtonGradient)

/** The same blend as a faint tint over [base], for bars and headers. */
fun accentTint(alpha: Float, base: Color = MrTokens.BgCanvas): Brush =
    Brush.horizontalGradient(MrTokens.ButtonGradient.map { it.copy(alpha = alpha * MrTokens.themeColor.tint).compositeOver(base) })

/** Behind every tab: the blend glows along the top edge and fades into the dark canvas. */
fun Modifier.landingBackground(): Modifier = this
    .background(accentTint(0.30f))
    .background(Brush.verticalGradient(0f to MrTokens.BgCanvas.copy(alpha = 0f), 0.42f to MrTokens.BgCanvas))

/** The app's mark: a white knight on light pink in every theme, the same artwork as the launcher icon. */
@Composable
fun MrLogo(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.25f)).background(BrandPink),
        contentAlignment = Alignment.Center,
    ) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.42f)) } // the launcher art keeps a wide safe zone
}

/** Choice chip: the gradient while selected, a quiet outline otherwise. */
@Composable
fun MrChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        selected = selected, onClick = onClick, enabled = enabled, shape = shape, color = MrTokens.BgSurface,
        contentColor = if (selected) MrTokens.OnGradient else MrTokens.TextPrimary,
        border = if (selected) null else MrTokens.CardBorder, modifier = modifier.alpha(if (enabled) 1f else 0.5f),
    ) {
        Box((if (selected) Modifier.background(AccentBrush) else Modifier).heightIn(min = 32.dp).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { label() }
        }
    }
}

/** On/off switch whose "on" track is the gradient. [onCheckedChange] null: the row around it handles the tap. */
@Composable
fun MrSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val x by animateDpAsState(if (checked) 22.dp else 4.dp, label = "thumb")
    Box(
        modifier.then(if (onCheckedChange != null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange).padding(vertical = 10.dp) else Modifier)
            .alpha(if (enabled) 1f else 0.5f).size(46.dp, 28.dp).clip(CircleShape)
            .background(if (checked) AccentBrush else SolidColor(MrTokens.BgElevated))
            .border(1.dp, if (checked) Color.Transparent else MrTokens.TextMuted, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) { Box(Modifier.offset(x = x).size(20.dp).background(if (checked) MrTokens.OnGradient else MrTokens.TextSecondary, CircleShape)) }
}

/** One item of [MrBottomBar]. */
class BottomTab(val label: String, val icon: ImageVector, val selected: Boolean, val spot: TourSpot? = null, val onClick: () -> Unit)

/**
 * The bottom bar. The open tab has a thin outlined oval around its icon only; the caption stays below it.
 * A tap makes the icon hop once and settle, with a light tick, and never delays the change of screen. It paints
 * under the system navigation bar and keeps its items above it.
 */
@Composable
fun MrBottomBar(tabs: List<BottomTab>) {
    Column(Modifier.background(accentTint(0.16f, MrTokens.BgNavSurface)).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 1.dp, max = 1.dp).background(Brush.horizontalGradient(MrTokens.ButtonGradient.map { it.copy(alpha = 0.45f) })))
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp, vertical = 5.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            for (t in tabs) BottomItem(t, Modifier.weight(1f).then(t.spot?.let { Modifier.tourSpot(it) } ?: Modifier))
        }
    }
}

@Composable
private fun BottomItem(t: BottomTab, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val still = rememberReducedMotion()
    val hop = remember { Animatable(0f) }
    val color = if (t.selected) MrTokens.AccentPrimaryLight else MrTokens.TextSecondary
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).selectable(t.selected, role = Role.Tab) {
            t.onClick()
            // Follows the phone's own touch-vibration setting and needs no permission.
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if (!still) scope.launch { hop.snapTo(0f); hop.animateTo(1f, tween(BOUNCE_MS, easing = LinearEasing)) }
        }.heightIn(min = 54.dp).padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.testTag(if (t.selected) "navOval" else "navIcon").size(48.dp, 28.dp)
                .then(if (t.selected) Modifier.border(1.5.dp, MrTokens.AccentPrimary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(t.icon, null, Modifier.size(22.dp).graphicsLayer {
            val b = bounce(hop.value)
            translationY = -7f * density * b; rotationZ = 9f * b
            scaleX = 1f + 0.16f * b; scaleY = scaleX
        }, tint = color) }
        Text(t.label, color = color, maxLines = 1, softWrap = false, fontSize = 11.sp, lineHeight = 13.sp, overflow = TextOverflow.Visible, fontWeight = if (t.selected) FontWeight.Bold else FontWeight.Medium)
    }
}

/** How long the tap bounce takes to settle. */
private const val BOUNCE_MS = 260

/** One damped swing: up fast, back through the middle once, and at rest at the end. [t] and the result start and end at 0. */
internal fun bounce(t: Float): Float = kotlin.math.sin(t * 2f * Math.PI.toFloat()) * (1f - t) * (1f - t)

/** A titled block of choices in a [DropdownSelector]. */
class DropdownGroup<T>(val title: String?, val items: List<T>)

/**
 * A compact picker: a small [label] over the chosen value, and a chevron that turns while the list is
 * open. Two of them share a row on a 360 dp phone, so [short] is what the closed button shows.
 */
@Composable
fun <T> DropdownSelector(
    label: String, value: T, groups: List<DropdownGroup<T>>, text: (T) -> String, onPick: (T) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, short: (T) -> String = text,
) {
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Box(modifier) {
        Surface(
            onClick = { open = true }, enabled = enabled, shape = RoundedCornerShape(12.dp), color = MrTokens.BgSurface, contentColor = MrTokens.TextPrimary,
            border = BorderStroke(1.dp, if (enabled) AccentBrush else SolidColor(MrTokens.BorderSubtle)),
            modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f).semantics { contentDescription = "$label: ${text(value)}"; role = Role.DropdownList },
        ) {
            Row(Modifier.background(accentTint(0.16f, MrTokens.BgSurface)).heightIn(min = 44.dp).padding(start = 12.dp, end = 6.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(label), fontSize = 10.sp, lineHeight = 12.sp, color = MrTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(short(value), fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(22.dp).rotate(turn), tint = MrTokens.AccentPrimaryLight)
            }
        }
        DropdownMenu(open, { open = false }, containerColor = MrTokens.BgElevated, shape = RoundedCornerShape(16.dp), border = MrTokens.CardBorder) {
            groups.forEachIndexed { i, g ->
                if (i > 0 && g.title != null) HorizontalDivider(color = MrTokens.BorderSubtle)
                g.title?.let { Text(tr(it), Modifier.padding(start = 14.dp, top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimaryLight) }
                for (item in g.items) DropdownMenuItem(
                    text = { Text(text(item), fontWeight = if (item == value) FontWeight.Bold else FontWeight.Normal) },
                    trailingIcon = if (item == value) ({ Icon(Icons.Filled.Check, "Selected", tint = MrTokens.AccentPrimaryLight) }) else null,
                    onClick = { open = false; onPick(item) },
                )
            }
        }
    }
}

/**
 * A chevron at the bottom of a scrolling area: it says that more follows, and a tap scrolls one step
 * further. It fades out at the end of the list and never takes space.
 */
@Composable
fun BoxScope.ScrollHint(state: ScrollableState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val shown by animateFloatAsState(if (state.canScrollForward) 1f else 0f, label = "scrollHint")
    if (shown == 0f) return
    Surface(
        onClick = { scope.launch { state.animateScrollBy(600f) } }, shape = CircleShape, color = Color.Transparent, contentColor = MrTokens.OnGradient,
        modifier = modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).alpha(shown * 0.92f).semantics { contentDescription = "Scroll down for more" },
    ) { Box(Modifier.size(32.dp).background(AccentBrush), contentAlignment = Alignment.Center) { Icon(Icons.Filled.KeyboardArrowDown, null) } }
}
