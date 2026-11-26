package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.Prelude
import com.uaybalam.adventio.core.content.StoryGate
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.props.SwingMoments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's gate in the run (Gatehouse Lockdown, the human's decisions, 2026-11-25): after the intro the run waits on it;
 * a win, or a game that can't run, goes on to the prelude; a loss plays like a losing pick's, with the gate's outcome,
 * clip and voice, the companion's one rescue (then the prelude), otherwise LOST. Never saved, like the intro.
 */
class GateRunTest {
    private val gate = StoryGate("GATE", "Bar the gate before they arrive!", "The goblins pour in.", "the castle gate bursts open at dusk")
    private val prelude = Prelude("The siege has begun.", "a dragon circles the castle at sunset")
    private val story = Fixtures.sunlitGrove.copy(gate = gate, prelude = prelude)

    private fun toGate(
        companion: String = "aldric",
        seed: Long = 4242L,
    ) = RunDriver(companionId = companion, seed = seed, story = story).start().proceed()

    private fun ui(
        run: RunDriver,
        gateStatus: MinigameStatus? = null,
    ) = RunUiProjection.project(run.state, run.story, run.companion, run.now, gate = gateStatus)

    @Test
    fun theIntro_leadsToTheGate_whichWaitsOnItsGame() {
        val run = toGate()
        assertEquals(RunPhase.Gate, run.phase)
        assertNull(run.state.deadlineAtMs)
        assertNull(RunEngine.minContinueMs(RunPhase.Gate))
        run.press()
        assertEquals(RunPhase.Gate, run.phase)
        // Its offer's own clip loops, as a scene's does (the human's request, 2026-11-25), and its offer has a voice.
        assertEquals(listOf(BeatKind.SETTING, BeatKind.GATE), run.beats)
        val beat = run.effects.filterIsInstance<RunEffect.Cue>().last().beat
        assertEquals(ClipCue("${story.id}/${ClipIds.GATE_OFFER}", loop = true), Director.cue(beat, story.id))
        assertEquals(ClipIds.GATE_OFFER, NarrationBeats.of(run.phase, story))
        val offered = ui(run, MinigameStatus.OFFERED)
        assertEquals(gate.offer, offered.narration)
        assertEquals(MinigameUi(MinigameKind.GATE, MinigameStatus.OFFERED, enabled = true), offered.minigame)
        assertFalse(offered.continueVisible)
        assertTrue(offered.cards.isEmpty())
        assertNull(offered.scene)
        // Readying it: the row shows with its button off; with no status, no row.
        assertEquals(false, ui(run, MinigameStatus.PREPARING).minigame?.enabled)
        assertNull(ui(run).minigame)
    }

    @Test
    fun aWin_goesOnToThePrelude_andSoDoesASkip() {
        val win = toGate().gate(GateOutcome.WIN)
        assertEquals(RunPhase.Prelude, win.phase)
        assertEquals(listOf("win"), win.eventsNamed("gate_ended").map { RunDriver.fieldOf(it, "outcome") })
        // The offer's clip and voice give way to the prelude's.
        assertEquals(listOf(BeatKind.SETTING, BeatKind.GATE, BeatKind.PRELUDE), win.beats)
        assertEquals(ClipIds.PRELUDE, NarrationBeats.of(win.phase, story))
        assertEquals(RunPhase.Prelude, toGate().gate(GateOutcome.SKIPPED).phase)
        // A story with a gate and no prelude goes on to scene 1.
        assertEquals(RunPhase.Present(0), RunDriver(story = Fixtures.sunlitGrove.copy(gate = gate)).start().proceed().gate(GateOutcome.WIN).phase)
    }

    @Test
    fun aLoss_playsLikeALosingPick_withTheGatesOutcomeClipAndVoice() {
        val run = toGate().gate(GateOutcome.LOSE)
        assertEquals(RunPhase.Danger(null, ClipIds.GATE), run.phase)
        val beat = run.effects.filterIsInstance<RunEffect.Cue>().last().beat
        assertEquals(ClipCue("${story.id}/${ClipIds.GATE}", loop = false), Director.cue(beat, story.id))
        assertEquals(ClipIds.GATE, NarrationBeats.of(run.phase, story))
        val danger = ui(run)
        assertEquals(gate.outcome, danger.narration)
        // It wasn't a card the player chose.
        assertNull(danger.losingChoice)
        assertNull(danger.scene)
    }

    /** Aldric's REVEAL marks cards; it can't rescue, so a gate loss ends the story at the gate. */
    @Test
    fun withAldric_aGateLoss_endsTheStory() {
        val run = toGate("aldric").gate(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Lost(null, ClipIds.GATE, gambleFailed = false), run.phase)
        assertTrue(run.state.finished)
        assertEquals(BeatKind.LOSS, run.beats.last())
        assertEquals(listOf(false), run.effects.filterIsInstance<RunEffect.Finished>().map { it.won })
        val results = ui(run)
        assertEquals(RunOutcome.LOST, results.outcome)
        assertEquals(gate.outcome, results.narration)
        assertNull(results.losingChoice)
    }

