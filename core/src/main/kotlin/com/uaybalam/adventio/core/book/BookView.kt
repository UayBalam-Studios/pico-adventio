package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.nav.LobbyRoute

/**
 * What the storybook shows (2026-11-16). COVER is the closed book; the spreads are open; AWAY is the book lying down
 * below the window while a story runs. [order] runs the setup forward (a higher order turns the page forward).
 */
enum class BookView(val order: Int) {
    COVER(-1),
    SETTINGS(0),
    GENRE(1),
    STORY(2),
    COMPANION(3),
    BLANK(4),
    AWAY(5),
    ;

    val isSpread: Boolean get() = this != COVER && this != AWAY

    companion object {
        /** The book for a lobby route: the setup steps are spreads, Settings its own spread, a run the book away. */
        fun forRoute(route: LobbyRoute): BookView =
            when (route) {
                LobbyRoute.TITLE, LobbyRoute.LICENSE_BLOCKED -> COVER
                LobbyRoute.GENRE -> GENRE
                LobbyRoute.STORY -> STORY
                LobbyRoute.COMPANION -> COMPANION
                LobbyRoute.SETTINGS -> SETTINGS
                LobbyRoute.RUN -> AWAY
            }

        fun parse(value: String): BookView? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

/** A page of the book: the left pages explain, the right pages hold the choices or the settings. */
enum class BookPage {
    GUIDE_GENRE,
    GUIDE_STORY,
    GUIDE_COMPANION,
    GENRES,
    STORIES,
    COMPANIONS,
    SETTINGS_LEFT,
    SETTINGS_RIGHT,
    BLANK,
}

/** The two pages a view shows open, or null for the closed book and the book away. */
data class BookSpread(val left: BookPage, val right: BookPage) {
    companion object {
        fun of(view: BookView): BookSpread? =
            when (view) {
                BookView.GENRE -> BookSpread(BookPage.GUIDE_GENRE, BookPage.GENRES)
                BookView.STORY -> BookSpread(BookPage.GUIDE_STORY, BookPage.STORIES)
                BookView.COMPANION -> BookSpread(BookPage.GUIDE_COMPANION, BookPage.COMPANIONS)
                BookView.SETTINGS -> BookSpread(BookPage.SETTINGS_LEFT, BookPage.SETTINGS_RIGHT)
                BookView.BLANK -> BookSpread(BookPage.BLANK, BookPage.BLANK)
                BookView.COVER, BookView.AWAY -> null
            }
    }
}
