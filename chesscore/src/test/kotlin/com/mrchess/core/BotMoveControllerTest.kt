package com.mrchess.core

import com.mrchess.core.engine.BotEngine
import com.mrchess.core.engine.BotFallback
import com.mrchess.core.engine.BotMove
import com.mrchess.core.engine.BotMoveController
import com.mrchess.core.engine.BotMoveSource
import com.mrchess.core.engine.BotOpenings
import com.mrchess.core.engine.BotPacing
import com.mrchess.core.engine.BotRequest
import com.mrchess.core.engine.EngineState
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The bot's first move: cold start, a reply within 100 ms of the start, rapid restarts and slow
 * or hung engines. Runs on virtual time, so the timings are exact and the tests are instant.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BotMoveControllerTest {
    private val strength = EngineStrength.fromElo(1500)
    private val start = Position.start()
    private val afterE4 = start.play(Move.fromUci("e2e4"))

    /** Fake engine: [initMs] start-up, [searchMs] per search; counts calls. */
    private class FakeEngine(
        val initMs: Long = 300,
        val searchMs: Long = 200,
        val hangInit: Boolean = false,
        val hangSearch: Boolean = false,
        val failSearch: Boolean = false,
        /** Start-up that ignores cancellation, like the app's real Stockfish start (NonCancellable). */
        val uncancellableInitMs: Long = 0,
        /** The first N start-ups throw. */
        val failInits: Int = 0,
        /** The first N searches throw. */
        val failSearches: Int = 0,
    ) : BotEngine {
        var inits = 0
        var searches = 0
        var cancelledSearches = 0
        override suspend fun init() {
            inits++
            if (inits <= failInits) error("binary missing")
            if (uncancellableInitMs > 0) withContext(NonCancellable) { delay(uncancellableInitMs) }
            if (hangInit) awaitCancellation()
            delay(initMs)
        }
        override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? {
            searches++
            try {
                if (hangSearch) awaitCancellation()
                delay(searchMs)
            } catch (e: kotlinx.coroutines.CancellationException) {
                cancelledSearches++; throw e
            }
            if (failSearch || searches <= failSearches) error("engine crashed")
            return position.legalMoves().first()
        }
    }

    /** Runs everything due in the next 20 virtual seconds (background work included). */
    private fun TestScope.settle() { advanceTimeBy(20_000); runCurrent() }

    private fun TestScope.controller(engine: BotEngine, book: (Position, Int) -> Move? = { _, _ -> null }) =
        BotMoveController(backgroundScope, engine, BotPacing(), book, now = { testScheduler.currentTime }, random = Random(7))

    // (a) Bot plays White move 1 on a cold start.
    @Test fun botPlaysWhiteMoveOneOnColdStart() = runTest {
        val engine = FakeEngine()
        val bot = controller(engine, book = { p, ply -> BotOpenings.pick(p, ply, Random(1)) })
        assertEquals(EngineState.IDLE, bot.state.value)
        val got = CompletableDeferred<BotMove>()
        var at = -1L
        bot.submit(BotRequest(1, start, 0, strength)) { at = testScheduler.currentTime; got.complete(it) }
        assertEquals(EngineState.INITIALIZING, bot.state.value)
        settle()
        val m = got.await()
        assertEquals(BotMoveSource.BOOK, m.source)
        assertTrue(m.move in start.legalMoves())
        assertEquals(1, engine.inits)
        assertEquals(EngineState.READY, bot.state.value)
        // Book move + opening beat only: brisk, well under a second after the engine is ready.
        assertTrue("took $at ms", at in 300..(300 + 600))
    }

    @Test fun coldStartWithoutBookUsesTheEngine() = runTest {
        val engine = FakeEngine()
        val bot = controller(engine)
        var got: BotMove? = null
        bot.submit(BotRequest(1, start, 0, strength)) { got = it }
        settle()
        assertEquals(BotMoveSource.ENGINE, got!!.source)
        assertEquals(1, engine.searches)
    }

    // (b) The user plays 1.e4 within 100 ms of the start: the bot answers once, as soon as the engine is ready.
    @Test fun userMovesWithin100msBotRepliesAsBlack() = runTest {
        val engine = FakeEngine(initMs = 800)
        val bot = controller(engine)
        bot.prewarm()
        advanceTimeBy(100)
        assertEquals(EngineState.INITIALIZING, bot.state.value)
        val replies = mutableListOf<BotMove>()
        bot.submit(BotRequest(1, afterE4, 1, strength)) { replies += it }
        // A lifecycle re-trigger while still initialising coalesces into the same single request.
        bot.submit(BotRequest(1, afterE4, 1, strength)) { replies += it }
        settle()
        assertEquals(1, replies.size)
        assertEquals(1, engine.inits)
        assertEquals(1, engine.searches)
        assertTrue(replies.single().move in afterE4.legalMoves())
        assertEquals(EngineState.READY, bot.state.value)
    }

    // (c) Rapid exit / re-enter / restart during move 1: only the newest request is ever delivered.
    @Test fun rapidRestartsNeverDeliverStaleMovesOrLeaveTheBotStuck() = runTest {
        val engine = FakeEngine(initMs = 200, searchMs = 400)
        val bot = controller(engine)
        val delivered = mutableListOf<Long>()
        bot.submit(BotRequest(1, start, 0, strength)) { delivered += it.sessionId }
        advanceTimeBy(50)
        bot.cancel() // left the screen
        bot.submit(BotRequest(2, start, 0, strength)) { delivered += it.sessionId } // came back
        advanceTimeBy(300) // engine ready, session 2 searching
        assertEquals(EngineState.THINKING, bot.state.value)
        bot.cancel() // restart
        bot.submit(BotRequest(3, afterE4, 1, strength)) { delivered += it.sessionId } // flipped sides
        settle()
        assertEquals(listOf(3L), delivered)
        assertTrue(engine.cancelledSearches >= 1)
        assertEquals(EngineState.READY, bot.state.value)
        assertTrue(!bot.busy)
        bot.cancel()
        settle()
        assertEquals(listOf(3L), delivered)
    }

    // (d) Slow / hung start-up: the queued move still comes, from the fallback.
    @Test fun hungInitFallsBackToALegalMove() = runTest {
        val bot = controller(FakeEngine(hangInit = true))
        var got: BotMove? = null
        var at = -1L
        bot.submit(BotRequest(1, afterE4, 1, strength)) { at = testScheduler.currentTime; got = it }
        settle()
        assertEquals(EngineState.ERROR, bot.state.value)
        assertEquals(BotMoveSource.FALLBACK, got!!.source)
        assertTrue(got!!.move in afterE4.legalMoves())
        assertTrue("took $at", at in 0..(BotPacing().initTimeoutMs + 1_000))
    }

    @Test fun hungSearchIsBoundedByTheHardTimeout() = runTest {
        val engine = FakeEngine(hangSearch = true)
        val bot = controller(engine)
        var got: BotMove? = null
        val midgame = Position.fromFen("r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4")
        var at = -1L
        bot.submit(BotRequest(1, midgame, 20, strength)) { at = testScheduler.currentTime; got = it }
        settle()
        assertNotNull(got)
        assertEquals(BotMoveSource.FALLBACK, got!!.source)
        assertTrue(got!!.move in midgame.legalMoves())
        val hard = BotPacing().hardTimeoutMs(strength)
        assertTrue(hard in 4_000..8_000)
        assertTrue("took $at", at in hard..(300 + hard + 500))
        assertEquals(1, engine.cancelledSearches)
        assertEquals(EngineState.READY, bot.state.value)
    }

    @Test fun engineErrorFallsBack() = runTest {
        val bot = controller(FakeEngine(failSearch = true))
        var got: BotMove? = null
        bot.submit(BotRequest(1, afterE4, 1, strength)) { got = it }
        settle()
        assertEquals(BotMoveSource.FALLBACK, got!!.source)
    }

    @Test fun noMoveIsDeliveredInAFinishedGame() = runTest {
        val mated = Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
        val bot = controller(FakeEngine())
        var got: BotMove? = null
        bot.submit(BotRequest(1, mated, 4, strength)) { got = it }
        settle()
        assertNull(got)
        assertTrue(!bot.busy)
    }

    @Test fun pacingIsBriskInTheOpeningAndBoundedLater() {
        val p = BotPacing()
        val full = EngineStrength.fromElo(3200)
        assertTrue(p.searchTimeMs(full, 2) <= 500)
        assertEquals(full.moveTimeMs, p.searchTimeMs(full, 30))
        assertTrue(p.minBeatMs(0) in 250..600)
        for (elo in listOf(800, 1500, 2400, 3200)) assertTrue(p.hardTimeoutMs(EngineStrength.fromElo(elo)) in 4_000..8_000)
    }

    @Test fun fallbackTakesMateAndFreeMaterial() {
        val mateInOne = Position.fromFen("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1")
        assertEquals("a1a8", BotFallback.move(mateInOne, Random(1))!!.uci)
        val freeQueen = Position.fromFen("4k3/8/8/3q4/8/8/8/3RK3 w - - 0 1")
        assertEquals("d1d5", BotFallback.move(freeQueen, Random(1))!!.uci)
    }

    @Test fun openingBookOnlyCoversTheBotsFirstMove() {
        assertNotNull(BotOpenings.pick(start, 0))
        assertTrue(BotOpenings.pick(afterE4, 1)!!.uci in setOf("e7e5", "c7c5", "e7e6", "c7c6"))
        assertNull(BotOpenings.pick(afterE4.play(Move.fromUci("e7e5")), 2))
    }
    // Root cause of the 1.14 first-move freeze: Stockfish's start-up is non-cancellable, so the old
    // controller's start-up timeout could not fire and the bot's first move (a book move that needs
    // no engine at all) waited for the whole cold start.
    @Test fun slowUncancellableColdStartDoesNotDelayTheBotsFirstMoveAsWhite() = runTest {
        val engine = FakeEngine(uncancellableInitMs = 30_000)
        val bot = controller(engine, book = { p, ply -> BotOpenings.pick(p, ply, Random(1)) })
        var at = -1L
        var got: BotMove? = null
        bot.submit(BotRequest(1, start, 0, strength)) { at = testScheduler.currentTime; got = it }
        advanceTimeBy(1_000); runCurrent()
        assertNotNull("bot's move 1 as White must not wait for Stockfish", got)
        assertEquals(BotMoveSource.BOOK, got!!.source)
        assertTrue("took $at", at <= 600)
    }

    @Test fun slowUncancellableColdStartDoesNotDelayTheBotsFirstReplyAsBlack() = runTest {
        val engine = FakeEngine(uncancellableInitMs = 30_000)
        val bot = controller(engine, book = { p, ply -> BotOpenings.pick(p, ply, Random(1)) })
        var got: BotMove? = null
        bot.submit(BotRequest(1, afterE4, 1, strength)) { got = it }
        advanceTimeBy(1_000); runCurrent()
        assertNotNull(got)
        assertTrue(got!!.move in afterE4.legalMoves())
    }

    // Off-book first move (1.b3) during a cold start that cannot be interrupted: bounded by the
    // start-up budget, then the engine takes over once it is up.
    @Test fun offBookFirstMoveDuringUncancellableStartIsBounded() = runTest {
        val engine = FakeEngine(uncancellableInitMs = 30_000)
        val bot = controller(engine)
        val afterB3 = start.play(Move.fromUci("b2b3"))
        var at = -1L
        var got: BotMove? = null
        bot.submit(BotRequest(1, afterB3, 1, strength)) { at = testScheduler.currentTime; got = it }
        advanceTimeBy(BotPacing().initTimeoutMs + 1_000); runCurrent()
        assertNotNull(got)
        assertEquals(BotMoveSource.FALLBACK, got!!.source)
        assertTrue("took $at", at <= BotPacing().initTimeoutMs + 500)
    }

    // ERROR is no longer final: the next request after the backoff starts the engine again.
    @Test fun failedStartIsRetriedWithBackoff() = runTest {
        val engine = FakeEngine(failInits = 1)
        val bot = controller(engine)
        val sources = mutableListOf<BotMoveSource>()
        bot.submit(BotRequest(1, afterE4, 1, strength)) { sources += it.source }
        settle()
        assertEquals(EngineState.ERROR, bot.state.value)
        assertEquals(listOf(BotMoveSource.FALLBACK), sources)
        advanceTimeBy(30_000) // past the longest first backoff
        bot.submit(BotRequest(2, afterE4, 1, strength)) { sources += it.source }
        settle()
        assertEquals(2, engine.inits)
        assertEquals(EngineState.READY, bot.state.value)
        assertEquals(BotMoveSource.ENGINE, sources.last())
    }

    @Test fun failedFirstSearchIsRetriedOnce() = runTest {
        val engine = FakeEngine(failSearches = 1)
        val bot = controller(engine)
        var got: BotMove? = null
        bot.submit(BotRequest(1, afterE4, 1, strength)) { got = it }
        settle()
        assertEquals(BotMoveSource.ENGINE, got!!.source)
        assertEquals(2, engine.searches)
    }

    // New Game back-to-back as White then Black, both answered once with no stale delivery.
    @Test fun backToBackNewGamesBothColours() = runTest {
        val engine = FakeEngine(initMs = 500)
        val bot = controller(engine, book = { p, ply -> BotOpenings.pick(p, ply, Random(1)) })
        val delivered = mutableListOf<Long>()
        bot.submit(BotRequest(1, afterE4, 1, strength)) { delivered += it.sessionId }
        bot.cancel()
        bot.submit(BotRequest(2, start, 0, strength)) { delivered += it.sessionId }
        settle()
        bot.cancel()
        bot.submit(BotRequest(3, start, 0, strength)) { delivered += it.sessionId }
        settle()
        assertEquals(listOf(2L, 3L), delivered)
        assertEquals(1, engine.inits)
    }
}
