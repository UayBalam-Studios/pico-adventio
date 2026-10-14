package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/** A companion (§6.2, §6.3). `visual`, `equipment.visual` and `ability.videoCue` are shot-brief fields, never shown. */
@Serializable
data class Companion(
    val id: String,
    val name: String,
    val title: String,
    val backstory: String,
    val personality: Personality,
    val equipment: Equipment,
    val visual: String,
    val presentation: String,
    val ability: Ability,
)

@Serializable
data class Personality(val tag: String, val line: String)

@Serializable
data class Equipment(val name: String, val visual: String)

/** `kind` stays a string so an unknown kind is a validation error, not a decoding failure (FR-21). */
@Serializable
data class Ability(
    val kind: String,
    val name: String,
    val rescueLine: String? = null,
    val failLine: String? = null,
    val videoCue: String? = null,
) {
    val abilityKind: AbilityKind? get() = AbilityKind.parse(kind)
}

/** `Companion` is spelled out: inside a @Serializable class it would mean the generated companion object. */
@Serializable
data class CompanionsFile(val version: Int = 1, val companions: List<com.uaybalam.adventio.core.content.Companion>)
