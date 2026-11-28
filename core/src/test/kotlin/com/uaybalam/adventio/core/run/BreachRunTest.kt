package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.StoryBreach
import com.uaybalam.adventio.core.content.StoryCreature
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureMoments
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.music.MusicMoments
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.props.SwingMoments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's breach in the run (Hold the Gate, the human's decisions, 2026-11-27): after the scene it follows (a safe
 * outcome, or a rescue) the run waits on it; a held gate, or a game that can't run, goes on to the next scene; a breach
 * plays like the gate's loss: its outcome, clip and voice, the companion's one rescue (then the next scene), otherwise
 * LOST. It's never saved, so Resume replays the scene before it, and the creature stays away from it.
 */
class BreachRunTest {
    private val breach =
        StoryBreach("BREACH", "s1", "A ram pounds the gate! Hold it!", "a ram pounds the barred gate", "The gate bursts inward.", "goblins pour through the breach")
    private val story = Fixtures.sunlitGrove.copy(breach = breach)

    /** Through scene 1's safe card to the breach. */
    private fun toBreach(
        companion: String = "aldric",
        seed: Long = 4242L,
    ) = RunDriver(companionId = companion, seed = seed, story = story).toFirstChoice().pick(SAFE_S1).proceed()

    private fun ui(
        run: RunDriver,
        status: MinigameStatus? = null,
    ) = RunUiProjection.project(run.state, run.story, run.companion, run.now, breach = status)

    @Test
    fun aSafeOutcome_leadsToTheBreach_whichWaitsOnItsGame() {
        val run = toBreach()
        assertEquals(RunPhase.Breach(0), run.phase)
        assertEquals(0, run.state.script.breachAfter)
        assertNull(run.state.deadlineAtMs)
        assertNull(RunEngine.minContinueMs(RunPhase.Breach(0)))
        run.press()
        assertEquals(RunPhase.Breach(0), run.phase)
        assertEquals(BeatKind.BREACH, run.beats.last())
        val beat = run.effects.filterIsInstance<RunEffect.Cue>().last().beat
        assertEquals(ClipCue("${story.id}/${ClipIds.BREACH_OFFER}", loop = false), Director.cue(beat, story.id))
        assertEquals(ClipIds.BREACH_OFFER, NarrationBeats.of(run.phase, story))
        val offered = ui(run, MinigameStatus.OFFERED)
        assertEquals(breach.offer, offered.narration)
        assertEquals(MinigameUi(MinigameKind.BREACH, MinigameStatus.OFFERED, enabled = true), offered.minigame)
        assertFalse(offered.continueVisible)
        assertTrue(offered.cards.isEmpty())
        assertFalse(offered.revealVisible)
        assertEquals(0, offered.scene)
        assertEquals(false, ui(run, MinigameStatus.PREPARING).minigame?.enabled)
        assertNull(ui(run).minigame)
    }

    @Test
    fun aHeldGate_goesOnToTheNextScene_andSoDoesASkip() {
        val held = toBreach().breach(GateOutcome.WIN)
        assertEquals(RunPhase.Present(1), held.phase)
        val ended = held.eventsNamed("breach_ended").single()
        assertEquals("win", RunDriver.fieldOf(ended, "outcome"))
        assertEquals(0, RunDriver.fieldOf(ended, "scene"))
        assertEquals(RunPhase.Present(1), toBreach().breach(GateOutcome.SKIPPED).phase)
    }

    @Test
    fun aRescueInItsScene_stillLeadsToTheBreach() {
        val run = RunDriver(companionId = "rook", story = story).toFirstChoice()
        run.pick(run.state.script.scenes[0].losingIds.first())
        assertEquals(RunPhase.Rescue(0), run.phase)
        run.proceed()
        assertEquals(RunPhase.Breach(0), run.phase)
    }

    @Test
    fun aBreach_playsLikeALosingPick_withTheBreachsOutcomeClipAndVoice() {
        val run = toBreach().breach(GateOutcome.LOSE)
        assertEquals(RunPhase.Danger(0, ClipIds.BREACH), run.phase)
        assertTrue(run.phase.atBreach)
        val beat = run.effects.filterIsInstance<RunEffect.Cue>().last().beat
        assertEquals(ClipCue("${story.id}/${ClipIds.BREACH}", loop = false), Director.cue(beat, story.id))
        assertEquals(ClipIds.BREACH, NarrationBeats.of(run.phase, story))
        val danger = ui(run)
        assertEquals(breach.outcome, danger.narration)
        // Scene 1's cards, its pick and Aldric's Reveal aren't the breach's.
        assertNull(danger.losingChoice)
        assertTrue(danger.cards.isEmpty())
        assertFalse(danger.revealVisible)
    }

    @Test
    fun withAldric_aBreach_endsTheStory() {
        val run = toBreach("aldric").breach(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Lost(0, ClipIds.BREACH, gambleFailed = false), run.phase)
        assertTrue(run.state.finished)
        assertEquals(BeatKind.LOSS, run.beats.last())
        val results = ui(run)
        assertEquals(RunOutcome.LOST, results.outcome)
        assertEquals(breach.outcome, results.narration)
        assertNull(results.losingChoice)
        assertTrue(results.cards.isEmpty())
    }

    /** Rook's GUARD saves him, and his Continue goes on to scene 2, not back into the breach. */
    @Test
    fun withRook_aBreach_isRescued_thenTheNextScene() {
        val run = toBreach("rook").breach(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Rescue(0, breach = true), run.phase)
        assertTrue(run.phase.atBreach)
        assertEquals(0, run.state.charges)
        assertEquals(run.companion.ability.rescueLine, ui(run).narration)
        assertTrue(ui(run).cards.isEmpty())
        run.proceed()
        assertEquals(RunPhase.Present(1), run.phase)
    }

