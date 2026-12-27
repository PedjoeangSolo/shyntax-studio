package studio.shyntax.soundcraft

import org.junit.Assert.assertEquals
import org.junit.Test
import studio.shyntax.soundcraft.model.*

class ClipEditingTest {
    @Test
    fun reorderedSlicesKeepSourcePositionsAndLocalAutomation() {
        val fade = listOf(Knot(0f, 0f), Knot(1f, 1f))
        val clip = Clip(name = "Loop", startBeat = 8f, lengthBeats = 4f, colorHex = 0L,
            audioFilePath = "loop.wav", levelCurve = fade, sourceOffset = 1f,
            waveformPeaks = listOf(0.1f, 0.2f, 0.3f, 0.4f))
        val parts = clip.slice(4, listOf(3, 0, 1, 3), 120f)
        assertEquals(listOf(8f, 9f, 10f, 11f), parts.map { it.startBeat })
        assertEquals(listOf(2.5f, 1f, 1.5f, 2.5f), parts.map { it.sourceOffset })
        assertEquals(4, parts.map { it.id }.distinct().size)
        assertEquals(listOf(0.4f), parts.first().waveformPeaks)
        assertEquals(listOf(Knot(0f, 0.75f), Knot(1f, 1f)), parts.first().levelCurve)
        assertEquals(fade, decodeCurve(fade.encodeCurve()))
        assertEquals(emptyList<Knot>(), decodeCurve(""))
    }
}
