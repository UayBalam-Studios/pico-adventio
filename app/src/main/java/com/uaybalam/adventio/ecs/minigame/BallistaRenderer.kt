package com.uaybalam.adventio.ecs.minigame

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.minigame.BallistaCodec
import com.uaybalam.adventio.core.minigame.BallistaEvent
import com.uaybalam.adventio.core.minigame.BallistaGame
import com.uaybalam.adventio.core.minigame.BallistaInfo
import com.uaybalam.adventio.core.minigame.BallistaSetup
import com.uaybalam.adventio.core.minigame.BallistaStaging
import com.uaybalam.adventio.core.minigame.BallistaState
import com.uaybalam.adventio.core.minigame.Fireball
import com.uaybalam.adventio.core.minigame.Flight
import com.uaybalam.adventio.core.minigame.HitPart
import com.uaybalam.adventio.core.minigame.TriggerPull
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.MaterialSlots
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ecs.SoundEmitter
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The part of the ballista a gesture landed on. */
enum class BallistaPart { RACK, GRIP, TRIGGER }

/**
 * The ballista in the room (the mini-game, 2026-11-23): `minigame/ballista.glb` (tools/blender/build_ballista.py) standing
 * on the floor where BallistaStaging places it, its bolts (`bolt.glb`) and their rack (`bolt_rack.glb`, both from
 * tools/blender/build_bolts.py), and the parts the game moves or adds. One holder entity under the room's root carries
 * everything in the range frame (x right, y up, z back toward the player); its OpacityControllerComponent fades the
 * whole ballista in and out. Every frame [update] turns the turntable (yaw) and the carriage (pitch), turns the windlass
 * and the drum as it winds, stretches the rear support under the stock's end, and draws the string, the loaded bolt (its
 * rack shows a gap meanwhile), the aim guide, the bolts in flight (a pool of copies, never destroyed: F109), Rukul's
 * fireballs and the hits' flashes. A fireball is Spatial Editor particles when `minigame/fireball.bundle` loads
 * (2026-11-24): a pooled copy of its scene `fireball` follows it, trailing flames, smoke and sparks in world space, and
 * its scene `fireball_burst` blooms where it ends, away from the player's eyes; without the bundle two glowing spheres
 * stand in. The rack, standing clear of the machine's swing (BallistaConfigCore.RACK_*), the crank
 * grips and the trigger are gesture targets (Interactable + Collision + HoverEffect, F121); [partOf] says which one an
 * entity is. The game is offered only once all three models have loaded. Main thread only.
 */
class BallistaRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private class Nodes(
        val model: Entity,
        val turntable: Entity,
        val carriage: Entity,
        val windlass: Entity?,
        val drum: Entity?,
        val support: Entity?,
        val levers: List<Entity>,
    )

    private val holder = Entity().also { it.setName(HOLDER_NAME) }
    private var info: BallistaInfo? = null
    private var nodes: Nodes? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var inRoom = false
    private var disposed = false

    // The procedural parts (made with the model, kept for the renderer's life).
    private var stringL: Entity? = null
    private var stringR: Entity? = null
    private var loadedBolt: Entity? = null
    private var trigger: Entity? = null
    private var firedAtS: Float? = null
    private val rack = Entity().also { it.setName(RACK_NAME) }
    private var rackBolts = emptyList<Entity>()
    private val guideDots = mutableListOf<Entity>()
    private var reticle: Entity? = null
    private val debugSpheres = mutableListOf<Entity>()
    private val flying = mutableMapOf<Int, Entity>()
    private val idleBolts = ArrayDeque<Entity>()
    private val fireballs = mutableMapOf<Int, Pair<Entity, Entity>>()
    private val sparks = mutableListOf<Spark>()
    private val chestSparks = mutableListOf<Spark>()

    private class Spark(val entity: Entity, var startedAtMs: Long)

    // Its sounds (SoundConfigCore.MINIGAME_SOUNDS): the machine's at the windlass, a hit's where the bolt struck, each
    // fireball's on itself, and a burst where the fireball ends, just short of the player's eyes.
    private val impactEntity = Entity().also { it.setName("ballista_impact") }
    private val burstEntity = Entity().also { it.setName("ballista_burst") }
    private var machine: SoundEmitter? = null
    private var impact: SoundEmitter? = null
    private var burst: SoundEmitter? = null
    private val fireballVoices = mutableMapOf<Int, SoundEmitter>()
    private var soundsPaused = false

    /**
     * A copy of the fireball's (or its burst's) Editor scene: its particles, a voice entity on it, and the fireball it
     * follows ([ball], null while free). Taken, it starts emitting the frame after it stands at the mouth ([armed]), so no
     * particles streak from where it last was; let go, it lingers until [freeAtMs] while its trail burns out.
     */
    private class FireballFx(val scene: Entity, val particles: List<ParticleComponent>, val voiceEntity: Entity) {
        var ball: Int? = null
        var armed = false
        var freeAtMs = 0L
        var voice: SoundEmitter? = null
    }

    /** `minigame/fireball.bundle`, open while its scenes live; its pooled ball copies and its one burst. */
    private var fxBundle: AssetBundle? = null
    private val fxCopies = mutableListOf<FireballFx>()
    private var fxBurst: FireballFx? = null
    private var burstJob: Job? = null

    /** The model has loaded; the game can be offered. */
    val ready: Boolean get() = nodes != null

    /** Called once the model has loaded (the view model offers the game then). */
    var onReady: (() -> Unit)? = null

    /** The holder, which the HUD's panel hangs on. */
    val anchor: Entity get() = holder

    val summary: String
        get() = "${if (ready) "ready" else if (loadJob?.isActive == true) "loading" else "none"},${if (inRoom) "shown" else "hidden"},flying=${flying.size},fireballs=${fireballs.size + fxCopies.count { it.ball != null }},fx=${if (fxBurst != null) "particles" else "spheres"}"

    /** Loads the models and the ballista's facts off the main thread, once. */
    @MainThread
    fun preload() {
        if (nodes != null || loadJob?.isActive == true || disposed) return
        val started = clock()
        loadJob =
            scope.launch {
                val facts =
                    runCatching { withContext(Dispatchers.IO) { assets.open("${BallistaConfig.FOLDER}/${BallistaConfig.MODEL}.json").bufferedReader().use { BallistaCodec.info(it.readText()) } } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("ballista_missing", "file" to "json", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                // All of them or none: without its bolts, their rack or its trigger the game isn't offered (the cards stay).
                val loaded = listOf(BallistaConfig.MODEL, BallistaConfig.BOLT_MODEL, BallistaConfig.RACK_MODEL, BallistaConfig.TRIGGER_MODEL).map { loadModel(it) }
                if (disposed || loaded.any { it == null }) {
                    loaded.forEach { it?.destroy() }
                    return@launch
                }
                val (model, boltModel, rackModel, triggerModel) = loaded.map { it!! }
                // The reticle's glow, painted off the main thread; without it the path's dots still show the aim.
                val glow =
                    runCatching { withContext(Dispatchers.Default) { TextureResource.create(ReticleArt.ring()) } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("ballista_reticle_missing", "reason" to it.javaClass.simpleName)
                            null
                        }
                val n = facts.nodes
                val turntable = model.findEntity(n.yaw)
                val carriage = model.findEntity(n.pitch)
                if (turntable == null || carriage == null) {
                    CyLog.evt("ballista_missing", "file" to "${BallistaConfig.MODEL}.glb", "reason" to "nodes", "turntable" to (turntable != null), "carriage" to (carriage != null))
                    listOf(model, boltModel, rackModel, triggerModel).forEach { it.destroy() }
                    return@launch
                }
                val levers = n.levers.mapNotNull { model.findEntity(it) }
                info = facts
                nodes = Nodes(model, turntable, carriage, model.findEntity(n.windlass), model.findEntity(n.drum), model.findEntity(n.rearSupport), levers)
                holder.addChild(model)
                build(facts, carriage, levers, boltModel, rackModel, triggerModel, glow)
                loadFx()
                CyLog.evt(
                    "ballista_loaded",
                    "ms" to clock() - started,
                    "levers" to levers.size,
                    "windlass" to (nodes?.windlass != null),
                    "drum" to (nodes?.drum != null),
                    "support" to (nodes?.support != null),
                    "rest_pitch" to facts.restPitchDeg,
                    "bolts" to idleBolts.size + 1,
                    "rack_bolts" to rackBolts.size,
                )
                onReady?.invoke()
            }
    }

    /** `minigame/<name>.glb`, or null (logged) when it won't load. */
    private suspend fun loadModel(name: String): Entity? =
        runCatching { Entity.loadSuspend("asset://${BallistaConfig.FOLDER}/$name.glb") }
            .getOrElse {
                if (it is CancellationException) throw it
                CyLog.evt("ballista_missing", "file" to "$name.glb", "reason" to it.javaClass.simpleName)
                null
            }

    /** Stands the ballista where [range] says, at rest, and fades it in. */
    @MainThread
    fun show(range: RangePlacement) {
        if (!ready) return
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(Vector3(range.origin.x, range.origin.y, range.origin.z), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, range.yawToStage(0f), 0f).toQuat(), null)
        transformOf(rack).quaternion = EulerAngles(0f, BallistaStaging.rackYawDeg(range.eye), 0f).toQuat()
        if (!inRoom) {
            holder.components.set(OpacityControllerComponent(0f))
            root.addChild(holder)
            inRoom = true
        }
        fade(to = 1f)
        CyLog.evt("ballista_show", "origin" to fmt(range.origin), "yaw" to "%.1f".format(range.yawToStage(0f)))
    }

    /** Fades the ballista out and takes it from the room; flights and flashes go with it. */
    @MainThread
    fun hide() {
        if (!inRoom) return
        fade(to = 0f) {
            root.removeChild(holder)
            inRoom = false
            clearFlights()
        }
        CyLog.evt("ballista_hide")
    }

    /** The ballista as [state] has it: called once a frame while the game runs. With [spheres] (DBG), his hit spheres too. */
    @MainThread
    fun update(
        state: BallistaState,
        setup: BallistaSetup,
        events: List<BallistaEvent>,
        spheres: Boolean = false,
    ) {
        val facts = info ?: return
        val n = nodes ?: return
        val pitchDelta = state.aim.pitchDeg - facts.restPitchDeg
        transformOf(n.turntable).quaternion = EulerAngles(0f, -state.aim.yawDeg, 0f).toQuat()
        transformOf(n.carriage).quaternion = EulerAngles(pitchDelta, 0f, 0f).toQuat()
        val windDeg = state.crank.turns * FULL_TURN_DEG
        n.windlass?.let { transformOf(it).quaternion = EulerAngles(windDeg, 0f, 0f).toQuat() }
        n.drum?.let { transformOf(it).quaternion = EulerAngles(windDeg * BallistaConfig.DRUM_RATIO, 0f, 0f).toQuat() }
        n.support?.let { stretch(it, facts, pitchDelta) }
        // A shot pulls the trigger lever back, and it settles again (on the game's clock).
        if (events.any { it is BallistaEvent.Fired }) firedAtS = state.timeS
        trigger?.let { t -> transformOf(t).quaternion = EulerAngles(TriggerPull.angleDeg(firedAtS?.let { state.timeS - it } ?: 0f), 0f, 0f).toQuat() }

        // The string, drawn back to the nock as the windlass turns, and the bolt resting against it.
        val nock = lerp(facts.point("nock_relaxed") ?: return, facts.point("nock_cocked") ?: return, state.crank.draw)
        facts.point("arm_tip_L")?.let { tip -> stringL?.let { segment(it, tip, nock) } }
        facts.point("arm_tip_R")?.let { tip -> stringR?.let { segment(it, tip, nock) } }
        loadedBolt?.let { bolt ->
            bolt.enabled = state.loaded
            if (state.loaded) place(bolt, nock + grooveForward(facts) * (facts.boltLengthM / 2f), grooveForward(facts))
        }
        // The loaded bolt came from the rack: its place there stands empty until it's fired, a different one each shot.
        val taken = if (state.loaded) state.shots % BallistaConfigCore.RACK_BOLTS else -1
        rackBolts.forEachIndexed { k, bolt -> bolt.enabled = k != taken }

        // The aim guide, once it can fire: dots flowing out to his range, fading in at the muzzle and away at the reticle,
        // the glowing ring of his head's hit zone there, which turns to face the player.
        val guide = if (state.loaded && state.crank.cocked) BallistaGame.guide(state, setup) else null
        val path = guide?.dots(setup.eye, BallistaConfig.RETICLE_CLEAR, BallistaConfig.RETICLE_EDGE_FADE).orEmpty()
        guideDots.forEachIndexed { i, dot ->
            val shown = path.getOrNull(i)
            dot.enabled = shown != null
            if (shown != null) dotAt(dot, shown.at, setup.eye, BallistaConfig.GUIDE_DOT_DEG * shown.scale)
        }
        val ring = guide?.ring
        reticle?.let { r ->
            r.enabled = ring != null
            if (ring != null) {
                val t = transformOf(r)
                t.position = v(ring.center)
                t.quaternion = turn(setup.eye - ring.center)
                val size = 2f * ring.radius / BallistaConfig.RETICLE_RING_SHARE
                t.scaleVector = Vector3(size, size, size)
            }
        }
        val shown = if (spheres) setup.track.spheres(BallistaGame.rukul(state, setup)) else emptyList()
        debugSpheres.forEachIndexed { i, ball ->
            val sphere = shown.getOrNull(i)
            ball.enabled = sphere != null
            if (sphere != null) {
                transformOf(ball).position = v(sphere.center)
                transformOf(ball).scaleVector = Vector3(sphere.radius, sphere.radius, sphere.radius)
            }
        }

        events.forEach(::sound)
        events.forEach { event -> if (event is BallistaEvent.Burst) burstFx(event.id, setup.eye) }
        drawFlights(state, facts)
        drawFireballs(state)
        events.forEach { event -> if (event is BallistaEvent.Hit) spark(event.at, event.part) }
        drawSparks()
    }

    /** Holds every sound with the run's pause, or lets them go on. */
    @MainThread
    fun setPaused(on: Boolean) {
        if (on == soundsPaused) return
        soundsPaused = on
        (listOfNotNull(machine, impact, burst) + fireballVoices.values + fxCopies.mapNotNull { it.voice }).forEach { it.pause(on) }
        // A running PICO effect can't be frozen: a pause stops the fireballs emitting (D-23), and they go on after it.
        val inFlight = fxCopies.filter { it.ball != null && it.armed }
        inFlight.forEach { emit(it, !on) }
        if (on) fxBurst?.let { emit(it, false) }
        if (fxBurst != null) CyLog.evt("minigame_fireball_fx", "state" to if (on) "pause" else "resume", "in_flight" to inFlight.size)
    }

    private fun sound(event: BallistaEvent) {
        when (event) {
            is BallistaEvent.Click -> machine?.once(SoundConfigCore.BALLISTA_CLICK)
            BallistaEvent.Cocked -> machine?.once(SoundConfigCore.BALLISTA_LOCK)
            BallistaEvent.Loaded -> machine?.once(SoundConfigCore.BALLISTA_LOAD)
            is BallistaEvent.Fired -> machine?.once(SoundConfigCore.BALLISTA_TWANG)
            is BallistaEvent.Hit -> {
                transformOf(impactEntity).position = v(event.at)
                impact?.once(if (event.part == HitPart.HEAD) SoundConfigCore.BOLT_HEAD else SoundConfigCore.BOLT_CHEST)
            }
            is BallistaEvent.Burst -> {
                (fxCopies.firstOrNull { it.ball == event.id }?.scene ?: fireballs[event.id]?.first)?.let { transformOf(burstEntity).position = transformOf(it).position }
                burst?.once(SoundConfigCore.FIREBALL_BURST)
            }
            else -> Unit
        }
    }

    /** Which part [entity] is, for the gestures; null for anything else. */
    @MainThread
    fun partOf(entity: Entity?): BallistaPart? {
        entity ?: return null
        val name = runCatching { entity.getName() }.getOrNull() ?: return null
        return when {
            name == RACK_NAME -> BallistaPart.RACK
            name == TRIGGER_NAME -> BallistaPart.TRIGGER
            info?.nodes?.levers?.contains(name) == true -> BallistaPart.GRIP
            else -> null
        }
    }

    @MainThread
    fun dispose() {
        disposed = true
        (listOfNotNull(machine, impact, burst) + fireballVoices.values).forEach { it.release() }
        fireballVoices.clear()
        loadJob?.cancel()
        fadeJob?.cancel()
        burstJob?.cancel()
        fxCopies.forEach { it.voice?.release() }
        if (inRoom) root.removeChild(holder)
        inRoom = false
        // Built, these hang under the holder and go with it; the burst hangs under the room's root.
        if (nodes == null) listOf(rack, impactEntity, burstEntity).forEach { it.destroy() }
        holder.destroy()
        fxBurst?.let {
            root.removeChild(it.scene)
            it.scene.destroy()
        }
        fxCopies.clear()
        fxBurst = null
        fxBundle?.close()
        fxBundle = null
        nodes = null
    }

    // ---- building ----

    private fun build(
        facts: BallistaInfo,
        carriage: Entity,
        levers: List<Entity>,
        boltModel: Entity,
        rackModel: Entity,
        triggerModel: Entity,
        glow: TextureResource?,
    ) {
        val machineEntity = Entity().also { it.setName("ballista_machine") }
        carriage.addChild(machineEntity)
        facts.point("windlass")?.let { transformOf(machineEntity).position = v(it) }
        machine = sounds.emitter(machineEntity, "ballista")
        holder.addChild(impactEntity)
        impact = sounds.emitter(impactEntity, "ballista_impact")
        holder.addChild(burstEntity)
        burst = sounds.emitter(burstEntity, "ballista_burst")

        val stringMesh = MeshResource.createBox(Vector3(BallistaConfig.STRING_THICKNESS_M, BallistaConfig.STRING_THICKNESS_M, 1f), 0f)
        val stringMat = unlit(BallistaConfig.STRING_COLOR)
        stringL = ModelEntity(stringMesh, stringMat).also { it.setName("ballista_string_L"); carriage.addChild(it) }
        stringR = ModelEntity(stringMesh, stringMat).also { it.setName("ballista_string_R"); carriage.addChild(it) }
        // The bolts: a pool of copies for those in flight, then the model itself loaded in the groove. Each hangs on a
        // holder the renderer turns, so a model's own root transform stays (F24).
        repeat(BallistaConfig.BOLTS_IN_FLIGHT) { i ->
            val copy = runCatching { boltModel.clone(RECURSIVE) }.getOrNull() ?: return@repeat
            idleBolts += boltHolder("ballista_bolt_$i", copy).also { it.enabled = false; holder.addChild(it) }
        }
        loadedBolt = boltHolder("ballista_bolt_loaded", boltModel).also { it.enabled = false; carriage.addChild(it) }

        // The trigger lever, standing on the stock's top right edge beside the claw: a holder at its pivot (which the shot
        // swings about x), the model under it, and the box round the lever as its target.
        val grow = BallistaConfigCore.TRIGGER_TARGET_GROW
        val triggerBox = Vector3(BallistaConfigCore.TRIGGER_WIDTH_M * grow, BallistaConfigCore.TRIGGER_HEIGHT_M * grow, BallistaConfigCore.TRIGGER_DEPTH_M * grow)
        val triggerMiddle = Vector3(BallistaConfigCore.TRIGGER_TARGET_X_M, BallistaConfigCore.TRIGGER_TARGET_Y_M, BallistaConfigCore.TRIGGER_TARGET_Z_M)
        val pivot = Entity().also { it.setName(TRIGGER_NAME); it.addChild(triggerModel) }
        val at = facts.point("trigger")
        if (at != null) {
            carriage.addChild(pivot)
            transformOf(pivot).position = v(at)
            target(pivot, ShapeResource.createBox(triggerBox).offsetByTranslation(triggerMiddle))
            trigger = pivot
        } else {
            CyLog.evt("ballista_missing", "file" to "${BallistaConfig.MODEL}.json", "reason" to "trigger")
            pivot.destroy()
        }

        // The crank grips: a box round each knob on its lever (the levers' origins are the windlass's axle).
        val grips = listOf(facts.grip("grip_L"), facts.grip("grip_R"))
        levers.forEachIndexed { i, lever ->
            val knob = grips.getOrNull(i) ?: return@forEachIndexed
            val box = Vector3(BallistaConfigCore.GRIP_TARGET_M, BallistaConfigCore.GRIP_TARGET_M, BallistaConfigCore.GRIP_TARGET_M)
            target(lever, ShapeResource.createBox(box).offsetByTranslation(Vector3(knob.x, knob.y, knob.z)))
        }

        // The rack, on the floor well to the player's right, clear of the machine's swing ([show] turns it to face them).
        // Its target is its whole box, and the hover glow reaches its model under it.
        holder.addChild(rack)
        rack.addChild(rackModel)
        transformOf(rack).position = v(BallistaStaging.rack)
        rackBolts = (0 until BallistaConfigCore.RACK_BOLTS).mapNotNull { rackModel.findEntity("${BallistaConfigCore.RACK_BOLT_NODE}$it") }
        val box = Vector3(BallistaConfigCore.RACK_WIDTH_M, BallistaConfigCore.RACK_HEIGHT_M, BallistaConfigCore.RACK_DEPTH_M)
        target(rack, ShapeResource.createBox(box).offsetByTranslation(Vector3(0f, BallistaConfigCore.RACK_HEIGHT_M / 2f, 0f)))

        // The aim guide's dots and its ring's: unit spheres, each scaled to look the same size from the eyes (dotAt).
        val unitSphere = MeshResource.createSphere(1f)
        val dotMat = unlit(BallistaConfig.GUIDE_COLOR, BlendingMode.ADD).also { it.setOpacity(BallistaConfig.GUIDE_OPACITY) }
        repeat(BallistaConfigCore.AIM_GUIDE_DOTS) { i ->
            guideDots += ModelEntity(unitSphere, dotMat).also { it.setName("ballista_guide_$i"); it.enabled = false; holder.addChild(it) }
        }
        // The reticle: a unit square (facing +z) carrying the glow, scaled to the ring each frame; additive, both sides drawn.
        glow?.let { texture ->
            val mat =
                unlit(BallistaConfig.RETICLE_TINT, BlendingMode.ADD).also {
                    it.setBaseColorTexture(texture)
                    it.setCullingMode(MaterialCullingMode.NONE)
                }
            reticle = ModelEntity(MeshResource.createPlane(1f, 1f), mat).also { it.setName("ballista_reticle"); it.enabled = false; holder.addChild(it) }
        }
        // DBG minigame_spheres: his head's and his chest's hit spheres, in the order HitTrack.spheres gives them.
        for ((name, color) in listOf("head" to BallistaConfig.DEBUG_HEAD_COLOR, "chest" to BallistaConfig.DEBUG_CHEST_COLOR)) {
            val mat = unlit(color, BlendingMode.ADD).also { it.setOpacity(BallistaConfig.DEBUG_SPHERE_OPACITY) }
            debugSpheres += ModelEntity(unitSphere, mat).also { it.setName("ballista_debug_$name"); it.enabled = false; holder.addChild(it) }
        }
        // A head hit flashes warm, a chest hit's glance cold: a pool of flashes for each.
        for ((pool, color) in listOf(sparks to BallistaConfig.SPARK_HEAD_COLOR, chestSparks to BallistaConfig.SPARK_CHEST_COLOR)) {
            repeat(BallistaConfig.SPARKS) { i ->
                val e = ModelEntity(unitSphere, unlit(color, BlendingMode.ADD)).also { it.setName("ballista_spark_${pool.size}_$i"); it.enabled = false; holder.addChild(it) }
                pool += Spark(e, 0L)
            }
        }
    }

    /** A holder named [name] carrying a bolt [model] (centered, its tip along +z, its top vane up). */
    private fun boltHolder(
        name: String,
        model: Entity,
    ): Entity = Entity().also {
        it.setName(name)
        it.addChild(model)
    }

    private fun target(
        entity: Entity,
        shape: ShapeResource,
    ) {
        val ok =
            runCatching {
                entity.components.set(InteractableComponent())
                entity.components.set(CollisionComponent(listOf(shape), PhysicsMaterialResource()))
                entity.components.set(HoverEffectComponent())
            }
        if (ok.isFailure) CyLog.evt("ballista_target_failed", "name" to entity.getName(), "error" to ok.exceptionOrNull()?.javaClass?.simpleName)
    }

    // ---- per frame ----

    /** The rear support, scaled up from the base beams so its posts meet the stock's end as the carriage tips. */
    private fun stretch(
        support: Entity,
        facts: BallistaInfo,
        pitchDelta: Float,
    ) {
        val rest = facts.point("rear_rest") ?: return
        val a = Math.toRadians(pitchDelta.toDouble())
        val height = facts.hingeHeightM + (rest.y * cos(a) - rest.z * sin(a)).toFloat()
        val k = ((height - facts.rearSupport.origin[1]) / facts.rearSupport.restHeightM).coerceIn(BallistaConfig.SUPPORT_MIN_STRETCH, BallistaConfig.SUPPORT_MAX_STRETCH)
        transformOf(support).scaleVector = Vector3(1f, k, 1f)
    }

    private fun drawFlights(
        state: BallistaState,
        facts: BallistaInfo,
    ) {
        val live = state.bolts.associateBy { it.id }
        flying.keys.filter { it !in live }.forEach { id -> flying.remove(id)?.let(::idle) }
        // The newest first, so with more in the air than copies, the oldest go undrawn.
        for (bolt in state.bolts.sortedByDescending { it.id }) {
            val e = flying[bolt.id] ?: idleBolts.removeFirstOrNull()?.also { flying[bolt.id] = it; it.enabled = true } ?: continue
            val dir = bolt.velocityAt(state.timeS).unit()
            place(e, bolt.at(state.timeS) - dir * (facts.boltLengthM / 2f), dir)
        }
    }

    /** A bolt copy back in the pool, out of sight. */
    private fun idle(bolt: Entity) {
        bolt.enabled = false
        idleBolts.addLast(bolt)
    }

    private fun drawFireballs(state: BallistaState) {
        val live = state.fireballs.associateBy { it.id }
        val now = clock()
        fxCopies.filter { it.ball != null && it.ball !in live }.forEach { endFx(it, now) }
        fireballs.keys.filter { it !in live }.forEach { id ->
            fireballVoices.remove(id)?.release()
            fireballs.remove(id)?.let { (core, shell) ->
                core.destroy()
                shell.destroy()
            }
        }
        val pulse = 1f + BallistaConfig.FIREBALL_PULSE * sin(2f * PI.toFloat() * BallistaConfig.FIREBALL_PULSE_HZ * state.timeS)
        for (ball in state.fireballs) {
            val existing = fxCopies.firstOrNull { it.ball == ball.id }
            val copy = existing ?: if (ball.id !in fireballs) takeFx(ball) else null
            if (copy != null) {
                transformOf(copy.scene).position = v(ball.at(state.timeS))
                // It emits from the frame after it stood at the mouth, so no particles streak from where it last was.
                if (existing != null && !copy.armed) {
                    copy.armed = true
                    emit(copy, !soundsPaused)
                }
                continue
            }
            val (core, shell) =
                fireballs.getOrPut(ball.id) {
                    val c = ModelEntity(MeshResource.createSphere(BallistaConfig.FIREBALL_CORE_M), unlit(BallistaConfig.FIREBALL_CORE_COLOR, BlendingMode.ADD))
                    val s = ModelEntity(MeshResource.createSphere(BallistaConfig.FIREBALL_SHELL_M), unlit(BallistaConfig.FIREBALL_SHELL_COLOR, BlendingMode.ADD).also { it.setOpacity(BallistaConfig.FIREBALL_SHELL_OPACITY) })
                    c.setName("ballista_fireball_${ball.id}")
                    s.setName("ballista_fireball_shell_${ball.id}")
                    holder.addChild(c)
                    holder.addChild(s)
                    fireballVoices[ball.id] = sounds.emitter(c, "fireball_${ball.id}").also { it.pause(soundsPaused); it.loop(SoundConfigCore.FIREBALL_FLIGHT, true) }
                    c to s
                }
            val at = v(ball.at(state.timeS))
            transformOf(core).position = at
            transformOf(shell).position = at
            transformOf(shell).scaleVector = Vector3(pulse, pulse, pulse)
        }
    }

    /** The fireball's Editor particles (2026-11-24), when the folder has their bundle; without them the spheres stand in. */
    private suspend fun loadFx() {
        val started = clock()
        val file = BallistaConfig.FIREBALL_BUNDLE + BUNDLE_SUFFIX
        val listed = runCatching { withContext(Dispatchers.IO) { assets.list(BallistaConfig.FOLDER).orEmpty().toSet() } }.getOrDefault(emptySet())
        if (file !in listed) {
            CyLog.evt("minigame_fireball_fx", "state" to "missing", "reason" to "no_bundle")
            return
        }
        val bundle =
            runCatching { withContext(Dispatchers.IO) { AssetBundle.load("asset://${BallistaConfig.FOLDER}/$file") } }
                .getOrElse {
                    if (it is CancellationException) throw it
                    CyLog.evt("minigame_fireball_fx", "state" to "missing", "reason" to it.javaClass.simpleName)
                    return
                }
        // The scenes load to the end, so the bundle never closes under a load; one load per copy, as a scene can't be copied.
        val copies = withContext(NonCancellable) { List(BallistaConfig.FIREBALL_POOL) { runCatching { Entity.loadSuspend(BallistaConfig.FIREBALL_SCENE, bundle) }.getOrNull() } }
        val burstScene = withContext(NonCancellable) { runCatching { Entity.loadSuspend(BallistaConfig.FIREBALL_BURST_SCENE, bundle) }.getOrNull() }
        if (disposed || copies.any { it == null } || burstScene == null) {
            copies.forEach { it?.destroy() }
            burstScene?.destroy()
            bundle.close()
            CyLog.evt("minigame_fireball_fx", "state" to "missing", "reason" to if (disposed) "disposed" else "no_scene", "copies" to copies.count { it != null }, "burst" to (burstScene != null))
            return
        }
        fxBundle = bundle
        copies.filterNotNull().forEachIndexed { i, scene ->
            holder.addChild(scene)
            fxCopies += fx(scene, "ballista_fireball_voice_$i")
        }
        root.addChild(burstScene)
        val burst = fx(burstScene, "ballista_fireball_burst_voice")
        fxBurst = burst
        CyLog.evt("minigame_fireball_fx", "state" to "loaded", "copies" to fxCopies.size, "particles" to fxCopies.first().particles.size, "burst_particles" to burst.particles.size, "ms" to clock() - started)
    }

    /** A loaded scene's particles, switched off until a fireball takes it, and a voice entity on it. */
    private fun fx(
        scene: Entity,
        voiceName: String,
    ): FireballFx {
        val particles = MaterialSlots.descendants(scene).mapNotNull { it.components.get<ParticleComponent>() }
        particles.forEach { it.isEmitting = false }
        val voice = Entity().also { it.setName(voiceName) }
        scene.addChild(voice)
        return FireballFx(scene, particles, voice)
    }

    private fun emit(
        fx: FireballFx,
        on: Boolean,
    ) {
        fx.particles.forEach { it.isEmitting = on }
    }

    /** A free copy for [ball]: at its mouth, turned along its flight (+z), its flight sound on it. Null when none is free. */
    private fun takeFx(ball: Fireball): FireballFx? {
        if (fxCopies.isEmpty()) return null
        val now = clock()
        val copy = fxCopies.firstOrNull { it.ball == null && now >= it.freeAtMs }
        if (copy == null) {
            CyLog.evt("minigame_fireball_fx", "state" to "pool_empty", "id" to ball.id)
            return null
        }
        copy.ball = ball.id
        copy.armed = false
        val t = transformOf(copy.scene)
        t.position = v(ball.from)
        t.quaternion = turn(ball.to - ball.from)
        copy.voice = sounds.emitter(copy.voiceEntity, "fireball_${ball.id}").also { it.pause(soundsPaused); it.loop(SoundConfigCore.FIREBALL_FLIGHT, true) }
        CyLog.evt("minigame_fireball_fx", "state" to "on", "id" to ball.id, "particles" to copy.particles.size)
        return copy
    }

    /** [copy]'s fireball has ended: it stops emitting and lingers while its trail burns out ([now] 0: free at once). */
    private fun endFx(
        copy: FireballFx,
        now: Long,
    ) {
        val id = copy.ball ?: return
        emit(copy, false)
        copy.voice?.release()
        copy.voice = null
        copy.ball = null
        copy.armed = false
        copy.freeAtMs = if (now == 0L) 0L else now + BallistaConfig.FIREBALL_LINGER_MS
        CyLog.evt("minigame_fireball_fx", "state" to "off", "id" to id)
    }

    /**
     * Fireball [id]'s burst where it ended, just short of the player's [eye]: the burst scene stands there under the room's
     * root (so the ballista's fade-out after a last fireball doesn't cut it), its cone turned away from the eye
     * (BallistaStaging.burstTurn), and emits for BURST_EMIT_MS.
     */
    private fun burstFx(
        id: Int,
        eye: Vec3,
    ) {
        val burst = fxBurst ?: return
        val from = fxCopies.firstOrNull { it.ball == id }?.scene ?: fireballs[id]?.first ?: return
        val at = transformOf(from).position
        val (x, y, z, w) = BallistaStaging.burstTurn(eye, Vec3(at.x, at.y, at.z))
        val t = transformOf(burst.scene)
        t.position = root.convertPositionFrom(at, holder)
        t.quaternion = root.convertRotationFrom(Quat(x, y, z, w), holder)
        burstJob?.cancel()
        emit(burst, !soundsPaused)
        CyLog.evt("minigame_fireball_fx", "state" to "burst", "id" to id, "at" to fmt(Vec3(at.x, at.y, at.z)), "particles" to burst.particles.size)
        burstJob =
            scope.launch {
                delay(BallistaConfig.BURST_EMIT_MS)
                emit(burst, false)
            }
    }

    private fun spark(
        at: Vec3,
        part: HitPart,
    ) {
        val pool = if (part == HitPart.HEAD) sparks else chestSparks
        val spark = pool.minByOrNull { it.startedAtMs } ?: return
        spark.startedAtMs = clock()
        spark.entity.enabled = true
        transformOf(spark.entity).position = v(at)
    }

    private fun drawSparks() {
        val now = clock()
        for (spark in sparks + chestSparks) {
            if (!spark.entity.enabled) continue
            val u = (now - spark.startedAtMs).toFloat() / BallistaConfig.SPARK_MS
            if (u >= 1f) {
                spark.entity.enabled = false
                continue
            }
            val r = BallistaConfig.SPARK_START_M + (BallistaConfig.SPARK_END_M - BallistaConfig.SPARK_START_M) * u
            transformOf(spark.entity).scaleVector = Vector3(r, r, r)
        }
    }

    private fun clearFlights() {
        flying.values.forEach(::idle)
        flying.clear()
        fxCopies.forEach { endFx(it, 0L) }
        burstJob?.cancel()
        fxBurst?.let { emit(it, false) }
        fireballVoices.values.forEach { it.release() }
        fireballVoices.clear()
        fireballs.values.forEach { (core, shell) ->
            core.destroy()
            shell.destroy()
        }
        fireballs.clear()
        (sparks + chestSparks).forEach { it.entity.enabled = false }
        (guideDots + listOfNotNull(reticle) + debugSpheres).forEach { it.enabled = false }
        loadedBolt?.enabled = false
        firedAtS = null
        trigger?.let { transformOf(it).quaternion = EulerAngles(0f, 0f, 0f).toQuat() }
        rackBolts.forEach { it.enabled = true }
    }

    // ---- helpers ----

    private fun fade(
        to: Float,
        then: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 0f
        fadeJob =
            scope.launch {
                val steps = (BallistaConfig.FADE_MS / BallistaConfig.FADE_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(BallistaConfig.FADE_STEP_MS)
                    holder.components.get<OpacityControllerComponent>()?.opacity = from + (to - from) * step / steps
                }
                then?.invoke()
            }
    }

    /** Puts a unit-sphere [dot] at [at], scaled to look [deg] degrees across from the player's [eye] wherever it is. */
    private fun dotAt(
        dot: Entity,
        at: Vec3,
        eye: Vec3,
        deg: Float,
    ) {
        val t = transformOf(dot)
        t.position = v(at)
        val r = (at - eye).length() * tan(Math.toRadians(deg.toDouble())).toFloat()
        t.scaleVector = Vector3(r, r, r)
    }

    /** Puts a +z-along part with its center at [center], pointing along [dir]. */
    private fun place(
        entity: Entity,
        center: Vec3,
        dir: Vec3,
    ) {
        val t = transformOf(entity)
        t.position = v(center)
        t.quaternion = turn(dir)
    }

    /** A thin +z box stretched from [a] to [b]. */
    private fun segment(
        entity: Entity,
        a: Vec3,
        b: Vec3,
    ) {
        val d = b - a
        val length = d.length()
        if (length < MIN_SEGMENT_M) return
        val t = transformOf(entity)
        t.position = v((a + b) * 0.5f)
        t.quaternion = turn(d * (1f / length))
        t.scaleVector = Vector3(1f, 1f, length)
    }

    private fun grooveForward(facts: BallistaInfo): Vec3 {
        val r = Math.toRadians(facts.restPitchDeg.toDouble())
        return Vec3(0f, sin(r).toFloat(), -cos(r).toFloat())
    }

    /** The turn that points +z along [dir], keeping +y upright (a bolt's top vane, Flight.upright). */
    private fun turn(dir: Vec3): Quat {
        val (x, y, z, w) = Flight.upright(dir)
        return Quat(x, y, z, w)
    }

    private fun unlit(
        color: Color4,
        blending: BlendingMode = BlendingMode.OPAQUE,
    ): UnlitMaterial =
        UnlitMaterial.create(blending).also {
            it.setBaseColor(color)
            it.setApplyToneMapping(false)
            if (blending == BlendingMode.ADD) it.setDepthWrite(false)
        }

    private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun v(p: Vec3) = Vector3(p.x, p.y, p.z)

    private fun fmt(p: Vec3) = "%.3f,%.3f,%.3f".format(p.x, p.y, p.z)

    private operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

    private operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

    private operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)

    private fun Vec3.length() = sqrt(x * x + y * y + z * z)

    private fun Vec3.unit(): Vec3 = length().let { if (it < 1e-6f) Vec3(0f, 0f, -1f) else this * (1f / it) }

    private fun lerp(
        a: Vec3,
        b: Vec3,
        u: Float,
    ) = a + (b - a) * u

    private companion object {
        const val HOLDER_NAME = "ballista_holder"
        const val RACK_NAME = "ballista_rack"
        const val TRIGGER_NAME = "ballista_trigger"
        const val FULL_TURN_DEG = 360f
        const val MIN_SEGMENT_M = 1e-4f
        const val BUNDLE_SUFFIX = ".bundle"
        val RECURSIVE = Entity.CloneOptions(recursive = true)
    }
}
