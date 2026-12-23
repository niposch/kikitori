package de.niposch.immersion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class CaptionsTest {
    private fun event(start: Long, length: Long, vararg segments: Pair<Long, String>, append: Boolean = false) =
        """{"tStartMs":$start,"dDurationMs":$length,${if (append) "\"aAppend\":1," else ""}"segs":[${segments.joinToString(",") { """{"utf8":"${it.second}","tOffsetMs":${it.first}}""" }}]}"""

    private fun json(vararg events: String) = """{"events":[${events.joinToString(",")}]}"""

    @Test fun `lines wrapped for the screen become one`() {
        val cues = Captions.parse(json(event(0, 1000, 0L to "昨日は\\n雨でした"), event(2000, 1000, 0L to "one\\ntwo"), event(4000, 500, 0L to "- はい\\n- いいえ")), false)
        assertEquals(listOf("昨日は雨でした", "one two", "- はい\n- いいえ"), cues.map { it.text })
    }

    @Test fun `two speakers at once are one line`() {
        val cues = Captions.parse(json(event(0, 1000, 0L to "はい"), event(0, 1500, 0L to "いいえ")), false)
        assertEquals(listOf(Cue(0, 1500, "はい\nいいえ")), cues)
    }

    @Test fun `automatic lines are cut at pauses and sentence ends, not at the screen's width`() {
        val cues = Captions.parse(json(
            """{"tStartMs":0,"dDurationMs":9999,"id":1}""",
            event(0, 4000, 0L to "今日は", 400L to "とても"),
            event(900, 3000, 0L to "\\n", append = true),
            event(1000, 4000, 0L to "いい天気", 600L to "です。", 1000L to "でも"),
            event(6000, 3000, 0L to "寒い"),
            event(9500, 1000, 0L to "[音楽]"),
        ), true)
        assertEquals(listOf("今日はとてもいい天気です。", "でも", "寒い"), cues.map { it.text })
        assertEquals(0L, cues[0].startMs)
        assertEquals(2000L, cues[0].endMs)
        assertTrue(cues[1].endMs < 6000)
    }

    @Test fun `lines don't overlap and are found by time`() {
        val track = Track(listOf(Cue(1000, 5000, "a"), Cue(3000, 4000, "b"), Cue(8000, 9000, "c")), "ja", false)
        assertEquals(3000L, track.cues[0].endMs)
        assertEquals(listOf(-1, 0, 1, -1, 2, -1), listOf(0L, 1000L, 3000L, 5000L, 8500L, 9000L).map(track::at))
        assertEquals(1, track.lastStarted(5000))
    }

    @Test fun `a translation is what's said for most of the line`() {
        val english = Track(listOf(Cue(0, 950, "before"), Cue(950, 2000, "one"), Cue(2000, 3100, "two"), Cue(3100, 5000, "after")), "en", false)
        assertEquals("one\ntwo", english.during(Cue(1000, 3000, "x")))
    }

    @Test fun `the caption address asks for json3 once`() {
        val url = CaptionLoader.json3("https://www.youtube.com/api/timedtext?v=x&lang=ja&fmt=vtt&sparams=ip%2Cv&tlang=en")
        assertEquals("https://www.youtube.com/api/timedtext?v=x&lang=ja&sparams=ip%2Cv&tlang=en&fmt=json3", url)
    }
}
