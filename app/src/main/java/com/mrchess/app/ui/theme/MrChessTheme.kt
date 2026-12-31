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
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * The single source of truth for every colour of the app's chrome. Screens read these tokens (or the
 * Material colour scheme built from them); no screen defines its own hex colours. Three palettes are
 * deliberately independent of it: the board themes ([com.mrchess.app.ui.BoardTheme]), the
 * move-classification colours ([com.mrchess.core.review.MoveQuality.color]) and the Google "G" logo.
 *
 * Since 1.21 the default is light: white cards on pale pink ([LightPink]). The dark violet screens of
 * 1.16 to 1.20 ([Night]) stay as choices under More → Settings → Theme Color.
 */
internal class Palette(
    val light: Boolean,
    val canvas: Color, val nav: Color, val surface: Color, val surfaceTop: Color, val surfaceBottom: Color, val elevated: Color, val border: Color, val borderSoft: Color,
    val text: Color, val textSecondary: Color, val textMuted: Color, val onAccent: Color,
    val coral: Color, val berry: Color, val companion: Color, val emerald: Color, val warning: Color, val crimson: Color,
    val whiteSide: Color, val blackSide: Color, val whiteChip: Color, val whiteChipText: Color, val blackChip: Color, val blackChipText: Color,
    val disabledFill: Color, val disabledText: Color, val good: Color, val onGood: Color, val bad: Color, val onBad: Color, val dim: Color,
)

/** White and neutral surfaces with a breath of pink; text in dark plum. No blue anywhere. */
internal val LightPink = Palette(
    light = true,
    canvas = Color(0xFFFFF6F9), nav = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF), surfaceTop = Color(0xFFFFFFFF), surfaceBottom = Color(0xFFFFFAFC),
    elevated = Color(0xFFFFEFF5), border = Color(0xFFEFCFDC), borderSoft = Color(0xFFF6E1EA),
    text = Color(0xFF33202B), textSecondary = Color(0xFF6B5260), textMuted = Color(0xFF7D6471), onAccent = Color(0xFFFFFFFF),
    coral = Color(0xFFB8432C), berry = Color(0xFFA83279), companion = Color(0xFF86586F), emerald = Color(0xFF1A7A43), warning = Color(0xFF9C5208), crimson = Color(0xFFC1263A),
    whiteSide = Color(0xFFAD3466), blackSide = Color(0xFF4A3341), whiteChip = Color(0xFFFFFFFF), whiteChipText = Color(0xFF33202B), blackChip = Color(0xFF4A3341), blackChipText = Color(0xFFFFF6F9),
    disabledFill = Color(0xFFF1E6EB), disabledText = Color(0xFF8C7782), good = Color(0xFFDDF3E5), onGood = Color(0xFF125C31), bad = Color(0xFFFFDFE3), onBad = Color(0xFF8E1628),
    dim = Color(0xFF33202B),
)

internal val Night = Palette(
    light = false,
    canvas = Color(0xFF13111F), nav = Color(0xFF181527), surface = Color(0xFF1E1B2E), surfaceTop = Color(0xFF242038), surfaceBottom = Color(0xFF1C192B),
    elevated = Color(0xFF2A2640), border = Color(0xFF3D3654), borderSoft = Color(0xFF322C48),
    text = Color(0xFFECE9F5), textSecondary = Color(0xFFB4ADC9), textMuted = Color(0xFF978FAE), onAccent = Color(0xFF17122B),
    coral = Color(0xFFFF7A66), berry = Color(0xFFF07AB0), companion = Color(0xFFAECBF2), emerald = Color(0xFF3ECF72), warning = Color(0xFFF5A25D), crimson = Color(0xFFF46565),
    whiteSide = Color(0xFFECE9F5), blackSide = Color(0xFFAECBF2), whiteChip = Color(0xFFF4F1FA), whiteChipText = Color(0xFF221D35), blackChip = Color(0xFF332D4C), blackChipText = Color(0xFFECE9F5),
    disabledFill = Color(0xFF2F2B40), disabledText = Color(0xFF8D86A3), good = Color(0xFF1D3A30), onGood = Color(0xFFB4F0C8), bad = Color(0xFF4C2030), onBad = Color(0xFFFFC9C9),
    dim = Color(0xFF13111F),
)

/** The app's own pink: the launcher icon's background (ic_launcher_background), the logo and the main buttons. */
val BrandPink = Color(0xFFF7B2CA)

/**
 * More → Settings → Theme Color. [onGradient] keeps at least 4.5:1 (WCAG AA) on both ends of every
 * [gradient]: dark plum on the pastels, white on the deep blends ([ThemeContrastTest]). [accent] and
 * [light] are for text, icons and thin marks on surfaces. [tint] scales the faint tints behind bars,
 * headers and cards.
 */
