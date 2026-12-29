package com.mrchess.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Violet card: 16 dp corners, a subtle vertical gradient, a 1 dp hairline and 16 dp
 * padding. An optional [accent] draws a slim category bar along the top edge.
 */
@Composable
fun WalnutCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val body: @Composable () -> Unit = {
        Column(Modifier.background(MrTokens.CardGradient)) {
            if (accent != null) Box(Modifier.fillMaxWidth().heightIn(min = 4.dp, max = 4.dp).background(accent))
            Column(Modifier.padding(padding), content = content)
        }
    }
    if (onClick != null) Surface(
        onClick = onClick, interactionSource = interaction, shape = shape, color = MrTokens.BgSurface,
        border = MrTokens.CardBorder, shadowElevation = 2.dp, modifier = modifier.pressScale(interaction),
    ) { body() }
    else Surface(shape = shape, color = MrTokens.BgSurface, border = MrTokens.CardBorder, shadowElevation = 2.dp, modifier = modifier) { body() }
}

/** Tonal chip: 16 % tint of [accent] with a 30 % border and crisp foreground text. */
@Composable
fun TonalPill(text: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(color = MrTokens.tonal(accent), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(accent), modifier = modifier) {
        Text(
            text, color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Ignores repeated taps within [windowMs] (Start Match, Sign Out, Skip, Refresh…). */
@Composable
fun rememberDebounced(windowMs: Long = 600, action: () -> Unit): () -> Unit {
    var last by remember { mutableLongStateOf(0L) }
    return {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - last >= windowMs) { last = now; action() }
    }
}

/** Full-width Sign Out: the destructive gradient, a confirmation, and a spinner while it runs. */
@Composable
fun SignOutButton(onSignOut: () -> Unit, busy: Boolean, modifier: Modifier = Modifier) {
    var confirm by remember { mutableStateOf(false) }
    GradientButton({ confirm = true }, modifier.fillMaxWidth(), kind = ButtonKind.DESTRUCTIVE, loading = busy) {
        if (!busy) { Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(20.dp)); Spacer(Modifier.width(ButtonIconGap)) }
        ButtonLabel(if (busy) "Signing out…" else "Sign Out")
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        containerColor = MrTokens.BgElevated,
        titleContentColor = MrTokens.TextPrimary,
        textContentColor = MrTokens.TextSecondary,
        icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MrTokens.SemanticCrimson) },
        title = { Text("Sign out?") },
        text = { Text("Your games stay on this phone. Sign in again any time to back them up and sync.") },
        confirmButton = { DestructiveButton({ confirm = false; onSignOut() }) { ButtonLabel("Sign Out") } },
        dismissButton = { SecondaryButton({ confirm = false }) { ButtonLabel("Cancel") } },
    )
}
