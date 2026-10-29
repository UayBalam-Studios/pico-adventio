package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A story's creature (2026-10-29): it falls on safe options, breathes fire on losing ones, each listed once. */
class CreatureContentTest {
    private val story = Fixtures.sunlitGrove
    private val genreIds = Fixtures.genres.map { it.id }.toSet()
    private val safe = story.scenes.flatMap { it.options }.filterNot { it.losing }.map { it.id }
    private val losing = story.scenes.flatMap { it.options }.filter { it.losing }.map { it.id }

    private fun errors(creature: StoryCreature): List<ValidationError> = ContentValidator.story(story.copy(creature = creature), genreIds, Fixtures.catalog)

    private fun assertRejected(
        errors: List<ValidationError>,
        fragment: String,
    ) {
        assertTrue("expected an error containing \"$fragment\", got $errors", errors.any { fragment in it.toString() })
    }

    @Test
    fun aCreature_onSafeAndLosingOptions_passes() {
        assertEquals(emptyList<ValidationError>(), errors(StoryCreature("rukul", fallOn = safe.take(1), breatheOn = losing)))
        assertEquals(emptyList<ValidationError>(), errors(StoryCreature("rukul")))
    }

    @Test
    fun fallingOnALosingOption_orBreathingOnASafeOne_fails() {
        assertRejected(errors(StoryCreature("rukul", fallOn = losing.take(1))), "creature.fallOn: ${losing.first()} is a losing option")
        assertRejected(errors(StoryCreature("rukul", breatheOn = safe.take(1))), "creature.breatheOn: ${safe.first()} is a safe option")
    }

    @Test
    fun unknownOrRepeatedOptions_andABadModelName_fail() {
        assertRejected(errors(StoryCreature("rukul", fallOn = listOf("s9-z"))), "unknown option s9-z")
        assertRejected(errors(StoryCreature("rukul", breatheOn = losing.take(1) + losing.take(1))), "is listed twice")
        assertRejected(errors(StoryCreature("Rukul Dragon")), "creature.model")
    }

    @Test
    fun theCodec_readsTheBlock_andAStoryWithoutOne() {
        val json =
            """{"id":"x","genre":"FANTASY","title":"t","logline":"l","setting":{"intro":"i","anchor":"a","video":"v","audio":"u"},
              |"creature":{"model":"rukul","fallOn":["s3-a"],"breatheOn":["s1-c"]},"scenes":[],"epilogue":{"text":"e","video":"v"}}
            """.trimMargin()
        assertEquals(StoryCreature("rukul", listOf("s3-a"), listOf("s1-c")), ContentCodec.story(json).creature)
        assertEquals(null, story.creature)
    }
}