enum class ThemeColor(
    val id: String, val label: String, val accent: Color, val pressed: Color, val light: Color, val container: Color, val tonal: Color,
    val gradient: List<Color>, val onGradient: Color = Color.White, val tint: Float = 1f, val bright: Boolean = false,
) {
    /** The default: soft light pink and white. */
    BLOSSOM("blossom", "Light Pink", Color(0xFFB5386C), Color(0xFF982A58), Color(0xFF9A2B5A), Color(0xFFFDE1EB), Color(0xFFFCD9E6),
        listOf(BrandPink, Color(0xFFFBCFDE)), onGradient = Color(0xFF33202B), tint = 1.5f, bright = true),
    /** The dark look of 1.19 and 1.20. */
    PASTEL("pastel_night", "Pink & Blue (dark)", Color(0xFFF6B8CF), Color(0xFFE59BB8), Color(0xFFFFDCE8), Color(0xFF3F2B3D), Color(0xFF4A3347),
        listOf(Color(0xFFF9C2D6), Color(0xFFBAD5F5)), onGradient = Color(0xFF33202F), tint = 0.6f),
    /** The violet-blue of 1.18 and before. A stored "violet" was that default, so it becomes [BLOSSOM]. */
    VIOLET("violet_blue", "Violet (dark)", Color(0xFFA78BFA), Color(0xFF8F6FF0), Color(0xFFCDBEFF), Color(0xFF322A54), Color(0xFF3A3160), listOf(Color(0xFF7C3AED), Color(0xFF2563EB))),
    OCEAN("ocean", "Ocean (dark)", Color(0xFF7DB4FF), Color(0xFF5A97EE), Color(0xFFBFDBFF), Color(0xFF1F3358), Color(0xFF263C66), listOf(Color(0xFF1D4ED8), Color(0xFF0E7490))),
    EMERALD("emerald", "Emerald (dark)", Color(0xFF5FD6A8), Color(0xFF3FBB8C), Color(0xFFB5F2D9), Color(0xFF17402F), Color(0xFF1D4A38), listOf(Color(0xFF047857), Color(0xFF0E7490))),
    ROSE("rose", "Rose (dark)", Color(0xFFF58BB8), Color(0xFFE06A9E), Color(0xFFFFC6DD), Color(0xFF4A2140), Color(0xFF55284A), listOf(Color(0xFFBE185D), Color(0xFF7C3AED)));

    internal val palette: Palette get() = if (bright) LightPink else Night

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: BLOSSOM }
}

object MrTokens {
    /** The chosen accent; every token below that depends on it is read live, so a change repaints at once. */
    var themeColor by mutableStateOf(ThemeColor.BLOSSOM)

    private val p get() = themeColor.palette
    /** White cards on pale pink: dark system-bar icons, and colours made for dark screens get darker ([readable]). */
    val isLight get() = p.light

    val BgCanvas get() = p.canvas
    val BgNavSurface get() = p.nav
    val BgSurface get() = p.surface
    val BgSurfaceGradientTop get() = p.surfaceTop
    val BgSurfaceGradientBot get() = p.surfaceBottom
    val BgElevated get() = p.elevated
    val BorderSubtle get() = p.border

    /** The single accent: primary buttons, active tab / nav pill, selected states, progress. */
    val AccentPrimary get() = themeColor.accent
    /** Hover / pressed shade of [AccentPrimary]. */
    val AccentPrimaryPressed get() = themeColor.pressed
    /** Lighter tint for text and icons drawn *on dark surfaces* in the accent's hue (about 11:1 on the canvas). */
    val AccentPrimaryLight get() = themeColor.light
    /** Opaque equivalent of the accent at 16 % over the canvas (Material primaryContainer). */
    val AccentPrimaryContainer get() = themeColor.container
    val AccentCoral get() = p.coral
    val AccentBerry get() = p.berry
    /** The second colour beside the accent: mauve in the light theme, pastel blue in the dark ones. */
    val AccentCompanion get() = p.companion

    val SemanticEmerald get() = p.emerald
    /** Pending / offline / attention: warm orange. */
    val SemanticWarning get() = p.warning
    val SemanticCrimson get() = p.crimson

    val TextPrimary get() = p.text
    val TextSecondary get() = p.textSecondary
    val TextMuted get() = p.textMuted
    /** Text and icons on [AccentPrimary] and on the semantic colours. */
    val OnAccent get() = p.onAccent

    /** Accuracy accents of the two sides, readable on every surface. */
    val WhiteSideAccent get() = p.whiteSide
    val BlackSideAccent get() = p.blackSide
    /** The two side chips (W / B markers, clocks): white, and dark. */
    val WhiteChip get() = p.whiteChip
    val WhiteChipText get() = p.whiteChipText
    val BlackChip get() = p.blackChip
    val BlackChipText get() = p.blackChipText

