package studio.shyntax.soundcraft.audio

import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.midiToFreq
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Polyphonic subtractive/FM synthesizer voice pool.
 */
class SynthVoicePool(private val sampleRate: Float, maxVoices: Int = 24) {
    private class Voice {
        var active = false
        var pitch = 60
        var trackId = ""
        var preset = SynthPreset.SUBTRACTIVE_LEAD
        var phase = 0.0
        var phase2 = 0.0
        var freq = 440.0
        var velocity = 0.8f
        var env = 0f
        var stage = 0 // 0=attack, 1=decay, 2=sustain, 3=release
        var filterLp = 0f
        var remainingSamples = 0
        var infiniteHold = false
    }

    private val voices = Array(maxVoices) { Voice() }

    fun triggerNote(
        trackId: String,
        pitch: Int,
        preset: SynthPreset,
        velocity: Int,
        durationSamples: Int,
        infiniteHold: Boolean = false
    ) {
        var target = voices.firstOrNull { !it.active }
        if (target == null) {
            target = voices.minByOrNull { it.env } ?: voices[0]
        }
        target.apply {
            active = true
            this.pitch = pitch
            this.trackId = trackId
            this.preset = preset
            phase = 0.0
            phase2 = 0.0
            freq = midiToFreq(pitch).toDouble()
            this.velocity = (velocity / 127f).coerceIn(0.05f, 1f)
            env = 0f
            stage = 0
            filterLp = 0f
            this.remainingSamples = durationSamples.coerceAtLeast((sampleRate * 0.04f).toInt())
            this.infiniteHold = infiniteHold
        }
    }

    fun releaseNote(trackId: String, pitch: Int) {
        for (v in voices) {
            if (v.active && v.trackId == trackId && v.pitch == pitch && v.stage < 3) {
                v.stage = 3
                v.infiniteHold = false
            }
        }
    }

    fun stopAll() {
        for (v in voices) {
            v.active = false
            v.env = 0f
        }
    }

    fun renderTrack(trackId: String, left: FloatArray, right: FloatArray, frames: Int) {
        for (v in voices) {
            if (!v.active || v.trackId != trackId) continue
            val (attackS, decayS, sustainLvl, releaseS, gain, cutoff) = presetParams(v.preset)
            val atkStep = 1f / (attackS * sampleRate).coerceAtLeast(1f)
            val decStep = (1f - sustainLvl) / (decayS * sampleRate).coerceAtLeast(1f)
            val relStep = 1f / (releaseS * sampleRate).coerceAtLeast(1f)
            val inc1 = v.freq / sampleRate
            val inc2 = (v.freq * if (v.preset == SynthPreset.FM_BELL) 2.0 else 1.006) / sampleRate

            for (i in 0 until frames) {
                if (!v.infiniteHold && v.stage < 3) {
                    v.remainingSamples--
                    if (v.remainingSamples <= 0) v.stage = 3
                }
                when (v.stage) {
                    0 -> {
                        v.env += atkStep
                        if (v.env >= 1f) {
                            v.env = 1f
                            v.stage = 1
                        }
                    }
                    1 -> {
                        v.env -= decStep
                        if (v.env <= sustainLvl) {
                            v.env = sustainLvl
                            v.stage = 2
                        }
                    }
                    2 -> {
                        // Sustain
                    }
                    3 -> {
                        v.env -= relStep
                        if (v.env <= 0.0008f) {
                            v.env = 0f
                            v.active = false
                            break
                        }
                    }
                }

                val p1 = v.phase
                val p2 = v.phase2
                val raw = when (v.preset) {
                    SynthPreset.SUB_BASS -> {
                        val sine = sin(2.0 * PI * p1).toFloat()
                        val tri = (4.0 * abs(p1 - 0.5) - 1.0).toFloat()
                        sine * 0.78f + tri * 0.22f
                    }
                    SynthPreset.WARM_PAD -> {
                        val saw1 = (2.0 * p1 - 1.0).toFloat()
                        val saw2 = (2.0 * p2 - 1.0).toFloat()
                        val sine = sin(2.0 * PI * p1 * 0.5).toFloat()
                        (saw1 + saw2) * 0.32f + sine * 0.2f
                    }
                    SynthPreset.SUBTRACTIVE_LEAD -> {
                        val saw = (2.0 * p1 - 1.0).toFloat()
                        val sqr = if (p2 < 0.5) 1f else -1f
                        saw * 0.6f + sqr * 0.3f
                    }
                    SynthPreset.PLUCK -> {
                        val saw = (2.0 * p1 - 1.0).toFloat()
                        val tri = (4.0 * abs(p2 - 0.5) - 1.0).toFloat()
                        saw * 0.55f + tri * 0.45f
                    }
                    SynthPreset.FM_BELL -> {
                        val mod = sin(2.0 * PI * p2) * (1.8 * v.env)
                        sin(2.0 * PI * p1 + mod).toFloat()
                    }
                    SynthPreset.ANALOG_BRASS -> {
                        val saw1 = (2.0 * p1 - 1.0).toFloat()
                        val saw2 = (2.0 * ((p2 * 1.008) % 1.0) - 1.0).toFloat()
                        (saw1 + saw2) * 0.44f
                    }
                    SynthPreset.LUSH_STRINGS -> {
                        val saw1 = (2.0 * p1 - 1.0).toFloat()
                        val saw2 = (2.0 * p2 - 1.0).toFloat()
                        val sub = sin(2.0 * PI * p1 * 0.5).toFloat()
                        (saw1 * 0.34f + saw2 * 0.34f + sub * 0.22f)
                    }
                    SynthPreset.DEEP_808 -> {
                        val sine = sin(2.0 * PI * p1).toFloat()
                        val harm = sin(4.0 * PI * p1).toFloat() * 0.16f
                        (sine + harm) * 0.9f
                    }
                    SynthPreset.LOFI_KEYS -> {
                        val sine = sin(2.0 * PI * p1).toFloat()
                        val tri = (4.0 * abs(p2 - 0.5) - 1.0).toFloat()
                        sine * 0.65f + tri * 0.35f
                    }
                    SynthPreset.RETRO_SQUARE -> {
                        val sq1 = if (p1 < 0.5) 1f else -1f
                        val sq2 = if (p2 < 0.25) 1f else -1f
                        sq1 * 0.55f + sq2 * 0.28f
                    }
                }

                // Simple one-pole low-pass filter modulated by envelope
                val alpha = (cutoff * (0.35f + 0.65f * v.env)).coerceIn(0.02f, 0.95f)
                v.filterLp += alpha * (raw - v.filterLp)
                val sample = v.filterLp * v.env * v.velocity * gain

                left[i] += sample * 0.96f
                right[i] += sample * 1.04f

                v.phase = (p1 + inc1) % 1.0
                v.phase2 = (p2 + inc2) % 1.0
            }
        }
    }

