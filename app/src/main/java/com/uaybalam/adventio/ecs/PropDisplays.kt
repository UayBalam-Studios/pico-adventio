package com.uaybalam.adventio.ecs

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector4
import com.uaybalam.adventio.config.DisplayConfig
import com.uaybalam.adventio.core.config.DisplayConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.props.DisplayCommand
import com.uaybalam.adventio.core.props.DisplayControl
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.PowerCurve
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The displays of one PropRenderer's placed copies (2026-11-09: Nine's eye on Arcology Nine's tower). A prop whose
 * catalog entry names a display gets, in every placed copy, the shader-graph material of that name from
 * `assets/<display>.bundle` in place of the model's material of that name (copies don't share materials:
 * PropRenderer's clone keeps them apart, and the shader graph can't be copied, so each copy loads its own). Its picture
 * zooms in a looping PICO tween of uv_scale ([DisplayConfig.ZOOM_TWEEN]; else a ticker), and its power follows
 * [set]'s [DisplayState]: DisplayControl's flicker, fades, and the zoom's pause and resume. Without the bundle, the
 * material or its parameters, a copy keeps the model's own material (a still picture), whose emission the power dims.
 * The screens' halo, when the model has one, takes the bundle's second shader graph the same way ([glowOf]).
 */
internal class PropDisplays(
    private val host: PropHost,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val shelf: BundleShelf,
) {
    /**
     * One placed copy's screens: the [entity] whose ModelComponent holds them at [index], with the [shader] put there,
     * or the model's own [pbr] material and its [emissive] colour when the shader graph didn't come. Its [glow] is the
     * screens' halo, when the model has one (glowOf).
     */
    private class Copy(
        val entity: Entity,
        val index: Int,
        val shader: ShaderGraphMaterial?,
        val pbr: PhysicallyBasedMaterial?,
        val emissive: Color4?,
        val zoom: AnimationResource?,
    ) {
        var controller: AnimationPlaybackController? = null
        var glow: Glow? = null
    }

    /** One copy's halo: its [shader] graph, or the model's own [pbr] material when the shader graph didn't come. */
    private class Glow(
        val shader: ShaderGraphMaterial?,
        val pbr: PhysicallyBasedMaterial?,
    ) {
        val surface: String get() = if (shader != null) "shader" else "pbr"
    }

    /** The display bundle's two shader graphs: the screens' and their halo's, each with its path, inputs and log prefix. */
    private enum class Graph(
        val reasonPrefix: String,
    ) {
        SCREENS(""),
        HALO("glow_"),
        ;

        fun path(display: String): String = if (this == SCREENS) DisplayConfig.materialPath(display) else DisplayConfig.glowMaterialPath(display)

        val params: List<String> get() = if (this == SCREENS) DisplayConfig.PARAMS else DisplayConfig.GLOW_PARAMS
    }

    private val copies = mutableListOf<Copy>()
    private var state = DisplayState()
    private var level = 1f
    private var powerJob: Job? = null
    private var zoomJob: Job? = null
    private var zoomS = 0f
    private var ticker = !DisplayConfig.ZOOM_TWEEN

    /** DBG `display_fallback`: copies placed from now on keep the model's own material, as when the bundle is missing. */
    var forceFallback = false

    /** `dump_state`'s displays: on or off, paused, still (Reduce Motion), the power, and each copy's surface and zoom. */
    val summary: String
        get() {
            val head = listOfNotNull(if (state.on) "on" else "off", "paused".takeIf { state.paused }, "still".takeIf { state.reduceMotion }, "%.2f".format(level), "${copies.size}")
            val each = copies.map { copy ->
                val shader = copy.shader
                val surface = if (shader == null) "pbr" else "shader@${describe(copy.controller)}:${"%.3f".format(runCatching { shader.getParameter(DisplayConfig.PARAM_UV_SCALE, Float::class.javaObjectType) }.getOrNull() ?: Float.NaN)}"
                copy.glow?.let { "$surface+glow:${it.surface}" } ?: surface
            }
            return (head + each).joinToString(",")
        }

    /**
     * Gives a placed copy ([model], just cloned, still unseen) its display [name]: finds the screens' material, puts the
     * shader graph in its place, and brings the copy into the current state. A copy without the material gets nothing.
     */
    suspend fun attach(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        name: String,
    ) {
        val startedAt = clock()
        val slot = findSlot(model, name)
        if (slot == null) {
            CyLog.evt("prop_display_missing", "asset" to asset.id, "slot" to placement.label, "display" to name, "reason" to "no_material", "materials" to materialNames(model), *host.logFields)
            return
        }
        val (entity, index, original) = slot
        val shader = if (forceFallback) null.also { missing(asset, placement, name, "forced") } else loadShader(asset, placement, name, Graph.SCREENS)
        if (!currentCoroutineContext().isActive) {
            shader?.close()
            return
        }
        val copy =
            if (shader != null && swapIn(entity, index, shader)) {
                Copy(entity, index, shader, null, null, if (ticker) null else zoomTween(index))
            } else {
                shader?.close()
                val pbr = original as? PhysicallyBasedMaterial
                if (pbr == null) {
                    missing(asset, placement, name, "not_pbr")
                    return
                }
                Copy(entity, index, null, pbr, runCatching { pbr.getEmissiveColor() }.getOrNull(), null)
            }
        copy.glow = glowOf(asset, placement, model, name)
        if (!currentCoroutineContext().isActive) return
        CyLog.evt(
            "prop_display",
            "asset" to asset.id,
            "slot" to placement.label,
            "display" to name,
            "surface" to if (copy.shader != null) "shader" else "pbr",
            "entity" to entity.getName(),
            "index" to index,
            "params" to copy.shader?.let { runCatching { it.getParameterNames().joinToString("|") }.getOrNull() },
            "driver" to if (ticker) "ticker" else "tween",
            "glow" to (copy.glow?.surface ?: "none"),
            "load_ms" to clock() - startedAt,
            *host.logFields,
        )
        join(copy)
    }

    /**
     * The displays' state (TheaterSession, through PropRenderer): the run's moment, its pause and Reduce Motion. The
     * power changes for every copy at once; a copy placed later joins at the current power.
     */
    @MainThread
    fun set(next: DisplayState) {
        val commands = DisplayControl.commands(state, next)
        state = next
        if (commands.isEmpty()) return
        for (command in commands) {
            when (command) {
                is DisplayCommand.Power -> power(command.curve)
                DisplayCommand.ZoomPause -> zoom(run = false)
                DisplayCommand.ZoomResume -> zoom(run = true)
            }
        }
        if (copies.isNotEmpty()) {
            CyLog.evt(
                "prop_display",
                "state" to commands.joinToString("+") { it.label },
                "count" to copies.size,
                "paused" to state.paused,
                "reduce_motion" to state.reduceMotion,
                *host.logFields,
            )
        }
    }

    /** The set's copies are gone (their entities, and with them the materials); the state and the power stay. */
    @MainThread
    fun clear() {
        stopTicker()
        copies.forEach { copy ->
            copy.controller?.takeIf { it.valid }?.close()
            copy.zoom?.close()
        }
        copies.clear()
    }

    @MainThread
    fun dispose() {
        clear()
        powerJob?.cancel()
        powerJob = null
    }

    /** The entity holding the material named [name], its index in that entity's ModelComponent, and the material. */
    private fun findSlot(
        model: Entity,
        name: String,
    ): Triple<Entity, Int, Material>? {
        for (entity in descendants(model)) {
            val materials = entity.components.get<ModelComponent>()?.materials ?: continue
            for (i in 0 until materials.size) {
                val material = materials[i]
                if (nameOf(material) == name) return Triple(entity, i, material)
            }
        }
        return null
    }

    private fun materialNames(model: Entity): String =
        descendants(model).flatMap { entity -> entity.components.get<ModelComponent>()?.materials?.map(::nameOf).orEmpty() }.joinToString("|")

    private fun nameOf(material: Material): String =
        when (material) {
            is PhysicallyBasedMaterial -> material.getName()
            is ShaderGraphMaterial -> material.getName()
            is UnlitMaterial -> material.getName()
            else -> ""
        }

    /**
     * One of the display's shader graphs ([graph]: the screens' or their halo's) from its bundle, with every parameter
     * the app sets; null (logged, the halo's reasons prefixed `glow_`) when it won't come.
     */
    private suspend fun loadShader(
        asset: PropAsset,
        placement: PropPlacement,
        name: String,
        graph: Graph,
    ): ShaderGraphMaterial? {
        val bundle =
            shelf.get(
                name,
                loaded = { file -> CyLog.evt("prop_display_bundle", "display" to name, "file" to file) },
                failed = { CyLog.evt("prop_display_bundle_failed", "display" to name, "reason" to it.javaClass.simpleName) },
            )
        if (bundle == null) {
            missing(asset, placement, name, graph.reasonPrefix + "no_bundle")
            return null
        }
        val shader =
            shelf.loading { withContext(Dispatchers.IO) { runCatching { ShaderGraphMaterial.loadFromAssetBundle(bundle, graph.path(name)) } } }
                .onFailure { missing(asset, placement, name, graph.reasonPrefix + "load_failed", it.javaClass.simpleName) }
                .getOrNull() ?: return null
        val params = runCatching { shader.getParameterNames().toSet() }.getOrDefault(emptySet())
        if (!params.containsAll(graph.params)) {
            missing(asset, placement, name, graph.reasonPrefix + "params", params.joinToString("|"))
            shader.close()
            return null
        }
        return shader
    }

    /** Puts [shader], set to the current power and the zoom's start, in the copy's material slot; false if it fails. */
    private fun swapIn(
        entity: Entity,
        index: Int,
        shader: ShaderGraphMaterial,
    ): Boolean =
        runCatching {
            shader.setParameter(DisplayConfig.PARAM_GLOW, DisplayConfig.GLOW)
            shader.setParameter(DisplayConfig.PARAM_LIFT, DisplayConfig.LIFT)
            shader.setParameter(DisplayConfig.PARAM_UV_SCALE, DisplayControl.uvScale(DisplayConfigCore.ZOOM_MIN))
            shader.setParameter(DisplayConfig.PARAM_POWER, level)
            val materials = requireNotNull(entity.components.get<ModelComponent>()).materials
            materials[index] = shader
        }.onFailure { CyLog.evt("prop_display_missing", "display" to shader.getName(), "reason" to "swap_failed", "error" to it.javaClass.simpleName) }.isSuccess

    /** The copy's own looping zoom: uv_scale eased from the zoom's start to its peak and back, over and over. */
    private fun zoomTween(index: Int): AnimationResource =
        AnimationResource.generateWithTweenAnimation(
            TweenAnimation.createTweenAnimation(
                name = ZOOM_ANIMATION,
                bindTarget = AnimationBindTarget.bindMaterial(index, DisplayConfig.PARAM_UV_SCALE),
                from = DisplayControl.uvScale(DisplayConfigCore.ZOOM_MIN),
                to = DisplayControl.uvScale(DisplayConfigCore.ZOOM_MAX),
                duration = DisplayConfigCore.ZOOM_SWEEP_S,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
            ),
        )

    /** A new copy takes the current power and the zoom's state: its tween plays, then pauses unless the display zooms. */
    private fun join(copy: Copy) {
        apply(copy, level)
        val zoom = copy.zoom
        if (zoom != null && !ticker) {
            val controller = runCatching { copy.entity.playAnimation(zoom) }.getOrNull()
            if (controller == null || !controller.valid) {
                switchToTicker("play_failed")
            } else {
                copy.controller = controller
                if (!state.zooming) controller.pause()
            }
        }
        copies += copy
        if (ticker && state.zooming) startTicker()
    }

    /** Pauses or resumes every copy's zoom. */
    private fun zoom(run: Boolean) {
        if (ticker) {
            if (run) startTicker() else stopTicker()
            return
        }
        copies.forEach { copy -> copy.controller?.takeIf { it.valid }?.let { if (run) it.resume() else it.pause() } }
    }

    /** The power along [curve] from where it is, every FRAME_MS, for every copy; with no copies it only moves the level. */
    private fun power(curve: PowerCurve) {
        powerJob?.cancel()
        val from = level
        if (copies.isEmpty()) {
            level = curve.target
            return
        }
        val startedAt = clock()
        val duration = DisplayControl.durationMs(curve)
        powerJob =
            scope.launch {
                while (true) {
                    val elapsed = clock() - startedAt
                    level = DisplayControl.power(curve, from, elapsed)
                    copies.forEach { apply(it, level) }
                    if (elapsed >= duration) break
                    delay(DisplayConfig.FRAME_MS)
                }
                CyLog.evt("prop_display_power", "curve" to curve.name.lowercase(), "power" to "%.2f".format(level), "ms" to clock() - startedAt, "count" to copies.size, *host.logFields)
            }
    }

    private fun apply(
        copy: Copy,
        power: Float,
    ) {
        runCatching {
            val shader = copy.shader
            if (shader != null) {
                shader.setParameter(DisplayConfig.PARAM_POWER, power)
            } else {
                copy.emissive?.let { e -> copy.pbr?.setEmissiveColor(e.scaled(power)) }
            }
        }
        runCatching {
            val glow = copy.glow ?: return@runCatching
            val shader = glow.shader
            if (shader != null) {
                shader.setParameter(DisplayConfig.PARAM_POWER, power)
            } else {
                glow.pbr?.setBaseColor(Color4(0f, 0f, 0f, power))
            }
        }
    }

    /**
     * The screens' halo (2026-11-10; its shader graph 2026-11-18): the model's material `<display>_glow`, its light a
     * constant colour (the GLB's emissive) and its falloff in its alpha. Blended additively, PICO adds its light times its
     * alpha to what's behind it, like a glow; its light is HALO times the GLB's, and the power ([apply]) moves its alpha.
     * The halo's shader graph from the display's bundle takes the material's place: nudged toward the eye, it keeps the
     * depth test, so it lies over the ledges and pilasters round each screen like bloom while furniture in front of the
     * tower hides it (DisplayConfig.HALO_BIAS). Without the shader graph the model's own material stays ([glowPbr]).
     * Null when the model has no halo.
     */
    private suspend fun glowOf(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        name: String,
    ): Glow? {
        val (entity, index, original) = findSlot(model, name + DisplayConfig.GLOW_SUFFIX) ?: return null
        val pbr = original as? PhysicallyBasedMaterial
        val light = pbr?.let { runCatching { it.getEmissiveColor().scaled(DisplayConfig.HALO) }.getOrNull() }
        val shader = if (forceFallback) null else loadShader(asset, placement, name, Graph.HALO)
        if (!currentCoroutineContext().isActive) {
            shader?.close()
            return null
        }
        if (shader != null && swapInGlow(entity, index, shader, light)) return Glow(shader, null)
        shader?.close()
        return pbr?.let { glowPbr(name, it) }?.let { Glow(null, it) }
    }

    /**
     * Puts the halo's [shader], lit with [light] at the current power, in the copy's halo slot. The GLB's light is linear
     * (as glTF's emissive factor is, and getEmissiveColor hands it back unchanged), while PICO's Color3 is a gamma colour
     * that setParameter decodes to linear, so the light goes in sRGB-encoded (F108). Encoding clamps to 0..1, so a
     * HALO above 1 would need the light scaled another way.
     */
    private fun swapInGlow(
        entity: Entity,
        index: Int,
        shader: ShaderGraphMaterial,
        light: Color4?,
    ): Boolean =
        runCatching {
            light?.let {
                val gamma = Color4.fromLinearColor(Vector4(it.red, it.green, it.blue, 1f))
                shader.setParameter(DisplayConfig.GLOW_PARAM_COLOR, Color3(gamma.red, gamma.green, gamma.blue))
            }
            shader.setParameter(DisplayConfig.GLOW_PARAM_BIAS, DisplayConfig.HALO_BIAS)
            shader.setParameter(DisplayConfig.PARAM_POWER, level)
            shader.setBlendingMode(BlendingMode.ADD)
            shader.setCullingMode(MaterialCullingMode.BACK)
            shader.setDepthWrite(false)
            shader.setDepthTest(true)
            val materials = requireNotNull(entity.components.get<ModelComponent>()).materials
            materials[index] = shader
        }.onFailure { CyLog.evt("prop_display_missing", "display" to shader.getName(), "reason" to "glow_swap_failed", "error" to it.javaClass.simpleName) }.isSuccess

    /**
     * Without the halo's shader graph: the model's own halo material, made additive, black and metallic (it shows only
     * its light, the same in any room's lighting), back faces culled, out of the depth buffer, and in the room out of the
     * depth test too, as on 2026-11-10: it lies over the ledges and pilasters (F82), but over furniture as well. Around
     * the window it keeps the test, so it never draws over the window's own panels.
     */
    private fun glowPbr(
        name: String,
        material: PhysicallyBasedMaterial,
    ): PhysicallyBasedMaterial? =
        runCatching {
            material.setBlendingMode(BlendingMode.ADD)
            material.setCullingMode(MaterialCullingMode.BACK)
            material.setDepthWrite(false)
            material.setDepthTest(host !is PropHost.Room)
            material.setMetallic(1f)
            material.setEmissiveColor(material.getEmissiveColor().scaled(DisplayConfig.HALO))
            material
        }.onFailure { CyLog.evt("prop_display_missing", "display" to name, "reason" to "glow_failed", "error" to it.javaClass.simpleName) }.getOrNull()

    private fun Color4.scaled(f: Float): Color4 = Color4(red * f, green * f, blue * f, alpha)

    /** The tween wouldn't play: from now on the app sets every copy's uv_scale itself (DisplayControl.zoom). */
    private fun switchToTicker(reason: String) {
        if (ticker) return
        ticker = true
        copies.forEach { copy -> copy.controller?.takeIf { it.valid }?.close() }
        CyLog.evt("prop_display_zoom", "driver" to "ticker", "reason" to reason, *host.logFields)
    }

    private fun startTicker() {
        if (zoomJob != null || copies.none { it.shader != null }) return
        zoomJob =
            scope.launch {
                var last = clock()
                while (true) {
                    delay(DisplayConfig.FRAME_MS)
                    val now = clock()
                    zoomS += (now - last) / 1000f
                    last = now
                    val scale = DisplayControl.uvScale(DisplayControl.zoom(zoomS))
                    copies.forEach { copy -> copy.shader?.let { runCatching { it.setParameter(DisplayConfig.PARAM_UV_SCALE, scale) } } }
                }
            }
    }

    private fun stopTicker() {
        zoomJob?.cancel()
        zoomJob = null
    }

    private fun missing(
        asset: PropAsset,
        placement: PropPlacement,
        name: String,
        reason: String,
        detail: String? = null,
    ) = CyLog.evt("prop_display_missing", "asset" to asset.id, "slot" to placement.label, "display" to name, "reason" to reason, "detail" to detail, *host.logFields)

    private fun describe(controller: AnimationPlaybackController?): String =
        when {
            controller == null -> "-"
            !controller.valid -> "invalid"
            controller.isPlaying() -> "playing@%.2f".format(controller.getTime())
            controller.isPaused() -> "paused@%.2f".format(controller.getTime())
            else -> "idle"
        }

    private fun descendants(entity: Entity): List<Entity> = listOf(entity) + entity.getChildren().flatMap { descendants(it) }

    private val DisplayCommand.label: String
        get() =
            when (this) {
                is DisplayCommand.Power -> if (curve.target > 0f) "on" else "off:${curve.name.lowercase()}"
                DisplayCommand.ZoomPause -> "zoom_pause"
                DisplayCommand.ZoomResume -> "zoom_resume"
            }

    private companion object {
        const val ZOOM_ANIMATION = "display_zoom"
    }
}
