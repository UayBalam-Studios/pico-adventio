package com.uaybalam.adventio.core.video

import com.uaybalam.adventio.core.config.PlaybackConfig
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.video.PlaybackPhase.Failed
import com.uaybalam.adventio.core.video.PlaybackPhase.Holding
import com.uaybalam.adventio.core.video.PlaybackPhase.Playing
import com.uaybalam.adventio.core.video.PlaybackPhase.Preparing

/** The result of one [ClipPlayback.reduce] call. */
data class PlaybackStep(
    val state: PlaybackState,
    val commands: List<VideoCommand> = emptyList(),
    val overlays: List<OverlayCommand> = emptyList(),
    val events: List<Evt> = emptyList(),
)

/** Pure clip playback state machine (FR-17). Time is an input; nothing here touches a player. */
object ClipPlayback {
    fun reduce(state: PlaybackState, input: PlaybackInput, nowMs: Long): PlaybackStep =
        when (input) {
            is PlaybackInput.Cue -> cue(state, input, nowMs)
            is PlaybackInput.Prepared -> prepared(state, input.loadId, nowMs)
            is PlaybackInput.FirstFrame -> firstFrame(state, input.loadId, nowMs)
            is PlaybackInput.Completed ->
                if (input.loadId == state.loadId) completed(state, input.viaError, nowMs) else PlaybackStep(state)
            is PlaybackInput.Error -> error(state, input.loadId, nowMs)
            is PlaybackInput.LoopRestarted -> looped(state, input)
            PlaybackInput.Tick -> tick(state, nowMs)
            is PlaybackInput.Pause -> pause(state, input.reason)
            is PlaybackInput.Resume -> resume(state, nowMs)
            PlaybackInput.Stop -> PlaybackStep(PlaybackState(loadId = state.loadId + 1), commands = listOf(VideoCommand.Release))
        }

    private fun cue(state: PlaybackState, input: PlaybackInput.Cue, nowMs: Long): PlaybackStep {
        val cue = input.cue
        val current = state.cue
        val phase = state.phase
        // A failed clip still shows its thumbnail (or the labeled still), so it counts as showing too.
        val showing = phase is Preparing || phase is Playing || phase is Holding || phase is Failed
        // A held clip cued again without a fade to black (a Restart from it, 2026-11-27) plays again from its start.
        val replay = phase is Holding && cue.fadeToBlackMs == 0L
        if (showing && current != null && current.clipId == cue.clipId && !replay) {
            // Never reload the clip that is already showing; the loss only adds its fade (FR-15, FR-17).
            val overlays = if (cue.fadeToBlackMs > 0) listOf(OverlayCommand.Black(1f, cue.fadeToBlackMs)) else emptyList()
            return PlaybackStep(state.copy(cue = current.copy(fadeToBlackMs = cue.fadeToBlackMs)), overlays = overlays)
        }
        if (replay && current?.clipId == cue.clipId && phase is Holding && !phase.viaError) {
            // The player sits on the clip's end, so it seeks back like a loop restart; one held after an error loads again.
            return PlaybackStep(
                state.copy(phase = Playing(firstFrame = true), cue = cue, cuedAtMs = nowMs, playDeferred = state.paused),
                if (state.paused) listOf(VideoCommand.SeekTo(0L)) else listOf(VideoCommand.SeekTo(0L), VideoCommand.Play),
                listOf(OverlayCommand.Black(0f, 0L), OverlayCommand.GrayClear),
                listOf(Evt("clip_replayed", "clip" to cue.clipId)),
            )
        }
        val loadId = state.loadId + 1
        val overlays =
            listOf(OverlayCommand.Black(0f, 0L), OverlayCommand.Thumb(input.media.thumbnailPath, visible = true, fadeMs = 0L), OverlayCommand.GrayClear)
        val next = state.copy(cue = cue, media = input.media, cuedAtMs = nowMs, loadId = loadId, playDeferred = false, reloading = false)
        val video = input.media.videoPath
        if (video == null) {
            val stop = if (state.phase is Playing) listOf(VideoCommand.Pause) else emptyList()
            return PlaybackStep(
                next.copy(phase = Failed(FailReason.MISSING)),
                stop,
                overlays,
                listOf(Evt("clip_missing", "clip" to cue.clipId)),
            )
        }
        return PlaybackStep(
            next.copy(phase = Preparing(nowMs + PlaybackConfig.PREPARE_TIMEOUT_MS)),
            listOf(VideoCommand.Load(video, loadId)),
            overlays,
        )
    }

    private fun prepared(state: PlaybackState, loadId: Int, nowMs: Long): PlaybackStep {
        if (loadId != state.loadId || state.phase !is Preparing) return PlaybackStep(state)
        // A loop that reloads after an error keeps the thumbnail hidden, so it starts as "first frame seen".
        val playing = state.copy(phase = Playing(firstFrame = state.reloading), reloading = false)
        val events = if (state.reloading) emptyList() else listOf(Evt("clip_prepared", "clip" to state.cue?.clipId, "ms" to nowMs - state.cuedAtMs))
        return if (state.paused) {
            PlaybackStep(playing.copy(playDeferred = true), events = events)
        } else {
            PlaybackStep(playing, listOf(VideoCommand.Play), events = events)
        }
    }

