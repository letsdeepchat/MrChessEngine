package com.mrchess.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mrchess.app.ui.LearnTab
import com.mrchess.app.ui.Screen
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Learn journeys and their action bars in the real app. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class LearnScreensTest(private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun everyNodeOpensAndTheActionBarWorks() = AppScreens(rule, font).use { app ->
        val learn = app.vm.learn
        app.go(Screen.LEARN)
        for (tab in LearnTab.entries) { learn.setTab(tab); app.settle(); app.shot("learn-${tab.name.lowercase()}") }

        // With a plan nothing is locked: the last lesson opens on a fresh profile.
        val last = Curriculum.chapters(LearnTrack.FUNDAMENTALS).last()
        learn.openLesson(last, last.lessons.last())
        assertNotNull(learn.state.value.lesson ?: learn.state.value.practiceLesson)
        learn.back()

        val first = Curriculum.chapters(LearnTrack.FUNDAMENTALS).first()
        learn.openLesson(first, first.lessons.first { it.tasks.size > 1 })
        app.settle()
        app.shot("learn-lesson")
        val row1 = listOf("Hint", "Show Solution").map(app::boundsOf)
        val row2 = listOf("Previous", "Reset", "Next").map(app::boundsOf)
        assertEquals("one line, one height", row2[0].height, row2[2].height, 1f)
        assertTrue(row1[0].bottom <= row2[0].top && row2[0].right <= row2[1].left && row2[1].right <= row2[2].left)
        app.click("Show Solution")
        assertTrue(learn.state.value.lesson!!.done)
        app.click("Next")
        assertEquals(1, learn.state.value.lesson!!.task)
        app.click("Previous")
        assertEquals(0, learn.state.value.lesson!!.task)
        app.vm.onBack()
        assertFalse(learn.state.value.boardOpen)

        // A drill: solution, back a move, and all the way through.
        val line = OpeningCatalog.families(Side.WHITE).first().second.first()
        learn.startDrill(line, Side.WHITE)
        app.settle()
        assertNull(learn.state.value.drill!!.previousTurn())
        app.click("Show Solution")
        BoardRig.waitUntil { learn.state.value.drill!!.ply == 2 }
        app.settle()
        app.shot("learn-drill")
        app.click("Previous")
        assertEquals(0, learn.state.value.drill!!.ply)
        while (!learn.state.value.drill!!.finished) { learn.drillSolution(); BoardRig.waitUntil { learn.state.value.drill!!.let { it.finished || it.userTurn } } }
        app.settle()
        app.click("Next")
        assertTrue(learn.state.value.drill!!.line.id != line.id)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "x{0}")
        fun params() = listOf(arrayOf(1.0f), arrayOf(1.15f), arrayOf(1.3f))
    }
}
