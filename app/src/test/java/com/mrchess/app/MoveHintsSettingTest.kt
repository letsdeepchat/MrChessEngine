package com.mrchess.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.data.SettingsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** ⋮ → Show Move Hints in the real app: on by default, saved when switched off. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi") // a phone-sized screen, so every menu row is reachable
class MoveHintsSettingTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Settings load in the background, then Compose needs a frame to show the result. */
    private fun awaitText(text: String) = BoardRig.waitUntil {
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun toggleInTheOverflowMenuPersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(SettingsRepository(context).showMoveHints.value)
        awaitText("Play as Guest")
        compose.onNodeWithText("Play as Guest").performClick()
        awaitText("Skip") // the walkthrough of a first launch
        compose.onNodeWithText("Skip").performClick()
        awaitText("New Game")
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle() // the sheet slides in
        compose.onNodeWithText("Show Move Hints").performScrollTo().assertIsDisplayed()
        compose.waitForIdle()
        // Robolectric drops touches on any Material bottom sheet (a bare one with one Button too), so click through semantics.
        compose.onNodeWithText("Show Move Hints").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        // A new repository reads the disk, like the next app start.
        assertFalse(SettingsRepository(context).showMoveHints.value)
    }
}
