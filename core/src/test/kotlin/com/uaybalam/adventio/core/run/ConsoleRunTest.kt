package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.StoryConsole
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.minigame.stopword.StopWordRules
import com.uaybalam.adventio.core.music.MusicMoments
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.narration.NarrationHold
import com.uaybalam.adventio.core.props.DisplayMoments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's console game in the run (The Last Word, the human's decisions, 2026-11-29): the scene's safe card leads to it. The
 * words found lead to a cut, the cut to the lever, the lever to the win and the story's end; a lost word game ends the story as
 * the losing option it names does. A game that can't run plays its texts with Continue. It's never saved.
 */
class ConsoleRunTest {
    private val console =
        StoryConsole(
            kind = "STOPWORD",
            after = "s3",
            offer = "The stop word is in there.",
            offerVideo = "the console waits",
            cut = "Nine is stunned. The glass is dead.",
            cutVideo = "the camera turns to the lever",
            win = "The lever slams down.",
            winVideo = "the arcology goes dark",
            lose = LOSING_S3,
        )
    private val story = Fixtures.sunlitGrove.copy(console = console)

    /** Through the three scenes' safe cards to the console. */
    private fun toConsole(companion: String = "aldric") =
        RunDriver(companionId = companion, story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick(SAFE_S3).proceed()

    private fun ui(
        run: RunDriver,
        status: MinigameStatus? = null,
    ) = RunUiProjection.project(run.state, run.story, run.companion, run.now, console = status)

    private fun RunDriver.cue() = Director.cue(effects.filterIsInstance<RunEffect.Cue>().last().beat, story.id)

    @Test
    fun theLastSafeCard_leadsToTheConsole_whichWaitsOnItsWords() {
        val run = toConsole()
        assertEquals(RunPhase.Console(2), run.phase)
        assertEquals(2, run.state.script.consoleAfter)
        assertNull(run.state.deadlineAtMs)
        assertNull(RunEngine.minContinueMs(run.phase))
        run.press()
        assertEquals(RunPhase.Console(2), run.phase)
        assertEquals(BeatKind.CONSOLE, run.beats.last())
        assertEquals(ClipCue("${story.id}/${ClipIds.CONSOLE_OFFER}", loop = false), run.cue())
        assertEquals(ClipIds.CONSOLE_OFFER, NarrationBeats.of(run.phase, story))
        val offered = ui(run, MinigameStatus.OFFERED)
        assertEquals(console.offer, offered.narration)
        assertEquals(MinigameUi(MinigameKind.STOPWORD, MinigameStatus.OFFERED, enabled = true, lever = false), offered.minigame)
        assertFalse(offered.continueVisible)
        assertTrue(offered.cards.isEmpty())
        assertFalse(offered.abilityVisible)
        assertEquals(false, ui(run, MinigameStatus.PREPARING).minigame?.enabled)
        assertNull(ui(run).minigame)
    }

    /** The words found bring the window back on the cut, which says why the glass can be broken and offers the lever. */
    @Test
    fun theWordsFound_leadToTheCut_andTheCutToTheLever() {
        val run = toConsole().console(GateOutcome.WIN)
        assertEquals(RunPhase.ConsoleCut(2), run.phase)
        assertNull("the cut waits on the lever", RunEngine.minContinueMs(run.phase))
        run.press()
        assertEquals(RunPhase.ConsoleCut(2), run.phase)
        assertEquals(ClipCue("${story.id}/${ClipIds.CONSOLE_CUT}", loop = false), run.cue())
        assertEquals(ClipIds.CONSOLE_CUT, NarrationBeats.of(run.phase, story))
        val offered = ui(run, MinigameStatus.OFFERED)
        assertEquals(console.cut, offered.narration)
        assertEquals(MinigameUi(MinigameKind.STOPWORD, MinigameStatus.OFFERED, enabled = true, lever = true), offered.minigame)
        run.console(GateOutcome.WIN)
        assertEquals(RunPhase.ConsoleWon(2), run.phase)
        assertEquals(ClipCue("${story.id}/${ClipIds.CONSOLE_WIN}", loop = false), run.cue())
        assertEquals(ClipIds.CONSOLE_WIN, NarrationBeats.of(run.phase, story))
        assertEquals(console.win, ui(run).narration)
        assertTrue(ui(run).cards.isEmpty())
        run.proceed()
        assertEquals(RunPhase.Epilogue, run.phase)
        val parts = run.eventsNamed("console_ended").map { RunDriver.fieldOf(it, "part") to RunDriver.fieldOf(it, "outcome") }
        assertEquals(listOf("words" to "win", "lever" to "win"), parts)
    }

    @Test
    fun aLostWordGame_endsTheStory_asTheLosingOptionDoes_forEveryCompanion() {
        for (companion in listOf("aldric", "rook", "mara")) {
            val run = toConsole(companion).console(GateOutcome.LOSE)
            assertEquals(RunPhase.Danger(2, LOSING_S3), run.phase)
            assertTrue(run.state.consoleLost)
            assertEquals(ClipCue("${story.id}/$LOSING_S3", loop = false), run.cue())
            assertEquals(LOSING_S3, NarrationBeats.of(run.phase, story))
            val danger = ui(run)
            assertEquals(requireNotNull(story.option(LOSING_S3)).outcome, danger.narration)
            // The player picked the safe card, so there's no "A losing choice" note, no cards and no ability.
            assertNull(danger.losingChoice)
            assertTrue(danger.cards.isEmpty())
            assertFalse(danger.abilityVisible)
            run.elapse()
            assertEquals(companion, RunPhase.Lost(2, LOSING_S3), run.phase)
            assertTrue(run.eventsNamed("rescue").isEmpty())
            assertEquals(companion, run.state.script.charges, run.state.charges)
        }
    }

    /** The same losing option picked as a card is an ordinary loss, with its "A losing choice" note. */
    @Test
    fun theLosingCard_itself_isStillACard() {
        val run = RunDriver(story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick(LOSING_S3)
        assertEquals(RunPhase.Lost(2, LOSING_S3), run.phase)
        assertFalse(run.state.consoleLost)
        assertEquals(requireNotNull(story.option(LOSING_S3)).text, ui(run).losingChoice)
    }

    /** Reduce Motion, no room: the cut and the win play with Continue, so nobody misses why the lever goes. */
    @Test
    fun aGameThatCantRun_playsItsTextsWithContinue() {
        val run = toConsole().console(GateOutcome.SKIPPED)
        assertEquals(RunPhase.ConsoleCut(2, skipped = true), run.phase)
        assertEquals(console.cut, ui(run).narration)
        assertNull("no game to offer", ui(run, MinigameStatus.OFFERED).minigame)
        assertTrue(ui(run).continueVisible)
        run.proceed()
        assertEquals(RunPhase.ConsoleWon(2), run.phase)
        run.proceed()
        assertEquals(RunPhase.Epilogue, run.phase)
        // The lever's part alone can be skipped too.
        val lever = toConsole().console(GateOutcome.WIN).console(GateOutcome.SKIPPED)
        assertEquals(RunPhase.ConsoleCut(2, skipped = true), lever.phase)
        assertEquals(RunPhase.ConsoleWon(2), lever.proceed().phase)
    }

    @Test
    fun aConsoleResult_countsOnlyWhereItsWaitedOn() {
        val early = RunDriver(story = story).toFirstChoice().console(GateOutcome.WIN)
        assertEquals(RunPhase.Choose(0), early.phase)
        assertEquals(listOf("console"), early.eventsNamed("run_ignored").map { RunDriver.fieldOf(it, "action") })
        assertEquals("the lever can't be lost", RunPhase.ConsoleCut(2), toConsole().console(GateOutcome.WIN).console(GateOutcome.LOSE).phase)
        assertEquals("nothing left to play", RunPhase.ConsoleCut(2, skipped = true), toConsole().console(GateOutcome.SKIPPED).console(GateOutcome.WIN).phase)
        assertEquals(RunPhase.Console(2), toConsole().pause(PauseReason.USER).console(GateOutcome.WIN).phase)
        assertEquals(RunPhase.Console(2), toConsole().breach(GateOutcome.WIN).phase)
    }

    @Test
    fun theConsole_isNeverSaved_soResumeReplaysItsScene_andItDrawsNothing() {
        val run = toConsole("rook")
        val sceneThree = run.saved.last()
        assertEquals(2, sceneThree.scene)
        run.console(GateOutcome.WIN).console(GateOutcome.WIN)
        assertEquals(sceneThree, run.saved.last())
        assertEquals(0, run.saved.last().rngDraws)
    }

    @Test
    fun autoplay_givesBothParts_withoutPlayingThem() {
        val run = toConsole()
        val at = run.state.phaseAtMs + DELAY_MS
        assertEquals(AutoplayMove.Console(GateOutcome.WIN, at), Autoplay.next(run.state, AutoplayMode.SAFE, DELAY_MS))
        assertEquals(AutoplayMove.Console(GateOutcome.LOSE, at), Autoplay.next(run.state, AutoplayMode.LOSING, DELAY_MS))
        run.console(GateOutcome.WIN)
        assertEquals(AutoplayMove.Console(GateOutcome.WIN, run.state.phaseAtMs + DELAY_MS), Autoplay.next(run.state, AutoplayMode.LOSING, DELAY_MS))
        val skipped = toConsole().console(GateOutcome.SKIPPED)
        assertTrue(Autoplay.next(skipped.state, AutoplayMode.SAFE, DELAY_MS) is AutoplayMove.Continue)
    }

    /** The voice waits while either part is played, and after a part's result until the run hears it. */
    @Test
    fun theNarration_waitsWhileAPartIsPlayed() {
        val idle = MinigameView()
        val running = MinigameView(status = MinigameStatus.RUNNING)
        assertTrue(NarrationHold.held(idle, idle, RunPhase.Console(2), console = running))
        assertTrue(NarrationHold.held(idle, idle, RunPhase.ConsoleCut(2), console = running))
        assertFalse(NarrationHold.held(idle, idle, RunPhase.ConsoleCut(2), console = idle))
        assertTrue(NarrationHold.held(idle, idle, RunPhase.Console(2), console = MinigameView(result = com.uaybalam.adventio.core.minigame.MinigameResult.WIN)))
    }

    @Test
    fun theTower_isDarkFromTheWin_andTheScorePlaysOn() {
        assertTrue(DisplayMoments.on(RunPhase.Console(2)))
        assertTrue(DisplayMoments.on(RunPhase.ConsoleCut(2)))
        assertFalse(DisplayMoments.on(RunPhase.ConsoleWon(2)))
        assertFalse(MusicMoments.opening(RunPhase.Console(2)))
        assertTrue(MusicMoments.on(RunPhase.ConsoleWon(2)))
    }

    /** Mara's seconds count only where there's a clock: the console's words on Hard. */
    @Test
    fun aTimeCompanion_addsToNinesPatience_onHardOnly() {
        val hard = StopWordRules.of(Difficulty.HARD)
        assertEquals(hard.timeS + RunConfigSeconds, AbilityRules.stopWordRules(hard, AbilityKind.TIME).timeS, 0f)
        assertEquals(hard, AbilityRules.stopWordRules(hard, AbilityKind.GUARD))
        val normal = StopWordRules.of(Difficulty.NORMAL)
        assertEquals(normal, AbilityRules.stopWordRules(normal, AbilityKind.TIME))
        assertFalse(story.hasTimedGame)
        assertTrue(story.copy(difficulty = "HARD").hasTimedGame)
    }

    @Test
    fun aStoryWithoutAConsole_goesStraightOn() {
        val run = RunDriver(story = Fixtures.sunlitGrove).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick(SAFE_S3).proceed()
        assertEquals(RunPhase.Epilogue, run.phase)
        assertNull(run.state.script.consoleAfter)
    }

    private companion object {
        const val SAFE_S3 = "s3-b"
        const val LOSING_S3 = "s3-a"
        const val DELAY_MS = 1_000L
        val RunConfigSeconds = com.uaybalam.adventio.core.config.RunConfig.TIME_BONUS_S
    }
}
