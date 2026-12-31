package com.mrchess.app

import com.mrchess.app.ui.SessionMode
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.rules.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The move countdown locks the player's moves in the session itself, whatever the board's touch layer does. */
@RunWith(RobolectricTestRunner::class)
class MoveTimerLockTest {
    private lateinit var rig: BoardRig
    @After fun tearDown() = rig.close()

    private fun twoPlayer() { rig = BoardRig(SessionMode.TWO_PLAYER); rig.c.newTwoPlayerGame(); rig.c.setActive(true); rig.playOpening() }
    private fun bot(side: Side) { rig = BoardRig(SessionMode.PLAY_AI); rig.c.setActive(true); rig.c.newGame(side, 1500) }

    @Test fun openingMovesHaveNoCountdown() {
        rig = BoardRig(SessionMode.TWO_PLAYER); rig.c.newTwoPlayerGame(); rig.c.setActive(true)
        BoardRig.OPENING.forEachIndexed { i, uci ->
            BoardRig.advance(1)
            assertFalse("move ${i / 2 + 1} is free", rig.c.moveLocked())
            assertTrue("the badge says so", rig.c.think.value!!.book)
            rig.c.playUci(uci)
        }
        BoardRig.advance(1)
        assertEquals(6, rig.c.think.value!!.moveNumber)
        assertFalse(rig.c.think.value!!.book)
        assertTrue("move 6 starts the countdown", rig.c.moveLocked())
    }

    @Test fun twoPlayerMovesOnlyAfterEachCountdown() {
        twoPlayer()
        rig.move("a2", "a3")
        assertEquals(10, rig.moves.size)
        assertEquals("the piece stays selected", 8, rig.c.state.value.selected)
        assertTrue(rig.c.lockNudge.value)
        BoardRig.advance(2_900)
        rig.move("a2", "a3")
        rig.c.playUci("a2a3") // the coach card's "Play" button
        assertEquals(10, rig.moves.size)
        BoardRig.advance(100) // 3.0 s: unlocked to the millisecond
        assertEquals(0, rig.secondsLeft)
        rig.move("a2", "a3")
        assertEquals("a2a3", rig.moves[10])
        rig.move("a7", "a6") // Black's own countdown has just started
        assertEquals(11, rig.moves.size)
        BoardRig.advance(3_000)
        rig.move("a7", "a6")
        assertEquals("a7a6", rig.moves[11])
    }

    @Test fun reachingZeroNeverMovesForThePlayer() {
        twoPlayer()
        rig.tap("a2")
        BoardRig.advance(60_000)
        assertEquals(10, rig.moves.size)
        assertFalse(rig.c.moveLocked())
        rig.tap("a3")
        assertEquals("a2a3", rig.moves.last())
    }

    @Test fun playBotLocksThePlayersSixthMove() {
        for (side in Side.entries) {
            bot(side)
            if (side == Side.BLACK) rig.awaitPlies(1)
            rig.playBotOpening()
            assertTrue(rig.c.moveLocked())
            val n = rig.moves.size
            val reply = rig.c.state.value.position.legalMoves().first().uci
            rig.c.playUci(reply)
            assertEquals(n, rig.moves.size)
            BoardRig.advance(60_000)
            assertEquals("nothing is played at zero", n, rig.moves.size)
            rig.c.playUci(reply)
            assertEquals(reply, rig.moves[n])
            if (side == Side.WHITE) rig.close()
        }
    }

    @Test fun newGameClearsTheLock() {
        twoPlayer()
        assertTrue(rig.c.moveLocked())
        rig.c.newTwoPlayerGame()
        BoardRig.advance(1)
        assertFalse(rig.c.moveLocked())
        rig.playOpening()
        BoardRig.advance(1)
        assertTrue(rig.c.moveLocked())
        assertEquals(3, rig.secondsLeft)
        BoardRig.advance(3_000)
        assertFalse(rig.c.moveLocked())
        assertEquals(0, rig.secondsLeft)
    }

    @Test fun undoGivesAFullCountdownThatEnds() {
        twoPlayer()
        BoardRig.advance(3_000)
        rig.move("a2", "a3")
        BoardRig.advance(3_000)
        rig.c.undo()
        BoardRig.advance(1)
        assertTrue(rig.c.moveLocked())
        assertEquals(3, rig.secondsLeft)
        BoardRig.advance(3_000)
        rig.move("a2", "a3")
        assertEquals(11, rig.moves.size)
        assertTrue("the same position after a replayed move is locked again", rig.c.moveLocked())
    }

    @Test fun pauseKeepsTheRemainingTimeAndResumeFinishesIt() {
        twoPlayer()
        BoardRig.advance(1_000 - 1) // the opening helper used the first millisecond
        rig.c.setActive(false)
        BoardRig.advance(60_000)
        rig.c.setActive(true)
        assertTrue(rig.c.moveLocked())
        assertEquals(2, rig.secondsLeft)
        BoardRig.advance(2_000)
        assertFalse(rig.c.moveLocked())
    }

    @Test fun switchingTheTimerOffUnlocksAtOnceAndPresetsApply() {
        twoPlayer()
        assertTrue(rig.c.moveLocked())
        rig.timerOn.value = false
        assertFalse(rig.c.moveLocked())
        rig.timerOn.value = true
        rig.preset.value = TimerPreset.DEEP
        BoardRig.advance(9_900)
        assertTrue(rig.c.moveLocked())
        BoardRig.advance(100)
        assertFalse(rig.c.moveLocked())
    }

    @Test fun nothingIsLockedOnceTheGameIsOver() {
        twoPlayer()
        assertTrue(rig.c.moveLocked())
        rig.c.resign()
        assertFalse(rig.c.moveLocked())
        rig.c.newTwoPlayerGame()
        rig.move("d2", "d4")
        assertEquals(listOf("d2d4"), rig.moves)
    }
}
