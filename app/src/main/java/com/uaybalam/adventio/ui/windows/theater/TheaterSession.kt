package com.uaybalam.adventio.ui.windows.theater

import android.content.Context
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.video.ClipMedia
import com.uaybalam.adventio.data.video.ClipAsset
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.domain.ClipController
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ecs.ProbeResult
import com.uaybalam.adventio.ecs.PropRenderer
import com.uaybalam.adventio.ecs.VideoPanel
import com.uaybalam.adventio.ecs.VideoPanelAssembler
import com.uaybalam.adventio.ecs.VideoProbe
import com.uaybalam.adventio.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * The window-scoped playback objects: one player, one video panel and the props (SP-04, SP-05). It lives as
 * long as the theater window's composition; the run itself lives in the StoryDirector. [dispose] releases
 * the player and the props.
 */
class TheaterSession(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    private val context: Context get() = container.app
    private val backend = container.createVideoBackend(scope)
    private val clipController = ClipController(backend, scope, container.clock) { path -> ClipSource.AssetFd(path) }
    private var panel: VideoPanel? = null
    private var props: PropRenderer? = null
    private var storyMode = false
    private var pendingProps: PendingProps? = null

    private data class PendingProps(val story: Story, val catalog: PropCatalog, val runId: String?)

    val overlay: StateFlow<ScreenOverlayState> = clipController.overlay
    var metersPerDp: Float = 0f
        private set
    val propsPlaced: Int get() = props?.placedCount ?: 0
    val clipState: String get() = clipController.phaseName
    val clipPositionMs: Long get() = backend.positionMs()

    @MainThread
    fun onSpatialViewReady(content: SpatialViewContent, metersPerDp: Float) {
        this.metersPerDp = metersPerDp
        val player = (backend as? CypressVideoBackend)?.player
        if (player != null) {
            panel =
                VideoPanelAssembler.create(player, TheaterGeometry.videoPanel(metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ()))?.also {
                    it.show(storyMode)
                    content.addEntity(it.entity)
                }
        }
        props = PropRenderer(content, context.assets, scope, container.clock)
        pendingProps?.let { placeProps(it.story, it.catalog, it.runId) }
        pendingProps = null
    }

    /** Story mode (one-window design): the panel shows and the story's props stand around the screen. */
    @MainThread
    fun enterStory(story: Story, catalog: PropCatalog, runId: String?) {
        storyMode = true
        panel?.show(true)
        placeProps(story, catalog, runId)
    }

    /** Back to setup: the clip stops, the panel hides and the props go away. */
    @MainThread
    fun leaveStory() {
        storyMode = false
        pendingProps = null
        clipController.detach()
        backend.pause()
        panel?.show(false)
        props?.clear()
    }

    @MainThread
    fun cue(cue: ClipCue, asset: ClipAsset) = clipController.cue(cue, ClipMedia(asset.video, asset.thumbnail))

    fun pause(reason: String) = clipController.pause(reason)

    fun resume(reason: String) = clipController.resume(reason)

    /** Runs the playback probe on the theater's own player (debug, DBG `probe`). */
    suspend fun runProbe(onStatus: (String) -> Unit): List<ProbeResult> {
        clipController.detach()
        return VideoProbe(context, backend, container.clock).run(onStatus)
    }

    fun dispose() {
        clipController.stop()
        props?.dispose()
    }

    private fun placeProps(story: Story, catalog: PropCatalog, runId: String?) {
        val renderer = props
        if (renderer == null) {
            pendingProps = PendingProps(story, catalog, runId)
        } else {
            renderer.place(story, catalog, metersPerDp, runId)
        }
    }
}
