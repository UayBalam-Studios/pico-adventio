package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Last Word's rules (2026-11-29): the words, the scanner, the glass, the lever, and how it ends. */
class StopWordGameTest {
    private val normal = StopWordRules.of(Difficulty.NORMAL)

    // ---- the words ----

    @Test
    fun theFirstPinchChooses_andTheSecondSpeaks() {
        val game = StopWordDriver()
        val word = game.falseWords.first()
        game.input(StopWordInput.Word(word))
        assertEquals(word, game.state.chosen)
        assertEquals(emptyList<SpokenWord>(), game.state.spoken)
        game.run(0.5f).input(StopWordInput.Word(word))
        assertNull(game.state.chosen)
        assertEquals(listOf(word), game.state.spoken.map { it.word })
        assertEquals(game.state.board.inPlace(word), game.state.spoken.single().inPlace)
    }

    /** One pinch can arrive as a press and a tap: the echo speaks nothing. */
    @Test
    fun aPinchsOwnEcho_costsNoTry() {
        val game = StopWordDriver()
        val word = game.falseWords.first()
        game.input(StopWordInput.Word(word), StopWordInput.Word(word)).run(0.2f).input(StopWordInput.Word(word))
        assertEquals(listOf("too_soon", "too_soon"), game.named<StopWordEvent.Rejected>().map { it.reason })
        assertEquals(normal.tries, game.state.triesLeft)
        assertEquals(word, game.state.chosen)
    }

    @Test
    fun anotherWord_replacesTheChosenOne_andSpeakSaysIt() {
        val game = StopWordDriver()
        val (a, b) = game.falseWords
        game.input(StopWordInput.Word(a)).run(1f).input(StopWordInput.Word(b))
        assertEquals(b, game.state.chosen)
        assertEquals(StopWordEvent.Chosen(b, a), game.named<StopWordEvent.Chosen>().last())
        assertEquals(normal.tries, game.state.triesLeft)
        game.input(StopWordInput.Speak)
        assertEquals("the gap starts again with the new word", "too_soon", game.lastReason)
        game.run(0.5f).input(StopWordInput.Speak)
        assertEquals(listOf(b), game.state.spoken.map { it.word })
    }

    @Test
    fun wordsThatCantBeSpoken_areRefused() {
        val game = StopWordDriver()
        game.input(StopWordInput.Speak)
        assertEquals("none_chosen", game.lastReason)
        game.input(StopWordInput.Word(99))
        assertEquals("no_word", game.lastReason)
        game.input(StopWordInput.Word(-1))
        assertEquals("no_word", game.lastReason)
        val word = game.falseWords.first()
        game.speak(word).input(StopWordInput.Word(word))
        assertEquals("spoken", game.lastReason)
        game.input(StopWordInput.Scan)
        game.input(StopWordInput.Word(game.state.struck.first().word))
        assertEquals("struck", game.lastReason)
        assertEquals(normal.tries - 1, game.state.triesLeft)
    }

    @Test
    fun withNoConfirmingPinch_theFirstSpeaks() {
        val game = StopWordDriver(rules = normal.copy(confirmS = 0f))
        game.input(StopWordInput.Word(game.falseWords.first()))
        assertEquals(1, game.state.wrong.size)
    }

    @Test
    fun aWrongWord_tellsWhatsInPlace_andRaisesACable() {
        val game = StopWordDriver()
        for (n in 1..3) {
            val word = game.falseWords.first()
            game.speak(word)
            val wrong = game.named<StopWordEvent.Wrong>().last()
            assertEquals(StopWordEvent.Wrong(word, game.state.board.inPlace(word), normal.tries - n, n), wrong)
            assertEquals(n, game.state.cables)
            assertEquals(n / 4f, game.state.fluency, 1e-6f)
        }
        assertNull(game.state.result)
    }

    /** With three tries the cables still reach all four by the last: 2, then 3, then 4. */
    @Test
    fun theCables_areAllUpByTheLastTry_whateverTheTries() {
        assertEquals(listOf(1, 2, 3, 4), (1..4).map { StopWordClues.cables(it, 4) })
        assertEquals(listOf(2, 3, 4), (1..3).map { StopWordClues.cables(it, 3) })
        for (tries in 1..8) {
            assertEquals(StopWordConfigCore.CABLES, StopWordClues.cables(tries, tries))
            assertEquals(0, StopWordClues.cables(0, tries))
            for (cable in 0 until StopWordConfigCore.CABLES) {
                val by = StopWordClues.raisedBy(cable, tries)
                assertTrue(StopWordClues.cables(by, tries) > cable && StopWordClues.cables(by - 1, tries) <= cable)
            }
        }
    }

