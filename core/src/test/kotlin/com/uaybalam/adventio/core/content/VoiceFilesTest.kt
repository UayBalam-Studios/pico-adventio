package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The voice tracks over the real assets (2026-10-27): `voice/<storyId>/<clip name>.mp3`, one per beat at most, named
 * exactly like a clip of an existing story, as Android's AssetManager requires. Nothing else lives in `voice/`. A
 * beat without a track is silent. The content editor's Clips tab keeps them in step.
 */
class VoiceFilesTest {
    @Test
    fun everyVoice_namesAClipOfItsStory() {
        val clips = TestContent.stories.flatMap { ClipIds.story(it) }.toSet()
        val strays =
            TestContent.voiceDir.listFiles().orEmpty().flatMap { folder ->
                if (!folder.isDirectory) return@flatMap listOf(folder.name)
                folder.listFiles().orEmpty().map { "${folder.name}/${it.name}" }.filterNot { path ->
                    path.endsWith(MP3) && path.removeSuffix(MP3) in clips
                }
            }
        assertEquals(emptyList<String>(), strays.sorted())
    }

    private companion object {
        const val MP3 = ".mp3"
    }
}
