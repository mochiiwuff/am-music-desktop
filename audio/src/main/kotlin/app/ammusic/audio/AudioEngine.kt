package app.ammusic.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val BlockFrames = 1_024
private const val RampFrames = SampleRate * 12 / 1000

interface EngineListener {
    fun onTransition(key: Any?)

    fun onEnded(key: Any?)

    fun onFailed(key: Any?, error: Throwable)

    fun onDeviceFailed(error: Throwable) {}
}

class AudioEngine(
    private val listener: EngineListener,
    private val createOutput: (device: String?) -> AudioOutput = ::SpeakerOutput,
) {
    private val lock = Object()
    private var current: DecodedTrack? = null
    private var next: DecodedTrack? = null
    private var outgoing: DecodedTrack? = null
    private var fadeLength = 0
    private var fadeDone = 0
    private var playing = false
    private var flush = false
    private var fadeIn = false
    private var device: String? = null
    private var deviceChanged = false
    private var running = true
    private var output: AudioOutput? = null

    @Volatile
    var volume = 1f

    @Volatile
    var crossfadeMs = 0L

    @Volatile
    private var equalizerGains: List<Float>? = null

    @Volatile
    private var equalizerChanged = false

    private var level = 0f
    private var appliedVolume = 1f
    private val equalizer = Equalizer()
    private val mix = FloatArray(BlockFrames * Channels)
    private val scratch = FloatArray(BlockFrames * Channels)
    private val bytes = ByteArray(BlockFrames * Channels * 2)

    private val thread = Thread(::loop, "audio-output").apply {
        isDaemon = true
        priority = Thread.MAX_PRIORITY
        start()
    }

    val isPlaying: Boolean get() = synchronized(lock) { playing }

    val currentKey: Any? get() = synchronized(lock) { current?.key }

    val queuedKey: Any? get() = synchronized(lock) { next?.key }

    val positionMs: Long
        get() = synchronized(lock) {
            val track = current ?: return 0L
            val queued = output?.queuedFrames ?: 0
            (track.positionMs - queued * 1000L / SampleRate).coerceAtLeast(0L)
        }

    val durationMs: Long get() = synchronized(lock) { current?.durationMs ?: -1L }

    val isBuffering: Boolean get() = synchronized(lock) { playing && current?.isStarving == true }

    fun play(track: DecodedTrack, start: Boolean = true) = synchronized(lock) {
        current?.close()
        outgoing?.close()
        outgoing = null
        current = track
        playing = start
        flush = true
        fadeIn = true
        lock.notifyAll()
    }

    fun queue(track: DecodedTrack?) {
        val previous = synchronized(lock) {
            val old = next
            next = track
            lock.notifyAll()
            old
        }
        if (previous != null && previous !== track) previous.close()
    }

    fun resume() = synchronized(lock) {
        if (current == null) return
        playing = true
        lock.notifyAll()
    }

    fun pause() = synchronized(lock) {
        playing = false
        lock.notifyAll()
    }

    fun seek(positionMs: Long) = synchronized(lock) {
        outgoing?.close()
        outgoing = null
        current?.seek(positionMs)
        flush = true
        fadeIn = true
        lock.notifyAll()
    }

    fun stop() = synchronized(lock) {
        current?.close()
        outgoing?.close()
        next?.close()
        current = null
        outgoing = null
        next = null
        playing = false
        flush = true
        lock.notifyAll()
    }

    fun setEqualizer(gainsDb: List<Float>?) {
        equalizerGains = gainsDb
        equalizerChanged = true
    }

    fun setDevice(name: String?) = synchronized(lock) {
        if (device == name) return
        device = name
        deviceChanged = true
        lock.notifyAll()
    }

    fun shutdown() {
        stop()
        synchronized(lock) {
            running = false
            lock.notifyAll()
        }
        thread.join(1_000)
        output?.close()
    }

    private fun loop() {
        while (true) {
            val idle = synchronized(lock) {
                if (!running) return
                isIdle()
            }
            if (idle) {
                rest()
                continue
            }
            val sink = ensureOutput() ?: continue
            if (equalizerChanged) {
                equalizerChanged = false
                equalizer.set(equalizerGains)
            }
            var transition: DecodedTrack? = null
            var ended: DecodedTrack? = null
            var failed: DecodedTrack? = null
            val frames = synchronized(lock) {
                if (flush) {
                    sink.flush()
                    flush = false
                }
                if (fadeIn) {
                    level = 0f
                    fadeIn = false
                }
                if (!sink.isRunning) sink.start()
                mix.fill(0f)
                var produced = 0
                val track = current
                if (track != null) {
                    produced = readInto(track, 0, BlockFrames, fadeGain(incoming = true))
                    if (track.failure != null) {
                        failed = track
                        current = null
                    } else if (produced < BlockFrames && track.isEnded) {
                        val following = next
                        next = null
                        current = following
                        track.close()
                        if (following != null) {
                            transition = following
                            produced += readInto(following, produced, BlockFrames - produced, 1f)
                        } else {
                            ended = track
                        }
                    }
                }
                val fading = outgoing
                if (fading != null) {
                    produced = maxOf(produced, readInto(fading, 0, BlockFrames, fadeGain(incoming = false)))
                    fadeDone += BlockFrames
                    if (fading.isEnded || fadeDone >= fadeLength || fading.failure != null) {
                        fading.close()
                        outgoing = null
                    }
                }
                startCrossfade()?.let { transition = it }
                produced
            }
            failed?.let {
                it.close()
                listener.onFailed(it.key, it.failure ?: IllegalStateException("lecture impossible"))
            }
            ended?.let { listener.onEnded(it.key) }
            transition?.let { listener.onTransition(it.key) }
            if (frames == 0) {
                Thread.sleep(4)
                continue
            }
            equalizer.process(mix, frames)
            write(sink, frames)
        }
    }

    private fun isIdle() = current == null && outgoing == null || !playing && level <= 0f

    private fun readInto(track: DecodedTrack, offset: Int, frames: Int, fade: Float): Int {
        val count = track.read(scratch, 0, frames)
        val gain = track.gain * fade
        for (index in 0 until count * Channels) mix[offset * Channels + index] += scratch[index] * gain
        return count
    }

    private fun fadeGain(incoming: Boolean): Float {
        if (outgoing == null || fadeLength <= 0) return 1f
        val t = (fadeDone.toFloat() / fadeLength).coerceIn(0f, 1f) * PI.toFloat() / 2f
        return if (incoming) sin(t) else cos(t)
    }

    private fun startCrossfade(): DecodedTrack? {
        val track = current ?: return null
        val following = next ?: return null
        val length = crossfadeMs
        if (length <= 0 || outgoing != null || following.bufferedFrames < SampleRate / 2) return null
        val duration = track.durationMs
        if (duration <= length * 3) return null
        val remaining = duration - track.positionMs
        if (remaining > length || remaining < 600) return null
        outgoing = track
        current = following
        next = null
        fadeLength = (remaining * SampleRate / 1000).toInt()
        fadeDone = 0
        return following
    }

    private fun write(sink: AudioOutput, frames: Int) {
        val target = if (playing) 1f else 0f
        val volumeTarget = volume
        for (frame in 0 until frames) {
            if (level == 0f) {
                appliedVolume = volumeTarget
            } else if (appliedVolume != volumeTarget) {
                val step = 1f / (RampFrames * 4)
                appliedVolume = if (appliedVolume < volumeTarget) minOf(volumeTarget, appliedVolume + step) else maxOf(volumeTarget, appliedVolume - step)
            }
            if (level != target) level = if (level < target) minOf(target, level + 1f / RampFrames) else maxOf(target, level - 1f / RampFrames)
            val gain = level * appliedVolume * appliedVolume
            for (channel in 0 until Channels) {
                val value = ((mix[frame * Channels + channel] * gain).coerceIn(-1f, 1f) * 32767f).toInt()
                val at = (frame * Channels + channel) * 2
                bytes[at] = value.toByte()
                bytes[at + 1] = (value shr 8).toByte()
            }
        }
        sink.write(bytes, frames * Channels * 2)
    }

    private fun rest() {
        val sink = synchronized(lock) { output }
        val discard = synchronized(lock) { flush.also { flush = false } }
        if (sink != null && sink.isRunning) {
            if (discard) sink.flush() else sink.drain()
            sink.stop()
        } else if (discard) {
            sink?.flush()
        }
        synchronized(lock) {
            if (running && isIdle()) lock.wait(200)
        }
    }

    private fun ensureOutput(): AudioOutput? {
        val (existing, wanted, changed) = synchronized(lock) { Triple(output, device, deviceChanged) }
        if (existing != null && !changed) return existing
        existing?.close()
        val opened = runCatching { createOutput(wanted) }
        synchronized(lock) {
            deviceChanged = false
            output = opened.getOrNull()
            if (opened.isFailure) playing = false
        }
        opened.exceptionOrNull()?.let(listener::onDeviceFailed)
        return opened.getOrNull()
    }
}
