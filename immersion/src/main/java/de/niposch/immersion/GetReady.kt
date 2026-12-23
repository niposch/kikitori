package de.niposch.immersion

import kotlin.math.abs
import kotlin.math.ln

/** A word at a place in a video's lines, as Yomitori finds them ([Yomitori.words]) */
internal class LineWord(
    val line: Int,
    val start: Int,
    val end: Int,
    val word: String,
    val reading: String,
    /** Its place by frequency; 0 if it's in no list */
    val rank: Int,
    /** By its cards in Anki: -1 has none, 0 has one never studied, 1 to 6 how well it's known */
    val state: Int,
)

/** The words of all lines. [anki]: whether there are cards to go by */
internal class LineWords(val all: List<LineWord>, val anki: Boolean)

/** A grammar construction at a place in a video's lines ([Yomitori.grammar]); [level]: the JLPT's, 5 to 1, or 0 */
internal class LineGrammar(val line: Int, val start: Int, val end: Int, val id: String, val name: String, val meaning: String, val level: Int)

/** Something to look at before the video: what it is, and a line of the video with it, from [start] to [end] there */
internal class Preview(val key: String, val title: String, val reading: String?, val meaning: String, val times: Int, val line: Int, val start: Int, val end: Int)

/** Chooses, of all that's said in a video, the little that helps most to have seen before. */
internal object GetReady {
    /** [most] previews of words that are probably new, the most helpful first, still without a meaning */
    fun words(found: LineWords, cues: List<Cue>, most: Int): List<Preview> {
        val byWord = found.all.filter { it.line in cues.indices }.groupBy { it.word to it.reading }
        val new = byWord.filterValues { places -> isNew(places, found.anki) }
        val newIn = new.values.flatten().groupingBy { it.line }.eachCount()
        return new.values.sortedByDescending(::worth).take(most).map { places ->
            // The line that's easiest to follow: with few other new words, and neither a scrap nor a speech
            val best = places.minBy { newIn.getValue(it.line) * OTHER_WORD + abs(cues[it.line].text.length - GOOD_LENGTH) }
            val said = cues[best.line].text.substring(best.start, best.end)
            // As it's written here: やっぱり isn't shown as 矢っ張り
            val title = if (said.all(::isKana)) best.reading else best.word
            Preview(best.word, title, best.reading.takeIf { it != title }, "", places.size, best.line, best.start, best.end)
        }
    }

    /** Whether someone who learns the language may not know it yet */
    private fun isNew(places: List<LineWord>, anki: Boolean): Boolean {
        val word = places.first()
        if (word.state > 0) return false // has cards that were studied
        val rank = places.map { it.rank }.filter { it > 0 }.minOrNull()
        if (word.state < 0 && rank != null && rank <= if (anki) SURELY_KNOWN else PROBABLY_KNOWN) return false
        // A few kana are as often a sound or a word split wrongly
        if (word.reading.length == 1 || word.word.all(::isKana) && word.word.length <= 2) return false
        if (word.word.all { it in 'ぁ'..'ゖ' || it == 'ー' } && places.size < 2) return false
        // In no list and said once: a name, or misheard
        return rank != null || places.size > 1
    }

    /** Said often in this video counts most, then how common it is anywhere */
    private fun worth(places: List<LineWord>): Double {
        val rank = places.map { it.rank }.filter { it > 0 }.minOrNull() ?: UNRANKED
        return 1.5 * ln(places.size.toDouble()) - 0.5 * ln(rank / 1000.0)
    }

    /** The same for grammar: what learners meet after the basics (N5) and before what's only written (N1) */
    fun grammar(found: List<LineGrammar>, cues: List<Cue>, most: Int): List<Preview> = found.filter { it.line in cues.indices && it.level in 1..4 }
        .groupBy { it.id }.values
        .sortedByDescending { places -> ln(places.size.toDouble()) + places.first().level * 0.7 }
        .take(most)
        .map { places ->
            val best = places.minBy { abs(cues[it.line].text.length - GOOD_LENGTH) }
            Preview(best.id, best.name, null, best.meaning, places.size, best.line, best.start, best.end)
        }

    private fun isKana(c: Char) = c in 'ぁ'..'ヿ'

    /** Ranks up to which a word without a card is taken to be known: with Anki few are, as a deck of the basics has the rest */
    private const val SURELY_KNOWN = 500
    private const val PROBABLY_KNOWN = 1500
    private const val UNRANKED = 50_000
    private const val GOOD_LENGTH = 16
    private const val OTHER_WORD = 12
}
