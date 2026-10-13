package com.uaybalam.adventio.data.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Decodes nothing: every load reports Prepared and never a first frame, so thumbnails stay up (FR-18, D-07). */
class PosterVideoBackend(private val scope: CoroutineScope) : VideoBackend {
    private val _events = MutableSharedFlow<VideoBackendEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<VideoBackendEvent> = _events.asSharedFlow()

    override fun load(source: ClipSource, loadId: Int) {
        scope.launch { _events.emit(VideoBackendEvent.Prepared(loadId, durationMs = 0L)) }
    }

    override fun play() {}

    override fun pause() {}

    override fun resume() {}

    override fun seekTo(positionMs: Long) {}

    override fun setVolume(volume: Float) {}

    override fun positionMs(): Long = 0L

    override fun release() {}
}
