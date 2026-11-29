package com.uaybalam.adventio.ui.stages.room

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.creature.CreaturePlace
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.CreatureRenderer
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ecs.PropHost
import com.uaybalam.adventio.ecs.PropLayout
import com.uaybalam.adventio.ecs.PropRenderer
import com.uaybalam.adventio.ecs.RoomMeshSettings
import com.uaybalam.adventio.ecs.RoomOccluder
import com.uaybalam.adventio.ecs.minigame.BallistaRenderer
import com.uaybalam.adventio.ecs.minigame.BreachRenderer
import com.uaybalam.adventio.ecs.minigame.GateRenderer
import com.uaybalam.adventio.ecs.minigame.StopWordRenderer
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** How big the room's props stand (RoomConfig's, or DBG `room_scale`'s). */
data class RoomPropsSettings(val scale: Float)

/**
 * The room Stage's 3D content (branch room-stage-props, 2026-10-26): a root entity in the Stage's SpatialView, and the
 * renderer that stands the running story's props under it. It lives as long as the Stage's composition. Stage space is in
 * meters from the floor under the headset when the Stage opened, the user facing −Z; `null` in PICO's conversions means
 * that space. Each placement first measures where the theater window stands (it opens at a different height each time),
 * once the Stage has lined up with the user, and the props follow the window if it moves while they stand. The story's
 * creature (2026-10-29) flies here too, from where the window stood when the props last stood. The room's world mesh
 * (2026-11-18, RoomOccluder) lets real furniture and people hide them.
 */
