package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DBG `stopword_tune` (2026-11-29): The Last Word's figures changed for the next game, as GateTunings does for the gate's. */
class StopWordTuningTest {
    @Test
    fun everyKnob_hasARange_thatHoldsItsDefault() {
        assertEquals(StopWordConfigCore.TUNE_RANGES.keys, StopWordTunings.knobs.map { it.key }.toSet())
        for (knob in StopWordTunings.knobs) {
            val default = knob.get(StopWordTuning.DEFAULT) ?: continue
            assertTrue(knob.key, default in knob.range)
        }
    }

    /** The rules the knobs leave to the story's difficulty are inside their ranges too. */
    @Test
    fun theStorysOwnRules_areInTheirRanges() {
        for (difficulty in Difficulty.entries) {
            val rules = StopWordRules.of(difficulty)
            val own = mapOf("time" to rules.timeS, "tries" to rules.tries.toFloat(), "scans" to rules.scans.toFloat(), "scan_strikes" to rules.scanStrikes.toFloat(), "confirm" to rules.confirmS)
            for ((key, value) in own) assertTrue("$difficulty $key", value in StopWordConfigCore.TUNE_RANGES.getValue(key))
        }
    }

    @Test
    fun untuned_everyDifficultyKeepsItsRules() {
        for (difficulty in Difficulty.entries) assertEquals(StopWordRules.of(difficulty), StopWordTuning.DEFAULT.rules(difficulty))
    }

    @Test
    fun pairs_setTheirKnobs_andTheRules() {
        val tune = StopWordTunings.parse(StopWordTuning.DEFAULT, "time=90, tries=6,scans=2,confirm=0,lever_speed=120,hud_y=1.6") as StopWordTune.Applied
        assertEquals(listOf("time", "tries", "scans", "confirm", "lever_speed", "hud_y"), tune.changed)
        val rules = tune.tuning.rules(Difficulty.NORMAL)
        assertEquals(90f, rules.timeS, 0f)
        assertEquals(6, rules.tries)
        assertEquals(2, rules.scans)
        assertEquals(0f, rules.confirmS, 0f)
        assertEquals(120f, rules.leverDegPerS, 0f)
        assertEquals(StopWordRules.of(Difficulty.NORMAL).near, rules.near)
        assertEquals(1.6f, tune.tuning.hud.y, 0f)
    }

    @Test
    fun aBadPair_changesNothing() {
        assertEquals(StopWordTune.Refused(StopWordTunings.REASON_UNKNOWN, "words"), StopWordTunings.parse(StopWordTuning.DEFAULT, "tries=5,words=3"))
        assertEquals(StopWordTune.Refused(StopWordTunings.REASON_VALUE, "tries"), StopWordTunings.parse(StopWordTuning.DEFAULT, "tries=many"))
        assertEquals(StopWordTune.Refused(StopWordTunings.REASON_VALUE, "time"), StopWordTunings.parse(StopWordTuning.DEFAULT, "time=NaN"))
        assertEquals(StopWordTune.Refused(StopWordTunings.REASON_RANGE, "ahead"), StopWordTunings.parse(StopWordTuning.DEFAULT, "ahead=0.2"))
    }

    @Test
    fun resetAndShow_andTheDescription() {
        val tuned = (StopWordTunings.parse(StopWordTuning.DEFAULT, "hud_y=1.6,tries=5") as StopWordTune.Applied).tuning
        assertEquals("tries=5,hud_y=1.6", StopWordTunings.describe(tuned, onlyTuned = true))
        assertEquals(StopWordTunings.NONE, StopWordTunings.describe(StopWordTuning.DEFAULT, onlyTuned = true))
        assertTrue(StopWordTunings.describe(StopWordTuning.DEFAULT).startsWith("time=story,tries=story"))
        for (arg in listOf("show", "-", "")) assertEquals(StopWordTune.Applied(tuned, emptyList()), StopWordTunings.parse(tuned, arg))
        assertEquals(StopWordTune.Applied(StopWordTuning.DEFAULT, listOf("tries", "hud_y")), StopWordTunings.parse(tuned, "reset"))
    }
}
