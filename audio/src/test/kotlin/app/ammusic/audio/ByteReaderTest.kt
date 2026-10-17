package app.ammusic.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class ByteReaderTest {
    private fun reader(vararg bytes: Int): ByteReader {
        val data = ByteArray(bytes.size) { bytes[it].toByte() }
        return ByteReader(object : MediaInput {
            override val length = data.size.toLong()

            override fun read(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (position >= data.size) return -1
                val count = minOf(size, data.size - position.toInt())
                System.arraycopy(data, position.toInt(), buffer, offset, count)
                return count
            }

            override fun close() {}
        })
    }

    @Test
    fun readsElementIds() {
        assertEquals(0x1A45DFA3L, reader(0x1A, 0x45, 0xDF, 0xA3).elementId())
        assertEquals(0xA3L, reader(0xA3).elementId())
    }

    @Test
    fun readsSizes() {
        assertEquals(2L, reader(0x82).elementSize())
        assertEquals(0x1234L, reader(0x52, 0x34).elementSize())
        assertEquals(UnknownSize, reader(0x01, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF).elementSize())
        assertEquals(UnknownSize, reader(0xFF).elementSize())
    }

    @Test
    fun readsSignedLacingSizes() {
        assertEquals(0L, reader(0xBF).signedVint())
        assertEquals(-1L, reader(0xBE).signedVint())
        assertEquals(1L, reader(0xC0).signedVint())
    }
}
