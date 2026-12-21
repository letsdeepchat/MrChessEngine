package com.mrchess.app.ui.theme

import android.app.Activity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * "Obsidian Espresso & Royal Amber": the single source of truth for every colour of the app's
 * chrome. Screens read these tokens (or the Material colour scheme built from them); no screen
 * defines its own hex colours. The user-selectable board themes ([com.mrchess.app.ui.BoardTheme])
 * are the only exception and stay independent inside a framed board border.
 *
 * Hard rules: no blue, navy, slate, cyan or indigo, and no flat neutral grey surfaces.
 */
object MrTokens {
    val BgCanvas = Color(0xFF140F0C)
    val BgNavSurface = Color(0xFF1A130F)
    val BgSurface = Color(0xFF211914)
    val BgSurfaceGradientTop = Color(0xFF261D17)
    val BgSurfaceGradientBot = Color(0xFF1E1612)
    val BgElevated = Color(0xFF2E221B)
    val BorderSubtle = Color(0xFF463428)

    val AccentGold = Color(0xFFF5A623)
    val AccentGoldPressed = Color(0xFFFFBE4F)
    val AccentCoral = Color(0xFFFF6E54)
    val AccentBerry = Color(0xFFE06C9F)

    val SemanticEmerald = Color(0xFF3ECF72)
    val SemanticAmber = Color(0xFFF7B731)
    val SemanticCrimson = Color(0xFFF05454)

    val TextPrimary = Color(0xFFFBF5EB)
    val TextSecondary = Color(0xFFCEBDA9)
    val TextMuted = Color(0xFF94806D)
    val OnAccentDark = Color(0xFF140F0C)

    /** Accuracy accents: White = warm ivory, Black = amber-bronze. */
    val WhiteSideAccent = TextPrimary
    val BlackSideAccent = Color(0xFFC98A4B)
    /** The two side chips (W / B markers, clocks): ivory and deep walnut, never grey. */
    val WhiteChip = Color(0xFFF6EEDF)
    val WhiteChipText = Color(0xFF2A1E16)
    val BlackChip = Color(0xFF3A2A20)
    val BlackChipText = TextPrimary

    /** Piece glyphs: ivory with an espresso outline, espresso with a bronze outline. */
    val PieceWhiteFill = Color(0xFFFFFBF3)
    val PieceWhiteOutline = Color(0xFF1E1510)
    val PieceBlackFill = Color(0xFF1E1510)
    val PieceBlackOutline = Color(0xFFA88B70)
    val PieceShadow = Color(0x59000000)
    /** Black's share of the evaluation bar. */
    val EvalBlack = Color(0xFF2A1E16)

    /** Category accents rotated over Learn / Puzzle cards. */
    val CategoryAccents = listOf(AccentGold, AccentCoral, AccentBerry, SemanticEmerald)

    /** Card fill: subtle vertical walnut gradient. */
    val CardGradient: Brush get() = Brush.verticalGradient(listOf(BgSurfaceGradientTop, BgSurfaceGradientBot))
    val CardBorder = BorderStroke(1.dp, BorderSubtle)

    /** Tonal fill for chips / badges: 16 % of the accent. */
    fun tonal(accent: Color): Color = accent.copy(alpha = 0.16f)
    /** Matching tonal border: 30 % of the accent. */
    fun tonalBorder(accent: Color): BorderStroke = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
}

/** Rounded shapes: 16–20 dp cards, 12–14 dp buttons. */
val MrShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val MrColorScheme = darkColorScheme(
    primary = MrTokens.AccentGold,
    onPrimary = MrTokens.OnAccentDark,
    primaryContainer = Color(0xFF4A3317),
    onPrimaryContainer = MrTokens.AccentGoldPressed,
    inversePrimary = Color(0xFF8A5A10),
    secondary = MrTokens.AccentCoral,
    onSecondary = MrTokens.OnAccentDark,
    secondaryContainer = Color(0xFF4A2A22),
    onSecondaryContainer = Color(0xFFFFC7BB),
    tertiary = MrTokens.SemanticEmerald,
    onTertiary = MrTokens.OnAccentDark,
    tertiaryContainer = Color(0xFF1F3A27),
    onTertiaryContainer = Color(0xFFB4F0C8),
    background = MrTokens.BgCanvas,
    onBackground = MrTokens.TextPrimary,
    surface = MrTokens.BgCanvas,
    onSurface = MrTokens.TextPrimary,
    surfaceVariant = MrTokens.BgElevated,
    onSurfaceVariant = MrTokens.TextSecondary,
    surfaceTint = MrTokens.AccentGold,
    inverseSurface = MrTokens.TextPrimary,
    inverseOnSurface = MrTokens.BgCanvas,
    error = MrTokens.SemanticCrimson,
    onError = MrTokens.OnAccentDark,
    errorContainer = Color(0xFF4A1F1F),
    onErrorContainer = Color(0xFFFFC9C9),
    outline = MrTokens.BorderSubtle,
    outlineVariant = Color(0xFF3A2B21),
    scrim = Color(0xCC0A0705),
    surfaceBright = MrTokens.BgElevated,
    surfaceDim = MrTokens.BgCanvas,
    surfaceContainerLowest = MrTokens.BgCanvas,
    surfaceContainerLow = MrTokens.BgSurface,
    // Menus, dialogs, sheets and snackbars sit on the elevated mahogany.
    surfaceContainer = MrTokens.BgElevated,
    surfaceContainerHigh = MrTokens.BgElevated,
    surfaceContainerHighest = Color(0xFF35271F),
)

/** Tabular figures: timers, move numbers and percentages never jitter sideways. */
const val TNUM = "tnum"

private val MrTypography: Typography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM),
        labelMedium = t.labelMedium.copy(fontFeatureSettings = TNUM),
        labelSmall = t.labelSmall.copy(fontFeatureSettings = TNUM),
    )
}

/** Any style with tabular numerals. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = TNUM)

/**
 * The app theme. Dark is the default and only chrome theme; the status and navigation bars are
 * painted espresso with light icons.
 */
@Composable
fun MrChessTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = MrTokens.BgCanvas.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = MrTokens.BgNavSurface.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    MaterialTheme(colorScheme = MrColorScheme, typography = MrTypography, shapes = MrShapes, content = content)
}

/** Tactile press feedback without any displacement: scale to 0.97 and spring back. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}
