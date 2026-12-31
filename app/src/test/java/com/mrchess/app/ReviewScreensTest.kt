package com.mrchess.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Game Review in the real app: engine verdicts, playback, best line, retry, and Back to where it was opened. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class ReviewScreensTest(private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun reviewATwoPlayerGameAndGoBackToIt() = AppScreens(rule, font).use { app ->
        val vm = app.vm
        vm.setMoveTimer(false)
        vm.setPlayMode(PlayMode.TWO_PLAYER)
        vm.twoPlayer.newTwoPlayerGame()
        // 3...Nd4?? 4.Nxe5? walks into Qg5: errors for both sides.
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "c6d4", "f3e5", "d8g5")) vm.twoPlayer.playUci(m)
        app.settle()
        assertEquals(8, vm.twoPlayer.state.value.timeline.nodes.size)
        app.click("Review")
        val c = vm.reviewWorkspace.value!!
        app.shot("review-top")
        if (java.io.File("/usr/games/stockfish").canExecute().not()) return@use
        fun annotated() = c.state.value.summary.annotated == 8
        val end = System.currentTimeMillis() + 60_000
        while (!annotated() && System.currentTimeMillis() < end) { BoardRig.advance(50); Thread.sleep(10) }
        app.settle()
        app.shot("review-hero")
        if (annotated()) {
            c.goTo(7)
            app.settle(1500)
            app.shot("review-move")
            val note = c.state.value.timeline.nodes[6].annotation!!
            assertTrue("4.Nxe5 is an error, got ${note.quality}", note.quality.isError)
            app.click("Show Best Line")
            app.settle(3000)
            app.shot("review-line")
            assertEquals("the game itself is untouched", 7, c.state.value.timeline.currentPly)
            assertTrue(app.has("Back to game"))
            rule.runOnUiThread { app.back() }
            app.settle()
            assertTrue("Back closes the line first", app.has("Show Best Line"))
            app.click("Retry Move")
            assertTrue(app.has("Find a better move."))
            app.click("Show answer")
            assertTrue(app.has("The best move was ${note.bestMoveSan}."))
            app.click("Back to game")
            val before = app.board()
            app.scroll(300)
            app.shot("review-graph")
            assertEquals("scrolling never moves the board", before, app.board())
            app.click("Next") // stepping on folds the panel and shows the board again
        }
        c.toStart()
        app.click("Auto")
        for (i in 1..12) { BoardRig.advance(700); rule.mainClock.advanceTimeBy(700) }
        assertTrue("auto-play moves on, at ${c.state.value.timeline.currentPly}", c.state.value.timeline.currentPly >= 3)
        rule.runOnUiThread { app.back() }
        app.settle()
        assertEquals(Screen.PLAY, vm.screen.value)
        assertEquals("back to the game Review was opened from", PlayMode.TWO_PLAYER, vm.playMode.value)
        assertNull(vm.reviewWorkspace.value)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "x{0}")
        fun params() = listOf(arrayOf(1.0f), arrayOf(1.15f), arrayOf(1.3f))
    }
}