    @Test
    fun theLastTry_losesTheGame() {
        val game = StopWordDriver().wrong(4)
        assertEquals(MinigameResult.LOSE, game.state.result)
        assertEquals(StopWordPhase.OVER, game.state.phase)
        assertEquals(0, game.state.triesLeft)
        assertEquals(1f, game.state.fluency, 0f)
        val over = game.named<StopWordEvent.Over>().single()
        assertEquals(MinigameResult.LOSE, over.result)
        assertEquals(4, over.tries)
    }

    @Test
    fun theClues_alwaysAllowTheStopWord() {
        for (difficulty in Difficulty.entries) {
            for (seed in 1L..200L) {
                val game = StopWordDriver(seed, StopWordRules.of(difficulty))
                while (game.state.triesLeft > 1) {
                    game.wrong(1)
                    val left = StopWordClues.consistent(game.state)
                    assertTrue("$difficulty seed $seed", game.state.board.stop in left)
                    assertTrue("$difficulty seed $seed", left.all { it in game.state.open })
                }
            }
        }
    }

    @Test
    fun aLookedAtWord_lightsWhatItSharesWithTheSpokenOnes() {
        val game = StopWordDriver().wrong(2)
        val word = game.state.open.first()
        val shared = StopWordClues.sharedWith(game.state, word)
        assertEquals(game.state.wrong.map { it.word }.toSet(), shared.keys)
        for ((spoken, places) in shared) assertTrue(places.all { game.state.board.words[spoken][it] == game.state.board.words[word][it] })
    }

    // ---- the scanner and the truth-teller ----

    @Test
    fun theScanner_strikesOutTwoFalseWords_once() {
        for (seed in 1L..200L) {
            val game = StopWordDriver(seed).input(StopWordInput.Scan)
            assertEquals(2, game.state.struck.size)
            assertTrue(game.state.struck.none { it.word == game.state.board.stop })
            assertEquals(normal.words - 2, game.state.open.size)
            assertEquals(normal.tries, game.state.triesLeft)
            assertEquals(game.state.struck.map { it.word }, game.named<StopWordEvent.Struck>().single().words)
            game.input(StopWordInput.Scan)
            assertEquals("no_scan", game.lastReason)
        }
    }

    @Test
    fun striking_dropsAChosenWordItStruck_andKeepsAnyOther() {
        var dropped = 0
        for (seed in 1L..100L) {
            val game = StopWordDriver(seed)
            val word = game.falseWords.first()
            game.input(StopWordInput.Word(word), StopWordInput.Scan)
            val struck = game.state.struck.any { it.word == word }
            assertEquals(if (struck) null else word, game.state.chosen)
            if (struck) dropped++
        }
        assertTrue("$dropped", dropped in 1..99)
    }

    @Test
    fun striking_leavesTwoToSpeak() {
        val game = StopWordDriver(rules = normal.copy(scans = 9, scanStrikes = 3))
        repeat(9) { game.input(StopWordInput.Scan) }
        assertEquals(StopWordConfigCore.MIN_OPEN, game.state.open.size)
        assertTrue(game.state.board.stop in game.state.open)
        assertEquals("nothing_left", game.lastReason)
        assertEquals("a scan that struck nothing isn't spent", 5, game.state.scansLeft)
    }

    @Test
    fun aTruth_strikesOneOut_whenTheRulesGiveIt() {
        val none = StopWordDriver().input(StopWordInput.Truth)
        assertEquals("no_truth", none.lastReason)
        val game = StopWordDriver(rules = normal.copy(truths = 1)).input(StopWordInput.Truth)
        assertEquals(listOf(StrikeBy.TRUTH), game.state.struck.map { it.by })
        assertNotEquals(game.state.board.stop, game.state.struck.single().word)
        assertEquals(0, game.state.truthsLeft)
        game.input(StopWordInput.Truth)
        assertEquals("no_truth", game.lastReason)
    }

    // ---- the glass and the lever ----

