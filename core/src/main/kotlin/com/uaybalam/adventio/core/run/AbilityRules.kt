package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind

/** Abilities and hints (FR-03, FR-08), pure. */
object AbilityRules {
    const val GAMBLE_WIN_CHANCE = RunConfig.GAMBLE_WIN_CHANCE

    fun charges(difficulty: Difficulty): Int = RunConfig.charges(difficulty)

    fun hintsShown(difficulty: Difficulty): Boolean = RunConfig.hintsShown(difficulty)

    /** REVEAL works in CHOOSE(k) while a charge is left and scene k isn't revealed yet. */
    fun canReveal(state: RunState): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        return state.script.abilityKind == AbilityKind.REVEAL && state.charges > 0 && phase.scene !in state.revealed && !state.paused
    }

    /** Whether a losing pick can trigger a rescue roll or save: GUARD or GAMBLE with a charge left. */
    fun canRescue(state: RunState): Boolean = state.script.abilityKind.rescues && state.charges > 0
}
