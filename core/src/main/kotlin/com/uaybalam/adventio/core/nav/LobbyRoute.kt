package com.uaybalam.adventio.core.nav

/**
 * Routes of the theater window (FR-01). With the one-window design, [RUN] replaces the PRD's
 * NOW_PLAYING: the same window shows the story while a run is active.
 */
enum class LobbyRoute {
    TITLE,
    DIFFICULTY,
    COMPANION,
    GENRE,
    STORY,
    SETTINGS,
    RUN,
    LICENSE_BLOCKED,
    ;

    companion object {
        fun parse(value: String): LobbyRoute? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}
