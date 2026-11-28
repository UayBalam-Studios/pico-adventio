package com.uaybalam.adventio.core.content

/**
 * The three companion abilities (D-10, FR-08; reworked by the human's decisions, 2026-11-28): REVEAL marks a losing
 * option; GUARD, called before a pick, takes the fall if it's a losing one, so the player picks again; TIME buys
 * TIME_BONUS_S in the timed mini-games (more time in the gate's countdown, a shorter hold at the breach).
 */
enum class AbilityKind {
    REVEAL,
    GUARD,
    TIME,
    ;

    /**
     * GUARD rescues (at the flip, before the danger), so it has a rescue line; REVEAL and TIME have none. The content
     * editor reads this line as its rule (tools/content_editor/kotlin_facts.py), so keep its shape.
     */
    val rescues: Boolean get() = this == GUARD

    companion object {
        fun parse(value: String): AbilityKind? = entries.firstOrNull { it.name == value }
    }
}
