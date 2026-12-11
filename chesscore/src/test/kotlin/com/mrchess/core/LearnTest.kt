package com.mrchess.core

import com.mrchess.core.learn.ClassicBasics
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.OpeningDrill
import com.mrchess.core.learn.PracticeSet
import com.mrchess.core.learn.ThinkTime
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.puzzle.Puzzle
import com.mrchess.core.puzzle.PuzzleContext
import com.mrchess.core.review.OpeningBook
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnTest {
    private fun timeline(ucis: List<String>) = ucis.fold(GameTimeline()) { t, u -> t.play(Move.fromUci(u)) }

    @Test fun timerPresetsStartAfterMoveFive() {
        for (p in TimerPreset.entries) for (n in 1..5) assertNull(p.secondsFor(n))
        fun row(p: TimerPreset, vararg n: Int) = n.map { p.secondsFor(it) }
        assertEquals(listOf(3, 3, 5, 5, 10, 10, 15, 15), row(TimerPreset.BLITZ, 6, 10, 11, 15, 16, 20, 21, 120))
        assertEquals(listOf(5, 5, 10, 10, 15, 15, 30, 30), row(TimerPreset.STANDARD, 6, 10, 11, 15, 16, 20, 21, 120))
        assertEquals(listOf(10, 10, 20, 20, 30, 30, 50, 50, 60, 60), row(TimerPreset.DEEP, 6, 10, 11, 15, 16, 20, 21, 25, 26, 120))
        for (p in TimerPreset.entries) assertTrue((6..200).all { p.secondsFor(it)!! <= p.maxSeconds })
        // Both sides count their own moves: plies 0/1 are move 1, plies 2/3 move 2; move 6 starts at ply 10.
        assertEquals(listOf(1, 1, 2, 2, 3), (0..4).map(ThinkTime::moveNumberAtPly))
        assertEquals(6, ThinkTime.moveNumberAtPly(10))
        assertEquals(TimerPreset.DEEP, TimerPreset.byId("deep"))
        assertEquals(TimerPreset.DEFAULT, TimerPreset.byId(null))
    }

    @Test fun everyLessonIsSolvableAndRejectsOtherMoves() {
        for (lesson in ClassicBasics.lessons) for (task in lesson.tasks) {
            assertTrue("${lesson.id}: ${Position.validate(task.fen)}", Position.validate(task.fen).isEmpty())
            val pos = Position.fromFen(task.fen)
            val legal = pos.legalMoves()
            assertTrue("${lesson.id}: '${task.prompt}' has a solution", legal.any { task.goal.accepts(pos, it) })
            assertTrue("${lesson.id}: '${task.prompt}' rejects something", legal.any { !task.goal.accepts(pos, it) })
        }
    }

    @Test fun stalemateLessonRejectsTheStalemate() {
        val task = ClassicBasics.byId("stalemate")!!.tasks.single()
        val pos = Position.fromFen(task.fen)
        assertFalse(task.goal.accepts(pos, Move.fromUci("f1f7")))
        assertTrue(task.goal.accepts(pos, Move.fromUci("f1f8")))
    }

    @Test fun openingLinesAreLegalAndInBook() {
        for (line in OpeningCatalog.lines) {
            var p = Position.start()
            for (uci in line.moves) {
                val m = Move.fromUci(uci)
                assertTrue("${line.id}: $uci", p.isLegal(m))
                p = p.play(m)
            }
            val t = timeline(line.moves)
            val o = OpeningTracker.ofGame(t)
            assertNotNull("${line.id} is recognised", o)
        }
    }

    @Test fun drillFlow() {
        val line = OpeningCatalog.byId("italian")!!
        var d = OpeningDrill(line, Side.BLACK)
        assertFalse(d.userTurn)
        d = d.opponentMove()
        assertTrue(d.userTurn)
        val (wrong, o1) = d.userMove(Move.fromUci("c7c5"))
        assertEquals(OpeningDrill.Outcome.WRONG, o1)
        assertEquals(1, wrong.ply)
        while (!d.finished) {
            d = if (d.userTurn) d.userMove(d.expected!!).first else d.opponentMove()
        }
        assertEquals(line.moves.size, d.ply)
    }

    @Test fun practicePositionsAreValid() {
        for (p in PracticeSet.positions) {
            assertTrue("${p.id}: ${Position.validate(p.fen)}", Position.validate(p.fen).isEmpty())
            assertEquals(p.side, Position.fromFen(p.fen).sideToMove)
        }
    }

    @Test fun openingTrackerFollowsTheGame() {
        val t = timeline("e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 h2h3 h7h6 a2a3 a7a6 b2b3 b7b6 g2g3 g7g6 d2d3 d7d6 c2c3 h8h7".split(' '))
        assertNull(OpeningTracker.at(t, 0))
        assertEquals("Italian Game", OpeningTracker.at(t, 6)!!.name.substringBefore(':'))
        // Out of book later on: the last named opening stays.
        assertNotNull(OpeningTracker.at(t, t.lastPly))
        assertTrue(OpeningBook.size > 3000)
    }

    @Test fun puzzleContext() {
        assertEquals("Sicilian Defense: Najdorf Variation", PuzzleContext.openingName(listOf("Sicilian_Defense", "Sicilian_Defense_Najdorf_Variation")))
        assertEquals("Italian Game", PuzzleContext.openingName(listOf("Italian_Game")))
        val p = Puzzle.parseCsvLine("x,r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3,f1c4 g8f6,600,fork opening short,Italian_Game Italian_Game_Two_Knights_Defense")!!
        val c = PuzzleContext.of(p)
        assertEquals("Italian Game: Two Knights Defense", c.opening)
        assertEquals("Opening", c.phase)
        assertEquals(listOf("fork"), c.themes.map { it.name })
        // Old five-column rows still parse.
        assertTrue(Puzzle.parseCsvLine("y,8/8/8/8/8/8/8/K6k w - - 0 1,a1a2 h1h2,500,endgame")!!.openingTags.isEmpty())
    }
}
