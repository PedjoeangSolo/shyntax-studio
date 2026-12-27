package studio.shyntax.soundcraft.audio

import studio.shyntax.soundcraft.model.EffectType
import studio.shyntax.soundcraft.model.PluginInsert
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Simple stereo biquad filter for EQ shelves and peaks.
 */
class StereoBiquad {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    private var x1L = 0f
    private var x2L = 0f
    private var y1L = 0f
    private var y2L = 0f

    private var x1R = 0f
    private var x2R = 0f
    private var y1R = 0f
    private var y2R = 0f

    fun setLowShelf(sampleRate: Float, freqHz: Float, gainDb: Float) {
        val a = 10f.pow(gainDb / 40f)
        val w0 = (2.0 * PI * freqHz / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / sqrt(2f)
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha
        val a0 = (a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha)) / a0
        b1 = (2f * a * ((a - 1f) - (a + 1f) * cosW0)) / a0
        b2 = (a * ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha)) / a0
        a1 = (-2f * ((a - 1f) + (a + 1f) * cosW0)) / a0
        a2 = ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha) / a0
    }

    fun setHighShelf(sampleRate: Float, freqHz: Float, gainDb: Float) {
        val a = 10f.pow(gainDb / 40f)
        val w0 = (2.0 * PI * freqHz / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / sqrt(2f)
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha
        val a0 = (a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha)) / a0
        b1 = (-2f * a * ((a - 1f) + (a + 1f) * cosW0)) / a0
        b2 = (a * ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha)) / a0
        a1 = (2f * ((a - 1f) - (a + 1f) * cosW0)) / a0
        a2 = ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha) / a0
    }

    fun setPeaking(sampleRate: Float, freqHz: Float, q: Float, gainDb: Float) {
        val a = 10f.pow(gainDb / 40f)
        val w0 = (2.0 * PI * freqHz / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2f * q)
        val a0 = 1f + alpha / a
        b0 = (1f + alpha * a) / a0
        b1 = (-2f * cosW0) / a0
        b2 = (1f - alpha * a) / a0
        a1 = (-2f * cosW0) / a0
        a2 = (1f - alpha / a) / a0
    }

    fun processBlock(left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            val xl = left[i]
            val yl = b0 * xl + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
            x2L = x1L; x1L = xl; y2L = y1L; y1L = if (yl.isFinite()) yl else 0f
            left[i] = y1L

            val xr = right[i]
            val yr = b0 * xr + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
            x2R = x1R; x1R = xr; y2R = y1R; y1R = if (yr.isFinite()) yr else 0f
            right[i] = y1R
        }
    }

    fun reset() {
        x1L = 0f; x2L = 0f; y1L = 0f; y2L = 0f
        x1R = 0f; x2R = 0f; y1R = 0f; y2R = 0f
    }
}

class ThreeBandEqDsp(private val sampleRate: Float) {
    private val low = StereoBiquad()
    private val mid = StereoBiquad()
    private val high = StereoBiquad()
    private var lastLow = Float.NaN
    private var lastMid = Float.NaN
    private var lastHigh = Float.NaN

    fun process(left: FloatArray, right: FloatArray, frames: Int, lowDb: Float, midDb: Float, highDb: Float) {
        if (lowDb != lastLow) {
            low.setLowShelf(sampleRate, 180f, lowDb)
            lastLow = lowDb
        }
        if (midDb != lastMid) {
            mid.setPeaking(sampleRate, 1100f, 1.0f, midDb)
            lastMid = midDb
        }
        if (highDb != lastHigh) {
            high.setHighShelf(sampleRate, 4800f, highDb)
            lastHigh = highDb
        }
        if (abs(lowDb) > 0.05f) low.processBlock(left, right, frames)
        if (abs(midDb) > 0.05f) mid.processBlock(left, right, frames)
        if (abs(highDb) > 0.05f) high.processBlock(left, right, frames)
    }
}

class CompressorDsp(private val sampleRate: Float) {
    private var env = 0f
    private val attackCoef = exp(-1f / (0.008f * sampleRate))
    private val releaseCoef = exp(-1f / (0.110f * sampleRate))

