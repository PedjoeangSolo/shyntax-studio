package studio.shyntax.soundcraft.nativeengine

import studio.shyntax.soundcraft.model.effectParamSpecs
import studio.shyntax.soundcraft.model.encodeCurve
import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.dbToLinear

/**
 * JNI bridge to the native compiled Rust audio engine (`libshyntax_engine.so`).
 * All real-time synthesis (MiniSynth, SuperSaw, 3xOsc, Drum Rack), FX rack DSP
 * (EQ, Filter, Distortion, Chorus, Compressor, Delay, Reverb), resampling, and
 * offline WAV bounce execute inside compiled Rust.
 */
object RustAudioBridge {
    val isLoaded: Boolean = try {
        System.loadLibrary("shyntax_engine")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    external fun nativeStretch(source: String, dest: String, offset: Float, duration: Float, factor: Float): Boolean
    external fun nativeOpenOutput(rate: Int, frames: Int): Boolean
    external fun nativeSubmitOutput(samples: FloatArray): Int
    external fun nativeCloseOutput()
    external fun nativeInit(sampleRate: Int)
    external fun nativeSyncProject(wire: String)
    external fun nativeSetPlaying(playing: Boolean)
    external fun nativeSeek(beat: Float)
    external fun nativeStopAll()
    external fun nativeNoteOn(channelId: Int, pitch: Int, velocity: Float)
    external fun nativeNoteShort(channelId: Int, pitch: Int, velocity: Float, durationMs: Int)
    external fun nativeNoteOff(channelId: Int, pitch: Int)
    external fun nativeTriggerDrum(channelId: Int, pad: Int, velocity: Float)
    external fun nativeRegisterAudioFile(path: String): Boolean
    external fun nativePreviewAudioFile(path: String): Boolean
    external fun nativeRenderBlock(outInterleaved: FloatArray, frames: Int, metersOut: FloatArray): Int
    external fun nativeBounceWav(
        outputPath: String,
        startBeat: Float,
        endBeat: Float,
        normalize: Boolean,
        reportOut: FloatArray
    ): Boolean

    fun stableId(id: String): Int = id.hashCode() and 0x7FFF_FFFF

    /**
     * Serializes the Kotlin `Session` into the compact line-based wire format
     * parsed directly by `rust-engine/src/engine.rs::parse_project_wire`.
     */
    fun encodeProjectWire(session: Session): String {
        val sb = StringBuilder(2048)
        sb.append("P|")
            .append(session.bpm).append('|')
            .append(session.timeSigNumerator).append('|')
            .append(if (session.loopEnabled) '1' else '0').append('|')
            .append(session.loopStartBeat).append('|')
            .append(session.loopEndBeat).append('|')
            .append(if (session.metronomeEnabled) '1' else '0').append('|')
            .append(session.swing).append('|')
            .append(session.masterVolumeDb).append('|')
            .append(if (session.masterMuted) '1' else '0').append('\n')

        for (t in session.tracks) {
            val cid = stableId(t.id)
            val kind = when (t.type) {
                TrackType.DRUM -> 0
                TrackType.INSTRUMENT -> 1
                TrackType.AUDIO -> 2
            }
            val synthKind = synthKindCode(t.synthPreset)
            sb.append("C|")
                .append(cid).append('|')
                .append(kind).append('|')
                .append(t.volumeDb).append('|')
                .append(t.pan).append('|')
                .append(if (t.muted) '1' else '0').append('|')
                .append(if (t.solo) '1' else '0').append('|')
                .append(t.sendReverb).append('|')
                .append(synthKind).append('|')
                .append(t.synthCutoff).append('|')
                .append(t.synthResonance).append('|')
                .append(t.synthAttack).append('|')
                .append(t.synthRelease).append('|')
                .append(t.synthDetune).append('\n')

            for (ins in t.inserts) {
                val fxKind = effectKindCode(ins.type)
                val (p0, p1, p2) = effectParamTriple(ins.type, ins.params)
                sb.append("F|")
                    .append(stableId(ins.id)).append('|')
                    .append(fxKind).append('|')
                    .append(if (ins.bypassed) '1' else '0').append('|')
                    .append(p0).append('|')
                    .append(p1).append('|')
                    .append(p2).append('\n')
            }

            for (c in t.clips) {
                val hasDrum = c.drumPattern != null
                sb.append("L|")
                    .append(c.startBeat).append('|')
                    .append(c.lengthBeats).append('|')
                    .append(if (c.muted) '1' else '0').append('|')
                    .append(dbToLinear(c.gainDb)).append('|')
                    .append(if (hasDrum) '1' else '0').append('|')
                if (c.drumPattern != null) {
                    for (r in 0..7) {
                        var mask = 0
                        for (s in 0..15) {
                            if (c.drumPattern.isActive(r, s)) mask = mask or (1 shl s)
                        }
                        if (r > 0) sb.append(',')
                        sb.append(mask)
                    }
                } else {
                    sb.append("0,0,0,0,0,0,0,0")
                }
                sb.append('|')
                sb.append((c.audioFilePath ?: "").replace('|', '_'))
                    .append('|').append(c.sourceOffset)
                    .append('|').append(c.levelCurve.encodeCurve())
                    .append('|').append(c.panCurve.encodeCurve())
                sb.append('\n')

                for (n in c.notes) {
                    sb.append("N|")
                        .append(n.pitch).append('|')
                        .append(n.startBeat).append('|')
                        .append(n.durationBeats).append('|')
                        .append((n.velocity / 127f).coerceIn(0.05f, 1f)).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private fun synthKindCode(preset: SynthPreset): Int = when (preset) {
        SynthPreset.MINISYNTH -> 0
        SynthPreset.SUPERSAW -> 1
        SynthPreset.THREE_X_OSC -> 2
        SynthPreset.SUB_BASS -> 3
        SynthPreset.WARM_PAD -> 4
        SynthPreset.PLUCK -> 5
        SynthPreset.FM_BELL -> 6
        SynthPreset.ANALOG_BRASS -> 7
        SynthPreset.LUSH_STRINGS -> 8
        SynthPreset.RETRO_SQUARE -> 9
    }

    private fun effectKindCode(type: EffectType): Int = when (type) {
        EffectType.EQ_3BAND -> 0
        EffectType.FILTER -> 1
        EffectType.SATURATOR -> 2
        EffectType.CHORUS -> 3
        EffectType.COMPRESSOR -> 4
        EffectType.DELAY -> 5
        EffectType.REVERB -> 6
        EffectType.FLANGER -> 7
        EffectType.PHASER -> 8
        EffectType.TREMOLO -> 9
        EffectType.SPREADER -> 10
    }

    private fun effectParamTriple(type: EffectType, params: Map<String, Float>): Triple<Float, Float, Float> = when (type) {
        EffectType.FLANGER, EffectType.PHASER, EffectType.TREMOLO, EffectType.SPREADER -> {
            val (first, second, mix) = effectParamSpecs(type).map { params[it.key] ?: it.defaultValue }
            Triple(first, second, mix)
        }
        EffectType.EQ_3BAND -> Triple(params["low"] ?: 0f, params["mid"] ?: 0f, params["high"] ?: 0f)
        EffectType.FILTER -> Triple(params["cutoff"] ?: 2400f, params["resonance"] ?: 0.25f, params["mode"] ?: 0f)
        EffectType.SATURATOR -> Triple(params["drive"] ?: 25f, params["tone"] ?: 20f, params["mix"] ?: 50f)
        EffectType.CHORUS -> Triple(params["rate"] ?: 1.2f, params["depth"] ?: 45f, params["mix"] ?: 35f)
        EffectType.COMPRESSOR -> Triple(params["threshold"] ?: -14f, params["ratio"] ?: 4f, params["makeup"] ?: 3f)
        EffectType.DELAY -> Triple(params["time"] ?: 333f, params["feedback"] ?: 35f, params["mix"] ?: 25f)
        EffectType.REVERB -> Triple(params["size"] ?: 55f, params["damping"] ?: 40f, params["mix"] ?: 28f)
    }
}
