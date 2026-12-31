package com.mrchess.core

import com.mrchess.core.importer.ChessComGames
import com.mrchess.core.importer.ImportRange
import com.mrchess.core.importer.LichessGames
import com.mrchess.core.importer.Outcome
import com.mrchess.core.importer.Usernames
import com.mrchess.core.importer.playable
import com.mrchess.core.online.MatchTicket
import com.mrchess.core.online.Matchmaking
import com.mrchess.core.online.RatingFilter
import com.mrchess.core.premium.DailyReviews
import com.mrchess.core.premium.InterstitialPolicy
import com.mrchess.core.premium.Tier
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.18: plans and daily reviews, two-tier matchmaking, Chess.com and Lichess import. */
class Upgrade118Test {
    @Test fun tierLimitsAreTheOnesInTheBrief() {
        assertEquals(listOf(3, 5, 10, 15, 20, null), Tier.entries.map { it.dailyReviews })
        assertEquals(listOf(0, 49, 99, 199, 399, 999), Tier.entries.map { it.previewInr })
        assertFalse(Tier.FREE.adFree)
        assertTrue(Tier.PLANS.all { it.adFree && it.productId != null })
        assertEquals(Tier.LIFETIME, Tier.best(listOf("mrchess_monthly", "mrchess_lifetime")))
        assertEquals(Tier.FREE, Tier.best(listOf("something_else")))
    }

    @Test fun aGameCountsOnceADayAndTheCountResetsAtMidnight() {
        var d = DailyReviews()
        for (g in listOf("a", "a", "b", "c", "a")) d = d.use(g, 3, "2026-12-30")!!
        assertEquals(0, d.left(3, "2026-12-30"))
        assertNull(d.use("d", 3, "2026-12-30"))
        assertTrue("a game already reviewed today stays open", d.allows("b", 3, "2026-12-30"))
        assertEquals("an upgrade adds to the same day", 2, d.left(5, "2026-12-30"))
        assertNull("unlimited", d.left(null, "2026-12-30"))
        assertEquals(3, d.left(3, "2026-12-31"))
        assertEquals(setOf("d"), d.use("d", 3, "2026-12-31")!!.games)
    }

    @Test fun fullScreenAdsWaitForGamesAndTime() {
        val min = 60_000L
        var p = InterstitialPolicy(startedAt = 0)
        assertFalse(p.gameFinished().gameFinished().mayShow(1 * min)) // soon after launch
        p = p.gameFinished()
        assertFalse(p.mayShow(10 * min)) // one game only
        p = p.gameFinished()
        assertTrue(p.mayShow(10 * min))
        p = p.shown(10 * min).gameFinished().gameFinished()
        assertFalse(p.mayShow(12 * min))
        assertTrue(p.mayShow(14 * min))
    }

    private fun ticket(uid: String, rating: Int, tc: String = "3+0", waited: Long = 0, now: Long = 100_000, declined: List<String> = emptyList(), f: RatingFilter = RatingFilter.PM_100): MatchTicket {
        val w = Matchmaking.window(rating, f, waited)
        return MatchTicket(uid, uid, rating, tc, w.first, w.last, heartbeatMs = now, openToAny = waited >= Matchmaking.FALLBACK_AFTER_MS, declined = declined)
    }

    @Test fun ratingWindowWidensButTheCategoryNeverDoes() {
        val now = 100_000L
        assertEquals(900..1100, Matchmaking.window(1000, RatingFilter.PM_100, 0))
        assertEquals(750..1250, Matchmaking.window(1000, RatingFilter.PM_100, 12_000))
        assertEquals(500..1500, Matchmaking.window(1000, RatingFilter.PM_100, 600_000))
        val me = ticket("me", 1000)
        assertFalse(Matchmaking.compatible(me, ticket("x", 1200), now))
        assertTrue(Matchmaking.compatible(ticket("me", 1000, waited = 12_000), ticket("x", 1200, waited = 12_000), now))
        // 3+2 is Blitz like 3+0; 1+0 is Bullet however long both wait.
        assertTrue(Matchmaking.compatible(me, ticket("x", 1000, "3+2"), now))
        assertFalse(Matchmaking.compatible(ticket("me", 1000, waited = 90_000), ticket("x", 1000, "1+0", waited = 90_000), now))
        val best = Matchmaking.bestOpponent(me, listOf(ticket("far", 1080), ticket("near", 1010), ticket("other", 1000, "3+2")), now)
        assertEquals("near", best?.uid)
    }

    @Test fun fallbackNeedsBothToHaveWaitedAndNoRefusal() {
        val now = 100_000L
        val me = ticket("me", 1000, waited = 12_000)
        assertNull(Matchmaking.bestFallback(me, listOf(ticket("new", 1900, "10+0", waited = 4_000)), now))
        val x = ticket("x", 1900, "10+0", waited = 12_000)
        assertEquals("x", Matchmaking.bestFallback(me, listOf(x), now)?.uid)
        assertNull(Matchmaking.bestFallback(me.copy(declined = listOf("x")), listOf(x), now))
        assertNull(Matchmaking.bestFallback(me, listOf(x.copy(declined = listOf("me"))), now))
        assertNull(Matchmaking.bestFallback(me, listOf(x.copy(room = "ABCDEF")), now))
        assertNull(Matchmaking.bestFallback(me, listOf(x.copy(status = MatchTicket.STATUS_PROPOSED)), now))
        assertNull("left the queue", Matchmaking.bestFallback(me, listOf(x), now + Matchmaking.STALE_MS + 1))
    }

