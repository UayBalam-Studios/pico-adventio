package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/**
 * A companion (§6.2, §6.3). The shot-brief fields `visual`, `equipment.visual` and `ability.videoCue` went with the
 * companion clips (descoped 2026-10-19); older files that still have them load, as unknown keys are ignored.
 */
@Serializable
data class Companion(
    val id: String,
    val name: String,
    val title: String,
    val backstory: String,
    val personality: Personality,
    val equipment: Equipment,
    val presentation: String,
    val ability: Ability,
)

@Serializable
data class Personality(val tag: String, val line: String)

@Serializable
data class Equipment(val name: String)

/**
 * `kind` stays a string so an unknown kind is a validation error, not a decoding failure (FR-21). GAMBLE's `failLine`
 * went with its 50/50 rescue (2026-11-28); older files that still have one load, as unknown keys are ignored.
 */
@Serializable
data class Ability(
    val kind: String,
    val name: String,
    val rescueLine: String? = null,
) {
    val abilityKind: AbilityKind? get() = AbilityKind.parse(kind)
}

/** `Companion` is spelled out: inside a @Serializable class it would mean the generated companion object. */
@Serializable
data class CompanionsFile(val version: Int = 1, val companions: List<com.uaybalam.adventio.core.content.Companion>)
