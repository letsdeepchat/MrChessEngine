package com.mrchess.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.ui.LiveTvController
import com.mrchess.app.ui.LiveTvScreen
import com.mrchess.app.ui.TvUiState
import com.mrchess.app.ui.theme.MrChessTheme
import com.mrchess.core.rules.Position
import com.mrchess.core.tv.TvChannel
import com.mrchess.core.tv.TvFrame
import com.mrchess.core.tv.TvGame
import com.mrchess.core.tv.TvPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Live with a full list: the list is under the board, and a real swipe through it leaves the board where it is. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h715dp-xhdpi")
class LiveScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun swipingTheGamesListNeverMovesTheBoard() {
        val app = ApplicationProvider.getApplicationContext<MrChessApp>()
        val c = LiveTvController(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), app.settings, app.sounds)
        val a = TvPlayer("SampleWhite", "GM", 2790); val b = TvPlayer("SampleBlack", "IM", 2655)
        val st = TvUiState(TvChannel.CLASSICAL, games = List(10) { TvGame("g$it", a, b) }, gameId = "x", white = a, black = b, frame = TvFrame(Position.start(), null, 1800, 1500, 0L),
            moves = List(24) { "${it + 1}. Nf3 Nf6" }, eval = com.mrchess.core.engine.Score(cp = 130))
        rule.setContent { MrChessTheme { androidx.compose.material3.Surface { LiveTvScreen(st, c, emptyList()) } } }
        fun board() = rule.onAllNodes(hasTestTag("chessboard")).onFirst().fetchSemanticsNode().boundsInRoot
        val before = board()
        val bar = rule.onNodeWithTag("liveEval").fetchSemanticsNode().boundsInRoot; val moves = rule.onNodeWithTag("liveMoves").fetchSemanticsNode().boundsInRoot
        assertEquals("the bar lies on the board's top edge", before.top, bar.bottom, 1f); assertEquals(rule.activity.window.decorView.width.toFloat(), bar.width, 1f)
        assertTrue("the moves are under the board", moves.top >= before.bottom)
        rule.onNodeWithText("24. Nf3 Nf6").assertIsDisplayed()
        assertTrue(rule.onAllNodes(hasText("Lichess", substring = true, ignoreCase = true)).fetchSemanticsNodes().isEmpty())
        shot("live-game")
        assertTrue(rule.onNodeWithText("Top Classical Games").fetchSemanticsNode().positionInRoot.y >= before.bottom)
        rule.onAllNodes(hasScrollAction()).onLast().performTouchInput { swipeUp() }
        rule.waitForIdle()
        shot("live-list")
        assertEquals(before, board())
        assertTrue("the list came up over the board", rule.onNodeWithText("Top Classical Games").fetchSemanticsNode().positionInRoot.y < before.bottom)
    }

    private fun shot(name: String) {
        val dir = System.getenv("SCREENSHOT_DIR") ?: return
        val v = rule.activity.window.decorView
        val img = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(img)) }
        java.io.File(dir, "$name.png").outputStream().use { img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
