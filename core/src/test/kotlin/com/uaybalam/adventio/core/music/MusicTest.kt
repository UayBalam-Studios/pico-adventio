package com.uaybalam.adventio.core.music

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.Prelude
import com.uaybalam.adventio.core.content.StoryGate
import com.uaybalam.adventio.core.music.MusicCommand.Pause
import com.uaybalam.adventio.core.music.MusicCommand.Play
import com.uaybalam.adventio.core.music.MusicCommand.Resume
import com.uaybalam.adventio.core.music.MusicCommand.Stop
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunDriver
import com.uaybalam.adventio.core.run.RunEngine
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.SceneStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's score (2026-10-28) over fixture runs of the Sunlit Grove with a score, applied after every action as
 * StoryDirector applies it: it starts with the intro, plays through the results, pauses with the run, and stops on an
 * exit or with Music off.
 */
class MusicTest {
    private val scored = Fixtures.sunlitGrove.copy(music = SCORE)

    /** A run whose music is worked out after every action; [drain] returns the player's commands since the last call. */
    private class Scored(val run: RunDriver, var musicOn: Boolean = true) {
        private var heard = MusicState()
        private val commands = mutableListOf<MusicCommand>()

        fun act(action: RunAction): Scored = apply {
            run.act(action)
            update(MusicControl.reasonFor(action))
        }

        fun update(reason: String) {
            val next = MusicState.of(run.phase, run.story, run.state.paused, musicOn)
            commands += MusicControl.commands(heard, next, reason)
            heard = next
        }

        fun start() = act(RunAction.Start(run.now))

        /** Jumps to the pending deadline (a phase's end, or Continue unlocking) and ticks there. */
        fun tick() = apply { run.state.deadlineAtMs?.let { run.at(it) } }.act(RunAction.Tick(run.now))

        fun press() = act(RunAction.Continue(run.now))

        fun proceed() = tick().press()

        fun choose(optionId: String) = act(RunAction.Choose(optionId, run.now))

        fun gate(outcome: GateOutcome) = act(RunAction.GateEnded(outcome, run.now))

        fun pause(reason: PauseReason) = act(RunAction.Pause(reason, run.now))

        fun resume(reason: PauseReason) = act(RunAction.Resume(reason, run.now))

        fun exit() = act(RunAction.Exit(RunAction.Exit.USER, run.now))

        fun drain(): List<MusicCommand> = commands.toList().also { commands.clear() }
    }

    @Test
    fun aWin_playsTheScoreOnce_fromTheIntroThroughTheResults() {
        val run = Scored(RunDriver(story = scored))
        assertEquals(listOf(Play(SCORE, paused = false)), run.start().drain())
        run.proceed().tick().choose("s1-a").tick().proceed().tick().choose("s2-a").tick().proceed().tick().choose("s3-b").tick()
        assertEquals(RunPhase.Safe(2, "s3-b"), run.run.phase)
        run.proceed().proceed()
        assertEquals(RunPhase.Won, run.run.phase)
        // Every beat, the flip and the results keep the same score going: nothing stops or starts it again.
        assertEquals(emptyList<MusicCommand>(), run.drain())
    }

    @Test
    fun aLoss_keepsTheScoreOnTheResults() {
        val run = Scored(RunDriver(companionId = "aldric", story = scored)).start().proceed().tick().choose("s1-b").tick().tick()
        assertEquals(RunPhase.Lost(0, "s1-b", gambleFailed = false), run.run.phase)
        assertEquals(listOf(Play(SCORE, paused = false)), run.drain())
    }

    @Test
    fun theRunsPause_pausesTheScore_untilItsLastReasonClears() {
        val run = Scored(RunDriver(story = scored)).start()
        run.drain()
        assertEquals(listOf(Pause), run.pause(PauseReason.USER).drain())
        assertEquals(emptyList<MusicCommand>(), run.pause(PauseReason.SYSTEM).drain())
        assertEquals(emptyList<MusicCommand>(), run.resume(PauseReason.USER).drain())
        assertEquals(listOf(Resume), run.resume(PauseReason.SYSTEM).drain())
    }

