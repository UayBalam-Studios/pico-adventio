package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.run.RunPhase
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When the narration waits on a mini-game (StoryDirector's rule): a scene's game (2026-11-23) and the gate's
 * (2026-11-25), whose offer now has a voice that "Bar the gate" stops.
 */
class NarrationHoldTest {
    private val none = MinigameView()

    private fun view(
        status: MinigameStatus?,
        result: MinigameResult? = null,
        readying: Boolean = false,
    ) = MinigameView(status, result = result, readying = readying)

    @Test
    fun theGatesOffer_reads_whileOffered_andWhileTheGateGetsReady() {
        assertFalse(NarrationHold.held(none, none, RunPhase.Gate))
        assertFalse(NarrationHold.held(none, view(MinigameStatus.OFFERED), RunPhase.Gate))
        // "Readying the gate…" (a room still opening, models still loading): nothing has started.
        assertFalse(NarrationHold.held(none, view(MinigameStatus.PREPARING, readying = true), RunPhase.Gate))
    }

    @Test
    fun aStartedGate_holdsIt_untilItsResultReachesTheRun() {
        for (status in listOf(MinigameStatus.PREPARING, MinigameStatus.RUNNING, MinigameStatus.ENDING)) {
            assertTrue("$status", NarrationHold.held(none, view(status), RunPhase.Gate))
        }
        // Settled, the gate's result is on its way to the run: the offer doesn't start again meanwhile.
        assertTrue(NarrationHold.held(none, view(null, MinigameResult.WIN), RunPhase.Gate))
        // The run has moved on: the prelude's voice, or the loss's, plays.
        assertFalse(NarrationHold.held(none, view(null, MinigameResult.WIN), RunPhase.Prelude))
        assertFalse(NarrationHold.held(none, view(null, MinigameResult.LOSE), RunPhase.Danger(null, ClipIds.GATE)))
        // Stopped without a result, it's offered again, and its offer reads again.
        assertFalse(NarrationHold.held(none, view(MinigameStatus.OFFERED), RunPhase.Gate))
    }

    @Test
    fun aScenesGame_holdsAsBefore() {
        for (status in listOf(MinigameStatus.PREPARING, MinigameStatus.RUNNING, MinigameStatus.ENDING)) {
            assertTrue("$status", NarrationHold.held(view(status), none, RunPhase.Choose(2)))
        }
        assertFalse(NarrationHold.held(view(MinigameStatus.OFFERED), none, RunPhase.Choose(2)))
        // Its result holds the scene's voice until it's the scene's pick.
        assertTrue(NarrationHold.held(view(null, MinigameResult.WIN), none, RunPhase.Choose(2)))
        assertFalse(NarrationHold.held(view(null, MinigameResult.WIN), none, RunPhase.Present(2)))
    }
}
