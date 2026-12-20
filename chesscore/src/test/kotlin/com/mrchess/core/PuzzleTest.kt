package com.mrchess.core

import com.mrchess.core.puzzle.Puzzle
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleTier
import com.mrchess.core.puzzle.PuzzleRating
import com.mrchess.core.puzzle.PuzzleSelector
import com.mrchess.core.puzzle.PuzzleSession
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.rules.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzleTest {
    @Test fun everyBundledPuzzleIsPlayable() {
        val all = PuzzleSet.all
        assertTrue("expected at least the GM set, got ${all.size}", all.size > 400)
        assertTrue("2500+ GM set is bundled", all.count { it.rating >= 2500 } > 400)
        for (p in all) {
            var s = PuzzleSession(p).opponentMove()
            while (!s.finished) {
                val (n, outcome) = s.userMove(s.expected!!)
                assertTrue("${p.id}: $outcome at ply ${s.ply}", outcome == PuzzleSession.Outcome.CORRECT || outcome == PuzzleSession.Outcome.SOLVED)
                s = if (n.finished) n else n.opponentMove()
            }
            assertEquals(PuzzleSession.State.SOLVED, s.state)
        }
    }

    @Test fun wrongMoveFails() {
        val p = PuzzleSet.all.first()
        val s = PuzzleSession(p).opponentMove()
        val wrong = s.position.legalMoves().first { it.uci != s.expected!!.uci && !s.position.play(it).isCheckmate }
        val (n, o) = s.userMove(wrong)
        assertEquals(PuzzleSession.Outcome.WRONG, o)
        assertEquals(PuzzleSession.State.FAILED, n.state)
        assertEquals(PuzzleSession.Outcome.IGNORED, n.userMove(Move.fromUci("a1a2")).second)
    }

    @Test fun ratingMoves() {
        val up = PuzzleRating.update(1500.0, 2600, solved = true, played = 0)
        val down = PuzzleRating.update(1500.0, 2600, solved = false, played = 0)
        assertTrue(up > 1531 && up < 1532.1)   // solving a much harder puzzle: almost the full K = 32
        assertTrue(down > 1499 && down < 1500) // missing it costs almost nothing
        assertEquals(16.0, PuzzleRating.k(PuzzleRating.PROVISIONAL), 0.0)
        assertTrue(PuzzleSet.next(PuzzleHistory(elo = 2700))!!.rating in 2400..3000)
    }

    @Test fun selectionIsRandomInWindowAndNeverRepeatsSolved() {
        val all = PuzzleSet.all
        val h = PuzzleHistory(elo = 2650)
        val picks = (0 until 200).map { PuzzleSet.next(h, random = Random(it))!! }
        assertTrue(picks.all { it.rating in 2500..2800 })
        assertTrue("picks should vary", picks.map { it.id }.toSet().size > 20)
        assertTrue("never file order", picks.first().id != all.first().id || picks[1].id != all[1].id)
        val solved = all.filter { kotlin.math.abs(it.rating - 2650) <= 300 }.drop(5).map { it.id }.toSet()
        val h2 = h.copy(solved = solved)
        repeat(100) { assertTrue(PuzzleSet.next(h2, random = Random(it))!!.id !in solved) }
    }

    @Test fun lowRatedPlayerStillGetsTheClosestPuzzles() {
        // With only the 2500+ set, a new 1500 player gets the easiest ones, at random.
        val gm = PuzzleSet.all.filter { it.rating >= 2500 }
        val picks = (0 until 50).map { PuzzleSelector.pick(gm, PuzzleHistory(), random = Random(it))!! }
        val easiest = gm.sortedBy { it.rating }.take(PuzzleSelector.NEAREST).maxOf { it.rating }
        assertTrue(picks.all { it.rating <= easiest })
        assertTrue(picks.map { it.id }.toSet().size > 5)
    }

    @Test fun missedPuzzleReturnsOnlyAfterFiveOthers() {
        val p = PuzzleSet.all.first()
        var h = PuzzleHistory(elo = p.rating).record(p, solvedCleanly = false)
        assertEquals(p.rating - h.elo in 0..32, true)
        assertTrue(p.id !in PuzzleSelector.eligible(PuzzleSet.all, h, null).map { it.id })
        repeat(4) { i -> h = h.record(PuzzleSet.all[100 + i], solvedCleanly = true) }
        assertTrue(p.id !in PuzzleSelector.eligible(PuzzleSet.all, h, null).map { it.id })
        h = h.record(PuzzleSet.all[200], solvedCleanly = false)
        assertTrue(p.id in PuzzleSelector.eligible(PuzzleSet.all, h, null).map { it.id })
        h = h.record(p, solvedCleanly = true)
        assertTrue(p.id in h.solved && p.id !in h.failed)
        assertEquals(7, h.attempts)
    }

    /** A synthetic spread of ratings 400..2990 (real, playable lines; only ids and ratings differ). */
    private val spread: List<Puzzle> by lazy {
        val base = PuzzleSet.all.filter { it.rating >= 2500 }
        (400 until 3000 step 10).flatMapIndexed { i, r -> (0 until 3).map { k -> base[(i * 3 + k) % base.size].copy(id = "s$r-$k", rating = r) } }
    }

    @Test fun tiersCoverEveryRatingOnce() {
        for (r in listOf(0, 400, 999, 1000, 1399, 1400, 1999, 2000, 2399, 2400, 3300)) {
            assertEquals(1, PuzzleTier.entries.count { r in it.range })
        }
        assertEquals(PuzzleTier.BEGINNER, PuzzleTier.of(999))
        assertEquals(PuzzleTier.GRANDMASTER, PuzzleTier.of(2400))
        assertEquals("< 1000", PuzzleTier.BEGINNER.ratingLabel)
        assertEquals("1000–1400", PuzzleTier.INTERMEDIATE.ratingLabel)
        assertEquals("2400+", PuzzleTier.GRANDMASTER.ratingLabel)
        PuzzleTier.entries.forEach { assertEquals(it, PuzzleTier.byId(it.id)) }
    }

    @Test fun tierPicksStayInTierNearRatingAndAreRandom() {
        val h = PuzzleHistory(elo = 1500)
        for (tier in PuzzleTier.entries) {
            val picks = (0 until 100).map { PuzzleSelector.pick(spread, h, random = Random(it), tier = tier)!! }
            assertTrue("$tier", picks.all { it in tier })
            assertTrue("$tier should vary", picks.map { it.id }.toSet().size > 10)
            val target = 1500.coerceIn(tier.range.first, minOf(tier.range.last, 3400))
            assertTrue("$tier near $target", picks.all { kotlin.math.abs(it.rating - target) <= PuzzleSelector.WIDE_WINDOW })
        }
        // In the player's own tier the window centres on their Elo.
        val own = (0 until 100).map { PuzzleSelector.pick(spread, h, random = Random(it), tier = PuzzleTier.EXPERT)!! }
        assertTrue(own.all { it.rating in 1350..1650 })
    }

    @Test fun tierNeverRepeatsSolvedAndReportsWhenExhausted() {
        val tier = PuzzleTier.BEGINNER
        val inTier = spread.filter { it in tier }
        val solved = inTier.drop(3).map { it.id }.toSet()
        val h = PuzzleHistory(elo = 800, solved = solved)
        repeat(50) { assertTrue(PuzzleSelector.pick(spread, h, random = Random(it), tier = tier)!!.id !in solved) }
        val all = PuzzleHistory(elo = 800, solved = inTier.map { it.id }.toSet())
        // 1.12: solved puzzles never come back; an exhausted tier returns null (tier-complete card).
        assertEquals(null, PuzzleSelector.pick(spread, all, tier = tier))
        assertEquals(null, PuzzleSelector.pick(spread.filter { it !in tier }, h, tier = tier))
    }

    @Test fun bundledTiersArePopulatedWhenTheTierSetIsPresent() {
        val all = PuzzleSet.all
        if (all.none { it.rating < 2400 }) return // puzzles_tiers.csv not generated in this checkout
        for (tier in PuzzleTier.entries) assertTrue("$tier: ${PuzzleSet.inTier(tier).size}", PuzzleSet.inTier(tier).size >= 100)
        assertEquals(all.size, all.map { it.id }.toSet().size)
    }
}