    /** Rook's GUARD saves him, spending his one charge (Normal): a losing pick in scene 1 then ends the story. */
    @Test
    fun withRook_aGateLoss_isRescued_thenThePrelude() {
        val run = toGate("rook").gate(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Rescue(null), run.phase)
        assertEquals(0, run.state.charges)
        assertEquals(run.companion.ability.rescueLine, ui(run).narration)
        run.proceed()
        assertEquals(RunPhase.Prelude, run.phase)
        run.proceed().elapse()
        assertEquals(RunPhase.Choose(0), run.phase)
        run.pick(run.state.script.scenes[0].losingIds.first())
        assertTrue(run.phase is RunPhase.Lost)
    }

    /** Mara's GAMBLE rolls: the gate's roll is the run's first after the cards are dealt, as scene 1's would be. */
    @Test
    fun withMara_aGateLoss_rollsHerGamble() {
        val (winSeed, lossSeed) = GambleSeeds.seeds
        assertEquals(RunPhase.Rescue(null), toGate("mara", winSeed).gate(GateOutcome.LOSE).elapse().phase)
        val failed = toGate("mara", lossSeed).gate(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Lost(null, ClipIds.GATE, gambleFailed = true), failed.phase)
        assertEquals(failed.companion.ability.failLine, ui(failed).failLine)
    }

    @Test
    fun theGate_isNeverSaved_andAGateRoll_replaysOnResume() {
        val (winSeed, _) = GambleSeeds.seeds
        val run = toGate("mara", winSeed)
        assertEquals(emptyList<SceneStart>(), run.saved)
        run.gate(GateOutcome.LOSE).elapse().proceed()
        assertEquals(RunPhase.Prelude, run.phase)
        assertEquals(emptyList<SceneStart>(), run.saved)
        run.proceed()
        val start = run.saved.first()
        assertEquals(SceneStart(scene = 0, charges = 0, revealed = emptySet(), rngDraws = 1), start)
        // Resume starts scene 1 with the same random numbers the uninterrupted run has there.
        val resumed = RunDriver(companionId = "mara", seed = winSeed, story = story).restore(start)
        assertEquals(RunPhase.Present(0), resumed.phase)
        assertEquals(run.state.rngState to run.state.rngDraws, resumed.state.rngState to resumed.state.rngDraws)
    }

    @Test
    fun autoplay_givesTheGatesResult_withoutPlayingIt() {
        val run = toGate()
        val at = run.state.phaseAtMs + RunConfigDelay
        assertEquals(AutoplayMove.Gate(GateOutcome.WIN, at), Autoplay.next(run.state, AutoplayMode.SAFE, RunConfigDelay))
        assertEquals(AutoplayMove.Gate(GateOutcome.LOSE, at), Autoplay.next(run.state, AutoplayMode.LOSING, RunConfigDelay))
        assertNull(Autoplay.next(run.pause(PauseReason.USER).state, AutoplayMode.SAFE, RunConfigDelay))
    }

    @Test
    fun aGateResult_countsOnlyInTheGate() {
        val early = RunDriver(story = story).start().gate(GateOutcome.WIN)
        assertEquals(RunPhase.Intro, early.phase)
        assertEquals(listOf("gate"), early.eventsNamed("run_ignored").map { RunDriver.fieldOf(it, "action") })
        assertEquals(RunPhase.Prelude, toGate().gate(GateOutcome.WIN).gate(GateOutcome.LOSE).phase)
        // Paused, the run takes no result.
        assertEquals(RunPhase.Gate, toGate().pause(PauseReason.USER).gate(GateOutcome.WIN).phase)
    }

    @Test
    fun aStoryWithoutAGate_goesFromItsIntroToItsPrelude() {
        assertEquals(RunPhase.Prelude, RunDriver(story = Fixtures.sunlitGrove.copy(prelude = prelude)).start().proceed().phase)
    }

    /**
     * The gate belongs to the intro's moment (its alarm bells keep ringing); a gate loss's DANGER to none. Its offer reads
     * on its own track, its loss on `gate`.
     */
    @Test
    fun theGate_keepsTheIntrosSwing_andReadsItsOffer() {
        assertEquals(ClipIds.INTRO, SwingMoments.of(RunPhase.Gate, story))
        assertNull(SwingMoments.of(RunPhase.Danger(null, ClipIds.GATE), story))
        assertNull(SwingMoments.of(RunPhase.Rescue(null), story))
        assertEquals(ClipIds.GATE_OFFER, NarrationBeats.of(RunPhase.Gate, story))
        assertEquals(ClipIds.GATE, NarrationBeats.of(RunPhase.Danger(null, ClipIds.GATE), story))
    }

    @Test
    fun aWholeRunThroughTheGate_reachesWon() {
        val run = RunDriver(story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick("s3-b")
        run.proceed().proceed()
        assertEquals(RunPhase.Won, run.phase)
        val phases = run.eventsNamed("run_phase").map { RunDriver.fieldOf(it, "to") }
        assertEquals(listOf("INTRO", "GATE", "PRELUDE", "PRESENT"), phases.take(4))
    }

    private companion object {
        const val RunConfigDelay = 1_000L
    }
}
