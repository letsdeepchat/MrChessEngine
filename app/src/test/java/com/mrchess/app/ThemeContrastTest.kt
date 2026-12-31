package com.mrchess.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mrchess.app.ui.theme.BrandPink
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ThemeColor
import com.mrchess.core.review.MoveQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA (4.5:1 for text) in every theme colour. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }

    @Test fun everyThemeIsReadable() {
        val low = mutableListOf<String>()
        fun check(what: String, fg: Color, bg: Color, min: Float = 4.5f) { val r = ratio(fg.compositeOver(bg), bg); if (r < min) low += "$what %.2f".format(r) }
        try {
            for (t in ThemeColor.entries) {
                MrTokens.themeColor = t
                val surfaces = listOf(MrTokens.BgCanvas, MrTokens.BgSurface, MrTokens.BgSurfaceGradientBot, MrTokens.BgElevated, MrTokens.BgNavSurface)
                for (i in 0..10) check("${t.id} label on button at $i", t.onGradient, lerp(t.gradient[0], t.gradient[1], i / 10f))
                for (bg in surfaces) {
                    check("${t.id} accent", t.accent, bg); check("${t.id} light", t.light, bg)
                    check("${t.id} primary text", MrTokens.TextPrimary, bg); check("${t.id} secondary text", MrTokens.TextSecondary, bg)
                    check("${t.id} muted text", MrTokens.TextMuted, bg); check("${t.id} companion", MrTokens.AccentCompanion, bg)
                    check("${t.id} good", MrTokens.SemanticEmerald, bg); check("${t.id} warning", MrTokens.SemanticWarning, bg); check("${t.id} error", MrTokens.SemanticCrimson, bg)
                    check("${t.id} White's accent", MrTokens.WhiteSideAccent, bg); check("${t.id} Black's accent", MrTokens.BlackSideAccent, bg)
                    if (t.bright) for (q in MoveQuality.entries) check("${t.id} ${q.label} text", MrTokens.readable(Color(q.color)), bg, 4.3f)
                }
                check("${t.id} light on container", t.light, t.container); check("${t.id} light on tonal", t.light, t.tonal)
                check("${t.id} label on accent", MrTokens.OnAccent, t.accent)
                check("${t.id} White chip", MrTokens.WhiteChipText, MrTokens.WhiteChip); check("${t.id} Black chip", MrTokens.BlackChipText, MrTokens.BlackChip)
            }
        } finally { MrTokens.themeColor = ThemeColor.BLOSSOM }
        assertTrue(low.joinToString("\n"), low.isEmpty())
    }

    /** Buttons, headers, active tabs and cards of the default theme: pinks, whites and neutrals only. */
    @Test fun theDefaultThemeHasNoBlue() {
        val t = ThemeColor.BLOSSOM
        MrTokens.themeColor = t
        val all = t.gradient + listOf(t.accent, t.pressed, t.light, t.container, t.tonal, MrTokens.BgCanvas, MrTokens.BgSurface, MrTokens.BgElevated, MrTokens.BgNavSurface, MrTokens.BorderSubtle, MrTokens.AccentCompanion, MrTokens.BlackSideAccent, MrTokens.WhiteSideAccent)
        for (c in all) assertTrue("$c", c.red >= c.blue)
        assertEquals("the icon and the app share one pink", BrandPink, t.gradient[0])
        assertTrue(java.io.File("src/main/res/drawable/ic_launcher_background.xml").readText().contains("#F7B2CA"))
    }

    @Test fun theOldDefaultBecomesTheNewOne() {
        assertEquals(ThemeColor.BLOSSOM, ThemeColor.byId(null)); assertEquals(ThemeColor.BLOSSOM, ThemeColor.byId("violet"))
        assertEquals(ThemeColor.OCEAN, ThemeColor.byId("ocean"))
    }
}
