package app.ammusic.audio

import net.sourceforge.jaad.aac.Decoder
import net.sourceforge.jaad.aac.SampleBuffer
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.min

internal class AacSession(private val raf: RandomAccessFile) : AutoCloseable {
    private val demuxer = Mp4Aac(raf)
    private val decoder = Decoder(demuxer.decoderConfig)
    private val buffer = SampleBuffer()
    val durationMs: Long = demuxer.durationMs
    val sampleRate: Int = demuxer.sampleRate
    val channels: Int = demuxer.channels

    fun seek(positionMs: Long) {
        demuxer.seekMs(positionMs.coerceAtLeast(0L))
    }

    fun nextPcm(targetRate: Int, targetChannels: Int): FloatArray? {
        val frame = demuxer.readNext() ?: return null
        decoder.decodeFrame(frame, buffer)
        val bits = buffer.bitsPerSample.coerceAtLeast(16)
        val srcRate = buffer.sampleRate.coerceAtLeast(sampleRate)
        val srcChannels = buffer.channels.coerceAtLeast(channels)
        val pcm = toFloat(buffer.data, bits, buffer.isBigEndian, srcChannels)
        val frames = pcm.size / srcChannels
        val stereo = if (srcChannels == 1 && targetChannels == 2) {
            FloatArray(frames * 2).also { out ->
                for (i in 0 until frames) {
                    out[i * 2] = pcm[i]
                    out[i * 2 + 1] = pcm[i]
                }
            }
        } else if (srcChannels >= 2) {
            FloatArray(frames * 2).also { out ->
                for (i in 0 until frames) {
                    out[i * 2] = pcm[i * srcChannels]
                    out[i * 2 + 1] = pcm[i * srcChannels + 1]
                }
            }
        } else {
            pcm
        }
        return if (srcRate == targetRate) stereo else resample(stereo, frames, srcRate, targetRate)
    }

    override fun close() {
        runCatching { raf.close() }
    }

    private fun toFloat(data: ByteArray, bits: Int, bigEndian: Boolean, channels: Int): FloatArray {
        val bytes = (bits + 7) / 8
        val samples = data.size / bytes
        val out = FloatArray(samples)
        var i = 0
        var o = 0
        while (i + bytes <= data.size && o < samples) {
            val sample = when (bytes) {
                1 -> (data[i].toInt() and 0xFF) - 128
                2 -> {
                    val lo = data[i].toInt() and 0xFF
                    val hi = data[i + 1].toInt() and 0xFF
                    val packed = if (bigEndian) (hi shl 8) or lo else lo or (hi shl 8)
                    packed.toShort().toInt()
                }
                else -> {
                    val b0 = data[i].toInt() and 0xFF
                    val b1 = data[i + 1].toInt() and 0xFF
                    val b2 = data[i + 2].toInt() and 0xFF
                    val packed = if (bigEndian) (b0 shl 16) or (b1 shl 8) or b2 else b0 or (b1 shl 8) or (b2 shl 16)
                    if (packed and 0x800000 != 0) packed or -0x1000000 else packed
                }
            }
            val max = when (bytes) {
                1 -> 128f
                2 -> 32768f
                else -> 8388608f
            }
            out[o++] = sample / max
            i += bytes
        }
        return if (o == samples) out else out.copyOf(o)
    }

    private fun resample(input: FloatArray, srcFrames: Int, srcRate: Int, dstRate: Int): FloatArray {
        if (srcFrames <= 0) return FloatArray(0)
        val dstFrames = ((srcFrames.toLong() * dstRate + srcRate - 1) / srcRate).toInt().coerceAtLeast(1)
        val out = FloatArray(dstFrames * 2)
        for (i in 0 until dstFrames) {
            val pos = i.toDouble() * srcRate / dstRate
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = min(i0 + 1, srcFrames - 1)
            val t = (pos - i0).toFloat()
            for (c in 0 until 2) {
                val a = input[i0 * 2 + c]
                val b = input[i1 * 2 + c]
                out[i * 2 + c] = a + (b - a) * t
            }
        }
        return out
    }
}

internal fun openAac(input: MediaInput): AacSession {
    val raf = when (input) {
        is FileInput -> RandomAccessFile(input.file, "r")
        is GrowingInput -> {
            input.awaitFinished()
            RandomAccessFile(input.path, "r")
        }
        else -> throw IOException("source AAC non supportée")
    }
    return try {
        AacSession(raf)
    } catch (error: Throwable) {
        runCatching { raf.close() }
        throw error
    }
}

internal fun sniffContainer(input: MediaInput): String {
    val head = ByteArray(12)
    val read = input.read(0, head, 0, head.size)
    if (read >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte()) {
        return "webm"
    }
    if (read >= 8) {
        val type = String(head, 4, 4, Charsets.US_ASCII)
        if (type == "ftyp" || type == "moov" || type == "mdat" || type == "wide" || type == "free") return "mp4"
    }
    return "webm"
}
