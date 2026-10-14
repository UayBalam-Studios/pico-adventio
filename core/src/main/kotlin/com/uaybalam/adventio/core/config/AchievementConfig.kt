package com.uaybalam.adventio.core.config

/**
 * Fixed achievement lists (FR-14): config, not derived from the loaded content, so a build with fewer stories
 * installed can't unlock EVERY_PATH early.
 */
object AchievementConfig {
    val FULL_PARTY: List<String> = listOf("aldric", "rook", "mara")

    /** The six launch stories (§6.4). */
    val EVERY_PATH: List<String> =
        listOf(
            "fantasy-sunlit-grove",
            "fantasy-glass-wyrm",
            "scifi-red-dust",
            "scifi-arcology-nine",
            "action-night-express",
            "action-avalanche-run",
        )
}
