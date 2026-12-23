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

    @Test fun `a line that stays while another speaker's come and go is there once`() {
        val cues = Captions.parse(json(
            event(0, 2000, 0L to "はい"),
            event(2000, 2000, 0L to "はい\\nはい"), // the other says it too
            event(4000, 3000, 0L to "ここら辺めっちゃ良くない？"),
            event(7000, 2000, 0L to "ここ、確かに\\nここら辺めっちゃ良くない？"),
            event(9000, 3000, 0L to "結構綺麗だしね\\nここら辺めっちゃ良くない？"),
            event(12_000, 1000, 0L to "ここら辺めっちゃ良くない？"),
            event(13_000, 1000, 0L to "うん"),
            event(14_000, 1000, 0L to "うん"),
        ), false)
        assertEquals(listOf(
            Cue(0, 2000, "はい"), Cue(2000, 4000, "はい"), Cue(4000, 7000, "ここら辺めっちゃ良くない？"), Cue(7000, 9000, "ここ、確かに"),
            Cue(9000, 13_000, "結構綺麗だしね"), Cue(13_000, 14_000, "うん"), Cue(14_000, 15_000, "うん"),
        ), cues)
    }

    @Test fun `two sentences may begin the same`() {
        val others = Array(12) { event(10_000L + it * 1000, 1000, 0L to "line $it") }
        val cues = Captions.parse(json(event(0, 1000, 0L to "昨日は\\n雨でした"), event(1000, 1000, 0L to "昨日は\\n寒かった"), *others), false)
        assertEquals(listOf("昨日は雨でした", "昨日は寒かった"), cues.take(2).map { it.text })
    }

    @Test fun `automatic lines keep the space between their words`() {
        val cues = Captions.parse(json(
            event(0, 4000, 0L to "wir", 400L to " fahren", 800L to " heute"),
            event(900, 3000, 0L to "\\n", append = true),
            event(1000, 4000, 0L to "nach", 600L to " Hause."),
            event(3000, 1000, 0L to "[Applaus]"),
            event(3500, 1000, 0L to "schön"),
        ), true)
        assertEquals(listOf("wir fahren heute nach Hause.", "schön"), cues.map { it.text })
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

    @Test fun `a step back is the line's start first, then the line before`() {
        val track = Track(listOf(Cue(1000, 5000, "a"), Cue(5000, 9000, "b"), Cue(9000, 12_000, "c")), "ja", false)
        assertEquals(1, track.step(1, -1, 8000, said = false))
        assertEquals(0, track.step(1, -1, 5500, said = false))
        assertEquals(1, track.step(1, -1, 5500, said = true)) // paused after it, however short it was
        assertEquals(2, track.step(1, 1, 8000, said = false))
        assertEquals(2, track.step(2, 1, 9500, said = false)) // nothing after the last
        assertEquals(0, track.step(0, -1, 1200, said = false))
        assertEquals(0, track.step(-1, -1, 500, said = false)) // before the first
        assertEquals(0, track.step(-1, 1, 500, said = false))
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
