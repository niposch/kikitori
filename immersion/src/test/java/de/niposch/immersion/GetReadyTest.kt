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

    @Test fun grammarBetweenTheBasicsAndTheRare() {
        fun grammar(id: String, level: Int, line: Int) = LineGrammar(line, 0, 2, id, id, "", level)
        val found = listOf(grammar("n5", 5, 0), grammar("n5", 5, 1), grammar("n1", 1, 2), grammar("n4", 4, 3), grammar("none", 0, 3))
        assertEquals(listOf("n4", "n1"), GetReady.grammar(found, cues, 5).map { it.key })
    }
}
