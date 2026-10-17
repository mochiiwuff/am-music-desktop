package app.ammusic.audio

import java.io.EOFException
import java.io.IOException

internal const val UnknownSize = -1L

internal class ByteReader(private val input: MediaInput) {
    private val buffer = ByteArray(64 * 1024)
    private var bufferStart = 0L
    private var bufferEnd = 0L

    var position = 0L
        private set

    val length: Long get() = input.length

    fun seek(to: Long) {
        position = to
    }

    fun skip(count: Long) {
        position += count
    }

    fun byte(): Int {
        ensure()
        return buffer[(position++ - bufferStart).toInt()].toInt() and 0xFF
    }

    fun bytes(count: Int): ByteArray {
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            ensure()
            val take = minOf(count - done, (bufferEnd - position).toInt())
            System.arraycopy(buffer, (position - bufferStart).toInt(), out, done, take)
            done += take
            position += take
        }
        return out
    }

    fun elementId(): Long {
        val first = byte()
        val length = Integer.numberOfLeadingZeros(first) - 23
        if (length !in 1..4) throw IOException("identifiant EBML invalide")
        var value = first.toLong()
        repeat(length - 1) { value = (value shl 8) or byte().toLong() }
        return value
    }

    fun elementSize(): Long {
        val (value, length) = vint()
        return if (value == (1L shl (7 * length)) - 1) UnknownSize else value
    }

    fun vint(): Pair<Long, Int> {
        val first = byte()
        val length = Integer.numberOfLeadingZeros(first) - 23
        if (length !in 1..8) throw IOException("entier EBML invalide")
        var value = (first and (0xFF shr length)).toLong()
        repeat(length - 1) { value = (value shl 8) or byte().toLong() }
        return value to length
    }

    fun signedVint(): Long {
        val (value, length) = vint()
        return value - ((1L shl (7 * length - 1)) - 1)
    }

    fun unsigned(size: Long): Long {
        var value = 0L
        repeat(size.toInt()) { value = (value shl 8) or byte().toLong() }
        return value
    }

    fun float(size: Long): Double = when (size) {
        4L -> Float.fromBits(unsigned(4).toInt()).toDouble()
        8L -> Double.fromBits(unsigned(8))
        else -> {
            skip(size)
            0.0
        }
    }

    fun string(size: Long): String = bytes(size.toInt()).decodeToString().trimEnd('\u0000')

    private fun ensure() {
        if (position in bufferStart until bufferEnd) return
        val read = input.read(position, buffer, 0, buffer.size)
        if (read <= 0) throw EOFException()
        bufferStart = position
        bufferEnd = position + read
    }
}
