package com.mrchess.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ThemeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA (4.5:1 for text) in every theme colour. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }

    @Test fun everyThemeIsReadable() {
        val low = mutableListOf<String>()
        fun check(what: String, fg: Color, bg: Color, min: Float = 4.5f) { val r = ratio(fg.compositeOver(bg), bg); if (r < min) low += "$what %.2f".format(r) }
        for (t in ThemeColor.entries) {
            for (i in 0..10) check("${t.id} label on button at $i", t.onGradient, lerp(t.gradient[0], t.gradient[1], i / 10f))
            for (bg in listOf(MrTokens.BgCanvas, MrTokens.BgSurface, MrTokens.BgElevated, MrTokens.BgNavSurface)) {
                check("${t.id} accent", t.accent, bg); check("${t.id} light", t.light, bg)
            }
            check("${t.id} light on container", t.light, t.container); check("${t.id} light on tonal", t.light, t.tonal)
        }
        for (bg in listOf(MrTokens.BgCanvas, MrTokens.BgSurface, MrTokens.BgElevated, MrTokens.BgNavSurface)) {
            check("primary text", MrTokens.TextPrimary, bg); check("secondary text", MrTokens.TextSecondary, bg)
            check("muted and disabled text", MrTokens.TextMuted, bg); check("sky", MrTokens.AccentSky, bg)
        }
        assertTrue(low.joinToString("\n"), low.isEmpty())
    }

    @Test fun theOldDefaultBecomesTheNewOne() {
        assertEquals(ThemeColor.BLOSSOM, ThemeColor.byId(null)); assertEquals(ThemeColor.BLOSSOM, ThemeColor.byId("violet"))
        assertEquals(ThemeColor.OCEAN, ThemeColor.byId("ocean"))
    }
}
