package studio.shyntax.soundcraft.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import studio.shyntax.soundcraft.model.DrumPadInfo
import studio.shyntax.soundcraft.model.Session
import studio.shyntax.soundcraft.model.SynthPreset
import studio.shyntax.soundcraft.model.TrackType
import studio.shyntax.soundcraft.model.dbToLinear
import studio.shyntax.soundcraft.model.linearToDb
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MeterSnapshot(
    val masterLeft: Float = 0f,
    val masterRight: Float = 0f,
    val trackPeaks: Map<String, Float> = emptyMap(),
    val playheadBeat: Float = 0f,
    val activeStep: Int = -1
)

data class BounceReport(
    val file: File,
    val durationSeconds: Float,
    val peakDb: Float,
    val rmsDb: Float
)

data class RecordedTake(
    val file: File,
    val startBeat: Float,
    val lengthBeats: Float,
    val peaks: List<Float>
)

private sealed interface LiveEvent {
    data class NoteOn(val trackId: String, val pitch: Int, val preset: SynthPreset, val velocity: Int) : LiveEvent
    data class NoteOff(val trackId: String, val pitch: Int) : LiveEvent
    data class DrumHit(val pad: DrumPadInfo, val velocity: Float) : LiveEvent
    data class PreviewAudio(val samples: FloatArray) : LiveEvent
}

class AudioEngine(private val sampleRate: Int = 44100) {
    private val blockSize = 512
    private val running = AtomicBoolean(false)
    private val playing = AtomicBoolean(false)
    private val sessionRef = AtomicReference(Session())
    private val liveEvents = ConcurrentLinkedQueue<LiveEvent>()
    private val audioCache = ConcurrentHashMap<String, DecodedAudio>()

    @Volatile
    private var playheadBeat: Double = 0.0

    @Volatile
    private var seekRequestBeat: Double? = null

    private var audioThread: Thread? = null

    private val _meters = MutableStateFlow(MeterSnapshot())
    val meters: StateFlow<MeterSnapshot> = _meters.asStateFlow()

    // Mic recording state
    private val recording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var recordStartBeat: Float = 0f
    private var recordOutputFile: File? = null

    fun updateSession(session: Session) {
        sessionRef.set(session)
    }

    fun start() {
        if (running.getAndSet(true)) return
        audioThread = Thread(::runAudioLoop, "SoundCraft-Audio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        playing.set(false)
        running.set(false)
        stopRecording()
        audioThread?.join(500)
        audioThread = null
    }

    fun play() {
        playing.set(true)
    }

    fun pause() {
        playing.set(false)
    }

    fun seekTo(beat: Float) {
        val clamped = beat.coerceAtLeast(0f).toDouble()
        playheadBeat = clamped
        seekRequestBeat = clamped
        _meters.value = _meters.value.copy(playheadBeat = clamped.toFloat())
    }

    fun isPlaying(): Boolean = playing.get()

    fun getPlayheadBeat(): Float = playheadBeat.toFloat()

    fun noteOn(trackId: String, pitch: Int, preset: SynthPreset, velocity: Int = 105) {
        liveEvents.add(LiveEvent.NoteOn(trackId, pitch, preset, velocity))
    }

    fun noteOff(trackId: String, pitch: Int) {
        liveEvents.add(LiveEvent.NoteOff(trackId, pitch))
    }

    fun triggerDrum(pad: DrumPadInfo, velocity: Float = 0.95f) {
        liveEvents.add(LiveEvent.DrumHit(pad, velocity))
    }

    fun registerAudioFile(path: String) {
        val file = File(path)
        if (!file.exists()) return
        WavUtils.readWavMono(file)?.let { audioCache[path] = it }
    }

    fun previewWavFile(file: File) {
        val decoded = audioCache[file.absolutePath] ?: WavUtils.readWavMono(file)?.also {
            audioCache[file.absolutePath] = it
        } ?: return
        liveEvents.add(LiveEvent.PreviewAudio(decoded.monoSamples))
    }

    @SuppressLint("MissingPermission")
    fun startRecording(outputFile: File, startBeat: Float): Boolean {
        if (recording.get()) return false
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (_: Exception) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        recordStartBeat = startBeat
        recordOutputFile = outputFile
        recording.set(true)
        play()

        recordThread = Thread({
            val chunks = ArrayList<ShortArray>()
            val buf = ShortArray(1024)
            var totalSamples = 0
            try {
                recorder.startRecording()
                while (recording.get()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        chunks.add(buf.copyOf(read))
                        totalSamples += read
                    }
                }
            } finally {
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
            }

            if (totalSamples > 0) {
                val merged = ShortArray(totalSamples)
                var pos = 0
                for (c in chunks) {
                    System.arraycopy(c, 0, merged, pos, c.size)
                    pos += c.size
                }
                WavUtils.writeMonoWav16(outputFile, sampleRate, merged, totalSamples)
            }
        }, "SoundCraft-Record").apply { start() }
        return true
    }

