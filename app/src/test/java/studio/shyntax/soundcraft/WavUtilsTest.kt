package studio.shyntax.soundcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.shyntax.soundcraft.audio.WavUtils
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class WavUtilsTest {

    @Test
    fun monoWavWriteReadAndStreamingPeaksRoundTrip() {
        val sampleRate = 44100
        val frames = 22050
        val pcm = ShortArray(frames) { i ->
            (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
        }
        val tmp = File.createTempFile("soundcraft_mono_test", ".wav")
        try {
            WavUtils.writeMonoWav16(tmp, sampleRate, pcm, frames)
            assertEquals(44L + frames * 2L, tmp.length())

            val decoded = WavUtils.readWavMono(tmp)
            assertNotNull(decoded)
            assertEquals(sampleRate, decoded!!.sampleRate)
            assertEquals(frames, decoded.monoSamples.size)

            val peaksInMem = WavUtils.computePeaks(decoded.monoSamples, 32)
            val peaksStream = WavUtils.computePeaksFromWavFile(tmp, 32)
            assertEquals(32, peaksInMem.size)
            assertEquals(32, peaksStream.size)
            assertTrue(peaksStream.all { it > 0.4f && it < 0.6f })
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun stereoWavWriteProducesValidHeaderAndSize() {
        val frames = 1024
        val left = FloatArray(frames) { 0.25f }
        val right = FloatArray(frames) { -0.25f }
        val tmp = File.createTempFile("soundcraft_stereo_test", ".wav")
        try {
            WavUtils.writeStereoWav16(tmp, 44100, left, right, frames)
            assertEquals(44L + frames * 4L, tmp.length())
            val decoded = WavUtils.readWavMono(tmp)
            assertNotNull(decoded)
            assertEquals(2, decoded!!.channels)
            assertEquals(frames, decoded.monoSamples.size)
        } finally {
            tmp.delete()
        }
    }
}
