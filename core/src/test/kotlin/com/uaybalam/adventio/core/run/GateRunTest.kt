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
        // Its offer's own clip plays as a scene's does (the human's request, 2026-11-25), and its offer has a voice.
        assertEquals(listOf(BeatKind.SETTING, BeatKind.GATE), run.beats)
        val beat = run.effects.filterIsInstance<RunEffect.Cue>().last().beat
        assertEquals(ClipCue("${story.id}/${ClipIds.GATE_OFFER}", loop = false), Director.cue(beat, story.id))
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

    /** A gate loss ends the story at the gate. */
    @Test
    fun withAldric_aGateLoss_endsTheStory() {
        val run = toGate("aldric").gate(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Lost(null, ClipIds.GATE), run.phase)
        assertTrue(run.state.finished)
        assertEquals(BeatKind.LOSS, run.beats.last())
        assertEquals(listOf(false), run.effects.filterIsInstance<RunEffect.Finished>().map { it.won })
        val results = ui(run)
        assertEquals(RunOutcome.LOST, results.outcome)
        assertEquals(gate.outcome, results.narration)
        assertNull(results.losingChoice)
    }

    /** No companion rescues a gate loss (2026-11-28): the story ends at the gate whoever came along, and Rook keeps his charge. */
    @Test
    fun aGateLoss_endsTheStory_forEveryCompanion() {
        for (companion in listOf("aldric", "rook", "mara")) {
            val run = toGate(companion).gate(GateOutcome.LOSE).elapse()
            assertEquals(companion, RunPhase.Lost(null, ClipIds.GATE), run.phase)
            assertTrue(companion, run.eventsNamed("rescue").isEmpty())
            assertEquals(companion, run.state.script.charges, run.state.charges)
        }
    }

    /** The gate has no cards, so no ability button: Rook can't be called there (2026-11-28). */
    @Test
    fun theAbility_isIgnoredAtTheGate() {
        val run = toGate("rook").ability()
        assertEquals(RunPhase.Gate, run.phase)
        assertEquals(1, run.state.charges)
        assertFalse(ui(run, MinigameStatus.OFFERED).abilityVisible)
    }

    @Test
    fun theGate_isNeverSaved_andDrawsNothing() {
        val run = toGate("rook")
        assertEquals(emptyList<SceneStart>(), run.saved)
        run.gate(GateOutcome.WIN)
        assertEquals(RunPhase.Prelude, run.phase)
        assertEquals(emptyList<SceneStart>(), run.saved)
        run.proceed()
        assertEquals(SceneStart(scene = 0, charges = 1, revealed = emptySet(), rngDraws = 0), run.saved.first())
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
