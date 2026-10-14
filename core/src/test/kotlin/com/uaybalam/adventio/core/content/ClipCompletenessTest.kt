package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * FR-21 clip completeness over the real assets: every expected clip id has a thumbnail (final or `PH_`), and a
 * video unless it's on [PENDING_VIDEO]. Those clips show their labeled `PH_` still (D-06) until the human's
 * 2K clips arrive; remove each id from the list when its clip lands.
 */
class ClipCompletenessTest {
    private val expected: List<String> = TestContent.stories.flatMap { ClipIds.story(it) } + TestContent.companions.flatMap { ClipIds.companion(it) }

    @Test
    fun everyClip_hasAThumbnail() {
        val missing = expected.filter { id -> listOf("${name(id)}.jpg", "PH_${name(id)}.jpg").none { folder(id).resolve(it).isFile } }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun everyClip_hasAVideo_exceptPending() {
        val missing = expected.filter { id -> listOf("${name(id)}.mp4", "${name(id)}.mov", "PH_${name(id)}.mp4").none { folder(id).resolve(it).isFile } }
        assertEquals(PENDING_VIDEO, missing.toSet())
    }

    private fun folder(clipId: String): File = TestContent.videoDir.resolve(clipId.substringBeforeLast('/'))

    private fun name(clipId: String): String = clipId.substringAfterLast('/')

    private companion object {
        val PENDING_VIDEO =
            setOf(
                "fantasy-sunlit-grove/s2",
                "fantasy-sunlit-grove/s3",
                "fantasy-sunlit-grove/s2-a",
                "fantasy-sunlit-grove/s2-b",
                "fantasy-sunlit-grove/s2-c",
                "fantasy-sunlit-grove/s3-a",
                "fantasy-sunlit-grove/s3-b",
                "fantasy-sunlit-grove/s3-c",
                "fantasy-sunlit-grove/epilogue",
                "companions/aldric/presentation",
                "companions/rook/presentation",
                "companions/rook/rescue",
                "companions/mara/presentation",
                "companions/mara/rescue",
            )
    }
}
