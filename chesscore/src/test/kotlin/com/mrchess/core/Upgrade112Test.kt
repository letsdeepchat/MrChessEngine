package com.mrchess.core

import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.CustomOpening
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.OpeningMoves
import com.mrchess.core.learn.PracticeJudge
import com.mrchess.core.learn.PracticeTarget
import com.mrchess.core.online.Matchmaking
import com.mrchess.core.online.MatchTicket
import com.mrchess.core.online.TimeControl
import com.mrchess.core.profile.GameCategory
import com.mrchess.core.profile.GameStat
import com.mrchess.core.profile.ModeFilter
import com.mrchess.core.profile.ProfileAnalytics
import com.mrchess.core.profile.TimeRange
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleSelector
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.puzzle.PuzzleStatus
import com.mrchess.core.puzzle.PuzzleTier
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import com.mrchess.core.social.ChallengeLink
import com.mrchess.core.social.Friend
import com.mrchess.core.social.ShareKind
import com.mrchess.core.social.ShareRecord
import com.mrchess.core.social.ShareStatus
import com.mrchess.core.social.SocialState
import com.mrchess.core.sync.Backoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 1.12: Learn journeys, puzzle records, profile analytics, social links, sync backoff, rooms. */
class Upgrade112Test {
    // ------------------------------------------------------------------ Learn

    @Test fun curriculumTasksAreLegalSolvableAndUnique() {
        val keys = Curriculum.all.flatMap { it.keys }
        assertEquals(keys.size, keys.toSet().size)
        for (track in LearnTrack.entries) assertTrue("$track has chapters", Curriculum.chapters(track).isNotEmpty())
        for (c in Curriculum.all) for (l in c.lessons) {
            assertTrue("${c.id}/${l.id} has content", l.tasks.isNotEmpty() || l.practice != null)
            for (t in l.tasks) {
                assertTrue("${c.id}/${l.id}: ${Position.validate(t.fen)}", Position.validate(t.fen).isEmpty())
                val pos = Position.fromFen(t.fen)
                assertTrue("${c.id}/${l.id}: '${t.prompt}' has a solution", pos.legalMoves().any { t.goal.accepts(pos, it) })
            }
            l.practice?.let { p ->
                assertTrue("${c.id}/${l.id} practice FEN", Position.validate(p.fen).isEmpty())
                assertEquals("${c.id}/${l.id} practice side to move", p.side, Position.fromFen(p.fen).sideToMove)
                if (p.target == PracticeTarget.DRAW) assertTrue(p.holdMoves > 0)
            }
            assertNotNull(Curriculum.lesson(c.key(l)))
        }
    }

    @Test fun openingCatalogCoversBothColours() {
        assertTrue(OpeningCatalog.forSide(Side.WHITE).size >= 10)
        assertTrue(OpeningCatalog.forSide(Side.BLACK).size >= 10)
        assertTrue(OpeningCatalog.lines.all { it.eco.matches(Regex("[A-E]\\d\\d")) })
    }