    fun stopRecording(): RecordedTake? {
        if (!recording.getAndSet(false)) return null
        recordThread?.join(1000)
        recordThread = null
        val file = recordOutputFile ?: return null
        recordOutputFile = null
        if (!file.exists()) return null
        val decoded = WavUtils.readWavMono(file) ?: return null
        audioCache[file.absolutePath] = decoded
        val bpm = sessionRef.get().bpm.coerceAtLeast(40f)
        val durationSec = decoded.monoSamples.size.toFloat() / decoded.sampleRate.toFloat()
        val lenBeats = ((durationSec / 60f) * bpm).coerceAtLeast(1f)
        val peaks = WavUtils.computePeaks(decoded.monoSamples, 96)
        return RecordedTake(file, recordStartBeat, lenBeats, peaks)
    }

    private fun runAudioLoop() {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(blockSize * 2 * 4 * 2)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (_: Exception) {
            running.set(false)
            return
        }

        val sr = sampleRate.toFloat()
        val synthPool = SynthVoicePool(sr)
        val drumPool = DrumSynthPool(sr)
        val metro = MetronomeVoice(sr)
        val trackFx = HashMap<String, TrackFxChain>()
        val busReverb = PlateReverbDsp(sr)

        val mixL = FloatArray(blockSize)
        val mixR = FloatArray(blockSize)
        val revL = FloatArray(blockSize)
        val revR = FloatArray(blockSize)
        val trkL = FloatArray(blockSize)
        val trkR = FloatArray(blockSize)
        val interleaved = FloatArray(blockSize * 2)

        var lastBlockEndBeat = playheadBeat
        var wasPlaying = false
        var lastMetronomeBeat = -1
        var meterTick = 0
        var previewBuf: FloatArray? = null
        var previewPos = 0

        audioTrack.play()

        try {
            while (running.get()) {
                val session = sessionRef.get()
                val isNowPlaying = playing.get()

                // Process live UI triggers (piano keys, drum pads, library preview)
                while (true) {
                    val ev = liveEvents.poll() ?: break
                    when (ev) {
                        is LiveEvent.NoteOn -> synthPool.triggerNote(
                            ev.trackId, ev.pitch, ev.preset, ev.velocity,
                            durationSamples = sampleRate * 4, infiniteHold = true
                        )
                        is LiveEvent.NoteOff -> synthPool.releaseNote(ev.trackId, ev.pitch)
                        is LiveEvent.DrumHit -> drumPool.trigger(ev.pad, ev.velocity)
                        is LiveEvent.PreviewAudio -> {
                            previewBuf = ev.samples
                            previewPos = 0
                        }
                    }
                }

                // Handle seek / transport stop
                val reqSeek = seekRequestBeat
                if (reqSeek != null) {
                    seekRequestBeat = null
                    lastBlockEndBeat = reqSeek
                    lastMetronomeBeat = -1
                }
                if (wasPlaying && !isNowPlaying) {
                    // Release scheduled notes softly on pause
                    synthPool.stopAll()
                    drumPool.stopAll()
                    lastMetronomeBeat = -1
                }
                wasPlaying = isNowPlaying

                mixL.fill(0f); mixR.fill(0f)
                revL.fill(0f); revR.fill(0f)

                val beatsPerSample = (session.bpm.toDouble() / 60.0) / sampleRate.toDouble()
                val blockStartBeat = playheadBeat
                var blockEndBeat = blockStartBeat

                if (isNowPlaying) {
                    blockEndBeat = blockStartBeat + blockSize * beatsPerSample
                    if (session.loopEnabled && session.loopEndBeat > session.loopStartBeat) {
                        if (blockStartBeat < session.loopEndBeat && blockEndBeat >= session.loopEndBeat) {
                            blockEndBeat = session.loopStartBeat.toDouble()
                        }
                    }

                    // Metronome
                    if (session.metronomeEnabled) {
                        val intBeat = kotlin.math.floor(blockStartBeat).toInt()
                        if (intBeat != lastMetronomeBeat) {
                            lastMetronomeBeat = intBeat
                            val accent = (intBeat % session.timeSigNumerator.coerceAtLeast(1)) == 0
                            metro.trigger(accent)
                        }
                    }

                    // Trigger scheduled MIDI & Drum events within [blockStartBeat, blockStartBeat + delta]
                    val rawEndBeat = blockStartBeat + blockSize * beatsPerSample
                    triggerScheduledEvents(
                        session = session,
                        fromBeat = lastBlockEndBeat,
                        toBeat = rawEndBeat,
                        sampleRate = sampleRate,
                        synthPool = synthPool,
                        drumPool = drumPool
                    )
                    lastBlockEndBeat = blockEndBeat
                }

                val hasSolo = session.tracks.any { it.solo }
                val peaksMap = HashMap<String, Float>(session.tracks.size)

                for (track in session.tracks) {
                    val audible = !track.muted && (!hasSolo || track.solo)
                    trkL.fill(0f)
                    trkR.fill(0f)

                    when (track.type) {
                        TrackType.DRUM -> {
                            drumPool.render(trkL, trkR, blockSize)
                        }
                        TrackType.INSTRUMENT -> {
                            synthPool.renderTrack(track.id, trkL, trkR, blockSize)
                        }
                        TrackType.AUDIO -> {
                            if (isNowPlaying) {
                                renderAudioTrack(track, blockStartBeat, session.bpm, trkL, trkR, blockSize)
                            }
                        }
                    }

                    if (track.inserts.isNotEmpty()) {
                        val fx = trackFx.getOrPut(track.id) { TrackFxChain(sr) }
                        fx.process(track.inserts, trkL, trkR, blockSize)
                    }

                    val gain = if (audible) dbToLinear(track.volumeDb) else 0f
                    val panAngle = ((track.pan.coerceIn(-1f, 1f) + 1f) * 0.25f * Math.PI).toFloat()
                    val panL = cos(panAngle) * gain
                    val panR = sin(panAngle) * gain
                    val send = track.sendReverb.coerceIn(0f, 1f) * gain

                    var peak = 0f
                    for (i in 0 until blockSize) {
                        val l = trkL[i] * panL
                        val r = trkR[i] * panR
                        mixL[i] += l
                        mixR[i] += r
                        if (send > 0.005f) {
                            revL[i] += trkL[i] * send
                            revR[i] += trkR[i] * send
                        }
                        val a = maxOf(abs(l), abs(r))
                        if (a > peak) peak = a
                    }
                    peaksMap[track.id] = peak.coerceIn(0f, 1.2f)
                }

                // Shared Reverb Send Bus
                busReverb.process(revL, revR, blockSize, sizePct = 62f, dampingPct = 42f, mixPct = 100f)
                for (i in 0 until blockSize) {
                    mixL[i] += revL[i] * 0.45f
                    mixR[i] += revR[i] * 0.45f
                }

                // Metronome
                metro.render(mixL, mixR, blockSize)

                // Library audition preview
                previewBuf?.let { buf ->
                    for (i in 0 until blockSize) {
                        if (previewPos >= buf.size) {
                            previewBuf = null
                            break
                        }
                        val s = buf[previewPos++] * 0.85f
                        mixL[i] += s
                        mixR[i] += s
                    }
                }

                val masterGain = if (session.masterMuted) 0f else dbToLinear(session.masterVolumeDb)
                var mPeakL = 0f
                var mPeakR = 0f
                for (i in 0 until blockSize) {
                    val l = softLimit(mixL[i] * masterGain)
                    val r = softLimit(mixR[i] * masterGain)
                    interleaved[i * 2] = l
                    interleaved[i * 2 + 1] = r
                    if (abs(l) > mPeakL) mPeakL = abs(l)
                    if (abs(r) > mPeakR) mPeakR = abs(r)
                }

                audioTrack.write(interleaved, 0, interleaved.size, AudioTrack.WRITE_BLOCKING)

                if (isNowPlaying) {
                    playheadBeat = blockEndBeat
                }

                meterTick++
                if (meterTick % 2 == 0) {
                    val step = if (isNowPlaying) (((playheadBeat % 4.0) * 4.0).toInt()).coerceIn(0, 15) else -1
                    _meters.value = MeterSnapshot(
                        masterLeft = mPeakL.coerceIn(0f, 1.2f),
                        masterRight = mPeakR.coerceIn(0f, 1.2f),
                        trackPeaks = peaksMap,
                        playheadBeat = playheadBeat.toFloat(),
                        activeStep = step
                    )
                }
            }
        } finally {
            try {
                audioTrack.stop()
            } catch (_: Exception) {
            }
            audioTrack.release()
        }
    }

