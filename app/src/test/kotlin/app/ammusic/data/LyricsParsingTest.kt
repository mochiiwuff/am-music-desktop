package app.ammusic.data

import app.ammusic.data.lyrics.LyricLine
import app.ammusic.data.lyrics.alignTo
import app.ammusic.data.lyrics.parseLrc
import app.ammusic.data.lyrics.parseTtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LyricsParsingTest {
    @Test
    fun readsLrcWithSeveralStamps() {
        val lines = parseLrc("[00:12.50]Hello\n[00:05.00][00:20.1]Again\n[ar:Someone]")
        assertEquals(listOf(5_000L, 12_500L, 20_100L), lines.map { it.startMs })
        assertEquals("Again", lines.first().text)
    }

    @Test
    fun readsWordTimingFromTtml() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml"><body><div>
            <p begin="00:01.000" end="00:03.000"><span begin="00:01.000" end="00:01.500">Hello</span> <span begin="00:01.600" end="00:02.400">world</span></p>
            <p begin="00:04.000" end="00:05.000">Plain line</p>
            </div></body></tt>
        """.trimIndent()
        val lines = parseTtml(ttml)
        assertEquals(2, lines.size)
        assertEquals("Hello world", lines[0].text)
        assertEquals(listOf("Hello ", "world"), lines[0].words.map { it.text })
        assertEquals(1_600L, lines[0].words[1].startMs)
        assertEquals("Plain line", lines[1].text)
    }

    @Test
    fun ignoresBrokenTtml() {
        assertEquals(emptyList<LyricLine>(), parseTtml("<tt><p begin="))
    }

    @Test
    fun shiftsDetailedLyricsOntoReference() {
        val reference = (0 until 8).map { LyricLine(10_000L + it * 3_000L, "line number $it") }
        val detailed = reference.map { it.copy(startMs = it.startMs - 700) }
        val aligned = alignTo(reference, detailed)
        assertNotNull(aligned)
        assertEquals(reference.map { it.startMs }, aligned!!.map { it.startMs })
    }
}
