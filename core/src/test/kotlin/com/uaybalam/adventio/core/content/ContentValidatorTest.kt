package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.ContentLimits
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-21 over the real files, plus one broken copy of the fixture story or companions per rule (the PRD's fixtures). */
class ContentValidatorTest {
    private val story = Fixtures.sunlitGrove
    private val genreIds = Fixtures.genres.map { it.id }.toSet()
    private val catalog = Fixtures.catalog

    private fun storyErrors(broken: Story): List<ValidationError> = ContentValidator.story(broken, genreIds, catalog)

    private fun assertRejected(errors: List<ValidationError>, fragment: String) {
        assertTrue("expected an error containing \"$fragment\", got $errors", errors.any { fragment in it.toString() })
    }

    private fun withScene(index: Int, transform: (Scene) -> Scene): Story =
        story.copy(scenes = story.scenes.mapIndexed { i, scene -> if (i == index) transform(scene) else scene })

    /** Whatever the content editor wrote must still pass the app's own rules. */
    @Test
    fun realFiles_pass() {
        val realGenreIds = TestContent.genres.map { it.id }.toSet()
        assertEquals(emptyList<ValidationError>(), ContentValidator.genres(TestContent.genres))
        assertEquals(emptyList<ValidationError>(), ContentValidator.companions(TestContent.companions))
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(TestContent.catalog))
        TestContent.stories.forEach { assertEquals(it.id, emptyList<ValidationError>(), ContentValidator.story(it, realGenreIds, TestContent.catalog)) }
        assertEquals(emptyList<String>(), ContentValidator.duplicateStoryIds(TestContent.stories))
        assertEquals(emptyList<ValidationError>(), ContentValidator.lobby(TestContent.lobby, TestContent.catalog))
    }

    /** Flexible options and the story's own difficulty (2026-10-20). */
    @Test
    fun theFlexibleFixture_passes() {
        assertEquals(emptyList<ValidationError>(), storyErrors(Fixtures.flexible))
        assertEquals(Difficulty.HARD, Fixtures.flexible.level)
    }

    @Test
    fun twoOptions_pass_andKeepTheirIds() {
        // Removing s1-a leaves s1-b (losing) and s1-c (safe): the ids don't shift.
        assertEquals(emptyList<ValidationError>(), storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.drop(1)) }))
    }

    @Test
    fun twoLosingOfThree_pass() {
        assertEquals(emptyList<ValidationError>(), storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.map { it.copy(losing = it.id != "s1-c") }) }))
    }

    @Test
    fun everyOptionLosing_orNone_fails() {
        assertRejected(storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.map { it.copy(losing = true) }) }), "found 3 losing of 3")
        assertRejected(storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.map { it.copy(losing = false) }) }), "found 0 losing of 3")
        assertRejected(storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.take(2).map { it.copy(losing = true) }) }), "found 2 losing of 2")
    }

    @Test
    fun oneOption_or_fourOptions_fail() {
        assertRejected(storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.take(1)) }), "s1.options: expected 2 to 3 options, found 1")
        val four = withScene(0) { scene -> scene.copy(options = scene.options + scene.options.last().copy(id = "s1-d", losing = false)) }
        assertRejected(storyErrors(four), "expected 2 to 3 options, found 4")
        assertRejected(storyErrors(four), "option id s1-d is not one of s1-a, s1-b, s1-c")
    }

    @Test
    fun optionsOutOfLetterOrder_fail() {
        assertRejected(storyErrors(withScene(0) { scene -> scene.copy(options = scene.options.reversed()) }), "option ids must be in letter order, found s1-c, s1-b, s1-a")
    }

    @Test
    fun unknownDifficulty_fails_andAMissingOneIsNormal() {
        assertRejected(storyErrors(story.copy(difficulty = "INSANE")), "difficulty: unknown difficulty INSANE")
        assertRejected(storyErrors(story.copy(difficulty = "hard")), "unknown difficulty hard")
        // The Sunlit Grove fixture predates the field.
        assertEquals(Difficulty.NORMAL, story.level)
    }

    @Test
    fun title41Characters_fails() {
        assertRejected(storyErrors(story.copy(title = "x".repeat(41))), "title: 41 characters")
    }

    @Test
    fun unknownAsset_fails() {
        val broken = story.copy(props = story.props.mapIndexed { i, prop -> if (i == 0) prop.copy(asset = "castle") else prop })
        assertRejected(storyErrors(broken), "unknown asset castle")
    }

    @Test
    fun unknownSlot_and_aSeventhSlottedProp_fail() {
        assertRejected(storyErrors(story.copy(props = story.props.mapIndexed { i, prop -> if (i == 0) prop.copy(slot = "CENTER") else prop })), "unknown slot CENTER")
        // A seventh prop in a slot can only share one: the slots are places around the window.
        assertRejected(storyErrors(story.copy(props = story.props + story.props[0].copy(slot = "LEFT_FLANK"))), "duplicate slot LEFT_FLANK")
    }

    /** Room-only props (2026-10-28): no slot, a room spot of their own, up to MAX_STORY_PROPS in all. */
    @Test
    fun roomOnlyProps_needASpot_upToTheStoryCap() {
        fun roomProp(k: Int) = PropRef("pine_tree", room = RoomSpot(-3f + k * 0.5f, -2f))
        val full = story.copy(props = story.props + List(ContentLimits.MAX_STORY_PROPS - story.props.size) { roomProp(it) })
        assertEquals(16, full.props.size)
        assertEquals(emptyList<ValidationError>(), storyErrors(full))
        assertRejected(storyErrors(full.copy(props = full.props + roomProp(0))), "17 props, at most 16")
        val spotless = story.copy(props = story.props + PropRef("pine_tree"))
        assertRejected(storyErrors(spotless), "${story.id}.props[6].room: a prop without a slot stands only in the room, so it needs a room spot")
        // A room-only prop's spot follows the spot rules too, and an unknown slot is an error even with a spot.
        assertRejected(storyErrors(story.copy(props = story.props + PropRef("pine_tree", room = RoomSpot(0f, 2f)))), "${story.id}.props[6].room: z 2.0 isn't ahead of the user")
        assertRejected(storyErrors(story.copy(props = story.props + PropRef("pine_tree", "CENTER", room = RoomSpot(0f, -2f)))), "unknown slot CENTER")
        assertEquals(TheaterSlot.entries.size, ContentLimits.MAX_WINDOW_PROPS)
    }

    /** The lobby's props follow a story's rules (2026-10-20). */
    @Test
    fun lobbyProps_followTheStoryRules() {
        val lobby = Fixtures.lobby
        assertEquals(emptyList<ValidationError>(), ContentValidator.lobby(lobby, catalog))
        assertEquals(emptyList<ValidationError>(), ContentValidator.lobby(Lobby(), catalog))
        assertRejected(ContentValidator.lobby(lobby.copy(props = listOf(lobby.props[0].copy(asset = "castle"))), catalog), "lobby.props: unknown asset castle")
        assertRejected(ContentValidator.lobby(lobby.copy(props = listOf(lobby.props[0], lobby.props[0])), catalog), "duplicate slot LEFT_FLANK")
        assertRejected(ContentValidator.lobby(lobby.copy(props = listOf(lobby.props[0].copy(slot = "CENTER"))), catalog), "unknown slot CENTER")
        assertRejected(ContentValidator.lobby(lobby.copy(props = List(7) { lobby.props[0] }), catalog), "7 props, at most 6")
        // The lobby stands around the window only: every prop has a slot.
        assertRejected(ContentValidator.lobby(lobby.copy(props = listOf(PropRef("pine_tree"))), catalog), "lobby.props[0].slot: a lobby prop needs a slot")
    }

    /** The moments when a story's swinging props move (2026-10-22). */
    @Test
    fun swingDuring_knownMoments_pass() {
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(swingDuring = listOf("intro", "s1", "s2", "s3", "epilogue"))))
        assertEquals(emptyList<String>(), story.swingDuring)
    }

    @Test
    fun swingDuring_unknownOrTwice_fails() {
        assertRejected(storyErrors(story.copy(swingDuring = listOf("s4"))), "swingDuring: unknown moment s4, expected one of intro, prelude, s1, s2, s3, epilogue")
        assertRejected(storyErrors(story.copy(swingDuring = listOf("Intro"))), "unknown moment Intro")
        assertRejected(storyErrors(story.copy(swingDuring = listOf("intro", "s2", "intro"))), "swingDuring: moment intro is listed twice")
    }

    /** A swinging part (2026-10-22): named, more than 0 and at most 45 degrees, a 1 to 10 s period. */
    @Test
    fun catalogSwing_rules() {
        fun withSwing(swing: PropSwing) = catalog.copy(props = catalog.props.mapIndexed { i, prop -> if (i == 0) prop.copy(swing = swing) else prop })
        val id = catalog.props[0].id
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withSwing(PropSwing("bell", 45f, 1f))))
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withSwing(PropSwing("bell", 0.5f, 10f))))
        val broken = ContentValidator.catalog(withSwing(PropSwing(" ", 0f, 0.5f)))
        assertRejected(broken, "$id.swing.part: the swinging part has no name")
        assertRejected(broken, "$id.swing.degrees: 0.0, expected more than 0 and at most 45")
        assertRejected(broken, "$id.swing.periodS: 0.5 s, expected 1 to 10")
        assertRejected(ContentValidator.catalog(withSwing(PropSwing("bell", 46f, 3f))), "swing.degrees: 46.0")
        assertRejected(ContentValidator.catalog(withSwing(PropSwing("bell", 15f, 10.5f))), "swing.periodS: 10.5 s")
    }

    /** A prop's particle effect (2026-10-26): a lower-case bundle name. */
    @Test
    fun catalogEffect_rules() {
        fun withEffect(effect: String) = catalog.copy(props = catalog.props.mapIndexed { i, prop -> if (i == 0) prop.copy(effect = effect) else prop })
        val id = catalog.props[0].id
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withEffect("fireflies")))
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withEffect("glow_2")))
        assertRejected(ContentValidator.catalog(withEffect("Fireflies")), "$id.effect: Fireflies: expected a lower-case name")
        assertRejected(ContentValidator.catalog(withEffect("")), "$id.effect: : expected a lower-case name")
        assertRejected(ContentValidator.catalog(withEffect("fire flies")), "effect: fire flies")
        assertRejected(ContentValidator.catalog(withEffect("effects/fireflies")), "effect: effects/fireflies")
    }

    /** A story's prelude (2026-11-25): optional; when there, a text with no length limit and a shot brief. */
    @Test
    fun prelude_rules() {
        val prelude = Prelude("x".repeat(2000), "a dragon circles the castle at sunset")
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(prelude = prelude, swingDuring = listOf("intro", "prelude", "s1"))))
        assertRejected(storyErrors(story.copy(prelude = prelude.copy(text = " "))), "prelude.text: empty")
        assertRejected(storyErrors(story.copy(prelude = prelude.copy(video = ""))), "prelude.video: empty shot brief")
        assertRejected(storyErrors(story.copy(prelude = prelude.copy(video = "v".repeat(ContentLimits.PRELUDE_VIDEO + 1)))), "prelude.video: 171 characters")
    }

    /** Props swing during the prelude only in a story that has one. */
    @Test
    fun swingDuring_prelude_needsAPrelude() {
        assertRejected(storyErrors(story.copy(swingDuring = listOf("prelude"))), "swingDuring: moment prelude needs the story's prelude")
    }

    /** A story's introduction has no length limit (the human's decision, 2026-11-09). */
    @Test
    fun storyIntro_hasNoLengthLimit() {
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(setting = story.setting.copy(intro = "x".repeat(2000)))))
    }

    /** A prop's display (2026-11-09): a lower-case name, its bundle's and its material's. */
    @Test
    fun catalogDisplay_rules() {
        fun withDisplay(display: String) = catalog.copy(props = catalog.props.mapIndexed { i, prop -> if (i == 0) prop.copy(display = display) else prop })
        val id = catalog.props[0].id
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withDisplay("a9_display")))
        assertEquals(emptyList<ValidationError>(), ContentValidator.catalog(withDisplay("glow_2")))
        assertRejected(ContentValidator.catalog(withDisplay("A9_Display")), "$id.display: A9_Display: expected a lower-case name")
        assertRejected(ContentValidator.catalog(withDisplay("")), "$id.display: : expected a lower-case name")
        assertRejected(ContentValidator.catalog(withDisplay("a9 display")), "display: a9 display")
        assertRejected(ContentValidator.catalog(withDisplay("x/a9_display")), "display: x/a9_display")
    }

    /** A story's score (2026-10-28): the lower-case name of `music/<name>.mp3`; a story without one is fine. */
    @Test
    fun storyMusic_rules() {
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(music = "stone_against_sky")))
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(music = null)))
        assertRejected(storyErrors(story.copy(music = "Stone_Against_Sky")), "${story.id}.music: Stone_Against_Sky: expected a lower-case name")
        assertRejected(storyErrors(story.copy(music = "")), "music: : expected a lower-case name")
        assertRejected(storyErrors(story.copy(music = "stone_against_sky.mp3")), "music: stone_against_sky.mp3")
        assertRejected(storyErrors(story.copy(music = "music/stone")), "music: music/stone")
        // The opening music (2026-11-26) follows the same rule.
        assertEquals(emptyList<ValidationError>(), storyErrors(story.copy(music = "stone_against_sky", openingMusic = "the_gates_of_highcrest")))
        assertRejected(storyErrors(story.copy(openingMusic = "Gates.mp3")), "${story.id}.openingMusic: Gates.mp3: expected a lower-case name")
    }

    /** A prop's room spot (branch room-stage-props, 2026-10-26): around the screen, ahead of the user, only in a story. */
    @Test
    fun roomSpot_rules() {
        fun withSpot(spot: RoomSpot) = story.copy(props = story.props.mapIndexed { i, prop -> if (i == 0) prop.copy(room = spot) else prop })
        assertEquals(emptyList<ValidationError>(), storyErrors(withSpot(RoomSpot(-1f, 0.5f, 10f))))
        assertEquals(emptyList<ValidationError>(), storyErrors(withSpot(RoomSpot(4f, -4f, -170f))))
        assertEquals(emptyList<ValidationError>(), storyErrors(withSpot(RoomSpot(0f, 1.45f))))
        assertRejected(storyErrors(withSpot(RoomSpot(4.5f, 0f))), "${story.id}.props[0].room: x 4.5 is more than 4.0 m to the side")
        assertRejected(storyErrors(withSpot(RoomSpot(0f, -4.5f))), "z -4.5 is more than 4.0 m behind the screen")
        assertRejected(storyErrors(withSpot(RoomSpot(0f, 1.6f))), "z 1.6 isn't ahead of the user")
        assertRejected(storyErrors(withSpot(RoomSpot(Float.NaN, 0f))), "x, z and yawDeg must be numbers")
        val lobby = Fixtures.lobby
        val inTheRoom = lobby.copy(props = listOf(lobby.props[0].copy(room = RoomSpot(0f, 0f))))
        assertRejected(ContentValidator.lobby(inTheRoom, catalog), "lobby.props[0].room: only a story's props stand in the room")
    }

    @Test
    fun duplicateSlot_fails() {
        val broken = story.copy(props = story.props.mapIndexed { i, prop -> if (i == 1) prop.copy(slot = story.props[0].slot) else prop })
        assertRejected(storyErrors(broken), "duplicate slot LEFT_FLANK")
    }

    /** AbilityKind.rescues is the rule (2026-11-28): GUARD needs a rescue line, and REVEAL and TIME have none. */
    @Test
    fun aRescueLine_onlyForGuard() {
        assertEquals(emptyList<ValidationError>(), ContentValidator.companions(Fixtures.companions))
        val timeWithLine = Fixtures.companions.map { if (it.id == "mara") it.copy(ability = it.ability.copy(rescueLine = "She pulls you back.")) else it }
        assertRejected(ContentValidator.companions(timeWithLine), "mara")
        assertRejected(ContentValidator.companions(timeWithLine), "TIME has no rescueLine")
        val revealWithLine = Fixtures.companions.map { if (it.id == "aldric") it.copy(ability = it.ability.copy(rescueLine = "He tells you.")) else it }
        assertRejected(ContentValidator.companions(revealWithLine), "REVEAL has no rescueLine")
        val guardWithout = Fixtures.companions.map { if (it.id == "rook") it.copy(ability = it.ability.copy(rescueLine = null)) else it }
        assertRejected(ContentValidator.companions(guardWithout), "GUARD needs a rescueLine")
    }

    @Test
    fun gamble_isNoLongerAKind() {
        val broken = Fixtures.companions.map { if (it.id == "mara") it.copy(ability = it.ability.copy(kind = "GAMBLE")) else it }
        assertRejected(ContentValidator.companions(broken), "unknown kind GAMBLE")
    }

    @Test
    fun unknownAbilityKind_fails() {
        val broken = Fixtures.companions.map { if (it.id == "rook") it.copy(ability = it.ability.copy(kind = "WHISPER")) else it }
        assertRejected(ContentValidator.companions(broken), "unknown kind WHISPER")
    }

    @Test
    fun sceneIdS4_fails() {
        assertRejected(storyErrors(withScene(2) { it.copy(id = "s4") }), "scene ids must be s1, s2, s3")
    }

    @Test
    fun optionIdFromAnotherScene_fails() {
        val broken = withScene(0) { scene -> scene.copy(options = scene.options.map { if (it.id == "s1-a") it.copy(id = "x1-a") else it }) }
        assertRejected(storyErrors(broken), "option id x1-a does not start with s1-")
    }
}
