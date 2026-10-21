package com.uaybalam.adventio.core.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LobbySelectionTest {
    /** Genre, story, then companion; the story brings its own difficulty (2026-10-20). */
    @Test
    fun beginEnabled_onlyWithAllThree() {
        var selection = LobbySelection()
        assertFalse(selection.beginEnabled())
        selection = selection.withGenre("FANTASY")
        assertFalse(selection.beginEnabled())
        selection = selection.withStory("fantasy-sunlit-grove", "FANTASY")
        assertFalse(selection.beginEnabled())
        selection = selection.withCompanion("aldric")
        assertTrue(selection.beginEnabled())
        assertFalse(selection.beginEnabled(storyValid = false))
    }

    @Test
    fun changingGenre_clearsStory() {
        val selection = LobbySelection().withStory("fantasy-sunlit-grove", "FANTASY")
        assertEquals(selection, selection.withGenre("FANTASY"))
        val changed = selection.withGenre("SCIFI")
        assertEquals("SCIFI", changed.genreId)
        assertNull(changed.storyId)
    }
}
