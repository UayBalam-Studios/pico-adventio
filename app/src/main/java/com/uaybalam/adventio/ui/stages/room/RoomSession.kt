package com.uaybalam.adventio.ui.stages.room

import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.log.CyLog
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * The room Stage's 3D content (branch room-stage-props, 2026-10-26): a root entity in the Stage's SpatialView, which
 * the story's props hang under. It lives as long as the Stage's composition. Stage space is in meters from the floor
 * under the headset when the Stage opened, the user facing −Z; `null` in PICO's conversions means that space.
 */
class RoomSession {
    var root: Entity? = null
        private set
    private val markers = mutableListOf<Entity>()
    private var markerTemplate: Entity? = null

    @MainThread
    fun onSpatialViewReady(content: SpatialViewContent) {
        val root = Entity().also { it.setName(ROOT_NAME) }
        content.addEntity(root)
        this.root = root
        val origin = root.convertPositionTo(Vector3(0f, 0f, 0f), null)
        val turn = root.convertRotationTo(Quat.identity(), null).toEulerAngles()
        CyLog.evt("room_root", "origin" to format(origin), "pitch_yaw_roll" to "%.1f,%.1f,%.1f".format(turn.pitch, turn.yaw, turn.roll))
    }

    /**
     * Spike probe (DBG `room_probe pose`, temporary): where the theater window's SpatialView origin ([anchor]) and its
     * +x and +z axes stand in Stage space, converted through the room's root.
     */
    @MainThread
    fun probePose(
        anchor: Entity,
        label: String,
    ) {
        val root = root ?: return
        fun stage(local: Vector3): Vector3 = root.convertPositionTo(anchor.convertPositionTo(local, root), null)
        val center = stage(Vector3(0f, 0f, 0f))
        val plusX = stage(Vector3(1f, 0f, 0f))
        val plusZ = stage(Vector3(0f, 0f, 1f))
        val facing = Vector3(plusZ.x - center.x, plusZ.y - center.y, plusZ.z - center.z)
        CyLog.evt(
            "room_pose",
            "t" to label,
            "center" to format(center),
            "plus_x" to format(plusX),
            "plus_z" to format(plusZ),
            "distance_m" to "%.3f".format(sqrt(center.x * center.x + center.z * center.z)),
            "facing_yaw" to "%.1f".format(Math.toDegrees(atan2(facing.x, facing.z).toDouble())),
        )
    }

    /**
     * Spike probe (DBG `room_probe markers`, temporary): placeholder crates on the Stage floor 1.5 m ahead, and (with the
     * window's [anchor]) 0.4 m in front of and behind the screen's center and in the left wing. Each logs where it stands
     * in Stage space.
     */
    @MainThread
    suspend fun probeMarkers(
        anchor: Entity?,
        metersPerDp: Float,
    ) {
        val root = root ?: return
        clearMarkers()
        val template = markerTemplate ?: runCatching { Entity.loadSuspend(MARKER_URI) }.getOrNull()?.also { markerTemplate = it }
        if (template == null) {
            CyLog.evt("room_marker_failed", "uri" to MARKER_URI)
            return
        }
        val targets = mutableListOf("floor" to root.convertPositionFrom(Vector3(0f, 0f, -RoomConfig.PROBE_FLOOR_DISTANCE_M), null))
        if (anchor != null && metersPerDp > 0f) {
            val screenY = TheaterConfigCore.SCREEN_CENTER_Y_DP * metersPerDp
            val wingX = (TheaterConfigCore.SCREEN_WIDTH_DP + TheaterConfigCore.WING_WIDTH_DP) / 2 * metersPerDp
            val d = RoomConfig.PROBE_SCREEN_OFFSET_M
            targets += "screen_front" to anchor.convertPositionTo(Vector3(0f, screenY, d), root)
            targets += "screen_back" to anchor.convertPositionTo(Vector3(0f, screenY, -d), root)
            targets += "left_wing" to anchor.convertPositionTo(Vector3(-wingX, screenY, 0f), root)
        }
        targets.forEach { (name, local) ->
            val marker = runCatching { template.clone(Entity.CloneOptions(recursive = true)) }.getOrNull() ?: return@forEach
            val transform = marker.components.get<TransformComponent>() ?: TransformComponent().also { marker.components.set(it) }
            val s = RoomConfig.PROBE_MARKER_HEIGHT_M
            transform.position = local
            transform.scaleVector = Vector3(s, s, s)
            if (!root.addChild(marker)) {
                marker.destroy()
                return@forEach
            }
            markers += marker
            val bounds = marker.getVisualBounds(null)
            CyLog.evt(
                "room_marker",
                "name" to name,
                "stage" to format(root.convertPositionTo(local, null)),
                "min" to format(bounds.min),
                "max" to format(bounds.max),
            )
        }
    }

    @MainThread
    fun clearMarkers() {
        markers.forEach { root?.removeChild(it); it.destroy() }
        markers.clear()
    }

    @MainThread
    fun dispose() {
        clearMarkers()
        markerTemplate?.destroy()
        markerTemplate = null
        root = null
    }

    private fun format(v: Vector3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private companion object {
        const val ROOT_NAME = "room_root"
        const val MARKER_URI = "asset://props/PH_cargo_crate.glb"
    }
}
