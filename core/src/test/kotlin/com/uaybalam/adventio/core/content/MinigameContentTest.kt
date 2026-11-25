package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A scene played as a mini-game (2026-11-23): a known game whose win is one of its scene's safe options and loss one of its
 * losing ones, against the story's creature for a ballista, at most one a story. The Sunlit Grove's s3: s3-a loses, s3-b and
 * s3-c are safe.
 */
class MinigameContentTest {
    private val story = Fixtures.sunlitGrove
    private val genreIds = Fixtures.genres.map { it.id }.toSet()
    private val rukul = StoryCreature("rukul", fallOn = listOf("s3-b"), breatheOn = listOf("s3-a"))
    private val ballista = SceneMinigame("BALLISTA", win = "s3-b", lose = "s3-a")

    private fun errors(
        game: SceneMinigame,
        creature: StoryCreature? = rukul,
        scene: Int = 2,
    ): List<ValidationError> {
        val scenes = story.scenes.mapIndexed { i, s -> if (i == scene) s.copy(minigame = game) else s }
        return ContentValidator.story(story.copy(creature = creature, scenes = scenes), genreIds, Fixtures.catalog)
    }

    private fun assertRejected(
        errors: List<ValidationError>,
        fragment: String,
    ) {
        assertTrue("expected an error containing \"$fragment\", got $errors", errors.any { fragment in it.toString() })
    }

    @Test
    fun aBallista_againstTheCreature_passes() {
        assertEquals(emptyList<ValidationError>(), errors(ballista))
        assertEquals(MinigameKind.BALLISTA, ballista.game)
    }

    @Test
    fun anUnknownGame_fails() {
        val tetris = ballista.copy(kind = "TETRIS")
        assertNull(tetris.game)
        assertRejected(errors(tetris), "s3.minigame.kind: unknown mini-game TETRIS")
    }

    @Test
    fun theWin_mustBeSafe_andTheLoss_losing_inItsOwnScene() {
        val swapped = errors(ballista.copy(win = "s3-a", lose = "s3-b"))
        assertRejected(swapped, "s3.minigame.win: s3-a is a losing option")
        assertRejected(swapped, "s3.minigame.lose: s3-b is a safe option")
        assertRejected(errors(ballista.copy(win = "s1-a")), "s3.minigame.win: s1-a is not an option of s3")
    }

    @Test
    fun aBallista_needsTheCreature_fallingOnItsWin_andBreathingOnItsLoss() {
        assertRejected(errors(ballista, creature = null), "the story has none")
        assertRejected(errors(ballista, creature = rukul.copy(fallOn = listOf("s3-c"))), "s3.minigame.win: s3-b must be in creature.fallOn")
        assertRejected(errors(ballista, creature = rukul.copy(breatheOn = emptyList())), "s3.minigame.lose: s3-a must be in creature.breatheOn")
    }

    @Test
    fun aStory_playsAtMostOneGame() {
        val creature = StoryCreature("rukul", fallOn = listOf("s1-a", "s3-b"), breatheOn = listOf("s1-b", "s3-a"))
        val scenes =
            story.scenes.mapIndexed { i, s ->
                when (i) {
                    0 -> s.copy(minigame = SceneMinigame("BALLISTA", "s1-a", "s1-b"))
                    2 -> s.copy(minigame = ballista)
                    else -> s
                }
            }
        assertRejected(ContentValidator.story(story.copy(creature = creature, scenes = scenes), genreIds, Fixtures.catalog), "2 mini-game scenes (s1, s3), at most 1")
    }

    @Test
    fun theCodec_readsTheBlock_andAScenesWithoutOne() {
        val json =
            """{"id":"x","genre":"FANTASY","title":"t","logline":"l","setting":{"intro":"i","anchor":"a","video":"v","audio":"u"},
              |"scenes":[{"id":"s1","situation":"s","video":"v","hint":"h","minigame":{"kind":"BALLISTA","win":"s1-a","lose":"s1-b"},
              |"options":[]}],"epilogue":{"text":"e","video":"v"}}
            """.trimMargin()
        val decoded = ContentCodec.story(json)
        assertEquals(SceneMinigame("BALLISTA", "s1-a", "s1-b"), decoded.minigame(0))
        assertNull(decoded.minigame(1))
        assertNull(story.minigame(2))
    }
}
