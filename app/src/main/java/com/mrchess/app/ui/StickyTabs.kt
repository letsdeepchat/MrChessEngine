package com.mrchess.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrchess.app.ui.theme.MrTokens

/**
 * The one tab bar: Play's modes, Live's time controls and Learn's sections, [TabsH] tall with the same
 * padding, font and pill everywhere, so changing screens never moves it.
 */
@Composable
fun <T> StickyTabs(items: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    // The longest label must stay whole on a 360 dp phone with large fonts.
    val size = (13f / LocalDensity.current.fontScale.coerceIn(1f, 1.3f)).sp
    val pill = RoundedCornerShape(50)
    Surface(
        shape = pill, color = MrTokens.BgSurface, border = MrTokens.CardBorder,
        modifier = modifier.fillMaxWidth().height(TabsH).padding(horizontal = 8.dp, vertical = 1.dp),
    ) {
        Row(Modifier.padding(3.dp).selectableGroup()) {
            for (item in items) {
                val on = item == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(pill)
                        .then(if (on) Modifier.background(Brush.horizontalGradient(MrTokens.ButtonGradient)) else Modifier)
                        .selectable(on, role = Role.Tab) { onSelect(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tr(label(item)), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = size, letterSpacing = 0.sp), fontWeight = FontWeight.SemiBold,
                        color = if (on) MrTokens.OnGradient else MrTokens.TextSecondary,
                    )
                }
            }
        }
    }
}

/** Play hub tabs at the top of the Play tab: Play Bot | Two Player | Play Online. */
@Composable
fun PlayHubTabs(mode: PlayMode, onChange: (PlayMode) -> Unit) = StickyTabs(PlayMode.entries, mode, PlayMode::label, Modifier.tourSpot(TourSpot.PLAY_MODES), onSelect = onChange)
