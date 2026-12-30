package com.mrchess.app

import com.mrchess.app.data.EngineProvider
import com.mrchess.app.ui.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every move gets its badge, however fast the moves come, wherever the player looks, and when the engine dies. */
@RunWith(RobolectricTestRunner::class)
class BadgeQueueTest {
    private fun rig(mode: SessionMode, block: (BoardRig) -> Unit) {
        assumeTrue(BoardRig.engineDir.list()!!.isNotEmpty())
        val r = BoardRig(mode); r.timerOn.value = false
        try { r.c.setActive(true); block(r) } finally { r.close() }
    }
    private fun BoardRig.missing() = c.state.value.timeline.nodes.withIndex().filter { it.value.annotation == null }.map { it.index }

    @Test fun fastMovesAndLookingBack() = rig(SessionMode.TWO_PLAYER) { r ->
        for (m in BoardRig.OPENING) { r.c.playUci(m); BoardRig.advance(1); r.c.back(); r.c.forward() }
        r.c.toStart()
        BoardRig.waitUntil { r.missing().isEmpty() }
        assertEquals(10, r.c.state.value.summary.annotated)
    }

    @Test fun theEngineDiesInBetween() = rig(SessionMode.TWO_PLAYER) { r ->
        for (m in BoardRig.OPENING.take(4)) r.c.playUci(m)
        BoardRig.waitUntil { r.missing().isEmpty() }
        EngineProvider.shutdown()
        for (m in BoardRig.OPENING.drop(4)) r.c.playUci(m)
        BoardRig.waitUntil { r.missing().isEmpty() }
    }

    @Test fun againstTheBot() = rig(SessionMode.PLAY_AI) { r ->
        repeat(6) {
            val n = r.moves.size
            r.c.playUci(r.c.state.value.position.legalMoves().first().uci)
            r.awaitPlies(n + 2)
        }
        BoardRig.waitUntil { r.missing().isEmpty() }
    }
}
