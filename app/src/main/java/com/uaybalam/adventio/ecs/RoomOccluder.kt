package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PolygonFillMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.TrackingState
import com.pico.spatial.sense.mesh.MeshAnchor
import com.pico.spatial.sense.mesh.MeshTrackingManager
import com.uaybalam.adventio.config.RoomMeshConfig
import com.uaybalam.adventio.core.config.RoomMeshConfigCore
import com.uaybalam.adventio.core.room.MeshBounds
import com.uaybalam.adventio.core.room.MeshSplit
import com.uaybalam.adventio.core.room.RoomMeshBudget
import com.uaybalam.adventio.core.room.RoomMeshFilter
import com.uaybalam.adventio.core.room.RoomMeshLabels
import com.uaybalam.adventio.core.room.RoomMeshMode
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max

/** What the room's mesh does, and which real surfaces hide content. */
data class RoomMeshSettings(
    val mode: RoomMeshMode = RoomMeshConfig.MODE,
    val labels: RoomMeshLabels = RoomMeshConfig.LABELS,
)

/**
 * The room's world mesh (2026-11-18): PICO's spatial mesh of the user's room (`MeshTrackingManager`, Full Space only),
 * one entity per mesh anchor under the room's root, so that real furniture and people hide the props and the creature
 * behind them. Each anchor keeps only its triangles labeled as something that hides content (RoomMeshFilter), and wears
 * the occluder: Spatial Editor's Occlusion Surface, from `room_occluder.bundle` (PICO 6.1 has no occlusion material in
 * code, and a zero-opacity material that writes depth hides nothing: it draws after the opaque props, F106). DBG
 * `room_mesh wire` draws the triangles as lines instead (the rest in another colour), to check the mesh against the
 * room. Updates are handled on the main thread (PICO calls back there on the emulator; the hop makes sure); an anchor
 * is rebuilt at most every UPDATE_MIN_MS, from its newest data, its triangles sorted off the main thread.
 */
