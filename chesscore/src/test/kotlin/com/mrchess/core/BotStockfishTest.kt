package com.mrchess.core

import com.mrchess.core.engine.BotEngine
import com.mrchess.core.engine.BotMove
import com.mrchess.core.engine.BotMoveController
import com.mrchess.core.engine.BotMoveSource
import com.mrchess.core.engine.BotRequest
import com.mrchess.core.engine.EngineState
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.engine.SearchLimit
import com.mrchess.core.engine.UciEngine
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The bot's first move against a real Stockfish process, wired exactly like the app
 * (Coach.warmUp on init, Coach.opponentMove per move), including an annotation search holding
 * the engine when the bot's turn starts. Skipped when Stockfish is not installed.
 */
class BotStockfishTest {
    private val path = System.getenv("STOCKFISH_PATH") ?: "/usr/games/stockfish"

    private fun withBot(block: suspend (BotMoveController, Coach) -> Unit) = runBlocking {
        assumeTrue("Stockfish not installed", File(path).canExecute())
        val engine = UciEngine(listOf(path))
        var coach: Coach? = null
        suspend fun coach(): Coach { if (!engine.isRunning) engine.start(); return coach ?: Coach(engine, 2).also { coach = it } }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bot = BotMoveController(scope, object : BotEngine {
            override suspend fun init() { coach().warmUp() }
            override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long) =
                coach().opponentMove(position, strength, moveTimeMs)
        }, book = { _, _ -> null })
        try { block(bot, coach()) } finally { scope.cancel(); engine.close() }
    }

    private suspend fun BotMoveController.play(req: BotRequest): Pair<BotMove, Long> {
        val got = CompletableDeferred<BotMove>()
        val t0 = System.nanoTime()
        submit(req) { got.complete(it) }
        val m = withTimeout(10_000) { got.await() }
        return m to (System.nanoTime() - t0) / 1_000_000
    }

    @Test fun botPlaysWhiteMoveOneFromColdStart() = withBot { bot, _ ->
        val (m, ms) = bot.play(BotRequest(1, Position.start(), 0, EngineStrength.fromElo(2000)))
        assertEquals(BotMoveSource.ENGINE, m.source)
        assertTrue(m.move in Position.start().legalMoves())
        assertTrue("first move took $ms ms", ms < 4_000)
        assertEquals(EngineState.READY, bot.state.value)
    }

    @Test fun botRepliesAsBlackWhileAnAnnotationSearchHoldsTheEngine() = withBot { bot, coach ->
        val afterE4 = Position.start().play(Move.fromUci("e2e4"))
        bot.prewarm()
        // The analysis worker starts a deep search; the app cancels it when the bot's turn begins.
        val analysis = CoroutineScope(Dispatchers.Default).launch { coach.analyse(afterE4, SearchLimit.Depth(40)) }
        Thread.sleep(100)
        analysis.cancel()
        val (m, ms) = bot.play(BotRequest(1, afterE4, 1, EngineStrength.fromElo(1500)))
        assertTrue(m.move in afterE4.legalMoves())
        assertTrue("reply took $ms ms", ms < 4_000)
    }

    @Test fun restartsDuringMoveOneDeliverOnlyTheNewestGame() = withBot { bot, _ ->
        val delivered = mutableListOf<Long>()
        repeat(5) { i -> bot.submit(BotRequest(i.toLong(), Position.start(), 0, EngineStrength.fromElo(3200))) { delivered += it.sessionId }; bot.cancel() }
        val (m, _) = bot.play(BotRequest(99, Position.start(), 0, EngineStrength.fromElo(1500)))
        assertEquals(99L, m.sessionId)
        Thread.sleep(300)
        assertTrue("stale results delivered: $delivered", delivered.isEmpty())
    }
}
