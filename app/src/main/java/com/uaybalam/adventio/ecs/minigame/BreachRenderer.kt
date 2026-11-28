package com.uaybalam.adventio.ecs.minigame

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BreachConfig
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.minigame.Flight
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.breach.BreachBoardPose
import com.uaybalam.adventio.core.minigame.breach.BreachCodec
import com.uaybalam.adventio.core.minigame.breach.BreachEvent
import com.uaybalam.adventio.core.minigame.breach.BreachGame
import com.uaybalam.adventio.core.minigame.breach.BreachInfo
import com.uaybalam.adventio.core.minigame.breach.BreachKind
import com.uaybalam.adventio.core.minigame.breach.BreachPanelInfo
import com.uaybalam.adventio.core.minigame.breach.BreachPose
import com.uaybalam.adventio.core.minigame.breach.BreachPoses
import com.uaybalam.adventio.core.minigame.breach.BreachStaging
import com.uaybalam.adventio.core.minigame.breach.BreachState
import com.uaybalam.adventio.core.minigame.breach.BreachTarget
import com.uaybalam.adventio.core.minigame.breach.BreachTuning
import com.uaybalam.adventio.core.minigame.gate.GateCodec
import com.uaybalam.adventio.core.minigame.gate.GateGame
import com.uaybalam.adventio.core.minigame.gate.GateInfo
import com.uaybalam.adventio.core.minigame.gate.GatePose
import com.uaybalam.adventio.core.minigame.gate.GatePoses
import com.uaybalam.adventio.core.minigame.gate.GateSetup
import com.uaybalam.adventio.core.minigame.gate.GateStep
import com.uaybalam.adventio.core.minigame.gate.Quat4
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
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Hold the Gate in the room (2026-11-27): Gatehouse Lockdown's `minigame/gate.glb`, barred, with `breach_kit.glb`'s pieces
 * hung on it (tools/blender/build_breach_kit.py; `breach.json` says where), standing where GateStaging places a gate. One
 * holder entity under the room's root carries it all in the yard frame (x right, y up, z back toward the player), and
 * its OpacityControllerComponent fades it in and out. Every frame [update] copies BreachPoses' pose onto the gate's
 * nodes (each from its barred pose, which is GatePoses' last step on top of its rest, so a node's own transform stays:
 * F24): the leaves' jolt, the knocked bolts and drawbar, the loose hinge pins, each panel's cracks, hole, board and axe,
 * the beacons over the damage, and the hammer at the part being hammered; and it plays the events' sounds where they
 * happen (the ram behind the gate, the hammer at its head, the rest at the gate). Each part is a gesture target, a plain
 * entity with Interactable + Collision (PICO's click combination) round breach.json's box; [hitOf] says which part an
 * entity is. It loads its own copy of the gate, apart from GateRenderer's, so the two never share a pose. Main thread only.
 */
class BreachRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    /** A node the poses move, and its rest (its own transform in the model). */
    private class Node(val entity: Entity, val rest: Vector3, val restTurn: Quat4)

    /** A board: its pivot (placed and turned on the leaf), its plank (scaled to the panel's width) and its nails. */
    private class Board(val pivot: Entity, val plank: Entity, val nails: List<Entity>, val scaleX: Float)

    private class Panel(
        val info: BreachPanelInfo,
        val cracks: List<Entity>,
        val hole: Entity,
        val holeScale: Vector3,
        val board: Board,
        val falling: Board,
        val axe: Entity,
    )

    private class Pin(val entity: Entity, val rest: Vector3)

    private class Nodes(
        val leafL: Node,
        val leafR: Node,
        val topBolt: Node,
        val drawbar: Node,
        val crank: Node,
        val haspU: Node,
        val haspL: Node,
        val lockU: Node,
        val lockL: Node,
        val bodyU: Node,
        val bodyL: Node,
        val floorL: Node,
        val floorR: Node,
    )

    private val holder = Entity().also { it.setName(HOLDER_NAME) }
    private var info: BreachInfo? = null
    private var gateInfo: GateInfo? = null
    private var gate: Entity? = null
    private var kit: Entity? = null
    private var nodes: Nodes? = null
    private var barred: GatePose? = null
    private val panels = mutableMapOf<BreachTarget, Panel>()
    private val pins = mutableMapOf<BreachTarget, Pin>()
    private val parents = mutableMapOf<BreachTarget, Entity>()
    private val aims = mutableMapOf<BreachTarget, Entity>()
    private val hits = mutableMapOf<String, BreachTarget>()
    private val beacons = mutableMapOf<BreachTarget, List<Entity>>()
    private val beaconMaterials = mutableListOf<UnlitMaterial>()
    private val hammerPivot = Entity().also { it.setName("breach_hammer") }
    private val hammerSwing = Entity().also { it.setName("breach_hammer_swing") }
    private var aimSizes: Pair<Float, Float>? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var inRoom = false
    private var disposed = false

    // Its sounds (SoundConfigCore.BREACH_SOUNDS and three of the gate's): the gate's wood and iron, the hammer, the ram.
    private val gateVoiceEntity = Entity().also { it.setName("breach_voice") }
    private val hammerVoiceEntity = Entity().also { it.setName("breach_hammer_voice") }
    private val ramVoiceEntity = Entity().also { it.setName("breach_ram") }
    private var gateVoice: SoundEmitter? = null
    private var hammerVoice: SoundEmitter? = null
    private var ramVoice: SoundEmitter? = null
    private var soundsPaused = false

    /** The models have loaded; the game can be offered. */
    val ready: Boolean get() = nodes != null

    /** Called once the models have loaded. */
    var onReady: (() -> Unit)? = null

    /** A model or the facts wouldn't load (logged `breach_missing`): the breach can't be played this time. */
    var failed = false
        private set

    /** Called when loading failed (the story then goes on without the breach). */
    var onFailed: (() -> Unit)? = null

    /** The holder, which the HUD's panel hangs on. */
    val anchor: Entity get() = holder

    /** The facts it loaded: the game's neighbours for the press snap, and the knocks for the poses. */
    val facts: BreachInfo? get() = info

    /** breach.json's neighbours, by target, for the game's press snap. */
    val neighbours: Map<BreachTarget, List<BreachTarget>>
        get() = info?.let { facts -> BreachTarget.entries.associateWith { facts.neighboursOf(it) } }.orEmpty()

    val summary: String
        get() {
            val state = if (ready) "ready" else if (loadJob?.isActive == true) "loading" else if (failed) "failed" else "none"
            return "$state,${if (inRoom) "shown" else "hidden"},beacons=${beacons.values.count { list -> list.any { it.enabled } }}," +
                "boards=${panels.values.count { it.board.pivot.enabled }}"
        }

    /** Loads the facts and the models off the main thread, once. */
    @MainThread
    fun preload() {
        if (nodes != null || loadJob?.isActive == true || disposed || failed) return
        val started = clock()
        loadJob =
            scope.launch {
                val facts =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val breach = assets.open("${BreachConfig.FOLDER}/${BreachConfig.FACTS}").bufferedReader().use { BreachCodec.info(it.readText()) }
                            val gate = assets.open("${GateConfig.FOLDER}/${GateConfig.FACTS}").bufferedReader().use { GateCodec.info(it.readText()) }
                            breach to gate
                        }
                    }.getOrElse {
                        if (it is CancellationException) throw it
                        CyLog.evt("breach_missing", "file" to BreachConfig.FACTS, "reason" to it.javaClass.simpleName)
                        fail()
                        return@launch
                    }
                val (breachFacts, gateFacts) = facts
                val loaded = listOf(breachFacts.files.gate, breachFacts.files.kit).map { loadModel(it) }
                if (disposed || loaded.any { it == null }) {
                    loaded.forEach { it?.destroy() }
                    if (!disposed) fail()
                    return@launch
                }
                val (gateModel, kitModel) = loaded.map { it!! }
                val ring =
                    runCatching { withContext(Dispatchers.Default) { TextureResource.create(ReticleArt.ring()) } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("breach_beacon_missing", "reason" to it.javaClass.simpleName)
                            null
                        }
                val found = find(gateFacts, gateModel)
                val built =
                    found != null &&
                        runCatching { build(breachFacts, gateFacts, gateModel, kitModel, found, ring) }.getOrElse {
                            CyLog.evt("breach_missing", "file" to breachFacts.files.kit, "reason" to it.javaClass.simpleName, "message" to it.message)
                            false
                        }
                if (!built) {
                    gateModel.destroy()
                    kitModel.destroy()
                    fail()
                    return@launch
                }
                CyLog.evt("breach_loaded", "ms" to clock() - started, "targets" to aims.size, "panels" to panels.size, "pins" to pins.size, "ring" to (ring != null))
                onReady?.invoke()
            }
    }

    private fun fail() {
        failed = true
        onFailed?.invoke()
    }

    /** `minigame/<file>`, or null (logged) when it won't load. */
    private suspend fun loadModel(file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://${BreachConfig.FOLDER}/$file") }
            .getOrElse {
                if (it is CancellationException) throw it
                CyLog.evt("breach_missing", "file" to file, "reason" to it.javaClass.simpleName)
                null
            }

    /** Every gate node the poses move, or null (logged) when one is missing. */
    private fun find(
        facts: GateInfo,
        model: Entity,
    ): Nodes? {
        val n = facts.nodes
        val missing = mutableListOf<String>()
        fun node(name: String): Node? {
            val e = model.findEntity(name)
            if (e == null) {
                missing += name
                return null
            }
            val t = transformOf(e)
            return Node(e, t.position, t.quaternion.let { Quat4(it.x, it.y, it.z, it.w) })
        }
        val found = listOf(n.leafL, n.leafR, n.topBolt, n.drawbar, n.crank, n.haspU, n.haspL, n.lockU, n.lockL, n.bodyU, n.bodyL, n.floorL, n.floorR).map { node(it) }
        if (missing.isNotEmpty()) {
            CyLog.evt("breach_missing", "file" to "nodes", "reason" to "gate_nodes", "names" to missing.joinToString("|"))
            return null
        }
        val f = found.map { it!! }
        return Nodes(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9], f[10], f[11], f[12])
    }

    /** Stands the gate where [placement] says, barred and whole, with the targets grown as [tuned] says; and fades it in. */
    @MainThread
    fun show(
        placement: RangePlacement,
        tuned: BreachTuning = BreachTuning.DEFAULT,
    ) {
        if (!ready) return
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(Vector3(placement.origin.x, placement.origin.y, placement.origin.z), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawToStage(0f), 0f).toQuat(), null)
        aim(tuned)
        update(BreachGame.start(0L, tuned.rules), emptyList(), placement.eye)
        if (!inRoom) {
            holder.components.set(OpacityControllerComponent(0f))
            root.addChild(holder)
            inRoom = true
        }
        fade(to = 1f)
        CyLog.evt("breach_show", "origin" to fmt(placement.origin), "yaw" to "%.1f".format(placement.yawToStage(0f)), "eye" to fmt(placement.eye))
    }

    /** Fades the gate out and takes it from the room. */
    @MainThread
    fun hide() {
        if (!inRoom) return
        fade(to = 0f) {
            root.removeChild(holder)
            inRoom = false
        }
        CyLog.evt("breach_hide")
    }

    /** The gate as [state] has it, seen from [eye] (yard frame): called once a frame while the game runs, and while it holds its end. */
    @MainThread
    fun update(
        state: BreachState,
        events: List<BreachEvent>,
        eye: Vec3,
    ) {
        val facts = info ?: return
        if (!ready) return
        apply(BreachPoses.of(state, facts.knock), eye)
        events.forEach(::sound)
    }

    /** Holds every sound with the run's pause, or lets them go on. */
    @MainThread
    fun setPaused(on: Boolean) {
        if (on == soundsPaused) return
        soundsPaused = on
        listOfNotNull(gateVoice, hammerVoice, ramVoice).forEach { it.pause(on) }
    }

    /** Which part [entity] is, for the gestures; null for anything else (or while the gate isn't in the room). */
    @MainThread
    fun hitOf(entity: Entity?): BreachTarget? {
        if (entity == null || !inRoom) return null
        val name = runCatching { entity.getName() }.getOrNull() ?: return null
        return hits[name]
    }

    @MainThread
    fun dispose() {
        disposed = true
        listOfNotNull(gateVoice, hammerVoice, ramVoice).forEach { it.release() }
        loadJob?.cancel()
        fadeJob?.cancel()
        if (inRoom) root.removeChild(holder)
        inRoom = false
        if (nodes == null) listOf(hammerPivot, hammerSwing, gateVoiceEntity, hammerVoiceEntity, ramVoiceEntity).forEach { it.destroy() }
        holder.destroy()
        kit?.destroy()
        kit = null
        nodes = null
    }

    // ---- building ----

    /** Hangs the kit's pieces on the gate, makes the targets, the beacons and the hammer; false (logged) when the kit lacks a piece. */
    private fun build(
        facts: BreachInfo,
        gateFacts: GateInfo,
        gateModel: Entity,
        kitModel: Entity,
        found: Nodes,
        ring: TextureResource?,
    ): Boolean {
        val missing = mutableListOf<String>()
        fun piece(name: String): Entity? = kitModel.findEntity(name) ?: null.also { missing += name }
        fun gateNode(name: String): Entity? = (if (runCatching { gateModel.getName() }.getOrNull() == name) gateModel else gateModel.findEntity(name)) ?: null.also { missing += name }
        val board = piece(facts.pieces.board)
        val nail = piece(facts.pieces.nail)
        val hammer = piece(facts.pieces.hammer)
        val axe = piece(facts.pieces.axe)
        val panelParts =
            BreachTarget.PANELS.associateWith { target ->
                val p = facts.panel(target).also { if (it == null) missing += target.id }
                p?.let { Triple(it, gateNode(it.node), it.cracks.map(::piece) + piece(it.hole)) }
            }
        val pinParts =
            BreachTarget.entries.filter { it.kind == BreachKind.HINGE }.associateWith { target ->
                val p = facts.hinge(target).also { if (it == null) missing += target.id }
                p?.let { Pair(gateNode(it.node), piece(it.pin)) }
            }
        val lockParents =
            BreachTarget.entries.filter { it.kind == BreachKind.LOCK }.associateWith { target ->
                val p = facts.lock(target).also { if (it == null) missing += target.id }
                p?.let { gateNode(it.node) }
            }
        if (missing.isNotEmpty() || board == null || nail == null || hammer == null || axe == null) {
            CyLog.evt("breach_missing", "file" to facts.files.kit, "reason" to "nodes", "names" to missing.joinToString("|"))
            return false
        }
        info = facts
        gateInfo = gateFacts
        gate = gateModel
        kit = kitModel
        holder.addChild(gateModel)
        barred = GatePoses.of(BARRED, GateSetup(DEFAULT_EYE, gateFacts.rig))

        for ((target, parts) in panelParts) {
            val (p, leaf, pieces) = parts ?: continue
            leaf ?: continue
            val cracks = pieces.dropLast(1).map { requireNotNull(it) }
            val hole = requireNotNull(pieces.last())
            (cracks + hole).forEach { e ->
                leaf.addChild(e)
                e.enabled = false
            }
            val width = p.rect[1] - p.rect[0]
            val scaleX = min(1f, (width + BOARD_OVERHANG_M) / facts.board.size[0])
            val axeCopy = copy(axe).also { it.enabled = false; leaf.addChild(it) }
            panels[target] =
                Panel(
                    info = p,
                    cracks = cracks,
                    hole = hole,
                    holeScale = transformOf(hole).scaleVector,
                    board = makeBoard(target, "board", leaf, board, nail, facts, scaleX),
                    falling = makeBoard(target, "falling", leaf, board, nail, facts, scaleX).also { it.pivot.components.set(OpacityControllerComponent(1f)) },
                    axe = axeCopy,
                )
            parents[target] = leaf
        }
        for ((target, parts) in pinParts) {
            val (parent, pin) = parts ?: continue
            if (parent == null || pin == null) continue
            parent.addChild(pin)
            pins[target] = Pin(pin, transformOf(pin).position)
            parents[target] = parent
        }
        for ((target, parent) in lockParents) parents[target] = parent ?: continue

        // The targets: a plain entity per part, under its node, carrying its box (grown, and never too thin to aim at).
        for (target in BreachTarget.entries) {
            val parent = parents[target] ?: continue
            val entity = Entity().also { it.setName(TARGET_PREFIX + target.id) }
            parent.addChild(entity)
            entity.components.set(InteractableComponent())
            aims[target] = entity
            hits[TARGET_PREFIX + target.id] = target
        }
        aim(BreachTuning.DEFAULT)

        // The beacons: a unit square (facing +z) carrying the ring, one per part and severity, tinted by the severity.
        if (ring != null) {
            BreachConfig.BEACON_TINTS.forEach { tint ->
                beaconMaterials +=
                    UnlitMaterial.create(BlendingMode.ADD).also {
                        it.setBaseColor(tint)
                        it.setBaseColorTexture(ring)
                        it.setApplyToneMapping(false)
                        it.setCullingMode(MaterialCullingMode.NONE)
                        it.setDepthWrite(false)
                        it.setDepthTest(false)
                    }
            }
            val plane = MeshResource.createPlane(1f, 1f)
            for (target in BreachTarget.entries) {
                beacons[target] =
                    beaconMaterials.mapIndexed { i, material ->
                        ModelEntity(plane, material).also {
                            it.setName("breach_beacon_${target.id}_${i + 1}")
                            it.enabled = false
                            holder.addChild(it)
                        }
                    }
            }
        }

        // The hammer: a pivot at its grip, turned as the prototype held it, and a swing inside it.
        holder.addChild(hammerPivot)
        hammerPivot.addChild(hammerSwing)
        hammerSwing.addChild(copy(hammer))
        hammerPivot.enabled = false
        transformOf(hammerPivot).quaternion = q(BreachStaging.hammerTurn)

        // The sounds' places.
        holder.addChild(gateVoiceEntity)
        transformOf(gateVoiceEntity).position = Vector3(BreachConfig.GATE_VOICE_X_M, BreachConfig.GATE_VOICE_Y_M, BreachConfig.GATE_VOICE_Z_M)
        hammerSwing.addChild(hammerVoiceEntity)
        transformOf(hammerVoiceEntity).position = v(BreachInfo.vec(facts.hammer.headM))
        holder.addChild(ramVoiceEntity)
        transformOf(ramVoiceEntity).position = v(BreachStaging.ram)
        gateVoice = sounds.emitter(gateVoiceEntity, "breach")
        hammerVoice = sounds.emitter(hammerVoiceEntity, "breach_hammer")
        ramVoice = sounds.emitter(ramVoiceEntity, "breach_ram")
        nodes = found
        return true
    }

    /** A copy of a kit piece (its whole subtree); a piece that won't copy fails the load. */
    private fun copy(template: Entity): Entity = requireNotNull(template.clone(RECURSIVE)) { "${template.getName()} won't copy" }

    /** A board for [target]'s panel on [leaf]: its plank and its four nails on a pivot the poses place. */
    private fun makeBoard(
        target: BreachTarget,
        kind: String,
        leaf: Entity,
        board: Entity,
        nail: Entity,
        facts: BreachInfo,
        scaleX: Float,
    ): Board {
        val pivot = Entity().also { it.setName("breach_${kind}_${target.id}") }
        leaf.addChild(pivot)
        val plank = copy(board).also { pivot.addChild(it) }
        transformOf(plank).scaleVector = Vector3(scaleX, 1f, 1f)
        val nails =
            facts.board.nails.map { at ->
                copy(nail).also {
                    pivot.addChild(it)
                    transformOf(it).position = Vector3(at[0] * scaleX, at[1], at[2])
                    it.enabled = false
                }
            }
        pivot.enabled = false
        return Board(pivot, plank, nails, scaleX)
    }

    /** Gives every target its box grown as [tuned] says, unless it already carries that growth (logged `breach_aim` after the first). */
    private fun aim(tuned: BreachTuning) {
        val facts = info ?: return
        val sizes = tuned.targetGrow to tuned.targetMinM
        if (sizes == aimSizes) return
        val first = aimSizes == null
        aimSizes = sizes
        for ((target, entity) in aims) {
            val box = facts.box(target) ?: continue
            val size = box.grown(tuned.targetGrow, tuned.targetMinM)
            val ok =
                runCatching {
                    entity.components.set(CollisionComponent(listOf(ShapeResource.createBox(v(size)).offsetByTranslation(Vector3(box.center[0], box.center[1], box.center[2]))), PhysicsMaterialResource()))
                }
            if (ok.isFailure) CyLog.evt("breach_target_failed", "target" to target.id, "error" to ok.exceptionOrNull()?.javaClass?.simpleName)
        }
        if (!first) CyLog.evt("breach_aim", "grow" to tuned.targetGrow, "min_m" to tuned.targetMinM, "targets" to aims.size)
    }

    // ---- per frame ----

    /** Copies [pose] onto the gate's nodes, its pieces, the beacons and the hammer (seen from [eye]). */
    private fun apply(
        pose: BreachPose,
        eye: Vec3,
    ) {
        val n = nodes ?: return
        val b = barred ?: return
        val facts = info ?: return
        turn(n.leafL, Quat4.yaw(b.leafLDeg + pose.leafLDeg))
        turn(n.leafR, Quat4.yaw(b.leafRDeg + pose.leafRDeg))
        move(n.topBolt, Vec3(b.topBoltM - pose.topBoltM, 0f, 0f))
        move(n.drawbar, Vec3(b.drawbarM - pose.drawbarM, 0f, 0f))
        turn(n.crank, Quat4.roll(b.crankDeg + pose.crankDeg))
        move(n.floorL, Vec3(0f, b.floorLM + pose.floorLM, 0f))
        turn(n.floorL, Quat4.yaw(b.floorLDeg + pose.floorLDeg))
        move(n.floorR, Vec3(0f, b.floorRM + pose.floorRM, 0f))
        turn(n.floorR, Quat4.yaw(b.floorRDeg + pose.floorRDeg))
        turn(n.haspU, Quat4.yaw(b.haspUDeg))
        turn(n.haspL, Quat4.yaw(b.haspLDeg))
        move(n.lockU, b.lockU)
        move(n.lockL, b.lockL)
        move(n.bodyU, Vec3(0f, b.bodyUM, 0f))
        move(n.bodyL, Vec3(0f, b.bodyLM, 0f))
        for ((target, rise) in pose.pins) {
            val pin = pins[target] ?: continue
            transformOf(pin.entity).position = Vector3(pin.rest.x, pin.rest.y + rise, pin.rest.z)
        }
        for ((target, look) in pose.panels) {
            val panel = panels[target] ?: continue
            panel.cracks.forEachIndexed { i, crack -> crack.enabled = i + 1 == look.crack }
            panel.hole.enabled = look.hole > 0f
            if (look.hole > 0f) transformOf(panel.hole).scaleVector = Vector3(panel.holeScale.x * look.hole, panel.holeScale.y * look.hole, panel.holeScale.z * look.hole)
            board(panel, panel.board, look.board, facts)
            board(panel, panel.falling, look.falling, facts)
            val axe = look.axe
            panel.axe.enabled = axe != null
            if (axe != null) {
                val t = transformOf(panel.axe)
                t.position = Vector3(panel.info.center[0], panel.info.center[1], facts.axe.backZ + facts.axe.thrustM * axe.thrust)
                t.quaternion = q(Quat4.yaw(axe.yawDeg))
            }
        }
        beacons(pose, eye)
        hammer(pose, facts)
    }

    /** A board as [look] has it (a nailed one dropping in, or a broken one falling away), or hidden. */
    private fun board(
        panel: Panel,
        board: Board,
        look: BreachBoardPose?,
        facts: BreachInfo,
    ) {
        board.pivot.enabled = look != null
        look ?: return
        val r = panel.info.rect
        val height = r[3] - r[2]
        val k = look.fallen
        val t = transformOf(board.pivot)
        t.position =
            Vector3(
                (r[0] + r[1]) / 2f + look.spin * BOARD_FALL_SIDE_M * k,
                (r[2] + r[3]) / 2f + look.shift * height - BOARD_FALL_DROP_M * k * k,
                panel.info.frontZ + facts.board.size[2] / 2f + look.dropM + BOARD_FALL_OUT_M * k,
            )
        t.quaternion = q(Quat4.roll(look.tiltDeg + look.spin * BOARD_FALL_SPIN_DEG * k))
        board.nails.forEachIndexed { i, nail -> nail.enabled = i < look.nails }
        board.pivot.components.get<OpacityControllerComponent>()?.opacity = 1f - k
    }

    /** Each damaged part's beacon of its severity, at its strike point nudged toward the eyes and turned to them. */
    private fun beacons(
        pose: BreachPose,
        eye: Vec3,
    ) {
        val facts = info ?: return
        for (severity in 1..beaconMaterials.size) {
            val opacity = pose.beacons.values.firstOrNull { it.severity == severity }?.opacity ?: continue
            beaconMaterials[severity - 1].setOpacity(opacity.coerceIn(0f, 1f))
        }
        for ((target, list) in beacons) {
            val look = pose.beacons[target]
            list.forEachIndexed { i, beacon -> beacon.enabled = look != null && look.severity == i + 1 }
            look ?: continue
            val parent = parents[target] ?: continue
            val strike = facts.strike(target) ?: continue
            val c = holder.convertPositionFrom(v(strike), parent).let { Vec3(it.x, it.y, it.z) }
            val toEye = Vec3(eye.x - c.x, eye.y - c.y, eye.z - c.z)
            val length = sqrt(toEye.x * toEye.x + toEye.y * toEye.y + toEye.z * toEye.z).coerceAtLeast(MIN_LENGTH)
            val k = BreachConfig.BEACON_TOWARD_EYE_M / length
            val beacon = list[look.severity - 1]
            val t = transformOf(beacon)
            t.position = Vector3(c.x + toEye.x * k, c.y + toEye.y * k, c.z + toEye.z * k)
            val (x, y, z, w) = Flight.upright(toEye)
            t.quaternion = Quat(x, y, z, w)
            t.scaleVector = Vector3(look.scaleM, look.scaleM, look.scaleM)
        }
    }

    /** The hammer at the part being hammered, its face on the strike point, swung up as the pose says; hidden otherwise. */
    private fun hammer(
        pose: BreachPose,
        facts: BreachInfo,
    ) {
        val h = pose.hammer
        val parent = h?.let { parents[it.target] }
        val strike = h?.let { facts.strike(it.target) }
        if (h == null || parent == null || strike == null) {
            hammerPivot.enabled = false
            return
        }
        val at = holder.convertPositionFrom(v(strike), parent).let { Vec3(it.x, it.y, it.z) }
        transformOf(hammerPivot).position = v(BreachStaging.hammerAt(at, BreachInfo.vec(facts.hammer.headM)))
        transformOf(hammerSwing).quaternion = q(Quat4.roll(h.swingDeg))
        hammerPivot.enabled = true
    }

    private fun sound(event: BreachEvent) {
        when (event) {
            is BreachEvent.Blow -> ramVoice?.once(SoundConfigCore.BREACH_RAM)
            is BreachEvent.Damaged ->
                gateVoice?.once(
                    when (event.target.kind) {
                        BreachKind.PANEL -> SoundConfigCore.BREACH_CRACK
                        BreachKind.HINGE -> SoundConfigCore.BREACH_CREAK
                        BreachKind.LOCK -> SoundConfigCore.GATE_CLUNK
                    },
                )
            is BreachEvent.BoardBroke, is BreachEvent.OverHit -> gateVoice?.once(SoundConfigCore.BREACH_CRACK)
            is BreachEvent.Axe -> gateVoice?.once(SoundConfigCore.BREACH_CHOP)
            is BreachEvent.Strike -> hammerVoice?.once(SoundConfigCore.BREACH_CLINK)
            is BreachEvent.Repaired -> if (event.level == 0 && event.target.kind != BreachKind.PANEL) gateVoice?.once(SoundConfigCore.GATE_CLUNK)
            is BreachEvent.BoardDown -> gateVoice?.once(SoundConfigCore.BREACH_KNOCK)
            is BreachEvent.Nail -> gateVoice?.once(SoundConfigCore.BREACH_CLINK)
            is BreachEvent.Tick -> gateVoice?.once(SoundConfigCore.GATE_TICK)
            is BreachEvent.Over -> gateVoice?.once(if (event.result == MinigameResult.WIN) SoundConfigCore.GATE_CHIME else SoundConfigCore.BREACH_BURST)
            else -> Unit
        }
    }

    // ---- helpers ----

    private fun turn(
        node: Node,
        by: Quat4,
    ) {
        transformOf(node.entity).quaternion = q(node.restTurn * by)
    }

    private fun move(
        node: Node,
        by: Vec3,
    ) {
        transformOf(node.entity).position = Vector3(node.rest.x + by.x, node.rest.y + by.y, node.rest.z + by.z)
    }

    private fun fade(
        to: Float,
        then: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 0f
        fadeJob =
            scope.launch {
                val steps = (BreachConfig.FADE_MS / BreachConfig.FADE_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(BreachConfig.FADE_STEP_MS)
                    holder.components.get<OpacityControllerComponent>()?.opacity = from + (to - from) * step / steps
                }
                then?.invoke()
            }
    }

    private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun v(p: Vec3) = Vector3(p.x, p.y, p.z)

    private fun q(t: Quat4) = Quat(t.x, t.y, t.z, t.w)

    private fun fmt(p: Vec3) = "%.3f,%.3f,%.3f".format(p.x, p.y, p.z)

    private companion object {
        const val HOLDER_NAME = "breach_holder"
        const val TARGET_PREFIX = "breach_"
        const val MIN_LENGTH = 1e-4f

        /** A board overhangs its panel by this much in all (it's cut to the panel's width, never longer than the kit's). */
        const val BOARD_OVERHANG_M = 0.06f

        /** A broken board falls away: sideways, down and toward the player as it spins and fades (the prototype's ×3). */
        const val BOARD_FALL_SIDE_M = 0.09f
        const val BOARD_FALL_DROP_M = 0.36f
        const val BOARD_FALL_OUT_M = 0.18f
        const val BOARD_FALL_SPIN_DEG = 46f

        val RECURSIVE = Entity.CloneOptions(recursive = true)

        /** The eyes the barred pose is computed for: GatePoses uses them only for the keys and beacons, which the breach hides. */
        val DEFAULT_EYE = Vec3(0f, 1.6f, 2.8f)

        /** The gate barred: every step done, both floor bolts down. */
        val BARRED = GateGame.start(0L).copy(stepIndex = GateStep.entries.size, floorSet = GateStep.FLOOR.parts.toSet())
    }
}
