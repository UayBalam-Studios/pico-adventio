package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words on Nine's screen (2026-11-29): every board is fair, whatever the seed and the difficulty. */
class StopWordBoardTest {
    @Test
    fun theLevels_areThePrototypes() {
        assertEquals(listOf(9, 12, 12), Difficulty.entries.map { StopWordRules.of(it).words })
        assertEquals(listOf(4, 5, 6), Difficulty.entries.map { StopWordRules.of(it).length })
        assertEquals(listOf(4, 4, 3), Difficulty.entries.map { StopWordRules.of(it).tries })
        assertEquals(listOf(0f, 0f, 120f), Difficulty.entries.map { StopWordRules.of(it).timeS })
        for (difficulty in Difficulty.entries) {
            val rules = StopWordRules.of(difficulty)
            assertTrue(rules.alphabet <= StopWordConfigCore.GLYPHS)
            assertTrue(rules.near.all { it <= rules.length - StopWordConfigCore.MIN_DIFFERENCE })
            assertEquals("a truth-teller's help is phase 3's", 0, rules.truths)
        }
    }

    @Test
    fun everyBoard_holdsItsRules() {
        for (difficulty in Difficulty.entries) {
            val rules = StopWordRules.of(difficulty)
            for (seed in SEEDS) {
                val board = draw(seed, rules)
                val at = "$difficulty seed $seed"
                assertEquals(at, rules.words, board.words.size)
                assertTrue(at, board.words.all { it.size == rules.length })
                assertEquals(at, board.words.size, board.words.toSet().size)
                assertTrue(at, board.words.flatten().all { it in 0 until StopWordConfigCore.GLYPHS })
                assertTrue(at, board.words.flatten().toSet().size <= rules.alphabet)
                val near = board.words.indices.filter { it != board.stop }.map(board::inPlace).sorted()
                assertEquals(at, rules.near.sorted(), near)
            }
        }
    }

    @Test
    fun theWords_areToldApart_andRepeatAGlyphAtMostTwice() {
        for (difficulty in Difficulty.entries) {
            val rules = StopWordRules.of(difficulty)
            for (seed in SEEDS) {
                val words = draw(seed, rules).words
                for (i in words.indices) {
                    for (j in 0 until i) {
                        val apart = rules.length - StopWordBoards.inPlace(words[i], words[j])
                        assertTrue("$difficulty seed $seed: ${words[i]} and ${words[j]}", apart >= StopWordConfigCore.MIN_DIFFERENCE)
                    }
                }
                val most = words.maxOf { word -> word.groupingBy { it }.eachCount().values.max() }
                assertTrue("$difficulty seed $seed", most <= StopWordConfigCore.MAX_REPEAT)
            }
        }
    }

    @Test
    fun theSameSeed_laysTheSameBoard_andOthersAnother() {
        val rules = StopWordRules.of(Difficulty.NORMAL)
        assertEquals(draw(11L, rules), draw(11L, rules))
        assertNotEquals(draw(11L, rules), draw(12L, rules))
    }

    /** The stop word turns up in every place on the screen about as often. */
    @Test
    fun theStopWord_standsAnywhere() {
        val rules = StopWordRules.of(Difficulty.NORMAL)
        val count = SEEDS.groupingBy { draw(it, rules).stop }.eachCount()
        assertEquals(rules.words, count.size)
        val share = SEEDS.size / rules.words
        assertTrue(count.toString(), count.values.all { it in share / 2..share * 2 })
    }

    /** Rules too tight to keep the words apart still give a board of new words, so drawing always ends. */
    @Test
    fun tightRules_stillEnd() {
        val rules = StopWordRules(length = 2, alphabet = 4, near = List(6) { 1 }, tries = 4)
        for (seed in 1L..50L) {
            val board = draw(seed, rules)
            assertEquals(7, board.words.toSet().size)
            assertTrue(board.words.indices.filter { it != board.stop }.all { board.inPlace(it) == 1 })
        }
    }

    @Test
    fun inPlace_andShared_countTheSamePlaces() {
        assertEquals(2, StopWordBoards.inPlace(listOf(1, 2, 3, 4), listOf(1, 3, 2, 4)))
        assertEquals(listOf(0, 3), StopWordBoards.shared(listOf(1, 2, 3, 4), listOf(1, 3, 2, 4)))
    }

    private fun draw(
        seed: Long,
        rules: StopWordRules,
    ): StopWordBoard = StopWordBoards.draw(Rng.seeded(seed), rules)

    private companion object {
        val SEEDS = (1L..1200L).toList()
    }
}
