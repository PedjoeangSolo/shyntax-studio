package studio.shyntax.soundcraft.audio

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

data class DecodedAudio(
    val sampleRate: Int,
    val channels: Int,
    val monoSamples: FloatArray
)

data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val durationSec: Float
)

object WavUtils {
    /**
     * Reads WAV header metadata only (O(1) memory) to obtain exact sampleRate and duration.
     */
    fun readWavInfo(file: File): WavInfo? {
        if (!file.exists() || file.length() < 44L) return null
        return try {
            val head = ByteArray(minOf(4096L, file.length()).toInt())
            FileInputStream(file).use { it.read(head) }
            if (head.size < 44) return null
            val bb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            if (String(head, 0, 4) != "RIFF" || String(head, 8, 4) != "WAVE") return null
            var pos = 12
            var sampleRate = 44100
            var channels = 1
            var bits = 16
            var dataSize = (file.length() - 44L).coerceAtLeast(0L)
            while (pos + 8 <= head.size) {
                val id = String(head, pos, 4)
                val size = bb.getInt(pos + 4).toLong() and 0xFFFFFFFFL
                val chunkData = pos + 8
                if (id == "fmt " && chunkData + 16 <= head.size) {
                    channels = bb.getShort(chunkData + 2).toInt().coerceAtLeast(1)
                    sampleRate = bb.getInt(chunkData + 4).coerceAtLeast(8000)
                    bits = bb.getShort(chunkData + 14).toInt().coerceAtLeast(8)
                } else if (id == "data") {
                    dataSize = size.coerceAtMost((file.length() - chunkData).coerceAtLeast(0L))
                    break
                }
                pos = chunkData + size.toInt() + (size.toInt() and 1)
            }
            val bytesPerFrame = channels * (bits / 8).coerceAtLeast(1)
            val frames = dataSize / bytesPerFrame
            WavInfo(sampleRate, channels, bits, frames.toFloat() / sampleRate.toFloat())
        } catch (_: Exception) {
            null
        }
    }
    /**
     * Write interleaved 16-bit PCM WAV from stereo float arrays.
     */
    fun writeStereoWav16(
        file: File,
        sampleRate: Int,
        left: FloatArray,
        right: FloatArray,
        frames: Int
    ) {
        val channels = 2
        val byteRate = sampleRate * channels * 2
        val dataSize = frames * channels * 2
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray())
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray())
            header.put("fmt ".toByteArray())
            header.putInt(16)
            header.putShort(1) // PCM
            header.putShort(channels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort((channels * 2).toShort())
            header.putShort(16)
            header.put("data".toByteArray())
            header.putInt(dataSize)
            out.write(header.array())

            val chunk = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                if (chunk.remaining() < 4) {
                    out.write(chunk.array(), 0, chunk.position())
                    chunk.clear()
                }
                val sl = (left[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                val sr = (right[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                chunk.putShort(sl)
                chunk.putShort(sr)
            }
            if (chunk.position() > 0) {
                out.write(chunk.array(), 0, chunk.position())
            }
        }
    }

    /**
     * Write mono 16-bit PCM WAV from ShortArray (used for mic recording).
     */
    fun writeMonoWav16(file: File, sampleRate: Int, samples: ShortArray, length: Int) {
        val dataSize = length * 2
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray())
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray())
            header.put("fmt ".toByteArray())
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRate)
            header.putInt(sampleRate * 2)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray())
            header.putInt(dataSize)
            out.write(header.array())

            val buf = ByteBuffer.allocate(length * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until length) buf.putShort(samples[i])
            out.write(buf.array())
        }
    }

    /**
     * Simple 16-bit PCM WAV reader (mono or stereo -> mono float buffer).
     */
    fun readWavMono(file: File): DecodedAudio? {
        if (!file.exists() || file.length() < 44) return null
        return try {
            val bytes = FileInputStream(file).use { it.readBytes() }
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val riff = String(bytes, 0, 4)
            val wave = String(bytes, 8, 4)
            if (riff != "RIFF" || wave != "WAVE") return null

            var pos = 12
            var sampleRate = 44100
            var channels = 1
            var bitsPerSample = 16
            var dataOffset = -1
            var dataSize = 0

            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4)
                val size = bb.getInt(pos + 4)
                val chunkData = pos + 8
                if (id == "fmt " && chunkData + 16 <= bytes.size) {
                    channels = bb.getShort(chunkData + 2).toInt().coerceAtLeast(1)
                    sampleRate = bb.getInt(chunkData + 4).coerceAtLeast(8000)
                    bitsPerSample = bb.getShort(chunkData + 14).toInt()
                } else if (id == "data") {
                    dataOffset = chunkData
                    dataSize = size.coerceAtMost(bytes.size - chunkData)
                    break
                }
                pos = chunkData + size + (size and 1)
            }

            if (dataOffset < 0 || bitsPerSample != 16 || dataSize <= 0) return null
            val frameSize = channels * 2
            val frames = dataSize / frameSize
            val mono = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until channels) {
                    val sample = bb.getShort(dataOffset + f * frameSize + c * 2)
                    sum += sample / 32768f
                }
                mono[f] = (sum / channels).coerceIn(-1f, 1f)
            }
            DecodedAudio(sampleRate, channels, mono)
        } catch (_: Exception) {
            null
        }
    }

    fun computePeaks(samples: FloatArray, buckets: Int = 96): List<Float> {
        if (samples.isEmpty() || buckets <= 0) return emptyList()
        val step = (samples.size.toFloat() / buckets).coerceAtLeast(1f)
        return List(buckets) { b ->
            val start = (b * step).toInt().coerceIn(0, samples.lastIndex)
            val end = ((b + 1) * step).toInt().coerceIn(start + 1, samples.size)
            var peak = 0f
            for (i in start until end) {
                val a = abs(samples[i])
                if (a > peak) peak = a
            }
            peak.coerceIn(0f, 1f)
        }
    }

    /**
     * Computes waveform peaks directly from a 16-bit mono PCM WAV on disk in O(1) memory.
     */
    fun computePeaksFromWavFile(file: File, buckets: Int = 96): List<Float> {
        if (!file.exists() || file.length() <= 44L || buckets <= 0) return emptyList()
        val dataBytes = file.length() - 44L
        val totalSamples = (dataBytes / 2L).coerceAtLeast(1L)
        val samplesPerBucket = (totalSamples.toDouble() / buckets.toDouble()).coerceAtLeast(1.0)
        val peaks = MutableList(buckets) { 0f }
        return try {
            FileInputStream(file).use { fis ->
                if (fis.skip(44L) < 44L) return emptyList()
                val buf = ByteArray(4096)
                var sampleIndex = 0L
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 1) break
                    val validBytes = read and 1.inv()
                    var i = 0
                    while (i < validBytes) {
                        val lo = buf[i].toInt() and 0xFF
                        val hi = buf[i + 1].toInt()
                        val sample = ((hi shl 8) or lo).toShort()
                        val amp = abs(sample.toInt()) / 32768f
                        val b = (sampleIndex / samplesPerBucket).toInt().coerceIn(0, buckets - 1)
                        if (amp > peaks[b]) peaks[b] = amp.coerceIn(0f, 1f)
                        sampleIndex++
                        i += 2
                    }
                }
            }
            peaks
        } catch (_: Exception) {
            emptyList()
        }
    }
}
