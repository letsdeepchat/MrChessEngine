package com.mrchess.app

import android.content.Context
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.ui.MainViewModel
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** The real activity on a cold start, with the saved default "Play Black" (so the bot is White). */
@RunWith(RobolectricTestRunner::class)
class ColdStartTest {
    /** Lets main-thread delays and the background dispatcher run until [done] (10 s at most). */
    private fun waitUntil(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            Thread.sleep(5)
        }
    }

    /** Android may close the app in the background at any time: the running games and a guest's name are there afterwards. */
    @Test fun aRunningGameSurvivesTheAppBeingClosed() {
        val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("mrchess_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("default_bot_elo", 1500).putString("default_bot_color", "WHITE").commit()
        fun start() = Robolectric.buildActivity(MainActivity::class.java).setup().let { it to ViewModelProvider(it.get())[MainViewModel::class.java] }
        val (first, vm) = start()
        vm.play.newGame(Side.BLACK, 1800)
        waitUntil { vm.play.state.value.timeline.nodes.size == 1 && !vm.play.state.value.engineThinking }
        for (m in listOf("e2e4", "c7c5")) vm.twoPlayer.playUci(m)
        val name = vm.username.value
        assertEquals("a phone stays upright", android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, first.get().requestedOrientation)
        val moves = vm.play.state.value.timeline.nodes.map { it.uci }
        first.pause().stop()

        val (second, again) = start()
        again.play.state.value.let { st ->
            assertEquals(moves, st.timeline.nodes.map { it.uci })
            assertEquals(Side.BLACK, st.userSide); assertEquals(1800, st.elo); assertEquals(true, st.flipped)
        }
        assertEquals(listOf("e2e4", "c7c5"), again.twoPlayer.state.value.timeline.nodes.map { it.uci })
        assertEquals("the chess clocks go on where they stood", true, again.twoPlayer.clock.value?.let { it.whiteMs in 590_000..600_000 })
        assertEquals(name, again.username.value)

        // A finished game is not brought back.
        again.play.resign()
        second.pause().stop()
        assertEquals(null, prefs.getString("open_game_BOT", null))
    }

    @Test fun botPlaysItsFirstMoveAsWhiteRightAfterLaunch() {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("mrchess_prefs", Context.MODE_PRIVATE)
            .edit().putInt("default_bot_elo", 1500).putString("default_bot_color", "BLACK").commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        val vm = ViewModelProvider(activity.get())[MainViewModel::class.java]
        assertEquals(Side.BLACK, vm.play.state.value.userSide)
        waitUntil { vm.play.state.value.timeline.nodes.size == 1 && !vm.play.state.value.engineThinking }
        assertEquals(1, vm.play.state.value.timeline.nodes.size)
        assertFalse(vm.play.state.value.engineThinking)
        // Rotation: the activity is recreated, the game stays and the bot does not move again.
        activity.recreate()
        waitUntil { vm.play.state.value.timeline.nodes.size > 1 }
        assertEquals(1, vm.play.state.value.timeline.nodes.size)
    }
}
