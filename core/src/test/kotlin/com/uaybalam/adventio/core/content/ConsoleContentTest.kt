package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's console game in the content (The Last Word, 2026-11-29): an optional block naming the scene it follows, the
 * STOPWORD game with its offer, its cut and its win (each with a clip's brief), and the losing option its loss plays. Its
 * clips are `console-offer`, `console-cut` and `console-win`, and it's never a scene's game.
 */
class ConsoleContentTest {
    private val console = StoryConsole("STOPWORD", "s3", "The word is in there.", "a console waits", "Nine is stunned.", "the lever under glass", "The lever slams.", "a dark tower", "s3-a")
    private val story = Fixtures.sunlitGrove
    private val genreIds = Fixtures.genres.map { it.id }.toSet()

    private fun errors(broken: Story): List<ValidationError> = ContentValidator.story(broken, genreIds, Fixtures.catalog)

    private fun assertRejected(
        broken: StoryConsole,
        fragment: String,
    ) {
        val found = errors(story.copy(console = broken))
        assertTrue("expected an error containing \"$fragment\", got $found", found.any { fragment in it.toString() })
    }

    @Test
    fun aConsole_passes_andNamesItsScene() {
        assertEquals(emptyList<ValidationError>(), errors(story.copy(console = console)))
        assertEquals(2, story.copy(console = console).consoleScene)
        assertNull(story.consoleScene)
        assertEquals(MinigameKind.STOPWORD, console.game)
    }

    @Test
    fun aBrokenConsole_isRefused() {
        assertRejected(console.copy(kind = "GATE"), "console.kind")
        assertRejected(console.copy(after = "s9"), "console.after")
        assertRejected(console.copy(offer = " "), "console.offer")
        assertRejected(console.copy(cut = ""), "console.cut")
        assertRejected(console.copy(win = ""), "console.win")
        assertRejected(console.copy(offerVideo = ""), "console.offerVideo")
        assertRejected(console.copy(cutVideo = ""), "console.cutVideo")
        assertRejected(console.copy(winVideo = ""), "console.winVideo")
        assertRejected(console.copy(lose = "s3-b"), "expected a losing one")
        assertRejected(console.copy(lose = "s1-b"), "not an option of s3")
        assertRejected(console.copy(offer = "o".repeat(361)), "361 characters, at most 360")
        assertRejected(console.copy(cut = "c".repeat(401)), "401 characters, at most 400")
        assertRejected(console.copy(win = "w".repeat(301)), "301 characters, at most 300")
        assertRejected(console.copy(cutVideo = "v".repeat(171)), "171 characters, at most 170")
    }

    /** One scene leads to one game. */
    @Test
    fun theScene_leadsToNothingElse() {
        val breach = StoryBreach("BREACH", "s3", "o", "ov", "out", "vid")
        assertTrue(errors(story.copy(console = console, breach = breach)).any { "already leads to" in it.toString() })
        val played = story.copy(console = console, scenes = story.scenes.mapIndexed { i, s -> if (i == 2) s.copy(minigame = SceneMinigame("BALLISTA", "s3-b", "s3-a")) else s })
        assertTrue(errors(played).any { "played as a mini-game" in it.toString() })
    }

    @Test
    fun theConsole_isNeverASceneGame() {
        val broken = story.copy(scenes = story.scenes.mapIndexed { i, s -> if (i == 2) s.copy(minigame = SceneMinigame("STOPWORD", "s3-b", "s3-a")) else s })
        assertTrue(errors(broken).any { "never a scene's" in it.toString() })
    }

    @Test
    fun theConsolesClips_comeBeforeTheEpilogue_inTheirOrder() {
        val ids = ClipIds.story(story.copy(console = console)).map { it.substringAfter('/') }
        assertEquals(listOf(ClipIds.CONSOLE_OFFER, ClipIds.CONSOLE_CUT, ClipIds.CONSOLE_WIN, ClipIds.EPILOGUE), ids.takeLast(4))
        val plain = ClipIds.story(story).map { it.substringAfter('/') }
        assertTrue(ClipIds.CONSOLE_OFFER !in plain && ClipIds.CONSOLE_CUT !in plain && ClipIds.CONSOLE_WIN !in plain)
    }

    @Test
    fun theBlock_decodesFromTheStorysFile() {
        val text =
            """
            {"id": "x", "genre": "SCIFI", "title": "T", "logline": "L",
             "setting": {"intro": "i", "anchor": "a", "video": "v", "audio": "au"},
             "console": {"kind": "STOPWORD", "after": "s3", "offer": "o", "offerVideo": "ov", "cut": "c", "cutVideo": "cv", "win": "w", "winVideo": "wv", "lose": "s3-a"},
             "scenes": [], "epilogue": {"text": "e", "video": "ev"}}
            """.trimIndent()
        assertEquals(StoryConsole("STOPWORD", "s3", "o", "ov", "c", "cv", "w", "wv", "s3-a"), ContentCodec.story(text).console)
    }
}
