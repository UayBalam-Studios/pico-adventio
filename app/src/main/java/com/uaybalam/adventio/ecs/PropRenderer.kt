package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlayConfig
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.AnimationTransitionMode
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.PropSwing
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.PropConstraints
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.core.props.PropPlanner
import com.uaybalam.adventio.core.props.SwingCommand
import com.uaybalam.adventio.core.props.SwingControl
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.audio.ObjectSoundPlan
import com.uaybalam.adventio.core.audio.PropSounds
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * One set of props around the screen (TECH-08, SP-05, FR-24): a story's, or the lobby's on the setup screens. Each catalog model loads once into a cache of
 * templates that are never shown; every placement is a recursive clone under a holder entity, which carries the
 * placement's TransformComponent and the OpacityControllerComponent fade (it covers the children). Final art
 * (`<id>.glb`) beats `PH_<id>.glb`. `prop_loaded` and `prop_bounds` show how each model loaded and where it stands.
 * A catalog prop with a swing (2026-10-22) gets its part hung on a hinge in every copy, which a PICO tween swings
 * while [setSwing]'s state is moving. Props that share a model file share its template. A prop with an effect
 * (2026-10-26) gets that Spatial Editor bundle's scene under its holder, at the prop's base and at its scale; its
 * particles emit unless the run is paused or Reduce Motion is on (a running PICO particle effect can't be frozen).
 * Its [PropHost] is the theater window or, for a story's props, the room Stage (branch room-stage-props, 2026-10-26),
 * and a [PropLayout] plans each set for it. In the room a set appears one prop at a time as each loads (2026-10-28).
 * A prop with a display (2026-11-09: Nine's eye) gets its screens' shader graph in every copy ([PropDisplays]), its
 * power and zoom following [setDisplay]'s state.
 */
class PropRenderer(
    private val host: PropHost,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private val templates = LinkedHashMap<String, Entity>(TheaterConfig.PROP_CACHE_MAX, 0.75f, true)
    private val placed = mutableListOf<Entity>()

    /** The placed copies without a display, which a room game may hide while it's on ([hidePlain]). */
    private val plain = mutableListOf<Entity>()
    private var plainHidden = false
    private val rigs = mutableListOf<SwingRig>()
    private var swing = SwingState()
    private val effects = mutableListOf<PropEffect>()
    private val shelf = BundleShelf(assets)
    private val displays = PropDisplays(host, scope, clock, shelf)
    private var display = DisplayState()

    /** The placed copies that make a sound (2026-11-18): an emitter on the copy's holder, and what it plays. */
    private class PropVoice(val emitter: SoundEmitter, val plan: PropSounds)

    private val voices = mutableListOf<PropVoice>()
    private var files: Set<String>? = null
    private var job: Job? = null
    private var placedKey: String? = null

    /**
     * One copy's swinging part: the [hinge] it hangs on, its own looping tween, and the [settle] tween that last
     * brought it to rest. It takes commands once its set is [ready]; [stale] is the controller before the current one,
     * closed at the next change so a crossfade keeps its source.
     */
    private class SwingRig(val hinge: Entity, val loop: AnimationResource) {
        var ready = false
        var settle: AnimationResource? = null
        var controller: AnimationPlaybackController? = null
        var stale: AnimationPlaybackController? = null
    }

    /** One placed copy's effect: the bundle scene under its holder, and the particle systems in it. */
    private class PropEffect(val scene: Entity, val particles: List<ParticleComponent>)

    val placedCount: Int get() = placed.size
    val swingCount: Int get() = rigs.size

    /** Whether the set [key] is up (or loading). */
    fun has(key: String): Boolean = placedKey == key

    /** `dump_state`'s effects: emitting or not, and how many placed copies have one. */
    val effectSummary: String get() = "${if (effectsOn(swing)) "on" else "off"},${effects.size}"

    /** `dump_state`'s displays (2026-11-09): on or off, paused or still, the power, and each copy's surface and zoom. */
    val displaySummary: String get() = displays.summary

    /** DBG `display_fallback`: copies placed from now on keep their model's own screens, as without the bundle. */
    var forceDisplayFallback: Boolean
        get() = displays.forceFallback
        set(value) {
            displays.forceFallback = value
        }

    /**
     * `dump_state`'s view of each swing: the hinge's pitch as its TransformComponent reads, then the current controller
     * and the one before, with their state and time.
     */
    val swingControllers: String
        get() = rigs.joinToString("|") { rig -> "%.1f:%s/%s".format(transformOf(rig.hinge).eulerAngles.pitch, describe(rig.controller), describe(rig.stale)) }

    private fun describe(controller: AnimationPlaybackController?): String =
        when {
            controller == null -> "-"
            !controller.valid -> "invalid"
            else -> {
                val state =
                    when {
                        controller.isPlaying() -> "playing"
                        controller.isPaused() -> "paused"
                        controller.isComplete() -> "complete"
                        controller.isStopped() -> "stopped"
                        else -> "idle"
                    }
                "$state@%.2f".format(controller.getTime())
            }
        }

    /**
     * Places [props] as the set [key] (`lobby`, or `story:<id>`) as [layout] plans them; a no-op when that set is
     * already up (Restart keeps a story's). [set] goes into `props_placed`.
     */
    @MainThread
    fun place(
        key: String,
        set: String,
        props: List<PropRef>,
        catalog: PropCatalog,
        layout: PropLayout,
        runId: String?,
    ) {
        if (placedKey == key) return
        clear()
        placedKey = key
        job =
            scope.launch {
                val startedAt = clock()
                val available = files ?: withContext(Dispatchers.IO) { assets.list(FOLDER).orEmpty().toSet() }.also { files = it }
                val placements = layout.plan(props, catalog)
                // The set's own models stay cached while it's placed, however many it uses (up to MAX_STORY_PROPS).
                val keep = placements.mapNotNullTo(mutableSetOf()) { p -> catalog.asset(p.assetId)?.let { fileFor(it, available) } }
                var firstMs: Long? = null
                var instancing = "clone"
                var moved = 0
                val entities = mutableListOf<Entity>()
                val swinging = mutableListOf<SwingRig>()
                for (placement in placements) {
                    if (placement.fit < 1f) CyLog.evt("prop_scaled_to_fit", "asset" to placement.assetId, "slot" to placement.label, "fit" to placement.fit)
                    val asset = catalog.asset(placement.assetId) ?: continue
                    val file = fileFor(asset, available)
                    if (file == null) {
                        CyLog.evt("prop_missing", "asset" to asset.id)
                        continue
                    }
                    // Keyed by the model file, so props sharing one (pine_tree and enchanted_pine_tree) load it once.
                    val template = templates[file] ?: load(asset, file)?.also { cache(file, it, keep) } ?: continue
                    val model =
                        runCatching { template.clone(RECURSIVE) }.getOrNull()
                            ?: load(asset, file)?.also { instancing = "load" }
                            ?: continue
                    // The placement goes on a holder: the loaded root is the file's top node, whose own transform
                    // (an exporter's root scale, or the content editor's fit) must stay.
                    val entity = Entity()
                    if (!entity.addChild(model)) {
                        entity.destroy()
                        model.destroy()
                        continue
                    }
                    entity.components.set(OpacityControllerComponent(0f))
                    if (!host.add(entity, placement)) {
                        entity.destroy()
                        continue
                    }
                    layout.box?.let { box -> if (fitDepth(asset, placement, entity, box.constraints, box.depthM)) moved++ }
                    logBounds(asset, placement, entity)
                    entities += entity
                    placed += entity
                    if (asset.display == null) {
                        plain += entity
                        if (plainHidden) entity.enabled = false
                    }
                    val rig = asset.swing?.let { rig(asset, placement, model, it, swinging.size) }
                    rig?.let {
                        swinging += it
                        rigs += it
                    }
                    asset.effect?.let { attachEffect(asset, placement, entity, it) }?.let { effects += it }
                    asset.display?.let { displays.attach(asset, placement, model, it) }
                    ObjectSoundPlan.of(asset).takeIf { it.any }?.let { plan ->
                        voices += PropVoice(sounds.emitter(entity, "${asset.id}/${placement.label}"), plan).also(::sound)
                    }
                    if (layout.appearEach) {
                        // This prop appears now, its swing in the current state, while the rest still load.
                        rig?.let { join(listOf(it)) }
                        if (firstMs == null) firstMs = clock() - startedAt
                        launch { fadeIn(listOf(entity)) }
                    }
                }
                CyLog.evt(
                    "props_placed",
                    "set" to set,
                    *host.logFields,
                    "run" to runId,
                    "count" to entities.size,
                    // The props the layout doesn't stand: room-only props around the window, unknown slots or assets.
                    "skipped" to props.size - placements.size,
                    "moved" to moved,
                    *layout.logFields,
                    "instancing" to instancing,
                    *if (layout.appearEach) arrayOf<Pair<String, Any?>>("appear" to "each", "first_ms" to firstMs) else arrayOf("appear" to "all"),
                    "ms" to clock() - startedAt,
                )
                if (!layout.appearEach) {
                    join(swinging)
                    fadeIn(entities)
                }
            }
    }

    /** [swinging] join the current state (moving, frozen by a pause, or still); from then on [setSwing] reaches them. */
    private fun join(swinging: List<SwingRig>) {
        run(SwingControl.commands(SwingState(), swing), swinging)
        swinging.forEach { it.ready = true }
    }

    /**
     * The props' swing (TheaterSession, 2026-10-22): the story's moment, Reduce Motion and the run's pause. The change
     * goes to every placed swing; a set still loading picks up the state when it's placed.
     */
    @MainThread
    fun setSwing(next: SwingState) {
        val commands = SwingControl.commands(swing, next)
        val emitting = effectsOn(swing)
        swing = next
        run(commands, rigs.filter { it.ready })
        if (effectsOn(next) != emitting) emit(effectsOn(next))
        voices.forEach(::sound)
    }

    /** A copy's sounds as things stand: its bell while it swings, its effect's sound while it emits, its display's hum while on. */
    private fun sound(voice: PropVoice) {
        voice.emitter.pause(swing.paused)
        voice.emitter.loop(voice.plan.swing, ObjectSoundPlan.bell(swing))
        voice.emitter.loop(voice.plan.effect, ObjectSoundPlan.effect(swing))
        voice.emitter.loop(voice.plan.display, ObjectSoundPlan.hum(display))
    }

    /** While a room game is on ([on]), the copies without a display aren't drawn (2026-11-29, F168): a game and the story's props together can overrun the frame. */
    @MainThread
    fun hidePlain(on: Boolean) {
        if (on == plainHidden) return
        plainHidden = on
        plain.forEach { it.enabled = !on }
        CyLog.evt("props_hidden", "on" to on, "count" to plain.size)
    }

    /**
     * The props' displays (TheaterSession, 2026-11-09): on by the run's moment, the zoom frozen by its pause and held
     * by Reduce Motion. Every placed display follows; a set still loading joins the state as it's placed.
     */
    @MainThread
    fun setDisplay(next: DisplayState) {
        val shutdown = ObjectSoundPlan.shutdown(display, next)
        display = next
        displays.set(next)
        voices.forEach { voice ->
            if (shutdown) voice.emitter.once(voice.plan.displayOff)
            sound(voice)
        }
    }

    /** A prop effect plays unless the run is paused or Reduce Motion is on (D-23); story moments don't matter. */
    private fun effectsOn(state: SwingState): Boolean = !state.paused && !state.reduceMotion

    private fun emit(on: Boolean) {
        if (effects.isEmpty()) return
        effects.forEach { effect -> effect.particles.forEach { it.isEmitting = on } }
        CyLog.evt("prop_effect", "state" to if (on) "on" else "off", "count" to effects.size, "reduce_motion" to swing.reduceMotion, "paused" to swing.paused, *host.logFields)
    }

    @MainThread
    fun clear() {
        job?.cancel()
        job = null
        placedKey = null
        voices.forEach { it.emitter.release() }
        voices.clear()
        placed.forEach { entity ->
            host.remove(entity)
            entity.destroy()
        }
        placed.clear()
        plain.clear()
        // The effects' scenes went with their holders, and the displays' materials with their models.
        effects.clear()
        displays.clear()
        // Destroying the hinges closed their controllers; the tweens are released by hand.
        rigs.forEach { rig ->
            listOfNotNull(rig.controller, rig.stale).filter { it.valid }.forEach { it.close() }
            rig.loop.close()
            rig.settle?.close()
        }
        rigs.clear()
    }

    @MainThread
    fun dispose() {
        clear()
        displays.dispose()
        templates.values.forEach { it.destroy() }
        templates.clear()
        // A bundle closes only once no scene is loading from it (the SDK's rule); a load in flight closes it when done.
        shelf.dispose()
    }

    /**
     * A placed copy's effect (2026-10-26): the scene `<name>` of `assets/<name>.bundle`, made in Spatial Editor around a
     * 1.0-unit-tall prop standing at the origin, goes under the [holder], which carries the copy's place, turn and
     * scale. Its particles start emitting or not with the current state. The bundle loads once (off the main thread)
     * and stays open while the renderer lives; each copy loads its own scene, which runs to the end even when the set
     * is cleared meanwhile, so the bundle is never closed under a load (BundleShelf).
     */
    private suspend fun attachEffect(
        asset: PropAsset,
        placement: PropPlacement,
        holder: Entity,
        name: String,
    ): PropEffect? {
        val bundle =
            shelf.get(
                name,
                loaded = { file -> CyLog.evt("prop_effect_bundle", "effect" to name, "file" to file) },
                failed = { CyLog.evt("prop_effect_bundle_failed", "effect" to name, "reason" to it.javaClass.simpleName) },
            )
        if (bundle == null) {
            CyLog.evt("prop_effect_missing", "asset" to asset.id, "slot" to placement.label, "effect" to name)
            return null
        }
        val loaded = shelf.loading { runCatching { Entity.loadSuspend(name, bundle) } }
        val scene =
            loaded
                .onFailure { CyLog.evt("prop_effect_missing", "asset" to asset.id, "effect" to name, "reason" to it.javaClass.simpleName) }
                .getOrNull() ?: return null
        if (!currentCoroutineContext().isActive || !holder.addChild(scene)) {
            scene.destroy()
            return null
        }
        val particles = descendants(scene).mapNotNull { it.components.get<ParticleComponent>() }
        val on = effectsOn(swing)
        particles.forEach { it.isEmitting = on }
        CyLog.evt("prop_effect", "asset" to asset.id, "slot" to placement.label, "effect" to name, "particles" to particles.size, "emitting" to on, *host.logFields)
        return PropEffect(scene, particles)
    }

    private fun descendants(entity: Entity): List<Entity> = listOf(entity) + entity.getChildren().flatMap { descendants(it) }

    /**
     * Hangs a copy's swinging part on a hinge (2026-10-22): an entity at the top centre of the part's bounds in its
     * parent's frame. The part moves under it, shifted back by the hinge's offset so it stays where it was (`moved`
     * logs how far it went, which should be 0), and turning the hinge about x swings it. The copy's own looping tween
     * starts [index] steps into its sweep (SwingControl.offsetS).
     */
    private fun rig(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        swing: PropSwing,
        index: Int,
    ): SwingRig? {
        val part = model.findEntity(swing.part)
        val parent = part?.getParent()
        if (part == null || parent == null) {
            CyLog.evt("prop_swing_missing", "asset" to asset.id, "slot" to placement.label, "part" to swing.part)
            return null
        }
        val before = part.getVisualBounds(model)
        val bounds = part.getVisualBounds(parent)
        val pivot = SwingControl.pivot(Vec3(bounds.min.x, bounds.min.y, bounds.min.z), Vec3(bounds.max.x, bounds.max.y, bounds.max.z))
        val hinge = Entity()
        hinge.setName(HINGE_NAME)
        transformOf(hinge).position = Vector3(pivot.x, pivot.y, pivot.z)
        if (!parent.addChild(hinge) || !part.setParent(hinge)) {
            CyLog.evt("prop_swing_missing", "asset" to asset.id, "slot" to placement.label, "part" to swing.part, "reason" to "reparent")
            hinge.destroy(recursively = false)
            return null
        }
        val partTransform = transformOf(part)
        val p = partTransform.position
        partTransform.position = Vector3(p.x - pivot.x, p.y - pivot.y, p.z - pivot.z)
        val after = part.getVisualBounds(model)
        val offsetS = SwingControl.offsetS(index, swing.periodS, TheaterConfig.SWING_PHASE_STEP)
        val tween =
            TweenAnimation.createTweenAnimation(
                name = SWING_ANIMATION,
                bindTarget = AnimationBindTarget.bindEulerAngles(),
                from = EulerAngles(-swing.degrees, 0f, 0f),
                to = EulerAngles(swing.degrees, 0f, 0f),
                duration = swing.periodS / 2f,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
                offset = offsetS,
            )
        CyLog.evt(
            "prop_swing_rig",
            "asset" to asset.id,
            "slot" to placement.label,
            "part" to swing.part,
            "pivot" to "%.3f,%.3f,%.3f".format(pivot.x, pivot.y, pivot.z),
            "degrees" to swing.degrees,
            "period_s" to swing.periodS,
            "offset_s" to offsetS,
            "moved" to "%.4f".format(maxOf(distance(before.min, after.min), distance(before.max, after.max))),
        )
        return SwingRig(hinge, AnimationResource.generateWithTweenAnimation(tween))
    }

    /**
     * Runs [commands] on [targets]: START crossfades from rest into the loop, SETTLE stops it and eases back to rest
     * ([settle]), and PAUSE and RESUME hold and continue the playing tween. Logs `prop_swing` when it touched any.
     */
    private fun run(commands: List<SwingCommand>, targets: List<SwingRig>) {
        if (commands.isEmpty() || targets.isEmpty()) return
        for (command in commands) {
            for (rig in targets) {
                when (command) {
                    SwingCommand.START -> rig.play(rig.loop, AnimationPlayConfig(TheaterConfig.SWING_START_S, AnimationTransitionMode.CROSSFADE))
                    SwingCommand.SETTLE -> settle(rig)
                    SwingCommand.PAUSE -> rig.controller?.takeIf { it.valid }?.pause()
                    SwingCommand.RESUME -> rig.controller?.takeIf { it.valid }?.resume()
                }
            }
        }
        CyLog.evt(
            "prop_swing",
            "state" to commands.joinToString("+") { it.name.lowercase() },
            "count" to targets.size,
            "reduce_motion" to swing.reduceMotion,
            "paused" to swing.paused,
            *host.logFields,
        )
    }

    private fun SwingRig.play(resource: AnimationResource, config: AnimationPlayConfig) {
        stale?.takeIf { it.valid }?.close()
        stale = controller
        controller = hinge.playAnimation(resource, config)
    }

    /**
     * Back to rest over SWING_SETTLE_S, from where the hinge stands now: its TransformComponent reads the swing's
     * current angle. On the emulator (2026-10-23) a tween with only `to` completed at once and the part snapped to
     * rest, so the settle names its start; STOP_AND_CROSSFADE without a transition stops the loop as it begins.
     */
    private fun settle(rig: SwingRig) {
        val pitch = transformOf(rig.hinge).eulerAngles.pitch
        val settle =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = SETTLE_ANIMATION,
                    bindTarget = AnimationBindTarget.bindEulerAngles(),
                    from = EulerAngles(pitch, 0f, 0f),
                    to = EulerAngles(0f, 0f, 0f),
                    duration = TheaterConfig.SWING_SETTLE_S,
                    easeType = EaseType.EASE_INOUT,
                ),
            )
        rig.play(settle, AnimationPlayConfig(0f, AnimationTransitionMode.STOP_AND_CROSSFADE))
        rig.settle?.close()
        rig.settle = settle
    }

    private fun transformOf(entity: Entity): TransformComponent =
        entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private suspend fun load(asset: PropAsset, file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://$FOLDER/$file") }
            .onFailure { CyLog.evt("prop_load_failed", "asset" to asset.id, "reason" to it.javaClass.simpleName) }
            .getOrNull()
            ?.also { logLoaded(asset, file, it) }

    /**
     * Keeps a placed prop inside the window's box (PropPlanner.depthFit, 2026-10-21): the window is a box from its
     * plane to [boxDepthM] in front, and PICO clips 3D content outside it. The bounds are the model's own, so its
     * depth, turn and scale all count. True when the prop moved or shrank.
     */
    private fun fitDepth(
        asset: PropAsset,
        placement: PropPlacement,
        entity: Entity,
        constraints: PropConstraints,
        boxDepthM: Float,
    ): Boolean {
        val bounds = entity.getVisualBounds(null)
        if (!(bounds.size.z > 0f)) return false
        val transform = entity.components.get<TransformComponent>() ?: return false
        val p = transform.position
        val fit = PropPlanner.depthFit(p.z, bounds.min.z, bounds.max.z, boxDepthM, constraints)
        if (fit.shiftM == 0f && fit.scale == 1f) return false
        transform.position = Vector3(p.x, p.y, p.z + fit.shiftM)
        if (fit.scale < 1f) {
            val scale = placement.scale * fit.scale
            transform.scaleVector = Vector3(scale, scale, scale)
        }
        CyLog.evt(
            "prop_depth_fit",
            "asset" to asset.id,
            "slot" to placement.label,
            "dz" to "%.3f".format(fit.shiftM),
            "scale" to "%.3f".format(fit.scale),
        )
        return true
    }

    /** Where a placed prop ended up, in the container's meters; empty bounds mean nothing drew. */
    private fun logBounds(asset: PropAsset, placement: PropPlacement, entity: Entity) {
        val (min, max) = host.bounds(entity)
        CyLog.evt(
            "prop_bounds",
            "asset" to asset.id,
            "slot" to placement.label,
            "min" to "%.3f,%.3f,%.3f".format(min.x, min.y, min.z),
            "max" to "%.3f,%.3f,%.3f".format(max.x, max.y, max.z),
            *host.logFields,
        )
    }

    /** What the loader made of the file: the root's name, its children, and the model's size in its own frame. */
    private fun logLoaded(asset: PropAsset, file: String, root: Entity) {
        val bounds = root.getVisualBounds(root)
        CyLog.evt(
            "prop_loaded",
            "asset" to asset.id,
            "file" to file,
            "root" to root.getName(),
            "children" to root.getChildren().joinToString("|") { it.getName() },
            "size" to "%.3f,%.3f,%.3f".format(bounds.size.x, bounds.size.y, bounds.size.z),
            "min_y" to "%.3f".format(bounds.min.y),
        )
    }

    /** The final model, else the placeholder (unlit when [TheaterConfig.LIT_PROPS] is off), else null. */
    private fun fileFor(asset: PropAsset, available: Set<String>): String? {
        if (asset.file in available) return asset.file
        val ph = asset.ph ?: return null
        if (!TheaterConfig.LIT_PROPS) {
            val unlit = ph.removeSuffix(GLB) + "_unlit$GLB"
            if (unlit in available) return unlit
        }
        return ph.takeIf { it in available }
    }

    /**
     * Caches [template]. Beyond PROP_CACHE_MAX it destroys the least recently used templates, but never one in [keep]:
     * the models of the set being placed, which can be more than the budget (2026-10-28).
     */
    private fun cache(
        file: String,
        template: Entity,
        keep: Set<String>,
    ) {
        templates[file] = template
        val spare = templates.keys.filter { it !in keep }.iterator()
        while (templates.size > TheaterConfig.PROP_CACHE_MAX && spare.hasNext()) {
            templates.remove(spare.next())?.destroy()
        }
    }

    private suspend fun fadeIn(entities: List<Entity>) {
        val steps = (TheaterConfig.PROP_FADE_MS / FADE_FRAME_MS).toInt().coerceAtLeast(1)
        for (step in 1..steps) {
            delay(FADE_FRAME_MS)
            val opacity = step / steps.toFloat()
            entities.forEach { it.components.get<OpacityControllerComponent>()?.opacity = opacity }
        }
    }

    private companion object {
        const val FOLDER = "props"
        const val GLB = ".glb"
        const val FADE_FRAME_MS = 16L
        const val HINGE_NAME = "swing_hinge"
        const val SWING_ANIMATION = "swing"
        const val SETTLE_ANIMATION = "swing_settle"

        /** A model's child nodes come along (the default clone copies the root alone). */
        val RECURSIVE = Entity.CloneOptions(recursive = true)
    }
}
