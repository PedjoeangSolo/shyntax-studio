package studio.shyntax.soundcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.shyntax.soundcraft.model.DemoSessionFactory
import studio.shyntax.soundcraft.model.DrumPattern
import studio.shyntax.soundcraft.model.dbToLinear
import studio.shyntax.soundcraft.model.formatBarsBeats
import studio.shyntax.soundcraft.model.formatMinSecs
import studio.shyntax.soundcraft.model.isBlackKey
import studio.shyntax.soundcraft.model.linearToDb
import studio.shyntax.soundcraft.model.midiNoteName
import studio.shyntax.soundcraft.model.midiToFreq

class SessionModelsTest {

    @Test
    fun dbAndLinearRoundTrip() {
        assertEquals(1f, dbToLinear(0f), 0.001f)
        assertEquals(0f, dbToLinear(-60f), 0.0001f)
        assertEquals(0f, linearToDb(1f), 0.01f)
        assertEquals(-6f, linearToDb(dbToLinear(-6f)), 0.01f)
    }

    @Test
    fun midiHelpersWorkCorrectly() {
        assertEquals(440f, midiToFreq(69), 0.01f)
        assertEquals("C4", midiNoteName(60))
        assertEquals("A4", midiNoteName(69))
        assertTrue(isBlackKey(61)) // C#4
        assertFalse(isBlackKey(60)) // C4
    }

    @Test
    fun transportFormattersMatchExpectedBarsAndTime() {
        assertEquals("01|1|000", formatBarsBeats(0f, 4))
        assertEquals("02|1|000", formatBarsBeats(4f, 4))
        assertEquals("00:01.00", formatMinSecs(2f, 120f))
    }

    @Test
    fun drumPatternToggleIsImmutable() {
        val empty = DrumPattern.empty()
        val toggled = empty.toggle(row = 0, step = 4)
        assertFalse(empty.isActive(0, 4))
        assertTrue(toggled.isActive(0, 4))
        assertFalse(toggled.toggle(0, 4).isActive(0, 4))
    }

    @Test
    fun allDemoSessionsAreValid() {
        val demos = listOf(
            DemoSessionFactory.create(),
            DemoSessionFactory.createLoFiDemo(),
            DemoSessionFactory.createHouseDemo()
        )
        demos.forEach { session ->
            assertTrue("${session.name} must have tracks", session.tracks.isNotEmpty())
            assertTrue("${session.name} BPM in range", session.bpm in 60f..200f)
            assertTrue("${session.name} must have markers", session.markers.isNotEmpty())
        }
    }
}