    @Test
    fun withMara_aBreach_rollsHerGamble() {
        val (winSeed, lossSeed) = GambleSeeds.seeds
        assertEquals(RunPhase.Rescue(0, breach = true), toBreach("mara", winSeed).breach(GateOutcome.LOSE).elapse().phase)
        val failed = toBreach("mara", lossSeed).breach(GateOutcome.LOSE).elapse()
        assertEquals(RunPhase.Lost(0, ClipIds.BREACH, gambleFailed = true), failed.phase)
        assertEquals(failed.companion.ability.failLine, ui(failed).failLine)
    }

    @Test
    fun theBreach_isNeverSaved_soResumeReplaysItsScene_andItsRollCountsForTheNext() {
        val (winSeed, _) = GambleSeeds.seeds
        val run = toBreach("mara", winSeed)
        val sceneOne = run.saved.first()
        assertEquals(0, sceneOne.scene)
        assertEquals(setOf(sceneOne), run.saved.toSet())
        run.breach(GateOutcome.LOSE).elapse().proceed()
        assertEquals(RunPhase.Present(1), run.phase)
        val sceneTwo = run.saved.last()
        assertEquals(SceneStart(scene = 1, charges = 0, revealed = emptySet(), rngDraws = 1), sceneTwo)
        val resumed = RunDriver(companionId = "mara", seed = winSeed, story = story).restore(sceneTwo)
        assertEquals(RunPhase.Present(1), resumed.phase)
        assertEquals(run.state.rngState to run.state.rngDraws, resumed.state.rngState to resumed.state.rngDraws)
    }

    @Test
    fun autoplay_givesTheBreachsResult_withoutPlayingIt() {
        val run = toBreach()
        val at = run.state.phaseAtMs + DELAY_MS
        assertEquals(AutoplayMove.Breach(GateOutcome.WIN, at), Autoplay.next(run.state, AutoplayMode.SAFE, DELAY_MS))
        assertEquals(AutoplayMove.Breach(GateOutcome.LOSE, at), Autoplay.next(run.state, AutoplayMode.LOSING, DELAY_MS))
        assertNull(Autoplay.next(run.pause(PauseReason.USER).state, AutoplayMode.SAFE, DELAY_MS))
    }

    @Test
    fun aBreachResult_countsOnlyAtTheBreach() {
        val early = RunDriver(story = story).toFirstChoice().breach(GateOutcome.WIN)
        assertEquals(RunPhase.Choose(0), early.phase)
        assertEquals(listOf("breach"), early.eventsNamed("run_ignored").map { RunDriver.fieldOf(it, "action") })
        assertEquals(RunPhase.Present(1), toBreach().breach(GateOutcome.WIN).breach(GateOutcome.LOSE).phase)
        assertEquals(RunPhase.Breach(0), toBreach().pause(PauseReason.USER).breach(GateOutcome.WIN).phase)
        // A gate's result isn't the breach's.
        assertEquals(RunPhase.Breach(0), toBreach().gate(GateOutcome.WIN).phase)
    }

    /** The breach keeps its scene's swing and the story's score; the creature stays away from it and comes back after. */
    @Test
    fun theBreach_keepsItsScenesSwingAndScore_andTheCreatureStaysAway() {
        assertEquals("s1", SwingMoments.of(RunPhase.Breach(0), story))
        assertFalse(MusicMoments.opening(RunPhase.Breach(0)))
        assertFalse(MusicMoments.opening(RunPhase.Danger(0, ClipIds.BREACH)))
        val creature = StoryCreature("rukul")
        val withCreature = story.copy(creature = creature)
        listOf(RunPhase.Breach(0), RunPhase.Danger(0, ClipIds.BREACH), RunPhase.Rescue(0, breach = true), RunPhase.Lost(0, ClipIds.BREACH, false)).forEach {
            assertEquals("$it", CreatureAct.NONE, CreatureMoments.act(it, listOf(SAFE_S1), withCreature.creature))
        }
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Safe(0, SAFE_S1), listOf(SAFE_S1), withCreature.creature))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Present(1), listOf(SAFE_S1), withCreature.creature))
    }

    @Test
    fun aBreachAfterTheLastScene_leadsToTheEpilogue() {
        val last = story.copy(breach = breach.copy(after = "s3"))
        val run = RunDriver(story = last).toFirstChoice().pick(SAFE_S1).toNextChoice().pick("s2-a").toNextChoice().pick("s3-b").proceed()
        assertEquals(RunPhase.Breach(2), run.phase)
        assertEquals(RunPhase.Epilogue, run.breach(GateOutcome.WIN).phase)
    }

    @Test
    fun aWholeRunThroughTheBreach_reachesWon() {
        val run = RunDriver(story = story).toFirstChoice().pick(SAFE_S1).toNextChoice().pick("s2-a").toNextChoice().pick("s3-b")
        run.proceed().proceed()
        assertEquals(RunPhase.Won, run.phase)
        val phases = run.eventsNamed("run_phase").map { RunDriver.fieldOf(it, "to") }
        val i = phases.indexOf("BREACH")
        assertEquals(listOf("SAFE", "BREACH", "PRESENT"), phases.subList(i - 1, i + 2))
    }

    @Test
    fun aStoryWithoutABreach_goesStraightOn() {
        val run = RunDriver(story = Fixtures.sunlitGrove).toFirstChoice().pick(SAFE_S1).proceed()
        assertEquals(RunPhase.Present(1), run.phase)
        assertNull(run.state.script.breachAfter)
    }

    private companion object {
        const val SAFE_S1 = "s1-a"
        const val DELAY_MS = 1_000L
    }
}