    @Test
    fun theGlass_isLiveUntilTheStopWord() {
        val game = StopWordDriver().input(StopWordInput.Glass)
        assertEquals("live", game.lastReason)
        game.input(StopWordInput.Lever(true))
        assertEquals("live", game.lastReason)
        game.input(StopWordInput.Pull(90f))
        assertEquals("live", game.lastReason)
        assertTrue(game.state.live)
        game.stop()
        assertEquals(StopWordPhase.GLASS, game.state.phase)
        assertFalse(game.state.live)
        assertEquals(StopWordEvent.Stopped(game.state.board.stop, 1), game.named<StopWordEvent.Stopped>().single())
        game.input(StopWordInput.Lever(true))
        assertEquals("not_yet", game.lastReason)
        game.input(StopWordInput.Pull(90f))
        assertEquals("not_yet", game.lastReason)
        game.input(StopWordInput.Glass)
        assertEquals(StopWordPhase.LEVER, game.state.phase)
        assertEquals(game.state.timeS, game.state.brokeAtS!!, 0f)
        assertEquals(1, game.named<StopWordEvent.GlassBroke>().size)
        game.input(StopWordInput.Glass)
        assertEquals("done", game.lastReason)
    }

    @Test
    fun theStopWord_isTheEndOfTheWords() {
        val game = StopWordDriver().stop()
        for (input in listOf(StopWordInput.Word(0), StopWordInput.Speak, StopWordInput.Scan, StopWordInput.Truth)) {
            game.input(input)
            assertEquals(input.label, "done", game.lastReason)
        }
        assertNull("no clock and no hurry once it's stopped", game.run(600f).state.result)
    }

    @Test
    fun theLever_heldAllTheWay_winsTheGame() {
        val game = StopWordDriver().wrong(2).stop().input(StopWordInput.Glass, StopWordInput.Lever(true))
        val start = game.state.timeS
        game.run(1f)
        assertEquals(MinigameResult.WIN, game.state.result)
        assertEquals(StopWordConfigCore.LEVER_THROW_DEG, game.state.leverDeg, 0f)
        val throwS = (StopWordConfigCore.LEVER_THROW_DEG - StopWordConfigCore.LEVER_REST_DEG) / StopWordConfigCore.LEVER_DEG_PER_S
        assertEquals(throwS, game.named<StopWordEvent.Slam>().single().atS - start, 1e-3f)
        assertEquals(3, game.named<StopWordEvent.Over>().single().tries)
        assertFalse(game.state.held)
    }

    @Test
    fun theLever_letGo_springsBack() {
        val game = StopWordDriver().stop().input(StopWordInput.Glass, StopWordInput.Lever(true)).run(0.2f)
        val down = game.state.leverDeg
        assertEquals(StopWordConfigCore.LEVER_REST_DEG + 0.2f * StopWordConfigCore.LEVER_DEG_PER_S, down, 0.05f)
        game.input(StopWordInput.Lever(false))
        assertEquals(StopWordEvent.LeverLetGo(down), game.named<StopWordEvent.LeverLetGo>().single())
        game.run(0.1f)
        assertEquals(down - 0.1f * StopWordConfigCore.LEVER_BACK_DEG_PER_S, game.state.leverDeg, 0.05f)
        game.run(1f)
        assertEquals(StopWordConfigCore.LEVER_REST_DEG, game.state.leverDeg, 0f)
        assertNull(game.state.result)
        game.input(StopWordInput.Lever(false))
        assertEquals("a release with nothing held does nothing", 1, game.named<StopWordEvent.LeverLetGo>().size)
        game.input(StopWordInput.Lever(true)).run(1f)
        assertEquals(MinigameResult.WIN, game.state.result)
    }

    @Test
    fun theDebugPull_bringsTheLeverDown_andSlamsIt() {
        val game = StopWordDriver().stop().input(StopWordInput.Glass, StopWordInput.Pull(40f))
        assertEquals(48f, game.state.leverDeg, 0f)
        game.input(StopWordInput.Pull(-90f))
        assertEquals(StopWordConfigCore.LEVER_REST_DEG, game.state.leverDeg, 0f)
        game.input(StopWordInput.Pull(200f))
        assertEquals(MinigameResult.WIN, game.state.result)
        assertEquals(1, game.named<StopWordEvent.Slam>().size)
    }

