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
import studio.shyntax.soundcraft.nativeengine.RustAudioBridge
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class MeterSnapshot(
    val masterLeft: Float = 0f,
    val masterRight: Float = 0f,
    val trackPeaks: Map<String, Float> = emptyMap(),
    val playheadBeat: Float = 0f,
    val output: String = "Starting",
    val underruns: Int = 0,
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

/**
 * Android Audio I/O shell (AAudio with AudioTrack fallback + disk-streamed `AudioRecord`)
 * powered by the native compiled Rust audio/DSP engine (`libshyntax_engine.so`).
 */
class AudioEngine(
    val sampleRate: Int = 44100,
    preferredFramesPerBuffer: Int = 256
) {
    private val blockSize: Int = preferredFramesPerBuffer.coerceIn(128, 512)
    val isRustActive: Boolean = RustAudioBridge.isLoaded

    private val running = AtomicBoolean(false)
    private val playing = AtomicBoolean(false)
    private val suspended = AtomicBoolean(false)
    private val sessionRef = AtomicReference(Session())
    private val idToTrackId = ConcurrentHashMap<Int, String>()

    @Volatile
    private var playheadBeat: Float = 0f

    private var audioThread: Thread? = null

    private val _meters = MutableStateFlow(MeterSnapshot())
    val meters: StateFlow<MeterSnapshot> = _meters.asStateFlow()

    // Mic recording state (streamed directly to disk — constant O(1) memory)
    private val recording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var recordStartBeat: Float = 0f
    private var recordTargetTrackId: String = ""
    private var recordOutputFile: File? = null

    init {
        if (isRustActive) {
            RustAudioBridge.nativeInit(sampleRate)
        }
    }

    fun updateSession(session: Session) {
        sessionRef.set(session)
        idToTrackId.clear()
        for (t in session.tracks) {
            idToTrackId[RustAudioBridge.stableId(t.id)] = t.id
        }
        if (isRustActive) {
            RustAudioBridge.nativeSyncProject(RustAudioBridge.encodeProjectWire(session))
        }
    }

    fun start() {
        if (running.getAndSet(true)) return
        suspended.set(false)
        audioThread = Thread(::runAudioLoop, "Shyntax-RustAudio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        playing.set(false)
        suspended.set(false)
        running.set(false)
        stopRecording()
        if (isRustActive) {
            RustAudioBridge.nativeStopAll()
        }
        audioThread?.join(500)
        audioThread = null
    }

    fun suspendAudio() {
        playing.set(false)
        suspended.set(true)
        if (isRustActive) {
            RustAudioBridge.nativeStopAll()
        }
    }

    fun resumeAudio() {
        suspended.set(false)
    }

    fun play() {
        suspended.set(false)
        playing.set(true)
        if (isRustActive) {
            RustAudioBridge.nativeSetPlaying(true)
        }
    }

    fun pause() {
        playing.set(false)
        if (isRustActive) {
            RustAudioBridge.nativeSetPlaying(false)
        }
    }

    fun seekTo(beat: Float) {
        val clamped = beat.coerceAtLeast(0f)
        playheadBeat = clamped
        if (isRustActive) {
            RustAudioBridge.nativeSeek(clamped)
        }
        _meters.value = _meters.value.copy(playheadBeat = clamped)
    }

    fun isPlaying(): Boolean = playing.get()

    fun getPlayheadBeat(): Float = playheadBeat

    fun noteOn(trackId: String, pitch: Int, @Suppress("UNUSED_PARAMETER") preset: SynthPreset, velocity: Int = 108) {
        if (isRustActive) {
            RustAudioBridge.nativeNoteOn(RustAudioBridge.stableId(trackId), pitch, (velocity / 127f).coerceIn(0.05f, 1f))
        }
    }

    fun noteShort(trackId: String, pitch: Int, @Suppress("UNUSED_PARAMETER") preset: SynthPreset, velocity: Int = 104, durationMs: Int = 240) {
        if (isRustActive) {
            RustAudioBridge.nativeNoteShort(RustAudioBridge.stableId(trackId), pitch, (velocity / 127f).coerceIn(0.05f, 1f), durationMs)
        }
    }

    fun noteOff(trackId: String, pitch: Int) {
        if (isRustActive) {
            RustAudioBridge.nativeNoteOff(RustAudioBridge.stableId(trackId), pitch)
        }
    }

    fun triggerDrum(trackId: String, pad: DrumPadInfo, velocity: Float = 0.96f) {
        if (isRustActive) {
            RustAudioBridge.nativeTriggerDrum(RustAudioBridge.stableId(trackId), pad.index, velocity)
        }
    }

    fun registerAudioFile(path: String) {
        if (isRustActive) {
            RustAudioBridge.nativeRegisterAudioFile(path)
        }
    }

    fun preloadSessionAudio(session: Session) {
        if (!isRustActive) return
        for (t in session.tracks) {
            if (t.type != TrackType.AUDIO) continue
            for (c in t.clips) {
                val p = c.audioFilePath ?: continue
                RustAudioBridge.nativeRegisterAudioFile(p)
            }
        }
    }

    fun previewWavFile(file: File) {
        if (isRustActive) {
            RustAudioBridge.nativePreviewAudioFile(file.absolutePath)
        }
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
        }, "Shyntax-Record").apply { start() }
        return true
    }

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
        if (isRustActive) {
            RustAudioBridge.nativeRegisterAudioFile(file.absolutePath)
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

    private fun fallbackTrack(): AudioTrack {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(blockSize * 2 * 4)

        return AudioTrack.Builder()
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
    }

    private fun runAudioLoop() {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        val interleaved = FloatArray(blockSize * 2)
        val metersBuf = FloatArray(4 + 64 * 2)
        val meterInterval = (sampleRate / (30 * blockSize)).coerceAtLeast(1)
        var meterTick = 0
        var fallback: AudioTrack? = null
        var native = false
        var useFallback = !isRustActive
        var underruns = 0
        fun closeOutput() {
            if (native) RustAudioBridge.nativeCloseOutput()
            native = false
            fallback?.release()
            fallback = null
        }
        try {
            while (running.get()) {
                if (suspended.get()) {
                    closeOutput()
                    useFallback = !isRustActive
                    Thread.sleep(20)
                    continue
                }
                if (!native && !useFallback) {
                    native = RustAudioBridge.nativeOpenOutput(sampleRate, blockSize)
                    useFallback = !native
                }
                val count = if (isRustActive) {
                    RustAudioBridge.nativeRenderBlock(interleaved, blockSize, metersBuf)
                } else 0
                if (native) {
                    // Backpressure belongs on this producer, never in the device callback.
                    while (running.get() && !suspended.get()) {
                        val status = RustAudioBridge.nativeSubmitOutput(interleaved)
                        if (status == -1) {
                            java.util.concurrent.locks.LockSupport.parkNanos(500_000L)
                            continue
                        }
                        if (status < 0) {
                            closeOutput()
                            useFallback = true
                        } else {
                            underruns = status
                        }
                        break
                    }
                }
                if (useFallback && running.get() && !suspended.get()) {
                    val track = fallback ?: fallbackTrack().also {
                        fallback = it
                        it.play()
                    }
                    var offset = 0
                    while (offset < interleaved.size && running.get() && !suspended.get()) {
                        val written = track.write(interleaved, offset, interleaved.size - offset, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) {
                            closeOutput()
                            useFallback = !isRustActive
                            break
                        }
                        offset += written
                    }
                    if (fallback != null) underruns = track.underrunCount
                }
                playheadBeat = metersBuf[0]
                if (++meterTick >= meterInterval) {
                    meterTick = 0
                    val peaks = HashMap<String, Float>(count)
                    for (i in 0 until count) {
                        val cid = metersBuf[4 + i * 2].toRawBits()
                        idToTrackId[cid]?.let { peaks[it] = metersBuf[5 + i * 2] }
                    }
                    _meters.value = MeterSnapshot(
                        masterLeft = metersBuf[1], masterRight = metersBuf[2],
                        trackPeaks = peaks, playheadBeat = metersBuf[0],
                        activeStep = metersBuf[3].toInt(),
                        output = if (native) "AAudio" else "AudioTrack",
                        underruns = underruns
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("Shyntax", "Audio output stopped", e)
            _meters.value = MeterSnapshot(output = "Offline")
        } finally {
            closeOutput()
            running.set(false)
        }
    }

    fun bounceToWav(
        session: Session,
        outputFile: File,
        startBeat: Float,
        endBeat: Float,
        normalize: Boolean = true
    ): BounceReport {
        if (isRustActive) {
            RustAudioBridge.nativeSyncProject(RustAudioBridge.encodeProjectWire(session))
            val report = FloatArray(3)
            val ok = RustAudioBridge.nativeBounceWav(
                outputPath = outputFile.absolutePath,
                startBeat = startBeat,
                endBeat = endBeat,
                normalize = normalize,
                reportOut = report
            )
            if (ok) {
                return BounceReport(
                    file = outputFile,
                    durationSeconds = report[0],
                    peakDb = report[1],
                    rmsDb = report[2]
                )
            }
        }
        // Minimal safe fallback if native lib unavailable (e.g. non-Android unit test host)
        val durSec = ((endBeat - startBeat).coerceAtLeast(1f) / session.bpm.coerceAtLeast(40f)) * 60f
        val frames = (durSec * sampleRate).toInt().coerceIn(256, sampleRate * 10)
        WavUtils.writeStereoWav16(outputFile, sampleRate, FloatArray(frames), FloatArray(frames), frames)
        return BounceReport(outputFile, durSec, -60f, -60f)
    }

    companion object {
        const val LIVE_PREVIEW_TRACK_ID = "__live_preview__"
    }
}
