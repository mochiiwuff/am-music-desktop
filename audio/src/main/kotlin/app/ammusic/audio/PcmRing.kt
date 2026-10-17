package app.ammusic.audio

internal class PcmRing(private val capacity: Int) {
    private val data = FloatArray(capacity * Channels)
    private var head = 0
    private var tail = 0

    var size = 0
        private set

    val free: Int get() = capacity - size

    fun write(source: FloatArray, from: Int, frames: Int): Int {
        val count = minOf(frames, free)
        for (index in 0 until count) {
            val target = tail * Channels
            val origin = (from + index) * Channels
            data[target] = source[origin]
            data[target + 1] = source[origin + 1]
            tail = (tail + 1) % capacity
        }
        size += count
        return count
    }

    fun read(target: FloatArray, from: Int, frames: Int): Int {
        val count = minOf(frames, size)
        for (index in 0 until count) {
            val origin = head * Channels
            val destination = (from + index) * Channels
            target[destination] = data[origin]
            target[destination + 1] = data[origin + 1]
            head = (head + 1) % capacity
        }
        size -= count
        return count
    }

    fun clear() {
        head = 0
        tail = 0
        size = 0
    }
}
