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
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.Story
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
 * The story's props around the screen (TECH-08, SP-05, FR-24). Each catalog model loads once into a cache of
 * templates that are never shown; every placement is a clone, transformed through the entity's own
 * TransformComponent and faded in with OpacityControllerComponent. Final art (`<id>.glb`) beats `PH_<id>.glb`.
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
    private var placedStoryId: String? = null

    val placedCount: Int get() = placed.size

    /** Places [story]'s props; a no-op when they're already up (Restart keeps them). */
    @MainThread
    fun place(story: Story, catalog: PropCatalog, metersPerDp: Float, runId: String?) {
        if (placedStoryId == story.id) return
        clear()
        placedStoryId = story.id
        job =
            scope.launch {
                val startedAt = clock()
                val available = files ?: withContext(Dispatchers.IO) { assets.list(FOLDER).orEmpty().toSet() }.also { files = it }
                val placements = PropPlanner.plan(story.props, catalog, PropConstraints(TheaterConfig.FRONT_ALLOWED, TheaterConfig.BEHIND_ALLOWED), metersPerDp, TheaterConfig.SCALE)
                var instancing = "clone"
                val entities = mutableListOf<Entity>()
                for (placement in placements) {
                    if (placement.fit < 1f) CyLog.evt("prop_scaled_to_fit", "asset" to placement.assetId, "slot" to placement.slot.name, "fit" to placement.fit)
                    val asset = catalog.asset(placement.assetId) ?: continue
                    val template = templates[asset.id] ?: load(asset, available)?.also { cache(asset.id, it) } ?: continue
                    val entity =
                        runCatching { template.clone() }.getOrNull()
                            ?: load(asset, available)?.also { instancing = "load" }
                            ?: continue
                    applyTransform(entity, placement)
                    entity.components.set(OpacityControllerComponent(0f))
                    content.addEntity(entity)
                    entities += entity
                    placed += entity
                }
                CyLog.evt(
                    "props_placed",
                    "run" to runId,
                    "count" to entities.size,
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
        placedStoryId = null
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
        return runCatching { Entity.loadSuspend("asset://$FOLDER/$file") }
            .onFailure { CyLog.evt("prop_load_failed", "asset" to asset.id, "reason" to it.javaClass.simpleName) }
            .getOrNull()
    }

    private fun fileFor(asset: PropAsset, available: Set<String>): String {
        if (asset.file in available) return asset.file
        if (!TheaterConfig.LIT_PROPS) {
            val unlit = asset.ph.removeSuffix(GLB) + "_unlit$GLB"
            if (unlit in available) return unlit
        }
        return asset.ph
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
    }
}
