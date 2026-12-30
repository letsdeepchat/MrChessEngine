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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * "Midnight Violet": the single source of truth for every colour of the app's chrome. Screens
 * read these tokens (or the Material colour scheme built from them); no screen defines its own
 * hex colours. Three palettes are deliberately independent of the accent: the user-selectable
 * board themes ([com.mrchess.app.ui.BoardTheme]), the move-classification colours
 * ([com.mrchess.core.review.MoveQuality.color], Chess.com-style and fixed), and the Google "G"
 * logo on the sign-in button.
 *
 * Since 1.16 the app is dark violet again: violet-black canvas, violet cards (#1E1B2E, borders
 * #3D3654) and one soft accent. Since 1.19 that accent is light pink with pastel blue ([ThemeColor.BLOSSOM]).
 */
/**
 * More → Settings → Theme Color. Only the accent, its tints and the button gradient change; the dark
 * canvas, cards, board themes and move colours stay. [onGradient] keeps at least 4.5:1 (WCAG AA) on both
 * ends of every [gradient]: dark plum on the pastels, white on the deep blends ([ThemeContrastTest]).
 * [tint] scales the faint tints behind bars, headers and cards, because pastels are much brighter.
 */
enum class ThemeColor(
    val id: String, val label: String, val accent: Color, val pressed: Color, val light: Color, val container: Color, val tonal: Color,
    val gradient: List<Color>, val onGradient: Color = Color.White, val tint: Float = 1f,
) {
    /** The default since 1.19: light pink with pastel blue, easy on the eyes. */
    BLOSSOM("blossom", "Pink & Pastel Blue", Color(0xFFF6B8CF), Color(0xFFE59BB8), Color(0xFFFFDCE8), Color(0xFF3F2B3D), Color(0xFF4A3347),
        listOf(Color(0xFFF9C2D6), Color(0xFFBAD5F5)), onGradient = Color(0xFF33202F), tint = 0.6f),
    /** The violet-blue of 1.18 and before. A stored "violet" was that default, so it becomes [BLOSSOM]. */
    VIOLET("violet_blue", "Violet", Color(0xFFA78BFA), Color(0xFF8F6FF0), Color(0xFFCDBEFF), Color(0xFF322A54), Color(0xFF3A3160), listOf(Color(0xFF7C3AED), Color(0xFF2563EB))),
    OCEAN("ocean", "Ocean", Color(0xFF7DB4FF), Color(0xFF5A97EE), Color(0xFFBFDBFF), Color(0xFF1F3358), Color(0xFF263C66), listOf(Color(0xFF1D4ED8), Color(0xFF0E7490))),
    EMERALD("emerald", "Emerald", Color(0xFF5FD6A8), Color(0xFF3FBB8C), Color(0xFFB5F2D9), Color(0xFF17402F), Color(0xFF1D4A38), listOf(Color(0xFF047857), Color(0xFF0E7490))),
    ROSE("rose", "Rose", Color(0xFFF58BB8), Color(0xFFE06A9E), Color(0xFFFFC6DD), Color(0xFF4A2140), Color(0xFF55284A), listOf(Color(0xFFBE185D), Color(0xFF7C3AED)));

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: BLOSSOM }
}

object MrTokens {
    /** The chosen accent; every token below that depends on it is read live, so a change repaints at once. */
    var themeColor by mutableStateOf(ThemeColor.BLOSSOM)

    val BgCanvas = Color(0xFF13111F)
    val BgNavSurface = Color(0xFF181527)
    val BgSurface = Color(0xFF1E1B2E)
    val BgSurfaceGradientTop = Color(0xFF242038)
    val BgSurfaceGradientBot = Color(0xFF1C192B)
    val BgElevated = Color(0xFF2A2640)
    val BorderSubtle = Color(0xFF3D3654)

    /** The single accent: primary buttons, active tab / nav pill, selected states, progress. */
    val AccentPrimary get() = themeColor.accent
    /** Hover / pressed shade of [AccentPrimary]. */
    val AccentPrimaryPressed get() = themeColor.pressed
    /** Lighter tint for text and icons drawn *on dark surfaces* in the accent's hue (about 11:1 on the canvas). */
    val AccentPrimaryLight get() = themeColor.light
    /** Opaque equivalent of the accent at 16 % over the canvas (Material primaryContainer). */
    val AccentPrimaryContainer get() = themeColor.container
    val AccentCoral = Color(0xFFFF7A66)
    val AccentBerry = Color(0xFFF07AB0)
    /** The pastel blue that goes with the pink. */
    val AccentSky = Color(0xFFAECBF2)

