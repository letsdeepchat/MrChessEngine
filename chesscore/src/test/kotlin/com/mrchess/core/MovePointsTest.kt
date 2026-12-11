package com.mrchess.core

import com.mrchess.core.engine.Score
import com.mrchess.core.review.MoveAnnotation
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Pgn
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovePointsTest {
    private fun ann(q: MoveQuality) = MoveAnnotation(q, 0, Score(0), Score(0), 0.0, null, null, null, null, "")

    @Test fun pointTable() {
        val expected = mapOf(
            MoveQuality.BRILLIANT to 5, MoveQuality.GREAT to 4, MoveQuality.BEST to 3, MoveQuality.EXCELLENT to 2,
            MoveQuality.GOOD to 1, MoveQuality.BOOK to 0, MoveQuality.INACCURACY to -1, MoveQuality.MISS to -2,
            MoveQuality.MISTAKE to -3, MoveQuality.BLUNDER to -4, MoveQuality.FORCED to 0,
        )
        for ((q, p) in expected) assertEquals(q.name, p, MovePoints.of(q))
    }

    @Test fun bothSidesScoreAndPredictionsEarnBonus() {
        var t = GameTimeline()
        t = t.play(Move.fromUci("e2e4"))
        t = t.play(Move.fromUci("e7e5"), prediction = MoveQuality.BEST)
        t = t.play(Move.fromUci("g1f3"), prediction = MoveQuality.GREAT)
        t = t.play(Move.fromUci("b8c6"), prediction = MoveQuality.GOOD) // not classified yet
        t = t.annotate(0, ann(MoveQuality.BOOK)).annotate(1, ann(MoveQuality.BEST)).annotate(2, ann(MoveQuality.BLUNDER))
        val w = t.points[Side.WHITE]
        val b = t.points[Side.BLACK]
        assertEquals(-4, w.movePoints); assertEquals(0, w.bonus); assertEquals(1, w.guesses); assertEquals(0.0, w.predictionAccuracy!!, 0.0)
        assertEquals(3, b.movePoints); assertEquals(2, b.bonus); assertEquals(5, b.total)
        assertEquals(2, b.guesses); assertEquals(1, b.judged); assertEquals(100.0, b.predictionAccuracy!!, 0.0)
        assertNull(GameTimeline().points[Side.WHITE].predictionAccuracy)
    }

    @Test fun predictionsSurviveThePgnRoundTrip() {
        var t = GameTimeline()
        t = t.play(Move.fromUci("e2e4"), prediction = MoveQuality.BEST)
        t = t.play(Move.fromUci("e7e5"))
        t = t.play(Move.fromUci("g1f3"), prediction = MoveQuality.GOOD)
        val back = GameTimeline.fromGame(Pgn.parse(t.toGame().toPgn()))
        assertEquals(listOf(MoveQuality.BEST, null, MoveQuality.GOOD), back.nodes.map { it.prediction })
        assertNull(back.tags[MovePoints.TAG])
    }
}
