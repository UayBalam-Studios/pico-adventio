package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentCodecTest {
    /** The real files: the content editor changes stories and companions, never genres or the prop catalog. */
    @Test
    fun realAssetFiles_decode() {
        assertEquals(listOf("FANTASY", "SCIFI", "ACTION"), TestContent.genres.sortedBy { it.order }.map { it.id })
        assertEquals(10, TestContent.catalog.props.size)
        assertTrue(TestContent.companions.isNotEmpty())
        assertTrue(TestContent.stories.isNotEmpty())
    }

    @Test
    fun fixtureFiles_decode() {
        assertEquals(listOf("aldric", "rook", "mara"), Fixtures.companions.map { it.id })
        val story = Fixtures.sunlitGrove
        assertEquals("FANTASY", story.genre)
        assertEquals(listOf("s1", "s2", "s3"), story.scenes.map { it.id })
        assertEquals(6, story.props.size)
    }

    @Test
    fun unknownKey_isIgnored() {
        val genres = ContentCodec.genres("""{"version":1,"draft":"x","genres":[{"id":"G","name":"N","tagline":"T","style":"S","accent":"#000000","order":1,"extra":true}]}""")
        assertEquals("G", genres.single().id)
    }

    @Test
    fun abilityKind_parsesKnownKinds() {
        assertEquals(AbilityKind.REVEAL, Fixtures.companion("aldric").ability.abilityKind)
        assertEquals(AbilityKind.GUARD, Fixtures.companion("rook").ability.abilityKind)
        assertEquals(AbilityKind.GAMBLE, Fixtures.companion("mara").ability.abilityKind)
        assertTrue(AbilityKind.GAMBLE.rescues && !AbilityKind.REVEAL.rescues)
    }
}
