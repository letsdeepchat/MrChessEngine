package com.mrchess.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.LearnTab
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.Screen
import com.mrchess.app.ui.TourStep
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.premium.Tier
import com.mrchess.core.rules.Side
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

/** 1.19: walkthrough, exit question, Learn sections, lobby grid, review columns, accuracy row, footer. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Upgrade119ScreensTest(private val qualifiers: String, private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()
    private fun app(tier: Tier = Tier.LIFETIME, tour: Boolean = false, block: (AppScreens) -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers); AppScreens(rule, font, tier, tour).use(block)
    }
    private fun bounds(tag: String): List<Rect> = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun theWalkthroughShowsOnceAndCanBeReplayed() = app(tour = true) { app ->
        val vm = app.vm
        for (s in TourStep.entries) {
            assertEquals(s, vm.tour.value); assertEquals(s.screen, vm.screen.value)
            assertTrue(s.title, app.has(s.title))
            app.shot("tour-${s.ordinal + 1}")
            val card = bounds("tourCard").single(); val all = bounds("tour").single()
            assertTrue("$s: card $card inside $all", card.top >= all.top && card.bottom <= all.bottom && card.height > 100 * app.density)
            s.spot?.let { com.mrchess.app.ui.TourBounds[it]!!.let { hole -> assertFalse("$s: the card covers what it explains", card.overlaps(hole)) } }
            if (s == TourStep.SCORE) { rule.runOnUiThread { app.back() }; app.settle(); assertEquals("Back is one step back", TourStep.MODES, vm.tour.value); app.click("Next") }
            app.click(if (s == TourStep.entries.last()) "Start playing" else "Next")
        }
        assertNull(vm.tour.value); assertEquals(Screen.PLAY, vm.screen.value)
        vm.tourIfNew(); assertNull("only once", vm.tour.value)
        app.go(Screen.SETTINGS); app.click("App tour"); assertEquals(TourStep.WELCOME, vm.tour.value)
        app.click("Skip"); assertNull(vm.tour.value)

        // Leaving the app asks first.
        rule.runOnUiThread { app.back() }; app.settle()
        assertTrue(app.has("Exit Mr. Chess Trainer?")); app.shotDialog("exit")
        app.click("Stay"); assertFalse(app.has("Exit Mr. Chess Trainer?"))
    }

    @Test fun laterLearnSectionsNeedPremiumOrTheCode() = app(Tier.FREE) { app ->
        val learn = app.vm.learn
        fun st() = learn.state.value
        learn.resetProgress(); learn.clearMessage()
        app.go(Screen.LEARN)
        for (tab in LearnTab.entries) { learn.setTab(tab); app.settle(); assertTrue("$tab starts empty", app.texts().none { it == "✓ Completed" }); app.shot("free-learn-${tab.id}"); app.scroll(620); app.shot("free-learn-${tab.id}-2") }
        for (track in LearnTrack.entries) Curriculum.chapters(track).forEachIndexed { i, c ->
            learn.openLesson(c, c.lessons.first())
            assertEquals("${c.title}: only section 1 is free", i == 0, st().boardOpen)
            assertEquals(if (i == 0) null else c.title, st().unlock)
            learn.back(); learn.closeUnlock()
        }
        for (side in Side.entries) OpeningCatalog.families(side).forEachIndexed { i, (family, lines) ->
            learn.startDrill(lines.last(), side)
            assertEquals("$side $family", i == 0, st().boardOpen)
            learn.back(); learn.closeUnlock()
        }
        learn.setTab(LearnTab.FUNDAMENTALS)
        val second = Curriculum.chapters(LearnTrack.FUNDAMENTALS)[1]
        learn.openLesson(second, second.lessons.first()); app.settle()
        assertTrue(app.has("Unlock “${second.title}”")); app.shotDialog("unlock")
        for (bad in listOf("", "developer", "developertesting", "test")) { learn.submitCode(bad); assertFalse(st().unlocked); assertTrue(st().codeError) }
        assertNotNull("the sheet stays open", st().unlock)
        learn.submitCode("  Developer TESTING ")
        app.settle()
        assertTrue(st().unlocked); assertNull(st().unlock)
        assertTrue("kept on the phone", com.mrchess.app.data.SettingsRepository(app.vm.getApplication()).learnUnlockedByCode.value)
        learn.openLesson(second, second.lessons.first()); assertTrue(st().boardOpen); learn.back()
        learn.startDrill(OpeningCatalog.families(Side.BLACK).last().second.first(), Side.BLACK); assertTrue(st().boardOpen); learn.back()
        learn.lockAgain(); app.settle(); assertFalse(st().unlocked)
    }

    @Test fun aShownSolutionDoesNotCompleteALesson() = app(Tier.FREE) { app ->
        val learn = app.vm.learn
        fun st() = learn.state.value
        learn.resetProgress(); learn.clearMessage(); app.go(Screen.LEARN)
        val c = Curriculum.chapters(LearnTrack.FUNDAMENTALS).first(); val l = c.lessons.first { it.practice == null }
        learn.openLesson(c, l)
        repeat(l.tasks.size) { learn.lessonSolution(); learn.nextTask() }
        app.settle()
        assertFalse("shown is not solved", st().progress.isDone(c.key(l)))
        assertEquals("back to the first one shown", 0, st().lesson!!.task)
        fun solve() { val r = st().lesson!!; val m = r.position.legalMoves().first { r.current.goal.accepts(r.position, it) }; learn.onSquareTap(m.from); learn.onSquareTap(m.to) }
        while (st().lesson?.lesson == l) { solve(); assertTrue(st().lesson!!.done); learn.nextTask() }
        app.settle()
        assertTrue("solved without help", st().progress.isDone(c.key(l)))
        learn.back(); app.settle(); app.shot("learn-one-done")
        learn.resetProgress(); app.settle(); assertFalse(st().progress.isDone(c.key(l)))
    }

    @Test fun theFooterOvalIsAroundTheIconOnly() = app { app ->
        val vm = app.vm
        vm.setPlayMode(PlayMode.BOT); app.settle(); app.shot("score-bot")
        val row = com.mrchess.app.ui.TourBounds[com.mrchess.app.ui.TourSpot.SCORE]!!
        val oval = bounds("navOval").single()
        assertEquals("the oval is around the icon only", 30 * app.density, oval.height, 2f)
        assertTrue("its caption is below it", rule.onAllNodes(androidx.compose.ui.test.hasText("Play"), useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.top >= oval.bottom - 1 })
        assertTrue(row.width > 300 * app.density)
    }

    @Test fun reviewIconsStandInOneColumn() = app { app ->
        val vm = app.vm
        vm.setPlayMode(PlayMode.TWO_PLAYER); vm.setMoveTimer(false); app.settle(); vm.twoPlayer.newTwoPlayerGame()
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "c6d4", "f3e5", "d8g5")) vm.twoPlayer.playUci(m) // as fast as they come
        BoardRig.waitUntil { app.settle(20); vm.twoPlayer.state.value.timeline.nodes.all { it.annotation != null } }
        app.settle(); app.shot("badges-two-player")
        val chips = rule.onAllNodes(androidx.compose.ui.test.hasText("%", substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.bottom < app.board().top }
        assertTrue("White and Black accuracy", chips.size >= 2)
        vm.reviewFrom(vm.twoPlayer); app.settle(1500); app.shot("review-new-top")
        val auto = app.boundsOf("Auto"); val next = app.boundsOf("Next")
        assertEquals("Auto and Next are one height", next.height, auto.height, 1f); assertEquals(next.width, auto.width, 1f)
        val start = app.boundsOf("Start Review")
        assertTrue("Start Review $start is whole above Auto $auto", start.bottom <= auto.top + 1 || start.top >= auto.bottom - 1)
        app.scroll(300); app.shot("review-new-grid")
        val icons = rule.onAllNodes(hasTestTag("classIcon"), useUnmergedTree = true).fetchSemanticsNodes().map { it.positionInRoot.x }
        assertTrue(icons.size >= 8); assertEquals("one straight column", 1, icons.distinct().size)
        vm.setMoveTimer(true)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun params() = listOf(
            arrayOf("w360dp-h640dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.3f), arrayOf("w412dp-h915dp-xhdpi", 1.0f),
        )
    }
}
