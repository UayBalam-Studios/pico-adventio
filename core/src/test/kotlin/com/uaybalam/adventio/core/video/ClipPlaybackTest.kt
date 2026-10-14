package com.uaybalam.adventio.core.video

import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.video.OverlayCommand.Black
import com.uaybalam.adventio.core.video.OverlayCommand.Thumb
import com.uaybalam.adventio.core.video.PlaybackInput.Completed
import com.uaybalam.adventio.core.video.PlaybackInput.Cue
import com.uaybalam.adventio.core.video.PlaybackInput.Error
import com.uaybalam.adventio.core.video.PlaybackInput.FirstFrame
import com.uaybalam.adventio.core.video.PlaybackInput.Pause
import com.uaybalam.adventio.core.video.PlaybackInput.Prepared
import com.uaybalam.adventio.core.video.PlaybackInput.Resume
import com.uaybalam.adventio.core.video.PlaybackPhase.Failed
import com.uaybalam.adventio.core.video.PlaybackPhase.Holding
import com.uaybalam.adventio.core.video.PlaybackPhase.Idle
import com.uaybalam.adventio.core.video.PlaybackPhase.Playing
import com.uaybalam.adventio.core.video.PlaybackPhase.Preparing
import com.uaybalam.adventio.core.video.VideoCommand.Load
import com.uaybalam.adventio.core.video.VideoCommand.Play
import com.uaybalam.adventio.core.video.VideoCommand.Release
import com.uaybalam.adventio.core.video.VideoCommand.SeekTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipPlaybackTest {
    private val loopCue = ClipCue("fantasy-sunlit-grove/s1", loop = true)
    private val onceCue = ClipCue("fantasy-sunlit-grove/s1-b", loop = false)
    private val media = ClipMedia("video/fantasy-sunlit-grove/s1.mp4", "video/fantasy-sunlit-grove/s1.jpg")
    private val thumb = media.thumbnailPath

    private fun reduce(state: PlaybackState, input: PlaybackInput, nowMs: Long = 0L) = ClipPlayback.reduce(state, input, nowMs)

    private fun cued(cue: ClipCue = loopCue): PlaybackState = reduce(PlaybackState(), Cue(cue, media)).state

    private fun playing(cue: ClipCue = loopCue): PlaybackState {
        val prepared = reduce(cued(cue), Prepared(1, 6_000L), 200L).state
        return reduce(prepared, FirstFrame(1), 260L).state
    }

    @Test
    fun newCue_showsThumbnail_andLoads() {
        val step = reduce(PlaybackState(), Cue(loopCue, media))
        assertEquals(listOf(Load(media.videoPath!!, 1)), step.commands)
        assertEquals(listOf(Black(0f, 0L), Thumb(thumb, visible = true, fadeMs = 0L)), step.overlays)
        assertEquals(Preparing(3_000L), step.state.phase)
    }

    @Test
    fun prepared_plays() {
        val step = reduce(cued(), Prepared(1, 6_000L), 200L)
        assertEquals(listOf(Play), step.commands)
        assertEquals(Playing(firstFrame = false), step.state.phase)
        assertEquals("EVT clip_prepared clip=fantasy-sunlit-grove/s1 ms=200", step.events.single().format())
    }

    @Test
    fun firstFrame_hidesThumbnail() {
        val prepared = reduce(cued(), Prepared(1, 6_000L), 200L).state
        val step = reduce(prepared, FirstFrame(1), 260L)
        assertEquals(listOf(Thumb(thumb, visible = false, fadeMs = 150L)), step.overlays)
        assertEquals(Playing(firstFrame = true), step.state.phase)
        assertEquals("EVT clip_first_frame clip=fantasy-sunlit-grove/s1 ms=260", step.events.single().format())
    }

    @Test
    fun loopCompletedClean_seeksToStart_andPlays() {
        val step = reduce(playing(), Completed(1, viaError = false))
        assertEquals(listOf(SeekTo(0L), Play), step.commands)
        assertTrue(step.overlays.isEmpty())
    }

    @Test
    fun loopCompletedViaError_reloads_thumbnailStaysHidden() {
        val step = reduce(playing(), Completed(1, viaError = true), 6_300L)
        assertEquals(listOf(Load(media.videoPath!!, 2)), step.commands)
        assertTrue(step.overlays.isEmpty())
        val prepared = reduce(step.state, Prepared(2, 6_000L), 6_400L)
        assertEquals(listOf(Play), prepared.commands)
        assertEquals(Playing(firstFrame = true), prepared.state.phase)
        assertTrue(reduce(prepared.state, FirstFrame(2), 6_450L).overlays.isEmpty())
    }

    @Test
    fun errorWhilePlaying_isCompletionViaError() {
        val step = reduce(playing(), Error(1, -38), 6_300L)
        assertEquals(listOf(Load(media.videoPath!!, 2)), step.commands)
        assertTrue(step.overlays.isEmpty())
    }

    @Test
    fun onceCompletedClean_holds_withoutCommands() {
        val step = reduce(playing(onceCue), Completed(1, viaError = false))
        assertEquals(Holding(viaError = false), step.state.phase)
        assertTrue(step.commands.isEmpty())
        assertTrue(step.overlays.isEmpty())
        assertEquals("EVT clip_held clip=fantasy-sunlit-grove/s1-b via=callback", step.events.single().format())
    }

    @Test
    fun onceCompletedViaError_holds_andShowsThumbnail() {
        val step = reduce(playing(onceCue), Completed(1, viaError = true))
        assertEquals(Holding(viaError = true), step.state.phase)
        assertEquals(listOf(Thumb(thumb, visible = true, fadeMs = 0L)), step.overlays)
    }

    @Test
    fun errorWhilePreparing_fails_thumbnailStays() {
        val step = reduce(cued(), Error(1, -38), 500L)
        assertEquals(Failed(FailReason.ERROR), step.state.phase)
        assertTrue(step.overlays.isEmpty())
        assertEquals("EVT clip_failed clip=fantasy-sunlit-grove/s1 reason=ERROR", step.events.single().format())
    }

    @Test
    fun tickPastDeadline_failsWithTimeout() {
        val state = cued()
        assertEquals(state, reduce(state, PlaybackInput.Tick, 3_000L).state)
        val step = reduce(state, PlaybackInput.Tick, 3_001L)
        assertEquals(Failed(FailReason.TIMEOUT), step.state.phase)
    }

    @Test
    fun nullVideo_failsMissing_keepsThumbnail() {
        val step = reduce(PlaybackState(), Cue(onceCue, ClipMedia(null, thumb)))
        assertEquals(Failed(FailReason.MISSING), step.state.phase)
        assertTrue(step.commands.isEmpty())
        assertEquals(listOf(Black(0f, 0L), Thumb(thumb, visible = true, fadeMs = 0L)), step.overlays)
        assertEquals("EVT clip_missing clip=fantasy-sunlit-grove/s1-b", step.events.single().format())
    }

    @Test
    fun sameClipWhilePlaying_noCommand() {
        val step = reduce(playing(), Cue(loopCue, media))
        assertTrue(step.commands.isEmpty())
        assertTrue(step.overlays.isEmpty())
    }

    @Test
    fun sameMissingClipWithFadeToBlack_fadesTheStill() {
        val still = ClipMedia(null, thumb)
        val shown = reduce(PlaybackState(), Cue(onceCue, still)).state
        val step = reduce(shown, Cue(onceCue.copy(fadeToBlackMs = 2_000L), still))
        assertTrue(step.commands.isEmpty())
        assertEquals(listOf(Black(1f, 2_000L)), step.overlays)
        assertTrue(step.events.isEmpty())
        assertEquals(Failed(FailReason.MISSING), step.state.phase)
    }

    @Test
    fun sameClipWithFadeToBlack_onlyFades() {
        val step = reduce(playing(onceCue), Cue(onceCue.copy(fadeToBlackMs = 2_000L), media))
        assertTrue(step.commands.isEmpty())
        assertEquals(listOf(Black(1f, 2_000L)), step.overlays)
    }

    @Test
    fun pauseWhilePlaying_pauses_resumeResumes() {
        val paused = reduce(playing(), Pause("USER"))
        assertEquals(listOf(VideoCommand.Pause), paused.commands)
        assertEquals("EVT video_paused reason=USER", paused.events.single().format())
        val resumed = reduce(paused.state, Resume("USER"))
        assertEquals(listOf(VideoCommand.Resume), resumed.commands)
        assertEquals("EVT video_resumed", resumed.events.single().format())
    }

    @Test
    fun preparedWhilePaused_defersPlayUntilResume() {
        val paused = reduce(cued(), Pause("SYSTEM")).state
        val prepared = reduce(paused, Prepared(1, 6_000L), 200L)
        assertTrue(prepared.commands.isEmpty())
        assertEquals(listOf(Play), reduce(prepared.state, Resume("SYSTEM"), 900L).commands)
    }

    @Test
    fun latePreparedAfterNewCue_isIgnored() {
        val second = reduce(cued(), Cue(onceCue, media), 100L).state
        val late = reduce(second, Prepared(1, 6_000L), 150L)
        assertTrue(late.commands.isEmpty())
        assertEquals(Preparing(3_100L), late.state.phase)
    }

    @Test
    fun stop_releases_andGoesIdle() {
        val step = reduce(playing(), PlaybackInput.Stop)
        assertEquals(listOf(Release), step.commands)
        assertEquals(Idle, step.state.phase)
    }
}
