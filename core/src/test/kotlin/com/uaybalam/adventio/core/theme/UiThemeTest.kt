package com.uaybalam.adventio.core.theme

import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.config.TheaterLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiThemeTest {
    @Test
    fun noStory_usesTheLobby() {
        assertEquals(UiTheme.LOBBY, UiTheme.forStory(null))
        assertFalse(UiTheme.isFallback(null))
    }

    @Test
    fun eachGenre_hasItsTheme() {
        assertEquals(UiTheme.FANTASY, UiTheme.forStory("FANTASY"))
        assertEquals(UiTheme.SCIFI, UiTheme.forStory("SCIFI"))
        assertEquals(UiTheme.ACTION, UiTheme.forStory("ACTION"))
        assertFalse(UiTheme.isFallback("ACTION"))
    }

    /** genres.json ids are upper case; anything else, or a new genre, keeps the lobby's look. */
    @Test
    fun unknownGenre_fallsBackToTheLobby() {
        assertEquals(UiTheme.LOBBY, UiTheme.forStory("HORROR"))
        assertEquals(UiTheme.LOBBY, UiTheme.forStory("fantasy"))
        assertEquals(UiTheme.LOBBY, UiTheme.forStory(""))
        assertTrue(UiTheme.isFallback("HORROR"))
    }

    /** The mockups' screenRadius (30, 22, 6 and 4 px) at the screen region's × 1.43, to the whole dp like UiConfig. */
    @Test
    fun screenCorners_followTheMockups() {
        assertEquals(TheaterConfigCore.VIDEO_CORNER_DP, UiTheme.LOBBY.screenCornerDp, 0f)
        assertEquals(22f * SCREEN_SCALE, UiTheme.FANTASY.screenCornerDp, CORNER_EPS)
        assertEquals(6f * SCREEN_SCALE, UiTheme.SCIFI.screenCornerDp, CORNER_EPS)
        assertEquals(4f * SCREEN_SCALE, UiTheme.ACTION.screenCornerDp, CORNER_EPS)
    }

    @Test
    fun videoPanel_takesTheThemesCorner() {
        val lobby = TheaterGeometry.videoPanel(TheaterLayout.DEFAULT, METERS_PER_DP, 1f)
        val scifi = TheaterGeometry.videoPanel(TheaterLayout.DEFAULT, METERS_PER_DP, 1f, cornerDp = UiTheme.SCIFI.screenCornerDp)
        assertEquals(0.043f, lobby.cornerRadiusM, 1e-6f)
        assertEquals(0.009f, scifi.cornerRadiusM, 1e-6f)
        assertEquals(lobby.widthM, scifi.widthM, 0f)
        assertEquals(lobby.center, scifi.center)
    }

    private companion object {
        /** 1600 dp ÷ 1120 px. */
        const val SCREEN_SCALE = 1600f / 1120f
        const val CORNER_EPS = 0.5f
        const val METERS_PER_DP = 0.001f
    }
}
