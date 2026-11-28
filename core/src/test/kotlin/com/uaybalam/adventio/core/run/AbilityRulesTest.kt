package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.minigame.breach.BreachRules
import com.uaybalam.adventio.core.minigame.gate.GateRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-03 and FR-08, with the abilities as the human reworked them (2026-11-28). */
class AbilityRulesTest {
    @Test
    fun chargesPerDifficulty_andTimeHasNone() {
        for (kind in listOf(AbilityKind.REVEAL, AbilityKind.GUARD)) {
            assertEquals(2, AbilityRules.charges(kind, Difficulty.EASY))
            assertEquals(1, AbilityRules.charges(kind, Difficulty.NORMAL))
            assertEquals(1, AbilityRules.charges(kind, Difficulty.HARD))
        }
        Difficulty.entries.forEach { assertEquals(0, AbilityRules.charges(AbilityKind.TIME, it)) }
    }

    @Test
    fun hintsOnlyOnEasy() {
        assertEquals(true, AbilityRules.hintsShown(Difficulty.EASY))
        assertEquals(false, AbilityRules.hintsShown(Difficulty.NORMAL))
        assertEquals(false, AbilityRules.hintsShown(Difficulty.HARD))
    }

    @Test
    fun timerOnlyOnHard() {
        assertEquals(null, RunConfig.decisionMs(Difficulty.EASY))
        assertEquals(null, RunConfig.decisionMs(Difficulty.NORMAL))
        assertEquals(20_000L, RunConfig.decisionMs(Difficulty.HARD))
    }

    /** TIME buys 15 s: the gate's countdown is longer, the breach's hold shorter (never under its floor); DBG tuning stays the base. */
    @Test
    fun timeBonus_gatePlus15_breachMinus15_flooredAtTheShortestHold() {
        assertEquals(15f, RunConfig.TIME_BONUS_S, 0f)
        assertEquals(15f, AbilityRules.timeBonusS(AbilityKind.TIME), 0f)
        assertEquals(0f, AbilityRules.timeBonusS(AbilityKind.GUARD), 0f)
        assertEquals(105f, AbilityRules.gateRules(GateRules.DEFAULT, AbilityKind.TIME).timeS, 0f)
        assertEquals(GateConfigCore.TIME_S, AbilityRules.gateRules(GateRules.DEFAULT, AbilityKind.TIME).timeS - RunConfig.TIME_BONUS_S, 0f)
        assertEquals(75f, AbilityRules.gateRules(GateRules(timeS = 60f), AbilityKind.TIME).timeS, 0f)
        assertEquals(45f, AbilityRules.breachRules(BreachRules.DEFAULT, AbilityKind.TIME).timeS, 0f)
        assertEquals(BreachConfigCore.MIN_TIME_S, AbilityRules.breachRules(BreachRules(timeS = 20f), AbilityKind.TIME).timeS, 0f)
        assertEquals(BreachConfigCore.MIN_TIME_S, AbilityRules.breachRules(BreachRules(timeS = BreachConfigCore.MIN_TIME_S), AbilityKind.TIME).timeS, 0f)
        // The other rules are the tuning's, and the other companions play the games as tuned.
        val tuned = GateRules(timeS = 60f, wrongKeyPenaltyS = 12f)
        assertEquals(12f, AbilityRules.gateRules(tuned, AbilityKind.TIME).wrongKeyPenaltyS, 0f)
        for (kind in listOf(AbilityKind.REVEAL, AbilityKind.GUARD)) {
            assertEquals(tuned, AbilityRules.gateRules(tuned, kind))
            assertEquals(BreachRules.DEFAULT, AbilityRules.breachRules(BreachRules.DEFAULT, kind))
        }
        assertEquals(BreachConfigCore.MIN_TIME_S, BreachConfigCore.TUNE_RANGES.getValue("time").start, 0f)
    }

    /** GUARD is called in CHOOSE, once a pick, once a scene, while a charge is left and the run isn't paused. */
    @Test
    fun canGuard_onlyInChoose_withACharge_onceAScene() {
        val run = RunDriver("rook", difficulty = Difficulty.EASY).toFirstChoice()
        assertTrue(AbilityRules.canGuard(run.state))
        assertTrue(AbilityRules.canUse(run.state))
        assertFalse(AbilityRules.canReveal(run.state))
        run.pause(PauseReason.USER)
        assertFalse(AbilityRules.canGuard(run.state))
        run.resume(PauseReason.USER).ability()
        assertFalse(AbilityRules.canGuard(run.state))
        assertTrue(AbilityRules.guardReady(run.state))
        run.pick("s1-b")
        assertFalse(AbilityRules.guardReady(run.state))
        run.again()
        assertEquals(1, run.state.charges)
        assertFalse(AbilityRules.canGuard(run.state)) // one catch a scene
        assertFalse(AbilityRules.canGuard(RunDriver("aldric").toFirstChoice().state))
        assertFalse(AbilityRules.canUse(RunDriver("mara").toFirstChoice().state))
    }
}
