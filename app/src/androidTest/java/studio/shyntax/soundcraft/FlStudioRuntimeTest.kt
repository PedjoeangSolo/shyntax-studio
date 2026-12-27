package studio.shyntax.soundcraft

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import studio.shyntax.soundcraft.nativeengine.RustAudioBridge

/**
 * End-to-end Compose UI test running MainActivity on a real Android Emulator.
 */
@RunWith(AndroidJUnit4::class)
class FlStudioRuntimeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityNavigatesStudioAndAppliesAutomation() {
        composeRule.waitForIdle()
        assertTrue("Rust engine library must be active inside MainActivity", RustAudioBridge.isLoaded)

        composeRule.onNodeWithText("RUST").assertExists()
        composeRule.onNodeWithText("Arrange").assertExists()

        composeRule.onNodeWithText("Shape").performScrollTo().performClick()
        composeRule.onNodeWithText("Fade in").performScrollTo().performClick()
        composeRule.onNodeWithText("Apply curves").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Step Seq").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MPC DRUM PADS").assertExists()

        composeRule.onNodeWithText("Piano Roll").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Mixer").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MASTER").assertExists()

        composeRule.onNodeWithText("Samples").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Arrange").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("RACK").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("CHANNEL RACK").assertExists()

        composeRule.onNodeWithText("KEYS").performScrollTo().performClick()
        composeRule.waitForIdle()
    }
}