    private fun firstFrame(state: PlaybackState, loadId: Int, nowMs: Long): PlaybackStep {
        val phase = state.phase
        if (loadId != state.loadId || phase !is Playing || phase.firstFrame) return PlaybackStep(state)
        // A clip that will gray at its end gets its last frame ready while it plays (2026-11-27).
        val gray = grayFrame(state)?.let { listOf(OverlayCommand.GrayPrepare(it)) }.orEmpty()
        return PlaybackStep(
            state.copy(phase = Playing(firstFrame = true)),
            overlays = listOf(OverlayCommand.Thumb(state.media?.thumbnailPath, visible = false, fadeMs = PlaybackConfig.THUMB_FADE_MS)) + gray,
            events = listOf(Evt("clip_first_frame", "clip" to state.cue?.clipId, "ms" to nowMs - state.cuedAtMs)),
        )
    }

    /** The video whose last frame grays when the clip holds, or null for a loop or a clip that holds in colour. */
    private fun grayFrame(state: PlaybackState): String? {
        val cue = state.cue ?: return null
        return if (!cue.loop && cue.grayAtEnd) state.media?.videoPath else null
    }

    private fun completed(state: PlaybackState, viaError: Boolean, nowMs: Long): PlaybackStep {
        if (state.phase !is Playing) return PlaybackStep(state)
        val cue = state.cue ?: return PlaybackStep(state)
        if (cue.loop) {
            if (!viaError) return PlaybackStep(state, listOf(VideoCommand.SeekTo(0L), VideoCommand.Play))
            // The pipeline was torn down (D-07): load the same clip again; the thumbnail stays hidden.
            val video = state.media?.videoPath ?: return PlaybackStep(state)
            val loadId = state.loadId + 1
            return PlaybackStep(
                state.copy(phase = Preparing(nowMs + PlaybackConfig.PREPARE_TIMEOUT_MS), loadId = loadId, reloading = true),
                listOf(VideoCommand.Load(video, loadId)),
            )
        }
        val thumb = if (viaError) listOf(OverlayCommand.Thumb(state.media?.thumbnailPath, visible = true, fadeMs = 0L)) else emptyList()
        // It stops on its last frame, which turns slowly gray (2026-11-27); the win's epilogue holds in colour.
        val gray = grayFrame(state)
        val fade = if (gray != null) listOf(OverlayCommand.GrayPrepare(gray), OverlayCommand.GrayFade(PlaybackConfig.GRAY_FADE_MS)) else emptyList()
        return PlaybackStep(
            state.copy(phase = Holding(viaError)),
            overlays = thumb + fade,
            events = listOf(Evt("clip_held", "clip" to cue.clipId, "via" to if (viaError) "error" else "callback", "gray" to if (gray != null) "on" else "off")),
        )
    }

    private fun error(state: PlaybackState, loadId: Int, nowMs: Long): PlaybackStep {
        if (loadId != state.loadId) return PlaybackStep(state)
        return when (state.phase) {
            is Preparing -> fail(state, FailReason.ERROR)
            is Playing -> completed(state, viaError = true, nowMs = nowMs)
            else -> PlaybackStep(state)
        }
    }

    private fun looped(state: PlaybackState, input: PlaybackInput.LoopRestarted): PlaybackStep {
        // A replayed clip (2026-11-27) restarts the same way; it logged clip_replayed, so only a loop logs this.
        if (input.loadId != state.loadId || state.phase !is Playing || state.cue?.loop != true) return PlaybackStep(state)
        return PlaybackStep(state, events = listOf(Evt("clip_looped", "clip" to state.cue?.clipId, "gap_ms" to input.gapMs)))
    }

    private fun tick(state: PlaybackState, nowMs: Long): PlaybackStep {
        val phase = state.phase
        return if (!state.paused && phase is Preparing && nowMs > phase.deadlineMs) fail(state, FailReason.TIMEOUT) else PlaybackStep(state)
    }

    private fun fail(state: PlaybackState, reason: FailReason): PlaybackStep {
        // The thumbnail is normally still up; a failed loop reload brings it back.
        val overlays = if (state.reloading) listOf(OverlayCommand.Thumb(state.media?.thumbnailPath, visible = true, fadeMs = 0L)) else emptyList()
        return PlaybackStep(
            state.copy(phase = Failed(reason), reloading = false, playDeferred = false),
            overlays = overlays,
            events = listOf(Evt("clip_failed", "clip" to state.cue?.clipId, "reason" to reason.name)),
        )
    }

    private fun pause(state: PlaybackState, reason: String): PlaybackStep {
        if (state.paused) return PlaybackStep(state)
        val paused = state.copy(paused = true)
        val event = listOf(Evt("video_paused", "reason" to reason))
        return when (state.phase) {
            is Playing -> PlaybackStep(paused, listOf(VideoCommand.Pause), events = event)
            is Preparing -> PlaybackStep(paused, events = event)
            else -> PlaybackStep(paused)
        }
    }

    private fun resume(state: PlaybackState, nowMs: Long): PlaybackStep {
        if (!state.paused) return PlaybackStep(state)
        val resumed = state.copy(paused = false, playDeferred = false)
        val event = listOf(Evt("video_resumed"))
        return when {
            state.playDeferred -> PlaybackStep(resumed, listOf(VideoCommand.Play), events = event)
            state.phase is Playing -> PlaybackStep(resumed, listOf(VideoCommand.Resume), events = event)
            // A pause freezes the prepare timeout; it restarts from the resume.
            state.phase is Preparing ->
                PlaybackStep(resumed.copy(phase = Preparing(nowMs + PlaybackConfig.PREPARE_TIMEOUT_MS)), events = event)
            else -> PlaybackStep(resumed)
        }
    }
}
