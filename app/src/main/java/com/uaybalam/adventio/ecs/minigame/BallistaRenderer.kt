package com.uaybalam.adventio.ecs.minigame

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.minigame.BallistaCodec
import com.uaybalam.adventio.core.minigame.BallistaEvent
import com.uaybalam.adventio.core.minigame.BallistaGame
import com.uaybalam.adventio.core.minigame.BallistaInfo
import com.uaybalam.adventio.core.minigame.BallistaSetup
import com.uaybalam.adventio.core.minigame.BallistaState
import com.uaybalam.adventio.core.minigame.HitPart
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ecs.SoundEmitter
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The part of the ballista a gesture landed on. */
enum class BallistaPart { RACK, GRIP, TRIGGER }

/**
 * The ballista in the room (the mini-game, 2026-11-23): `minigame/ballista.glb` (tools/blender/build_ballista.py) standing
 * on the floor where BallistaStaging places it, and the parts the game moves or adds. One holder entity under the room's
 * root carries everything in the range frame (x right, y up, z back toward the player); its OpacityControllerComponent
 * fades the whole ballista in and out. Every frame [update] turns the turntable (yaw) and the carriage (pitch), turns the
 * windlass and the drum as it winds, stretches the rear support under the stock's end, and draws the string, the loaded
 * bolt, the aim guide, the bolts in flight, Rukul's fireballs and the hits' flashes. The rack, the crank grips and the
 * trigger are gesture targets (Interactable + Collision + HoverEffect, F121); [partOf] says which one an entity is.
 * Main thread only.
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
    private var rack: Entity? = null
    private val guideDots = mutableListOf<Entity>()
    private val flying = mutableMapOf<Int, Entity>()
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

    /** The model has loaded; the game can be offered. */
    val ready: Boolean get() = nodes != null

    /** Called once the model has loaded (the view model offers the game then). */
    var onReady: (() -> Unit)? = null

    /** The holder, which the HUD's panel hangs on. */
    val anchor: Entity get() = holder

    val summary: String
        get() = "${if (ready) "ready" else if (loadJob?.isActive == true) "loading" else "none"},${if (inRoom) "shown" else "hidden"},flying=${flying.size},fireballs=${fireballs.size}"

    /** Loads the model and its facts off the main thread, once. */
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
                val model =
                    runCatching { Entity.loadSuspend("asset://${BallistaConfig.FOLDER}/${BallistaConfig.MODEL}.glb") }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("ballista_missing", "file" to "glb", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                if (disposed) {
                    model.destroy()
                    return@launch
                }
                val n = facts.nodes
                val turntable = model.findEntity(n.yaw)
                val carriage = model.findEntity(n.pitch)
                if (turntable == null || carriage == null) {
                    CyLog.evt("ballista_missing", "file" to "glb", "reason" to "nodes", "turntable" to (turntable != null), "carriage" to (carriage != null))
                    model.destroy()
                    return@launch
                }
                val levers = n.levers.mapNotNull { model.findEntity(it) }
                info = facts
                nodes = Nodes(model, turntable, carriage, model.findEntity(n.windlass), model.findEntity(n.drum), model.findEntity(n.rearSupport), levers)
                holder.addChild(model)
                build(facts, carriage, levers)
                CyLog.evt(
                    "ballista_loaded",
                    "ms" to clock() - started,
                    "levers" to levers.size,
                    "windlass" to (nodes?.windlass != null),
                    "drum" to (nodes?.drum != null),
                    "support" to (nodes?.support != null),
                    "rest_pitch" to facts.restPitchDeg,
                )
                onReady?.invoke()
            }
    }

    /** Stands the ballista where [range] says, at rest, and fades it in. */
    @MainThread
    fun show(range: RangePlacement) {
        if (!ready) return
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(Vector3(range.origin.x, range.origin.y, range.origin.z), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, range.yawToStage(0f), 0f).toQuat(), null)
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

    /** The ballista as [state] has it: called once a frame while the game runs. */
    @MainThread
    fun update(
        state: BallistaState,
        setup: BallistaSetup,
        events: List<BallistaEvent>,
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

        // The string, drawn back to the nock as the windlass turns, and the bolt resting against it.
        val nock = lerp(facts.point("nock_relaxed") ?: return, facts.point("nock_cocked") ?: return, state.crank.draw)
        facts.point("arm_tip_L")?.let { tip -> stringL?.let { segment(it, tip, nock) } }
        facts.point("arm_tip_R")?.let { tip -> stringR?.let { segment(it, tip, nock) } }
        loadedBolt?.let { bolt ->
            bolt.enabled = state.loaded
            if (state.loaded) place(bolt, nock + grooveForward(facts) * (facts.boltLengthM / 2f), grooveForward(facts))
        }

        // The aim guide, once it can fire.
        val aiming = state.loaded && state.crank.cocked
        val guide = if (aiming) BallistaGame.guide(state.aim, setup.rig) else emptyList()
        guideDots.forEachIndexed { i, dot ->
            val at = guide.getOrNull(i)
            dot.enabled = at != null
            if (at != null) transformOf(dot).position = v(at)
        }

        events.forEach(::sound)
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
        (listOfNotNull(machine, impact, burst) + fireballVoices.values).forEach { it.pause(on) }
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
                fireballs[event.id]?.first?.let { transformOf(burstEntity).position = transformOf(it).position }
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
        if (inRoom) root.removeChild(holder)
        inRoom = false
        holder.destroy()
        nodes = null
    }

    // ---- building ----

    private fun build(
        facts: BallistaInfo,
        carriage: Entity,
        levers: List<Entity>,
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
        loadedBolt = bolt("ballista_bolt_loaded", facts.boltLengthM).also { it.enabled = false; carriage.addChild(it) }

        // The trigger lever on the stock's side, hanging down and back.
        facts.point("trigger")?.let { at ->
            val size = Vector3(BallistaConfig.TRIGGER_WIDTH_M, BallistaConfig.TRIGGER_LENGTH_M, BallistaConfig.TRIGGER_DEPTH_M)
            trigger =
                ModelEntity(MeshResource.createBox(size, 0f), unlit(BallistaConfig.TRIGGER_COLOR)).also {
                    it.setName(TRIGGER_NAME)
                    carriage.addChild(it)
                    transformOf(it).position = Vector3(at.x, at.y - BallistaConfig.TRIGGER_LENGTH_M / 2f, at.z)
                    target(it, ShapeResource.createBox(Vector3(size.x * BallistaConfig.TRIGGER_TARGET_GROW, size.y * BallistaConfig.TRIGGER_TARGET_GROW, size.z * BallistaConfig.TRIGGER_TARGET_GROW)))
                }
        }

        // The crank grips: a box round each knob on its lever (the levers' origins are the windlass's axle).
        val grips = listOf(facts.grip("grip_L"), facts.grip("grip_R"))
        levers.forEachIndexed { i, lever ->
            val knob = grips.getOrNull(i) ?: return@forEachIndexed
            val box = Vector3(BallistaConfig.GRIP_TARGET_M, BallistaConfig.GRIP_TARGET_M, BallistaConfig.GRIP_TARGET_M)
            target(lever, ShapeResource.createBox(box).offsetByTranslation(Vector3(knob.x, knob.y, knob.z)))
        }

        // The rack, on the floor to the right of the handles, with bolts standing in it.
        val base = Vector3(BallistaConfig.RACK_BASE_WIDTH_M, BallistaConfig.RACK_BASE_HEIGHT_M, BallistaConfig.RACK_BASE_DEPTH_M)
        rack =
            ModelEntity(MeshResource.createBox(base, 0f), unlit(BallistaConfig.RACK_COLOR)).also { r ->
                r.setName(RACK_NAME)
                holder.addChild(r)
                transformOf(r).position = Vector3(BallistaConfig.RACK_X_M, BallistaConfig.RACK_BASE_HEIGHT_M / 2f, BallistaConfig.RACK_Z_M)
                val first = -(BallistaConfig.RACK_BOLTS - 1) * BallistaConfig.RACK_BOLT_GAP_M / 2f
                for (k in 0 until BallistaConfig.RACK_BOLTS) {
                    val b = bolt("ballista_rack_bolt_$k", BallistaConfig.RACK_BOLT_LENGTH_M)
                    r.addChild(b)
                    transformOf(b).position = Vector3(first + k * BallistaConfig.RACK_BOLT_GAP_M, BallistaConfig.RACK_BOLT_LENGTH_M / 2f, 0f)
                    transformOf(b).quaternion = turn(Vec3(0f, 1f, 0f))
                }
                val height = BallistaConfig.RACK_BASE_HEIGHT_M + BallistaConfig.RACK_BOLT_LENGTH_M
                target(r, ShapeResource.createBox(Vector3(base.x, height, base.z)).offsetByTranslation(Vector3(0f, height / 2f - BallistaConfig.RACK_BASE_HEIGHT_M / 2f, 0f)))
            }

        val dotMesh = MeshResource.createSphere(BallistaConfig.GUIDE_DOT_M)
        val dotMat = unlit(BallistaConfig.GUIDE_COLOR, BlendingMode.ADD).also { it.setOpacity(BallistaConfig.GUIDE_OPACITY) }
        repeat(BallistaConfigCore.AIM_GUIDE_DOTS) { i ->
            guideDots += ModelEntity(dotMesh, dotMat).also { it.setName("ballista_guide_$i"); it.enabled = false; holder.addChild(it) }
        }
        // A head hit flashes warm, a chest hit's glance cold: a pool of flashes for each.
        val unitSphere = MeshResource.createSphere(1f)
        for ((pool, color) in listOf(sparks to BallistaConfig.SPARK_HEAD_COLOR, chestSparks to BallistaConfig.SPARK_CHEST_COLOR)) {
            repeat(BallistaConfig.SPARKS) { i ->
                val e = ModelEntity(unitSphere, unlit(color, BlendingMode.ADD)).also { it.setName("ballista_spark_${pool.size}_$i"); it.enabled = false; holder.addChild(it) }
                pool += Spark(e, 0L)
            }
        }
    }

    /** A bolt: a shaft along +z, [length] long, with its metal tip at the front. */
    private fun bolt(
        name: String,
        length: Float,
    ): Entity {
        val shaft = ModelEntity(MeshResource.createBox(Vector3(BallistaConfig.BOLT_THICKNESS_M, BallistaConfig.BOLT_THICKNESS_M, length), 0f), unlit(BallistaConfig.BOLT_COLOR))
        shaft.setName(name)
        val tip = ModelEntity(MeshResource.createBox(Vector3(BallistaConfig.BOLT_TIP_THICKNESS_M, BallistaConfig.BOLT_TIP_THICKNESS_M, BallistaConfig.BOLT_TIP_M), 0f), unlit(BallistaConfig.BOLT_TIP_COLOR))
        shaft.addChild(tip)
        transformOf(tip).position = Vector3(0f, 0f, length / 2f)
        return shaft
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
        flying.keys.filter { it !in live }.forEach { id -> flying.remove(id)?.destroy() }
        for (bolt in state.bolts) {
            val e = flying.getOrPut(bolt.id) { bolt("ballista_bolt_${bolt.id}", facts.boltLengthM).also { holder.addChild(it) } }
            val velocity = bolt.velocityAt(state.timeS)
            val dir = velocity.unit()
            place(e, bolt.at(state.timeS) - dir * (facts.boltLengthM / 2f), dir)
        }
        while (flying.size > BallistaConfig.BOLTS_IN_FLIGHT) flying.remove(flying.keys.min())?.destroy()
    }

    private fun drawFireballs(state: BallistaState) {
        val live = state.fireballs.associateBy { it.id }
        fireballs.keys.filter { it !in live }.forEach { id ->
            fireballVoices.remove(id)?.release()
            fireballs.remove(id)?.let { (core, shell) ->
                core.destroy()
                shell.destroy()
            }
        }
        val pulse = 1f + BallistaConfig.FIREBALL_PULSE * sin(2f * PI.toFloat() * BallistaConfig.FIREBALL_PULSE_HZ * state.timeS)
        for (ball in state.fireballs) {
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
        flying.values.forEach { it.destroy() }
        flying.clear()
        fireballVoices.values.forEach { it.release() }
        fireballVoices.clear()
        fireballs.values.forEach { (core, shell) ->
            core.destroy()
            shell.destroy()
        }
        fireballs.clear()
        (sparks + chestSparks).forEach { it.entity.enabled = false }
        guideDots.forEach { it.enabled = false }
        loadedBolt?.enabled = false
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

    /** The turn that points +z along [dir]. */
    private fun turn(dir: Vec3): Quat {
        val (x, y, z, w) = CreatureStaging.fireTurn(listOf(dir.x, dir.y, dir.z))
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
    }
}
