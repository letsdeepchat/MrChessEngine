package com.mrchess.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.Screen
import com.mrchess.core.premium.Tier
import com.mrchess.core.rules.ClockPreset
import com.mrchess.core.rules.GameResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** 1.21: chess clocks, Two Player badges behind Premium, the unlock code, the light theme. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Upgrade121ScreensTest(private val qualifiers: String, private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()
    private fun app(tier: Tier = Tier.LIFETIME, block: (AppScreens) -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers); AppScreens(rule, font, tier).use(block)
    }
    private fun bounds(tag: String): List<Rect> = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun bothClocksStandAboveTheBoard() = app { app ->
        val vm = app.vm; val c = vm.twoPlayer
        vm.setPlayMode(PlayMode.TWO_PLAYER); vm.setGameClock(null); c.newTwoPlayerGame(); app.settle(); app.shot("two-untimed")
        val board = app.board()
        vm.setGameClock(ClockPreset.BLITZ_3_2); app.settle(); app.shot("two-clock-start")
        assertTrue(app.has("Blitz 3+2"))
        for (m in listOf("e2e4", "e7e5", "g1f3")) c.playUci(m)
        app.settle(); app.shot("two-clock")
        val w = bounds("clock-White").single(); val b = bounds("clock-Black").single()
        assertEquals("equal cards", w.width, b.width, 1f); assertEquals(w.top, b.top, 1f)
        assertEquals("the board does not move for them", board, app.board())
        assertTrue(w.bottom <= board.top)
        c.togglePause(); app.settle(); app.shot("two-clock-paused")
        c.playUci("b8c6"); assertEquals("no moves while paused", 3, c.state.value.timeline.nodes.size)
        c.togglePause(); BoardRig.advance(200_000); app.settle(1500)
        assertEquals(GameResult.WHITE_WINS, c.state.value.result)
        BoardRig.waitUntil { app.settle(50); org.robolectric.shadows.ShadowDialog.getLatestDialog() != null }
        app.shotDialog("two-flag"); c.closeSummary(); app.settle(); app.shot("two-flag-board")
        vm.setGameClock(null); c.newTwoPlayerGame()
    }

    @Test fun twoPlayerBadgesNeedPremium() = app(Tier.FREE) { app ->
        val vm = app.vm; val c = vm.twoPlayer
        vm.setPlayMode(PlayMode.TWO_PLAYER); c.newTwoPlayerGame(); c.playUci("e2e4"); app.settle(); app.shot("two-free")
        assertFalse(vm.twoPlayerBadges.value)
        app.click("Move badges"); assertEquals("Move badges in Two Player", vm.lockedFeature.value?.title); app.shotDialog("two-unlock")
        app.type("Unlock code", "developer testing"); app.click("Unlock with code")
        BoardRig.waitUntil { app.settle(50); vm.twoPlayerBadges.value }
        assertNull(vm.lockedFeature.value)
        BoardRig.waitUntil { app.settle(20); c.state.value.timeline.nodes[0].moveQualityBadge != null }
        app.settle(); app.shot("two-unlocked")
        app.click("Move badges"); assertFalse("off hides them", vm.twoPlayerBadges.value)
        vm.codeUnlock.relock()
        BoardRig.waitUntil { app.settle(20); !vm.tier.value.paid }
        app.click("Move badges"); assertNotNull(vm.lockedFeature.value); vm.closeUnlock()
    }

    @Test fun helpAnswersOpenOneAtATimeAndStartTheTour() = app(Tier.FREE) { app ->
        app.go(Screen.HELP); app.shot("light-help")
        val q = "How do the Two Player clocks work?"
        rule.onNodeWithText(q).performScrollTo().performTouchInput { click(centerLeft) }; app.settle()
        rule.onNodeWithText("lost on time", substring = true).assertExists(); app.shot("light-help-open")
        rule.onNodeWithText("What works offline?").performScrollTo().performTouchInput { click(centerLeft) }; app.settle()
        rule.onNodeWithText("lost on time", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Live games powered by Lichess").performScrollTo().assertExists(); rule.onNodeWithText("Open Google Play").assertExists()
        app.vm.onBack(); app.settle(); assertEquals(Screen.MORE, app.vm.screen.value)
        app.go(Screen.HELP); rule.onNodeWithText("Start Walkthrough").performClick(); app.settle()
        assertTrue(app.vm.tour.value != null)
    }

    @Test fun leaderboardAsksBeforeListingAndKeepsTheLastList() = app(Tier.FREE) { app ->
        val names = listOf("a_long_opponent_name", "queen_rita", "Bo", "cy_42", "me_too")
        val fake = object : com.mrchess.core.online.OnlinePlay by FakeOnline() {
            override suspend fun leaderboard(limit: Int) = Result.success(names.mapIndexed { i, n -> com.mrchess.core.online.PublicProfile("u$i", n, 1500 - 50 * minOf(i, 3)) })
            override suspend fun playersAbove(rating: Int) = Result.success(6)
        }
        val settings = app.vm.getApplication<MrChessApp>().settings
        val c = com.mrchess.app.ui.LeaderboardController(RuntimeEnvironment.getApplication(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate), fake, settings)
        assertFalse("nobody is listed without asking", settings.onLeaderboard.value)
        val cm = RuntimeEnvironment.getApplication().getSystemService(android.net.ConnectivityManager::class.java)
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also {
            org.robolectric.Shadows.shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            org.robolectric.Shadows.shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        })
        c.refresh(); app.settle()
        assertEquals(listOf(1, 2, 3, 4, 4), c.state.value.rows.map { it.rank }); assertNull(c.state.value.myRank)
        settings.setOnLeaderboard(true); settings.setOnlineElo(1010, 1); c.refresh(); app.settle()
        assertEquals(7, c.state.value.myRank)
        // This build has no Firebase: the page shows the list that was kept, and says why it is not new.
        app.go(Screen.LEADERBOARD); app.shot("light-board")
        rule.onNodeWithText("@queen_rita").assertExists(); rule.onNodeWithText("needs the cloud build", substring = true).assertExists()
        app.vm.onBack(); app.settle(); assertEquals(Screen.MORE, app.vm.screen.value)
        settings.setOnLeaderboard(false)
    }

    @Test fun everyMoveStyleShowsOnTheRealBoardAndIsKept() = app { app ->
        val vm = app.vm; val c = vm.twoPlayer
        vm.setPlayMode(PlayMode.TWO_PLAYER); c.newTwoPlayerGame(); vm.getApplication<MrChessApp>().settings.setTwoPlayerBadges(false); app.settle()
        val images = com.mrchess.app.ui.MoveStyle.entries.associateWith { s ->
            vm.setMoveStyle(s); BoardRig.waitUntil { app.settle(20); vm.moveStyle.value == s }
            c.newTwoPlayerGame(); for (m in listOf("e2e4", "e7e5", "g1f3")) c.playUci(m)
            app.settle(); app.shot("style-${s.id}"); app.boardPixels()
        }
        val classic = images.getValue(com.mrchess.app.ui.MoveStyle.CLASSIC)
        for ((s, px) in images) assertEquals("$s", s.mark == com.mrchess.app.ui.MoveStyle.Mark.TINT, px.contentEquals(classic))
        vm.openMoveStyles(); app.settle(); app.shotDialog("style-sheet")
        rule.onNodeWithText("Arrow").performScrollTo().performClick(); app.settle(3000)
        assertEquals(com.mrchess.app.ui.MoveStyle.ARROW, vm.moveStyle.value); app.shotDialog("style-sheet-arrow")
        assertTrue(vm.onBack()); app.settle(); assertFalse(vm.showMoveStyles.value)
        vm.setMoveStyle(com.mrchess.app.ui.MoveStyle.DEFAULT); app.settle()
    }

    @Test fun voicesListOffersFourToTryAndDownload() = app(Tier.FREE) { app ->
        app.go(Screen.SETTINGS); app.vm.openVoiceSheet(); app.settle(); app.shotDialog("light-voices")
        for (n in listOf("John", "Norman", "Kristin", "Cori")) rule.onNodeWithText(n, substring = true).assertExists()
        app.vm.closeVoiceSheet(); app.settle()
    }

    @Test fun everyTabInLight() = app(Tier.FREE) { app ->
        for (s in Screen.entries) { app.go(s); app.shot("light-${s.name.lowercase()}") }
        app.vm.openProfile(); app.settle(); app.shot("light-profile"); app.vm.closeProfile()
        app.go(Screen.PLAY); app.vm.setPlayMode(PlayMode.ONLINE); app.settle(); app.shot("light-online")
        app.vm.setPlayMode(PlayMode.BOT); app.vm.play.playUci("e2e4"); BoardRig.waitUntil { app.settle(20); app.vm.play.state.value.timeline.nodes.let { it.size == 2 && it.all { n -> n.annotation != null } } }
        app.settle(); app.shot("light-bot"); app.vm.setPlayMode(PlayMode.BOT)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun params() = listOf(arrayOf("w360dp-h640dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.3f), arrayOf("w412dp-h915dp-xhdpi", 1.0f))
    }
}
