package com.uaybalam.adventio.core.content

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
    fun unknownSlot_and_sevenProps_fail() {
        assertRejected(storyErrors(story.copy(props = story.props.mapIndexed { i, prop -> if (i == 0) prop.copy(slot = "CENTER") else prop })), "unknown slot CENTER")
        assertRejected(storyErrors(story.copy(props = story.props + story.props[0].copy(slot = "LEFT_FLANK"))), "7 props, at most 6")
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
    }

    @Test
    fun duplicateSlot_fails() {
        val broken = story.copy(props = story.props.mapIndexed { i, prop -> if (i == 1) prop.copy(slot = story.props[0].slot) else prop })
        assertRejected(storyErrors(broken), "duplicate slot LEFT_FLANK")
    }

    @Test
    fun gambleWithoutFailLine_fails() {
        val broken = Fixtures.companions.map { if (it.id == "mara") it.copy(ability = it.ability.copy(failLine = null)) else it }
        assertRejected(ContentValidator.companions(broken), "mara.ability.failLine")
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
