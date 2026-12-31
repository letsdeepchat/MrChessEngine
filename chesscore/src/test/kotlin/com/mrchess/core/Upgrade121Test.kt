package com.mrchess.core

import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.ClockPreset
import com.mrchess.core.rules.GameClock
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import com.mrchess.core.tv.LichessTv
import com.mrchess.core.tv.TvEvent
import com.mrchess.core.tv.TvLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.21: chess clocks, badges without the engine, and the live game's move list. */
class Upgrade121Test {
    @Test fun clockCountsAddsAndSwitches() {
        var c = GameClock(ClockPreset.BLITZ_3_2)
        assertFalse(c.running); assertEquals(180_000, c.left(Side.WHITE, 99_000)); assertEquals("nothing to start before move 1", false, c.resumed(5).running)
        c = c.moved(1_000) // White's first move is free
        assertEquals(180_000, c.left(Side.WHITE, 9_000)); assertEquals(172_000, c.left(Side.BLACK, 9_000)); assertEquals(Side.BLACK, c.toMove)
        c = c.moved(11_000) // Black used 10 s, gets 2 back
        assertEquals(172_000, c.left(Side.BLACK, 50_000)); assertEquals(179_000, c.left(Side.WHITE, 12_000))
        c = c.paused(12_000)
        assertEquals(179_000, c.left(Side.WHITE, 500_000)); assertFalse(c.flagged(500_000))
        c = c.resumed(600_000)
        assertEquals(178_000, c.left(Side.WHITE, 601_000))
        assertTrue(c.flagged(600_000 + 179_000)); assertEquals(0, c.left(Side.WHITE, 9_000_000))
        val back = c.backTo(1, 700_000)
        assertEquals("Black to move again with the time of then", 180_000, back.left(Side.BLACK, 700_000)); assertEquals(Side.BLACK, back.toMove); assertTrue(back.running)
        assertEquals(1, back.plies); assertFalse(c.backTo(0, 700_000).running)
    }

    @Test fun clockSurvivesTheAppBeingClosed() {
        val c = GameClock(ClockPreset.BLITZ_3_2).moved(1_000).moved(11_000)
        val back = GameClock.decode(c.encode(16_000))!!
        assertFalse(back.running); assertEquals(2, back.plies); assertEquals(Side.WHITE, back.toMove)
        assertEquals(175_000, back.left(Side.WHITE, 999)); assertEquals(172_000, back.left(Side.BLACK, 999))
        assertEquals(null, GameClock.decode("")); assertEquals(null, GameClock.decode("3+2;WHITE;x"))
    }

    @Test fun clockTextAndTimeouts() {
        assertEquals(listOf("0:00", "0:00.1", "0:09.9", "0:10", "1:00", "10:00", "1:00:01"), listOf(0L, 40L, 9_900L, 9_950L, 59_001L, 600_000L, 3_600_001L).map(GameClock::format))
        assertEquals("0-1", GameClock.timeoutTags(Side.WHITE, Position.start())["Result"])
        assertEquals("White lost on time", GameClock.timeoutTags(Side.WHITE, Position.start())["Termination"])
        assertEquals("a bare king can't win", "1/2-1/2", GameClock.timeoutTags(Side.WHITE, Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"))["Result"])
        assertEquals("900+10", ClockPreset.RAPID_15_10.pgn); assertNull(ClockPreset.byId("untimed"))
    }

    @Test fun bookAndForcedNeedNoEngine() {
        var t = GameTimeline()
        for (m in listOf("e2e4", "e7e5", "a2a4", "a7a5", "a1a3")) t = t.play(Move.fromUci(m))
        assertEquals(MoveQuality.BOOK, t.quickBadge(0)); assertEquals(MoveQuality.BOOK, t.quickBadge(1)); assertNull(t.quickBadge(4))
        assertEquals(MoveQuality.BOOK, t.withQuickBadge(0, MoveQuality.BOOK).nodes[0].moveQualityBadge)
        val f = GameTimeline("k7/8/8/8/8/8/6q1/7K w - - 0 1").play(Move.fromUci("h1g2"))
        assertEquals(MoveQuality.FORCED, f.quickBadge(0))
    }

    private fun frames() = javaClass.getResource("/live_game.ndjson")!!.readText().lines().mapNotNull { (LichessTv.parseEvent(it, 0) as? TvEvent.Update)?.frame }

    @Test fun moveListFromTheGameStream() {
        val all = frames()
        val line = all.drop(1).fold(TvLine(all[0].position)) { l, f -> l.history(f) }
        assertEquals(all.size - 1, line.size)
        assertEquals(listOf("1. d4 d5", "2. Nf3 Nf6", "3. c3 Bf5", "4. Qb3 Qc8", "5. Ne5 c6"), line.pairs().take(5))
        assertTrue(TvLine.same(line.last, all.last().position))
    }

    @Test fun theFeedRunsAheadOfTheHistory() {
        val all = frames(); val n = all.size
        // The feed starts at move n-6; the history arrives from move 1 while the feed goes on.
        var line = TvLine(all[0].position)
        for (i in n - 6 until n - 3) line = line.live(all[i])
        assertEquals("nothing connects yet", 0, line.size)
        for (i in 1 until n - 4) { line = line.history(all[i]); if (i == 10) line = line.live(all[n - 3]) }
        assertEquals("history and feed joined", n - 3, line.size)
        line = line.live(all[n - 2]).live(all[n - 1])
        for (i in n - 4 until n) line = line.history(all[i])
        assertEquals("the late copies add nothing", n - 1, line.size)
        assertEquals(all.drop(1).fold(TvLine(all[0].position)) { l, f -> l.history(f) }.sans, line.sans)
    }

    @Test fun aLineCanStartInTheMiddle() {
        val all = frames()
        val line = TvLine(all[3].position).live(all[4]).live(all[5])
        assertEquals(listOf("2… Nf6", "3. c3"), line.pairs())
    }

    @Test fun repeatedPositionsAreRealMoves() {
        var p = Position.start(); val fr = mutableListOf<com.mrchess.core.tv.TvFrame>()
        for (m in listOf("g1f3", "g8f6", "f3g1", "f6g8", "g1f3")) { p = p.play(Move.fromUci(m)); fr += LichessTv.frame(p.toFen(), m, null, null, 0)!! }
        assertEquals(5, fr.fold(TvLine(Position.start())) { l, f -> l.live(f) }.size)
        assertEquals(5, fr.fold(TvLine(Position.start())) { l, f -> l.history(f) }.size)
    }
}
