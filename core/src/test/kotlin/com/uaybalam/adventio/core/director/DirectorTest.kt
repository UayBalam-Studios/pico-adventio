package com.uaybalam.adventio.core.director

import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-15 for The Sunlit Grove. The rescue cues no clip (descoped 2026-10-19); there's no entrance beat (2026-10-20). */
class DirectorTest {
    private val story = "fantasy-sunlit-grove"

    private fun cue(beat: Beat) = Director.cue(beat, story)

    @Test
    fun everyBeat_mapsToItsClip() {
        assertEquals(ClipCue("$story/intro", loop = true), cue(Beat(BeatKind.SETTING)))
        // The run waiting at a story's gate loops its offer's clip (2026-11-25).
        assertEquals(ClipCue("$story/gate-offer", loop = true), cue(Beat(BeatKind.GATE)))
        assertEquals(ClipCue("$story/s2", loop = true), cue(Beat(BeatKind.SCENARIO, scene = 1)))
        assertEquals(ClipCue("$story/s1-a", loop = true), cue(Beat(BeatKind.SAFE, 0, "s1-a")))
        assertEquals(ClipCue("$story/s2-c", loop = false), cue(Beat(BeatKind.DANGER, 1, "s2-c")))
        assertEquals(ClipCue("$story/epilogue", loop = true), cue(Beat(BeatKind.EPILOGUE)))
    }

    @Test
    fun loss_keepsTheDangerClip_andFadesToBlack() {
        val danger = cue(Beat(BeatKind.DANGER, 2, "s3-a"))
        val loss = cue(Beat(BeatKind.LOSS, 2, "s3-a"))
        assertEquals(danger.clipId, loss.clipId)
        assertEquals(2_000L, loss.fadeToBlackMs)
    }
}
