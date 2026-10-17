package app.ammusic.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

class DecodedTrackTest {
    private val tone = File(javaClass.getResource("/tone.webm")!!.toURI())

    @Test
    fun readsTrackHeader() {
        FileInput(tone).use { input ->
            val demuxer = WebmDemuxer(input)
            demuxer.open()
            assertEquals(2, demuxer.track.channels)
            assertTrue(abs(demuxer.durationMs - 3_000) < 30)
            assertTrue(demuxer.nextPacket() != null)
        }
    }

    @Test
    fun decodesWholeFile() {
        val track = DecodedTrack("tone", { FileInput(tone) })
        val frames = drain(track)
        assertNull(track.failure)
        assertTrue("$frames frames", abs(frames - 3 * SampleRate) < SampleRate / 50)
        track.close()
    }

    @Test
    fun seeksToRequestedPosition() {
        val track = DecodedTrack("tone", { FileInput(tone) }, startMs = 2_000)
        val buffer = FloatArray(SampleRate / 10 * Channels)
        var read = 0
        while (read < SampleRate / 10) read += track.read(buffer, read, SampleRate / 10 - read).also { if (it == 0) Thread.sleep(1) }
        assertEquals(2_100, track.positionMs)
        assertTrue(rms(buffer) > 0.05f)
        track.seek(500)
        assertEquals(500, track.positionMs)
        assertTrue(abs(drain(track) - (SampleRate * 5 / 2)) < SampleRate / 50)
        track.close()
    }

    @Test
    fun waitsForDataStillDownloading() {
        val part = File.createTempFile("tone", ".part").apply { deleteOnExit() }
        val input = GrowingInput(part)
        val bytes = tone.readBytes()
        val writer = thread {
            part.outputStream().use { out ->
                bytes.toList().chunked(2_000).forEach { chunk ->
                    out.write(chunk.toByteArray())
                    out.flush()
                    input.advance(part.length())
                    Thread.sleep(15)
                }
            }
            input.finish()
        }
        val track = DecodedTrack("tone", { input })
        val frames = drain(track)
        writer.join()
        assertNull(track.failure)
        assertTrue(abs(frames - 3 * SampleRate) < SampleRate / 50)
        track.close()
    }

    @Test
    fun reportsBrokenDownloads() {
        val part = File.createTempFile("tone", ".part").apply { deleteOnExit() }
        part.writeBytes(tone.readBytes().copyOf(4_000))
        val input = GrowingInput(part).apply { advance(4_000) }
        val track = DecodedTrack("tone", { input })
        Thread.sleep(200)
        input.fail(IllegalStateException("network"))
        repeat(200) { if (track.failure == null) Thread.sleep(10) }
        assertTrue(track.failure != null)
        track.close()
    }

    private fun drain(track: DecodedTrack): Int {
        val buffer = FloatArray(2_048 * Channels)
        var frames = 0
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val count = track.read(buffer, 0, 2_048)
            frames += count
            if (count == 0) {
                if (track.isEnded || track.failure != null) break
                Thread.sleep(1)
            }
        }
        return frames
    }

    private fun rms(samples: FloatArray): Float = sqrt(samples.fold(0f) { sum, value -> sum + value * value } / samples.size)
}
