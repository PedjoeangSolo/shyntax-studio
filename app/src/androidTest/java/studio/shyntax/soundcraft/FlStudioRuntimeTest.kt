package studio.shyntax.soundcraft

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import studio.shyntax.soundcraft.data.SessionRepository
import studio.shyntax.soundcraft.ui.DawViewModel
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.WorkspaceTab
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

    // Gradle removes the debug APK after connected tests. Capture while
    // the activity is still visible and export through the emulator shell.
    private fun captureScreen(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureStudio") == "true") {
            composeRule.waitForIdle()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            val fd = automation.executeShellCommand("screencap -p /data/local/tmp/$name.png")
            ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
        }
    }

    @Test
    fun sliceStretchAndReopenAudio() {
        val vm = composeRule.runOnIdle {
            ViewModelProvider(composeRule.activity)[DawViewModel::class.java]
        }
        fun audio() = vm.uiState.value.session.tracks.first { it.type == TrackType.AUDIO }
        composeRule.waitUntil(15000) { audio().clips.isNotEmpty() }
        val original = audio().clips.first()
        captureScreen("shyntax-arrange")
        val scale = vm.uiState.value.pixelsPerBeat
        composeRule.onNodeWithTag("timeline").performTouchInput {
            down(0, center - Offset(40f, 0f))
            down(1, center + Offset(40f, 0f))
            updatePointerTo(0, center - Offset(80f, 0f))
            updatePointerTo(1, center + Offset(80f, 0f))
            move()
            up(0)
            up(1)
        }
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.pixelsPerBeat > scale)
        composeRule.waitUntil(10000) { vm.meters.value.output in listOf("AAudio", "AudioTrack") }
        composeRule.onNodeWithContentDescription("Play").performClick()
        composeRule.waitUntil(10000) { vm.meters.value.playheadBeat > 8f }
        composeRule.onNodeWithContentDescription("Stop").performClick()
        composeRule.onNodeWithContentDescription("More").performClick()
        captureScreen("shyntax-output")
        composeRule.onNodeWithText("Projects").assertExists()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.runOnIdle { vm.selectClip(audio().id, original.id) }
        fun press(text: String) {
            composeRule.onNodeWithText(text).performScrollTo().performClick()
        }
        press("Shape")
        press("Fade in")
        captureScreen("shyntax-curve")
        press("Apply curves")
        press("Shape")
        press("Slice")
        captureScreen("shyntax-slice")
        press("Slice  1 · 2 · 3 · 4")
        composeRule.waitForIdle()
        val slices = audio().clips
        assertEquals(4, slices.size)
        assertTrue(slices[1].sourceOffset > 0f)
        assertEquals(0.25f, slices.first().levelCurve.last().y, 0.001f)

        press("Shape")
        press("Stretch")
        press("0.5×")
        press("Stretch 50%")
        composeRule.waitUntil(30000) { vm.uiState.value.activeTab == WorkspaceTab.EDIT }
        val rendered = audio().clips.first()
        assertEquals(original.lengthBeats / 8f, rendered.lengthBeats, 0.0001f)
        assertTrue(rendered.audioFilePath != original.audioFilePath)
        val repo = SessionRepository(composeRule.activity.applicationContext)
        val saved = repo.saveSession(vm.uiState.value.session.copy(name = "test-" + java.util.UUID.randomUUID()))
        try {
            val loaded = requireNotNull(repo.loadSession(saved.name))
            assertEquals(audio().clips, loaded.tracks.first { it.type == TrackType.AUDIO }.clips)
        } finally {
            saved.delete()
        }
        composeRule.runOnIdle { vm.undo() }
        assertEquals(slices, audio().clips)
        composeRule.runOnIdle { vm.redo() }
        assertEquals(rendered, audio().clips.first())
    }

    @Test
    fun mainActivityNavigatesStudioAndAppliesAutomation() {
        composeRule.waitForIdle()
        assertTrue("Rust engine library must be active inside MainActivity", RustAudioBridge.isLoaded)

        composeRule.onNodeWithText("RUST").assertExists()
        composeRule.onNodeWithText("Playlist").assertExists()
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Draw").assertExists()
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithContentDescription("Channel Drums").performClick()
        composeRule.onNodeWithText("Mute").performClick()
        composeRule.onNodeWithContentDescription("Channel Drums").performClick()
        composeRule.onNodeWithText("Unmute").performClick()
        composeRule.onNodeWithTag("timeline-clip-drum-1").performTouchInput { longClick() }
        composeRule.onNodeWithText("Loop clip").performClick()
        val state = composeRule.runOnIdle {
            ViewModelProvider(composeRule.activity)[DawViewModel::class.java].uiState.value
        }
        assertEquals(8f, state.session.loopEndBeat, 0.001f)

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

        composeRule.onNodeWithText("Playlist").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("RACK").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("CHANNEL RACK").assertExists()
        composeRule.onNodeWithContentDescription("RACK").performClick()

        composeRule.onNodeWithContentDescription("KEYS").performClick()
        captureScreen("shyntax-performance")
        composeRule.waitForIdle()
    }
}
