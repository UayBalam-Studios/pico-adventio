package com.uaybalam.adventio.core.content

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentCodecTest {
    /** The real files: the content editor changes stories, companions, the prop catalog and only genres' `hidden`. */
    @Test
    fun realAssetFiles_decode() {
        assertEquals(listOf("FANTASY", "SCIFI", "ACTION"), TestContent.genres.sortedBy { it.order }.map { it.id })
        assertTrue(TestContent.catalog.props.isNotEmpty())
        assertTrue(TestContent.companions.isNotEmpty())
        assertTrue(TestContent.stories.isNotEmpty())
        assertEquals(1, TestContent.lobby.version)
    }

    @Test
    fun fixtureFiles_decode() {
        assertEquals(listOf("aldric", "rook", "mara"), Fixtures.companions.map { it.id })
        val story = Fixtures.sunlitGrove
        assertEquals("FANTASY", story.genre)
        assertEquals(listOf("s1", "s2", "s3"), story.scenes.map { it.id })
        assertEquals(6, story.props.size)
        assertEquals(listOf("LEFT_FLANK", "RIGHT_FLANK"), Fixtures.lobby.props.map { it.slot })
    }

    /** `hidden` (2026-11-27) decodes on a genre and a story; files without it are shown. */
    @Test
    fun hidden_decodes_andDefaultsToShown() {
        val genres =
            ContentCodec.genres(
                """{"version":1,"genres":[{"id":"ACTION","name":"Action","tagline":"t","style":"s","accent":"#FF9858","order":3,"hidden":true}]}""",
            )
        assertTrue(genres.single().hidden)
        assertTrue(Fixtures.genres.none { it.hidden })
        val text = Json.encodeToString(Story.serializer(), Fixtures.sunlitGrove.copy(hidden = true))
        assertTrue(""""hidden":true""" in text)
        assertTrue(ContentCodec.story(text).hidden)
        assertEquals(false, Fixtures.sunlitGrove.hidden)
    }

    @Test
    fun lobbyWithoutProps_decodesEmpty() {
        assertEquals(emptyList<PropRef>(), ContentCodec.lobby("""{"version":1}""").props)
    }

    @Test
    fun fixtureCatalog_hasTheTenPlaceholderProps() {
        assertEquals(10, Fixtures.catalog.props.size)
        assertTrue(Fixtures.catalog.props.all { it.ph == "PH_${it.id}.glb" })
    }

    /** A prop added in the content editor has its final model only (§6.6). */
    @Test
    fun catalogEntry_withoutPlaceholder_decodes() {
        val catalog = ContentCodec.catalog("""{"version":1,"props":[{"id":"stone_arch","heightDp":640,"halfWidthFrac":0.55,"file":"stone_arch.glb"}]}""")
        assertNull(catalog.props.single().ph)
        assertEquals("stone_arch.glb", catalog.props.single().file)
    }

    /** A swinging part (2026-10-22) decodes; a prop without one has none. */
    @Test
    fun catalogSwing_decodes() {
        val catalog =
            ContentCodec.catalog(
                """{"version":1,"props":[{"id":"bell_tower","heightDp":720,"halfWidthFrac":0.26,"file":"bell_tower.glb","swing":{"part":"tripo_part_3","degrees":15,"periodS":3}}]}""",
            )
        assertEquals(PropSwing("tripo_part_3", 15f, 3f), catalog.props.single().swing)
        assertTrue(Fixtures.catalog.props.all { it.swing == null })
    }

    /** A prop's particle effect (2026-10-26) decodes; a prop without one has none. */
    @Test
    fun catalogEffect_decodes() {
        val catalog =
            ContentCodec.catalog(
                """{"version":1,"props":[{"id":"enchanted_pine_tree","heightDp":760,"halfWidthFrac":0.37,"file":"pine_tree.glb","effect":"fireflies"}]}""",
            )
        assertEquals("fireflies", catalog.props.single().effect)
        assertTrue(Fixtures.catalog.props.all { it.effect == null })
    }

    /** A prop's display (2026-11-09) decodes; a prop without one has none. */
    @Test
    fun catalogDisplay_decodes() {
        val catalog =
            ContentCodec.catalog(
                """{"version":1,"props":[{"id":"a9_tower","heightDp":1800,"halfWidthFrac":0.3,"file":"a9_tower.glb","display":"a9_display"}]}""",
            )
        assertEquals("a9_display", catalog.props.single().display)
        assertTrue(Fixtures.catalog.props.all { it.display == null })
    }

    /** The moments when a story's swinging props move (2026-10-22); a story without any has none. */
    @Test
    fun storySwingDuring_decodes() {
        val story =
            ContentCodec.story(
                """{"id":"x","genre":"FANTASY","title":"T","logline":"L","setting":{"intro":"i","anchor":"a","video":"v","audio":"a"},""" +
                    """"swingDuring":["intro","s2"],"scenes":[],"epilogue":{"text":"e","video":"v"}}""",
            )
        assertEquals(listOf("intro", "s2"), story.swingDuring)
        assertEquals(emptyList<String>(), Fixtures.sunlitGrove.swingDuring)
    }

    /** A story's score (2026-10-28), after `swingDuring`; a story without one has none. */
    @Test
    fun storyMusic_decodes() {
        val story =
            ContentCodec.story(
                """{"id":"x","genre":"FANTASY","title":"T","logline":"L","setting":{"intro":"i","anchor":"a","video":"v","audio":"a"},""" +
                    """"swingDuring":["intro"],"music":"stone_against_sky","openingMusic":"the_gates_of_highcrest","scenes":[],"epilogue":{"text":"e","video":"v"}}""",
            )
        assertEquals("stone_against_sky", story.music)
        assertEquals("the_gates_of_highcrest", story.openingMusic)
        assertNull(Fixtures.sunlitGrove.music)
        assertNull(Fixtures.sunlitGrove.openingMusic)
    }

    /** A prop's room spot (branch room-stage-props, 2026-10-26); a prop without one has none, and the yaw defaults to 0. */
    @Test
    fun propRoomSpot_decodes() {
        val story =
            ContentCodec.story(
                """{"id":"x","genre":"FANTASY","title":"T","logline":"L","setting":{"intro":"i","anchor":"a","video":"v","audio":"a"},""" +
                    """"props":[{"asset":"pine_tree","slot":"LEFT_FLANK","yawDeg":5,"room":{"x":-1.2,"z":0.3,"yawDeg":15}},""" +
                    """{"asset":"rock_cluster","slot":"RIGHT_FRONT","room":{"x":1,"z":-2}},{"asset":"pine_tree","slot":"RIGHT_FLANK"}],""" +
                    """"scenes":[],"epilogue":{"text":"e","video":"v"}}""",
            )
        assertEquals(listOf(RoomSpot(-1.2f, 0.3f, 15f), RoomSpot(1f, -2f, 0f), null), story.props.map { it.room })
        assertTrue(Fixtures.sunlitGrove.props.all { it.room == null })
    }

    /** A room-only prop (2026-10-28) has no slot and no window yaw. */
    @Test
    fun roomOnlyProp_decodesWithoutASlot() {
        val story =
            ContentCodec.story(
                """{"id":"x","genre":"FANTASY","title":"T","logline":"L","setting":{"intro":"i","anchor":"a","video":"v","audio":"a"},""" +
                    """"props":[{"asset":"pine_tree","room":{"x":-2.6,"z":-2.2,"yawDeg":20}},{"asset":"rock_cluster","slot":null,"room":{"x":1,"z":-2}}],""" +
                    """"scenes":[],"epilogue":{"text":"e","video":"v"}}""",
            )
        assertEquals(listOf(null, null), story.props.map { it.slot })
        assertEquals(listOf(null, null), story.props.map { it.theaterSlot })
        assertEquals(listOf(0f, 0f), story.props.map { it.yawDeg })
        assertEquals(RoomSpot(-2.6f, -2.2f, 20f), story.props[0].room)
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
        assertEquals(AbilityKind.TIME, Fixtures.companion("mara").ability.abilityKind)
        // Only GUARD rescues (2026-11-28); GAMBLE is gone.
        assertEquals(listOf(AbilityKind.GUARD), AbilityKind.entries.filter { it.rescues })
        assertNull(AbilityKind.parse("GAMBLE"))
    }

    /** GAMBLE's `failLine` went with its rescue (2026-11-28): a file that still has one loads, as unknown keys are ignored. */
    @Test
    fun anOldFailLine_stillLoads() {
        val text =
            """{"version":1,"companions":[{"id":"mara","name":"Mara","title":"t","backstory":"b","personality":{"tag":"g","line":"l"},""" +
                """"equipment":{"name":"e"},"presentation":"p","ability":{"kind":"TIME","name":"Lucky Vector","failLine":"The needle spins."}}]}"""
        val ability = ContentCodec.companions(text).single().ability
        assertEquals(AbilityKind.TIME, ability.abilityKind)
        assertNull(ability.rescueLine)
    }
}
