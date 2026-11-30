package com.mrchess.core

import com.mrchess.core.rules.Side
import com.mrchess.core.rules.Sq
import com.mrchess.core.tv.Json
import com.mrchess.core.tv.LichessTv
import com.mrchess.core.tv.TvEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Message shapes from the Lichess API documentation (https://lichess.org/api#tag/TV). */
class LiveTvTest {
    @Test fun json() {
        val v = Json.parse("""{"a":[1,-2.5,true,null,"x\"é"],"b":{}}""") as Map<*, *>
        assertEquals(listOf(1L, -2.5, true, null, "x\"é"), v["a"])
        assertEquals(emptyMap<String, Any>(), v["b"])
    }

    @Test fun channelGameList() {
        val line = """{"id":"q7ZvsdUF","rated":true,"variant":"standard","speed":"blitz","perf":"blitz","status":"started",
            "players":{"white":{"user":{"name":"Lance5500","title":"LM","id":"lance5500"},"rating":2389},"black":{"user":{"name":"TryingHard87","id":"tryinghard87"},"rating":2498}}}"""
        val g = LichessTv.parseGameLine(line)!!
        assertEquals("q7ZvsdUF", g.id)
        assertEquals("LM Lance5500 (2389) vs TryingHard87 (2498)", LichessTv.describe(g))
        assertEquals(2498, g.topRating)
    }

    @Test fun feed() {
        val featured = """{"t":"featured","d":{"id":"qVSOPtMc","orientation":"black","players":[
            {"color":"white","user":{"name":"Ennio","title":"IM","id":"ennio"},"rating":2700,"seconds":60},
            {"color":"black","user":{"name":"Bob","id":"bob"},"rating":2650,"seconds":58}],
            "fen":"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"}}"""
        val s = LichessTv.parseEvent(featured, 1000) as TvEvent.Start
        assertEquals("qVSOPtMc", s.gameId)
        assertEquals(Side.BLACK, s.orientation)
        assertEquals("IM Ennio (2700)", s.white.display)
        assertEquals(58, s.frame!!.blackClock)
        assertEquals(Side.BLACK, s.frame!!.position.sideToMove)

        val fen = """{"t":"fen","d":{"fen":"rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w","lm":"d7d5","wc":60,"bc":57}}"""
        val u = LichessTv.parseEvent(fen, 1000) as TvEvent.Update
        assertEquals(Sq.parse("d5"), u.frame.lastMove!!.to)
        assertEquals(Side.WHITE, u.frame.position.sideToMove)
        assertEquals(60, u.frame.clock(Side.WHITE, 1000))
        assertEquals(55, u.frame.clock(Side.WHITE, 6500))   // White to move: counts down
        assertEquals(57, u.frame.clock(Side.BLACK, 6500))   // Black waits: frozen
        assertEquals(0, u.frame.clock(Side.WHITE, 1_000_000))
        assertNull(LichessTv.parseEvent("""{"t":"somethingElse","d":{}}""", 0))
        assertNull(LichessTv.parseEvent("not json", 0))
        assertNull(LichessTv.parseEvent("", 0))
    }

    @Test fun gameStream() {
        val first = """{"id":"LuGQwhBb","variant":{"key":"standard"},"speed":"blitz","perf":{"key":"blitz"},"rated":true,
            "initialFen":"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1","fen":"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
            "player":"black","turns":1,"startedAtTurn":0,"source":"pool","status":{"id":20,"name":"started"},"createdAt":1660000000000,"lastMove":"e2e4",
            "players":{"white":{"user":{"name":"Alice","title":"FM","id":"alice"},"rating":2400},"black":{"user":{"name":"Bob","id":"bob"},"rating":2350}}}"""
        val s = LichessTv.parseEvent(first, 0) as TvEvent.Start
        assertEquals("FM Alice (2400)", s.white.display)
        assertEquals(Sq.parse("e4"), s.frame!!.lastMove!!.to)
        val mv = LichessTv.parseEvent("""{"fen":"rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2","lm":"e7e5","wc":180,"bc":179}""", 0)
        assertTrue(mv is TvEvent.Update)
        // King-takes-rook castling is shown on the king's real square.
        val castle = LichessTv.parseEvent("""{"fen":"r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQ1RK1 b kq - 5 4","lm":"e1h1","wc":170,"bc":175}""", 0) as TvEvent.Update
        assertEquals(Sq.parse("g1"), castle.frame.lastMove!!.to)
        val end = LichessTv.parseEvent("""{"id":"LuGQwhBb","status":{"id":31,"name":"resign"},"winner":"white","players":{}}""", 0)
        assertTrue("$end", end is TvEvent.End && end.winner == Side.WHITE && end.status == "resign")
    }

    @Test fun clocks() {
        assertEquals("0:05", LichessTv.formatClock(5))
        assertEquals("12:30", LichessTv.formatClock(750))
        assertEquals("1:02:03", LichessTv.formatClock(3723))
    }
}
