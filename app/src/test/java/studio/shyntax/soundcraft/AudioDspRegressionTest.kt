package studio.shyntax.soundcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.shyntax.soundcraft.audio.DrumSynthPool
import studio.shyntax.soundcraft.audio.SynthVoicePool
import studio.shyntax.soundcraft.audio.TrackFxChain
import studio.shyntax.soundcraft.audio.WavUtils
import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.PluginInsert
import studio.shyntax.soundcraft.model.SynthPreset
import java.io.File
import kotlin.math.abs

class AudioDspRegressionTest {

    @Test
    fun drumSynthPoolIsolatesTracksIndependently() {
        val pool = DrumSynthPool(44100f)
        pool.trigger("drum-track-A", DrumPadInfo.KICK, 1f)

        val lA = FloatArray(512)
        val rA = FloatArray(512)
        val lB = FloatArray(512)
        val rB = FloatArray(512)

        pool.renderTrack("drum-track-B", lB, rB, 512)
        pool.renderTrack("drum-track-A", lA, rA, 512)

        val peakA = lA.maxOf { abs(it) }
        val peakB = lB.maxOf { abs(it) }
        assertTrue("Track A should have audible kick signal", peakA > 0.1f)
        assertEquals("Track B must remain completely silent", 0f, peakB, 0.0001f)
    }

    @Test
    fun finiteSynthNoteReleasesWithoutSticking() {
        val sr = 44100f
        val pool = SynthVoicePool(sr)
        // Trigger a 200ms finite note (like tapping a grid cell in Piano Roll)
        pool.triggerNote("inst-1", 60, SynthPreset.MINISYNTH, 100, (sr * 0.2f).toInt(), infiniteHold = false)

        val l = FloatArray(512)
        val r = FloatArray(512)
        // Render first block -> audible
        pool.renderTrack("inst-1", l, r, 512)
        assertTrue("Note should sound immediately", l.maxOf { abs(it) } > 0.01f)

        // Render ~1 second -> voice must finish releasing and go silent
        repeat(90) {
            l.fill(0f); r.fill(0f)
            pool.renderTrack("inst-1", l, r, 512)
        }
        assertEquals("Finite note must not stick indefinitely", 0f, l.maxOf { abs(it) }, 0.001f)
    }

    @Test
    fun trackFxChainHandlesDuplicateEffectTypesCleanly() {
        val fx = TrackFxChain(48000f)
        val inserts = listOf(
            PluginInsert(id = "eq-1", type = EffectType.EQ_3BAND, params = mapOf("low" to 3f, "mid" to 0f, "high" to 2f)),
            PluginInsert(id = "eq-2", type = EffectType.EQ_3BAND, params = mapOf("low" to -2f, "mid" to 1.5f, "high" to 0f)),
            PluginInsert(id = "dly-1", type = EffectType.DELAY, params = mapOf("time" to 120f, "feedback" to 30f, "mix" to 25f)),
            PluginInsert(id = "dly-2", type = EffectType.DELAY, params = mapOf("time" to 260f, "feedback" to 20f, "mix" to 20f))
        )
        val l = FloatArray(256) { if (it == 0) 0.8f else 0f }
        val r = FloatArray(256) { if (it == 0) 0.8f else 0f }
        fx.process(inserts, l, r, 256)
        assertTrue("DSP output must be finite", l.all { it.isFinite() } && r.all { it.isFinite() })
    }

    @Test
    fun readWavInfoReturnsExactSampleRateAndDuration() {
        val tmp = File.createTempFile("wav_info_48k", ".wav")
        try {
            val sr = 48000
            val frames = 48000 // exactly 1.0 second
            WavUtils.writeMonoWav16(tmp, sr, ShortArray(frames), frames)
            val info = WavUtils.readWavInfo(tmp)
            assertNotNull(info)
            assertEquals(48000, info!!.sampleRate)
            assertEquals(1, info.channels)
            assertEquals(1.0f, info.durationSec, 0.005f)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun rustWireEncoderSerializesFlProjectCleanly() {
        val session = studio.shyntax.soundcraft.model.DemoSessionFactory.create().copy(swing = 0.22f)
        val wire = studio.shyntax.soundcraft.nativeengine.RustAudioBridge.encodeProjectWire(session)
        val lines = wire.lines().filter { it.isNotBlank() }
        assertTrue("Header line P| must be present", lines.first().startsWith("P|"))
        assertTrue("Header must encode swing", lines.first().contains("|0.22|"))
        assertTrue("Channels C| must be encoded", lines.any { it.startsWith("C|") })
        assertTrue("Clips L| must be encoded", lines.any { it.startsWith("L|") })
        assertTrue("MIDI notes N| must be encoded", lines.any { it.startsWith("N|") })
    }
}
