package com.mrchess.app.data

import android.content.Context
import com.mrchess.core.Coach
import com.mrchess.core.engine.BotEngine
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.engine.UciEngine
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Owns the single Stockfish process. The binary is packaged as `libstockfish.so` so Android
 * installs it into nativeLibraryDir with execute permission (apps may not exec files they write).
 */
object EngineProvider {
    private val lock = Mutex()
    private var engine: UciEngine? = null
    private var coach: Coach? = null

    fun binary(context: Context): File = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

    suspend fun engine(context: Context): UciEngine = lock.withLock {
        engine?.takeIf { it.isRunning }?.let { return it }
        val bin = binary(context)
        check(bin.exists()) { "Engine binary not found at ${bin.path}" }
        // Start-up is not cancellable: a caller that gives up half-way must not leave a started
        // process behind that nobody owns (the next caller would start a second one). It is
        // bounded by UciEngine's own handshake timeouts and runs on the IO dispatcher.
        withContext(NonCancellable) {
            UciEngine(listOf(bin.absolutePath), workingDir = context.filesDir).start().also {
                engine = it
                coach = null
            }
        }
    }

    /** Binds the bot controller to the shared Stockfish process. */
    fun botEngine(context: Context): BotEngine = object : BotEngine {
        override suspend fun init() { coach(context).warmUp() }
        override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? =
            coach(context).opponentMove(position, strength, moveTimeMs)
    }

    suspend fun coach(context: Context): Coach {
        val e = engine(context)
        return lock.withLock { coach ?: Coach(e, recommendedThreads()).also { coach = it } }
    }

    /** Threads to use: leave one big core free for the UI. */
    fun recommendedThreads(): Int = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)

    fun shutdown() {
        engine?.close()
        engine = null
        coach = null
    }
}
