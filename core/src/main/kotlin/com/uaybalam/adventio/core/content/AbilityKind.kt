package com.uaybalam.adventio.core.content

/** The three companion abilities (D-10, FR-08). */
enum class AbilityKind {
    REVEAL,
    GUARD,
    GAMBLE,
    ;

    /** GUARD and GAMBLE can rescue, so they have a rescue line and a rescue clip. */
    val rescues: Boolean get() = this != REVEAL

    companion object {
        fun parse(value: String): AbilityKind? = entries.firstOrNull { it.name == value }
    }
}
