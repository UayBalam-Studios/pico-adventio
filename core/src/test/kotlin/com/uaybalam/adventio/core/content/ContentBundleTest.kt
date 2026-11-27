package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Hidden genres and stories (the human's request, 2026-11-27): the app runs on [ContentBundle.shown]. */
class ContentBundleTest {
    private val grove = Fixtures.sunlitGrove
    private val scifi = grove.copy(id = "scifi-test", genre = "SCIFI")
    private val action = grove.copy(id = "action-test", genre = "ACTION")
    private val bundle = ContentBundle(Fixtures.genres, Fixtures.companions, listOf(grove, scifi, action), Fixtures.catalog)

    @Test
    fun nothingHidden_showsEverything() {
        val shown = bundle.shown()
        assertEquals(bundle, shown)
    }

    @Test
    fun aHiddenStory_isLeftOut_andItsGenreStays() {
        val shown = bundle.copy(stories = listOf(grove, scifi.copy(hidden = true), action)).shown()
        assertEquals(listOf("fantasy-sunlit-grove", "action-test"), shown.stories.map { it.id })
        assertEquals(listOf("FANTASY", "SCIFI", "ACTION"), shown.genres.map { it.id })
        assertNull(shown.story("scifi-test"))
        assertEquals(emptyList<Story>(), shown.storiesFor("SCIFI"))
    }

    @Test
    fun aHiddenGenre_isLeftOut_withAllItsStories() {
        val genres = Fixtures.genres.map { if (it.id == "ACTION") it.copy(hidden = true) else it }
        val shown = bundle.copy(genres = genres).shown()
        assertEquals(listOf("FANTASY", "SCIFI"), shown.genres.map { it.id })
        assertEquals(listOf("fantasy-sunlit-grove", "scifi-test"), shown.stories.map { it.id })
        assertNull(shown.genre("ACTION"))
        assertNull(shown.story("action-test"))
    }

    @Test
    fun theRestOfTheBundle_staysAsItIs() {
        val shown = bundle.copy(stories = listOf(grove.copy(hidden = true))).shown()
        assertSame(bundle.companions, shown.companions)
        assertSame(bundle.catalog, shown.catalog)
        assertSame(bundle.lobby, shown.lobby)
    }
}