    fun process(left: FloatArray, right: FloatArray, frames: Int, thresholdDb: Float, ratio: Float, makeupDb: Float) {
        val thresholdLin = 10f.pow(thresholdDb / 20f).coerceAtLeast(0.001f)
        val makeupLin = 10f.pow(makeupDb / 20f)
        val invRatio = 1f / ratio.coerceAtLeast(1f)
        for (i in 0 until frames) {
            val peak = maxOf(abs(left[i]), abs(right[i]))
            env = if (peak > env) {
                attackCoef * env + (1f - attackCoef) * peak
            } else {
                releaseCoef * env + (1f - releaseCoef) * peak
            }
            val gain = if (env > thresholdLin) {
                val envDb = 20f * kotlin.math.log10(env)
                val overDb = envDb - thresholdDb
                val reducedDb = overDb * (1f - invRatio)
                10f.pow(-reducedDb / 20f)
            } else {
                1f
            }
            val total = gain * makeupLin
            left[i] *= total
            right[i] *= total
        }
    }
}

class SaturatorDsp {
    fun process(left: FloatArray, right: FloatArray, frames: Int, drivePct: Float, mixPct: Float) {
        val drive = 1f + (drivePct / 100f) * 8f
        val wet = (mixPct / 100f).coerceIn(0f, 1f)
        val dry = 1f - wet
        val norm = 1f / tanh(drive).coerceAtLeast(0.2f)
        for (i in 0 until frames) {
            val wl = tanh(left[i] * drive) * norm
            val wr = tanh(right[i] * drive) * norm
            left[i] = left[i] * dry + wl * wet
            right[i] = right[i] * dry + wr * wet
        }
    }
}

class StereoDelayDsp(private val sampleRate: Float) {
    private val maxSamples = (sampleRate * 1.0f).toInt().coerceAtLeast(1024)
    private val bufL = FloatArray(maxSamples)
    private val bufR = FloatArray(maxSamples)
    private var writePos = 0
    private var dampL = 0f
    private var dampR = 0f

    fun process(left: FloatArray, right: FloatArray, frames: Int, timeMs: Float, feedbackPct: Float, mixPct: Float) {
        val delaySamples = ((timeMs / 1000f) * sampleRate).toInt().coerceIn(32, maxSamples - 1)
        val fb = (feedbackPct / 100f).coerceIn(0f, 0.88f)
        val wet = (mixPct / 100f).coerceIn(0f, 1f)
        val dry = 1f - wet * 0.45f
        for (i in 0 until frames) {
            val readPos = (writePos - delaySamples + maxSamples) % maxSamples
            val dL = bufL[readPos]
            val dR = bufR[readPos]
            dampL = dampL * 0.35f + dL * 0.65f
            dampR = dampR * 0.35f + dR * 0.65f
            bufL[writePos] = (left[i] + dampR * fb).coerceIn(-2f, 2f)
            bufR[writePos] = (right[i] + dampL * fb).coerceIn(-2f, 2f)
            left[i] = left[i] * dry + dampL * wet
            right[i] = right[i] * dry + dampR * wet
            writePos = (writePos + 1) % maxSamples
        }
    }
}

/**
 * Lightweight stereo Schroeder/Freeverb-inspired algorithmic reverb.
 */
class PlateReverbDsp(sampleRate: Float) {
    private val scale = sampleRate / 44100f
    private val combLengthsL = intArrayOf(1116, 1188, 1277, 1356).map { (it * scale).toInt().coerceAtLeast(16) }
    private val combLengthsR = intArrayOf(1139, 1211, 1300, 1379).map { (it * scale).toInt().coerceAtLeast(16) }
    private val combsL = Array(combLengthsL.size) { FloatArray(combLengthsL[it]) }
    private val combsR = Array(combLengthsR.size) { FloatArray(combLengthsR[it]) }
    private val combIdxL = IntArray(combLengthsL.size)
    private val combIdxR = IntArray(combLengthsR.size)
    private val combLpL = FloatArray(combLengthsL.size)
    private val combLpR = FloatArray(combLengthsR.size)

    private val apLengthsL = intArrayOf(556, 441).map { (it * scale).toInt().coerceAtLeast(16) }
    private val apLengthsR = intArrayOf(579, 464).map { (it * scale).toInt().coerceAtLeast(16) }
    private val apsL = Array(apLengthsL.size) { FloatArray(apLengthsL[it]) }
    private val apsR = Array(apLengthsR.size) { FloatArray(apLengthsR[it]) }
    private val apIdxL = IntArray(apLengthsL.size)
    private val apIdxR = IntArray(apLengthsR.size)

