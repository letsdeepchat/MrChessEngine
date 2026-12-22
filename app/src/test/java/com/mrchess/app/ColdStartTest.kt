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
