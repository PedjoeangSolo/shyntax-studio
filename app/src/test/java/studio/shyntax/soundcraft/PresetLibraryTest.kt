package studio.shyntax.soundcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.shyntax.soundcraft.model.PresetLibrary
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.effectParamSpecs

class PresetLibraryTest {

    @Test
    fun synthPresetsHaveExpectedCountAndUniqueLabels() {
        val presets = SynthPreset.entries
        assertEquals(10, presets.size)
        assertEquals(presets.size, presets.map { it.label }.toSet().size)
    }

    @Test
    fun fxChainPresetsContainValidInsertParams() {
        val presets = PresetLibrary.fxChainPresets
        assertEquals(7, presets.size)
        presets.forEach { preset ->
            assertTrue("Preset ${preset.name} must have inserts", preset.inserts.isNotEmpty())
            preset.inserts.forEach { ins ->
                val specs = effectParamSpecs(ins.type)
                specs.forEach { spec ->
                    val v = ins.params[spec.key] ?: spec.defaultValue
                    assertTrue(
                        "${preset.name}/${ins.type}/${spec.key}=$v out of [${spec.min}, ${spec.max}]",
                        v in spec.min..spec.max
                    )
                }
            }
        }
    }
}
