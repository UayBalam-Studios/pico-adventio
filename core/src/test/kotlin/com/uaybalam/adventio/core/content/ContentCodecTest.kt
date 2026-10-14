package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentCodecTest {
    @Test
    fun realAssetFiles_decode() {
        assertEquals(listOf("FANTASY", "SCIFI", "ACTION"), TestContent.genres.sortedBy { it.order }.map { it.id })
        assertEquals(listOf("aldric", "rook", "mara"), TestContent.companions.map { it.id })
        assertEquals(10, TestContent.catalog.props.size)
        val story = TestContent.sunlitGrove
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
        assertEquals(AbilityKind.REVEAL, TestContent.companion("aldric").ability.abilityKind)
        assertEquals(AbilityKind.GUARD, TestContent.companion("rook").ability.abilityKind)
        assertEquals(AbilityKind.GAMBLE, TestContent.companion("mara").ability.abilityKind)
        assertTrue(AbilityKind.GAMBLE.rescues && !AbilityKind.REVEAL.rescues)
    }
}
