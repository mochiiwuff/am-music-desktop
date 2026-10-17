package app.ammusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SkipSegmentsTest {
    @Test
    fun keepsOnlySkippableSegmentsOfTheVideo() {
        val body = """
            [{"videoID":"abc","segments":[
              {"segment":[0.0,12.5],"actionType":"skip"},
              {"segment":[30.0,30.4],"actionType":"skip"},
              {"segment":[40.0,50.0],"actionType":"mute"}
            ]},{"videoID":"other","segments":[{"segment":[1.0,9.0],"actionType":"skip"}]}]
        """.trimIndent()
        assertEquals(listOf(SkipSegment(0L, 12_500L)), parseSkipSegments(body, "abc"))
    }
}
