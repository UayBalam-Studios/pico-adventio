package com.uaybalam.adventio.core.theme

import com.uaybalam.adventio.core.config.TheaterConfigCore

/**
 * The UI theme (docs/ui/mockups Theater.dc.html, 2026-10-23). The setup screens always use the lobby's; from Begin
 * story to the results, the story's console and screen overlays use its genre's. A genre without a theme of its own
 * keeps the lobby's. [screenCornerDp] is the screen's corner in that theme, for the video panel and the overlays.
 */
enum class UiTheme(val genreId: String?, val screenCornerDp: Float) {
    LOBBY(null, TheaterConfigCore.VIDEO_CORNER_DP),
    FANTASY("FANTASY", TheaterConfigCore.FANTASY_SCREEN_CORNER_DP),
    SCIFI("SCIFI", TheaterConfigCore.SCIFI_SCREEN_CORNER_DP),
    ACTION("ACTION", TheaterConfigCore.ACTION_SCREEN_CORNER_DP),
    ;

    companion object {
        /** The theme for a story of [genreId]: no story (null) or a genre without a theme gives [LOBBY]. */
        fun forStory(genreId: String?): UiTheme = entries.firstOrNull { it.genreId != null && it.genreId == genreId } ?: LOBBY

        /** True when a story's genre has no theme, so the story falls back to the lobby's. */
        fun isFallback(genreId: String?): Boolean = genreId != null && forStory(genreId) == LOBBY
    }
}
