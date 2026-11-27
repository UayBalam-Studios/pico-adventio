package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The scores over the real assets (2026-10-28): every story's `music` has its `music/<name>.mp3`, and `music/` holds
 * only scores named so, as Android's AssetManager requires (exact, lower-case names). A score no story uses is allowed
 * (the content editor lists it as unused). The content editor's Music card keeps them in step.
 */
class MusicFilesTest {
    private val files: Set<String> = TestContent.musicDir.list().orEmpty().toSet()

    /** Its score, and its opening music (2026-11-26). */
    @Test
    fun everyStorysMusic_hasItsFile() {
        val missing =
            TestContent.stories.flatMap { story ->
                listOfNotNull(story.music, story.openingMusic).filter { it + MP3 !in files }.map { "${story.id}: $it" }
            }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun everyFile_isAScoreNamedLikeOne() {
        assertEquals(emptyList<String>(), files.filterNot { it.endsWith(MP3) && NAME.matches(it.removeSuffix(MP3)) }.sorted())
    }

    private companion object {
        const val MP3 = ".mp3"
        val NAME = Regex("^[a-z][a-z0-9_]*$")
    }
}