    @Test fun usernamesCannotReachOtherUrls() {
        assertEquals("Hikaru", Usernames.clean("  @Hikaru "))
        for (bad in listOf("", "a", "../admin", "a/b", "a?x=1", "a b", "é", "x".repeat(40))) assertNull(bad, Usernames.clean(bad))
        assertEquals("https://api.chess.com/pub/player/hikaru/games/2026/11", ChessComGames.monthUrl("Hikaru", "2026-11"))
        assertEquals(listOf("2027-01", "2026-12"), ImportRange.months(2027, 1, 2).map { it.month })
        assertEquals("Nov 2026", ImportRange(null, "2026-11").label)
    }

    private val chessComPgn = "[Event \\\"Live Chess\\\"]\\n[White \\\"Me\\\"]\\n[Black \\\"Other\\\"]\\n[Result \\\"0-1\\\"]\\n[ECO \\\"C50\\\"]\\n" +
        "[ECOUrl \\\"https://www.chess.com/openings/Italian-Game-Two-Knights-Defense-4.Ng5\\\"]\\n\\n" +
        "1. e4 {[%clk 0:02:59]} 1... e5 {[%clk 0:02:58.1]} 2. Nf3 {[%clk 0:02:57]} 0-1\\n"

    @Test fun chessComArchivesAndGames() {
        val archives = """{"archives":["https://api.chess.com/pub/player/me/games/2026/09","https://api.chess.com/pub/player/me/games/2026/12","https://evil.example/x"]}"""
        assertEquals(listOf("2026-12", "2026-09"), ChessComGames.months(archives))
        assertEquals(emptyList<String>(), ChessComGames.months("""{"archives":[]}"""))
        fun g(id: Int, end: Long, rules: String = "chess", w: String = "resigned", b: String = "win") =
            """{"url":"https://www.chess.com/game/live/$id","pgn":"$chessComPgn","time_control":"180","end_time":$end,"rated":true,"time_class":"blitz","rules":"$rules",
               "white":{"rating":1200,"result":"$w","username":"Me"},"black":{"rating":1250,"result":"$b","username":"Other"}}"""
        val games = ChessComGames.games("""{"games":[${g(1, 100)},${g(2, 200, w = "agreed", b = "agreed")},${g(3, 300, rules = "chess960")},{"broken":1}]}""", "me")
        assertEquals(listOf("chesscom:live-2", "chesscom:live-1"), games.map { it.id })
        assertEquals(listOf(Outcome.DRAW, Outcome.LOSS), games.map { it.outcome })
        val first = games.last()
        assertEquals(Side.WHITE, first.userSide)
        assertEquals("Italian Game Two Knights Defense", first.opening)
        assertEquals("C50", first.eco)
        assertEquals(100_000L, first.endedAt)
        assertTrue(first.playable())
        assertFalse(first.copy(pgn = "1. e5 Ke4").playable())
    }

    @Test fun lichessLines() {
        fun line(variant: String = "standard", status: String = "mate", winner: String = ",\"winner\":\"black\"") =
            """{"id":"abcd1234","rated":true,"variant":"$variant","speed":"ultraBullet","createdAt":1,"lastMoveAt":5000,"status":"$status",
               "players":{"white":{"user":{"name":"Other","id":"other"},"rating":1500},"black":{"user":{"name":"Me","id":"me"},"rating":1510}}$winner,
               "opening":{"eco":"C20","name":"King's Pawn Game","ply":2},"clock":{"initial":15,"increment":0,"totalTime":15},"pgn":"1. e4 e5 0-1"}"""
        val g = LichessGames.game(line(), "ME")!!
        assertEquals("lichess:abcd1234", g.id)
        assertEquals(Outcome.WIN, g.outcome)
        assertEquals("bullet", g.timeClass)
        assertEquals("King's Pawn Game", g.opening)
        assertEquals(Outcome.DRAW, LichessGames.game(line(status = "stalemate", winner = ""), "me")!!.outcome)
        assertNull(LichessGames.game(line(variant = "crazyhouse"), "me"))
        assertNull(LichessGames.game(line(status = "aborted", winner = ""), "me"))
        assertNull(LichessGames.game("{oops", "me"))
        assertTrue(LichessGames.url("Me", 25).contains("max=25"))
    }

    @Test fun chessComOpeningNamesStopAtTheMoves() {
        assertEquals("Alapin Sicilian Defense", ChessComGames.openingName("https://www.chess.com/openings/Alapin-Sicilian-Defense...6.cxd4-b6"))
        assertEquals("Indian Game", ChessComGames.openingName("https://www.chess.com/openings/Indian-Game-2.Bf4-d6-3.Nc3"))
    }
}
