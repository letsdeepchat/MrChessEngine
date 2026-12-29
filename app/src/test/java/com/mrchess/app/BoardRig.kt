package com.mrchess.app

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.ui.SessionMode
import com.mrchess.app.ui.WorkspaceController
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.rules.Sq
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.nio.file.Files
import java.time.Duration

/**
 * One board session wired like the app's, on Robolectric's virtual clock. The engine is the
 * desktop Stockfish when it is installed (STOCKFISH_PATH), else missing (the bot's fallback plays).
 */
class BoardRig(mode: SessionMode) {
    private val app = ApplicationProvider.getApplicationContext<MrChessApp>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val context: Context = object : ContextWrapper(app) {
        override fun getApplicationInfo() = ApplicationInfo(app.applicationInfo).apply { nativeLibraryDir = engineDir.path }
    }
    val timerOn = MutableStateFlow(true)
    val preset = MutableStateFlow(TimerPreset.BLITZ)
    val c = WorkspaceController(context, scope, mode, app.sounds, app.history, timerEnabled = timerOn, timerPreset = preset)

    val moves: List<String> get() = c.state.value.timeline.nodes.map { it.uci }
    val secondsLeft: Int? get() = c.think.value?.left

    fun tap(sq: String) = c.onSquareTap(Sq.parse(sq))
    fun move(from: String, to: String) { c.state.value.selected?.let { c.onSquareTap(it) }; tap(from); tap(to) }

    /** Two Player: five quiet moves each. The opening moves have no countdown; it starts at move 6. */
    fun playOpening() = OPENING.forEach { uci ->
        c.playUci(uci)
        check(moves.last() == uci) { "$uci was not played" }
        advance(1)
    }

    /** Play Bot: the player's five opening moves, each at once, with the bot's replies. */
    fun playBotOpening() = repeat(5) {
        val n = moves.size
        c.playUci(c.state.value.position.legalMoves().first().uci)
        check(moves.size > n) { "opening move ${it + 1} was refused" }
        waitUntil { moves.size == n + 2 && !c.state.value.engineThinking }
    }

    /** The bot has moved ([n] plies on the board) and nothing is pending; 15 real seconds at most. */
    fun awaitPlies(n: Int) = waitUntil { moves.size == n && !c.state.value.engineThinking }

    fun close() { c.dispose(); scope.cancel() }

    companion object {
        val OPENING = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "d2d3", "d7d6", "b1c3", "g8f6")
        val engineDir: File by lazy {
            Files.createTempDirectory("engine").toFile().also { dir ->
                val sf = File(System.getenv("STOCKFISH_PATH") ?: "/usr/games/stockfish")
                if (sf.canExecute()) Files.createSymbolicLink(File(dir, "libstockfish.so").toPath(), sf.toPath())
            }
        }

        fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

        /** Lets background work finish and main-thread delays run in small steps until [done]. */
        fun waitUntil(done: () -> Boolean) {
            val end = System.currentTimeMillis() + 15_000
            while (!done()) {
                check(System.currentTimeMillis() < end) { "timed out" }
                advance(20)
                Thread.sleep(5)
            }
        }
    }
}
