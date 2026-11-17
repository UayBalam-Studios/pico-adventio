package com.uaybalam.adventio.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.uaybalam.adventio.R
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.run.Difficulty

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

/** An ability's type: Reveal, Guard or Gamble. */
@Composable
fun abilityKindName(kind: AbilityKind): String =
    stringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.string.ability_kind_reveal
            AbilityKind.GUARD -> R.string.ability_kind_guard
            AbilityKind.GAMBLE -> R.string.ability_kind_gamble
        },
    )

/** What an ability does, with its uses per story at the story's difficulty ([charges], RunConfig.charges). */
@Composable
fun abilityEffect(
    kind: AbilityKind,
    charges: Int,
): String =
    pluralStringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.plurals.ability_effect_reveal
            AbilityKind.GUARD -> R.plurals.ability_effect_guard
            AbilityKind.GAMBLE -> R.plurals.ability_effect_gamble
        },
        charges,
        charges,
    )

/** Loaded content is validated (FR-21), so every companion's ability kind parses. */
val Companion.abilityKindOrReveal: AbilityKind get() = ability.abilityKind ?: AbilityKind.REVEAL
