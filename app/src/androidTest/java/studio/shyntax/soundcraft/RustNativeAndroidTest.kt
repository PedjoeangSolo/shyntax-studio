package studio.shyntax.soundcraft

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import studio.shyntax.soundcraft.model.DemoSessionFactory
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.nativeengine.RustAudioBridge
import java.io.File
import kotlin.math.abs

/**
 * Pure Android runtime JNI test verifying that compiled Rust `libshyntax_engine.so`
 * loads on Android, synthesizes real audio without NaN/Inf, advances transport, and
 * writes a valid stereo WAV file via lock-free offline bounce.
 */
@RunWith(AndroidJUnit4::class)
class RustNativeAndroidTest {

    @Test
    fun rustNativeEngineLoadsRendersAndBouncesWavOnAndroid() {
        assertTrue(
            "Native libshyntax_engine.so must load cleanly on Android",
            RustAudioBridge.isLoaded
        )

        val session = DemoSessionFactory.create().copy(swing = 0.18f)
        val wire = RustAudioBridge.encodeProjectWire(session)
        RustAudioBridge.nativeInit(44100)
        RustAudioBridge.nativeSyncProject(wire)
        RustAudioBridge.nativeSeek(0f)
        RustAudioBridge.nativeSetPlaying(true)

        val drumTrack = session.tracks.first { it.type == TrackType.DRUM }
        val synthTrack = session.tracks.first { it.type == TrackType.INSTRUMENT }
        RustAudioBridge.nativeTriggerDrum(RustAudioBridge.stableId(drumTrack.id), 0, 1.0f)
        RustAudioBridge.nativeNoteOn(RustAudioBridge.stableId(synthTrack.id), 60, 0.9f)

        val pcm = FloatArray(256 * 2)
        val meters = FloatArray(64)
        var maxPeak = 0f
        repeat(12) {
            RustAudioBridge.nativeRenderBlock(pcm, 256, meters)
            for (s in pcm) {
                assertTrue("Rendered PCM sample must be finite", s.isFinite())
                val a = abs(s)
                if (a > maxPeak) maxPeak = a
            }
        }
        assertTrue("Rust engine must render audible signal (peak=$maxPeak)", maxPeak > 0.005f)
        assertTrue("Playhead must advance while playing (beat=${meters[0]})", meters[0] > 0f)

        RustAudioBridge.nativeSetPlaying(false)
        RustAudioBridge.nativeStopAll()

        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val outWav = File(cacheDir, "ci_rust_bounce_test.wav")
        if (outWav.exists()) outWav.delete()
        val report = FloatArray(4)
        val bounced = RustAudioBridge.nativeBounceWav(outWav.absolutePath, 0f, 4f, true, report)
        assertTrue("Offline Rust WAV bounce must succeed on Android", bounced)
        assertTrue("Bounced WAV file must exist and contain audio", outWav.exists() && outWav.length() > 1000L)
        assertTrue("Bounce duration must be positive", report[0] > 0.5f)
        val stretched = File(cacheDir, "ci_stretch.wav")
        assertTrue(RustAudioBridge.nativeStretch(outWav.absolutePath, stretched.absolutePath, 0.1f, 0.25f, 2f))
        assertTrue(stretched.length() == 44L + 22050L * 2)
        stretched.delete()
        outWav.delete()
    }
}
