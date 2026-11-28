package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DBG `breach_tune` (2026-11-27): Hold the Gate's figures changed for the next game, as GateTunings does for the gate's. */
class BreachTuningTest {
    @Test
    fun everyKnob_hasARange_thatHoldsItsDefault() {
        BreachTunings.knobs.forEach { assertTrue(it.key, it.get(BreachTuning.DEFAULT) in it.range) }
        assertEquals(BreachConfigCore.TUNE_RANGES.keys, BreachTunings.knobs.map { it.key }.toSet())
    }

    @Test
    fun pairs_setTheirKnobs_andTheRules() {
        val tune = BreachTunings.parse(BreachTuning.DEFAULT, "time=45, pace=1.5,repair=0.8,snap=0") as BreachTune.Applied
        assertEquals(listOf("time", "pace", "repair", "snap"), tune.changed)
        val rules = tune.tuning.rules
        assertEquals(45f, rules.timeS, 0f)
        assertEquals(1.5f, rules.pace, 0f)
        assertEquals(0.8f, rules.repairScale, 0f)
        assertFalse(rules.snap)
    }

    @Test
    fun aBadPair_changesNothing() {
        assertEquals(BreachTune.Refused(BreachTunings.REASON_UNKNOWN, "speed"), BreachTunings.parse(BreachTuning.DEFAULT, "time=40,speed=2"))
        assertEquals(BreachTune.Refused(BreachTunings.REASON_VALUE, "time"), BreachTunings.parse(BreachTuning.DEFAULT, "time=soon"))
        assertEquals(BreachTune.Refused(BreachTunings.REASON_RANGE, "pace"), BreachTunings.parse(BreachTuning.DEFAULT, "pace=9"))
    }

    @Test
    fun resetAndShow_andTheDescription() {
        val tuned = (BreachTunings.parse(BreachTuning.DEFAULT, "hud_y=2.9") as BreachTune.Applied).tuning
        assertEquals("hud_y=2.9", BreachTunings.describe(tuned, onlyTuned = true))
        assertEquals(BreachTunings.NONE, BreachTunings.describe(BreachTuning.DEFAULT, onlyTuned = true))
        assertEquals(BreachTune.Applied(tuned, emptyList()), BreachTunings.parse(tuned, "show"))
        assertEquals(BreachTune.Applied(BreachTuning.DEFAULT, listOf("hud_y")), BreachTunings.parse(tuned, "reset"))
    }
}