    // ---- Nine's patience (Hard) ----

    @Test
    fun onHard_thePatienceRunsOut() {
        val game = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD))
        game.run(114.9f)
        assertEquals(emptyList<StopWordEvent.Tick>(), game.named<StopWordEvent.Tick>())
        game.run(5.2f)
        assertEquals(listOf(5, 4, 3, 2, 1), game.named<StopWordEvent.Tick>().map { it.leftS })
        assertEquals(MinigameResult.LOSE, game.state.result)
        assertEquals(StopWordConfigCore.HARD_TIME_S, game.state.endedAtS!!, 0.01f)
        assertEquals(0f, game.named<StopWordEvent.Over>().single().leftS, 0f)
    }

    @Test
    fun onHard_thePatienceStops_atTheStopWord() {
        val game = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD)).run(100f).stop()
        val left = game.state.leftS
        game.run(60f)
        assertEquals(left, game.state.leftS, 0f)
        assertNull(game.state.result)
    }

    @Test
    fun withoutAClock_onlyTheWordsEndIt() {
        val game = StopWordDriver().run(900f)
        assertNull(game.state.result)
        assertEquals(StopWordPhase.SPEAK, game.state.phase)
    }

    /** The lever's part goes on from the stop word, spoken in the words' part or not. */
    @Test
    fun theLeversPart_startsAtTheGlass() {
        val found = StopWordDriver().wrong(2).stop().state
        assertEquals("the words' part is carried over", found, StopWordGame.stopped(found))
        val fresh = StopWordGame.stopped(StopWordGame.start(7L, normal))
        assertEquals(StopWordPhase.GLASS, fresh.phase)
        assertEquals(fresh.board.stop, fresh.spoken.single().word)
        assertTrue(fresh.wrong.isEmpty())
        val lost = StopWordGame.stopped(StopWordDriver().wrong(4).state)
        assertEquals(StopWordPhase.GLASS, lost.phase)
        assertNull(lost.result)
    }

    // ---- the end, and the same run twice ----

    @Test
    fun onceOver_onlyTheClockMoves() {
        val game = StopWordDriver().wrong(4)
        val ended = game.state
        val count = game.events.size
        game.input(StopWordInput.Word(ended.board.stop), StopWordInput.Scan, StopWordInput.Glass).run(2f)
        assertEquals(count, game.events.size)
        assertEquals(ended.copy(timeS = game.state.timeS), game.state)
        assertEquals(ended.timeS + 2f, game.state.timeS, 1e-3f)
    }

    /** The word that ends the game ends the frame's inputs too. */
    @Test
    fun theFramesLaterInputs_areRefused_onceItsOver() {
        val game = StopWordDriver(rules = normal.copy(tries = 1, confirmS = 0f))
        game.input(StopWordInput.Word(game.falseWords.first()), StopWordInput.Scan)
        assertEquals("over", game.lastReason)
        assertEquals(1, game.named<StopWordEvent.Over>().size)
    }

    @Test
    fun aLongFrame_countsAsAShortOne() {
        val game = StopWordDriver()
        game.frame(emptyList(), 5f)
        assertEquals(StopWordConfigCore.MAX_FRAME_S, game.state.timeS, 0f)
        game.frame(emptyList(), -1f)
        assertEquals(StopWordConfigCore.MAX_FRAME_S, game.state.timeS, 0f)
    }

    @Test
    fun theSameRun_playsTheSame() {
        fun play(seed: Long) = StopWordDriver(seed).wrong(1).input(StopWordInput.Scan).wrong(1).stop().input(StopWordInput.Glass, StopWordInput.Pull(200f))
        assertEquals(play(5L).events, play(5L).events)
        assertEquals(play(5L).state, play(5L).state)
        assertNotEquals(play(5L).state.board, play(6L).state.board)
    }

    @Test
    fun theFrameRate_changesNothing() {
        fun play(frameS: Float) = StopWordDriver(3L, frameS = frameS).wrong(1).stop().input(StopWordInput.Glass, StopWordInput.Lever(true)).run(1f)
        val fine = play(1f / 120f)
        val coarse = play(1f / 20f)
        assertEquals(fine.state.result, coarse.state.result)
        assertEquals(fine.named<StopWordEvent.Wrong>(), coarse.named<StopWordEvent.Wrong>())
    }
}
