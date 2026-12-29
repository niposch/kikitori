package de.niposch.immersion

import org.junit.Assert.assertEquals
import org.junit.Test

class GetReadyTest {
    private val cues = listOf("発酵させると、", "この発酵がとても大事なんです。", "やっぱり時間がかかる", "ぬか床の匂い", "雑誌の発行", "１１時に着く").mapIndexed { i, text -> Cue(i * 1000L, i * 1000L + 900, text) }

    private fun word(line: Int, said: String, word: String = said, reading: String = said, rank: Int = 5000, state: Int = -1): LineWord {
        val at = cues[line].text.indexOf(said)
        return LineWord(line, maxOf(at, 0), maxOf(at, 0) + said.length, word, reading, rank, state)
    }

    private fun chosen(vararg words: LineWord, anki: Boolean = false) = GetReady.words(LineWords(words.toList(), anki), cues, 10)

    @Test fun whatTheVideoIsAboutComesFirst() {
        val words = chosen(word(3, "匂い", reading = "におい", rank = 3000), word(0, "発酵", reading = "はっこう", rank = 15000), word(1, "発酵", reading = "はっこう", rank = 15000))
        assertEquals(listOf("発酵", "匂い"), words.map { it.key })
        assertEquals(2, words[0].times)
        assertEquals("はっこう", words[0].reading)
    }

    @Test fun theLineIsOneToFollow() = assertEquals(1, chosen(word(0, "発酵"), word(1, "発酵")).single().line)

    @Test fun commonWordsAreKnownUnlessAnkiSaysNotYet() {
        assertEquals(0, chosen(word(2, "時間", rank = 100)).size)
        assertEquals(0, chosen(word(1, "大事", rank = 900)).size)
        assertEquals(1, chosen(word(1, "大事", rank = 900), anki = true).size)
        // It has a card that wasn't studied yet
        assertEquals(1, chosen(word(2, "時間", rank = 100, state = 0), anki = true).size)
        assertEquals(0, chosen(word(0, "発酵", state = 1), anki = true).size)
    }

    @Test fun aWordInKanaIsShownInKana() {
        val word = chosen(word(2, "やっぱり", word = "矢っ張り", reading = "やっぱり", rank = 6000), word(2, "やっぱり", word = "矢っ張り", reading = "やっぱり", rank = 6000)).single()
        assertEquals("やっぱり", word.title)
        assertEquals(null, word.reading)
    }

    @Test fun whatMayBeMisheardIsLeftOut() {
        assertEquals(0, chosen(word(3, "ぬか床", rank = 0)).size)
        assertEquals(0, chosen(word(3, "ぬか", word = "ぬか")).size)
    }

    @Test fun whatIsMisheardForARarerWordIsLeftOut() {
        val found = LineWords(listOf(word(4, "発行", reading = "はっこう", rank = 4000), word(1, "発酵", reading = "はっこう", rank = 15000)), anki = false)
        assertEquals(listOf("発酵"), GetReady.words(found, cues, 10, automatic = true).map { it.key })
        assertEquals(2, GetReady.words(found, cues, 10).size)
    }

    @Test fun firstWordsInHiraganaAreKnown() = assertEquals(0, chosen(word(2, "やっぱり", word = "矢っ張り", rank = 3000), word(2, "やっぱり", word = "矢っ張り", rank = 3000), anki = true).size)

    @Test fun todayIsNoGreeting() = assertEquals(0, chosen(word(0, "発酵", word = "今日は", reading = "こんにちは"), word(1, "発酵", word = "今日は", reading = "こんにちは")).size)

    @Test fun loanwordsAreLeftOut() = assertEquals(0, chosen(word(0, "レストラン"), word(1, "レストラン")).size)

    @Test fun numbersAreLeftOut() = assertEquals(0, chosen(word(5, "１１時", reading = "じゅういちじ")).size)

    @Test fun otherLanguagesHaveTheirOwnRules() {
        val lines = listOf("Quiero que me ayudes con el equipaje, por favor.", "El equipaje.", "Lo sé.").mapIndexed { i, text -> Cue(i * 1000L, i * 1000L + 900, text) }
        fun word(line: Int, said: String, rank: Int) = lines[line].text.indexOf(said).let { LineWord(line, it, it + said.length, said, said, rank, -1) }
        val words = LineWords(listOf(word(0, "equipaje", 6000), word(1, "equipaje", 6000), word(2, "Lo", 9000), word(0, "favor", 300)), anki = false)
        val chosen = GetReady.words(words, lines, 10, language = "es-419").single()
        assertEquals("equipaje", chosen.key)
        assertEquals(null, chosen.reading)
        assertEquals(0, chosen.line)
        // One character is a word in Chinese
        assertEquals(1, GetReady.words(LineWords(listOf(LineWord(0, 0, 1, "驴", "lǘ", 9000, -1)), anki = false), lines, 10, language = "zh-Hans").size)
        // HSK 1 is the easiest, not the hardest; elsewhere there are no levels
        fun grammar(level: Int) = listOf(LineGrammar(0, 0, 2, "a", "a", "", level))
        assertEquals(listOf(0, 1, 0), listOf(1, 4, 0).map { GetReady.grammar(grammar(it), lines, 5, "zh").size })
        assertEquals(1, GetReady.grammar(grammar(0), lines, 5, "es").size)
    }

    @Test fun grammarBetweenTheBasicsAndTheRare() {
        fun grammar(id: String, level: Int, line: Int) = LineGrammar(line, 0, 2, id, id, "", level)
        val found = listOf(grammar("n5", 5, 0), grammar("n5", 5, 1), grammar("n1", 1, 2), grammar("n4", 4, 3), grammar("none", 0, 3))
        assertEquals(listOf("n4", "n1"), GetReady.grammar(found, cues, 5).map { it.key })
    }
}
