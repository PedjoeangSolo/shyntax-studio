package studio.shyntax.soundcraft.model

data class FxChainPreset(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val inserts: List<PluginInsert>
)

object PresetLibrary {
    val fxChainPresets: List<FxChainPreset> = listOf(
        FxChainPreset(
            id = "fx-orbit",
            name = "Orbit",
            category = "Motion",
            description = "Sapuan phaser dengan tremolo lembut dan stereo lebar",
            inserts = listOf(
                PluginInsert(type = EffectType.PHASER, params = mapOf("rate" to 0.35f, "depth" to 75f, "mix" to 45f)),
                PluginInsert(type = EffectType.TREMOLO, params = mapOf("rate" to 4f, "depth" to 35f, "mix" to 80f)),
                PluginInsert(type = EffectType.SPREADER, params = mapOf("delay" to 10f, "width" to 50f, "mix" to 60f))
            )
        ),
        FxChainPreset(
            id = "fx-vocal-air",
            name = "Vocal Air",
            category = "Vocal",
            description = "EQ cerah + kompresi halus + reverb plate",
            inserts = listOf(
                PluginInsert(type = EffectType.EQ_3BAND, params = mapOf("low" to -4f, "mid" to 1.5f, "high" to 3.5f)),
                PluginInsert(type = EffectType.COMPRESSOR, params = mapOf("threshold" to -16f, "ratio" to 3.2f, "makeup" to 3.5f)),
                PluginInsert(type = EffectType.REVERB, params = mapOf("size" to 58f, "damping" to 42f, "mix" to 24f))
            )
        ),
        FxChainPreset(
            id = "fx-punchy-drums",
            name = "Punchy Drums",
            category = "Drums",
            description = "Kompresor cepat + saturasi hangat + boost low/high",
            inserts = listOf(
                PluginInsert(type = EffectType.COMPRESSOR, params = mapOf("threshold" to -14f, "ratio" to 4.5f, "makeup" to 4f)),
                PluginInsert(type = EffectType.SATURATOR, params = mapOf("drive" to 32f, "mix" to 38f)),
                PluginInsert(type = EffectType.EQ_3BAND, params = mapOf("low" to 2.5f, "mid" to -1.5f, "high" to 2.0f))
            )
        ),
        FxChainPreset(
            id = "fx-warm-bass",
            name = "Warm Bass",
            category = "Bass",
            description = "Sub padat dengan harmonik saturator",
            inserts = listOf(
                PluginInsert(type = EffectType.EQ_3BAND, params = mapOf("low" to 3.5f, "mid" to 1.0f, "high" to -3.0f)),
                PluginInsert(type = EffectType.SATURATOR, params = mapOf("drive" to 40f, "mix" to 45f)),
                PluginInsert(type = EffectType.COMPRESSOR, params = mapOf("threshold" to -15f, "ratio" to 4.0f, "makeup" to 2.5f))
            )
        ),
        FxChainPreset(
            id = "fx-dreamy-space",
            name = "Dreamy Space",
            category = "Synth",
            description = "Delay stereo lembut + reverb luas",
            inserts = listOf(
                PluginInsert(type = EffectType.DELAY, params = mapOf("time" to 375f, "feedback" to 48f, "mix" to 32f)),
                PluginInsert(type = EffectType.REVERB, params = mapOf("size" to 82f, "damping" to 30f, "mix" to 44f))
            )
        ),
        FxChainPreset(
            id = "fx-lofi-tape",
            name = "Lo-Fi Tape",
            category = "Creative",
            description = "Rolloff high + saturasi kaset + gema pendek",
            inserts = listOf(
                PluginInsert(type = EffectType.EQ_3BAND, params = mapOf("low" to 1.5f, "mid" to 2.0f, "high" to -6.5f)),
                PluginInsert(type = EffectType.SATURATOR, params = mapOf("drive" to 48f, "mix" to 52f)),
                PluginInsert(type = EffectType.DELAY, params = mapOf("time" to 210f, "feedback" to 28f, "mix" to 18f))
            )
        ),
        FxChainPreset(
            id = "fx-master-glue",
            name = "Master Glue",
            category = "Mix",
            description = "Kontrol dinamika ringan untuk bus/channel",
            inserts = listOf(
                PluginInsert(type = EffectType.EQ_3BAND, params = mapOf("low" to 1.0f, "mid" to 0f, "high" to 1.5f)),
                PluginInsert(type = EffectType.COMPRESSOR, params = mapOf("threshold" to -12f, "ratio" to 2.2f, "makeup" to 2.0f)),
                PluginInsert(type = EffectType.SATURATOR, params = mapOf("drive" to 12f, "mix" to 18f))
            )
        )
    )
}
