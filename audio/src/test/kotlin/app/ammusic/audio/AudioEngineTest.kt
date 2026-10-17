package app.ammusic.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

class AudioEngineTest {
    private val tone = File(javaClass.getResource("/tone.webm")!!.toURI())

    private class RecordingOutput : AudioOutput {
        @Volatile
        var frames = 0L

        @Volatile
        var peak = 0

        override val queuedFrames = 0
        override var isRunning = false

        override fun start() {
            isRunning = true
        }

        override fun stop() {
            isRunning = false
        }

        override fun flush() {}

        override fun drain() {}

        override fun write(data: ByteArray, length: Int) {
            frames += length / 4
            for (index in 0 until length step 2) {
                val sample = (data[index].toInt() and 0xFF) or (data[index + 1].toInt() shl 8)
                peak = maxOf(peak, abs(sample))
            }
        }

        override fun close() {}
    }

    private class Events : EngineListener {
        val log = CopyOnWriteArrayList<String>()

        override fun onTransition(key: Any?) {
            log += "next:$key"
        }

        override fun onEnded(key: Any?) {
            log += "end:$key"
        }

        override fun onFailed(key: Any?, error: Throwable) {
            log += "fail:$key"
        }
    }

    private fun track(key: String) = DecodedTrack(key, { FileInput(tone) })

    private fun waitFor(events: Events, entry: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (entry !in events.log && System.currentTimeMillis() < deadline) Thread.sleep(5)
        assertTrue("${events.log}", entry in events.log)
    }

    @Test
    fun playsQueuedTracksWithoutGap() {
        val output = RecordingOutput()
        val events = Events()
        val engine = AudioEngine(events) { output }
        engine.play(track("a"))
        engine.queue(track("b"))
        waitFor(events, "end:b")
        assertEquals(listOf("next:b", "end:b"), events.log)
        assertTrue("${output.frames}", abs(output.frames - 6 * SampleRate) < SampleRate / 20)
        engine.shutdown()
    }

    @Test
    fun crossfadesIntoNextTrack() {
        val output = RecordingOutput()
        val events = Events()
        val engine = AudioEngine(events) { output }
        engine.crossfadeMs = 900
        engine.play(track("a"))
        engine.queue(track("b"))
        waitFor(events, "end:b")
        val overlap = 6 * SampleRate - output.frames
        assertTrue("overlap $overlap", overlap in SampleRate * 6 / 10..SampleRate)
        engine.shutdown()
    }

    @Test
    fun appliesVolume() {
        val loud = RecordingOutput()
        AudioEngine(Events()) { loud }.apply {
            play(track("a"))
            Thread.sleep(300)
            shutdown()
        }
        val quiet = RecordingOutput()
        AudioEngine(Events()) { quiet }.apply {
            volume = 0.5f
            play(track("a"))
            Thread.sleep(300)
            shutdown()
        }
        assertTrue(loud.peak > 0)
        assertTrue("${quiet.peak} vs ${loud.peak}", abs(quiet.peak - loud.peak / 4) < loud.peak / 10)
    }

    @Test
    fun pausesAndSeeks() {
        val output = RecordingOutput()
        val events = Events()
        val engine = AudioEngine(events) { output }
        engine.play(track("a"), start = false)
        Thread.sleep(150)
        assertEquals(0L, output.frames)
        engine.seek(2_500)
        engine.resume()
        waitFor(events, "end:a")
        assertTrue("${output.frames}", abs(output.frames - SampleRate / 2) < SampleRate / 20)
        engine.shutdown()
    }
}
