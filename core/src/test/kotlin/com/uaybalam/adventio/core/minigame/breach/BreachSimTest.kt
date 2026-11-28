package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.AbilityRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hold the Gate's balance, as the prototype's was checked (2026-11-27): a player who does nothing loses at about 33 s,
 * and players from quick to slow hold out. The simulated player hammers the part draining the gate most until it's
 * mended, then takes [react] seconds to notice and reach the next one.
 */
class BreachSimTest {
    @Test
    fun anIdlePlayer_losesAtAboutThirtyThreeSeconds() {
        val ends = SEEDS.map { play(it, react = null) }
        assertTrue(ends.all { it.result == MinigameResult.LOSE })
        val times = ends.map { it.endedAtS!! }
        val mean = times.average()
        assertTrue("mean $mean", mean in 31.0..37.0)
        assertTrue("from ${times.min()} to ${times.max()}", times.all { it in 26f..42f })
    }

    /** Mara's shorter hold (45 s, 2026-11-28) still beats an idle player: the blows break the gate before the reinforcements come. */
    @Test
    fun anIdlePlayer_stillLoses_withMarasShorterHold() {
        val rules = AbilityRules.breachRules(BreachRules.DEFAULT, AbilityKind.TIME)
        assertEquals(45f, rules.timeS, 0f)
        val ends = SEEDS.map { play(it, react = null, rules = rules) }
        assertTrue(ends.all { it.result == MinigameResult.LOSE })
    }

    @Test
    fun quickAndSteadyPlayers_holdTheGate() {
        for (react in listOf(0.3f, 0.8f)) {
            val ends = SEEDS.map { play(it, react) }
            assertEquals("react $react s", SEEDS.size, ends.count { it.result == MinigameResult.WIN })
        }
    }

    @Test
    fun aSlowPlayer_stillUsuallyHoldsTheGate() {
        val ends = SEEDS.map { play(it, react = 1.5f) }
        val won = ends.count { it.result == MinigameResult.WIN }
        assertTrue("won $won of ${SEEDS.size}", won >= SEEDS.size * 9 / 10)
    }

    /** One round with the simulated player ([react] null: no player at all), to its end. */
    private fun play(
        seed: Long,
        react: Float?,
        rules: BreachRules = BreachRules.DEFAULT,
    ): BreachState {
        var state = BreachGame.start(seed, rules)
        var target: BreachTarget? = null
        var noticedAt: Float? = null
        while (state.result == null) {
            val inputs = mutableListOf<BreachInput>()
            if (react != null) {
                val now = state.timeS
                val held = target
                if (held != null && state.part(held).level == 0) {
                    inputs += BreachInput.Press(held, false)
                    target = null
                    noticedAt = now
                }
                if (target == null) {
                    val worst = state.damaged.maxByOrNull { drainOf(state, it) * 10f + state.severity(it) }
                    if (worst == null) {
                        noticedAt = null
                    } else {
                        val since = noticedAt ?: now.also { noticedAt = it }
                        if (now - since >= react) {
                            inputs += BreachInput.Press(worst, true)
                            target = worst
                        }
                    }
                }
            }
            state = BreachGame.step(state, inputs, FRAME_S).state
        }
        return state
    }

    private fun drainOf(
        state: BreachState,
        target: BreachTarget,
    ): Float {
        val alone = state.copy(parts = state.parts.mapIndexed { i, p -> if (i == target.ordinal) p else BreachPart() })
        return BreachGame.drain(alone)
    }

    private companion object {
        val SEEDS = (1L..60L).toList()
        const val FRAME_S = 1f / 60f
    }
}
