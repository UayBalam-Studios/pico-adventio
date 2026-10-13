package com.uaybalam.adventio.core.nav

import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LobbySelectionTest {
    @Test
    fun beginEnabled_onlyWithAllFour() {
        var selection = LobbySelection()
        assertFalse(selection.beginEnabled())
        selection = selection.withDifficulty(Difficulty.NORMAL)
        assertFalse(selection.beginEnabled())
        selection = selection.withCompanion("aldric")
        assertFalse(selection.beginEnabled())
        selection = selection.withGenre("FANTASY")
        assertFalse(selection.beginEnabled())
        selection = selection.withStory("fantasy-sunlit-grove", "FANTASY")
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
