package com.mrchess.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.TwoPlayerView
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Play Bot, Two Player (three orientations) and Play Online: same shell, nothing overlaps, at every supported font size. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayLayoutTest(private val qualifiers: String, private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun everyModeKeepsItsRowsApart() {
        RuntimeEnvironment.setQualifiers(qualifiers)
        AppScreens(rule, font).use { app ->
            val vm = app.vm
            vm.play.newGame(Side.WHITE, 800)
            app.settle()
            app.assertAboveBoard("Play Online")
            app.assertAboveBoard("Opening phase · timer starts at move 6")
            app.assertBelowBoard("New Game")
            app.shot("play-bot")
            val bot = app.board()

            vm.setPlayMode(PlayMode.TWO_PLAYER)
            app.settle()
            vm.twoPlayer.newTwoPlayerGame()
            BoardRig.OPENING.forEach { vm.twoPlayer.playUci(it); BoardRig.advance(1) }
            app.settle()
            val badge = "Move 6 · ${vm.twoPlayer.think.value!!.left}s"
            for (view in TwoPlayerView.entries) {
                vm.twoPlayer.setTwoPlayerView(view)
                vm.twoPlayer.onSquareTap(8)
                app.settle(50)
                val now = "Move 6 · ${vm.twoPlayer.think.value!!.left}s"
                app.assertAboveBoard(if (app.has(now)) now else badge.takeIf(app::has) ?: "Move 6 · Time's up")
                app.assertAboveBoard("P1 to move")
                app.assertBelowBoard("Undo")
                app.shot("two-player-${view.name.lowercase()}")
                vm.twoPlayer.onSquareTap(8)
            }
            assertEquals("the board stays where it is", bot, app.board())

            vm.setPlayMode(PlayMode.ONLINE)
            app.settle()
            app.assertAboveBoard("Play Bot")
            app.assertAboveBoard("Online rating 1000")
            app.shot("play-online")
            assertEquals("same bottom edge as the other modes", bot.bottom, app.board().bottom, 14 * app.density)
            assertTrue("the board uses the width it has", app.board().width >= minOf(bot.width, 200 * app.density))
        }
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun params() = listOf(
            arrayOf("w360dp-h780dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.15f), arrayOf("w360dp-h780dp-xhdpi", 1.3f),
            arrayOf("w360dp-h640dp-xhdpi", 1.0f), arrayOf("w412dp-h915dp-xhdpi", 1.0f),
        )
    }
}
