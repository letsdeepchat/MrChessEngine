package com.mrchess.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.Screen
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Profile, Puzzles and Live on a small phone, and Back from a review opened in the profile. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class OtherScreensTest(private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun profilePuzzlesAndLive() = AppScreens(rule, font).use { app ->
        assertTrue(app.has("Live")); assertFalse(app.has("TV"))
        app.go(Screen.PUZZLES); app.shot("puzzles")
        val app0 = androidx.test.core.app.ApplicationProvider.getApplicationContext<MrChessApp>()
        var t = GameTimeline(tags = mapOf("White" to "You", "Black" to "Engine 1500", "Result" to "1-0"))
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6")) t = t.play(Move.fromUci(m))
        val id = runBlocking { app0.history.save(t, "PLAY_AI") }
        app.go(Screen.PUZZLES)
        app.vm.openProfile()
        app.settle(); app.shot("profile-1")
        for (label in listOf("7d", "30d", "90d", "1y", "All Time")) assertTrue(label, app.has(label))
        app.scroll(620); app.shot("profile-2")
        app.scroll(620); app.shot("profile-3")
        app.vm.reviewSavedAt(id, 1)
        BoardRig.waitUntil { app.settle(20); app.vm.reviewWorkspace.value != null }
        app.settle()
        rule.runOnUiThread { app.back() }
        app.settle()
        assertTrue("Back returns to the profile", app.vm.showProfile.value)
        assertEquals("over the screen it was opened from", Screen.PUZZLES, app.vm.screen.value)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "x{0}")
        fun params() = listOf(arrayOf(1.0f), arrayOf(1.3f))
    }
}
