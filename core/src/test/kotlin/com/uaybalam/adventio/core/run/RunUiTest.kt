package com.uaybalam.adventio.core.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The console's projection of GUARD's call and catch (the human's decisions, 2026-11-28), on the Sunlit Grove fixture. */
class RunUiTest {
    private fun ui(run: RunDriver): RunUi = RunUiProjection.project(run.state, run.story, run.companion, run.now)

    /** The caught card keeps its losing back: face-up through RESCUE, out of play and undimmed when the cards come back. */
    @Test
    fun theCaughtCard_isFaceUpLosing_outOfPlay_andNotDimmed() {
        val run = RunDriver("rook").toFirstChoice().ability().pick("s1-b")
        val rescue = ui(run)
        assertEquals(CardFace.LOSING, rescue.cards.single { it.optionId == "s1-b" }.face)
        assertTrue(rescue.cards.filter { it.optionId != "s1-b" }.all { it.dimmed && !it.enabled })
        assertEquals(RescueUi(run.companion.name, run.companion.ability.name), rescue.rescue)
        assertEquals(run.companion.ability.rescueLine, rescue.narration)
        assertTrue(rescue.continueVisible)
        run.again()
        val again = ui(run)
        val caught = again.cards.single { it.optionId == "s1-b" }
        assertEquals(CardFace.LOSING, caught.face)
        assertFalse(caught.enabled)
        assertFalse(caught.dimmed)
        assertTrue(again.cards.filter { it.optionId != "s1-b" }.all { it.enabled && it.face == CardFace.FRONT && !it.dimmed })
        assertNull(again.rescue)
        assertEquals(run.story.scenes[0].situation, again.narration)
        assertFalse(again.continueVisible)
        // The second flip dims it with the others.
        run.choose("s1-a")
        assertTrue(ui(run).cards.single { it.optionId == "s1-b" }.dimmed)
    }

    /** The button: live in CHOOSE, ready (disabled) from the call to the end of the pick's flip, then spent. */
    @Test
    fun theGuardButton_isReadyFromTheCall_toTheFlipsEnd() {
        val run = RunDriver("rook").start().proceed()
        assertTrue(ui(run).abilityVisible)
        assertFalse(ui(run).abilityEnabled) // PRESENT: shown, not live
        run.elapse()
        assertTrue(ui(run).abilityEnabled)
        assertFalse(ui(run).abilityReady)
        run.ability()
        assertTrue(ui(run).abilityReady)
        assertFalse(ui(run).abilityEnabled)
        run.choose("s1-a")
        assertTrue(ui(run).abilityReady)
        run.elapse()
        assertFalse(ui(run).abilityReady)
        assertFalse(ui(run).abilityEnabled)
        assertEquals(0, ui(run).charges)
    }

    /** No button in LOST, for any companion, nor ever for TIME. */
    @Test
    fun theButton_hidesInLost_andTimeHasNone() {
        val lost = RunDriver("rook").toFirstChoice().pick("s1-b")
        assertFalse(ui(lost).abilityVisible)
        val time = RunDriver("mara").toFirstChoice()
        assertFalse(ui(time).abilityVisible)
        assertFalse(ui(time).abilityEnabled)
        assertEquals(0, ui(time).maxCharges)
        assertTrue(ui(RunDriver("aldric").toFirstChoice()).abilityEnabled)
    }
}
