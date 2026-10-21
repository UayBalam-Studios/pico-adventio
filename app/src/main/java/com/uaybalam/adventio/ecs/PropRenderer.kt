package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.props.PropConstraints
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.core.props.PropPlanner
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One set of props around the screen (TECH-08, SP-05, FR-24): a story's, or the lobby's on the setup screens. Each catalog model loads once into a cache of
 * templates that are never shown; every placement is a recursive clone under a holder entity, which carries the
 * placement's TransformComponent and the OpacityControllerComponent fade (it covers the children). Final art
 * (`<id>.glb`) beats `PH_<id>.glb`. `prop_loaded` and `prop_bounds` show how each model loaded and where it stands.
 */
class PropRenderer(
    private val content: SpatialViewContent,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val templates = LinkedHashMap<String, Entity>(TheaterConfig.PROP_CACHE_MAX, 0.75f, true)
    private val placed = mutableListOf<Entity>()
    private var files: Set<String>? = null
    private var job: Job? = null
    private var placedKey: String? = null

    val placedCount: Int get() = placed.size

    /**
     * Places [props] as the set [key] (`lobby`, or `story:<id>`); a no-op when that set is already up (Restart keeps
     * a story's). [set] goes into `props_placed`.
     */
    @MainThread
    fun place(
        key: String,
        set: String,
        props: List<PropRef>,
        catalog: PropCatalog,
        metersPerDp: Float,
        runId: String?,
    ) {
        if (placedKey == key) return
        clear()
        placedKey = key
        job =
            scope.launch {
                val startedAt = clock()
                val available = files ?: withContext(Dispatchers.IO) { assets.list(FOLDER).orEmpty().toSet() }.also { files = it }
                val constraints = PropConstraints(TheaterConfig.FRONT_ALLOWED, TheaterConfig.BEHIND_ALLOWED)
                val placements = PropPlanner.plan(props, catalog, constraints, metersPerDp, TheaterConfig.SCALE)
                var instancing = "clone"
                var moved = 0
                val entities = mutableListOf<Entity>()
                for (placement in placements) {
                    if (placement.fit < 1f) CyLog.evt("prop_scaled_to_fit", "asset" to placement.assetId, "slot" to placement.slot.name, "fit" to placement.fit)
                    val asset = catalog.asset(placement.assetId) ?: continue
                    val template = templates[asset.id] ?: load(asset, available)?.also { cache(asset.id, it) } ?: continue
                    val model =
                        runCatching { template.clone(RECURSIVE) }.getOrNull()
                            ?: load(asset, available)?.also { instancing = "load" }
                            ?: continue
                    // The placement goes on a holder: the loaded root is the file's top node, whose own transform
                    // (an exporter's root scale, or the content editor's fit) must stay.
                    val entity = Entity()
                    if (!entity.addChild(model)) {
                        entity.destroy()
                        model.destroy()
                        continue
                    }
                    applyTransform(entity, placement)
                    entity.components.set(OpacityControllerComponent(0f))
                    content.addEntity(entity)
                    if (fitDepth(asset, placement, entity, constraints, TheaterConfigCore.WINDOW_DEPTH_DP * metersPerDp)) moved++
                    logBounds(asset, placement, entity)
                    entities += entity
                    placed += entity
                }
                CyLog.evt(
                    "props_placed",
                    "set" to set,
                    "run" to runId,
                    "count" to entities.size,
                    "moved" to moved,
                    "front_allowed" to TheaterConfig.FRONT_ALLOWED,
                    "behind_allowed" to TheaterConfig.BEHIND_ALLOWED,
                    "instancing" to instancing,
                    "ms" to clock() - startedAt,
                )
                fadeIn(entities)
            }
    }

    @MainThread
    fun clear() {
        job?.cancel()
        job = null
        placedKey = null
        placed.forEach { entity ->
            content.removeEntity(entity)
            entity.destroy()
        }
        placed.clear()
    }

    @MainThread
    fun dispose() {
        clear()
        templates.values.forEach { it.destroy() }
        templates.clear()
    }

    private suspend fun load(asset: PropAsset, available: Set<String>): Entity? {
        val file = fileFor(asset, available)
        if (file == null) {
            CyLog.evt("prop_missing", "asset" to asset.id)
            return null
        }
        return runCatching { Entity.loadSuspend("asset://$FOLDER/$file") }
            .onFailure { CyLog.evt("prop_load_failed", "asset" to asset.id, "reason" to it.javaClass.simpleName) }
            .getOrNull()
            ?.also { logLoaded(asset, file, it) }
    }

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
            "slot" to placement.slot.name,
            "dz" to "%.3f".format(fit.shiftM),
            "scale" to "%.3f".format(fit.scale),
        )
        return true
    }

    /** Where a placed prop ended up, in the container's meters; empty bounds mean nothing drew. */
    private fun logBounds(asset: PropAsset, placement: PropPlacement, entity: Entity) {
        val bounds = entity.getVisualBounds(null)
        CyLog.evt(
            "prop_bounds",
            "asset" to asset.id,
            "slot" to placement.slot.name,
            "min" to "%.3f,%.3f,%.3f".format(bounds.min.x, bounds.min.y, bounds.min.z),
            "max" to "%.3f,%.3f,%.3f".format(bounds.max.x, bounds.max.y, bounds.max.z),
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

    private fun cache(id: String, template: Entity) {
        templates[id] = template
        while (templates.size > TheaterConfig.PROP_CACHE_MAX) {
            val eldest = templates.keys.first()
            templates.remove(eldest)?.destroy()
        }
    }

    private fun applyTransform(entity: Entity, placement: PropPlacement) {
        val transform = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }
        val p = placement.position
        transform.position = Vector3(p.x, p.y, p.z)
        transform.eulerAngles = EulerAngles(0f, placement.yawDeg, 0f)
        transform.scaleVector = Vector3(placement.scale, placement.scale, placement.scale)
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

        /** A model's child nodes come along (the default clone copies the root alone). */
        val RECURSIVE = Entity.CloneOptions(recursive = true)
    }
}
