package com.uaybalam.adventio.core.nav

import com.uaybalam.adventio.core.nav.LobbyRoute.COMPANION
import com.uaybalam.adventio.core.nav.LobbyRoute.DIFFICULTY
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
    fun play_pushesDifficulty() {
        val nav = LobbyNav().push(DIFFICULTY)
        assertEquals(DIFFICULTY, nav.current)
        assertEquals(listOf(TITLE, DIFFICULTY), nav.stack)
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

    @Test
    fun advance_walksTheSetupSteps() {
        val nav = LobbyNav().push(DIFFICULTY).advance().advance().advance()
        assertEquals(listOf(TITLE, DIFFICULTY, COMPANION, GENRE, STORY), nav.stack)
        assertEquals(nav, nav.advance())
    }

    @Test
    fun settings_popsBackToTitle() {
        val nav = LobbyNav().push(SETTINGS).pop()
        assertEquals(listOf(TITLE), nav.stack)
    }

    @Test
    fun runActive_stackIsRun() {
        val nav = LobbyNav().push(DIFFICULTY).advance().advance().advance().runStarted()
        assertEquals(listOf(RUN), nav.stack)
        assertEquals(nav, nav.pop())
    }

    @Test
    fun runEnded_changeCompanion_stackEndsAtCompanion() {
        val nav = LobbyNav().runStarted().runEnded(COMPANION)
        assertEquals(listOf(TITLE, DIFFICULTY, COMPANION), nav.stack)
    }

    @Test
    fun runEnded_lobby_stackIsTitle() {
        assertEquals(listOf(TITLE), LobbyNav().runStarted().runEnded(TITLE).stack)
    }
}
