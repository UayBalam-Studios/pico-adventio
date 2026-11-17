package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.core.nav.LobbyRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPlanTest {
    private fun plan(
        from: BookView,
        to: BookView,
        reduce: Boolean = false,
    ) = BookPlan.motions(from, to, reduce)

    @Test
    fun routes_mapToViews() {
        assertEquals(BookView.COVER, BookView.forRoute(LobbyRoute.TITLE))
        assertEquals(BookView.GENRE, BookView.forRoute(LobbyRoute.GENRE))
        assertEquals(BookView.STORY, BookView.forRoute(LobbyRoute.STORY))
        assertEquals(BookView.COMPANION, BookView.forRoute(LobbyRoute.COMPANION))
        assertEquals(BookView.SETTINGS, BookView.forRoute(LobbyRoute.SETTINGS))
        assertEquals(BookView.AWAY, BookView.forRoute(LobbyRoute.RUN))
    }

    @Test
    fun play_opensTheCover_andBackOnGenre_closesIt() {
        assertEquals(listOf(BookMotion.Open(BookView.GENRE)), plan(BookView.COVER, BookView.GENRE))
        assertEquals(listOf(BookMotion.Close(BookView.GENRE)), plan(BookView.GENRE, BookView.COVER))
        assertEquals(listOf(BookMotion.Open(BookView.SETTINGS)), plan(BookView.COVER, BookView.SETTINGS))
        assertEquals(listOf(BookMotion.Close(BookView.SETTINGS)), plan(BookView.SETTINGS, BookView.COVER))
    }

    @Test
    fun continueAndBack_turnPages_forwardAndBack() {
        val forward = plan(BookView.GENRE, BookView.STORY).single() as BookMotion.Turn
        assertTrue(forward.forward)
        val back = plan(BookView.COMPANION, BookView.STORY).single() as BookMotion.Turn
        assertTrue(!back.forward)
        assertEquals("turn_forward", forward.name)
        assertEquals("turn_back", back.name)
    }

    @Test
    fun reduceMotion_crossfadesInsteadOfTurning() {
        assertEquals(listOf(BookMotion.Crossfade(BookView.GENRE, BookView.STORY)), plan(BookView.GENRE, BookView.STORY, reduce = true))
        // Opening and closing still move, only shorter.
        assertEquals(listOf(BookMotion.Open(BookView.GENRE)), plan(BookView.COVER, BookView.GENRE, reduce = true))
    }

    @Test
    fun beginStory_turnsToBlank_laysDown_andSlidesAway() {
        assertEquals(
            listOf(BookMotion.Turn(BookView.COMPANION, BookView.BLANK), BookMotion.LayDown, BookMotion.SlideAway),
            plan(BookView.COMPANION, BookView.AWAY),
        )
        // Resume from the cover opens straight onto the blank spread.
        assertEquals(listOf(BookMotion.Open(BookView.BLANK), BookMotion.LayDown, BookMotion.SlideAway), plan(BookView.COVER, BookView.AWAY))
    }

    @Test
    fun endOfStory_slidesBack_standsUp_andClosesOrOpensWhereAsked() {
        assertEquals(listOf(BookMotion.SlideBack, BookMotion.StandUp, BookMotion.Close(BookView.BLANK)), plan(BookView.AWAY, BookView.COVER))
        assertEquals(
            listOf(BookMotion.SlideBack, BookMotion.StandUp, BookMotion.Turn(BookView.BLANK, BookView.STORY)),
            plan(BookView.AWAY, BookView.STORY),
        )
        assertEquals(
            listOf(BookMotion.SlideBack, BookMotion.StandUp, BookMotion.Crossfade(BookView.BLANK, BookView.COMPANION)),
            plan(BookView.AWAY, BookView.COMPANION, reduce = true),
        )
    }

    @Test
    fun everyPlan_endsWhereItWasAsked() {
        for (from in BookView.entries) for (to in BookView.entries) for (reduce in listOf(false, true)) {
            val motions = plan(from, to, reduce)
            assertEquals("$from → $to", to, BookPlan.endsAt(from, motions))
        }
    }

    @Test
    fun sameView_doesNothing() {
        for (view in BookView.entries) assertEquals(emptyList<BookMotion>(), plan(view, view))
    }

    @Test
    fun durations_areThePrototypes_andShorterUnderReduceMotion() {
        assertEquals(BookConfigCore.OPEN_MS, BookPlan.durationMs(BookMotion.Open(BookView.GENRE), false))
        assertEquals(BookConfigCore.TURN_MS, BookPlan.durationMs(BookMotion.Turn(BookView.GENRE, BookView.STORY), false))
        assertEquals(BookConfigCore.CROSSFADE_MS, BookPlan.durationMs(BookMotion.Crossfade(BookView.GENRE, BookView.STORY), true))
        val reduced = BookPlan.durationMs(BookMotion.LayDown, true)
        assertTrue(reduced < BookConfigCore.LAY_DOWN_MS)
        assertEquals((BookConfigCore.LAY_DOWN_MS * BookConfigCore.REDUCED_FACTOR).toLong(), reduced)
    }

    @Test
    fun screenFades_matchTheSlide_andShortenUnderReduceMotion() {
        assertEquals(BookConfigCore.SCREEN_IN_MS, BookPlan.screenFadeMs(fadeIn = true, reduceMotion = false))
        assertEquals(BookConfigCore.SCREEN_OUT_MS, BookPlan.screenFadeMs(fadeIn = false, reduceMotion = false))
        assertEquals((BookConfigCore.SCREEN_IN_MS * BookConfigCore.REDUCED_FACTOR).toLong(), BookPlan.screenFadeMs(fadeIn = true, reduceMotion = true))
        // The screen fades in while the book slides away, so neither waits for the other.
        assertEquals(BookConfigCore.SLIDE_MS, BookConfigCore.SCREEN_IN_MS)
    }

    @Test
    fun spreads_putGuidesLeft_andChoicesRight() {
        assertEquals(BookSpread(BookPage.GUIDE_GENRE, BookPage.GENRES), BookSpread.of(BookView.GENRE))
        assertEquals(BookSpread(BookPage.SETTINGS_LEFT, BookPage.SETTINGS_RIGHT), BookSpread.of(BookView.SETTINGS))
        assertEquals(null, BookSpread.of(BookView.COVER))
        assertEquals(null, BookSpread.of(BookView.AWAY))
    }
}
