package com.uaybalam.adventio.core.nav

import com.uaybalam.adventio.core.nav.LobbyRoute.COMPANION
import com.uaybalam.adventio.core.nav.LobbyRoute.GENRE
import com.uaybalam.adventio.core.nav.LobbyRoute.LICENSE_BLOCKED
import com.uaybalam.adventio.core.nav.LobbyRoute.RUN
import com.uaybalam.adventio.core.nav.LobbyRoute.SETTINGS
import com.uaybalam.adventio.core.nav.LobbyRoute.STORY
import com.uaybalam.adventio.core.nav.LobbyRoute.TITLE
import org.junit.Assert.assertEquals
import org.junit.Test

class LobbyNavTest {
    @Test
    fun play_pushesGenre() {
        val nav = LobbyNav().push(GENRE)
        assertEquals(GENRE, nav.current)
        assertEquals(listOf(TITLE, GENRE), nav.stack)
    }

    @Test
    fun pop_atTitle_isNoOp() {
        val nav = LobbyNav()
        assertEquals(nav, nav.pop())
    }

    @Test
    fun pop_atLicenseBlocked_isNoOp() {
        val nav = LobbyNav().resetTo(LICENSE_BLOCKED)
        assertEquals(nav, nav.pop())
    }

    /** The story comes before the companion, and there's no difficulty step (2026-10-20). */
    @Test
    fun advance_walksTheSetupSteps() {
        val nav = LobbyNav().push(GENRE).advance().advance()
        assertEquals(listOf(TITLE, GENRE, STORY, COMPANION), nav.stack)
        assertEquals(nav, nav.advance())
    }

    @Test
    fun settings_popsBackToTitle() {
        val nav = LobbyNav().push(SETTINGS).pop()
        assertEquals(listOf(TITLE), nav.stack)
    }

    @Test
    fun runActive_stackIsRun() {
        val nav = LobbyNav().push(GENRE).advance().advance().runStarted()
        assertEquals(listOf(RUN), nav.stack)
        assertEquals(nav, nav.pop())
    }

    @Test
    fun runEnded_changeCompanion_stackEndsAtCompanion() {
        val nav = LobbyNav().runStarted().runEnded(COMPANION)
        assertEquals(listOf(TITLE, GENRE, STORY, COMPANION), nav.stack)
    }

    @Test
    fun runEnded_changeStory_stackEndsAtStory() {
        assertEquals(listOf(TITLE, GENRE, STORY), LobbyNav().runStarted().runEnded(STORY).stack)
    }

    @Test
    fun runEnded_lobby_stackIsTitle() {
        assertEquals(listOf(TITLE), LobbyNav().runStarted().runEnded(TITLE).stack)
    }
}
