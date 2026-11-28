package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.narration.NarrationCommand.Pause
import com.uaybalam.adventio.core.narration.NarrationCommand.Play
import com.uaybalam.adventio.core.narration.NarrationCommand.Resume
import com.uaybalam.adventio.core.narration.NarrationCommand.Stop
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunDriver
import com.uaybalam.adventio.core.run.RunEngine
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.SceneStart
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Voice narration (2026-10-27) over fixture runs of the Sunlit Grove, applied after every action as StoryDirector
 * applies it: each text's track plays once, Continue or a card pick stops it, the run's pause pauses it.
 */
class NarrationTest {
    /** A run whose narration is worked out after every action; [drain] returns the player's commands since the last call. */
    private class Narrated(val run: RunDriver = RunDriver()) {
        private var heard = NarrationState()
        private val commands = mutableListOf<NarrationCommand>()

        fun act(action: RunAction): Narrated = apply {
            run.act(action)
            val next = NarrationState(NarrationBeats.of(run.phase, run.story), run.state.paused)
            commands += NarrationControl.commands(heard, next, NarrationControl.reasonFor(action))
            heard = next
        }

        fun start() = act(RunAction.Start(run.now))

        /** Jumps to the pending deadline (a phase's end, or Continue unlocking) and ticks there. */
        fun tick() = apply { run.state.deadlineAtMs?.let { run.at(it) } }.act(RunAction.Tick(run.now))

        fun press() = act(RunAction.Continue(run.now))

        fun proceed() = tick().press()

        fun choose(optionId: String) = act(RunAction.Choose(optionId, run.now))

        fun ability() = act(RunAction.UseAbility(run.now))

        fun pause(reason: PauseReason) = act(RunAction.Pause(reason, run.now))

        fun resume(reason: PauseReason) = act(RunAction.Resume(reason, run.now))

        fun exit() = act(RunAction.Exit(RunAction.Exit.USER, run.now))

        fun drain(): List<NarrationCommand> = commands.toList().also { commands.clear() }
    }

    @Test
    fun aWin_voicesEachTextOnce_andContinueOrAPickStopsIt() {
        val run = Narrated()
        assertEquals(listOf(Play("intro", paused = false)), run.start().drain())
        assertEquals(listOf(Stop("continue"), Play("s1", paused = false)), run.proceed().drain())
        // PRESENT → CHOOSE keeps the situation's voice; a card pick stops it, and the flip has none.
        assertEquals(emptyList<NarrationCommand>(), run.tick().drain())
        assertEquals(RunPhase.Choose(0), run.run.phase)
        assertEquals(listOf(Stop("choice")), run.choose("s1-a").drain())
        assertEquals(listOf(Play("s1-a", paused = false)), run.tick().drain())
        assertEquals(listOf(Stop("continue"), Play("s2", paused = false)), run.proceed().drain())
        run.tick().choose("s2-a").tick().proceed().tick().choose("s3-b").tick().drain()
        assertEquals(RunPhase.Safe(2, "s3-b"), run.run.phase)
        assertEquals(listOf(Stop("continue"), Play("epilogue", paused = false)), run.proceed().drain())
        // The results show the epilogue's text again, without its voice.
        assertEquals(listOf(Stop("continue")), run.proceed().drain())
        assertEquals(RunPhase.Won, run.run.phase)
    }

    @Test
    fun aLoss_keepsTheOutcomesVoiceIntoTheResults() {
        val run = Narrated(RunDriver(companionId = "aldric")).start().proceed().tick()
        run.drain()
        assertEquals(listOf(Stop("choice")), run.choose("s1-b").drain())
        assertEquals(listOf(Play("s1-b", paused = false)), run.tick().drain())
        assertEquals(emptyList<NarrationCommand>(), run.tick().drain())
        assertEquals(RunPhase.Lost(0, "s1-b"), run.run.phase)
    }

    /**
     * GUARD's catch (2026-11-28) has no voice, and nor have the cards dealt again after it: the situation's voice, stopped
     * by the pick, doesn't play twice. The safe card's outcome is voiced as usual.
     */
    @Test
    fun rooksCatch_isSilent_andTheSecondDealDoesntReplayTheSituation() {
        val run = Narrated(RunDriver(companionId = "rook")).start().proceed().tick().ability()
        run.drain()
        assertEquals(listOf(Stop("choice")), run.choose("s1-b").drain())
        assertEquals(emptyList<NarrationCommand>(), run.tick().drain())
        assertEquals(RunPhase.Rescue(0, "s1-b"), run.run.phase)
        assertEquals(emptyList<NarrationCommand>(), run.proceed().drain())
        assertEquals(RunPhase.Choose(0, again = true), run.run.phase)
        assertEquals(null, NarrationBeats.of(run.run.phase, run.run.story))
        assertEquals(emptyList<NarrationCommand>(), run.choose("s1-a").drain())
        assertEquals(listOf(Play("s1-a", paused = false)), run.tick().drain())
    }

    @Test
    fun theRunsPause_pausesTheVoice_untilItsLastReasonClears() {
        val run = Narrated().start()
        run.drain()
        assertEquals(listOf(Pause), run.pause(PauseReason.USER).drain())
        assertEquals(emptyList<NarrationCommand>(), run.pause(PauseReason.SYSTEM).drain())
        assertEquals(emptyList<NarrationCommand>(), run.resume(PauseReason.USER).drain())
        assertEquals(listOf(Resume), run.resume(PauseReason.SYSTEM).drain())
    }

    @Test
    fun exit_stopsTheVoice() {
        val run = Narrated().start().proceed()
        run.drain()
        assertEquals(listOf(Stop("exit")), run.exit().drain())
    }

    @Test
    fun aRestoredRun_startsItsScenesVoice() {
        val driver = RunDriver()
        val step = RunEngine.restore(driver.state.setup, driver.state.script, SceneStart(1, 1, emptySet(), 0), 0L)
        assertEquals(RunPhase.Present(1), step.state.phase)
        assertEquals("s2", NarrationBeats.of(step.state.phase, driver.story))
        assertEquals(listOf(Play("s2", paused = false)), NarrationControl.commands(NarrationState(), NarrationState("s2"), NarrationControl.REASON_NEXT))
    }

    @Test
    fun theSameTrack_neverPlaysAgain_andOneThatStartsPaused_waits() {
        assertEquals(emptyList<NarrationCommand>(), NarrationControl.commands(NarrationState("s1"), NarrationState("s1"), "next"))
        assertEquals(listOf(Play("s2", paused = true)), NarrationControl.commands(NarrationState(null, paused = true), NarrationState("s2", paused = true), "next"))
        // A pause between beats has nothing to pause.
        assertEquals(emptyList<NarrationCommand>(), NarrationControl.commands(NarrationState(null), NarrationState(null, paused = true), "next"))
    }

    @Test
    fun narrationOff_stopsTheVoice_withItsReason() {
        assertEquals(listOf(Stop("off")), NarrationControl.commands(NarrationState("intro"), NarrationState(null), NarrationControl.REASON_OFF))
    }
}