class RoomOccluder(
    private val root: Entity,
    assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val shelf = BundleShelf(assets)
    private val holder = Entity().also { it.setName(RoomMeshConfig.HOLDER_NAME) }
    private var settings = RoomMeshSettings(mode = RoomMeshMode.OFF)
    private var subscription: Cancellable? = null
    private var tracking = false
    private var trackingSinceMs = 0L
    private var stateJob: Job? = null
    private var state: TrackingState? = null

    /**
     * The occluder's bundle, open while the room lives, once its material has loaded; each mesh part loads its own copy
     * from it (an entity's materials go with it when it's destroyed, F109), the first part taking the one that loaded.
     */
    private var occluderBundle: AssetBundle? = null
    private var spare: ShaderGraphMaterial? = null
    private var shaderLoad: Job? = null
    private var shaderMissing: String? = null

    private val latest = HashMap<UUID, MeshAnchor>()
    private val parts = HashMap<UUID, Parts>()
    private val jobs = HashMap<UUID, Job>()
    private val builtAtMs = HashMap<UUID, Long>()
    private val loggedAtMs = HashMap<UUID, Long>()
    private val trianglesOf = HashMap<UUID, Int>()
    private val budget = RoomMeshBudget()
    private var probe: Entity? = null
    private var disposed = false

    private class Part(val entity: ModelEntity, val mesh: MeshResource)

    private class Parts(var kept: Part? = null, var rest: Part? = null)

    private enum class Kind { KEPT, REST }

    init {
        root.addChild(holder)
    }

    /** `dump_state`'s room_mesh: mode, labels, PICO's tracking state, anchors, and occluding triangles of all. */
    val summary: String
        get() =
            "${settings.mode.name.lowercase()},${settings.labels.name.lowercase()},${state?.name?.lowercase() ?: "-"}," +
                "${latest.size},${budget.total}/${trianglesOf.values.sum()}"

    @MainThread
    fun set(next: RoomMeshSettings) {
        if (disposed || next == settings) return
        settings = next
        CyLog.evt("room_mesh_mode", "mode" to next.mode.name.lowercase(), "labels" to next.labels.name.lowercase())
        if (next.mode == RoomMeshMode.OFF) {
            clearParts()
            stopTracking()
            return
        }
        if (next.mode == RoomMeshMode.OCCLUDE) loadShader()
        clearParts()
        if (tracking) latest.keys.toList().forEach { schedule(it, event = "rebuild", now = true) } else startTracking()
    }

    /**
     * DBG `room_mesh_probe x,y,z|off`: a bright cube at that point in Stage meters (the floor under the user when the room
     * opened, x right, y up, the user facing −z), to check what the mesh hides; null takes it away.
     */
    @MainThread
    fun setProbe(at: Vector3?) {
        probe?.let {
            runCatching { holder.removeChild(it) }
            runCatching { it.destroy() }
        }
        probe = null
        if (at == null || disposed) {
            CyLog.evt("room_mesh_probe", "at" to null)
            return
        }
        val size = RoomMeshConfig.PROBE_M
        val material =
            UnlitMaterial.create().also {
                it.setBaseColor(RoomMeshConfig.PROBE_COLOR)
                it.setApplyToneMapping(false)
            }
        val cube = ModelEntity(MeshResource.createBox(Vector3(size, size, size), 0f), material).also { it.setName(PROBE_NAME) }
        holder.addChild(cube)
        val transform = cube.components.get<TransformComponent>() ?: TransformComponent().also { cube.components.set(it) }
        transform.position = holder.convertPositionFrom(at, null)
        probe = cube
        CyLog.evt("room_mesh_probe", "at" to format(at), "size_m" to size)
    }

    /** Every anchor stands again where PICO says it is (after the room lined up with the user, F43). */
    @MainThread
    fun reanchor() {
        var n = 0
        for ((id, p) in parts) {
            val anchor = latest[id] ?: continue
            p.kept?.let { place(it.entity, anchor) }
            p.rest?.let { place(it.entity, anchor) }
            n++
        }
        if (n > 0) CyLog.evt("room_mesh_reanchor", "anchors" to n)
    }

    @MainThread
    fun dispose() {
        if (disposed) return
        setProbe(null)
        clearParts()
        stopTracking()
        disposed = true
        shaderLoad?.cancel()
        spare?.let { runCatching { it.close() } }
        spare = null
        occluderBundle = null
        shelf.dispose()
        runCatching { root.removeChild(holder) }
    }

    private fun startTracking() {
        tracking = true
        trackingSinceMs = clock()
        subscription =
            MeshTrackingManager.subscribeAnchorUpdate { update ->
                val thread = Thread.currentThread().name
                scope.launch(Dispatchers.Main.immediate) { onUpdate(update, thread) }
            }
        val started = MeshTracking.acquire()
        logState(force = true, started = started)
        stateJob =
            scope.launch {
                while (isActive) {
                    delay(RoomMeshConfig.STATE_POLL_MS)
                    logState(force = false)
                }
            }
    }

    private fun stopTracking() {
        if (!tracking) return
        tracking = false
        stateJob?.cancel()
        stateJob = null
        // Cancelling the subscription only stops the callbacks; PICO keeps tracking until it's stopped.
        subscription?.cancel()
        subscription = null
        MeshTracking.release()
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        latest.clear()
        builtAtMs.clear()
        loggedAtMs.clear()
        trianglesOf.clear()
        logState(force = true)
    }

    private fun logState(
        force: Boolean,
        started: String? = null,
    ) {
        val now = runCatching { MeshTrackingManager.state }.getOrNull()
        if (!force && now == state) return
        state = now
        CyLog.evt(
            "room_mesh",
            "state" to (now?.name?.lowercase() ?: "unreadable"),
            "tracking" to tracking,
            "start" to started,
            "after_ms" to clock() - trackingSinceMs,
            "anchors" to latest.size,
            "kept" to budget.total,
        )
    }

    @MainThread
    private fun onUpdate(
        update: AnchorUpdate<MeshAnchor>,
        thread: String,
    ) {
        if (disposed || !tracking) return
        val anchor = update.anchor
        val id = anchor.anchorUUID
        val event = update.event.name.lowercase()
        if (update.event == AnchorUpdate.Event.REMOVED) {
            latest.remove(id)
            jobs.remove(id)?.cancel()
            drop(id)
            trianglesOf.remove(id)
            builtAtMs.remove(id)
            loggedAtMs.remove(id)
            CyLog.evt("room_mesh_anchor", "event" to event, "id" to short(id), "anchors" to latest.size, "kept_total" to budget.total)
            return
        }
        // ADDED, UPDATED and LOADED all carry the anchor's mesh as it is now.
        latest[id] = anchor
        schedule(id, event, now = false, thread = thread)
    }

    /** Builds [id]'s mesh from its newest data: now, or once UPDATE_MIN_MS has passed since it was last built. */
    private fun schedule(
        id: UUID,
        event: String,
        now: Boolean,
        thread: String? = null,
    ) {
        jobs[id]?.cancel()
        val last = builtAtMs[id]
        val wait = if (now || last == null) 0L else last + RoomMeshConfigCore.UPDATE_MIN_MS - clock()
        jobs[id] =
            scope.launch(Dispatchers.Main.immediate) {
                if (wait > 0) delay(wait)
                build(id, event, thread)
            }
    }

    private class Prepared(
        val split: MeshSplit?,
        val kept: MeshBounds?,
        val rest: MeshBounds?,
        val all: MeshBounds?,
        val triangles: Int,
        val perVertex: Boolean,
        val labels: String,
    )

    private suspend fun build(
        id: UUID,
        event: String,
        thread: String?,
    ) {
        val anchor = latest[id] ?: return
        val mode = settings.mode
        if (mode == RoomMeshMode.OCCLUDE && occluderBundle == null) return // built once the shader has loaded
        val start = clock()
        val wanted = settings.labels
        val prepared = withContext(Dispatchers.Default) { prepare(anchor, wanted) }
        if (disposed || !tracking || latest[id] !== anchor) return
        builtAtMs[id] = clock()
        trianglesOf[id] = prepared.triangles
        val split = prepared.split
        if (split == null) {
            drop(id)
            CyLog.evt("room_mesh_anchor", "event" to "bad_indices", "id" to short(id), "verts" to anchor.vertices.size, "indices" to anchor.indices.size)
            return
        }
        val key = id.toString()
        val fits = budget.fits(key, split.keptTriangles)
        val kept = if (fits) split.kept else EMPTY
        val rest = if (mode == RoomMeshMode.WIRE) split.rest else EMPTY
        // A new part needs a material of its own; a part already standing keeps its own and only takes the new mesh.
        val keptMaterial = if (kept.isNotEmpty() && parts[id]?.kept == null) newMaterial(mode, Kind.KEPT) else null
        val restMaterial = if (rest.isNotEmpty() && parts[id]?.rest == null) newMaterial(mode, Kind.REST) else null
        if (!currentCoroutineContext().isActive || disposed || !tracking || latest[id] !== anchor || settings.mode != mode || settings.labels != wanted) {
            // Superseded while the materials loaded: a newer build (or none) takes over.
            listOfNotNull(keptMaterial, restMaterial).forEach { runCatching { it.close() } }
            return
        }
        val failure =
            runCatching {
                setPart(id, Kind.KEPT, kept, prepared.kept, keptMaterial, anchor)
                setPart(id, Kind.REST, rest, prepared.rest, restMaterial, anchor)
            }.exceptionOrNull()
        if (fits && failure == null) budget.set(key, split.keptTriangles) else budget.remove(key)
        if (!fits) CyLog.evt("room_mesh_budget", "id" to short(id), "kept" to split.keptTriangles, "total" to budget.total, "max" to RoomMeshConfigCore.MAX_TRIANGLES)
        val loggedAt = loggedAtMs[id]
        if (failure != null || loggedAt == null || event != UPDATED || clock() - loggedAt >= RoomMeshConfig.UPDATE_LOG_MS) {
            loggedAtMs[id] = clock()
            CyLog.evt(
                "room_mesh_anchor",
                "event" to event,
                "id" to short(id),
                "verts" to anchor.vertices.size,
                "tris" to prepared.triangles,
                "kept" to split.keptTriangles,
                "per_vertex" to prepared.perVertex,
                "labels" to prepared.labels,
                "pos" to format(anchor.transform.position),
                "bbox" to format(anchor.boundingBoxSize),
                "aabb_c" to prepared.all?.center?.let { "%.3f,%.3f,%.3f".format(it.x, it.y, it.z) },
                "ms" to clock() - start,
                "thread" to thread,
                "kept_total" to budget.total,
                "error" to failure?.let { "${it.javaClass.simpleName}:${it.message?.take(ERROR_CHARS)}" },
            )
        }
    }

    private fun prepare(
        anchor: MeshAnchor,
        wanted: RoomMeshLabels,
    ): Prepared {
        val vertices = anchor.vertices
        val indices = anchor.indices
        val labels = anchor.semantics.map { it.name }
        val split = RoomMeshFilter.split(vertices.size, indices, labels, wanted)
        val xyz = FloatArray(vertices.size * AXES)
        vertices.forEachIndexed { i, v ->
            xyz[i * AXES] = v.x
            xyz[i * AXES + 1] = v.y
            xyz[i * AXES + 2] = v.z
        }
        return Prepared(
            split = split,
            kept = split?.let { RoomMeshFilter.bounds(xyz, it.kept) },
            rest = split?.let { RoomMeshFilter.bounds(xyz, it.rest) },
            all = RoomMeshFilter.bounds(xyz, IntArray(vertices.size) { it }),
            triangles = indices.size / AXES,
            perVertex = labels.size == vertices.size,
            labels = RoomMeshFilter.labelCounts(labels),
        )
    }

    /**
     * Puts [indices] of [anchor]'s mesh in its [kind] part: the part standing takes the new mesh; a new one is made with
     * [material] (its own); no triangles take the part away (its material with it).
     */
    private fun setPart(
        id: UUID,
        kind: Kind,
        indices: IntArray,
        bounds: MeshBounds?,
        material: Material?,
        anchor: MeshAnchor,
    ) {
        val p = parts.getOrPut(id) { Parts() }
        val existing = if (kind == Kind.KEPT) p.kept else p.rest
        fun store(part: Part?) {
            if (kind == Kind.KEPT) p.kept = part else p.rest = part
            if (p.kept == null && p.rest == null) parts.remove(id)
        }
        if (indices.isEmpty() || bounds == null) {
            existing?.let(::remove)
            material?.let { runCatching { it.close() } }
            store(null)
            return
        }
        val model = MeshModel(positions = anchor.vertices, triangleIndices = indices.asList())
        val box = box(bounds)
        if (existing != null && existing.mesh.replaceWithMeshModel(model, box)) {
            place(existing.entity, anchor)
            return
        }
        existing?.let(::remove)
        if (material == null) {
            // Its mesh wouldn't take the update and it has no material of its own yet: the next update builds it anew.
            store(null)
            return
        }
        val mesh = MeshResource.createWithMeshModel(model, box, "${RoomMeshConfig.HOLDER_NAME}_${short(id)}_${kind.name.lowercase()}")
        val entity = ModelEntity(mesh, material).also { it.setName("${RoomMeshConfig.HOLDER_NAME}_${short(id)}") }
        holder.addChild(entity)
        val part = Part(entity, mesh)
        place(entity, anchor)
        store(part)
    }

    /** Stands [entity] where PICO says [anchor] is: its transform is in Stage space, its vertices relative to it. */
    private fun place(
        entity: Entity,
        anchor: MeshAnchor,
    ) {
        val transform = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }
        transform.position = holder.convertPositionFrom(anchor.transform.position, null)
        transform.quaternion = holder.convertRotationFrom(anchor.transform.quaternion, null)
    }

    private fun drop(id: UUID) {
        val p = parts.remove(id) ?: return
        p.kept?.let(::remove)
        p.rest?.let(::remove)
        budget.remove(id.toString())
    }

    private fun clearParts() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        parts.keys.toList().forEach(::drop)
        budget.clear()
    }

    private fun remove(part: Part) {
        runCatching { holder.removeChild(part.entity) }
        runCatching { part.entity.destroy() }
        runCatching { part.mesh.close() }
    }

    /** A new part's own material: a copy of the occluder (the first part takes the one that loaded), or a wire colour. */
    private suspend fun newMaterial(
        mode: RoomMeshMode,
        kind: Kind,
    ): Material? =
        when (mode) {
            RoomMeshMode.OCCLUDE -> spare?.also { spare = null } ?: loadOccluder()
            RoomMeshMode.WIRE -> wire(kind)
            RoomMeshMode.OFF -> null
        }

    private suspend fun loadOccluder(): ShaderGraphMaterial? {
        val bundle = occluderBundle ?: return null
        return shelf.loading { withContext(Dispatchers.IO) { runCatching { ShaderGraphMaterial.loadFromAssetBundle(bundle, RoomMeshConfig.materialPath()) }.getOrNull() } }
    }

    private fun wire(kind: Kind): UnlitMaterial {
        val color: Color4 = if (kind == Kind.KEPT) RoomMeshConfig.WIRE_KEPT else RoomMeshConfig.WIRE_REST
        return UnlitMaterial.create().also {
            it.setBaseColor(color)
            it.setPolygonFillMode(PolygonFillMode.LINE)
        }
    }

    /** Loads the Occlusion Surface from `room_occluder.bundle` once, off the main thread; the anchors stand once it's in. */
    private fun loadShader() {
        if (occluderBundle != null || shaderLoad?.isActive == true || shaderMissing != null) return
        val start = clock()
        shaderLoad =
            scope.launch {
                var failure: Throwable? = null
                val bundle = shelf.get(RoomMeshConfig.OCCLUDER, loaded = { file -> CyLog.evt("room_mesh_bundle", "file" to file) }, failed = { failure = it })
                if (bundle == null) {
                    missing(if (failure != null) "bundle_failed" else "no_bundle", failure)
                    return@launch
                }
                val loaded =
                    shelf.loading { withContext(Dispatchers.IO) { runCatching { ShaderGraphMaterial.loadFromAssetBundle(bundle, RoomMeshConfig.materialPath()) } } }
                val material = loaded.getOrNull()
                if (material == null) {
                    missing("load_failed", loaded.exceptionOrNull())
                    return@launch
                }
                if (disposed) {
                    material.close()
                    return@launch
                }
                spare = material
                occluderBundle = bundle
                CyLog.evt("room_mesh_material", "surface" to "shader", "name" to material.getName(), "load_ms" to clock() - start)
                if (tracking && settings.mode == RoomMeshMode.OCCLUDE) {
                    latest.keys.toList().forEach { schedule(it, event = "material", now = true) }
                }
            }
    }

    private fun missing(
        reason: String,
        error: Throwable?,
    ) {
        shaderMissing = reason
        CyLog.evt("room_mesh_missing", "reason" to reason, "error" to error?.javaClass?.simpleName)
    }

    private fun box(bounds: MeshBounds): BoundingBox =
        BoundingBox(
            center = Vector3(bounds.center.x, bounds.center.y, bounds.center.z),
            halfExtent =
                Vector3(
                    max(bounds.halfExtent.x, RoomMeshConfig.MIN_HALF_EXTENT_M),
                    max(bounds.halfExtent.y, RoomMeshConfig.MIN_HALF_EXTENT_M),
                    max(bounds.halfExtent.z, RoomMeshConfig.MIN_HALF_EXTENT_M),
                ),
        )

    private fun short(id: UUID): String = id.toString().take(SHORT_ID)

    private fun format(v: Vector3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private companion object {
        val EMPTY = IntArray(0)
        const val UPDATED = "updated"
        const val PROBE_NAME = "room_mesh_probe"
        const val AXES = 3
        const val SHORT_ID = 8
        const val ERROR_CHARS = 80
    }
}

/**
 * PICO's mesh tracking is one for the whole app: it starts with the first room that wants it and stops with the last,
 * so a room rebuilt while the old one is still going doesn't stop the new one's tracking.
 */
private object MeshTracking {
    private var users = 0

    /** Starts tracking for the first user; the result for the log ("started", "shared" or the error). */
    @MainThread
    fun acquire(): String {
        users++
        if (users > 1) return "shared"
        return runCatching { MeshTrackingManager.start() }.fold({ "started" }, { "error:${it.javaClass.simpleName}" })
    }

    @MainThread
    fun release() {
        if (users == 0) return
        users--
        if (users == 0) runCatching { MeshTrackingManager.stop() }
    }
}
