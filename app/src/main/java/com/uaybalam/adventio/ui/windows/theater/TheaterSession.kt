package com.uaybalam.adventio.ui.windows.theater

import android.content.Context
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.book.BookPlan
import com.uaybalam.adventio.core.book.BookView
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.room.StoryPropsSpace
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.core.video.ClipMedia
import com.uaybalam.adventio.data.video.ClipAsset
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.domain.ClipController
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ecs.ProbeResult
import com.uaybalam.adventio.ecs.PropHost
import com.uaybalam.adventio.ecs.PropLayout
import com.uaybalam.adventio.ecs.PropRenderer
import com.uaybalam.adventio.ecs.VideoPanel
import com.uaybalam.adventio.ecs.VideoPanelAssembler
import com.uaybalam.adventio.ecs.VideoProbe
import com.uaybalam.adventio.ecs.book.BookPageLayers
import com.uaybalam.adventio.ecs.book.BookPanels
import com.uaybalam.adventio.ecs.book.BookRenderer
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import com.uaybalam.adventio.ui.stages.room.RoomPropsSettings
import com.uaybalam.adventio.ui.stages.room.RoomSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The window-scoped playback objects: one player, one video panel and the props (SP-04, SP-05): the lobby's set
 * on the setup screens, the story's while one runs. It lives as long as the theater window's composition; the
 * run itself lives in the StoryDirector. [dispose] releases the player and the props. It also keeps the props'
 * swing (2026-10-22): wanted by the story's moment ([swing]), frozen by the run's pause, still with Reduce Motion;
 * and the story's creature (2026-10-29): its act from the StoryDirector ([creature]), frozen and kept still the same
 * way, shown only while the story's props stand in the room. The panel and the props follow the Screen size setting
 * (2026-11-07). The props' displays (2026-11-09: Nine's eye) are on by the run's moment ([display]), their zoom frozen
 * by the run's pause and held by Reduce Motion.
 */
