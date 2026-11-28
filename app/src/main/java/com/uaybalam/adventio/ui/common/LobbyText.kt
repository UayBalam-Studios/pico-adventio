package com.uaybalam.adventio.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.uaybalam.adventio.R
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.run.Difficulty
import kotlin.math.roundToInt

/** A story's difficulty by name (each story sets its own, 2026-10-20): the story console's scene label shows it. */
@Composable
fun difficultyName(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.easy
            Difficulty.NORMAL -> R.string.normal
            Difficulty.HARD -> R.string.hard
        },
    )

/** An ability's type: Reveal, Guard or Time (2026-11-28). */
@Composable
fun abilityKindName(kind: AbilityKind): String =
    stringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.string.ability_kind_reveal
            AbilityKind.GUARD -> R.string.ability_kind_guard
            AbilityKind.TIME -> R.string.ability_kind_time
        },
    )

/**
 * What an ability does in the chosen story: REVEAL's and GUARD's with their uses per story at its difficulty ([charges],
 * AbilityRules.charges); TIME's with the seconds it buys, saying so when the story has no timed mini-game ([timedGame],
 * Story.hasTimedGame), as the companion is picked after the story (2026-11-28).
 */
@Composable
fun abilityEffect(
    kind: AbilityKind,
    charges: Int,
    timedGame: Boolean,
): String =
    when (kind) {
        AbilityKind.REVEAL -> pluralStringResource(R.plurals.ability_effect_reveal, charges, charges)
        AbilityKind.GUARD -> pluralStringResource(R.plurals.ability_effect_guard, charges, charges)
        AbilityKind.TIME -> {
            val seconds = RunConfig.TIME_BONUS_S.roundToInt()
            pluralStringResource(if (timedGame) R.plurals.ability_effect_time else R.plurals.ability_effect_time_none, seconds, seconds)
        }
    }

/** Loaded content is validated (FR-21), so every companion's ability kind parses. */
val Companion.abilityKindOrReveal: AbilityKind get() = ability.abilityKind ?: AbilityKind.REVEAL
