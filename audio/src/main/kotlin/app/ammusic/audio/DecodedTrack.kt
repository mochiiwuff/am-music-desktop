package app.ammusic.audio

import io.github.jaredmdobson.concentus.OpusDecoder
import java.io.Closeable

const val SampleRate = 48_000
const val Channels = 2
private const val MaxFrameSamples = 5_760
private const val BufferedSeconds = 3
private const val PreRollMs = 80L

class DecodedTrack(
    val key: Any?,
    private val open: () -> MediaInput,
    startMs: Long = 0L,
) : Closeable {
    private val lock = Object()
    private val ring = PcmRing(SampleRate * BufferedSeconds)
    private var seekTarget = startMs.coerceAtLeast(0L)
    private var generation = 0
    private var finished = false
    private var consumed = startMs.coerceAtLeast(0L) * SampleRate / 1000
    private var input: MediaInput? = null

    @Volatile
    private var closed = false

    @Volatile
    var durationMs = -1L
        private set

    @Volatile
    var failure: Throwable? = null
        private set

    @Volatile
    var gain = 1f

    val positionMs: Long get() = synchronized(lock) { consumed * 1000 / SampleRate }

    val bufferedFrames: Int get() = synchronized(lock) { ring.size }

    val isEnded: Boolean get() = synchronized(lock) { finished && ring.size == 0 }

    val isStarving: Boolean get() = synchronized(lock) { !finished && ring.size == 0 && failure == null }

    private val thread = Thread(::decode, "decode").apply {
        isDaemon = true
        start()
    }

    fun read(target: FloatArray, from: Int, frames: Int): Int = synchronized(lock) {
        val count = ring.read(target, from, frames)
        consumed += count
        if (count > 0) lock.notifyAll()
        count
    }

    fun seek(positionMs: Long) = synchronized(lock) {
        ring.clear()
        seekTarget = positionMs.coerceAtLeast(0L)
        consumed = seekTarget * SampleRate / 1000
        generation++
        finished = false
        lock.notifyAll()
    }

    override fun close() {
        closed = true
        val opened = synchronized(lock) {
            lock.notifyAll()
            input
        }
        runCatching { opened?.close() }
    }

    private fun decode() {
        try {
            val source = open()
            synchronized(lock) { input = source }
            if (closed) {
                source.close()
                return
            }
            when (sniffContainer(source)) {
                "mp4" -> decodeAac(source)
                else -> decodeOpus(source)
            }
        } catch (error: Throwable) {
            if (!closed) failure = error
        } finally {
            synchronized(lock) { input }?.let { runCatching { it.close() } }
        }
    }

    private fun decodeOpus(source: MediaInput) {
        val demuxer = WebmDemuxer(source)
        demuxer.open()
        durationMs = demuxer.durationMs
        val decoder = OpusDecoder(SampleRate, Channels)
        val pcm = ShortArray(MaxFrameSamples * Channels)
        val frames = FloatArray(MaxFrameSamples * Channels)
        var target = -1L
        var discard = 0L
        var current = -1
        while (!closed) {
            val request = synchronized(lock) {
                val wanted = seekTarget
                seekTarget = -1L
                current = generation
                wanted
            }
            if (request >= 0) {
                if (request == 0L) demuxer.rewind() else demuxer.seek((request - PreRollMs).coerceAtLeast(0L))
                decoder.resetState()
                target = request * SampleRate / 1000
            }
            val packet = demuxer.nextPacket()
            if (packet == null) {
                synchronized(lock) {
                    if (generation == current && seekTarget < 0) {
                        finished = true
                        while (!closed && seekTarget < 0) lock.wait()
                    }
                }
                continue
            }
            if (target >= 0) {
                discard = (target - packet.timeNs * SampleRate / 1_000_000_000L).coerceAtLeast(0L)
                target = -1L
            }
            val samples = decoder.decode(packet.data, 0, packet.data.size, pcm, 0, MaxFrameSamples, false)
            if (samples <= 0) continue
            val skipped = minOf(discard, samples.toLong()).toInt()
            discard -= skipped
            if (skipped == samples) continue
            for (index in skipped * Channels until samples * Channels) frames[index - skipped * Channels] = pcm[index] / 32768f
            push(frames, samples - skipped, current)
        }
    }

    private fun decodeAac(source: MediaInput) {
        openAac(source).use { session ->
            durationMs = session.durationMs
            var discard = 0L
            var current = -1
            while (!closed) {
                val request = synchronized(lock) {
                    val wanted = seekTarget
                    seekTarget = -1L
                    current = generation
                    wanted
                }
                if (request >= 0) {
                    session.seek((request - PreRollMs).coerceAtLeast(0L))
                    discard = request * SampleRate / 1000
                }
                val pcm = session.nextPcm(SampleRate, Channels)
                if (pcm == null) {
                    synchronized(lock) {
                        if (generation == current && seekTarget < 0) {
                            finished = true
                            while (!closed && seekTarget < 0) lock.wait()
                        }
                    }
                    continue
                }
                val frames = pcm.size / Channels
                if (discard > 0) {
                    val skip = minOf(discard, frames.toLong()).toInt()
                    discard -= skip
                    if (skip >= frames) continue
                    val kept = frames - skip
                    val sliced = FloatArray(kept * Channels)
                    System.arraycopy(pcm, skip * Channels, sliced, 0, kept * Channels)
                    push(sliced, kept, current)
                } else {
                    push(pcm, frames, current)
                }
            }
        }
    }

    private fun push(frames: FloatArray, count: Int, owner: Int) = synchronized(lock) {
        var written = 0
        while (written < count) {
            if (closed || generation != owner || seekTarget >= 0) return
            val step = ring.write(frames, written, count - written)
            written += step
            if (step == 0) lock.wait(100)
        }
    }
}
