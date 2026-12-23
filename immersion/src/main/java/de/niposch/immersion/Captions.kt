package de.niposch.immersion

import org.json.JSONObject

/** One subtitle line and when it's said, in the video's own time. */
data class Cue(val startMs: Long, val endMs: Long, val text: String)

/** A caption track's lines in order, none overlapping the next. */
class Track(cues: List<Cue>, val language: String, val automatic: Boolean) {
    val cues: List<Cue> = cues.sortedBy { it.startMs }.let { sorted ->
        sorted.mapIndexed { i, cue ->
            val next = sorted.getOrNull(i + 1)?.startMs ?: Long.MAX_VALUE
            if (cue.endMs > next) cue.copy(endMs = next) else cue
        }.filter { it.endMs > it.startMs }
    }

    private companion object { const val AGAIN_MS = 1500L }

    /** The last line that has started at [ms], still being said or not; -1 before the first */
    fun lastStarted(ms: Long): Int {
        var low = 0
        var high = cues.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (cues[middle].startMs <= ms) low = middle + 1 else high = middle
        }
        return low - 1
    }

    /**
     * The line that [by] lines on from [now] is, at [ms]: one back is this same line's start first, as with
     * a song, unless that was only just. [said]: it's over, and the video waits behind it
     */
    fun step(now: Int, by: Int, ms: Long, said: Boolean): Int {
        val again = by < 0 && now >= 0 && (said || ms - cues[now].startMs > AGAIN_MS)
        return (now + if (again) by + 1 else by).coerceIn(0, cues.size - 1)
    }

    /** The line being said at [ms]; -1 between lines */
    fun at(ms: Long): Int = lastStarted(ms).let { if (it >= 0 && ms < cues[it].endMs) it else -1 }

    /** What this track says during [cue] of another: the lines that share at least half of the shorter one's time */
    fun during(cue: Cue): String {
        val from = lastStarted(cue.startMs).coerceAtLeast(0)
        return cues.asSequence().drop(from).takeWhile { it.startMs < cue.endMs }.filter { other ->
            val shared = minOf(other.endMs, cue.endMs) - maxOf(other.startMs, cue.startMs)
            shared * 2 >= minOf(other.endMs - other.startMs, cue.endMs - cue.startMs)
        }.joinToString("\n") { it.text }
    }
}

/** Reads YouTube's json3 captions, the one format that says when each automatically recognised word starts. */
object Captions {
    private class Word(val startMs: Long, val text: String, /** starts a line on YouTube's screen */ val first: Boolean, /** when that line ends */ val lineEndMs: Long)

