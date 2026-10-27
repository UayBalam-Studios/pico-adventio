package com.uaybalam.adventio.ui.windows.theater

import android.content.Context
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.theme.UiTheme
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
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The window-scoped playback objects: one player, one video panel and the props (SP-04, SP-05): the lobby's set
 * on the setup screens, the story's while one runs. It lives as long as the theater window's composition; the
 * run itself lives in the StoryDirector. [dispose] releases the player and the props. It also keeps the props'
 * swing (2026-10-22): wanted by the story's moment ([swing]), frozen by the run's pause, still with Reduce Motion.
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
    private var pendingProps: PropSet? = null
    private var lobby: PropSet? = null
    private var swing = SwingState()
    private var theme = UiTheme.LOBBY

    init {
        scope.launch {
            container.settingsRepository.settings.map { it.reduceMotion }.distinctUntilChanged().collect { reduce ->
                updateSwing(swing.copy(reduceMotion = reduce))
            }
        }
    }

    /** A set to place: [key] is `lobby` or `story:<id>`, [set] what `props_placed` logs. */
    private data class PropSet(val key: String, val set: String, val props: List<PropRef>, val catalog: PropCatalog, val runId: String?)

    val overlay: StateFlow<ScreenOverlayState> = clipController.overlay
    var metersPerDp: Float = 0f
        private set

    /** An empty entity at the window SpatialView's origin, from which the room Stage measures where the window stands. */
    var anchor: Entity? = null
        private set
    val propsPlaced: Int get() = props?.placedCount ?: 0

    /** `dump_state`'s swing: moving or still, paused, and how many swinging parts stand. */
    val swingSummary: String get() = listOfNotNull(if (swing.moving) "moving" else "still", "paused".takeIf { swing.paused }, "${props?.swingCount ?: 0}").joinToString(",")

    /** `dump_state`'s swing tweens per swinging part: the current controller and the one before. */
    val swingControllers: String? get() = props?.swingControllers

    /** `dump_state`'s prop effects (2026-10-26): emitting or not, and how many placed copies have one. */
    val effectSummary: String? get() = props?.effectSummary
    val clipState: String get() = clipController.phaseName
    val clipPositionMs: Long get() = backend.positionMs()

    @MainThread
    fun onSpatialViewReady(content: SpatialViewContent, metersPerDp: Float) {
        this.metersPerDp = metersPerDp
        anchor = Entity().also {
            it.setName(ANCHOR_NAME)
            content.addEntity(it)
        }
        val player = (backend as? CypressVideoBackend)?.player
        if (player != null) {
            panel =
                VideoPanelAssembler.create(player, TheaterGeometry.videoPanel(metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ()))?.also {
                    it.show(storyMode)
                    content.addEntity(it.entity)
                }
            if (theme != UiTheme.LOBBY) applyTheme()
        }
        props = PropRenderer(content, context.assets, scope, container.clock).also { it.setSwing(swing) }
        pendingProps?.let { placeProps(it) }
        pendingProps = null
    }

    /** The lobby's props (`content/lobby.json`): they stand around the screen whenever no story runs. */
    @MainThread
    fun setLobby(props: List<PropRef>, catalog: PropCatalog) {
        val set = PropSet(LOBBY_KEY, LOBBY_KEY, props, catalog, null)
        lobby = set
        if (!storyMode) placeProps(set)
    }

    /** Story mode (one-window design): the panel shows and the story's props replace the lobby's. */
    @MainThread
    fun enterStory(story: Story, catalog: PropCatalog, runId: String?) {
        storyMode = true
        panel?.show(true)
        placeProps(PropSet("$STORY_SET:${story.id}", STORY_SET, story.props, catalog, runId))
    }

    /** Back to setup: the clip stops, the panel hides and the lobby's props replace the story's. */
    @MainThread
    fun leaveStory() {
        storyMode = false
        pendingProps = null
        clipController.detach()
        backend.pause()
        panel?.show(false)
        updateSwing(SwingState(reduceMotion = swing.reduceMotion))
        props?.clear()
        lobby?.let { placeProps(it) }
    }

    @MainThread
    fun cue(cue: ClipCue, asset: ClipAsset) = clipController.cue(cue, ClipMedia(asset.video, asset.thumbnail))

    /** The UI theme on screen (2026-10-23): the video panel rounds its corners like the theme's screen. */
    @MainThread
    fun setTheme(theme: UiTheme) {
        if (theme == this.theme) return
        this.theme = theme
        applyTheme()
    }

    private fun applyTheme() {
        val panel = panel ?: return
        val cornerM = TheaterGeometry.videoPanel(metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ(), theme.screenCornerDp).cornerRadiusM
        val ok = panel.setCorner(cornerM)
        CyLog.evt("video_panel_corner", "theme" to theme.name, "corner_dp" to theme.screenCornerDp, "ok" to ok)
    }

    /** Whether the story's moment wants its swinging props to move (StoryDirector, 2026-10-22). */
    @MainThread
    fun swing(wanted: Boolean) = updateSwing(swing.copy(wanted = wanted))

    fun pause(reason: String) {
        clipController.pause(reason)
        updateSwing(swing.copy(paused = true))
    }

    fun resume(reason: String) {
        clipController.resume(reason)
        updateSwing(swing.copy(paused = false))
    }

    /** Runs the playback probe on the theater's own player (debug, DBG `probe`). */
    suspend fun runProbe(onStatus: (String) -> Unit): List<ProbeResult> {
        clipController.detach()
        return VideoProbe(context, backend, container.clock).run(onStatus)
    }

    fun dispose() {
        clipController.stop()
        props?.dispose()
    }

    private fun updateSwing(next: SwingState) {
        swing = next
        props?.setSwing(next)
    }

    private fun placeProps(set: PropSet) {
        val renderer = props
        if (renderer == null) {
            pendingProps = set
        } else {
            renderer.place(set.key, set.set, set.props, set.catalog, metersPerDp, set.runId)
        }
    }

    private companion object {
        const val LOBBY_KEY = "lobby"
        const val STORY_SET = "story"
        const val ANCHOR_NAME = "theater_anchor"
    }
}