    val SemanticEmerald = Color(0xFF3ECF72)
    /** Pending / offline / attention: warm orange. */
    val SemanticWarning = Color(0xFFF5A25D)
    val SemanticCrimson = Color(0xFFF46565)

    val TextPrimary = Color(0xFFECE9F5)
    val TextSecondary = Color(0xFFB4ADC9)
    val TextMuted = Color(0xFF978FAE)
    /** Text and icons on [AccentPrimary] (about 7:1) and on the other bright accents. */
    val OnAccentDark = Color(0xFF17122B)

    /** Accuracy accents: White = near white, Black = pastel blue. */
    val WhiteSideAccent = TextPrimary
    val BlackSideAccent = AccentSky
    /** The two side chips (W / B markers, clocks): near white and deep violet. */
    val WhiteChip = Color(0xFFF4F1FA)
    val WhiteChipText = Color(0xFF221D35)
    val BlackChip = Color(0xFF332D4C)
    val BlackChipText = TextPrimary

    /** Piece glyphs: white with a dark outline, near black with a light outline. */
    val PieceWhiteFill = Color(0xFFFFFFFF)
    val PieceWhiteOutline = Color(0xFF1C1830)
    val PieceBlackFill = Color(0xFF1F1B2C)
    val PieceBlackOutline = Color(0xFFA79FBF)
    val PieceShadow = Color(0x59000000)
    /** Black's share of the evaluation bar. */
    val EvalBlack = Color(0xFF2B2640)

    /** Category accents rotated over Learn / Puzzle cards. */
    val CategoryAccents get() = listOf(AccentPrimary, AccentSky, AccentCoral, SemanticEmerald)

    /** Two-colour fill of every main horizontal button (see [GradientButton]). */
    val ButtonGradient get() = themeColor.gradient
    /** Resign, delete, clear, sign out: crimson-rose into deep coral. */
    val DestructiveGradient = listOf(Color(0xFFBE123C), Color(0xFFC2410C))
    /** Disabled buttons: neutral slate, clearly not the enabled gradient. */
    val DisabledFill = Color(0xFF2F2B40)
    val DisabledText = Color(0xFF8D86A3)
    /** Labels and icons on [ButtonGradient]. */
    val OnGradient get() = themeColor.onGradient

    /** Card fill: subtle vertical violet gradient. */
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

private fun mrColorScheme() = darkColorScheme(
    primary = MrTokens.AccentPrimary,
    onPrimary = MrTokens.OnAccentDark,
    primaryContainer = MrTokens.AccentPrimaryContainer,
    onPrimaryContainer = MrTokens.AccentPrimaryLight,
    inversePrimary = MrTokens.AccentPrimaryPressed,
    secondary = MrTokens.AccentCoral,
    onSecondary = MrTokens.OnAccentDark,
    // Tonal buttons, selected filter chips and the selected Play tab use the violet tonal fill.
    secondaryContainer = MrTokens.themeColor.tonal,
    onSecondaryContainer = MrTokens.AccentPrimaryLight,
    tertiary = MrTokens.SemanticEmerald,
    onTertiary = MrTokens.OnAccentDark,
    tertiaryContainer = Color(0xFF1D3A30),
    onTertiaryContainer = Color(0xFFB4F0C8),
    background = MrTokens.BgCanvas,
    onBackground = MrTokens.TextPrimary,
    surface = MrTokens.BgCanvas,
    onSurface = MrTokens.TextPrimary,
    surfaceVariant = MrTokens.BgElevated,
    onSurfaceVariant = MrTokens.TextSecondary,
    surfaceTint = MrTokens.AccentPrimary,
    inverseSurface = MrTokens.TextPrimary,
    inverseOnSurface = MrTokens.BgCanvas,
    error = MrTokens.SemanticCrimson,
    onError = MrTokens.OnAccentDark,
    errorContainer = Color(0xFF4C2030),
    onErrorContainer = Color(0xFFFFC9C9),
    outline = MrTokens.BorderSubtle,
    outlineVariant = Color(0xFF322C48),
    scrim = Color(0xCC08060F),
    surfaceBright = MrTokens.BgElevated,
    surfaceDim = MrTokens.BgCanvas,
    surfaceContainerLowest = MrTokens.BgCanvas,
    surfaceContainerLow = MrTokens.BgSurface,
    // Menus, dialogs, sheets and snackbars sit on the elevated violet.
    surfaceContainer = MrTokens.BgElevated,
    surfaceContainerHigh = MrTokens.BgElevated,
    surfaceContainerHighest = Color(0xFF332E4D),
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
 * painted in the canvas colour with light icons.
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
    MaterialTheme(colorScheme = remember(MrTokens.themeColor) { mrColorScheme() }, typography = MrTypography, shapes = MrShapes, content = content)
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
