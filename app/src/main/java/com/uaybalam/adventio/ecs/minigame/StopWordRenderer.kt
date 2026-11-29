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
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.StopWordConfig
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.Flight
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.stopword.CablePiece
import com.uaybalam.adventio.core.minigame.stopword.CablePose
import com.uaybalam.adventio.core.minigame.stopword.ModelBox
import com.uaybalam.adventio.core.minigame.stopword.NineTongue
import com.uaybalam.adventio.core.minigame.stopword.Shards
import com.uaybalam.adventio.core.minigame.stopword.StopWordClues
import com.uaybalam.adventio.core.minigame.stopword.StopWordCodec
import com.uaybalam.adventio.core.minigame.stopword.StopWordEvent
import com.uaybalam.adventio.core.minigame.stopword.StopWordGame
import com.uaybalam.adventio.core.minigame.stopword.StopWordInfo
import com.uaybalam.adventio.core.minigame.stopword.StopWordLamp
import com.uaybalam.adventio.core.minigame.stopword.StopWordPhase
import com.uaybalam.adventio.core.minigame.stopword.StopWordPose
import com.uaybalam.adventio.core.minigame.stopword.StopWordPoses
import com.uaybalam.adventio.core.minigame.stopword.StopWordRules
import com.uaybalam.adventio.core.minigame.stopword.StopWordSetup
import com.uaybalam.adventio.core.minigame.stopword.StopWordStaging
import com.uaybalam.adventio.core.minigame.stopword.StopWordState
import com.uaybalam.adventio.core.minigame.stopword.StopWordTuning
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.MaterialSlots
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
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** The console's gesture targets: the pads (the left is the scanner's, the right the truth-teller's), the front pane and the lever. */
enum class StopWordHit { PAD_L, PAD_R, GLASS, LEVER }

/**
 * The Last Word in the room (2026-11-29): `minigame/nine_console.glb`, `nine_lever.glb` and `nine_cable.glb`
 * (tools/blender/build_nine_console.py; `stopword.json` says which nodes are which) standing where StopWordStaging places
 * them. One holder entity under the room's root carries everything in the console frame (x right, y up, z back toward the
 * player): the console at its origin, the lever's pedestal on its own holder to the right, and the four cables, each
 * strung from copies of the cable model's links and head. Its OpacityControllerComponent fades the whole of it in and out.
 * Every frame [update] copies StopWordPoses' pose onto the models: the cables' pieces, the lever, the pane and its shards,
 * the lamp, the beacon and the console's lights, and the ring over the part to use next; and it plays the events' sounds
 * where they happen. Nine's words and the scanner are the room's attachment panels on the holder (RoomSession.hangPanel).
 * The gesture targets are plain entities with Interactable + Collision + HoverEffect (F121); [hitOf] says which one an
 * entity is. Main thread only.
 */
class StopWordRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    /** A node the poses move, and its rest (its own transform in the model: F24). */
    private class Node(val entity: Entity, val rest: Vector3, val restTurn: Quat4)

    /** A cable's copies: its head and its links, from the head back; and the pose they were last set to. */
    private class Cable(val head: Entity, val links: List<Entity>, var last: CablePose? = null)

    /** A glowing material, its own light, and the factor it's at. */
    private class Light(val material: PhysicallyBasedMaterial, val own: Color4, var at: Float = 1f)

    private class Aim(val entity: Entity, val box: ModelBox)

    private class Models(
        val lever: Node,
        val pane: Entity,
        val shards: List<Node>,
        val cables: List<Cable>,
        val lights: List<Light>,
        val lamp: PhysicallyBasedMaterial?,
        val beacon: Light?,
    )

    private val holder = Entity().also { it.setName(HOLDER_NAME) }
    private val leverHolder = Entity().also { it.setName("stopword_lever_holder") }
    private var info: StopWordInfo? = null
    private var models: Models? = null
    private var cableModel: Entity? = null
    private val aims = mutableMapOf<StopWordHit, Aim>()
    private var aimSizes: Pair<Float, Float>? = null
    private var tuning = StopWordTuning.DEFAULT
    private var ring: ModelEntity? = null
    private var ringMaterial: UnlitMaterial? = null
    private var lampAt: StopWordLamp? = null
    private var shardsAt: Float? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var inRoom = false
    private var hiding = false
    private var disposed = false

    // Its sounds (SoundConfigCore.STOPWORD_SOUNDS, the tower's hum and shutdown, the gate's tick): the screen, the lever's
    // case, and a voice at each side for the cables.
    private val screenVoiceEntity = Entity().also { it.setName("stopword_voice") }
    private val leverVoiceEntity = Entity().also { it.setName("stopword_lever_voice") }
    private val cableVoiceEntities = listOf(-1f, 1f).map { s -> Entity().also { it.setName("stopword_cable_voice_${if (s < 0f) "l" else "r"}") } }
    private var screenVoice: SoundEmitter? = null
    private var leverVoice: SoundEmitter? = null
    private var cableVoices: List<SoundEmitter> = emptyList()
    private var soundsPaused = false

    /** Nine's tongue, once loaded: the glyphs the words panel draws. */
    var tongue: NineTongue? = null
        private set

    /** The models have loaded; the game can be offered. */
    val ready: Boolean get() = models != null

    /** Called once the models have loaded. */
    var onReady: (() -> Unit)? = null

    /** A model or the facts wouldn't load (logged `stopword_missing`): the game can't be played this time. */
    var failed = false
        private set

    /** Called when loading failed. */
    var onFailed: (() -> Unit)? = null

    /** The holder, which the words' panel and the scanner hang on. */
    val anchor: Entity get() = holder

    val summary: String
        get() {
            val state = if (ready) "ready" else if (loadJob?.isActive == true) "loading" else if (failed) "failed" else "none"
            val up = models?.cables?.count { (it.last?.rise ?: 0f) > 0f } ?: 0
            return "$state,${if (inRoom) "shown" else "hidden"},cables=$up,links=${models?.cables?.sumOf { c -> c.links.count { it.enabled } } ?: 0},pane=${models?.pane?.enabled ?: "-"}"
        }

    /** Loads the facts, the glyphs and the models off the main thread, once. */
    @MainThread
    fun preload() {
        if (models != null || loadJob?.isActive == true || disposed || failed) return
        val started = clock()
        loadJob =
            scope.launch {
                val read =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val facts = StopWordCodec.info(text(StopWordConfig.FACTS))
                            facts to StopWordCodec.tongue(text(facts.files.glyphs))
                        }
                    }.getOrElse {
                        if (it is CancellationException) throw it
                        CyLog.evt("stopword_missing", "file" to StopWordConfig.FACTS, "reason" to it.javaClass.simpleName)
                        fail()
                        return@launch
                    }
                val (facts, glyphs) = read
                val loaded = facts.files.models.map { loadModel(it) }
                if (disposed || loaded.any { it == null }) {
                    loaded.forEach { it?.destroy() }
                    if (!disposed) fail()
                    return@launch
                }
                val (console, lever, cable) = loaded.map { it!! }
                // The ring, painted off the main thread; without it the scanner still says what's next.
                val texture =
                    runCatching { withContext(Dispatchers.Default) { TextureResource.create(ReticleArt.ring()) } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("stopword_ring_missing", "reason" to it.javaClass.simpleName)
                            null
                        }
                val built =
                    runCatching { build(facts, console, lever, cable, texture) }.getOrElse {
                        if (it is CancellationException) throw it
                        CyLog.evt("stopword_missing", "file" to facts.files.console, "reason" to it.javaClass.simpleName, "message" to it.message)
                        null
                    }
                if (built == null) {
                    listOf(console, lever, cable).forEach { it.destroy() }
                    fail()
                    return@launch
                }
                info = facts
                tongue = glyphs
                cableModel = cable
                models = built
                aim(StopWordTuning.DEFAULT)
                CyLog.evt(
                    "stopword_loaded",
                    "ms" to clock() - started,
                    "targets" to aims.size,
                    "shards" to built.shards.size,
                    "links" to built.cables.sumOf { it.links.size },
                    "lights" to built.lights.size,
                    "lamp" to (built.lamp != null),
                    "beacon" to (built.beacon != null),
                    "ring" to (texture != null),
                )
                onReady?.invoke()
            }
    }

    private fun text(file: String): String = assets.open("${StopWordConfig.FOLDER}/$file").bufferedReader().use { it.readText() }

    private fun fail() {
        failed = true
        onFailed?.invoke()
    }

    /** `minigame/<file>`, or null (logged) when it won't load. */
    private suspend fun loadModel(file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://${StopWordConfig.FOLDER}/$file") }
            .getOrElse {
                if (it is CancellationException) throw it
                CyLog.evt("stopword_missing", "file" to file, "reason" to it.javaClass.simpleName)
                null
            }

    /**
     * Stands the console where [placement] says, its lever and targets as [tuned], as a game by [rules] starts (or as [start]
     * has it: the lever's part, after the stop word); and fades it in.
     */
    @MainThread
    fun show(
        placement: RangePlacement,
        tuned: StopWordTuning,
        rules: StopWordRules,
        from: StopWordState? = null,
    ) {
        if (!ready) return
        tuning = tuned
        hiding = false
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(v(placement.origin), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawToStage(0f), 0f).toQuat(), null)
        val l = transformOf(leverHolder)
        l.position = v(tuned.lever)
        l.quaternion = EulerAngles(0f, tuned.leverYawDeg, 0f).toQuat()
        aim(tuned)
        val start = from ?: StopWordGame.start(0L, rules)
        update(start, StopWordPoses.of(start, StopWordSetup(placement.eye)), emptyList(), placement.eye)
        if (!inRoom) {
            holder.components.set(OpacityControllerComponent(0f))
            root.addChild(holder)
            inRoom = true
        }
        fade(to = 1f)
        CyLog.evt("stopword_show", "origin" to fmt(placement.origin), "yaw" to "%.1f".format(placement.yawToStage(0f)), "eye" to fmt(placement.eye))
    }

    /** Fades the console out and takes it from the room; its loops stop. */
    @MainThread
    fun hide() {
        if (!inRoom || hiding) return
        hiding = true
        // The cables go at once: faded, every piece is drawn see-through over the ones behind it (F168).
        models?.cables?.forEach { c ->
            c.head.enabled = false
            c.links.forEach { it.enabled = false }
            c.last = null
        }
        screenVoice?.loop(SoundConfigCore.STOPWORD_HUM, false)
        fade(to = 0f) {
            root.removeChild(holder)
            inRoom = false
        }
        CyLog.evt("stopword_hide")
    }

    /** The console as [pose] has it: called once a frame while the game runs (and while it holds its end). */
    @MainThread
    fun update(
        state: StopWordState,
        pose: StopWordPose,
        events: List<StopWordEvent>,
        eye: Vec3,
    ) {
        if (!ready) return
        // Once it's leaving, the console only fades.
        if (hiding) return
        apply(state, pose, eye)
        events.forEach { sound(it, state) }
        // The console hums until its current is cut.
        screenVoice?.loop(SoundConfigCore.STOPWORD_HUM, state.live)
    }

    /** Holds every sound with the run's pause, or lets them go on. */
    @MainThread
    fun setPaused(on: Boolean) {
        if (on == soundsPaused) return
        soundsPaused = on
        (listOfNotNull(screenVoice, leverVoice) + cableVoices).forEach { it.pause(on) }
    }

    /** Which target [entity] is, for the gestures; null for anything else (or while the console isn't in the room). */
    @MainThread
    fun hitOf(entity: Entity?): StopWordHit? {
        if (entity == null || !inRoom) return null
        val name = runCatching { entity.getName() }.getOrNull() ?: return null
        return StopWordHit.entries.firstOrNull { targetName(it) == name }
    }

    @MainThread
    fun dispose() {
        disposed = true
        (listOfNotNull(screenVoice, leverVoice) + cableVoices).forEach { it.release() }
        loadJob?.cancel()
        fadeJob?.cancel()
        if (inRoom) root.removeChild(holder)
        inRoom = false
        if (models == null) (listOf(leverHolder, screenVoiceEntity, leverVoiceEntity) + cableVoiceEntities).forEach { it.destroy() }
        holder.destroy()
        cableModel?.destroy()
        cableModel = null
        models = null
    }

    // ---- building ----

    /** Stands the models under the holder and finds what the poses move; null (logged) when a node is missing. */
    private fun build(
        facts: StopWordInfo,
        console: Entity,
        lever: Entity,
        cable: Entity,
        texture: TextureResource?,
    ): Models? {
        val n = facts.nodes
        val missing = mutableListOf<String>()
        fun find(
            model: Entity,
            name: String,
        ): Entity? = (if (runCatching { model.getName() }.getOrNull() == name) model else model.findEntity(name)) ?: null.also { missing += name }
        n.consoleNodes.forEach { find(console, it) }
        val leverNode = find(lever, n.lever)
        val lampNode = find(lever, n.lamp)
        val beaconNode = find(lever, n.beacon)
        val pane = find(lever, n.pane)
        val shards = facts.shards.map { find(lever, it) }
        val link = find(cable, n.link)
        val linkLit = find(cable, n.linkLit)
        val head = find(cable, n.head)
        if (missing.isNotEmpty() || leverNode == null || pane == null || link == null || linkLit == null || head == null) {
            CyLog.evt("stopword_missing", "file" to "nodes", "reason" to "nodes", "names" to missing.joinToString("|"))
            return null
        }
        holder.addChild(console)
        holder.addChild(leverHolder)
        leverHolder.addChild(lever)
        transformOf(leverHolder).position = v(StopWordStaging.lever())
        transformOf(leverHolder).quaternion = EulerAngles(0f, StopWordConfigCore.LEVER_YAW_DEG, 0f).toQuat()

        val pieces =
            shards.map { e ->
                requireNotNull(e)
                e.components.set(OpacityControllerComponent(1f))
                e.enabled = false
                node(e)
            }
        val cables =
            (0 until StopWordConfigCore.CABLES).map { i ->
                val links = (0 until StopWordConfigCore.CABLE_LINKS).map { k -> piece(if (k % StopWordConfigCore.LIT_LINK_EVERY == 0) linkLit else link, "stopword_link_${i}_$k") }
                Cable(piece(head, "stopword_head_$i"), links)
            }

        // The targets: plain entities carrying their boxes, under the part they're for.
        fun target(
            hit: StopWordHit,
            parent: Entity,
            box: ModelBox,
        ) {
            val entity = Entity().also { it.setName(targetName(hit)) }
            parent.addChild(entity)
            entity.components.set(InteractableComponent())
            entity.components.set(HoverEffectComponent())
            aims[hit] = Aim(entity, box)
        }
        target(StopWordHit.PAD_L, holder, facts.targets.padL)
        target(StopWordHit.PAD_R, holder, facts.targets.padR)
        target(StopWordHit.GLASS, leverHolder, facts.targets.pane)
        target(StopWordHit.LEVER, leverNode, facts.targets.lever)

        if (texture != null) {
            val material =
                UnlitMaterial.create(BlendingMode.ADD).also {
                    it.setBaseColor(StopWordConfig.RING_TINT)
                    it.setBaseColorTexture(texture)
                    it.setApplyToneMapping(false)
                    it.setCullingMode(MaterialCullingMode.NONE)
                    it.setDepthWrite(false)
                    it.setDepthTest(false)
                }
            ringMaterial = material
            ring =
                ModelEntity(MeshResource.createPlane(1f, 1f), material).also {
                    it.setName("stopword_ring")
                    it.enabled = false
                    holder.addChild(it)
                }
        }

        holder.addChild(screenVoiceEntity)
        transformOf(screenVoiceEntity).position = v(StopWordStaging.screenMiddle)
        leverHolder.addChild(leverVoiceEntity)
        transformOf(leverVoiceEntity).position = v(StopWordCodec.vec(facts.lever.strike))
        cableVoiceEntities.forEachIndexed { i, e ->
            holder.addChild(e)
            transformOf(e).position = Vector3((if (i == 0) -1f else 1f) * StopWordConfig.CABLE_VOICE_X_M, StopWordConfig.CABLE_VOICE_Y_M, StopWordConfig.CABLE_VOICE_Z_M)
        }
        screenVoice = sounds.emitter(screenVoiceEntity, "stopword")
        leverVoice = sounds.emitter(leverVoiceEntity, "stopword_lever")
        cableVoices = cableVoiceEntities.mapIndexed { i, e -> sounds.emitter(e, "stopword_cable_$i") }

        return Models(
            lever = node(leverNode),
            pane = pane,
            shards = pieces,
            cables = cables,
            lights = MaterialSlots.all(console).filter { MaterialSlots.nameOf(it.material) in facts.lights }.mapNotNull { it.material as? PhysicallyBasedMaterial }.distinct().mapNotNull(::light),
            lamp = lampNode?.let { MaterialSlots.all(it).firstNotNullOfOrNull { slot -> slot.material as? PhysicallyBasedMaterial } },
            beacon = beaconNode?.let { MaterialSlots.all(it).firstNotNullOfOrNull { slot -> slot.material as? PhysicallyBasedMaterial } }?.let(::light),
        )
    }

    private fun node(e: Entity): Node {
        val t = transformOf(e)
        return Node(e, t.position, t.quaternion.let { Quat4(it.x, it.y, it.z, it.w) })
    }

    private fun light(material: PhysicallyBasedMaterial): Light? = runCatching { Light(material, material.getEmissiveColor()) }.getOrNull()

    /** A hidden copy of a cable piece under the holder; one that won't copy fails the load. */
    private fun piece(
        template: Entity,
        name: String,
    ): Entity =
        requireNotNull(template.clone(RECURSIVE)) { "${template.getName()} won't copy" }.also {
            it.setName(name)
            it.enabled = false
            holder.addChild(it)
        }

    /** Gives every target its box grown as [tuned] says, unless it already carries that growth (logged `stopword_aim` after the first). */
    private fun aim(tuned: StopWordTuning) {
        val sizes = tuned.targetGrow to tuned.targetMinM
        if (sizes == aimSizes) return
        val first = aimSizes == null
        aimSizes = sizes
        for ((hit, a) in aims) {
            val size = a.box.grown(tuned.targetGrow, tuned.targetMinM)
            val ok =
                runCatching {
                    a.entity.components.set(
                        CollisionComponent(listOf(ShapeResource.createBox(v(size)).offsetByTranslation(v(StopWordCodec.vec(a.box.center)))), PhysicsMaterialResource()),
                    )
                }
            if (ok.isFailure) CyLog.evt("stopword_target_failed", "target" to hit.name.lowercase(), "error" to ok.exceptionOrNull()?.javaClass?.simpleName)
        }
        if (!first) CyLog.evt("stopword_aim", "grow" to tuned.targetGrow, "min_m" to tuned.targetMinM, "targets" to aims.size)
    }

    // ---- per frame ----

    private fun apply(
        state: StopWordState,
        pose: StopWordPose,
        eye: Vec3,
    ) {
        val m = models ?: return
        transformOf(m.lever.entity).quaternion = q(m.lever.restTurn * Quat4.axisAngle(1f, 0f, 0f, pose.leverDeg))
        pose.cables.forEachIndexed { i, c -> m.cables.getOrNull(i)?.let { cable(i, it, c) } }
        glass(m, pose)
        lights(m, pose)
        ring(state, pose, eye)
        // Only what can be used takes a pinch: the pads while words are spoken, the pane while it's whole, then the lever.
        aims[StopWordHit.PAD_L]?.entity?.enabled = state.phase == StopWordPhase.SPEAK && state.scansLeft > 0
        aims[StopWordHit.PAD_R]?.entity?.enabled = state.phase == StopWordPhase.SPEAK && state.truthsLeft > 0
        aims[StopWordHit.GLASS]?.entity?.enabled = pose.paneWhole
        aims[StopWordHit.LEVER]?.entity?.enabled = state.phase == StopWordPhase.LEVER
    }

    private fun cable(
        index: Int,
        cable: Cable,
        pose: CablePose,
    ) {
        // A cable lying still is the same pose each frame.
        val last = cable.last
        if (last === pose) return
        if (last != null && last.lunge == 0f && pose.lunge > 0f) cableVoices.getOrNull(index)?.once(SoundConfigCore.STOPWORD_LUNGE)
        cable.last = pose
        place(cable.head, pose.head)
        cable.links.forEachIndexed { k, link ->
            val at = pose.links.getOrNull(k)
            if (at == null) {
                if (link.enabled) link.enabled = false
            } else {
                place(link, at)
            }
        }
    }

    private fun place(
        entity: Entity,
        piece: CablePiece,
    ) {
        val t = transformOf(entity)
        t.position = v(piece.at)
        t.quaternion = q(piece.turn)
        if (!entity.enabled) entity.enabled = true
    }

    /** The pane, whole or in shards. */
    private fun glass(
        m: Models,
        pose: StopWordPose,
    ) {
        if (m.pane.enabled != pose.paneWhole) m.pane.enabled = pose.paneWhole
        val since = pose.sinceBreakS
        if (since == null) {
            if (shardsAt != null) m.shards.forEach { it.entity.enabled = false }
            shardsAt = null
            return
        }
        if (since == shardsAt || (shardsAt ?: 0f) >= StopWordConfigCore.SHARD_SHOW_S) return
        shardsAt = since
        val strike = STRIKE
        m.shards.forEachIndexed { i, shard ->
            val home = Vec3(shard.rest.x, shard.rest.y, shard.rest.z)
            val p = Shards.pose(i, home, strike, since)
            val shown = p.opacity > 0f
            if (shard.entity.enabled != shown) shard.entity.enabled = shown
            if (!shown) return@forEachIndexed
            val t = transformOf(shard.entity)
            t.position = Vector3(shard.rest.x + p.offset.x, shard.rest.y + p.offset.y, shard.rest.z + p.offset.z)
            t.quaternion = q(p.turn * shard.restTurn)
            shard.entity.components.get<OpacityControllerComponent>()?.opacity = p.opacity
        }
    }

    /** The console's lights at the slam's power, the pedestal's lamp, and the beacon's pulse. */
    private fun lights(
        m: Models,
        pose: StopWordPose,
    ) {
        m.lights.forEach { dim(it, pose.power) }
        m.beacon?.let { dim(it, if (pose.alarm) StopWordConfig.BEACON_LOW + (StopWordConfig.BEACON_HIGH - StopWordConfig.BEACON_LOW) * pose.beacon else StopWordConfig.BEACON_OFF) }
        if (pose.lamp == lampAt) return
        lampAt = pose.lamp
        val color =
            when (pose.lamp) {
                StopWordLamp.LIVE -> StopWordConfig.LAMP_LIVE
                StopWordLamp.SAFE -> StopWordConfig.LAMP_SAFE
                StopWordLamp.DARK -> StopWordConfig.LAMP_DARK
            }
        runCatching { m.lamp?.setEmissiveColor(color) }
    }

    private fun dim(
        light: Light,
        to: Float,
    ) {
        if (abs(light.at - to) < StopWordConfig.LIGHT_STEP && (to != 1f || light.at == 1f)) return
        light.at = to
        runCatching { light.material.setEmissiveColor(Color4(light.own.red * to, light.own.green * to, light.own.blue * to, light.own.alpha)) }
    }

    /** The ring: over the pane once the glass is safe, then over the lever's handle. */
    private fun ring(
        state: StopWordState,
        pose: StopWordPose,
        eye: Vec3,
    ) {
        val ring = ring ?: return
        val facts = info ?: return
        val at =
            when (state.phase) {
                StopWordPhase.GLASS -> StopWordCodec.vec(facts.lever.strike)
                StopWordPhase.LEVER -> StopWordStaging.handle(pose.leverDeg)
                else -> null
            }
        ring.enabled = at != null
        at ?: return
        val c = StopWordStaging.fromLever(at, tuning.lever, tuning.leverYawDeg)
        val toEye = Vec3(eye.x - c.x, eye.y - c.y, eye.z - c.z)
        val length = sqrt(toEye.x * toEye.x + toEye.y * toEye.y + toEye.z * toEye.z).coerceAtLeast(MIN_LENGTH)
        val k = StopWordConfig.RING_TOWARD_EYE_M / length
        val wave = 0.5f + 0.5f * sin(state.timeS * StopWordConfig.RING_HZ * 2f * PI.toFloat())
        val size = StopWordConfig.RING_M + StopWordConfig.RING_GROW_M * wave
        val t = transformOf(ring)
        t.position = Vector3(c.x + toEye.x * k, c.y + toEye.y * k, c.z + toEye.z * k)
        val (x, y, z, w) = Flight.upright(toEye)
        t.quaternion = Quat(x, y, z, w)
        t.scaleVector = Vector3(size, size, size)
        ringMaterial?.setOpacity(StopWordConfig.RING_LOW + (StopWordConfig.RING_HIGH - StopWordConfig.RING_LOW) * wave)
    }

    private fun sound(
        event: StopWordEvent,
        state: StopWordState,
    ) {
        when (event) {
            is StopWordEvent.Chosen -> screenVoice?.once(SoundConfigCore.STOPWORD_PICK)
            is StopWordEvent.Wrong -> {
                screenVoice?.once(SoundConfigCore.STOPWORD_WRONG)
                // Each cable this word raised, from its own side.
                (0 until StopWordConfigCore.CABLES)
                    .filter { StopWordClues.raisedBy(it, state.rules.tries) == state.wrong.size }
                    .forEach { cableVoices.getOrNull(it % 2)?.once(SoundConfigCore.STOPWORD_CABLE) }
            }
            is StopWordEvent.Stopped -> screenVoice?.once(SoundConfigCore.STOPWORD_SILENCE)
            is StopWordEvent.Struck -> screenVoice?.once(SoundConfigCore.STOPWORD_SCAN)
            StopWordEvent.GlassBroke -> leverVoice?.once(SoundConfigCore.STOPWORD_GLASS)
            is StopWordEvent.Slam -> {
                leverVoice?.once(SoundConfigCore.STOPWORD_SLAM)
                screenVoice?.once(SoundConfigCore.STOPWORD_POWER_DOWN)
            }
            is StopWordEvent.Tick -> screenVoice?.once(SoundConfigCore.GATE_TICK)
            else -> Unit
        }
    }

    // ---- helpers ----

    private fun targetName(hit: StopWordHit) = TARGET_PREFIX + hit.name.lowercase()

    private fun fade(
        to: Float,
        then: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 0f
        fadeJob =
            scope.launch {
                val steps = (StopWordConfig.FADE_MS / StopWordConfig.FADE_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(StopWordConfig.FADE_STEP_MS)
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
        const val HOLDER_NAME = "stopword_holder"
        const val TARGET_PREFIX = "stopword_target_"
        const val MIN_LENGTH = 1e-4f
        val RECURSIVE = Entity.CloneOptions(recursive = true)
        val STRIKE = Vec3(StopWordConfigCore.STRIKE_X_M, StopWordConfigCore.STRIKE_Y_M, StopWordConfigCore.STRIKE_Z_M)
    }
}
