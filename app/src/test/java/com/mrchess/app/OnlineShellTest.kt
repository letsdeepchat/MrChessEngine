package com.mrchess.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.ui.OnlineController
import com.mrchess.app.ui.OnlinePhase
import com.mrchess.app.ui.OnlineScreen
import com.mrchess.app.ui.theme.MrChessTheme
import com.mrchess.core.online.TimeControl
import com.mrchess.core.rules.Sq
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Classical 45+30 from the lobby chip to the clock and its increment, on the real online screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class OnlineShellTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun classicalGameRunsOnItsOwnClock() {
        val app = ApplicationProvider.getApplicationContext<MrChessApp>()
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        })
        val online = FakeOnline()
        val c = OnlineController(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), online, app.settings, app.sounds, app.history, MutableStateFlow("me"), { _, _ -> })
        rule.setContent { MrChessTheme { val st by c.state.collectAsState(); androidx.compose.material3.Surface { OnlineScreen(st, c, "me", emptyList(), {}, null) } } }
        rule.onNodeWithText("Total 45+30", useUnmergedTree = true).assertIsDisplayed()
        shot("online-lobby")
        rule.onNodeWithText("Total 45+30", useUnmergedTree = true).performClick()
        assertEquals(TimeControl.CLASSICAL_45_30, c.state.value.timeControl)
        rule.onNodeWithText("Find Match").performClick()
        rule.waitForIdle()
        assertEquals(OnlinePhase.PLAYING, c.state.value.phase)
        assertEquals(2_700_000L, c.state.value.clockMs(c.state.value.mySide, 0))
        assertEquals(2, rule.onAllNodes(androidx.compose.ui.test.hasText("45:00")).fetchSemanticsNodes().size)
        fun play(a: String, b: String) { c.onSquareTap(Sq.parse(a)); c.onSquareTap(Sq.parse(b)); BoardRig.advance(1) }
        play("e2", "e4")
        online.game.value = online.game.value.copy(moves = online.game.value.moves + "e7e5", blackMs = 2_725_000)
        BoardRig.advance(10_000)
        play("g1", "f3")
        assertEquals("10 s spent, 30 s added", 2_720_000.0, online.game.value.whiteMs.toDouble(), 100.0)
        rule.waitForIdle()
        shot("online-game")
        c.resign()
        rule.waitForIdle()
        rule.onNodeWithText("Engine Review").assertIsDisplayed()
        rule.onNodeWithText("You lost").assertIsDisplayed()
        shot("online-finished")
        assertTrue(c.state.value.ratingChange!! < 0)
    }

    private fun shot(name: String) {
        val dir = System.getenv("SCREENSHOT_DIR") ?: return
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val img = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(img)) }
        java.io.File(dir, "$name.png").outputStream().use { img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
