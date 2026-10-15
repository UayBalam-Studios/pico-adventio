package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FR-21 clip completeness over the real assets: every expected clip id has a thumbnail (final or `PH_`), and the
 * ids without a video are exactly the ones in `docs/video/pending-clips.txt`, which the content editor keeps up
 * to date. Those clips show their labeled `PH_` still (D-06) until the human's 2K clips arrive. File names must
 * match exactly, as Android's AssetManager requires.
 */
class ClipCompletenessTest {
    private val expected: List<String> = TestContent.stories.flatMap { ClipIds.story(it) } + TestContent.companions.flatMap { ClipIds.companion(it) }
    private val listings = mutableMapOf<String, Set<String>>()

    @Test
    fun everyClip_hasAThumbnail() {
        val missing = expected.filter { id -> listOf("${name(id)}.jpg", "PH_${name(id)}.jpg").none { it in files(id) } }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun clipsWithoutVideo_matchThePendingList() {
        val missing = expected.filter { id -> listOf("${name(id)}.mp4", "${name(id)}.mov", "PH_${name(id)}.mp4").none { it in files(id) } }
        assertEquals("docs/video/pending-clips.txt is stale: run the content editor's --sync (tools/content_editor)", TestContent.pendingClips, missing.toSet())
    }

    /** The folder's exact file names: on Windows `File.isFile` would also accept `Intro.mp4` for `intro.mp4`. */
    private fun files(clipId: String): Set<String> {
        val folder = clipId.substringBeforeLast('/')
        return listings.getOrPut(folder) { TestContent.videoDir.resolve(folder).list().orEmpty().toSet() }
    }

    private fun name(clipId: String): String = clipId.substringAfterLast('/')
}
