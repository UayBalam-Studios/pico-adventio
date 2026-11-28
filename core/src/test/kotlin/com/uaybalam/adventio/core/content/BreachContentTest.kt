package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's breach in the content (Hold the Gate, 2026-11-27): an optional block naming the scene it follows, the BREACH
 * game with its offer and that clip's brief, its loss's outcome and that clip's brief; its clips are `breach-offer` and
 * `breach`, and it's never a scene's game.
 */
class BreachContentTest {
    private val breach = StoryBreach("BREACH", "s1", "A ram pounds the gate! Hold it!", "a ram pounds the barred gate", "The gate bursts inward.", "goblins pour through")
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
    fun aBreach_passes_andNamesItsScene() {
        assertEquals(emptyList<ValidationError>(), errors(story.copy(breach = breach)))
        assertEquals(0, story.copy(breach = breach).breachScene)
        assertEquals(2, story.copy(breach = breach.copy(after = "s3")).breachScene)
        assertNull(story.breachScene)
        assertEquals(MinigameKind.BREACH, breach.game)
    }

    @Test
    fun aBreach_needsItsKindItsSceneAndItsTexts() {
        assertRejected(story.copy(breach = breach.copy(kind = "GATE")), "breach.kind")
        assertRejected(story.copy(breach = breach.copy(kind = "RAM")), "breach.kind")
        assertRejected(story.copy(breach = breach.copy(after = "s9")), "breach.after")
        assertRejected(story.copy(breach = breach.copy(after = "intro")), "breach.after")
        assertNull(story.copy(breach = breach.copy(after = "s9")).breachScene)
        assertRejected(story.copy(breach = breach.copy(offer = " ")), "breach.offer")
        assertRejected(story.copy(breach = breach.copy(offerVideo = "")), "breach.offerVideo")
        assertRejected(story.copy(breach = breach.copy(outcome = "")), "breach.outcome")
        assertRejected(story.copy(breach = breach.copy(video = "")), "breach.video")
        assertRejected(story.copy(breach = breach.copy(offer = "o".repeat(301))), "301 characters, at most 300")
        assertRejected(story.copy(breach = breach.copy(outcome = "o".repeat(261))), "261 characters, at most 260")
        assertRejected(story.copy(breach = breach.copy(offerVideo = "v".repeat(171))), "171 characters, at most 170")
        assertRejected(story.copy(breach = breach.copy(video = "v".repeat(171))), "171 characters, at most 170")
    }

    @Test
    fun theBreach_isNeverASceneGame() {
        val broken = story.copy(scenes = story.scenes.mapIndexed { i, s -> if (i == 2) s.copy(minigame = SceneMinigame("BREACH", "s3-b", "s3-a")) else s })
        assertRejected(broken, "never a scene's")
    }

    @Test
    fun theBreachsClips_comeAfterTheOptions_theOffersFirst() {
        val ids = ClipIds.story(story.copy(breach = breach)).map { it.substringAfter('/') }
        assertEquals(listOf(ClipIds.BREACH_OFFER, ClipIds.BREACH, ClipIds.EPILOGUE), ids.takeLast(3))
        val plain = ClipIds.story(story).map { it.substringAfter('/') }
        assertTrue(ClipIds.BREACH !in plain && ClipIds.BREACH_OFFER !in plain)
    }

    @Test
    fun theBlock_decodesFromTheStorysFile() {
        val text =
            """
            {"id": "x", "genre": "FANTASY", "title": "T", "logline": "L",
             "setting": {"intro": "i", "anchor": "a", "video": "v", "audio": "au"},
             "breach": {"kind": "BREACH", "after": "s1", "offer": "o", "offerVideo": "ov", "outcome": "out", "video": "vid"},
             "scenes": [], "epilogue": {"text": "e", "video": "ev"}}
            """.trimIndent()
        val decoded = ContentCodec.story(text)
        assertEquals(StoryBreach("BREACH", "s1", "o", "ov", "out", "vid"), decoded.breach)
    }
}
