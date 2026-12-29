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
    /**
     * [most] previews of words that are probably new, the most helpful first, still without a meaning. In
     * [automatic] captions, of words that sound the same only the rarest: the commoner is likely misheard for it (発行 for 発酵)
     */
    fun words(found: LineWords, cues: List<Cue>, most: Int, automatic: Boolean = false, language: String = "ja"): List<Preview> {
        val length = goodLength(language)
        val byWord = found.all.filter { it.line in cues.indices }.groupBy { it.word to it.reading }
        val new = byWord.filterValues { places -> isNew(places, cues, found.anki, levels(language) === LEVELS) }.let { new ->
            if (automatic) new.values.groupBy { it.first().reading }.values.map { same -> same.maxBy(::rank) }.associateBy { it.first().word to it.first().reading } else new
        }
        val newIn = new.values.flatten().groupingBy { it.line }.eachCount()
        val shown = HashSet<Int>()
        return new.values.sortedByDescending { worth(it, cues) }.take(most).map { places ->
            // The line that's easiest to follow: with few other new words, and neither a scrap nor a speech
            val best = places.minBy { newIn.getValue(it.line) * OTHER_WORD + abs(cues[it.line].text.length - length) * GOOD_LENGTH / length + if (it.line in shown) SHOWN else 0 }
            shown += best.line
            val said = cues[best.line].text.substring(best.start, best.end)
            // As it's written here: やっぱり isn't shown as 矢っ張り
            val title = if (said.all(::isKana)) best.reading else best.word
            Preview(best.word, title, best.reading.takeIf { it != title }, "", places.size, best.line, best.start, best.end)
        }
    }

    /** Whether someone who learns the language may not know it yet */
    private fun isNew(places: List<LineWord>, cues: List<Cue>, anki: Boolean, japanese: Boolean): Boolean {
        val word = places.first()
        val hiragana = inHiragana(places, cues)
        if (word.state > 0) return false // has cards that were studied
        if (word.word == "今日は") return false // nearly always 今日 and は, and こんにちは everyone knows
        val rank = places.map { it.rank }.filter { it > 0 }.minOrNull()
        if (word.state < 0 && rank != null && rank <= if (hiragana) KNOWN_IN_HIRAGANA else if (anki) SURELY_KNOWN else PROBABLY_KNOWN) return false
        // １つ, 11時: numbers
        if (places.all { place -> cues[place.line].text.substring(place.start, place.end).any(Char::isDigit) }) return false
        // In no list and said once: a name, or misheard
        val met = rank != null || places.size > 1
        // Two letters are a bit of a word or an abbreviation; one 字 or 말 is a word
        if (!japanese) return met && (word.word.length > 2 || word.word[0] >= '\u1100')
        // Mostly English, and heard as that
        if (word.word.all { it in 'ァ'..'ヿ' }) return false
        // A few kana are as often a sound or a word split wrongly
        if (word.reading.length == 1 || word.word.all(::isKana) && word.word.length <= 2) return false
        if (hiragana && (places.size < 2 || word.reading[0] == 'っ')) return false
        return met
    }

    /** Said often in this video counts most, then how common it is anywhere. Words in hiragana are mostly met early, or are others split wrongly (それに比べると) */
    private fun worth(places: List<LineWord>, cues: List<Cue>): Double {
        return 1.5 * ln(places.size.toDouble()) - 0.5 * ln(rank(places) / 1000.0) - if (inHiragana(places, cues)) IN_HIRAGANA else 0.0
    }

    /**
     * The same for grammar: what learners meet after the basics (N5, HSK 1) and before what's only written (N1).
     * What's said all the time is known soon anyway, so that counts little. Other languages' has no levels.
     */
    fun grammar(found: List<LineGrammar>, cues: List<Cue>, most: Int, language: String = "ja"): List<Preview> = found.filter { it.line in cues.indices && it.level in levels(language) }
        .groupBy { it.id }.values
        .sortedByDescending { places -> 0.3 * ln(minOf(places.size, 4).toDouble()) + levels(language).getValue(places.first().level) }
        .take(most)
        .map { places ->
            val best = places.minBy { abs(cues[it.line].text.length - goodLength(language)) }
            Preview(best.id, best.name, null, best.meaning, places.size, best.line, best.start, best.end)
        }

    private fun rank(places: List<LineWord>) = places.map { it.rank }.filter { it > 0 }.minOrNull() ?: UNRANKED

    /** As it's written in the lines: the dictionary has こんにちは as 今日は */
    private fun inHiragana(places: List<LineWord>, cues: List<Cue>) = places.all { place -> cues[place.line].text.substring(place.start, place.end).all { it in 'ぁ'..'ゖ' || it == 'ー' } }

    /** How many characters a line that's easy to follow has: about seven words */
    private fun goodLength(language: String) = when (language.substringBefore('-').lowercase()) {
        "ja" -> GOOD_LENGTH
        "zh" -> 12
        "ko" -> 20
        else -> 40
    }

    private fun levels(language: String) = when (language.substringBefore('-').lowercase()) {
        "ja" -> LEVELS
        "zh" -> HSK
        else -> NO_LEVELS
    }

    private fun isKana(c: Char) = c in 'ぁ'..'ヿ'

    /** Ranks up to which a word without a card is taken to be known: with Anki few are, as a deck of the basics has the rest */
    private const val SURELY_KNOWN = 500
    private const val PROBABLY_KNOWN = 1500
    /** こんにちは, それに: met early, even without a card */
    private const val KNOWN_IN_HIRAGANA = 5000
    private const val UNRANKED = 50_000
    private const val GOOD_LENGTH = 16
    private const val OTHER_WORD = 12
    private const val IN_HIRAGANA = 3.0
    private const val SHOWN = 1000
    private val LEVELS = mapOf(4 to 0.8, 3 to 1.0, 2 to 0.6, 1 to 0.0)
    private val HSK = mapOf(2 to 0.7, 3 to 0.9, 4 to 1.0, 5 to 0.6, 6 to 0.2)
    private val NO_LEVELS = mapOf(0 to 0.0)
}
