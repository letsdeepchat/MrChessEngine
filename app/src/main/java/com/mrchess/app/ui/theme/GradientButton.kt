package com.mrchess.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What a horizontal button means; each has its own two-colour blend. */
enum class ButtonKind { PRIMARY, SECONDARY, DESTRUCTIVE }

private val ButtonShape = RoundedCornerShape(14.dp)
private val ButtonMinHeight = 44.dp
private val ButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
/** For buttons that share a narrow row. */
val TightButtonPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
val ButtonIconGap = 6.dp

/**
 * The one horizontal button of the app: a left-to-right blend of two colours, 14 dp corners, 44 dp
 * tall (48 dp touch target), a ripple and a slight press scale. [ButtonKind.SECONDARY] is the same
 * blend as a dark tint with a gradient border, for the lesser of two choices. Disabled buttons are
 * flat slate; [loading] shows a spinner and ignores taps.
 */
@Composable
fun GradientButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, kind: ButtonKind = ButtonKind.PRIMARY,
    loading: Boolean = false, contentPadding: PaddingValues = ButtonPadding, minHeight: Dp = ButtonMinHeight, content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val on = enabled && !loading
    val colors = if (kind == ButtonKind.DESTRUCTIVE) MrTokens.DestructiveGradient else MrTokens.ButtonGradient
    val secondary = kind == ButtonKind.SECONDARY
    val onFill = if (kind == ButtonKind.DESTRUCTIVE) Color.White else MrTokens.OnGradient
    val fill = when {
        !enabled -> SolidColor(MrTokens.DisabledFill)
        secondary -> Brush.horizontalGradient(colors.map { it.copy(alpha = if (pressed) 0.42f else 0.28f).compositeOver(MrTokens.BgSurface) })
        else -> Brush.horizontalGradient(if (pressed) colors.map { Color.White.copy(alpha = 0.08f).compositeOver(it) } else colors)
    }
    Surface(
        onClick = onClick, enabled = on, interactionSource = interaction, shape = ButtonShape, color = Color.Transparent,
        contentColor = when { !enabled -> MrTokens.DisabledText; secondary -> MrTokens.TextPrimary; else -> onFill },
        border = if (secondary && enabled) BorderStroke(1.dp, Brush.horizontalGradient(colors.map { Color.White.copy(alpha = 0.22f).compositeOver(it) })) else null,
        shadowElevation = if (on && !secondary) 2.dp else 0.dp,
        modifier = modifier.pressScale(interaction).semantics { role = Role.Button },
    ) {
        Row(
            Modifier.background(fill).heightIn(min = minHeight).padding(contentPadding),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), color = if (secondary) MrTokens.TextPrimary else onFill, strokeWidth = 2.dp)
                Spacer(Modifier.width(ButtonIconGap))
            }
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) { content() }
        }
    }
}

/** [GradientButton] for the lesser choice beside a main one, and for quiet standalone actions. */
@Composable
fun SecondaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = ButtonPadding, content: @Composable RowScope.() -> Unit) =
    GradientButton(onClick, modifier, enabled, ButtonKind.SECONDARY, contentPadding = contentPadding, content = content)

/** [GradientButton] for resign, delete, clear and reset. */
@Composable
fun DestructiveButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = ButtonPadding, content: @Composable RowScope.() -> Unit) =
    GradientButton(onClick, modifier, enabled, ButtonKind.DESTRUCTIVE, contentPadding = contentPadding, content = content)

/** A one-line button label in the chosen app language. */
@Composable
fun ButtonLabel(text: String, modifier: Modifier = Modifier) =
    Text(com.mrchess.app.ui.tr(text), modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