    @Test
    fun exit_stopsTheScore() {
        val run = Scored(RunDriver(story = scored)).start().proceed()
        run.drain()
        assertEquals(listOf(Stop(MusicControl.REASON_EXIT)), run.exit().drain())
        assertTrue(run.run.phase is RunPhase.Abandoned)
    }

    @Test
    fun musicOff_stopsTheScore_andOnPlaysItAgain() {
        val run = Scored(RunDriver(story = scored)).start().proceed()
        run.drain()
        run.musicOn = false
        run.update(MusicControl.REASON_OFF)
        assertEquals(listOf(Stop(MusicControl.REASON_OFF)), run.drain())
        run.musicOn = true
        run.update(MusicControl.REASON_NEXT)
        assertEquals(listOf(Play(SCORE, paused = false)), run.drain())
    }

    @Test
    fun aStoryWithoutAScore_playsNone() {
        val run = Scored(RunDriver()).start().proceed().tick().choose("s1-a").tick()
        run.pause(PauseReason.USER).resume(PauseReason.USER).exit()
        assertEquals(emptyList<MusicCommand>(), run.drain())
    }

    @Test
    fun aRestoredRun_playsItsScore_andOneThatStartsPausedWaits() {
        val driver = RunDriver(story = scored)
        val step = RunEngine.restore(driver.state.setup, driver.state.script, SceneStart(1, 1, emptySet(), 0), 0L)
        assertEquals(RunPhase.Present(1), step.state.phase)
        val state = MusicState.of(step.state.phase, scored, step.state.paused, musicOn = true)
        assertEquals(listOf(Play(SCORE, paused = false)), MusicControl.commands(MusicState(), state, MusicControl.REASON_NEXT))
        assertEquals(listOf(Play(SCORE, paused = true)), MusicControl.commands(MusicState(), MusicState(SCORE, paused = true), MusicControl.REASON_NEXT))
    }

    @Test
    fun theScoreWaitsForTheIntro_andEndsWithAnAbandonedRun() {
        assertFalse(MusicMoments.on(RunPhase.Idle))
        assertTrue(MusicMoments.on(RunPhase.Intro))
        assertTrue(MusicMoments.on(RunPhase.Won))
        assertFalse(MusicMoments.on(RunPhase.Abandoned(RunAction.Exit.USER)))
        assertEquals(MusicState(null), MusicState.of(RunPhase.Idle, scored, paused = false, musicOn = true))
    }

    // ---- A story's opening music (the human's request, 2026-11-26): the intro and the gate, then a crossfade to the score.

    private val gate = StoryGate("GATE", "Bar the gate!", "The goblins pour in.", "the gate bursts open", offerVideo = "a guard runs to the gate")
    private val opened = scored.copy(openingMusic = OPENING, gate = gate, prelude = Prelude("The siege has begun.", "a dragon circles the castle"))

    @Test
    fun theOpeningMusic_playsThroughTheIntroAndTheGate_thenGivesWayToTheScoreAtThePrelude() {
        val run = Scored(RunDriver(story = opened))
        assertEquals(listOf(Play(OPENING, paused = false)), run.start().drain())
        run.proceed()
        assertEquals(RunPhase.Gate, run.run.phase)
        assertEquals(emptyList<MusicCommand>(), run.drain())
        // At the prelude the score takes over: one Play and no Stop, which the player crossfades.
        run.gate(GateOutcome.WIN)
        assertEquals(RunPhase.Prelude, run.run.phase)
        assertEquals(listOf(Play(SCORE, paused = false)), run.drain())
        run.proceed().tick().choose("s1-a").tick().proceed()
        assertEquals(RunPhase.Present(1), run.run.phase)
        assertEquals(emptyList<MusicCommand>(), run.drain())
    }