    private data class PresetParams(
        val attackS: Float,
        val decayS: Float,
        val sustain: Float,
        val releaseS: Float,
        val gain: Float,
        val cutoff: Float
    )

    private fun presetParams(preset: SynthPreset): PresetParams = when (preset) {
        SynthPreset.SUBTRACTIVE_LEAD -> PresetParams(0.008f, 0.14f, 0.55f, 0.18f, 0.28f, 0.48f)
        SynthPreset.WARM_PAD -> PresetParams(0.28f, 0.45f, 0.72f, 0.65f, 0.18f, 0.16f)
        SynthPreset.SUB_BASS -> PresetParams(0.006f, 0.12f, 0.75f, 0.14f, 0.36f, 0.22f)
        SynthPreset.PLUCK -> PresetParams(0.004f, 0.18f, 0.12f, 0.24f, 0.32f, 0.55f)
        SynthPreset.FM_BELL -> PresetParams(0.003f, 0.55f, 0.08f, 0.60f, 0.26f, 0.70f)
        SynthPreset.ANALOG_BRASS -> PresetParams(0.045f, 0.18f, 0.68f, 0.25f, 0.24f, 0.38f)
        SynthPreset.LUSH_STRINGS -> PresetParams(0.36f, 0.50f, 0.78f, 0.72f, 0.17f, 0.20f)
        SynthPreset.DEEP_808 -> PresetParams(0.004f, 0.38f, 0.55f, 0.35f, 0.40f, 0.18f)
        SynthPreset.LOFI_KEYS -> PresetParams(0.012f, 0.32f, 0.42f, 0.36f, 0.28f, 0.26f)
        SynthPreset.RETRO_SQUARE -> PresetParams(0.005f, 0.16f, 0.48f, 0.14f, 0.23f, 0.42f)
    }
}

/**
 * 8-voice synthesized drum kit (Kick, Snare, Clap, CHH, OHH, Low Tom, High Tom, Crash),
 * isolated per trackId so multiple drum tracks never interfere or double-advance.
 */
class DrumSynthPool(private val sampleRate: Float) {
    private class DrumVoice {
        var active = false
        var trackId = ""
        var pad = DrumPadInfo.KICK
        var phase = 0.0
        var t = 0f
        var maxT = 0.5f
        var velocity = 1f
        var noiseLp = 0f
    }

    private val voices = Array(24) { DrumVoice() }