    private fun triggerScheduledEvents(
        session: Session,
        fromBeat: Double,
        toBeat: Double,
        sampleRate: Int,
        synthPool: SynthVoicePool,
        drumPool: DrumSynthPool
    ) {
        if (toBeat < fromBeat) return
        val secondsPerBeat = 60.0 / session.bpm.coerceAtLeast(40f)

        for (track in session.tracks) {
            when (track.type) {
                TrackType.INSTRUMENT -> {
                    for (clip in track.clips) {
                        if (clip.muted) continue
                        val clipStart = clip.startBeat.toDouble()
                        val clipEnd = clipStart + clip.lengthBeats.toDouble()
                        if (toBeat < clipStart || fromBeat >= clipEnd) continue
                        for (note in clip.notes) {
                            val absStart = clipStart + note.startBeat.toDouble()
                            if (absStart >= fromBeat && absStart < toBeat && absStart < clipEnd) {
                                val durSamples = (note.durationBeats * secondsPerBeat * sampleRate).toInt()
                                synthPool.triggerNote(
                                    trackId = track.id,
                                    pitch = note.pitch,
                                    preset = track.synthPreset,
                                    velocity = note.velocity,
                                    durationSamples = durSamples,
                                    infiniteHold = false
                                )
                            }
                        }
                    }
                }
                TrackType.DRUM -> {
                    for (clip in track.clips) {
                        if (clip.muted) continue
                        val pattern = clip.drumPattern ?: continue
                        val clipStart = clip.startBeat.toDouble()
                        val clipEnd = clipStart + clip.lengthBeats.toDouble()
                        if (toBeat < clipStart || fromBeat >= clipEnd) continue

                        val relFrom = (fromBeat - clipStart).coerceAtLeast(0.0)
                        val relTo = (toBeat - clipStart).coerceAtMost(clip.lengthBeats.toDouble())
                        val stepFrom = kotlin.math.floor(relFrom * 4.0).toInt()
                        val stepTo = kotlin.math.floor(relTo * 4.0).toInt()

                        for (stepIdx in stepFrom..stepTo) {
                            val stepBeat = stepIdx / 4.0
                            if (stepBeat >= relFrom && stepBeat < relTo) {
                                val pStep = stepIdx % 16
                                for (pad in DrumPadInfo.entries) {
                                    if (pattern.isActive(pad.index, pStep)) {
                                        drumPool.trigger(pad, 0.92f)
                                    }
                                }
                            }
                        }
                    }
                }
                TrackType.AUDIO -> Unit
            }
        }
    }

