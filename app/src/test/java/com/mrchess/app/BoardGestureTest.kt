package com.mrchess.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mrchess.app.ui.ChessBoard
import com.mrchess.app.ui.SessionMode
import com.mrchess.core.rules.Sq
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Real touch gestures on the real board: tap-to-move, drag-and-drop, and what gets drawn. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BoardGestureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var rig: BoardRig
    private val hints = mutableStateOf(true)

    @Before fun setUp() {
        rig = BoardRig(SessionMode.TWO_PLAYER)
        rig.c.newTwoPlayerGame()
        rig.c.setActive(true)
        compose.setContent {
            val st by rig.c.state.collectAsState()
            ChessBoard(
                st.position, Modifier.size(320.dp).testTag("board"), selected = st.selected, targets = st.targets,
                showTargets = hints.value, dragLocked = rig.c::moveLocked, onLockedDrag = rig.c::nudgeLocked, onTap = rig.c::onSquareTap,
            )
        }
    }
    @After fun tearDown() = rig.close()

    private fun TouchInjectionScope.at(sq: String): Offset {
        val s = Sq.parse(sq)
        return Offset((Sq.file(s) + 0.5f) * width / 8f, (7 - Sq.rank(s) + 0.5f) * height / 8f)
    }
    private fun board() = compose.onNodeWithTag("board")
    private fun tap(sq: String) { board().performTouchInput { down(at(sq)); up() }; compose.waitForIdle() }
    private fun drag(from: String, to: String) {
        board().performTouchInput { down(at(from)); moveTo((at(from) + at(to)) / 2f); moveTo(at(to)); up() }
        compose.waitForIdle()
    }
    /** Colour at the centre of [sq] (the board fills the window's top-left 320 dp). */
    private fun pixel(sq: String): Int {
        compose.waitForIdle()
        val view = compose.activity.findViewById<View>(android.R.id.content)
        val img = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(img))
        val cell = 40f * view.resources.displayMetrics.density
        val s = Sq.parse(sq)
        return img.getPixel(((Sq.file(s) + 0.5f) * cell).toInt(), ((7 - Sq.rank(s) + 0.5f) * cell).toInt())
    }

    @Test fun tapAndDragAreBlockedUntilZero() {
        tap("g1"); tap("f3")
        drag("e2", "e4")
        assertEquals(emptyList<String>(), rig.moves)
        assertTrue(rig.c.lockNudge.value)
        BoardRig.advance(3_000)
        drag("e2", "e4")
        assertEquals(listOf("e2e4"), rig.moves)
        drag("e7", "e5"); tap("e7"); tap("e5")
        assertEquals("Black is locked by a new countdown", 1, rig.moves.size)
        BoardRig.advance(3_000)
        tap("e5") // still selected from the blocked attempt
        assertEquals(listOf("e2e4", "e7e5"), rig.moves)
    }

    @Test fun hintsOffHidesTheKnightsSquaresButKeepsTheSelection() {
        val emptyF3 = pixel("f3")
        val emptyH3 = pixel("h3")
        BoardRig.advance(3_000)
        tap("g1")
        assertNotEquals("dot on f3", emptyF3, pixel("f3"))
        assertNotEquals("dot on h3", emptyH3, pixel("h3"))
        hints.value = false
        compose.waitForIdle()
        assertEquals(emptyF3, pixel("f3"))
        assertEquals(emptyH3, pixel("h3"))
        assertEquals("still picked up", Sq.parse("g1"), rig.c.state.value.selected)
        tap("g3") // not a knight move: refused
        assertEquals(emptyList<String>(), rig.moves)
        tap("g1"); tap("f3")
        assertEquals(listOf("g1f3"), rig.moves)
    }
}
