package com.uaybalam.adventio.core.director

import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-15 for The Sunlit Grove with rook (and aldric's presentation). */
class DirectorTest {
    private val story = "fantasy-sunlit-grove"

    private fun cue(beat: Beat, companion: String = "rook") = Director.cue(beat, story, companion)

    @Test
    fun everyBeat_mapsToItsClip() {
        assertEquals(ClipCue("$story/intro", loop = true), cue(Beat(BeatKind.SETTING)))
        assertEquals(ClipCue("$story/s2", loop = true), cue(Beat(BeatKind.SCENARIO, scene = 1)))
        assertEquals(ClipCue("$story/s1-a", loop = true), cue(Beat(BeatKind.SAFE, 0, "s1-a")))
        assertEquals(ClipCue("$story/s2-c", loop = false), cue(Beat(BeatKind.DANGER, 1, "s2-c")))
        assertEquals(ClipCue("companions/rook/rescue", loop = false), cue(Beat(BeatKind.RESCUE, 1)))
        assertEquals(ClipCue("$story/epilogue", loop = true), cue(Beat(BeatKind.EPILOGUE)))
        assertEquals(ClipCue("companions/aldric/presentation", loop = true), cue(Beat(BeatKind.COMPANION), companion = "aldric"))
    }

    @Test
    fun loss_keepsTheDangerClip_andFadesToBlack() {
        val danger = cue(Beat(BeatKind.DANGER, 2, "s3-a"))
        val loss = cue(Beat(BeatKind.LOSS, 2, "s3-a"))
        assertEquals(danger.clipId, loss.clipId)
        assertEquals(2_000L, loss.fadeToBlackMs)
    }
}
