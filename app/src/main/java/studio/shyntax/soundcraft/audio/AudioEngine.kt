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
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
    val targetTrackId: String,
    val startBeat: Float,
    val lengthBeats: Float,
    val peaks: List<Float>
)

private sealed interface LiveEvent {
    data class NoteOn(val trackId: String, val pitch: Int, val preset: SynthPreset, val velocity: Int) : LiveEvent
    data class NoteShort(
        val trackId: String,
        val pitch: Int,
        val preset: SynthPreset,
        val velocity: Int,
        val durationMs: Int
    ) : LiveEvent
    data class NoteOff(val trackId: String, val pitch: Int) : LiveEvent
    data class DrumHit(val trackId: String, val pad: DrumPadInfo, val velocity: Float) : LiveEvent
    data class PreviewAudio(val samples: FloatArray, val srcSampleRate: Int) : LiveEvent
}

class AudioEngine(
    val sampleRate: Int = 44100,
    preferredFramesPerBuffer: Int = 256
) {
    private val blockSize: Int = preferredFramesPerBuffer.coerceIn(128, 512)
    private val running = AtomicBoolean(false)
    private val playing = AtomicBoolean(false)
    private val suspended = AtomicBoolean(false)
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

    // Mic recording state (streamed directly to disk — constant O(1) memory)
    private val recording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var recordStartBeat: Float = 0f
    private var recordTargetTrackId: String = ""
    private var recordOutputFile: File? = null

    fun updateSession(session: Session) {
        sessionRef.set(session)
    }

    fun start() {
        if (running.getAndSet(true)) return
        suspended.set(false)
        audioThread = Thread(::runAudioLoop, "SoundCraft-Audio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        playing.set(false)
        suspended.set(false)
        running.set(false)
        stopRecording()
        audioThread?.join(500)
        audioThread = null
    }

    fun suspendAudio() {
        playing.set(false)
        suspended.set(true)
    }

    fun resumeAudio() {
        suspended.set(false)
    }

    fun play() {
        suspended.set(false)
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

    fun noteShort(trackId: String, pitch: Int, preset: SynthPreset, velocity: Int = 102, durationMs: Int = 260) {
        liveEvents.add(LiveEvent.NoteShort(trackId, pitch, preset, velocity, durationMs))
    }

    fun noteOff(trackId: String, pitch: Int) {
        liveEvents.add(LiveEvent.NoteOff(trackId, pitch))
    }

    fun triggerDrum(trackId: String, pad: DrumPadInfo, velocity: Float = 0.95f) {
        liveEvents.add(LiveEvent.DrumHit(trackId, pad, velocity))
    }

    fun registerAudioFile(path: String) {
        if (audioCache.containsKey(path)) return
        val file = File(path)
        if (!file.exists() || file.length() > 24L * 1024L * 1024L) return
        WavUtils.readWavMono(file)?.let { audioCache[path] = it }
    }

    fun preloadSessionAudio(session: Session) {
        for (t in session.tracks) {
            if (t.type != TrackType.AUDIO) continue
            for (c in t.clips) {
                val p = c.audioFilePath ?: continue
                registerAudioFile(p)
            }
        }
    }

    fun previewWavFile(file: File) {
        val decoded = audioCache[file.absolutePath] ?: WavUtils.readWavMono(file)?.also {
            audioCache[file.absolutePath] = it
        } ?: return
        liveEvents.add(LiveEvent.PreviewAudio(decoded.monoSamples, decoded.sampleRate))
    }

    @SuppressLint("MissingPermission")
    fun startRecording(outputFile: File, startBeat: Float, targetTrackId: String): Boolean {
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

        outputFile.parentFile?.mkdirs()
        recordStartBeat = startBeat
        recordTargetTrackId = targetTrackId
        recordOutputFile = outputFile
        recording.set(true)
        play()

        recordThread = Thread({
            val shortBuf = ShortArray(1024)
            val byteBuf = ByteArray(shortBuf.size * 2)
            var totalBytesWritten = 0L
            var raf: RandomAccessFile? = null
            try {
                raf = RandomAccessFile(outputFile, "rw").apply {
                    setLength(0L)
                    write(buildWavHeader(sampleRate, channels = 1, bitsPerSample = 16, dataSize = 0L))
                }
                recorder.startRecording()
                while (recording.get()) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        var bi = 0
                        for (i in 0 until read) {
                            val s = shortBuf[i].toInt()
                            byteBuf[bi++] = (s and 0xFF).toByte()
                            byteBuf[bi++] = ((s shr 8) and 0xFF).toByte()
                        }
                        raf.write(byteBuf, 0, read * 2)
                        totalBytesWritten += (read * 2).toLong()
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
                try {
                    if (raf != null) {
                        raf.seek(0L)
                        raf.write(buildWavHeader(sampleRate, channels = 1, bitsPerSample = 16, dataSize = totalBytesWritten))
                        raf.close()
                    }
                } catch (_: Exception) {
                }
            }
        }, "SoundCraft-Record").apply { start() }
        return true
    }

    /**
     * Finalizes the disk-streamed WAV recording. Call from a background (IO) thread.
     */
    fun stopRecording(): RecordedTake? {
        if (!recording.getAndSet(false)) return null
        recordThread?.join(1500)
        recordThread = null
        val file = recordOutputFile ?: return null
        val targetId = recordTargetTrackId
        recordOutputFile = null
        recordTargetTrackId = ""
        if (!file.exists() || file.length() <= 44L) return null

        val bpm = sessionRef.get().bpm.coerceAtLeast(40f)
        val info = WavUtils.readWavInfo(file)
        val durationSec = info?.durationSec ?: ((file.length() - 44L).coerceAtLeast(0L) / 2L).toFloat() / sampleRate.toFloat()
        val lenBeats = ((durationSec / 60f) * bpm).coerceAtLeast(1f)
        val peaks = WavUtils.computePeaksFromWavFile(file, buckets = 96)
        if (file.length() <= 16L * 1024L * 1024L) {
            WavUtils.readWavMono(file)?.let { audioCache[file.absolutePath] = it }
        }
        return RecordedTake(file, targetId, recordStartBeat, lenBeats, peaks)
    }

    private fun buildWavHeader(sampleRate: Int, channels: Int, bitsPerSample: Int, dataSize: Long): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt((36L + dataSize).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(dataSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }.array()
    }

    private fun runAudioLoop() {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(blockSize * 2 * 4)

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
                .setBufferSizeInBytes(minBufBytes.coerceAtLeast(blockSize * 2 * 4 * 2))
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
        var wasSuspended = false
        var lastMetronomeBeat = -1
        var meterTick = 0
        var previewBuf: FloatArray? = null
        var previewRate = 44100
        var previewPos = 0.0

        audioTrack.play()

        try {
            while (running.get()) {
                // Sleep cleanly when app is backgrounded so battery & audio focus are respected.
                if (suspended.get()) {
                    if (!wasSuspended) {
                        wasSuspended = true
                        synthPool.stopAll()
                        drumPool.stopAll()
                        previewBuf = null
                        try {
                            audioTrack.pause()
                            audioTrack.flush()
                        } catch (_: Exception) {
                        }
                    }
                    try {
                        Thread.sleep(40)
                    } catch (_: InterruptedException) {
                    }
                    continue
                } else if (wasSuspended) {
                    wasSuspended = false
                    try {
                        audioTrack.play()
                    } catch (_: Exception) {
                    }
                }

                val session = sessionRef.get()
                val isNowPlaying = playing.get()

                while (true) {
                    val ev = liveEvents.poll() ?: break
                    when (ev) {
                        is LiveEvent.NoteOn -> synthPool.triggerNote(
                            ev.trackId, ev.pitch, ev.preset, ev.velocity,
                            durationSamples = sampleRate * 4, infiniteHold = true
                        )
                        is LiveEvent.NoteShort -> synthPool.triggerNote(
                            ev.trackId, ev.pitch, ev.preset, ev.velocity,
                            durationSamples = (sampleRate * (ev.durationMs / 1000f)).toInt(),
                            infiniteHold = false
                        )
                        is LiveEvent.NoteOff -> synthPool.releaseNote(ev.trackId, ev.pitch)
                        is LiveEvent.DrumHit -> drumPool.trigger(ev.trackId, ev.pad, ev.velocity)
                        is LiveEvent.PreviewAudio -> {
                            previewBuf = ev.samples
                            previewRate = ev.srcSampleRate.coerceAtLeast(8000)
                            previewPos = 0.0
                        }
                    }
                }

                val reqSeek = seekRequestBeat
                if (reqSeek != null) {
                    seekRequestBeat = null
                    lastBlockEndBeat = reqSeek
                    lastMetronomeBeat = -1
                }
                if (wasPlaying && !isNowPlaying) {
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
                    val rawEndBeat = blockStartBeat + blockSize * beatsPerSample
                    var triggerEnd = rawEndBeat
                    var wrapped = false
                    if (session.loopEnabled && session.loopEndBeat > session.loopStartBeat) {
                        if (blockStartBeat < session.loopEndBeat && rawEndBeat >= session.loopEndBeat) {
                            triggerEnd = session.loopEndBeat.toDouble()
                            blockEndBeat = session.loopStartBeat.toDouble()
                            wrapped = true
                        } else {
                            blockEndBeat = rawEndBeat
                        }
                    } else {
                        blockEndBeat = rawEndBeat
                    }

                    if (session.metronomeEnabled) {
                        val intBeat = kotlin.math.floor(blockStartBeat).toInt()
                        if (intBeat != lastMetronomeBeat) {
                            lastMetronomeBeat = intBeat
                            val accent = (intBeat % session.timeSigNumerator.coerceAtLeast(1)) == 0
                            metro.trigger(accent)
                        }
                    }

                    triggerScheduledEvents(
                        session = session,
                        fromBeat = lastBlockEndBeat,
                        toBeat = triggerEnd,
                        sampleRate = sampleRate,
                        synthPool = synthPool,
                        drumPool = drumPool
                    )
                    if (wrapped) {
                        lastMetronomeBeat = -1
                    }
                    lastBlockEndBeat = blockEndBeat
                }

                val hasSolo = session.tracks.any { it.solo }
                val peaksMap = HashMap<String, Float>(session.tracks.size)
                val activeTrackIds = session.tracks.mapTo(HashSet(session.tracks.size)) { it.id }
                trackFx.keys.retainAll(activeTrackIds)

                for (track in session.tracks) {
                    val audible = !track.muted && (!hasSolo || track.solo)
                    trkL.fill(0f)
                    trkR.fill(0f)

                    when (track.type) {
                        TrackType.DRUM -> drumPool.renderTrack(track.id, trkL, trkR, blockSize)
                        TrackType.INSTRUMENT -> synthPool.renderTrack(track.id, trkL, trkR, blockSize)
                        TrackType.AUDIO -> if (isNowPlaying) {
                            renderAudioTrack(track, blockStartBeat, session.bpm, trkL, trkR, blockSize, allowDiskLoad = false)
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

                // Fallback live preview channel for orphan triggers (e.g. if track deleted mid-tap)
                drumPool.renderTrack(LIVE_PREVIEW_TRACK_ID, mixL, mixR, blockSize)
                synthPool.renderTrack(LIVE_PREVIEW_TRACK_ID, mixL, mixR, blockSize)

                busReverb.process(revL, revR, blockSize, sizePct = 62f, dampingPct = 42f, mixPct = 100f)
                for (i in 0 until blockSize) {
                    mixL[i] += revL[i] * 0.45f
                    mixR[i] += revR[i] * 0.45f
                }

                metro.render(mixL, mixR, blockSize)

                // Resampled library audition preview (pitch-accurate on 44.1kHz, 48kHz, 96kHz devices)
                previewBuf?.let { buf ->
                    val rateStep = previewRate.toDouble() / sampleRate.toDouble()
                    for (i in 0 until blockSize) {
                        val idx0 = previewPos.toInt()
                        if (idx0 >= buf.size) {
                            previewBuf = null
                            break
                        }
                        val frac = (previewPos - idx0).toFloat()
                        val s0 = buf[idx0]
                        val s1 = if (idx0 + 1 < buf.size) buf[idx0 + 1] else 0f
                        val s = (s0 + (s1 - s0) * frac) * 0.85f
                        mixL[i] += s
                        mixR[i] += s
                        previewPos += rateStep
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
        if (toBeat <= fromBeat) return
        val secondsPerBeat = 60.0 / session.bpm.coerceAtLeast(40f)

        for (track in session.tracks) {
            when (track.type) {
                TrackType.INSTRUMENT -> {
                    for (clip in track.clips) {
                        if (clip.muted) continue
                        val clipStart = clip.startBeat.toDouble()
                        val clipEnd = clipStart + clip.lengthBeats.toDouble()
                        if (toBeat <= clipStart || fromBeat >= clipEnd) continue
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
                        if (toBeat <= clipStart || fromBeat >= clipEnd) continue

                        val relFrom = (fromBeat - clipStart).coerceAtLeast(0.0)
                        val relTo = (toBeat - clipStart).coerceAtMost(clip.lengthBeats.toDouble())
                        val stepFrom = kotlin.math.floor(relFrom * 4.0).toInt()
                        val stepTo = kotlin.math.floor(relTo * 4.0).toInt()

                        for (stepIdx in stepFrom..stepTo) {
                            val stepBeat = stepIdx / 4.0
                            if (stepBeat >= relFrom && stepBeat < relTo) {
                                val pStep = ((stepIdx % 16) + 16) % 16
                                for (pad in DrumPadInfo.entries) {
                                    if (pattern.isActive(pad.index, pStep)) {
                                        drumPool.trigger(track.id, pad, 0.92f)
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
        frames: Int,
        allowDiskLoad: Boolean
    ) {
        val beatsPerSec = bpm / 60.0
        for (clip in track.clips) {
            if (clip.muted) continue
            val path = clip.audioFilePath ?: continue
            val decoded = audioCache[path] ?: if (allowDiskLoad) {
                WavUtils.readWavMono(File(path))?.also { audioCache[path] = it }
            } else {
                null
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
                    val srcPos = elapsedSec * srcRate
                    val idx0 = srcPos.toInt()
                    if (idx0 in samples.indices) {
                        val frac = (srcPos - idx0).toFloat()
                        val s0 = samples[idx0]
                        val s1 = if (idx0 + 1 < samples.size) samples[idx0 + 1] else 0f
                        val s = (s0 + (s1 - s0) * frac) * clipGain
                        outL[i] += s
                        outR[i] += s
                    }
                }
            }
        }
    }

    fun bounceToWav(
        session: Session,
        outputFile: File,
        startBeat: Float,
        endBeat: Float,
        normalize: Boolean = true
    ): BounceReport {
        val durationBeats = (endBeat - startBeat).coerceAtLeast(1f)
        val durationSeconds = ((durationBeats / session.bpm.coerceAtLeast(40f)) * 60f).coerceAtMost(600f)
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
                    TrackType.DRUM -> drumPool.renderTrack(track.id, trkL, trkR, count)
                    TrackType.INSTRUMENT -> synthPool.renderTrack(track.id, trkL, trkR, count)
                    TrackType.AUDIO -> renderAudioTrack(track, bStart, session.bpm, trkL, trkR, count, allowDiskLoad = true)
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

    companion object {
        const val LIVE_PREVIEW_TRACK_ID = "__live_preview__"
    }
}
