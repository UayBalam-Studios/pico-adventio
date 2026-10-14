package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-03 and FR-08. */
class AbilityRulesTest {
    @Test
    fun chargesPerDifficulty() {
        assertEquals(2, AbilityRules.charges(Difficulty.EASY))
        assertEquals(1, AbilityRules.charges(Difficulty.NORMAL))
        assertEquals(1, AbilityRules.charges(Difficulty.HARD))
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

    @Test
    fun gambleWinChance_isHalf() {
        assertEquals(0.5, AbilityRules.GAMBLE_WIN_CHANCE, 0.0)
    }
}