    private fun renderAudioTrack(
        track: studio.shyntax.soundcraft.model.Track,
        blockStartBeat: Double,
        bpm: Float,
        outL: FloatArray,
        outR: FloatArray,
        frames: Int
    ) {
        val beatsPerSec = bpm / 60.0
        for (clip in track.clips) {
            if (clip.muted) continue
            val path = clip.audioFilePath ?: continue
            val decoded = audioCache[path] ?: WavUtils.readWavMono(File(path))?.also {
                audioCache[path] = it
            } ?: continue

            val clipGain = dbToLinear(clip.gainDb)
            val clipStartBeat = clip.startBeat.toDouble()
            val clipEndBeat = clipStartBeat + clip.lengthBeats.toDouble()
            val samples = decoded.monoSamples
            val srcRate = decoded.sampleRate.toDouble()

            for (i in 0 until frames) {
                val curBeat = blockStartBeat + (i.toDouble() / sampleRate.toDouble()) * beatsPerSec
                if (curBeat in clipStartBeat..clipEndBeat) {
                    val elapsedSec = (curBeat - clipStartBeat) / beatsPerSec
                    val srcIdx = (elapsedSec * srcRate).toInt()
                    if (srcIdx in samples.indices) {
                        val s = samples[srcIdx] * clipGain
                        outL[i] += s
                        outR[i] += s
                    }
                }
            }
        }
    }

