package app.ammusic.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

val EqualizerFrequencies = listOf(31f, 62f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f)

internal class Equalizer {
    private val filters = Array(EqualizerFrequencies.size) { Biquad() }
    private var enabled = false
    private var preamp = 1f

    fun set(gainsDb: List<Float>?) {
        if (gainsDb == null || gainsDb.all { it == 0f }) {
            enabled = false
            return
        }
        EqualizerFrequencies.forEachIndexed { index, frequency -> filters[index].peaking(frequency, gainsDb.getOrElse(index) { 0f }, 1.1f) }
        preamp = 10f.pow(-(gainsDb.maxOrNull() ?: 0f).coerceAtLeast(0f) / 20f)
        if (!enabled) filters.forEach { it.reset() }
        enabled = true
    }

    fun process(buffer: FloatArray, frames: Int) {
        if (!enabled) return
        for (frame in 0 until frames) {
            var left = buffer[frame * 2] * preamp
            var right = buffer[frame * 2 + 1] * preamp
            for (filter in filters) {
                left = filter.left(left)
                right = filter.right(right)
            }
            buffer[frame * 2] = left
            buffer[frame * 2 + 1] = right
        }
    }
}

private class Biquad {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var l1 = 0f
    private var l2 = 0f
    private var lo1 = 0f
    private var lo2 = 0f
    private var r1 = 0f
    private var r2 = 0f
    private var ro1 = 0f
    private var ro2 = 0f

    fun peaking(frequency: Float, gainDb: Float, q: Float) {
        val a = 10.0.pow(gainDb / 40.0)
        val w = 2 * PI * frequency / SampleRate
        val alpha = sin(w) / (2 * q)
        val norm = 1 + alpha / a
        b0 = ((1 + alpha * a) / norm).toFloat()
        b1 = (-2 * cos(w) / norm).toFloat()
        b2 = ((1 - alpha * a) / norm).toFloat()
        a1 = b1
        a2 = ((1 - alpha / a) / norm).toFloat()
    }

    fun reset() {
        l1 = 0f; l2 = 0f; lo1 = 0f; lo2 = 0f
        r1 = 0f; r2 = 0f; ro1 = 0f; ro2 = 0f
    }

    fun left(input: Float): Float {
        val output = b0 * input + b1 * l1 + b2 * l2 - a1 * lo1 - a2 * lo2
        l2 = l1; l1 = input
        lo2 = lo1; lo1 = output
        return output
    }

    fun right(input: Float): Float {
        val output = b0 * input + b1 * r1 + b2 * r2 - a1 * ro1 - a2 * ro2
        r2 = r1; r1 = input
        ro2 = ro1; ro1 = output
        return output
    }
}