    fun parse(json: String, automatic: Boolean): List<Cue> {
        val events = JSONObject(json).optJSONArray("events") ?: return emptyList()
        val words = ArrayList<Word>()
        val shown = ArrayList<Shown>()
        for (i in 0 until events.length()) {
            val event = events.getJSONObject(i)
            val segments = event.optJSONArray("segs") ?: continue
            val start = event.optLong("tStartMs")
            val end = start + event.optLong("dDurationMs")
            // aAppend: only the line break that scrolls an automatic track
            if (automatic && event.optInt("aAppend") == 1) continue
            if (automatic) {
                var first = true
                for (s in 0 until segments.length()) {
                    val segment = segments.getJSONObject(s)
                    val text = clean(segment.optString("utf8")).replace('\n', ' ')
                    if (text.isBlank() || NOISE.matches(text.trim())) continue
                    words += Word(start + segment.optLong("tOffsetMs"), text, first, end)
                    first = false
                }
            } else {
                val lines = clean((0 until segments.length()).joinToString("") { segments.getJSONObject(it).optString("utf8") }).split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.isNotEmpty()) shown += Shown(start, end, lines)
            }
        }
        return if (automatic) sentences(words) else written(shown)
    }

    /** What's on the screen at once, line by line as it's written there */
    private class Shown(val startMs: Long, val endMs: Long, val lines: List<String>) {
        /** Its lines that weren't there directly [before]: all of them if it's simply the same again, as that was said twice */
        fun since(before: Shown?): List<String> {
            if (before == null || kotlin.math.abs(startMs - before.endMs) > DIRECTLY_MS || lines == before.lines) return lines
            return lines.toMutableList().apply { before.lines.forEach(::remove) }
        }
    }

    /**
     * Subtitles by people. When two speak across each other, some tracks have a line stay as the other's
     * comes and goes, so it's in several in a row: here it's only in the first. Only in a track that
     * does so often, as two sentences may also begin with the same words and be wrapped after them.
     */
    private fun written(shown: List<Shown>): List<Cue> {
        val new = shown.mapIndexed { i, now -> now.since(shown.getOrNull(i - 1)) }
        val linesStay = shown.indices.count { new[it].size < shown[it].lines.size } * OFTEN >= shown.size
        val cues = ArrayList<Cue>()
        shown.forEachIndexed { i, now ->
            val text = unwrap((if (linesStay) new[i] else now.lines).joinToString("\n"))
            val last = cues.lastOrNull()
            when {
                // The other speaker is done, and this one still isn't
                text.isEmpty() -> if (last != null) cues[cues.lastIndex] = last.copy(endMs = maxOf(last.endMs, now.endMs))
                // Two at once (two speakers): one line, or stepping through them would skip one
                last != null && last.startMs == now.startMs -> cues[cues.lastIndex] = Cue(now.startMs, maxOf(last.endMs, now.endMs), last.text + "\n" + text)
                else -> cues += Cue(now.startMs, now.endMs, text)
            }
        }
        return cues
    }

    /**
     * Automatic captions come cut to the screen's width, mid-phrase. These are cut where the speaker
     * pauses or a sentence ends, and at a line of YouTube's once they're long.
     */
    private fun sentences(words: List<Word>): List<Cue> {
        val cues = ArrayList<Cue>()
        val text = StringBuilder()
        var start = 0L
        fun flush(end: Long) {
            val line = text.toString().trim()
            if (line.isNotEmpty()) cues += Cue(start, maxOf(end, start + MIN_LINE_MS), line)
            text.clear()
        }
        words.forEachIndexed { i, word ->
            if (text.isEmpty()) start = word.startMs
            // YouTube's next line begins without the space that's before every other word
            val last = text.lastOrNull()
            if (last != null && word.first && !last.isWhitespace() && !word.text.first().isWhitespace() && !(isCjk(last) && isCjk(word.text.first()))) text.append(' ')
            text.append(word.text)
            val next = words.getOrNull(i + 1)
            if (next == null) return@forEachIndexed flush(minOf(word.lineEndMs, word.startMs + LAST_WORD_MS))
            val pause = next.startMs - word.startMs > PAUSE_MS
            val long = next.first && text.length >= if (text.any(::isCjk)) LONG_CJK else LONG_LATIN
            if (pause) flush(minOf(next.startMs, word.startMs + LAST_WORD_MS))
            else if (long || text.last { !it.isWhitespace() } in SENTENCE_ENDS) flush(next.startMs)
        }
        return cues
    }

    private fun clean(text: String) = text.filterNot { it in '\u200B'..'\u200F' || it == '\uFEFF' }.replace('\u00A0', ' ').replace("\r", "")

    /**
     * A line wrapped only to fit the screen as one, so a dictionary sees whole words and sentences:
     * put together without a space in Japanese or Chinese. Another speaker's line stays its own.
     */
    fun unwrap(text: String): String {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ""
        return lines.drop(1).fold(StringBuilder(lines.first())) { all, line ->
            when {
                line.first() in SPEAKER_STARTS || all.last() in SENTENCE_ENDS -> all.append('\n')
                isCjk(all.last()) && isCjk(line.first()) -> {}
                else -> all.append(' ')
            }
            all.append(line)
        }.toString()
    }

    fun isCjk(c: Char) = c in '\u3000'..'\u30FF' || c in '\u3400'..'\u9FFF' || c in '\uF900'..'\uFAFF' || c in '\uFF00'..'\uFFEF'

    /** What's heard besides words, in brackets, in whichever language: [音楽], [Música], [Applaus] */
    private val NOISE = Regex("[\\[［(（][^\\[\\]［］()（）]{1,30}[]］)）]")
    private const val SENTENCE_ENDS = "。！？!?.…♪"
    private const val SPEAKER_STARTS = "-－–—（([［「『＞>♪・"
    private const val DIRECTLY_MS = 50L
    private const val OFTEN = 10 // one in so many
    private const val PAUSE_MS = 1200L
    private const val LAST_WORD_MS = 1500L
    private const val MIN_LINE_MS = 300L
    private const val LONG_CJK = 30
    private const val LONG_LATIN = 80
}
