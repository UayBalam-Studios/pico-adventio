package com.uaybalam.adventio.data.video

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.os.Handler
import android.os.Looper
import com.pico.spatial.core.ecs.video.CypressMediaPlayer
import com.pico.spatial.core.ecs.video.CypressMediaPlayerCallback
import com.pico.spatial.core.ecs.video.CypressMediaPlayerErrorCode
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [VideoBackend] over the one CypressMediaPlayer of the theater (TECH-07). Player calls stay on Main;
 * callbacks are posted to Main and never call reset() inline. While a clip plays, the position is polled
 * every POSITION_POLL_MS: the first frame is the first position > 0, a loop restart is a small position
 * after SeekTo(0), and a position that stops at the clip's end for END_STALL_MS counts as completion when
 * no `onCompleted` arrives (seen on the emulator, where the audio sink doesn't drain; Phase 1 probe).
 */
class CypressVideoBackend(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) : VideoBackend {
    /** The video panel binds this player through its VideoPlayerComponent. */
    val player = CypressMediaPlayer()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _events = MutableSharedFlow<VideoBackendEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<VideoBackendEvent> = _events.asSharedFlow()

    private var loadId = 0
    private var hasSource = false
    private var released = false
    private var volume = VideoConfig.CLIP_VOLUME
    private var durationMs = 0L
    private var pollJob: Job? = null
    private var awaitingFirstFrame = false
    private var awaitingLoopRestart = false
    private var completedAtMs: Long? = null

    /** The current play-through has reported its end (by callback, error or stall); later reports are dropped. */
    private var endReported = false

    private val callback =
        object : CypressMediaPlayerCallback {
            override fun onPrepared() =
                onMain {
                    player.setVolume(volume)
                    durationMs = player.getDuration()
                    _events.tryEmit(VideoBackendEvent.Prepared(loadId, durationMs))
                }

            override fun onCompleted() =
                onMain {
                    // A callback that arrives after the stall report and the loop restart must not end the clip again.
                    if (endReported || (durationMs > 0 && !atEnd(player.getCurrentPosition()))) return@onMain
                    reportEnd(via = END_CALLBACK) { VideoBackendEvent.Completed(it, viaError = false) }
                }

            override fun onError(error: CypressMediaPlayerErrorCode) =
                onMain {
                    CyLog.evt("video_error", "code" to error.name, "load" to loadId)
                    if (endReported) return@onMain
                    reportEnd(via = END_ERROR) { VideoBackendEvent.Error(it, error.ordinal) }
                }

            override fun onStarted() {}

            override fun onPaused() {}

            override fun onStopped() {}

            override fun onSeekToCompleted() {}

            override fun onVideoSizeChanged(width: Int, height: Int) =
                onMain { CyLog.evt("video_size", "w" to width, "h" to height, "load" to loadId) }
        }

    init {
        if (player.valid) player.registerCypressMediaPlayerCallback(callback)
    }

    override fun load(source: ClipSource, loadId: Int) {
        this.loadId = loadId
        stopPolling()
        awaitingFirstFrame = false
        awaitingLoopRestart = false
        completedAtMs = null
        durationMs = 0L
        endReported = false
        if (released || !player.valid) {
            _events.tryEmit(VideoBackendEvent.Error(loadId, VideoBackend.ERROR_PLAYER))
            return
        }
        if (hasSource) player.reset()
        hasSource = true
        scope.launch {
            val ok =
                when (source) {
                    is ClipSource.AssetFd -> {
                        val afd = withContext(Dispatchers.IO) { runCatching { context.assets.openFd(source.assetPath) }.getOrNull() }
                        when {
                            afd == null -> false
                            this@CypressVideoBackend.loadId != loadId -> {
                                afd.close()
                                return@launch
                            }
                            else -> afd.use(::setSource)
                        }
                    }
                    is ClipSource.CachedFile -> runCatching { player.setDataSource(source.file.absolutePath) }.getOrDefault(false)
                    is ClipSource.AssetUri -> false
                }
            if (this@CypressVideoBackend.loadId != loadId) return@launch
            when {
                !ok -> _events.tryEmit(VideoBackendEvent.Error(loadId, VideoBackend.ERROR_SOURCE))
                !player.prepareAsync() -> _events.tryEmit(VideoBackendEvent.Error(loadId, VideoBackend.ERROR_PREPARE))
            }
        }
    }

    private fun setSource(afd: AssetFileDescriptor): Boolean = runCatching { player.setDataSource(afd) }.getOrDefault(false)

    override fun play() {
        if (released || !player.valid) return
        player.play()
        endReported = false
        if (!awaitingLoopRestart) awaitingFirstFrame = true
        startPolling()
    }

    override fun pause() {
        if (released || !player.valid) return
        player.pause()
        stopPolling()
    }

    override fun resume() {
        if (released || !player.valid) return
        player.resume()
        startPolling()
    }

    override fun seekTo(positionMs: Long) {
        if (released || !player.valid) return
        if (positionMs == 0L && completedAtMs != null) awaitingLoopRestart = true
        endReported = false
        player.seekTo(positionMs)
    }

    override fun setVolume(volume: Float) {
        this.volume = if (VideoConfig.CLIP_AUDIO) volume else VideoConfig.CLIP_VOLUME
        if (!released && player.valid) player.setVolume(this.volume)
    }

    override fun positionMs(): Long = if (!released && player.valid) player.getCurrentPosition() else -1L

    override fun release() {
        if (released) return
        released = true
        stopPolling()
        if (player.valid) {
            player.unregisterCypressMediaPlayerCallback()
            player.close()
        }
    }

    private fun startPolling() {
        stopPolling()
        val id = loadId
        pollJob =
            scope.launch {
                var lastPosition = -1L
                var stalledSinceMs: Long? = null
                while (isActive && id == loadId) {
                    delay(VideoConfig.POSITION_POLL_MS)
                    val position = player.getCurrentPosition()
                    if (awaitingLoopRestart) {
                        // Right after the seek the position may still read the clip's end; wait for a small value.
                        if (position in 1..LOOP_RESTART_WINDOW_MS) {
                            awaitingLoopRestart = false
                            completedAtMs?.let { _events.tryEmit(VideoBackendEvent.LoopGap(id, clock() - it)) }
                            completedAtMs = null
                        }
                    } else if (awaitingFirstFrame && position > 0) {
                        awaitingFirstFrame = false
                        _events.tryEmit(VideoBackendEvent.FirstFrame(id))
                    }
                    val since = stalledSinceMs
                    if (endReported || awaitingLoopRestart || !atEnd(position)) {
                        stalledSinceMs = null
                    } else if (position != lastPosition || since == null) {
                        stalledSinceMs = clock()
                    } else if (clock() - since >= VideoConfig.END_STALL_MS) {
                        // The clip ended when the position stopped, so the loop gap counts the stall wait too.
                        reportEnd(via = END_STALL, endedAtMs = since) { VideoBackendEvent.Completed(it, viaError = false, viaStall = true) }
                        return@launch
                    }
                    lastPosition = position
                }
            }
    }

    private fun atEnd(position: Long): Boolean = durationMs > 0 && position >= durationMs - VideoConfig.END_EPSILON_MS

    private inline fun reportEnd(
        via: String,
        endedAtMs: Long = clock(),
        event: (Int) -> VideoBackendEvent,
    ) {
        endReported = true
        completedAtMs = endedAtMs
        stopPolling()
        CyLog.evt("video_end", "via" to via, "load" to loadId)
        _events.tryEmit(event(loadId))
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun onMain(block: () -> Unit) {
        mainHandler.post { if (!released) block() }
    }

    private companion object {
        const val LOOP_RESTART_WINDOW_MS = 1_500L
        const val END_CALLBACK = "callback"
        const val END_ERROR = "error"
        const val END_STALL = "stall"
    }
}