class RoomSession(
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private var root: Entity? = null
    private var props: PropRenderer? = null
    private var swing = SwingState()
    private var display = DisplayState()
    private var displayFallback = false
    private var bakedFire = false
    private var creature: CreatureRenderer? = null
    private var creatureModel: String? = null
    private var creatureState = CreatureState()
    private var placeJob: Job? = null
    private var readyAtMs = 0L
    private var occluder: RoomOccluder? = null

    /** The world mesh's settings, once the view model has given them (TheaterViewModel.onRoomReady). */
    private var mesh: RoomMeshSettings? = null

    /** Called once the ballista has loaded (the view model offers its game then). */
    var onBallistaReady: (() -> Unit)? = null

    /** The ballista mini-game's ballista (2026-11-23), loaded when a story with one enters the room. */
    var ballista: BallistaRenderer? = null
        private set

    /** Called once the gate has loaded, or failed to (its game can start then, or the story goes on without it). */
    var onGateReady: (() -> Unit)? = null

    /** Gatehouse Lockdown's gate, windlass and keys (2026-11-25), loaded when its game is asked for. */
    var gate: GateRenderer? = null
        private set

    /** Called once the breach's gate has loaded, or failed to (its game can start then, or the story goes on without it). */
    var onBreachReady: (() -> Unit)? = null

    /** Hold the Gate's barred gate and its kit (2026-11-27), loaded when a story with a breach enters the room. */
    var breach: BreachRenderer? = null
        private set

    /** Called once The Last Word's models have loaded, or failed to. */
    var onStopWordReady: (() -> Unit)? = null

    /** The Last Word's console, lever and cables (2026-11-29), loaded when its game is asked for. */
    var stopword: StopWordRenderer? = null
        private set

    /** The SpatialView's attachments: a mini-game's HUD panel hangs on its ballista, its gate or its console. */
    var attachments: SpatialViewAttachments? = null
    private var hudJob: Job? = null
    private var panelJob: Job? = null

    /** The set waiting for the window's pose to settle. */
    private var settlingKey: String? = null

    /**
     * A scene's mini-game hides the window (2026-11-23): its anchor may read elsewhere while it's minimized, so the props
     * don't follow it until it's back.
     */
    private var layoutHeld = false

    /** The window's pose at the last placement, for `dump_state`. */
    var lastPose: TheaterPose? = null
        private set

    val placedCount: Int get() = props?.placedCount ?: 0
    val swingCount: Int get() = props?.swingCount ?: 0
    val effectSummary: String? get() = props?.effectSummary
    val displaySummary: String? get() = props?.displaySummary
    val swingControllers: String? get() = props?.swingControllers
    val creatureSummary: String? get() = creature?.summary
    val meshSummary: String? get() = occluder?.summary

    /** `dump_state`'s room_pose: where the window stood, from where, how far away and which way it faced. */
    val poseSummary: String?
        get() =
            lastPose?.let { p ->
                val distance = sqrt(p.center.x * p.center.x + p.center.z * p.center.z)
                val yaw = Math.toDegrees(atan2(p.facing.x.toDouble(), p.facing.z.toDouble()))
                "${p.source}${p.reason?.let { "($it)" }.orEmpty()},%.2f,%.1f".format(distance, yaw)
            }

    @MainThread
    fun onSpatialViewReady(content: SpatialViewContent) {
        readyAtMs = clock()
        val root = Entity().also { it.setName(ROOT_NAME) }
        content.addEntity(root)
        this.root = root
        props =
            PropRenderer(PropHost.Room(root), assets, scope, clock, sounds).also {
                it.setSwing(swing)
                it.setDisplay(display)
                it.forceDisplayFallback = displayFallback
            }
        creature =
            CreatureRenderer(root, assets, scope, clock, sounds).also {
                it.setBakedFire(bakedFire)
                it.show(creatureModel)
                it.setState(creatureState)
            }
        occluder = RoomOccluder(root, assets, scope, clock).also { o -> mesh?.let(o::set) }
        ballista = BallistaRenderer(root, assets, scope, clock, sounds).also { it.onReady = { onBallistaReady?.invoke() } }
        gate =
            GateRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onGateReady?.invoke() }
                it.onFailed = { onGateReady?.invoke() }
            }
        breach =
            BreachRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onBreachReady?.invoke() }
                it.onFailed = { onBreachReady?.invoke() }
            }
        stopword =
            StopWordRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onStopWordReady?.invoke() }
                it.onFailed = { onStopWordReady?.invoke() }
            }
        val origin = root.convertPositionTo(Vector3(0f, 0f, 0f), null)
        val turn = root.convertRotationTo(Quat.identity(), null).toEulerAngles()
        CyLog.evt("room_root", "origin" to format(origin), "pitch_yaw_roll" to "%.1f,%.1f,%.1f".format(turn.pitch, turn.yaw, turn.roll))
    }

    /** Whether the set [key] stands in the room (or is loading). */
    fun has(key: String): Boolean = props?.has(key) == true

    /**
     * Stands [refs] as the set [key] around the room, laid out from where the theater window's [anchor] stands now. A
     * set already up stays, unless [replace] (a new size, or the window moved).
     */
    @MainThread
    fun place(
        key: String,
        set: String,
        refs: List<PropRef>,
        catalog: PropCatalog,
        runId: String?,
        anchor: Entity?,
        metersPerDp: Float,
        settings: RoomPropsSettings,
        replace: Boolean = false,
        layout: TheaterLayout = TheaterLayout.DEFAULT,
    ) {
        val renderer = props ?: return
        if ((renderer.has(key) || settlingKey == key) && !replace) return
        placeJob?.cancel()
        renderer.clear()
        settlingKey = key
        val stand = { pose: TheaterPose -> stand(renderer, key, set, refs, catalog, runId, pose, metersPerDp, settings, layout) }
        placeJob =
            scope.launch {
                stand(settledPose(anchor))
                settlingKey = null
                watch(anchor, stand)
            }
    }

    /** Lays the set out around the window at [pose] and stands it (again, when the window moved). */
    private fun stand(
        renderer: PropRenderer,
        key: String,
        set: String,
        refs: List<PropRef>,
        catalog: PropCatalog,
        runId: String?,
        pose: TheaterPose,
        metersPerDp: Float,
        settings: RoomPropsSettings,
        layout: TheaterLayout,
    ) {
        lastPose = pose
        creature?.setPose(pose)
        occluder?.reanchor()
        val mpd = if (metersPerDp > 0f) metersPerDp else RoomConfig.FALLBACK_METERS_PER_DP
        val placements = RoomPlanner.plan(refs, catalog, pose, mpd * TheaterConfig.SCALE * settings.scale)
        val panelHalfWidthM = layout.screenWidthDp / 2 * mpd * TheaterConfig.SCALE
        val blocked = placements.count { p -> catalog.asset(p.assetId)?.let { RoomPlanner.blocksPanels(p, it, pose, panelHalfWidthM) } == true }
        val spots = refs.count { it.room != null }
        val fields = arrayOf<Pair<String, Any?>>("spots" to "$spots/${refs.size}", "scale" to settings.scale, "pose" to pose.source, "blocked" to blocked)
        renderer.clear()
        renderer.place(key, set, refs, catalog, PropLayout.Room(placements, fields), runId)
    }

    /**
     * While the set stands, reads the window's pose again every RoomConfig.POSE_WATCH_MS; when the window has moved (the
     * user moved it, or the Stage lined up after the props stood), [stand] lays the set out around it again.
     */
    private suspend fun watch(
        anchor: Entity?,
        stand: (TheaterPose) -> Unit,
    ) {
        if (anchor == null) return
        while (true) {
            delay(RoomConfig.POSE_WATCH_MS)
            if (layoutHeld) continue
            val now = measure(anchor)
            val placed = lastPose ?: continue
            if (now.source != RoomPlanner.SOURCE_WINDOW || agree(placed, now, RoomConfig.POSE_MOVED_M)) continue
            logTheater(now, "moved", settled = true, ms = 0L)
            stand(now)
        }
    }

    /** While [on], the props stand where they are even if the window's anchor seems to move (the mini-game hides it). */
    @MainThread
    fun holdLayout(on: Boolean) {
        if (on == layoutHeld) return
        layoutHeld = on
        CyLog.evt("room_layout_hold", "on" to on)
    }

    @MainThread
    fun setSwing(next: SwingState) {
        swing = next
        props?.setSwing(next)
    }

    /** The props' displays (2026-11-09): the run's moment, its pause and Reduce Motion, from TheaterSession. */
    @MainThread
    fun setDisplay(next: DisplayState) {
        display = next
        props?.setDisplay(next)
    }

    /**
     * While a room game is on, the props without a display aren't drawn (The Last Word, 2026-11-29: the story's second tower
     * alone has 76,000 triangles, F168), or they are again.
     */
    @MainThread
    fun hidePlainProps(on: Boolean) {
        props?.hidePlain(on)
    }

    /** DBG `display_fallback`: the room's copies placed from now on keep their model's own screens. */
    @MainThread
    fun setDisplayFallback(on: Boolean) {
        displayFallback = on
        props?.forceDisplayFallback = on
    }

    /** DBG `creature_fire_baked`: the creature's baked fire drawn beside the Editor's fire layer, or hidden. */
    @MainThread
    fun setCreatureBakedFire(on: Boolean) {
        bakedFire = on
        creature?.setBakedFire(on)
    }

    /** What the room's world mesh does (DBG `room_mesh`, `room_mesh_labels`). */
    @MainThread
    fun setMesh(next: RoomMeshSettings) {
        mesh = next
        occluder?.set(next)
    }

    /** DBG `room_mesh_probe`: a test cube at [at] (Stage meters), or none. */
    @MainThread
    fun setMeshProbe(at: Vector3?) {
        occluder?.setProbe(at)
    }

    /** The story's creature [model] (null for none) and what it does ([state]). */
    @MainThread
    fun setCreature(
        model: String?,
        state: CreatureState,
    ) {
        creatureModel = model
        creatureState = state
        creature?.show(model)
        creature?.setState(state)
    }

    @MainThread
    fun clearProps() {
        placeJob?.cancel()
        settlingKey = null
        props?.clear()
    }

    /** Loads the ballista ahead of its game (a story with a ballista scene is in the room). */
    @MainThread
    fun preloadBallista() {
        ballista?.preload()
    }

    /** Loads the gate ahead of its game. */
    @MainThread
    fun preloadGate() {
        gate?.preload()
    }

    /** Loads the breach's gate and kit ahead of its game. */
    @MainThread
    fun preloadBreach() {
        breach?.preload()
    }

    /** Loads The Last Word's models ahead of its game. */
    @MainThread
    fun preloadStopWord() {
        stopword?.preload()
    }

    /**
     * Rukul where the mini-game has him (Stage meters) and the clip it plays (while his act is DIRECTED); his breath flares
     * toward [target] (Stage meters), where the game's fireball flies.
     */
    @MainThread
    fun directCreature(
        place: CreaturePlace,
        clip: String,
        target: Vec3?,
    ) {
        creature?.direct(place, clip, target)
    }

    /**
     * Hangs the HUD's attachment panel [id] on [anchor] (the ballista's, or the gate's) at [at] (its frame), turned
     * [yawDeg] and scaled [scale] (a room panel draws tiny at its Compose size, F122), once the SpatialView has made its
     * entity.
     */
    @MainThread
    fun hangHud(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity? = ballista?.anchor,
    ) {
        hudJob?.cancel()
        anchor ?: return
        hudJob = scope.launch { hang(id, at, yawDeg, scale, anchor, pitchDeg = 0f) }
    }

    /**
     * Hangs a game's second attachment panel [id] (The Last Word's words, 2026-11-29) as [hangHud] does its HUD, leaning
     * [pitchDeg] about its +x too.
     */
    @MainThread
    fun hangPanel(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity?,
        pitchDeg: Float,
    ) {
        panelJob?.cancel()
        anchor ?: return
        panelJob = scope.launch { hang(id, at, yawDeg, scale, anchor, pitchDeg) }
    }

    /** Waits for the SpatialView to make panel [id]'s entity, then stands it on [anchor]. */
    private suspend fun hang(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity,
        pitchDeg: Float,
    ) {
        repeat(BallistaConfig.HUD_POLLS) { i ->
            val panel = runCatching { attachments?.entity(id) }.getOrNull()
            if (panel != null) {
                runCatching { anchor.addChild(panel) }
                val t = panel.components.get<TransformComponent>() ?: TransformComponent().also { panel.components.set(it) }
                t.position = at
                t.quaternion = EulerAngles(pitchDeg, yawDeg, 0f).toQuat()
                t.scaleVector = Vector3(scale, scale, scale)
                CyLog.evt("minigame_hud", "state" to "hung", "id" to id, "polls" to i, "scale" to scale)
                return
            }
            delay(BallistaConfig.HUD_POLL_MS)
        }
        CyLog.evt("minigame_hud", "state" to "missing", "id" to id)
    }

    @MainThread
    fun dispose() {
        hudJob?.cancel()
        panelJob?.cancel()
        stopword?.dispose()
        stopword = null
        ballista?.dispose()
        ballista = null
        breach?.dispose()
        breach = null
        gate?.dispose()
        gate = null
        clearProps()
        props?.dispose()
        props = null
        creature?.dispose()
        creature = null
        occluder?.dispose()
        occluder = null
        root = null
    }

    /**
     * The window's pose once the Stage has lined up with the user: right after the room opens, the conversion can still
     * read the Stage's frame from before. So it's read no sooner than RoomConfig.POSE_SETTLE_MIN_MS after the room was
     * ready, then sampled until two measured samples in a row agree. Two fallbacks don't count, since they're the same
     * pose: the stale frame can outlast the wait, and it fails the pose's checks (it reads the window below the floor).
     * After RoomConfig.POSE_SETTLE_MAX_MS the last sample is used. `room_theater` gives it, and whether it settled.
     */
    private suspend fun settledPose(anchor: Entity?): TheaterPose {
        val start = clock()
        val wait = readyAtMs + RoomConfig.POSE_SETTLE_MIN_MS - start
        if (wait > 0) delay(wait)
        val sampling = clock()
        var pose = measure(anchor)
        var settled = anchor == null
        while (!settled && clock() - sampling < RoomConfig.POSE_SETTLE_MAX_MS) {
            delay(RoomConfig.POSE_SAMPLE_MS)
            val previous = pose
            pose = measure(anchor)
            settled = pose.source == RoomPlanner.SOURCE_WINDOW && agree(previous, pose, RoomConfig.POSE_AGREE_M)
        }
        logTheater(pose, pose.reason, settled, clock() - start)
        return pose
    }

    private fun logTheater(
        pose: TheaterPose,
        reason: String?,
        settled: Boolean,
        ms: Long,
    ) {
        CyLog.evt(
            "room_theater",
            "source" to pose.source,
            "reason" to reason,
            "settled" to settled,
            "ms" to ms,
            "center" to format(pose.center),
            "facing" to "%.3f,%.3f".format(pose.facing.x, pose.facing.z),
        )
    }

    /**
     * Where the window stands in Stage meters: the [anchor] at its SpatialView's origin, and the points 1 m along its
     * axes, converted into the room's root and from there into the Stage. No window, or a pose that can't be right,
     * gives the fallback.
     */
    private fun measure(anchor: Entity?): TheaterPose {
        val root = root
        if (anchor == null || root == null) return RoomPlanner.fallbackPose("no_window")
        fun stage(x: Float, z: Float): Vec3 = root.convertPositionTo(anchor.convertPositionTo(Vector3(x, 0f, z), root), null).let { Vec3(it.x, it.y, it.z) }
        return runCatching { RoomPlanner.theaterPose(stage(0f, 0f), stage(1f, 0f), stage(0f, 1f)) }
            .getOrElse { RoomPlanner.fallbackPose(it.javaClass.simpleName) }
    }

    private fun agree(
        a: TheaterPose,
        b: TheaterPose,
        d: Float,
    ): Boolean {
        return a.source == b.source &&
            abs(a.center.x - b.center.x) <= d && abs(a.center.y - b.center.y) <= d && abs(a.center.z - b.center.z) <= d &&
            abs(a.facing.x - b.facing.x) <= d && abs(a.facing.z - b.facing.z) <= d
    }

    private fun format(v: Vec3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private fun format(v: Vector3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private companion object {
        const val ROOT_NAME = "room_root"

    }
}
