package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.minigame.breach.BreachRules
import com.uaybalam.adventio.core.minigame.gate.GateRules
import com.uaybalam.adventio.core.minigame.stopword.StopWordRules
import kotlin.math.max

/**
 * Abilities and hints (FR-03, FR-08; reworked by the human's decisions, 2026-11-28), pure. REVEAL marks a losing card;
 * GUARD, called before a pick, takes the fall if it's a losing one (the run deals the scene's cards again); TIME buys
 * time in the timed mini-games. Nothing rescues after a DANGER.
 */
object AbilityRules {
    /** A companion's uses per story: REVEAL's and GUARD's by difficulty (RunConfig.charges); TIME has none, it's always on. */
    fun charges(
        kind: AbilityKind,
        difficulty: Difficulty,
    ): Int = if (kind == AbilityKind.TIME) 0 else RunConfig.charges(difficulty)

    fun hintsShown(difficulty: Difficulty): Boolean = RunConfig.hintsShown(difficulty)

    /** REVEAL works in CHOOSE(k) while a charge is left and scene k isn't revealed yet. */
    fun canReveal(state: RunState): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        return state.script.abilityKind == AbilityKind.REVEAL && state.charges > 0 && phase.scene !in state.revealed && !state.paused
    }

    /**
     * GUARD is called in CHOOSE(k), before the pick: while a charge is left, it isn't called already, it hasn't caught a
     * card in scene k yet (one catch a scene, as REVEAL marks once a scene), and the run isn't paused.
     */
    fun canGuard(state: RunState): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        return state.script.abilityKind == AbilityKind.GUARD && state.charges > 0 && state.guardedScene == null &&
            phase.scene !in state.caught && !state.paused
    }

    /** Whether the console's ability button does something now: REVEAL's or GUARD's, by their rules. */
    fun canUse(state: RunState): Boolean = canReveal(state) || canGuard(state)

    /** GUARD is called for the current scene's next pick (the console shows it ready until the pick's flip ends). */
    fun guardReady(state: RunState): Boolean = state.guardedScene != null && state.guardedScene == state.phase.scene

    /** The seconds a TIME companion buys in the timed mini-games (RunConfig.TIME_BONUS_S); none for the others. */
    fun timeBonusS(kind: AbilityKind): Float = if (kind == AbilityKind.TIME) RunConfig.TIME_BONUS_S else 0f

    /** The gate's rules for a game played with [kind]: TIME adds its seconds to the countdown. */
    fun gateRules(
        rules: GateRules,
        kind: AbilityKind,
    ): GateRules = if (kind == AbilityKind.TIME) rules.copy(timeS = rules.timeS + timeBonusS(kind)) else rules

    /**
     * The breach's rules for a game played with [kind]: TIME takes its seconds off the hold (the reinforcements come
     * sooner), never below BreachConfigCore.MIN_TIME_S. The blows keep their schedule from the start, so the round just
     * ends before its fastest stretch.
     */
    fun breachRules(
        rules: BreachRules,
        kind: AbilityKind,
    ): BreachRules = if (kind == AbilityKind.TIME) rules.copy(timeS = max(BreachConfigCore.MIN_TIME_S, rules.timeS - timeBonusS(kind))) else rules

    /** The console game's rules for a game played with [kind]: TIME adds its seconds to Nine's patience, where there's a clock (Hard). */
    fun stopWordRules(
        rules: StopWordRules,
        kind: AbilityKind,
    ): StopWordRules = if (kind == AbilityKind.TIME && rules.timed) rules.copy(timeS = rules.timeS + timeBonusS(kind)) else rules
}
