package com.uaybalam.adventio.ui.windows.theater

import android.content.Context
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.video.ClipMedia
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.domain.ClipController
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ecs.ProbeResult
import com.uaybalam.adventio.ecs.PropProbe
import com.uaybalam.adventio.ecs.VideoPanel
import com.uaybalam.adventio.ecs.VideoPanelAssembler
import com.uaybalam.adventio.ecs.VideoProbe
import com.uaybalam.adventio.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The window-scoped playback objects: one player, one video panel and the props (SP-04, SP-05). It lives as
 * long as the theater window's composition; [dispose] releases the player.
 */
class TheaterSession(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    private val context: Context get() = container.app
    private val backend = container.createVideoBackend(scope)
    private val clipController = ClipController(backend, scope, container.clock) { path -> ClipSource.AssetFd(path) }
    private var panel: VideoPanel? = null
    private var storyActive = false
    private var activeStoryId: String? = null

    val overlay: StateFlow<ScreenOverlayState> = clipController.overlay
    var metersPerDp: Float = 0f
        private set
    var propsPlaced: Int = 0
        private set
    val clipId: String? get() = clipController.currentClipId
    val clipState: String get() = clipController.phaseName
    val clipPositionMs: Long get() = backend.positionMs()

    @MainThread
    suspend fun onSpatialViewReady(content: SpatialViewContent, metersPerDp: Float) {
        this.metersPerDp = metersPerDp
        val player = (backend as? CypressVideoBackend)?.player
        if (player != null) {
            panel =
                VideoPanelAssembler.create(player, TheaterGeometry.videoPanel(metersPerDp, TheaterConfig.SCALE))?.also {
                    it.show(storyActive)
                    content.addEntity(it.entity)
                }
        }
        if (container.debugHooks.enabled) propsPlaced = PropProbe.place(content, metersPerDp, TheaterConfig.SCALE)
    }

    @MainThread
    fun startStory(storyId: String) {
        storyActive = true
        activeStoryId = storyId
        panel?.show(true)
        cueIntro(storyId)
    }

    @MainThread
    fun endStory() {
        storyActive = false
        activeStoryId = null
        clipController.detach()
        backend.pause()
        panel?.show(false)
    }

    fun pause(reason: String) = clipController.pause(reason)

    fun resume(reason: String) = clipController.resume(reason)

    fun setVolume(volume: Float) = clipController.setVolume(volume)

    /** Runs the playback probe on the theater's own player, then brings the intro back. */
    suspend fun runProbe(onStatus: (String) -> Unit): List<ProbeResult> {
        clipController.detach()
        val results = VideoProbe(context, backend, container.clock).run(onStatus)
        activeStoryId?.let(::cueIntro)
        return results
    }

    fun dispose() {
        clipController.stop()
    }

    private fun cueIntro(storyId: String) {
        scope.launch {
            val media = resolve(storyId, "intro")
            if (activeStoryId == storyId) clipController.cue(ClipCue("$storyId/intro", loop = true), media)
        }
    }

    /** Phase 1 lookup of a story clip in assets; Phase 2 replaces it with ClipLibrary (FR-16). */
    private suspend fun resolve(folder: String, name: String): ClipMedia =
        withContext(Dispatchers.IO) {
            val files = runCatching { context.assets.list("video/$folder")?.toSet() }.getOrNull().orEmpty()
            val video = listOf("$name.mp4", "$name.mov", "PH_$name.mp4").firstOrNull { it in files }
            val thumbnail = listOf("$name.jpg", "PH_$name.jpg").firstOrNull { it in files }
            ClipMedia(video?.let { "video/$folder/$it" }, thumbnail?.let { "video/$folder/$it" })
        }
}
