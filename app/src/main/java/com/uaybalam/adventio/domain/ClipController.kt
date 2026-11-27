package com.uaybalam.adventio.domain

import androidx.compose.ui.graphics.ImageBitmap
import com.uaybalam.adventio.config.VideoConfig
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
import com.uaybalam.adventio.data.video.LastFrames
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

/**
 * What the screen region draws over the video panel (UI-08). [grayFrame] is the held clip's last frame, whose grayscale
 * copy fades in over it as [grayProgress] goes from 0 to 1 (2026-11-27).
 */
data class ScreenOverlayState(
    val thumbnailPath: String? = null,
    val thumbVisible: Boolean = false,
    val thumbFadeMs: Long = 0L,
    val blackAlpha: Float = 0f,
    val blackFadeMs: Long = 0L,
    val missingClipId: String? = null,
    val grayFrame: ImageBitmap? = null,
    val grayProgress: Float = 0f,
)

/**
 * Runs [ClipPlayback] on Main over a [VideoBackend] and exposes the overlay state (FR-17, TECH-11). It also runs a held
 * clip's gray (2026-11-27): it loads the clip's last frame through [lastFrames] and steps the fade, which stands still
 * while the clip is paused (the run's pause, a minimized window).
 */
class ClipController(
    private val backend: VideoBackend,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val lastFrames: LastFrames,
    private val sourceFor: (String) -> ClipSource,
) {
    private var state = PlaybackState()
    private val pending = ArrayDeque<PlaybackInput>()
    private var applying = false
    private var tickJob: Job? = null
    private var grayPath: String? = null
    private var grayClipId: String? = null
    private var grayFadeMs: Long? = null
    private var grayLoad: Job? = null
    private var grayFade: Job? = null

    private val _overlay = MutableStateFlow(ScreenOverlayState())
    val overlay: StateFlow<ScreenOverlayState> = _overlay.asStateFlow()

    val currentClipId: String? get() = state.cue?.clipId
    val phaseName: String get() = state.phase::class.simpleName ?: "-"

    /** `dump_state`'s gray: the fade's progress, then whether the last frame is ready, loading or not asked for. */
    val graySummary: String
        get() {
            val frame = if (_overlay.value.grayFrame != null) "ready" else if (grayPath != null) "loading" else "none"
            return "%.2f,%s".format(java.util.Locale.ROOT, _overlay.value.grayProgress, frame)
        }

    init {
        scope.launch { backend.events.collect { submit(it.toInput()) } }
    }

    fun cue(cue: ClipCue, media: ClipMedia) = submit(PlaybackInput.Cue(cue, media))

    fun pause(reason: String) = submit(PlaybackInput.Pause(reason))

    fun resume(reason: String) = submit(PlaybackInput.Resume(reason))

    /** Forgets the current clip without touching the player, so the probe can borrow it. */
    fun detach() {
        tickJob?.cancel()
        clearGray(log = false)
        state = PlaybackState(loadId = state.loadId + 1)
        _overlay.value = ScreenOverlayState()
    }

    /** Releases the player; the controller is done after this. */
    fun stop() {
        clearGray(log = false)
        submit(PlaybackInput.Stop)
    }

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
            is OverlayCommand.GrayPrepare -> prepareGray(command.videoPath)
            is OverlayCommand.GrayFade -> {
                grayFadeMs = command.fadeMs
                startGrayFade()
            }
            OverlayCommand.GrayClear -> clearGray(log = true)
        }
    }

    /** Loads the clip's last frame once; a kept one is there at once. The fade starts when it's ready, if it's asked for. */
    private fun prepareGray(videoPath: String) {
        if (videoPath == grayPath) return
        clearGray(log = false)
        grayPath = videoPath
        grayClipId = state.cue?.clipId
        val kept = lastFrames.kept(videoPath)
        if (kept != null) {
            grayReady(kept, cached = true)
            return
        }
        grayLoad =
            scope.launch {
                val frame = lastFrames.load(videoPath)
                if (grayPath != videoPath) return@launch
                if (frame == null) {
                    CyLog.evt("clip_gray", "clip" to grayClipId, "state" to "failed")
                } else {
                    grayReady(frame, cached = false)
                }
            }
    }

    private fun grayReady(frame: ImageBitmap, cached: Boolean) {
        _overlay.update { it.copy(grayFrame = frame, grayProgress = 0f) }
        CyLog.evt("clip_gray", "clip" to grayClipId, "state" to "ready", "cached" to cached)
        startGrayFade()
    }

    /** Steps the gray in real time, standing still while the clip is paused, until the frame is fully gray. */
    private fun startGrayFade() {
        val fadeMs = grayFadeMs ?: return
        if (_overlay.value.grayFrame == null || grayFade?.isActive == true || _overlay.value.grayProgress >= 1f) return
        CyLog.evt("clip_gray", "clip" to grayClipId, "state" to "fading", "ms" to fadeMs)
        grayFade =
            scope.launch {
                var last = clock()
                while (_overlay.value.grayProgress < 1f) {
                    delay(VideoConfig.GRAY_STEP_MS)
                    val now = clock()
                    val step = if (state.paused) 0f else (now - last).toFloat() / fadeMs
                    last = now
                    _overlay.update { it.copy(grayProgress = (it.grayProgress + step).coerceAtMost(1f)) }
                }
                CyLog.evt("clip_gray", "clip" to grayClipId, "state" to "full")
            }
    }

    private fun clearGray(log: Boolean) {
        grayLoad?.cancel()
        grayFade?.cancel()
        val had = grayPath != null
        if (log && had) CyLog.evt("clip_gray", "clip" to grayClipId, "state" to "cleared")
        grayPath = null
        grayClipId = null
        grayFadeMs = null
        _overlay.update { it.copy(grayFrame = null, grayProgress = 0f) }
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
