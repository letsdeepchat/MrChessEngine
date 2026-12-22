package com.mrchess.core

import com.mrchess.core.engine.BotEngine
import com.mrchess.core.engine.BotMove
import com.mrchess.core.engine.BotMoveController
import com.mrchess.core.engine.BotMoveSource
import com.mrchess.core.engine.BotOpenings
import com.mrchess.core.engine.BotPacing
import com.mrchess.core.engine.BotRequest
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Whatever the engine does, a submitted request always ends in exactly one legal move. The engine
 * layer reports its own timeouts (`withTimeout` in UciEngine) and a closed process as
 * CancellationException, which used to end the bot's request as if it had been cancelled: no
 * move, no fallback, and the board waiting for the bot forever.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BotNeverStallsTest {
    private val strength = EngineStrength.fromElo(1500)
    private val start = Position.start()
    private val pacing = BotPacing()

    private open class Engine : BotEngine {
        override suspend fun init() = Unit
        override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? {
            delay(100); return position.legalMoves().first()
        }
    }

    private fun TestScope.bot(engine: BotEngine, book: (Position, Int) -> Move? = { _, _ -> null }) =
        BotMoveController(backgroundScope, engine, pacing, book, now = { testScheduler.currentTime }, random = Random(7))

    /** Submits White's first move and returns everything delivered within [ms]. */
    private fun TestScope.firstMove(bot: BotMoveController, ms: Long): List<BotMove> {
        val got = mutableListOf<BotMove>()
        bot.submit(BotRequest(1, start, 0, strength)) { got += it }
        advanceTimeBy(ms); runCurrent()
        return got
    }

    private fun assertPlayed(got: List<BotMove>, source: BotMoveSource, bot: BotMoveController) {
        assertEquals(1, got.size)
        assertEquals(source, got.single().source)
        assertTrue(got.single().move in start.legalMoves())
        assertFalse(bot.busy)
    }

    @Test fun engineStartUpTimeoutStillGivesAMove() = runTest {
        val bot = bot(object : Engine() { override suspend fun init() { withTimeout(2_000) { delay(60_000) } } })
        assertPlayed(firstMove(bot, 5_000), BotMoveSource.FALLBACK, bot)
    }

    @Test fun engineSearchTimeoutStillGivesAMove() = runTest {
        val bot = bot(object : Engine() {
            override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? =
                withTimeout(500) { delay(60_000); null }
        })
        assertPlayed(firstMove(bot, 5_000), BotMoveSource.FALLBACK, bot)
    }

    @Test fun engineProcessClosedDuringTheSearchStillGivesAMove() = runTest {
        val bot = bot(object : Engine() {
            override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? =
                throw CancellationException("engine channel closed")
        })
        assertPlayed(firstMove(bot, 5_000), BotMoveSource.FALLBACK, bot)
    }

    /** A hung process holds the search in a non-cancellable clean-up; the hard timeout must not wait for it. */
    @Test fun searchThatIgnoresCancellationIsStillBounded() = runTest {
        val bot = bot(object : Engine() {
            override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? =
                withContext(NonCancellable) { delay(120_000); null }
        })
        assertPlayed(firstMove(bot, pacing.hardTimeoutMs(strength) + 1_000), BotMoveSource.FALLBACK, bot)
    }

    @Test fun throwingBookFallsThroughToTheEngine() = runTest {
        val bot = bot(Engine(), book = { _, _ -> error("book unavailable") })
        assertPlayed(firstMove(bot, 5_000), BotMoveSource.ENGINE, bot)
    }

    /** New games, rematches, side switches and difficulty changes in a row: one move each, never two. */
    @Test fun twentyGamesInARowEachGetExactlyOneFirstMove() = runTest {
        val afterE4 = start.play(Move.fromUci("e2e4"))
        val bot = bot(Engine(), book = { p, ply -> BotOpenings.pick(p, ply, Random(3)) })
        val got = mutableListOf<BotMove>()
        for (game in 1L..20L) {
            val white = game % 4 != 0L // the bot is White in three games out of four
            bot.cancel()
            bot.submit(BotRequest(game, if (white) start else afterE4, if (white) 0 else 1, EngineStrength.fromElo(800 + 100 * game.toInt()))) { got += it }
            advanceTimeBy(3_000); runCurrent()
            assertEquals("game $game", game.toInt(), got.size)
            assertNotNull(got.last().move.takeIf { it in (if (white) start else afterE4).legalMoves() })
        }
        assertEquals((1L..20L).toList(), got.map { it.sessionId })
    }
}
