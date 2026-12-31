package com.mrchess.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import com.mrchess.app.ui.theme.MrSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.ui.theme.MrLogo
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ScrollHint

/** One row of ⋮, More or Settings. The same objects are shown in every place, so they can't disagree. */
@Immutable
data class MenuRow(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    /** Non-null: an on/off setting with a switch. */
    val checked: Boolean? = null,
    /** Non-null: one choice of several, with a radio button. */
    val selected: Boolean? = null,
    /** The current value, shown before the chevron. */
    val badge: String? = null,
    /** Two-colour dot in place of the icon (theme colours). */
    val swatch: List<Color>? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit = {},
) {
    /** Switches and choices leave the menu open; actions close it. */
    val staysOpen get() = checked != null || selected != null
}

@Immutable
data class MenuGroup(val title: String, val rows: List<MenuRow>)

internal const val MATCH_GROUP = "Match utilities"

/** Puts a screen's own actions first in the "Match utilities" card. */
internal fun List<MenuGroup>.withMatchRows(own: List<MenuRow>): List<MenuGroup> = when {
    own.isEmpty() -> this
    firstOrNull()?.title == MATCH_GROUP -> listOf(MenuGroup(MATCH_GROUP, own + first().rows)) + drop(1)
    else -> listOf(MenuGroup(MATCH_GROUP, own)) + this
}

/** The ⋮ button and its sheet. */
@Composable
internal fun OverflowMenu(groups: List<MenuGroup>) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, Modifier.tourSpot(TourSpot.MENU)) { Icon(Icons.Filled.MoreVert, "More options") }
    if (open) MenuSheet(groups) { open = false }
}

/** Grouped cards in a bottom sheet: the ⋮ menu, and the pickers of Settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuSheet(groups: List<MenuGroup>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        val scroll = rememberScrollState()
        Box {
            Column(Modifier.verticalScroll(scroll).padding(horizontal = 12.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                groups.forEach { MenuCard(it, onAction = onDismiss) }
            }
            ScrollHint(scroll)
        }
    }
}

/** A labelled card with a 1 dp divider between every two rows. */
@Composable
internal fun MenuCard(group: MenuGroup, modifier: Modifier = Modifier, onAction: () -> Unit = {}) {
    if (group.rows.isEmpty()) return
    Column(modifier) {
        Text(
            tr(group.title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimaryLight,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        )
        Surface(shape = RoundedCornerShape(16.dp), color = MrTokens.BgSurface, border = MrTokens.CardBorder) {
            Column {
                group.rows.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(thickness = 1.dp, color = MrTokens.BorderSubtle)
                    MenuRowView(r, onAction)
                }
            }
        }
    }
}

@Composable
private fun MenuRowView(r: MenuRow, onAction: () -> Unit) {
    val click = { if (!r.staysOpen) onAction(); r.onClick() }
    val action = when {
        r.checked != null -> Modifier.toggleable(r.checked, role = Role.Switch) { click() }
        r.selected != null -> Modifier.selectable(r.selected, role = Role.RadioButton, onClick = click)
        else -> Modifier.clickable(role = Role.Button, onClick = click)
    }
    val tint = if (r.destructive) MrTokens.SemanticCrimson else MrTokens.AccentPrimary
    Row(
        Modifier.fillMaxWidth().then(action).heightIn(min = 56.dp).padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (r.swatch != null) Box(Modifier.size(24.dp).background(Brush.horizontalGradient(r.swatch), CircleShape))
            else Icon(r.icon, null, Modifier.size(22.dp), tint = tint)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr(r.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (r.destructive) MrTokens.SemanticCrimson else MrTokens.TextPrimary,
            )
            Text(r.subtitle, style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when {
            r.checked != null -> MrSwitch(r.checked, onCheckedChange = null, Modifier.scale(0.85f))
            r.selected != null -> RadioButton(r.selected, onClick = null)
            else -> {
                if (r.badge != null) Text(r.badge, style = MaterialTheme.typography.labelMedium, color = MrTokens.AccentPrimaryLight, maxLines = 1)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MrTokens.TextMuted)
            }
        }
    }
}

/** The 48 dp top bar of the screens without an opening name: title, optional extras, ⋮. */
@Composable
internal fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, menu: List<MenuGroup> = emptyList(), extras: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = HeaderH).padding(start = if (onBack == null) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) }
        else if (LocalDensity.current.fontScale <= 1.2f) { MrLogo(28.dp); Spacer(Modifier.width(10.dp)) } // large fonts need the room
        Text(tr(title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        extras()
        if (menu.isNotEmpty()) OverflowMenu(menu)
    }
}
