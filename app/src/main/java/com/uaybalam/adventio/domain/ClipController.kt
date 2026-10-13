package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.video.ClipMedia
import com.uaybalam.adventio.core.video.ClipPlayback
import com.uaybalam.adventio.core.video.FailReason
import com.uaybalam.adventio.core.video.OverlayCommand
import com.uaybalam.adventio.core.video.PlaybackInput
import com.uaybalam.adventio.core.video.PlaybackPhase
import com.uaybalam.adventio.core.video.PlaybackState
import com.uaybalam.adventio.core.video.VideoCommand
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.data.video.VideoBackendEvent
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the screen region draws over the video panel (UI-08). */
data class ScreenOverlayState(
    val thumbnailPath: String? = null,
    val thumbVisible: Boolean = false,
    val thumbFadeMs: Long = 0L,
    val blackAlpha: Float = 0f,
    val blackFadeMs: Long = 0L,
    val missingClipId: String? = null,
)

/** Runs [ClipPlayback] on Main over a [VideoBackend] and exposes the overlay state (FR-17, TECH-11). */
class ClipController(
    private val backend: VideoBackend,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sourceFor: (String) -> ClipSource,
) {
    private var state = PlaybackState()
    private val pending = ArrayDeque<PlaybackInput>()
    private var applying = false
    private var tickJob: Job? = null

    private val _overlay = MutableStateFlow(ScreenOverlayState())
    val overlay: StateFlow<ScreenOverlayState> = _overlay.asStateFlow()

    val currentClipId: String? get() = state.cue?.clipId
    val phaseName: String get() = state.phase::class.simpleName ?: "-"

    init {
        scope.launch { backend.events.collect { submit(it.toInput()) } }
    }

    fun cue(cue: ClipCue, media: ClipMedia) {
        CyLog.evt("clip_cued", "clip" to cue.clipId, "loop" to cue.loop)
        submit(PlaybackInput.Cue(cue, media))
    }

    fun pause(reason: String) = submit(PlaybackInput.Pause(reason))

    fun resume(reason: String) = submit(PlaybackInput.Resume(reason))

    fun setVolume(volume: Float) = backend.setVolume(volume)

    /** Forgets the current clip without touching the player, so the probe can borrow it. */
    fun detach() {
        tickJob?.cancel()
        state = PlaybackState(loadId = state.loadId + 1)
        _overlay.value = ScreenOverlayState()
    }

    /** Releases the player; the controller is done after this. */
    fun stop() = submit(PlaybackInput.Stop)

    private fun submit(input: PlaybackInput) {
        pending.addLast(input)
        if (applying) return
        applying = true
        try {
            while (pending.isNotEmpty()) apply(pending.removeFirst())
        } finally {
            applying = false
        }
    }

    private fun apply(input: PlaybackInput) {
        val step = ClipPlayback.reduce(state, input, clock())
        state = step.state
        if (input is PlaybackInput.Cue) {
            val missing = (state.phase as? PlaybackPhase.Failed)?.reason == FailReason.MISSING
            _overlay.update { it.copy(missingClipId = if (missing) input.cue.clipId else null) }
        }
        step.commands.forEach(::execute)
        step.overlays.forEach(::applyOverlay)
        step.events.forEach(CyLog::evt)
        scheduleTick()
    }

    private fun execute(command: VideoCommand) {
        when (command) {
            is VideoCommand.Load -> backend.load(sourceFor(command.videoPath), command.loadId)
            VideoCommand.Play -> backend.play()
            VideoCommand.Pause -> backend.pause()
            VideoCommand.Resume -> backend.resume()
            is VideoCommand.SeekTo -> backend.seekTo(command.positionMs)
            VideoCommand.Release -> backend.release()
        }
    }

    private fun applyOverlay(command: OverlayCommand) {
        when (command) {
            is OverlayCommand.Thumb ->
                _overlay.update { it.copy(thumbnailPath = command.thumbnailPath, thumbVisible = command.visible, thumbFadeMs = command.fadeMs) }
            is OverlayCommand.Black -> _overlay.update { it.copy(blackAlpha = command.alpha, blackFadeMs = command.fadeMs) }
        }
    }

    private fun scheduleTick() {
        tickJob?.cancel()
        val phase = state.phase
        if (phase is PlaybackPhase.Preparing && !state.paused) {
            tickJob =
                scope.launch {
                    delay((phase.deadlineMs - clock()).coerceAtLeast(0L) + 1L)
                    submit(PlaybackInput.Tick)
                }
        }
    }

    private fun VideoBackendEvent.toInput(): PlaybackInput =
        when (this) {
            is VideoBackendEvent.Prepared -> PlaybackInput.Prepared(loadId, durationMs)
            is VideoBackendEvent.FirstFrame -> PlaybackInput.FirstFrame(loadId)
            is VideoBackendEvent.Completed -> PlaybackInput.Completed(loadId, viaError)
            is VideoBackendEvent.Error -> PlaybackInput.Error(loadId, code)
            is VideoBackendEvent.LoopGap -> PlaybackInput.LoopRestarted(loadId, gapMs)
        }
}