    fun process(left: FloatArray, right: FloatArray, frames: Int, sizePct: Float, dampingPct: Float, mixPct: Float) {
        val feedback = 0.62f + (sizePct / 100f).coerceIn(0f, 1f) * 0.28f
        val damp = (dampingPct / 100f).coerceIn(0f, 0.9f) * 0.6f
        val wet = (mixPct / 100f).coerceIn(0f, 1f)
        val dry = 1f - wet * 0.35f

        for (i in 0 until frames) {
            val input = (left[i] + right[i]) * 0.035f
            var outL = 0f
            var outR = 0f

            for (c in combsL.indices) {
                val bufL = combsL[c]
                val idxL = combIdxL[c]
                val yL = bufL[idxL]
                combLpL[c] = yL * (1f - damp) + combLpL[c] * damp
                bufL[idxL] = (input + combLpL[c] * feedback).coerceIn(-4f, 4f)
                combIdxL[c] = (idxL + 1) % bufL.size
                outL += yL

                val bufR = combsR[c]
                val idxR = combIdxR[c]
                val yR = bufR[idxR]
                combLpR[c] = yR * (1f - damp) + combLpR[c] * damp
                bufR[idxR] = (input + combLpR[c] * feedback).coerceIn(-4f, 4f)
                combIdxR[c] = (idxR + 1) % bufR.size
                outR += yR
            }

            for (a in apsL.indices) {
                val bufL = apsL[a]
                val idxL = apIdxL[a]
                val bL = bufL[idxL]
                val yL = -outL + bL
                bufL[idxL] = outL + bL * 0.5f
                apIdxL[a] = (idxL + 1) % bufL.size
                outL = yL

                val bufR = apsR[a]
                val idxR = apIdxR[a]
                val bR = bufR[idxR]
                val yR = -outR + bR
                bufR[idxR] = outR + bR * 0.5f
                apIdxR[a] = (idxR + 1) % bufR.size
                outR = yR
            }

            left[i] = left[i] * dry + outL * wet * 2.2f
            right[i] = right[i] * dry + outR * wet * 2.2f
        }
    }
}

/**
 * Holds persistent DSP state per plugin insert ID so multiple inserts of the same type
 * on a single track maintain independent filter/delay/reverb buffers without zipper noise.
 */
class TrackFxChain(private val sampleRate: Float) {
    private val eqMap = HashMap<String, ThreeBandEqDsp>()
    private val compMap = HashMap<String, CompressorDsp>()
    private val sat = SaturatorDsp()
    private val delayMap = HashMap<String, StereoDelayDsp>()
    private val reverbMap = HashMap<String, PlateReverbDsp>()

    fun process(inserts: List<PluginInsert>, left: FloatArray, right: FloatArray, frames: Int) {
        if (inserts.isEmpty()) return
        val activeIds = inserts.mapTo(HashSet(inserts.size)) { it.id }
        eqMap.keys.retainAll(activeIds)
        compMap.keys.retainAll(activeIds)
        delayMap.keys.retainAll(activeIds)
        reverbMap.keys.retainAll(activeIds)

        for (ins in inserts) {
            if (ins.bypassed) continue
            when (ins.type) {
                EffectType.EQ_3BAND -> eqMap.getOrPut(ins.id) { ThreeBandEqDsp(sampleRate) }.process(
                    left, right, frames,
                    ins.params["low"] ?: 0f,
                    ins.params["mid"] ?: 0f,
                    ins.params["high"] ?: 0f
                )
                EffectType.FILTER, EffectType.CHORUS, EffectType.FLANGER,
                EffectType.PHASER, EffectType.TREMOLO, EffectType.SPREADER -> Unit // Executed natively inside Rust shyntax_engine
                EffectType.COMPRESSOR -> compMap.getOrPut(ins.id) { CompressorDsp(sampleRate) }.process(
                    left, right, frames,
                    ins.params["threshold"] ?: -14f,
                    ins.params["ratio"] ?: 4f,
                    ins.params["makeup"] ?: 3f
                )
                EffectType.SATURATOR -> sat.process(
                    left, right, frames,
                    ins.params["drive"] ?: 25f,
                    ins.params["mix"] ?: 50f
                )
                EffectType.DELAY -> delayMap.getOrPut(ins.id) { StereoDelayDsp(sampleRate) }.process(
                    left, right, frames,
                    ins.params["time"] ?: 333f,
                    ins.params["feedback"] ?: 35f,
                    ins.params["mix"] ?: 25f
                )
                EffectType.REVERB -> reverbMap.getOrPut(ins.id) { PlateReverbDsp(sampleRate) }.process(
                    left, right, frames,
                    ins.params["size"] ?: 55f,
                    ins.params["damping"] ?: 40f,
                    ins.params["mix"] ?: 28f
                )
            }
        }
    }
}