    @Test fun pastedMovesAreParsedAndValidated() {
        val ok = OpeningMoves.parse("[Event \"x\"]\n1. e4 {best} e5 2. Nf3 (2. f4) Nc6 3. Bb5 a6 *").getOrThrow()
        assertEquals(listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"), ok)
        assertEquals(listOf("d2d4", "d7d5"), OpeningMoves.parse("d2d4 d7d5").getOrThrow())
        val bad = OpeningMoves.parse("1. e4 e5 2. Nf3 Nc6 3. Nf6")
        assertTrue(bad.isFailure)
        assertTrue(bad.exceptionOrNull()!!.message!!.contains("Nf6"))
        assertEquals(listOf("e4", "e5"), OpeningMoves.toSan(listOf("e2e4", "e7e5")))
    }

    @Test fun learnProgressContinuesAndMergesWithoutLosingWork() {
        val track = LearnTrack.FUNDAMENTALS
        val first = Curriculum.chapters(track).first()
        var p = LearnProgress()
        assertEquals(first.key(first.lessons.first()), p.nextLesson(track)!!.let { (c, l) -> c.key(l) })
        p = p.complete(first.key(first.lessons.first()), 10).touch(track, first.key(first.lessons.first()), 10)
        assertEquals(first.key(first.lessons[1]), p.nextLesson(track)!!.let { (c, l) -> c.key(l) })
        val other = LearnProgress().complete(first.key(first.lessons[1]), 5)
            .saveCustom(CustomOpening("a", Side.WHITE, "London", moves = listOf("d2d4"), updatedAt = 5), 5)
        val m = LearnProgress.merge(p, other)
        assertEquals(2, m.chapterDone(first))
        assertEquals(1, m.customOpenings.size)
        // Round trip through the cloud document.
        assertEquals(m.completed, LearnProgress.fromMap(m.toMap()).completed)
        // A delete (tombstone) wins over an older edit.
        val deleted = m.deleteCustom("a", 20)
        assertTrue(LearnProgress.merge(deleted, other).customOpenings.isEmpty())
    }

    @Test fun practiceJudgeHonoursWinAndDrawTargets() {
        val lessons = Curriculum.all.flatMap { it.lessons }.mapNotNull { it.practice }
        val win = lessons.first { it.target == PracticeTarget.WIN }
        assertEquals(PracticeJudge.Verdict.PLAYING, PracticeJudge.judge(win, GameTimeline(win.fen)))
        val draw = lessons.firstOrNull { it.target == PracticeTarget.DRAW } ?: return
        assertEquals(PracticeJudge.Verdict.PLAYING, PracticeJudge.judge(draw, GameTimeline(draw.fen)))
    }

    // ------------------------------------------------------------------ Puzzles

    @Test fun solvedPuzzlesNeverRepeatAndTiersReportCompletion() {
        val tier = PuzzleTier.entries.first { PuzzleSet.inTier(it).isNotEmpty() }
        val inTier = PuzzleSet.inTier(tier)
        var h = PuzzleHistory()
        inTier.forEachIndexed { i, p -> h = h.record(p, solvedCleanly = i != 0, now = 100L + i, timeTakenMs = 1_000) }
        assertEquals(PuzzleStatus.FAILED, h.status(inTier[0].id))
        assertEquals(PuzzleStatus.SOLVED, h.status(inTier[1].id))
        // Only the failed one is offered again, then the tier is complete.
        repeat(20) { assertEquals(inTier[0].id, PuzzleSelector.pick(PuzzleSet.all, h, random = Random(it), tier = tier)?.id ?: inTier[0].id) }
        h = h.record(inTier[0], solvedCleanly = true, now = 10_000)
        assertNull(PuzzleSelector.pick(PuzzleSet.all, h, tier = tier))
        // Reset brings the tier back.
        val reset = h.resetTier(tier, PuzzleSet.all, 20_000)
        assertNotNull(PuzzleSelector.pick(PuzzleSet.all, reset, tier = tier))
    }

    @Test fun puzzleMergeKeepsSolvedUnlessReset() {
        val (a, b) = PuzzleSet.all.take(2)
        val phone1 = PuzzleHistory().record(a, true, now = 100)
        val phone2 = PuzzleHistory().record(a, false, now = 50).record(b, false, now = 60)
        val m = PuzzleHistory.merge(phone1, phone2, PuzzleSet.all)
        assertEquals(PuzzleStatus.SOLVED, m.status(a.id))
        assertEquals(PuzzleStatus.FAILED, m.status(b.id))
        assertEquals(m.records.keys, PuzzleHistory.fromMap(m.toMap())!!.records.keys)
        // An explicit reset after the solve wins on the other phone.
        val tier = PuzzleTier.entries.first { a in it }
        val wiped = phone1.resetTier(tier, PuzzleSet.all, 1_000)
        assertEquals(PuzzleStatus.UNSEEN, PuzzleHistory.merge(wiped, phone1, PuzzleSet.all).status(a.id))
    }

    // ------------------------------------------------------------------ Profile

    @Test fun profileReportCountsResultsClassesAndFilters() {
        val day = TimeRange.DAY_MS
        val now = 100 * day
        fun g(id: String, daysAgo: Int, cat: GameCategory, result: String, q: List<MoveQuality?>) = GameStat(
            id, now - daysAgo * day, cat, Side.WHITE, result, "Engine 1500", opponentRating = 1500,
            whiteAccuracy = 80.0, qualities = q, whiteGuesses = 4, whiteCorrect = 3, whiteBonus = 6,
        )
        val games = listOf(
            g("a", 1, GameCategory.BOT, "1-0", listOf(MoveQuality.BRILLIANT, MoveQuality.BLUNDER, MoveQuality.BEST)),
            g("b", 2, GameCategory.BLITZ, "0-1", listOf(MoveQuality.BLUNDER)),
            g("c", 40, GameCategory.BOT, "1/2-1/2", listOf(MoveQuality.GOOD)),
            g("d", 3, GameCategory.ANALYSIS, "*", emptyList()),
        )
        val r = ProfileAnalytics.report(games, TimeRange.D30, ModeFilter.ALL, now)
        assertEquals(listOf("a", "b"), r.games.map { it.id })
        assertEquals(1, r.wins); assertEquals(1, r.losses); assertEquals(0, r.draws)
        assertEquals(1, r.classCounts[MoveQuality.BRILLIANT])
        assertEquals("a", r.classMoves[MoveQuality.BRILLIANT]!!.single().gameId)
        // Black's (the bot's) BLUNDER at ply 1 is not the player's.
        assertEquals(1, r.classCounts[MoveQuality.BLUNDER])
        assertEquals(80.0, r.averageWhiteAccuracy!!, 0.01)
        assertEquals(75.0, r.predictionAccuracy!!, 0.01)
        assertNotNull(r.averageMovePoints)
        assertNull(r.averageBlackAccuracy)
        assertEquals(1, ProfileAnalytics.report(games, TimeRange.ALL, ModeFilter.BLITZ, now).games.size)
        assertEquals(3, ProfileAnalytics.report(games, TimeRange.ALL, ModeFilter.ALL, now).games.size)
        assertEquals(5, r.skills.size)
    }

    // ------------------------------------------------------------------ Social & online

    @Test fun challengeLinksRoundTrip() {
        val c = ChallengeLink.Challenge(ChallengeLink.newCode(Random(1)), "deep_c", TimeControl.RAPID_10, "white", rated = false)
        assertEquals(c, ChallengeLink.parse(ChallengeLink.build(c)))
        assertEquals("black", ChallengeLink.acceptorColor("white"))
        assertNull(ChallengeLink.acceptorColor("random"))
        assertNull(ChallengeLink.parse("mrchess://challenge?code=O0"))
        assertEquals("ABCDEF", ChallengeLink.normalizeCode(" abc-def "))
        assertTrue(ChallengeLink.challengeMessage(c).contains(ChallengeLink.DOWNLOAD_URL))
    }

    @Test fun socialStateMergesFriendsAndHistory() {
        val a = SocialState(referralCode = "R1").addFriend(Friend("Bob", "u1"), 10)
            .log(ShareRecord("x", ShareKind.CHALLENGE, true, "Bob", code = "ABCDEF", createdAt = 10), 10)
        val b = SocialState().addFriend(Friend("alice"), 5).log(ShareRecord("x", ShareKind.CHALLENGE, true, "Bob", code = "ABCDEF", createdAt = 10), 10)
            .setStatus("x", ShareStatus.COMPLETED, 20)
        val m = SocialState.merge(a, b)
        assertEquals(setOf("bob", "alice"), m.friends.keys)
        assertEquals(ShareStatus.COMPLETED, m.history["x"]!!.status)
        assertEquals("R1", m.referralCode)
        assertEquals(m.friends.keys, SocialState.fromMap(m.toMap()).friends.keys)
        assertEquals(ShareStatus.EXPIRED, a.history["x"]!!.effectiveStatus(10 + SocialState.EXPIRY_MS + 1))
    }

    @Test fun backoffGrowsWithJitterAndSkipsPermanentErrors() {
        val r = Random(7)
        val delays = (0..12).map { Backoff.delayMs(it, r) }
        assertTrue(delays.all { it in 1_000..300_000 })
        assertTrue(delays[4] > delays[0])
        assertFalse(Backoff.isRetryable(IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")))
        assertTrue(Backoff.isRetryable(java.io.IOException("UNAVAILABLE")))
    }

    @Test fun roomTicketsPairOnlyWithTheSameCode() {
        fun t(uid: String, room: String?, tc: String = "3+0", rating: Int = 1000) =
            MatchTicket(uid, uid, rating, tc, rating - 100, rating + 100, heartbeatMs = 0, room = room)
        assertTrue(Matchmaking.compatible(t("a", "ABCDEF"), t("b", "ABCDEF", tc = "10+0", rating = 2400), 0))
        assertFalse(Matchmaking.compatible(t("a", "ABCDEF"), t("b", "ZZZZZZ"), 0))
        assertFalse(Matchmaking.compatible(t("a", null), t("b", "ABCDEF"), 0))
        assertTrue(Matchmaking.compatible(t("a", null), t("b", null), 0))
        val host = t("h", "ABCDEF").copy(color = "white")
        assertFalse(Matchmaking.claimerIsWhite(t("c", "ABCDEF"), host, coin = true))
    }
}
