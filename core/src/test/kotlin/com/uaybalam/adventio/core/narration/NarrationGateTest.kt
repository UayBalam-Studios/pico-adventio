package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.run.RunDriver
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.RunUiProjection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Continue waits for the beat's voice the first time it plays in the session (the human's request and picks, 2026-11-27). */
class NarrationGateTest {
    private val run = "run-1"
    private val intro = NarrationState(track = "intro")
    private val playing = VoiceStatus(owner = run, storyId = "fantasy-sunlit-grove", track = "intro", pending = true)

    @Test
    fun aVoiceStillToBeHeard_holdsContinue() {
        assertTrue(NarrationGate.holdsContinue(run, intro, playing, heardBefore = false))
        // A paused run keeps it held: the voice is paused, still to be heard out.
        assertTrue(NarrationGate.holdsContinue(run, intro.copy(paused = true), playing, heardBefore = false))
    }

    @Test
    fun aFinishedFailedOrStoppedVoice_letsItGo() {
        assertFalse(NarrationGate.holdsContinue(run, intro, playing.copy(pending = false), heardBefore = false))
        assertFalse(NarrationGate.holdsContinue(run, intro, VoiceStatus(), heardBefore = false))
    }

    @Test
    fun noVoiceForTheBeat_orNarrationOff_neverHolds() {
        assertFalse(NarrationGate.holdsContinue(run, NarrationState(track = null), playing, heardBefore = false))
    }

    @Test
    fun aVoiceHeardToItsEndBefore_doesNotHoldAgain() {
        assertFalse(NarrationGate.holdsContinue(run, intro, playing, heardBefore = true))
    }

    @Test
    fun anotherRunsOrAnotherBeatsVoice_doesNotHold() {
        assertFalse(NarrationGate.holdsContinue(run, intro, playing.copy(owner = "run-0"), heardBefore = false))
        assertFalse(NarrationGate.holdsContinue(run, intro, playing.copy(track = "prelude"), heardBefore = false))
    }

    @Test
    fun aHeldVoice_keepsContinueDimmedPastTheMinimumTime() {
        val driver = RunDriver().start().at(4_000)
        assertTrue(driver.phase == RunPhase.Intro)
        assertTrue(RunUiProjection.project(driver.state, driver.story, driver.companion, driver.now).continueEnabled)
        assertFalse(RunUiProjection.project(driver.state, driver.story, driver.companion, driver.now, voiceHolds = true).continueEnabled)
    }
}