class TheaterSession(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    private val context: Context get() = container.app
    private val backend = container.createVideoBackend(scope)
    private val clipController = ClipController(backend, scope, container.clock, container.lastFrames) { path -> ClipSource.AssetFd(path) }
    private var panel: VideoPanel? = null
    private var props: PropRenderer? = null
    private var storyMode = false
    private var pendingProps: PropSet? = null
    private var lobby: PropSet? = null
    private var storySet: PropSet? = null
    private var swing = SwingState()
    private var display = DisplayState()
    private var displayFallback = false
    private var bakedFire = false
    private var theme = UiTheme.LOBBY
    private var layout = TheaterLayout.of(container.settingsRepository.settings.value.screenSize)

    /** The running story's creature model (2026-10-29), and the creature it logged as skipped (no room). */
    private var creatureModel: String? = null
    private var creature = CreatureState()
    private var creatureSkipped: String? = null

    /** The run is paused, and a scene's mini-game holds the hidden screen's clip (2026-11-23): either keeps it paused. */
    private var runPaused = false
    private var clipHeld = false

    /**
     * The storybook (2026-11-16): the 3D book in the window's SpatialView, its pages on two attachment panels whose
     * state ([bookPanels]) and layers ([bookLayers]) live here, so the panels can compose before the book is built.
     */
    private var book: BookRenderer? = null
    private var bookView = BookView.COVER
    private var bookCurl = true
    private var reduceMotion = container.settingsRepository.settings.value.reduceMotion
    private val bookPanelState = MutableStateFlow(BookPanels())
    private val bookMovingState = MutableStateFlow(false)
    val bookLayers = BookPageLayers()
    val bookPanels: StateFlow<BookPanels> = bookPanelState.asStateFlow()
    val bookMoving: StateFlow<Boolean> = bookMovingState.asStateFlow()

    /** The room Stage (branch room-stage-props, 2026-10-26): the view model routes the story's props there or here. */
    private var room: RoomSession? = null
    private var storySpace = StoryPropsSpace.WINDOW
    private var roomSettings = RoomPropsSettings(RoomConfig.SCALE)

    init {
        scope.launch {
            container.settingsRepository.settings.map { it.reduceMotion }.distinctUntilChanged().collect { reduce ->
                reduceMotion = reduce
                book?.reduceMotion = reduce
                updateSwing(swing.copy(reduceMotion = reduce))
                updateDisplay(display.copy(reduceMotion = reduce))
                updateCreature(creature.copy(reduceMotion = reduce))
            }
        }
        scope.launch {
            container.settingsRepository.settings.map { it.screenSize }.distinctUntilChanged().collect { size -> setLayout(TheaterLayout.of(size)) }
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

    /** `dump_state`'s creature (2026-10-29): the room's, `skipped` while the story's props stand elsewhere. */
    val creatureSummary: String?
        get() {
            val model = creatureModel?.takeIf { storyMode } ?: return null
            return if (storySpace == StoryPropsSpace.ROOM) room?.creatureSummary ?: "$model,no_room" else "$model,skipped,${storySpace.name.lowercase()}"
        }

    /** `dump_state`'s prop effects (2026-10-26): emitting or not, and how many placed copies have one. */
    val effectSummary: String? get() = props?.effectSummary

    /** `dump_state`'s displays around the window (2026-11-09); the room's are RoomSession's. */
    val displaySummary: String? get() = props?.displaySummary
    val clipState: String get() = clipController.phaseName
    val clipGray: String get() = clipController.graySummary
    val clipPositionMs: Long get() = backend.positionMs()

    /** `dump_state`'s book: its view, moving or still, and curl or plain turns. */
    val bookSummary: String get() = book?.summary ?: "${bookView.name.lowercase()},unbuilt"

    @MainThread
    fun onSpatialViewReady(
        content: SpatialViewContent,
        metersPerDp: Float,
        attachments: SpatialViewAttachments?,
    ) {
        this.metersPerDp = metersPerDp
        anchor = Entity().also {
            it.setName(ANCHOR_NAME)
            content.addEntity(it)
        }
        val player = (backend as? CypressVideoBackend)?.player
        if (player != null) {
            panel =
                VideoPanelAssembler.create(player, TheaterGeometry.videoPanel(layout, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ()))?.also {
                    it.show(storyMode)
                    content.addEntity(it.entity)
                }
            if (theme != UiTheme.LOBBY) applyTheme()
        }
        props =
            PropRenderer(PropHost.Window(content), context.assets, scope, container.clock, container.objectSounds).also {
                it.setSwing(swing)
                it.setDisplay(display)
                it.forceDisplayFallback = displayFallback
            }
        pendingProps?.let { placeProps(it) }
        pendingProps = null
        book =
            BookRenderer(
                content = content,
                attachments = attachments,
                resources = context.resources,
                scope = scope,
                metersPerDp = metersPerDp,
                layout = layout,
                title = context.getString(R.string.app_name),
                subtitle = context.getString(R.string.book_cover_subtitle),
                layers = bookLayers,
                panelState = bookPanelState,
                movingState = bookMovingState,
            ).also {
                it.reduceMotion = reduceMotion
                it.curl = bookCurl
                it.jump(bookView)
                it.build()
            }
    }

    /** Where the book should be (the view model follows the lobby route): moved there, or put there at once ([jump]). */
    @MainThread
    fun showBook(
        view: BookView,
        jump: Boolean,
    ) {
        bookView = view
        val renderer = book ?: return
        if (jump) renderer.jump(view) else renderer.go(view)
    }

    /** Begin story: suspends until the book lies down (true), or its time ran out or there's no book (false). */
    @MainThread
    suspend fun layDownBook(): Boolean = book?.layDown() ?: false

    /** DBG `book_curl on|off`: page turns with the pages' snapshots, or as blank paper. */
    @MainThread
    fun setBookCurl(on: Boolean) {
        bookCurl = on
        book?.curl = on
        CyLog.evt("book_curl_set", "on" to on)
    }

    /** The lobby's props (`content/lobby.json`): they stand around the screen whenever no story runs. */
    @MainThread
    fun setLobby(props: List<PropRef>, catalog: PropCatalog) {
        val set = PropSet(LOBBY_KEY, LOBBY_KEY, props, catalog, null)
        lobby = set
        if (!storyMode) placeProps(set)
    }

    /** Story mode (one-window design): the panel shows and the story's props replace the lobby's, here or in the room. */
    @MainThread
    fun enterStory(story: Story, catalog: PropCatalog, runId: String?) {
        // From the lobby the screen fades in while the book slides away; a restart keeps it up.
        if (!storyMode) panel?.fade(scope, visible = true, ms = BookPlan.screenFadeMs(fadeIn = true, reduceMotion = reduceMotion))
        storyMode = true
        val set = PropSet("$STORY_SET:${story.id}", STORY_SET, story.props, catalog, runId)
        storySet = set
        creatureModel = story.creature?.model
        creatureSkipped = null
        placeStory(set)
        applyCreature()
    }

    /** Back to setup: the clip stops, the panel hides and the lobby's props replace the story's, which leave the room. */
    @MainThread
    fun leaveStory() {
        storyMode = false
        storySet = null
        pendingProps = null
        clipController.detach()
        // The kept last frames (2026-11-27) are only for the story's clips; the lobby doesn't hold them.
        container.lastFrames.clear()
        backend.pause()
        // The screen fades out before the book comes back up under it (BookRenderer's slide back waits as long).
        panel?.fade(scope, visible = false, ms = BookPlan.screenFadeMs(fadeIn = false, reduceMotion = reduceMotion))
        updateSwing(SwingState(reduceMotion = swing.reduceMotion))
        updateDisplay(DisplayState(reduceMotion = display.reduceMotion))
        creatureModel = null
        creature = CreatureState(reduceMotion = creature.reduceMotion)
        applyCreature()
        room?.clearProps()
        props?.clear()
        lobby?.let { placeProps(it) }
    }

    /**
     * Where the story's props stand (the view model's room state, branch room-stage-props): around the window, out of
     * sight while the room opens, or in [room]. A new room, or a new place, stands them again.
     */
    @MainThread
    fun route(
        space: StoryPropsSpace,
        room: RoomSession?,
        settings: RoomPropsSettings,
    ) {
        roomSettings = settings
        if (room !== this.room) {
            this.room?.clearProps()
            this.room?.setCreature(null, creature)
            room?.setSwing(swing)
            room?.setDisplay(display)
            room?.setDisplayFallback(displayFallback)
            room?.setCreatureBakedFire(bakedFire)
            this.room = room
        } else if (space == storySpace) {
            return
        }
        storySpace = space
        if (storyMode) storySet?.let { placeStory(it) }
        applyCreature()
    }

    /** Lays the room's props out again (DBG `room_scale`, `room_replace`); false when none stand there. */
    @MainThread
    fun replaceRoomProps(settings: RoomPropsSettings): Boolean {
        roomSettings = settings
        val set = storySet ?: return false
        val room = room ?: return false
        if (!storyMode || storySpace != StoryPropsSpace.ROOM) return false
        room.place(set.key, set.set, set.props, set.catalog, set.runId, anchor, metersPerDp, settings, replace = true, layout = layout)
        return true
    }

    private fun placeStory(set: PropSet) {
        val room = room
        when {
            storySpace == StoryPropsSpace.ROOM && room != null -> {
                dropWindowProps()
                room.place(set.key, set.set, set.props, set.catalog, set.runId, anchor, metersPerDp, roomSettings, layout = layout)
            }
            storySpace == StoryPropsSpace.HOLD -> {
                dropWindowProps()
                room?.clearProps()
            }
            else -> {
                room?.clearProps()
                placeProps(set)
            }
        }
    }

    private fun dropWindowProps() {
        pendingProps = null
        props?.clear()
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

    /**
     * The Screen size setting (2026-11-07): the panel takes the screen's new size and height, and the props standing around
     * the window stand again beside it. The window itself keeps its size (TheaterLayout).
     */
    @MainThread
    private fun setLayout(next: TheaterLayout) {
        if (next == layout) return
        layout = next
        book?.setLayout(next)
        val panel = panel
        val resized = panel?.setGeometry(TheaterGeometry.videoPanel(next, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ(), theme.screenCornerDp))
        CyLog.evt(
            "screen_size",
            "size" to next.size.name,
            "w_dp" to next.screenWidthDp,
            "h_dp" to next.screenHeightDp,
            "console_max_dp" to next.consoleHeightDp,
        )
        if (panel != null) {
            CyLog.evt("video_panel_resized", "ok" to resized, "w_m" to panel.geometry.widthM, "h_m" to panel.geometry.heightM, "y_m" to panel.geometry.center.y)
        }
        val windowSet = if (storyMode) storySet?.takeIf { storySpace == StoryPropsSpace.WINDOW } else lobby
        if (windowSet != null) {
            props?.clear()
            placeProps(windowSet)
        }
    }

    private fun applyTheme() {
        val panel = panel ?: return
        val cornerM = TheaterGeometry.videoPanel(layout, metersPerDp, TheaterConfig.SCALE, TheaterConfig.videoZ(), theme.screenCornerDp).cornerRadiusM
        val ok = panel.setCorner(cornerM)
        CyLog.evt("video_panel_corner", "theme" to theme.name, "corner_dp" to theme.screenCornerDp, "ok" to ok)
    }

    /** Whether the story's moment wants its swinging props to move (StoryDirector, 2026-10-22). */
    @MainThread
    fun swing(wanted: Boolean) = updateSwing(swing.copy(wanted = wanted))

    /** What the story's creature does now (StoryDirector, 2026-10-29). */
    @MainThread
    fun creature(act: CreatureAct) = updateCreature(creature.copy(act = act))

    /** Whether the run's moment has the props' displays on (StoryDirector, 2026-11-09): off from a won run's epilogue. */
    @MainThread
    fun display(on: Boolean) = updateDisplay(display.copy(on = on))

    /** DBG `display_fallback`: copies placed from now on keep their model's own screens, as without the bundle. */
    @MainThread
    fun setDisplayFallback(on: Boolean) {
        displayFallback = on
        props?.forceDisplayFallback = on
        room?.setDisplayFallback(on)
    }

    /** DBG `creature_fire_baked` (2026-11-24): the creature's baked fire drawn beside the Editor's fire layer, or hidden. */
    @MainThread
    fun setCreatureBakedFire(on: Boolean) {
        bakedFire = on
        room?.setCreatureBakedFire(on)
    }

    fun pause(reason: String) {
        runPaused = true
        clipController.pause(reason)
        updateSwing(swing.copy(paused = true))
        updateDisplay(display.copy(paused = true))
        updateCreature(creature.copy(paused = true))
    }

    fun resume(reason: String) {
        runPaused = false
        if (!clipHeld) clipController.resume(reason)
        updateSwing(swing.copy(paused = false))
        updateDisplay(display.copy(paused = false))
        updateCreature(creature.copy(paused = false))
    }

    /**
     * While a scene's mini-game hides the window (2026-11-23), the screen's clip waits: nobody sees it, and the game's
     * frames need the time. It plays on when the window comes back, unless the run is paused.
     */
    @MainThread
    fun holdClip(on: Boolean) {
        if (on == clipHeld) return
        clipHeld = on
        CyLog.evt("video_hold", "on" to on, "run_paused" to runPaused)
        if (on) clipController.pause(CLIP_HOLD_REASON) else if (!runPaused) clipController.resume(CLIP_HOLD_REASON)
    }

    /** Runs the playback probe on the theater's own player (debug, DBG `probe`). */
    suspend fun runProbe(onStatus: (String) -> Unit): List<ProbeResult> {
        clipController.detach()
        return VideoProbe(context, backend, container.clock).run(onStatus)
    }

    fun dispose() {
        clipController.stop()
        props?.dispose()
        book?.dispose()
        book = null
        // The room's renderer belongs to the room: a window that comes back finds the story's props still standing.
        room = null
    }

    private fun updateSwing(next: SwingState) {
        swing = next
        props?.setSwing(next)
        room?.setSwing(next)
    }

    private fun updateDisplay(next: DisplayState) {
        display = next
        props?.setDisplay(next)
        room?.setDisplay(next)
    }

    private fun updateCreature(next: CreatureState) {
        if (next == creature) return
        creature = next
        applyCreature()
    }

    /**
     * The creature flies only in the room (the human's choice, 2026-10-29): around the window he has no room. A story
     * whose props stand around the window logs `creature_skipped` once.
     */
    private fun applyCreature() {
        val model = creatureModel?.takeIf { storyMode }
        if (model != null && storySpace == StoryPropsSpace.WINDOW && creatureSkipped != model) {
            creatureSkipped = model
            CyLog.evt("creature_skipped", "model" to model, "reason" to "no_room")
        }
        room?.setCreature(model?.takeIf { storySpace == StoryPropsSpace.ROOM }, creature)
    }

    private fun placeProps(set: PropSet) {
        val renderer = props
        if (renderer == null) {
            pendingProps = set
        } else {
            renderer.place(set.key, set.set, set.props, set.catalog, PropLayout.Window(metersPerDp, layout), set.runId)
        }
    }

    private companion object {
        const val CLIP_HOLD_REASON = "MINIGAME"
        const val LOBBY_KEY = "lobby"
        const val STORY_SET = "story"
        const val ANCHOR_NAME = "theater_anchor"
    }
}
