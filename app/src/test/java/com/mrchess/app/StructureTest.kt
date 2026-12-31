package com.mrchess.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.AppLanguage
import com.mrchess.app.ui.InfoSheet
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.Screen
import com.mrchess.app.ui.theme.ThemeColor
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Five tabs, one board position, one tab row, one set of settings, and no move points anywhere. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StructureTest(private val qualifiers: String, private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    private fun app(block: (AppScreens) -> Unit) { RuntimeEnvironment.setQualifiers(qualifiers); AppScreens(rule, font).use(block) }

    @Test fun theBoardNeverMoves() = app { app ->
        val vm = app.vm
        val seen = linkedMapOf<String, Rect>()
        fun see(name: String) { app.settle(); app.shot("board-$name"); seen[name] = app.board() }
        see("play-bot")
        val playTab = app.boundsOf("Play Bot")
        vm.setMoveTimer(false); see("no-timer"); vm.setMoveTimer(true)
        vm.play.requestHint(); see("hint"); vm.play.dismissCard()
        vm.setPlayMode(PlayMode.TWO_PLAYER); see("two-player")
        vm.setPlayMode(PlayMode.ONLINE); see("online")
        app.go(Screen.TV); see("live")
        val liveTab = app.boundsOf("Bullet")
        assertEquals("Live's row is where Play's row is", listOf(playTab.top, playTab.bottom, playTab.left), listOf(liveTab.top, liveTab.bottom, liveTab.left))
        app.scroll(400); see("live-scrolled")
        app.go(Screen.PUZZLES); BoardRig.waitUntil { app.settle(20); vm.puzzles.state.value.session != null }; see("puzzles")
        BoardRig.waitUntil { app.settle(20); vm.puzzles.state.value.session!!.state == com.mrchess.core.puzzle.PuzzleSession.State.YOUR_TURN }
        vm.puzzles.showSolution(); BoardRig.waitUntil { app.settle(20); vm.puzzles.state.value.session!!.finished }; see("puzzle-done")

        app.go(Screen.LEARN)
        val chapters = com.mrchess.core.learn.LearnTrack.entries.flatMap(Curriculum::chapters)
        val lesson = chapters.first().lessons.first { it.practice == null }
        vm.learn.openLesson(chapters.first(), lesson); see("lesson"); vm.learn.back()
        vm.learn.startDrill(OpeningCatalog.families(Side.WHITE).first().second.first(), Side.WHITE); see("drill"); vm.learn.back()
        vm.learn.newOpening(Side.WHITE); see("opening-editor"); vm.learn.closeEditor()
        val practice = chapters.firstNotNullOf { ch -> ch.lessons.firstOrNull { it.practice != null }?.let { ch to it } }
        vm.learn.openLesson(practice.first, practice.second); see("practice"); vm.learn.back()

        app.go(Screen.IMPORT); vm.gamesImport.setSource(com.mrchess.app.ui.ImportSource.MANUAL); see("import")
        vm.setImportText("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nd4"); vm.importText(); see("import-analysis")
        vm.reviewFrom(vm.importWorkspace.value!!); see("review")
        for ((name, r) in seen) assertEquals("$name at $qualifiers x$font", seen["play-bot"], r)
    }

    @Test fun fiveTabsAndMoreHoldsTheRest() = app { app ->
        app.vm.debugTier.set(com.mrchess.core.premium.Tier.FREE); app.settle()
        val vm = app.vm
        assertEquals(1, Screen.entries.count { it == Screen.MORE })
        val tabs = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
            .fetchSemanticsNodes().filter { it.boundsInRoot.top > app.board().bottom }
        assertEquals("exactly five tabs", 5, tabs.size)
        app.click("More"); app.shot("more")
        for (row in listOf("Upgrade to Premium", "Profile", "Import", "Review", "Settings")) assertTrue(row, app.has(row))
        assertFalse(app.has("Support the Developer"))
        app.click("Import"); assertEquals(Screen.IMPORT, vm.screen.value)
        rule.runOnUiThread { app.back() }; app.settle(); assertEquals(Screen.MORE, vm.screen.value)
        app.click("Review"); assertEquals(Screen.REVIEW, vm.screen.value); app.shot("review-list")
        rule.runOnUiThread { app.back() }; app.settle(); assertEquals(Screen.MORE, vm.screen.value)
        app.click("Upgrade to Premium"); app.shotDialog("premium"); vm.closeSheet(); app.settle()

        app.click("Settings"); app.shot("settings-1")
        val order = listOf("Theme Color", "Language", "Move timer", "Show Move Hints", "Show Move Accuracy", "Board theme", "Support & Payment", "Help & FAQ", "App tour", "Rate Your App", "App version")
        val tops = order.map { app.boundsOfUnclipped(it).top }
        assertEquals("top to bottom", tops.sorted(), tops)
        app.scroll(620); app.shot("settings-2"); app.scroll(900); app.shot("settings-3")
        for (s in InfoSheet.entries) { vm.openSheet(s); app.settle(); app.shotDialog("sheet-${s.name.lowercase()}"); vm.closeSheet(); app.settle() }
        rule.runOnUiThread { app.back() }; app.settle(); assertEquals(Screen.MORE, vm.screen.value)
        rule.runOnUiThread { app.back() }; app.settle(); assertEquals(Screen.PLAY, vm.screen.value)
    }

    @Test fun menuAndSettingsAreTheSameSwitches() = app { app ->
        val vm = app.vm
        vm.setLiveCoach(false); vm.setShowMoveAccuracy(true); app.settle() // stored by an earlier run in this JVM
        app.clickDescribed("More options"); app.shotDialog("menu-play")
        for (row in listOf("Game Summary", "Move timer", "Fast / Blitz", "Show Move Hints", "Move predictions", "Show Move Accuracy", "Live coach", "Board theme", "Board sounds", "Profile", "About & licenses")) assertTrue(row, app.has(row))
        app.click("Show Move Accuracy"); app.click("Live coach"); app.click("Deep Thinking")
        assertFalse(vm.showMoveAccuracy.value)
        assertTrue("the board follows", vm.play.state.value.liveCoach && vm.twoPlayer.state.value.liveCoach)
        rule.runOnUiThread { org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed() }; app.settle()
        app.go(Screen.SETTINGS)
        assertTrue(app.isOn("Live coach")); assertFalse(app.isOn("Show Move Accuracy")); assertTrue(app.isOn("Deep Thinking"))
        app.click("Live coach")
        assertFalse(vm.play.state.value.liveCoach)
        vm.play.toggleLiveCoach(); app.settle()
        assertTrue("the switch under the board writes the same setting", app.isOn("Live coach"))
        vm.setShowMoveAccuracy(true); vm.setLiveCoach(false); vm.setTimerPreset(com.mrchess.core.learn.TimerPreset.DEFAULT)

        for (c in ThemeColor.entries) { vm.setThemeColor(c); app.go(Screen.MORE); app.shot("theme-${c.id}") }
        vm.setThemeColor(ThemeColor.BLOSSOM)
        vm.setLanguage(AppLanguage.HINDI); app.go(Screen.PLAY); app.shot("hindi-play"); app.go(Screen.SETTINGS); app.shot("hindi-settings")
        assertTrue(app.has("थीम का रंग"))
        vm.setLanguage(AppLanguage.ENGLISH); app.settle()
    }

    @Test fun noMovePointsAnywhere() = app { app ->
        val vm = app.vm
        fun clean(where: String) {
            val bad = app.texts().filter { Regex("\\bpts\\b|\\bpoints?\\b|bonus|[(+−-]\\d+\\)?$", RegexOption.IGNORE_CASE).containsMatchIn(it) && !Regex("[+−-]?\\d+\\.\\d|Tap a move").containsMatchIn(it) }
            assertEquals("$where shows points", emptyList<String>(), bad)
        }
        vm.setMoveTimer(false)
        vm.setPlayMode(PlayMode.TWO_PLAYER)
        vm.twoPlayer.setPrediction(com.mrchess.core.review.MoveQuality.BEST)
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "c6d4", "f3e5", "d8g5")) vm.twoPlayer.playUci(m)
        val end = System.currentTimeMillis() + 40_000
        while (vm.twoPlayer.state.value.summary.annotated < 8 && System.currentTimeMillis() < end) { BoardRig.advance(50); Thread.sleep(10) }
        app.settle(); app.shot("points-play"); clean("Two Player")
        vm.twoPlayer.openSummary(); app.settle(); app.shotDialog("summary"); clean("Game Summary")
        assertTrue(app.has("Start Review")); vm.twoPlayer.closeSummary()
        vm.reviewFrom(vm.twoPlayer); app.settle(); app.scroll(300); app.shot("points-review"); clean("Review")
        vm.openProfile(); app.settle(); clean("Profile")
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun params() = listOf(
            arrayOf("w360dp-h780dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.3f), arrayOf("w360dp-h640dp-xhdpi", 1.0f), arrayOf("w412dp-h915dp-xhdpi", 1.0f),
        )
    }
}
