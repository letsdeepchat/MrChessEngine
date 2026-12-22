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

    private fun twoPlayer() { rig = BoardRig(SessionMode.TWO_PLAYER); rig.c.newTwoPlayerGame(); rig.c.setActive(true) }
    private fun bot(side: Side) { rig = BoardRig(SessionMode.PLAY_AI); rig.c.setActive(true); rig.c.newGame(side, 1500) }

    @Test fun twoPlayerMovesOnlyAfterEachCountdown() {
        twoPlayer()
        rig.move("e2", "e4") // at once, before the badge's first tick
        assertEquals(emptyList<String>(), rig.moves)
        assertEquals("the piece stays selected", 12, rig.c.state.value.selected)
        assertTrue(rig.c.lockNudge.value)
        BoardRig.advance(2_900)
        rig.move("e2", "e4")
        rig.c.playUci("e2e4") // the coach card's "Play" button
        assertEquals(emptyList<String>(), rig.moves)
        BoardRig.advance(100) // 3.0 s: unlocked to the millisecond
        assertEquals(0, rig.secondsLeft)
        rig.move("e2", "e4")
        assertEquals(listOf("e2e4"), rig.moves)
        rig.move("e7", "e5") // Black's own countdown has just started
        assertEquals(1, rig.moves.size)
        BoardRig.advance(3_000)
        rig.move("e7", "e5")
        assertEquals(listOf("e2e4", "e7e5"), rig.moves)
    }

    @Test fun reachingZeroNeverMovesForThePlayer() {
        bot(Side.WHITE)
        rig.tap("e2")
        BoardRig.advance(60_000)
        assertEquals(emptyList<String>(), rig.moves)
        assertFalse(rig.c.moveLocked())
        rig.tap("e4")
        assertEquals("e2e4", rig.moves.first())
    }

    @Test fun playBotLocksTheReplyToTheBotsOpeningMove() {
        bot(Side.BLACK)
        rig.awaitPlies(1)
        assertTrue(rig.c.moveLocked())
        val reply = rig.c.state.value.position.legalMoves().first().uci
        rig.c.playUci(reply)
        assertEquals(1, rig.moves.size)
        BoardRig.advance(3_000)
        rig.c.playUci(reply)
        assertEquals(reply, rig.moves[1])
    }

    @Test fun newGameRestartsTheClockAndTheLockTogether() {
        twoPlayer()
        BoardRig.advance(5_000)
        assertFalse(rig.c.moveLocked())
        rig.c.newTwoPlayerGame() // same position as before: the badge must restart with the lock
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
        rig.move("e2", "e4")
        BoardRig.advance(3_000)
        rig.c.undo()
        BoardRig.advance(1)
        assertTrue(rig.c.moveLocked())
        assertEquals(3, rig.secondsLeft)
        BoardRig.advance(3_000)
        rig.move("e2", "e4")
        assertEquals(1, rig.moves.size)
        assertTrue("the same position after a replayed move is locked again", rig.c.moveLocked())
    }

    @Test fun pauseKeepsTheRemainingTimeAndResumeFinishesIt() {
        twoPlayer()
        BoardRig.advance(1_000)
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
        BoardRig.advance(3_000)
        rig.move("d2", "d4")
        assertEquals(listOf("d2d4"), rig.moves)
    }
}
