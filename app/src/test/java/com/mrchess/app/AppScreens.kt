package com.mrchess.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.mrchess.app.ui.MainViewModel
import com.mrchess.app.ui.Screen
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import java.io.File

/** The real app on a virtual phone at a given font scale. SCREENSHOT_DIR (optional) receives PNGs. */
class AppScreens(private val rule: ComposeTestRule, private val fontScale: Float, tier: com.mrchess.core.premium.Tier? = com.mrchess.core.premium.Tier.LIFETIME, tour: Boolean = false) : AutoCloseable {
    private val scenario: ActivityScenario<MainActivity>
    lateinit var vm: MainViewModel
        private set
    private lateinit var activity: MainActivity
    val density get() = activity.resources.displayMetrics.density

    init {
        RuntimeEnvironment.setFontScale(fontScale)
        // The desktop engine, as in BoardRig, for real verdicts in Review.
        androidx.test.core.app.ApplicationProvider.getApplicationContext<MrChessApp>().applicationInfo.nativeLibraryDir = BoardRig.engineDir.path
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity = it; vm = ViewModelProvider(it)[MainViewModel::class.java] }
        // Settings (and the view model's Application) outlive a test in this JVM: start with a known plan and a fresh day.
        vm.debugTier.set(tier); vm.resetReviews()
        BoardRig.waitUntil { frame(); vm.showWelcome.value != null }
        vm.codeUnlock.relock(); vm.setGameClock(null); vm.getApplication<MrChessApp>().settings.setTwoPlayerBadges(true); vm.closeUnlock()
        vm.continueAsGuest(); frame()
        if (tour) { vm.endTour(); vm.getApplication<MrChessApp>().settings.tourSeen = false; vm.tourIfNew() } else vm.endTour()
        BoardRig.waitUntil { frame(); has(if (tour) "Welcome to Mr. Chess" else "Two Player") }
        settle()
    }

    private fun frame() = rule.mainClock.advanceTimeByFrame()
    /** Lets state flows, crossfades and scroll animations finish. */
    fun settle(ms: Long = 700) { BoardRig.advance(30); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    fun go(s: Screen) { vm.go(s); settle() }

    fun boundsOf(text: String): Rect = rule.onAllNodes(hasText(text)).onFirst().fetchSemanticsNode().boundsInRoot
    /** Where [text] is laid out, even when it is scrolled out of view. */
    fun boundsOfUnclipped(text: String): Rect = rule.onAllNodes(hasText(text)).onFirst().fetchSemanticsNode().let { Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
    /** The switch or radio button of the row [text]. */
    fun isOn(text: String): Boolean = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().any { n ->
        n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState) == androidx.compose.ui.state.ToggleableState.On ||
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Selected) == true
    }
    fun board(): Rect = rule.onAllNodes(hasTestTag("chessboard")).onFirst().fetchSemanticsNode().boundsInRoot
    fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    fun type(field: String, text: String) { rule.onAllNodes(hasText(field).and(androidx.compose.ui.test.hasSetTextAction())).onFirst().performTextReplacement(text); settle(200) }
    fun click(text: String) = perform(hasText(text))
    fun clickDescribed(d: String) = perform(hasContentDescription(d))
    private fun perform(m: SemanticsMatcher) {
        val node = rule.onAllNodes(m, useUnmergedTree = false).fetchSemanticsNodes().first { it.config.getOrNull(SemanticsActions.OnClick) != null }
        rule.runOnIdle { node.config[SemanticsActions.OnClick].action!!.invoke() }
        settle()
    }

    /** Every text on screen, for "this never appears" checks. */
    fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].map { it.text } }

    /** The open bottom sheet or dialog. */
    fun shotDialog(name: String) = shot(name, org.robolectric.shadows.ShadowDialog.getLatestDialog()!!.window!!.decorView)

    fun shot(name: String, v: View = activity.window.decorView) {
        val dir = System.getenv("SCREENSHOT_DIR") ?: return
        rule.waitForIdle()
        val img = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(img)) }
        val w = (v.width / density).toInt(); val h = (v.height / density).toInt()
        File(dir, "$name-${w}x$h-$fontScale.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What the board shows now. */
    fun boardPixels(): IntArray {
        rule.waitForIdle()
        val v = activity.window.decorView; val b = board()
        val img = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(img)) }
        return IntArray(b.width.toInt() * b.height.toInt()).also { img.getPixels(it, 0, b.width.toInt(), b.left.toInt(), b.top.toInt(), b.width.toInt(), b.height.toInt()) }
    }

    /** Nothing above the board reaches into it: at least 4 dp between [text] and the board's top edge. */
    fun assertAboveBoard(text: String) {
        val b = boundsOf(text)
        assertTrue("'$text' $b overlaps the board ${board()} at ${fontScale}x", b.bottom + 4 * density <= board().top + 1)
    }
    fun assertBelowBoard(text: String) =
        assertTrue("'$text' overlaps the board at ${fontScale}x", boundsOf(text).top >= board().bottom - 1)

    fun scroll(dp: Int) {
        val node = rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes().maxBy { it.boundsInRoot.height }
        rule.runOnIdle { node.config[SemanticsActions.ScrollBy].action!!.invoke(0f, dp * density) }
        settle()
    }
    fun back() = activity.onBackPressedDispatcher.onBackPressed()
    override fun close() = scenario.close()
}
