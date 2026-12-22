package com.mrchess.app.data

import android.content.Context
import com.mrchess.core.Coach
import com.mrchess.core.engine.BotEngine
import com.mrchess.core.engine.EngineStrength
import com.mrchess.core.engine.UciEngine
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

/**
 * Owns the single Stockfish process. The binary is packaged as `libstockfish.so` so Android
 * installs it into nativeLibraryDir with execute permission (apps may not exec files they write).
 */
object EngineProvider {
    private const val TAG = "MrChessEngine"
    private val lock = Mutex()
    private var engine: UciEngine? = null
    private var coach: Coach? = null
    /** The one start-up in progress; callers share it and may stop waiting without cancelling it. */
    private var starting: Deferred<UciEngine>? = null
    /** Start-ups run here, not in the caller, so a caller that gives up never leaves an orphan process. */
    private val startScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun binary(context: Context): File = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

    /**
     * The running engine, starting it if needed. Waiting is cancellable (the bot bounds it with a
     * timeout) while the start-up itself always runs to completion in [startScope] and is shared
     * by every caller, so there is never more than one Stockfish process.
     */
    suspend fun engine(context: Context): UciEngine {
        val pending = lock.withLock {
            engine?.takeIf { it.isRunning }?.let { return it }
            // A process that died (low-memory kill, crash) is closed before a new one starts.
            engine?.let { dead -> Log.w(TAG, "engine process gone; restarting"); runCatching { dead.close() } }
            engine = null
            coach = null
            starting?.takeIf { it.isActive } ?: run {
                val bin = binary(context)
                val app = context.applicationContext
                startScope.async {
                    check(bin.exists()) { "Engine binary not found at ${bin.path}" }
                    val t0 = System.nanoTime()
                    val e = try {
                        UciEngine(listOf(bin.absolutePath), workingDir = app.filesDir).start()
                    } catch (t: TimeoutCancellationException) {
                        // A start-up timeout is a failure, not a cancellation of whoever is waiting.
                        throw IOException("Stockfish did not answer in time", t)
                    }
                    Log.i(TAG, "${e.engineName} started in ${(System.nanoTime() - t0) / 1_000_000} ms")
                    // Published here, not by a waiter: on a slow start every waiter may have given up,
                    // and the next caller must find this process instead of starting another one.
                    lock.withLock { engine = e; coach = null }
                    e
                }.also { starting = it }
            }
        }
        val started = try {
            pending.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "engine start-up failed: ${e::class.simpleName}: ${e.message}", e)
            lock.withLock { if (starting === pending) starting = null }
            throw e
        }
        return lock.withLock {
            if (starting === pending) starting = null
            engine ?: started
        }
    }

    /** Binds the bot controller to the shared Stockfish process. */
    fun botEngine(context: Context): BotEngine = object : BotEngine {
        override suspend fun init() { coach(context).warmUp() }
        override suspend fun bestMove(position: Position, strength: EngineStrength, moveTimeMs: Long): Move? =
            coach(context).opponentMove(position, strength, moveTimeMs)
    }

    /** Bot diagnostics for logcat (`adb logcat -s MrChessBot`). */
    val botLog: (String) -> Unit = { Log.d("MrChessBot", it) }

    suspend fun coach(context: Context): Coach {
        val e = engine(context)
        return lock.withLock { coach?.takeIf { engine === e } ?: Coach(e, recommendedThreads()).also { coach = it } }
    }

    /** Threads to use: leave one big core free for the UI. */
    fun recommendedThreads(): Int = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)

    fun shutdown() {
        starting?.cancel()
        starting = null
        engine?.close()
        engine = null
        coach = null
    }
}