    /** The story never started, so a gate loss keeps the opening music, through its results when no one rescues. */
    @Test
    fun aGateLoss_keepsTheOpeningMusic_andARescueHandsOverAtThePrelude() {
        val lost = Scored(RunDriver(companionId = "aldric", story = opened)).start().proceed().gate(GateOutcome.LOSE).tick()
        assertEquals(RunPhase.Lost(null, ClipIds.GATE, gambleFailed = false), lost.run.phase)
        assertEquals(listOf(Play(OPENING, paused = false)), lost.drain())
        val rescued = Scored(RunDriver(companionId = "rook", story = opened)).start().proceed().gate(GateOutcome.LOSE).tick()
        assertEquals(RunPhase.Rescue(null), rescued.run.phase)
        assertEquals(listOf(Play(OPENING, paused = false)), rescued.drain())
        rescued.proceed()
        assertEquals(RunPhase.Prelude, rescued.run.phase)
        assertEquals(listOf(Play(SCORE, paused = false)), rescued.drain())
    }

    @Test
    fun withoutAPrelude_theScoreTakesOverAtSceneOne() {
        val gated = Scored(RunDriver(story = opened.copy(prelude = null))).start().proceed().gate(GateOutcome.SKIPPED)
        assertEquals(RunPhase.Present(0), gated.run.phase)
        assertEquals(listOf(Play(OPENING, paused = false), Play(SCORE, paused = false)), gated.drain())
        val plain = Scored(RunDriver(story = scored.copy(openingMusic = OPENING))).start().proceed()
        assertEquals(RunPhase.Present(0), plain.run.phase)
        assertEquals(listOf(Play(OPENING, paused = false), Play(SCORE, paused = false)), plain.drain())
    }

    /** Resume starts at a scene: only the score. A new run (Restart, Play again, Try again) asks for the opening again. */
    @Test
    fun aRestoredRun_playsTheScore_andANewRunTheOpeningAgain() {
        val driver = RunDriver(story = opened)
        val step = RunEngine.restore(driver.state.setup, driver.state.script, SceneStart(1, 1, emptySet(), 0), 0L)
        assertEquals(MusicState(SCORE), MusicState.of(step.state.phase, opened, step.state.paused, musicOn = true))
        // The new run's StoryDirector starts from nothing; the old run's score was let go with "run_ended".
        assertEquals(listOf(Play(OPENING, paused = false)), Scored(RunDriver(story = opened)).start().drain())
    }

    @Test
    fun aTrackGivingWayToAnother_isOnePlay_andAnExitStopsTheOpeningMusic() {
        assertEquals(listOf(Play(SCORE, paused = true)), MusicControl.commands(MusicState(OPENING), MusicState(SCORE, paused = true), MusicControl.REASON_NEXT))
        val run = Scored(RunDriver(story = opened)).start().proceed()
        run.drain()
        assertEquals(listOf(Stop(MusicControl.REASON_EXIT)), run.exit().drain())
    }

    @Test
    fun theOpening_isTheIntroTheGateAndAGateLoss() {
        for (phase in listOf(RunPhase.Intro, RunPhase.Gate, RunPhase.Danger(null, ClipIds.GATE), RunPhase.Rescue(null), RunPhase.Lost(null, ClipIds.GATE, false))) {
            assertTrue("$phase", MusicMoments.opening(phase))
        }
        for (phase in listOf(RunPhase.Prelude, RunPhase.Present(0), RunPhase.Danger(0, "s1-b"), RunPhase.Rescue(0), RunPhase.Epilogue, RunPhase.Won)) {
            assertFalse("$phase", MusicMoments.opening(phase))
        }
        // A story without opening music plays its score there.
        assertEquals(MusicState(SCORE), MusicState.of(RunPhase.Gate, scored.copy(gate = gate), paused = false, musicOn = true))
    }

    private companion object {
        const val SCORE = "beneath_the_ancient_boughs"
        const val OPENING = "the_gates_of_highcrest"
    }
}
