package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Nine's screen shows for a game's state (2026-11-29), and the glyphs' paths. */
class StopWordViewTest {
    private fun StopWordDriver.view() = StopWordView.of(state)

    @Test
    fun atTheStart_everyWordIsOpen_andTheScreenAsks() {
        val view = StopWordDriver().view()
        assertEquals(12, view.words.size)
        assertTrue(view.words.all { it.look == WordLook.OPEN && it.pips == null && it.shared.isEmpty() && it.places.isEmpty() })
        assertNull(view.answer)
        assertTrue(view.open)
        assertFalse(view.stopped)
    }

    @Test
    fun aWrongWord_keepsItsPips_andLeavesTheAnswerLine() {
        val game = StopWordDriver()
        val word = game.falseWords.first()
        game.speak(word)
        val shown = game.view().words[word]
        assertEquals(WordLook.SPOKEN, shown.look)
        assertEquals(game.state.board.inPlace(word), shown.pips)
        assertTrue("Normal doesn't say which", shown.places.isEmpty())
        assertNull(game.view().answer)
    }

    @Test
    fun onEasy_aWrongWord_showsWhichGlyphsStandInPlace() {
        val game = StopWordDriver(rules = StopWordRules.of(Difficulty.EASY))
        val word = game.falseWords.first()
        game.speak(word)
        val shown = game.view().words[word]
        assertEquals(shown.pips, shown.places.size)
        assertTrue(shown.places.all { shown.glyphs[it] == game.state.board.stopWord[it] })
    }

    /** Choosing a word lights the glyphs it shares with the spoken ones, on both. */
    @Test
    fun aChosenWord_lightsWhatItSharesWithTheSpokenOnes() {
        val game = StopWordDriver().wrong(2)
        val word = game.state.open.first()
        game.input(StopWordInput.Word(word))
        val view = game.view()
        val chosen = view.words[word]
        assertEquals(WordLook.CHOSEN, chosen.look)
        assertEquals(chosen.glyphs, view.answer)
        val spoken = view.words.filter { it.look == WordLook.SPOKEN }
        for (s in spoken) assertEquals(StopWordBoards.shared(chosen.glyphs, s.glyphs).toSet(), s.shared)
        assertEquals(spoken.flatMap { it.shared }.toSet(), chosen.shared)
        assertTrue(view.words.filter { it.look == WordLook.OPEN }.all { it.shared.isEmpty() })
    }

    @Test
    fun onHard_nothingLights() {
        val game = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD)).wrong(2)
        game.input(StopWordInput.Word(game.state.open.first()))
        assertTrue(game.view().words.all { it.shared.isEmpty() })
    }

    @Test
    fun scratchedWords_andTheStopWord_showAsThemselves() {
        val game = StopWordDriver().input(StopWordInput.Scan)
        assertEquals(game.state.struck.map { it.word }.toSet(), game.view().words.filter { it.look == WordLook.STRUCK }.map { it.index }.toSet())
        game.stop()
        val view = game.view()
        assertEquals(WordLook.STOP, view.words[game.state.board.stop].look)
        assertNull(view.words[game.state.board.stop].pips)
        assertEquals(game.state.board.stopWord, view.answer)
        assertTrue(view.stopped)
        assertFalse(view.open)
    }

    @Test
    fun aGlyphsPath_isReadAsItsSteps() {
        assertEquals(
            listOf(GlyphStep.Move(12f, 14f), GlyphStep.Line(92f, 14f), GlyphStep.Line(50f, 64f), GlyphStep.Quad(30f, 92f, 6f, 114f)),
            GlyphPaths.parse("M12 14 H92 L50 64 Q30 92 6 114"),
        )
        assertEquals(listOf(GlyphStep.Move(54f, 66f), GlyphStep.Line(54f, 116f), GlyphStep.Close), GlyphPaths.parse("M54 66 V116 Z"))
        assertEquals(listOf(GlyphStep.Move(38f, 18f), GlyphStep.Quad(66f, -4f, 86f, 16f), GlyphStep.Quad(98f, 48f, 8f, 88f)), GlyphPaths.parse("M38 18 Q66 -4 86 16 Q98 48 8 88"))
        assertEquals("pairs after a move are lines", GlyphStep.Line(3f, 4f), GlyphPaths.parse("M1 2 3 4").last())
    }
}
