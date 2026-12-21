package com.mrchess.core

import com.mrchess.core.engine.Score
import com.mrchess.core.learn.MoveDeadlines
import com.mrchess.core.review.GameSummary
import com.mrchess.core.review.LegacyFields
import com.mrchess.core.review.MoveAnnotation
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Pgn
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.14: the move-points system is gone; accuracy stays and old saved games still load. */
class PointsRemovalTest {
    private fun ann(q: MoveQuality, wpl: Double) = MoveAnnotation(q, 0, Score(0), Score(0), wpl, null, null, null, null, "")

    @Test fun accuracyIsDeterministic() {
        val moves = listOf(
            Side.WHITE to ann(MoveQuality.BOOK, 0.0), Side.BLACK to ann(MoveQuality.BOOK, 0.0),
            Side.WHITE to ann(MoveQuality.BEST, 0.0), Side.BLACK to ann(MoveQuality.MISTAKE, 14.0),
            Side.WHITE to ann(MoveQuality.INACCURACY, 6.0), Side.BLACK to ann(MoveQuality.BLUNDER, 35.0),
        )
        val a = GameSummary.of(moves)
        val b = GameSummary.of(moves.toList())
        assertEquals(a.accuracyWhite, b.accuracyWhite)
        assertEquals(a.accuracyBlack, b.accuracyBlack)
        assertNotNull(a.accuracyWhite); assertNotNull(a.accuracyBlack)
        assertTrue(a.accuracyWhite!! in 0.0..100.0 && a.accuracyBlack!! in 0.0..100.0)
        assertTrue("White played better", a.accuracyWhite!! > a.accuracyBlack!!)
    }

    @Test fun legacyPredictionTagLoadsAndIsDropped() {
        // A game saved by 1.11–1.13 with pre-move predictions in its PGN.
        val pgn = """
            [Event "Casual"]
            [White "You"]
            [Black "Engine 1500"]
            [${LegacyFields.PREDICTIONS_TAG} "0:BEST,2:GOOD"]
            [Result "*"]

            1. e4 e5 2. Nf3 *
        """.trimIndent()
        val t = GameTimeline.fromGame(Pgn.parse(pgn))
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), t.nodes.map { it.uci })
        assertFalse(LegacyFields.PREDICTIONS_TAG in t.tags)
        assertFalse(LegacyFields.PREDICTIONS_TAG in t.toGame().toPgn())
        assertEquals("You", t.tags["White"])
    }

    @Test fun timelineCarriesNoPointFields() {
        val t = GameTimeline().play(Move.fromUci("e2e4"))
        val fields = t.nodes.single()::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(fields.none { "point" in it || "prediction" in it || "bonus" in it })
        assertTrue(GameTimeline::class.java.declaredMethods.none { it.name.lowercase().contains("points") })
    }

    @Test fun moveClockPausesAndResumesOnAMonotonicClock() {
        var now = 1_000L
        val d = MoveDeadlines { now }
        assertEquals(10_000, d.remaining("p1", 10_000))
        now += 3_000
        assertEquals(7_000, d.remaining("p1", 10_000))
        d.pause("p1")
        now += 60_000 // app in the background for a minute
        d.resume("p1")
        assertEquals(7_000, d.remaining("p1", 10_000))
        now += 2_000
        assertEquals(5_000, d.remaining("p1", 10_000))
        // Browsing away and back never resets a position's clock; a new game does.
        assertEquals(10_000, d.remaining("p2", 10_000))
        assertEquals(5_000, d.remaining("p1", 10_000))
        d.clear()
        assertEquals(10_000, d.remaining("p1", 10_000))
        now += 20_000
        assertEquals(0, d.remaining("p1", 10_000))
    }
}
