package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's gate in the content (2026-11-25): an optional block between the setting and the prelude, the GATE game with
 * its offer, its loss's outcome and that clip's brief; its clip `gate` comes after the intro. And a story's creature
 * arrives at a moment the story has.
 */
class GateContentTest {
    private val gate = StoryGate("GATE", "Bar the gate before they arrive!", "The goblins pour in.", "the castle gate bursts open at dusk")
    private val story = Fixtures.sunlitGrove
    private val genreIds = Fixtures.genres.map { it.id }.toSet()

    private fun errors(broken: Story): List<ValidationError> = ContentValidator.story(broken, genreIds, Fixtures.catalog)

    private fun assertRejected(
        broken: Story,
        fragment: String,
    ) {
        val found = errors(broken)
        assertTrue("expected an error containing \"$fragment\", got $found", found.any { fragment in it.toString() })
    }

    @Test
    fun aGate_passes_andItsTextsMustBeThere() {
        assertEquals(emptyList<ValidationError>(), errors(story.copy(gate = gate)))
        assertRejected(story.copy(gate = gate.copy(kind = "BALLISTA")), "gate.kind")
        assertRejected(story.copy(gate = gate.copy(kind = "TETRIS")), "gate.kind")
        assertRejected(story.copy(gate = gate.copy(offer = " ")), "gate.offer")
        assertRejected(story.copy(gate = gate.copy(outcome = "")), "gate.outcome")
        assertRejected(story.copy(gate = gate.copy(video = "")), "gate.video")
        assertRejected(story.copy(gate = gate.copy(offer = "o".repeat(301))), "301 characters, at most 300")
        assertRejected(story.copy(gate = gate.copy(outcome = "o".repeat(261))), "261 characters, at most 260")
        assertRejected(story.copy(gate = gate.copy(video = "v".repeat(171))), "171 characters, at most 170")
    }

    @Test
    fun theGate_isNeverASceneGame() {
        val scene = story.scenes[2]
        val broken = story.copy(scenes = story.scenes.mapIndexed { i, s -> if (i == 2) s.copy(minigame = SceneMinigame("GATE", "s3-b", "s3-a")) else s })
        assertRejected(broken, "never a scene's")
        assertTrue(scene.minigame == null)
    }

    @Test
    fun theGatesClip_comesAfterTheIntro() {
        val ids = ClipIds.story(story.copy(gate = gate, prelude = Prelude("The siege has begun.", "a dragon circles"))).map { it.substringAfter('/') }
        assertEquals(listOf("intro", "gate", "prelude", "s1"), ids.take(4))
        assertTrue(ClipIds.GATE !in ClipIds.story(story).map { it.substringAfter('/') })
    }

    @Test
    fun aGate_decodesFromTheFile_inItsPlace() {
        val json =
            """{"id":"x","genre":"FANTASY","title":"T","logline":"L","setting":{"intro":"i","anchor":"a","video":"v","audio":"s"},
            |"gate":{"kind":"GATE","offer":"Bar it!","outcome":"They pour in.","video":"the gate bursts open"},
            |"scenes":[],"epilogue":{"text":"e","video":"v"}}""".trimMargin()
        assertEquals(StoryGate("GATE", "Bar it!", "They pour in.", "the gate bursts open"), ContentCodec.story(json).gate)
        assertEquals(MinigameKind.GATE, ContentCodec.story(json).gate?.game)
    }

    @Test
    fun aCreature_arrivesAtAMomentTheStoryHas() {
        val rukul = StoryCreature("rukul", fallOn = listOf("s3-b"), breatheOn = listOf("s3-a"))
        assertEquals(emptyList<ValidationError>(), errors(story.copy(creature = rukul)))
        assertEquals(emptyList<ValidationError>(), errors(story.copy(creature = rukul.copy(arrives = "s2"))))
        assertRejected(story.copy(creature = rukul.copy(arrives = "prelude")), "creature.arrives")
        assertEquals(emptyList<ValidationError>(), errors(story.copy(prelude = Prelude("t", "v"), creature = rukul.copy(arrives = "prelude"))))
        assertRejected(story.copy(creature = rukul.copy(arrives = "epilogue")), "creature.arrives")
    }

    /** Rukul's Wrath (2026-11-25): its gate, and Rukul arriving in the prelude. */
    @Test
    fun rukulsWrath_hasItsGate_andRukulArrivesInThePrelude() {
        val wrath = TestContent.stories.first { it.id == "fantasy-castle-defense" }
        assertEquals(MinigameKind.GATE, wrath.gate?.game)
        assertEquals(ClipIds.PRELUDE, wrath.creature?.arrives)
    }
}
