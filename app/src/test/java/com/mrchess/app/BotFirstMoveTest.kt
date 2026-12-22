package com.mrchess.app

import com.mrchess.app.ui.SessionMode
import com.mrchess.core.rules.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Play Bot sessions with the bot as White: it always opens, exactly once. */
@RunWith(RobolectricTestRunner::class)
class BotFirstMoveTest {
    private val rig = BoardRig(SessionMode.PLAY_AI).also { it.timerOn.value = false }
    @After fun tearDown() = rig.close()

    private fun assertOneOpeningMove(label: String) {
        rig.awaitPlies(1)
        BoardRig.advance(3_000) // a duplicate request would play here
        assertEquals(label, 1, rig.moves.size)
        assertFalse(label, rig.c.state.value.engineThinking)
        assertTrue(label, rig.c.state.value.canMovePieces)
    }

    @Test fun newGamesRematchesAndDifficultyChanges() {
        rig.c.setActive(true)
        for ((i, elo) in listOf(800, 1100, 1500, 2000, 2600, 3200).withIndex()) {
            rig.c.newGame(Side.BLACK, elo)
            assertOneOpeningMove("game $i at $elo")
            rig.c.restart()
            assertOneOpeningMove("rematch $i at $elo")
        }
    }

    @Test fun switchingSidesNeverDoubleMoves() {
        rig.c.setActive(true)
        repeat(3) { i ->
            rig.c.newGame(Side.WHITE, 1500)
            BoardRig.advance(3_000)
            assertEquals("the bot must wait for White, round $i", 0, rig.moves.size)
            rig.move("e2", "e4")
            rig.awaitPlies(2)
            BoardRig.advance(2_000)
            assertEquals(2, rig.moves.size)
            rig.c.newGame(Side.BLACK, 1500)
            assertOneOpeningMove("switched to Black, round $i")
        }
    }

    @Test fun leavingAndReturningWhileTheBotThinks() {
        rig.c.setActive(true)
        rig.c.newGame(Side.BLACK, 1500)
        repeat(5) { // rotation / app switch before the opening move lands
            BoardRig.advance(100)
            rig.c.setActive(false)
            BoardRig.advance(1_000)
            assertEquals(0, rig.moves.size)
            rig.c.setActive(true)
        }
        assertOneOpeningMove("after returning")
        // A New Game started while the board is off screen is picked up on return.
        rig.c.setActive(false)
        rig.c.newGame(Side.BLACK, 1500)
        rig.c.setActive(true)
        assertOneOpeningMove("started off screen")
    }

    @Test fun takingBackTheBotsFirstMoveMakesItOpenAgain() {
        rig.c.setActive(true)
        rig.c.newGame(Side.BLACK, 1500)
        rig.awaitPlies(1)
        rig.c.undo()
        assertOneOpeningMove("after undo")
    }
}