    fun trigger(trackId: String, pad: DrumPadInfo, velocity: Float = 1f) {
        val v = voices.firstOrNull { !it.active } ?: voices.maxByOrNull { it.t } ?: voices[0]
        v.active = true
        v.trackId = trackId
        v.pad = pad
        v.phase = 0.0
        v.t = 0f
        v.velocity = velocity.coerceIn(0.1f, 1f)
        v.noiseLp = 0f
        v.maxT = when (pad) {
            DrumPadInfo.KICK -> 0.42f
            DrumPadInfo.SNARE -> 0.24f
            DrumPadInfo.CLAP -> 0.22f
            DrumPadInfo.CLOSED_HAT -> 0.07f
            DrumPadInfo.OPEN_HAT -> 0.32f
            DrumPadInfo.LOW_TOM -> 0.35f
            DrumPadInfo.HIGH_TOM -> 0.28f
            DrumPadInfo.CRASH -> 0.85f
        }
    }

    fun stopAll() {
        for (v in voices) v.active = false
    }

    fun renderTrack(trackId: String, left: FloatArray, right: FloatArray, frames: Int) {
        val dt = 1f / sampleRate
        for (v in voices) {
            if (!v.active || v.trackId != trackId) continue
            for (i in 0 until frames) {
                val t = v.t
                if (t >= v.maxT) {
                    v.active = false
                    break
                }
                val noise = Random.nextFloat() * 2f - 1f
                val s = when (v.pad) {
                    DrumPadInfo.KICK -> {
                        val freq = 48.0 + 135.0 * exp(-t * 28.0)
                        v.phase += freq / sampleRate
                        val env = exp(-t * 9.5f)
                        sin(2.0 * PI * v.phase).toFloat() * env * 0.92f
                    }
                    DrumPadInfo.SNARE -> {
                        v.phase += 185.0 / sampleRate
                        val tone = sin(2.0 * PI * v.phase).toFloat() * exp(-t * 22f)
                        val body = noise * exp(-t * 14f)
                        (tone * 0.45f + body * 0.55f) * 0.65f
                    }
                    DrumPadInfo.CLAP -> {
                        val burst = if (t < 0.032f) ((sin(t * 290f) > 0f).let { if (it) 1f else 0.25f }) else 1f
                        v.noiseLp += 0.38f * (noise - v.noiseLp)
                        val hp = noise - v.noiseLp * 0.5f
                        hp * exp(-t * 16f) * burst * 0.52f
                    }
                    DrumPadInfo.CLOSED_HAT -> {
                        v.noiseLp += 0.55f * (noise - v.noiseLp)
                        (noise - v.noiseLp) * exp(-t * 58f) * 0.42f
                    }
                    DrumPadInfo.OPEN_HAT -> {
                        v.noiseLp += 0.45f * (noise - v.noiseLp)
                        (noise - v.noiseLp) * exp(-t * 10f) * 0.36f
                    }
                    DrumPadInfo.LOW_TOM -> {
                        val freq = 82.0 + 70.0 * exp(-t * 18.0)
                        v.phase += freq / sampleRate
                        sin(2.0 * PI * v.phase).toFloat() * exp(-t * 9f) * 0.68f
                    }
                    DrumPadInfo.HIGH_TOM -> {
                        val freq = 148.0 + 90.0 * exp(-t * 20.0)
                        v.phase += freq / sampleRate
                        sin(2.0 * PI * v.phase).toFloat() * exp(-t * 11f) * 0.62f
                    }
                    DrumPadInfo.CRASH -> {
                        v.noiseLp += 0.25f * (noise - v.noiseLp)
                        (noise - v.noiseLp * 0.7f) * exp(-t * 3.8f) * 0.34f
                    }
                }
                val pan = when (v.pad) {
                    DrumPadInfo.CLOSED_HAT, DrumPadInfo.OPEN_HAT -> 0.22f
                    DrumPadInfo.LOW_TOM -> -0.25f
                    DrumPadInfo.HIGH_TOM -> 0.28f
                    DrumPadInfo.CRASH -> -0.30f
                    else -> 0f
                }
                val gL = (1f - pan).coerceIn(0.4f, 1.1f) * v.velocity
                val gR = (1f + pan).coerceIn(0.4f, 1.1f) * v.velocity
                left[i] += s * gL
                right[i] += s * gR
                v.t += dt
            }
        }
    }
}

/**
 * Crisp metronome click generator (accented beat 1).
 */
class MetronomeVoice(private val sampleRate: Float) {
    private var active = false
    private var phase = 0.0
    private var t = 0f
    private var freq = 1000.0

    fun trigger(accent: Boolean) {
        active = true
        phase = 0.0
        t = 0f
        freq = if (accent) 1320.0 else 880.0
    }

    fun render(left: FloatArray, right: FloatArray, frames: Int) {
        if (!active) return
        val dt = 1f / sampleRate
        for (i in 0 until frames) {
            if (t > 0.045f) {
                active = false
                break
            }
            phase += freq / sampleRate
            val s = sin(2.0 * PI * phase).toFloat() * exp(-t * 85f) * 0.35f
            left[i] += s
            right[i] += s
            t += dt
        }
    }
}
