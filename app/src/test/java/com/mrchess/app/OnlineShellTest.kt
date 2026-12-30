package com.mrchess.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.ui.OnlineController
import com.mrchess.app.ui.OnlinePhase
import com.mrchess.app.ui.OnlineScreen
import com.mrchess.app.ui.theme.MrChessTheme
import com.mrchess.core.online.MatchEvent
import com.mrchess.core.online.MatchProposal
import com.mrchess.core.online.TimeControl
import kotlinx.coroutines.runBlocking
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
        rule.onNodeWithText("Blitz 3+0", useUnmergedTree = true).assertIsDisplayed()
        shot("online-lobby")
        rule.onNodeWithText("Blitz 3+0", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Total 45+30", useUnmergedTree = true).performScrollTo().performClick()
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

    @Test fun theLobbyIsAnEvenGrid() = lobbyGrid()
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun theLobbyIsAnEvenGridOnASmallPhone() = lobbyGrid()

    private fun lobbyGrid() {
        val app = ApplicationProvider.getApplicationContext<MrChessApp>()
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) })
        val c = OnlineController(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), FakeOnline(), app.settings, app.sounds, app.history, MutableStateFlow("me"), { _, _ -> })
        c.setTimeControl(TimeControl.BLITZ_3)
        rule.setContent { MrChessTheme { val st by c.state.collectAsState(); androidx.compose.material3.Surface { OnlineScreen(st, c, "me", emptyList(), {}, null) } } }
        rule.waitForIdle()
        fun box(m: androidx.compose.ui.test.SemanticsMatcher) = rule.onAllNodes(m and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().first().boundsInRoot
        val find = box(androidx.compose.ui.test.hasText("Find Match")); val join = box(androidx.compose.ui.test.hasContentDescription("Join a friend's game with a code"))
        val tc = box(androidx.compose.ui.test.hasText("Blitz 3+0", substring = true)); val rating = box(androidx.compose.ui.test.hasText("Any", substring = true) or androidx.compose.ui.test.hasText("±", substring = true))
        shot("online-lobby-${app.resources.configuration.screenHeightDp}")
        for (b in listOf(join, tc, rating)) { assertEquals(find.width, b.width, 2f); assertEquals(find.height, b.height, 2f) }
        val dp = app.resources.displayMetrics.density
        assertEquals(find.left, rating.left, 1f); assertEquals(join.left, tc.left, 1f)
        assertTrue(join.left - find.right >= 10 * dp); assertTrue("${find.top - tc.bottom}", find.top - tc.bottom >= 6 * dp)
    }

    /** Signing in, searching, the offer of another player, no match, and a failure with its reason: each has its own words. */
    @Test fun everyStateOfTheSearchIsShown() {
        val app = ApplicationProvider.getApplicationContext<MrChessApp>()
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) })
        val online = ScriptedOnline()
        val c = OnlineController(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), online, app.settings, app.sounds, app.history, MutableStateFlow("me"), { _, _ -> })
        c.setTimeControl(TimeControl.BLITZ_3)
        rule.setContent { MrChessTheme { val st by c.state.collectAsState(); androidx.compose.material3.Surface { OnlineScreen(st, c, "me", emptyList(), {}, null) } } }
        fun send(e: MatchEvent) { runBlocking { online.events.send(e) }; BoardRig.advance(20); rule.waitForIdle() }

        rule.onNodeWithText("Find Match").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Signing in…").assertIsDisplayed(); shot("online-signing-in")
        online.signIn.complete(Result.success("me")); BoardRig.advance(20); rule.waitForIdle()
        send(MatchEvent.Searching(800..1200)); rule.onNodeWithText("Searching… Blitz, 800–1200").assertIsDisplayed(); shot("online-searching")
        send(MatchEvent.Proposed(MatchProposal("p1", "rapid_rita", 1430, TimeControl.RAPID_10, false)))
        rule.onNodeWithText("Play @rapid_rita (1430)?").assertIsDisplayed(); shot("online-proposal")
        rule.onNodeWithText("Decline / Keep Waiting").performClick(); rule.waitForIdle()
        assertEquals(listOf("p1" to false), online.answers); assertEquals(OnlinePhase.SEARCHING, c.state.value.phase)
        send(MatchEvent.Proposed(MatchProposal("p2", "bob", 1100, TimeControl.BULLET_1, false)))
        rule.onNodeWithText("Accept").performClick(); rule.waitForIdle()
        assertEquals("p2" to true, online.answers.last()); assertEquals("not before both agree", OnlinePhase.PROPOSAL, c.state.value.phase)
        send(MatchEvent.Searching(700..1300, true)); assertEquals(OnlinePhase.SEARCHING, c.state.value.phase)
        send(MatchEvent.NoMatch); online.events.close(); BoardRig.advance(20); rule.waitForIdle()
        rule.onNodeWithText("No match found").assertIsDisplayed(); shot("online-no-match")

        online.reset(); online.signIn.complete(Result.failure(IllegalStateException("Anonymous sign-in is switched off.")))
        rule.onNodeWithText("Search again").performClick(); BoardRig.advance(20); rule.waitForIdle()
        rule.onNodeWithText("Sign-in unavailable. Please retry").assertIsDisplayed(); shot("online-failed")
        rule.onNodeWithText("Retry").assertIsDisplayed()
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