    /**
     * Offline Bounce Mix to 16-bit stereo WAV file with optional peak normalization.
     */
    fun bounceToWav(
        session: Session,
        outputFile: File,
        startBeat: Float,
        endBeat: Float,
        normalize: Boolean = true
    ): BounceReport {
        val durationBeats = (endBeat - startBeat).coerceAtLeast(1f)
        val durationSeconds = (durationBeats / session.bpm.coerceAtLeast(40f)) * 60f
        val totalFrames = (durationSeconds * sampleRate).toInt().coerceAtLeast(blockSize)

        val outL = FloatArray(totalFrames)
        val outR = FloatArray(totalFrames)

        val sr = sampleRate.toFloat()
        val synthPool = SynthVoicePool(sr)
        val drumPool = DrumSynthPool(sr)
        val trackFx = HashMap<String, TrackFxChain>()
        val busReverb = PlateReverbDsp(sr)

        val trkL = FloatArray(blockSize)
        val trkR = FloatArray(blockSize)
        val revL = FloatArray(blockSize)
        val revR = FloatArray(blockSize)
        val mixL = FloatArray(blockSize)
        val mixR = FloatArray(blockSize)

        val beatsPerSample = (session.bpm.toDouble() / 60.0) / sampleRate.toDouble()
        val hasSolo = session.tracks.any { it.solo }
        val masterGain = if (session.masterMuted) 0f else dbToLinear(session.masterVolumeDb)

        var frameOffset = 0
        var lastBeat = startBeat.toDouble()

        while (frameOffset < totalFrames) {
            val count = minOf(blockSize, totalFrames - frameOffset)
            val bStart = startBeat.toDouble() + frameOffset * beatsPerSample
            val bEnd = bStart + count * beatsPerSample

            triggerScheduledEvents(session, lastBeat, bEnd, sampleRate, synthPool, drumPool)
            lastBeat = bEnd

            mixL.fill(0f); mixR.fill(0f)
            revL.fill(0f); revR.fill(0f)

            for (track in session.tracks) {
                val audible = !track.muted && (!hasSolo || track.solo)
                trkL.fill(0f); trkR.fill(0f)
                when (track.type) {
                    TrackType.DRUM -> drumPool.render(trkL, trkR, count)
                    TrackType.INSTRUMENT -> synthPool.renderTrack(track.id, trkL, trkR, count)
                    TrackType.AUDIO -> renderAudioTrack(track, bStart, session.bpm, trkL, trkR, count)
                }
                if (track.inserts.isNotEmpty()) {
                    val fx = trackFx.getOrPut(track.id) { TrackFxChain(sr) }
                    fx.process(track.inserts, trkL, trkR, count)
                }
                val gain = if (audible) dbToLinear(track.volumeDb) else 0f
                val panAngle = ((track.pan.coerceIn(-1f, 1f) + 1f) * 0.25f * Math.PI).toFloat()
                val panL = cos(panAngle) * gain
                val panR = sin(panAngle) * gain
                val send = track.sendReverb.coerceIn(0f, 1f) * gain

                for (i in 0 until count) {
                    mixL[i] += trkL[i] * panL
                    mixR[i] += trkR[i] * panR
                    if (send > 0.005f) {
                        revL[i] += trkL[i] * send
                        revR[i] += trkR[i] * send
                    }
                }
            }

            busReverb.process(revL, revR, count, 62f, 42f, 100f)
            for (i in 0 until count) {
                outL[frameOffset + i] = softLimit((mixL[i] + revL[i] * 0.45f) * masterGain)
                outR[frameOffset + i] = softLimit((mixR[i] + revR[i] * 0.45f) * masterGain)
            }
            frameOffset += count
        }

        var peak = 0f
        var sumSq = 0.0
        for (i in 0 until totalFrames) {
            val l = abs(outL[i])
            val r = abs(outR[i])
            if (l > peak) peak = l
            if (r > peak) peak = r
            sumSq += (outL[i] * outL[i] + outR[i] * outR[i]) * 0.5
        }

        if (normalize && peak > 0.001f) {
            val normGain = 0.96f / peak
            peak = 0.96f
            sumSq = 0.0
            for (i in 0 until totalFrames) {
                outL[i] *= normGain
                outR[i] *= normGain
                sumSq += (outL[i] * outL[i] + outR[i] * outR[i]) * 0.5
            }
        }

        val rms = sqrt(sumSq / totalFrames.toDouble()).toFloat()
        WavUtils.writeStereoWav16(outputFile, sampleRate, outL, outR, totalFrames)
        return BounceReport(
            file = outputFile,
            durationSeconds = durationSeconds,
            peakDb = linearToDb(peak),
            rmsDb = linearToDb(rms)
        )
    }

    private fun softLimit(x: Float): Float {
        if (x > 0.98f) return 0.98f + (x - 0.98f) / (1f + abs(x - 0.98f) * 8f) * 0.02f
        if (x < -0.98f) return -0.98f + (x + 0.98f) / (1f + abs(x + 0.98f) * 8f) * 0.02f
        return if (x.isFinite()) x else 0f
    }
}
