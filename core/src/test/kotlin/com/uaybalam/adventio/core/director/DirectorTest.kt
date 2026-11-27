package com.uaybalam.adventio.core.director

import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-15 for The Sunlit Grove. The rescue cues no clip (descoped 2026-10-19); there's no entrance beat (2026-10-20). */
class DirectorTest {
    private val story = "fantasy-sunlit-grove"

    private fun cue(beat: Beat) = Director.cue(beat, story)

    /** No beat loops (2026-11-27): each clip holds its last frame and grays, but the win's epilogue holds in colour. */
    @Test
    fun everyBeat_mapsToItsClip() {
        assertEquals(ClipCue("$story/intro", loop = false), cue(Beat(BeatKind.SETTING)))
        // The run waiting at a story's gate plays its offer's clip (2026-11-25).
        assertEquals(ClipCue("$story/gate-offer", loop = false), cue(Beat(BeatKind.GATE)))
        assertEquals(ClipCue("$story/s2", loop = false), cue(Beat(BeatKind.SCENARIO, scene = 1)))
        assertEquals(ClipCue("$story/s1-a", loop = false), cue(Beat(BeatKind.SAFE, 0, "s1-a")))
        assertEquals(ClipCue("$story/s2-c", loop = false), cue(Beat(BeatKind.DANGER, 1, "s2-c")))
        assertEquals(ClipCue("$story/epilogue", loop = false, grayAtEnd = false), cue(Beat(BeatKind.EPILOGUE)))
    }

    @Test
    fun onlyTheEpilogue_holdsInColour() {
        val beats =
            listOf(
                Beat(BeatKind.SETTING), Beat(BeatKind.GATE), Beat(BeatKind.PRELUDE), Beat(BeatKind.SCENARIO, scene = 0),
                Beat(BeatKind.SAFE, 0, "s1-a"), Beat(BeatKind.DANGER, 0, "s1-b"), Beat(BeatKind.LOSS, 0, "s1-b"),
            )
        beats.forEach { assertEquals(it.kind.name, true, cue(it).grayAtEnd) }
        beats.forEach { assertEquals(it.kind.name, false, cue(it).loop) }
        assertEquals(false, cue(Beat(BeatKind.EPILOGUE)).grayAtEnd)
    }

    @Test
    fun loss_keepsTheDangerClip_andFadesToBlack() {
        val danger = cue(Beat(BeatKind.DANGER, 2, "s3-a"))
        val loss = cue(Beat(BeatKind.LOSS, 2, "s3-a"))
        assertEquals(danger.clipId, loss.clipId)
        assertEquals(2_000L, loss.fadeToBlackMs)
    }
}