    /** Piece glyphs: white with a dark outline, near black with a light outline. */
    val PieceWhiteFill = Color(0xFFFFFFFF)
    val PieceWhiteOutline = Color(0xFF1C1830)
    val PieceBlackFill = Color(0xFF1F1B2C)
    val PieceBlackOutline = Color(0xFFA79FBF)
    val PieceShadow = Color(0x59000000)
    /** Black's share of the evaluation bar. */
    val EvalBlack = Color(0xFF3B2A36)
    /** White's share of it. */
    val EvalWhite = Color(0xFFFFFFFF)
    /** Dark marks drawn on the board squares, and text on the bright avatar colours, in every theme. */
    val BoardInk = Color(0xFF17122B)
    /** Behind the walkthrough's card. */
    val Dim get() = p.dim

    /** Category accents rotated over Learn / Puzzle cards. */
    val CategoryAccents get() = listOf(AccentPrimary, AccentCompanion, AccentCoral, SemanticEmerald)

    /** Two-colour fill of every main horizontal button (see [GradientButton]). */
    val ButtonGradient get() = themeColor.gradient
    /** Resign, delete, clear, sign out: crimson-rose into deep coral. */
    val DestructiveGradient = listOf(Color(0xFFBE123C), Color(0xFFC2410C))
    /** Disabled buttons: neutral slate, clearly not the enabled gradient. */
    val DisabledFill get() = p.disabledFill
    val DisabledText get() = p.disabledText
    /** Labels and icons on [ButtonGradient]. */
    val OnGradient get() = themeColor.onGradient

    /** Card fill: subtle vertical violet gradient. */
    val CardGradient: Brush get() = Brush.verticalGradient(listOf(BgSurfaceGradientTop, BgSurfaceGradientBot))
    val CardBorder get() = BorderStroke(1.dp, BorderSubtle)

    /** [c] as text or a thin mark on a card: unchanged on the dark themes, darkened to at least 4.5:1 on the light one. */
    fun readable(c: Color): Color {
        if (!isLight) return c
        var out = c
        while (1.05f / (out.luminance() + 0.05f) < 4.9f) out = lerp(out, Color.Black, 0.06f)
        return out
    }
    internal val good get() = p.good
    internal val onGood get() = p.onGood
    internal val bad get() = p.bad
    internal val onBad get() = p.onBad
    internal val borderSoft get() = p.borderSoft

    /** Tonal fill for chips / badges: 16 % of the accent. */
    fun tonal(accent: Color): Color = accent.copy(alpha = 0.16f)
    /** The same tint over the card colour: a clean, opaque banner whatever is behind it. */
    fun wash(accent: Color): Color = lerp(BgSurface, accent, 0.14f)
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

private fun mrColorScheme() = (if (MrTokens.isLight) lightColorScheme() else darkColorScheme()).copy(
    primary = MrTokens.AccentPrimary,
    onPrimary = MrTokens.OnAccent,
    primaryContainer = MrTokens.AccentPrimaryContainer,
    onPrimaryContainer = MrTokens.AccentPrimaryLight,
    inversePrimary = MrTokens.AccentPrimaryPressed,
    secondary = MrTokens.AccentCoral,
    onSecondary = MrTokens.OnAccent,
    // Tonal buttons, selected filter chips and the selected Play tab use the violet tonal fill.
    secondaryContainer = MrTokens.themeColor.tonal,
    onSecondaryContainer = MrTokens.AccentPrimaryLight,
    tertiary = MrTokens.SemanticEmerald,
    onTertiary = MrTokens.OnAccent,
    tertiaryContainer = MrTokens.good,
    onTertiaryContainer = MrTokens.onGood,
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
    onError = MrTokens.OnAccent,
    errorContainer = MrTokens.bad,
    onErrorContainer = MrTokens.onBad,
    outline = MrTokens.BorderSubtle,
    outlineVariant = MrTokens.borderSoft,
    scrim = if (MrTokens.isLight) Color(0x9933202B) else Color(0xCC08060F),
    surfaceBright = MrTokens.BgElevated,
    surfaceDim = MrTokens.BgCanvas,
    surfaceContainerLowest = MrTokens.BgCanvas,
    surfaceContainerLow = MrTokens.BgSurface,
    // Menus, dialogs, sheets and snackbars sit on the elevated violet.
    surfaceContainer = MrTokens.BgElevated,
    surfaceContainerHigh = MrTokens.BgElevated,
    surfaceContainerHighest = if (MrTokens.isLight) Color(0xFFFCE3EC) else Color(0xFF332E4D),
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

/** The app theme; the status and navigation bars are painted in its canvas colours. */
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
                isAppearanceLightStatusBars = MrTokens.isLight
                isAppearanceLightNavigationBars = MrTokens.isLight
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
