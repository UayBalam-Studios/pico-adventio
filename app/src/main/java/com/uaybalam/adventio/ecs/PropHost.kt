package com.uaybalam.adventio.ecs

import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.core.props.PropPlacement

/**
 * Where a [PropRenderer]'s holders stand (branch room-stage-props, 2026-10-26): the theater window's SpatialView, or the
 * room Stage's root. [logFields] tag the renderer's prop logs; the window's add none, so its lines stay as they were.
 */
sealed interface PropHost {
    val logFields: Array<Pair<String, Any?>>

    /** Puts [holder] at [placement] and adds it; false when it couldn't be added. */
    fun add(
        holder: Entity,
        placement: PropPlacement,
    ): Boolean

    fun remove(holder: Entity)

    /** [holder]'s bounds as `prop_bounds` logs them: min and max in the container's meters. */
    fun bounds(holder: Entity): Pair<Vector3, Vector3>

    /** The window's SpatialView: placements are in its meters (D-22). */
    class Window(private val content: SpatialViewContent) : PropHost {
        override val logFields: Array<Pair<String, Any?>> = emptyArray()

        override fun add(
            holder: Entity,
            placement: PropPlacement,
        ): Boolean {
            val transform = transformOf(holder)
            val p = placement.position
            transform.position = Vector3(p.x, p.y, p.z)
            transform.eulerAngles = EulerAngles(0f, placement.yawDeg, 0f)
            transform.scaleVector = Vector3(placement.scale, placement.scale, placement.scale)
            content.addEntity(holder)
            return true
        }

        override fun remove(holder: Entity) = content.removeEntity(holder)

        override fun bounds(holder: Entity): Pair<Vector3, Vector3> = holder.getVisualBounds(null).let { it.min to it.max }
    }

    /**
     * The room Stage's root. Placements are in Stage meters, but the root sits apart from the Stage's origin (the
     * spike: (−0.512, 0.288, 0.256), unrotated), so each one goes through the root's conversions; `null` there means the
     * Stage. Bounds come back in the root's frame and go to Stage meters the same way.
     */
    class Room(private val root: Entity) : PropHost {
        override val logFields: Array<Pair<String, Any?>> = arrayOf("space" to "room")

        override fun add(
            holder: Entity,
            placement: PropPlacement,
        ): Boolean {
            val transform = transformOf(holder)
            val p = placement.position
            transform.position = root.convertPositionFrom(Vector3(p.x, p.y, p.z), null)
            transform.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawDeg, 0f).toQuat(), null)
            transform.scaleVector = Vector3(placement.scale, placement.scale, placement.scale)
            return root.addChild(holder)
        }

        override fun remove(holder: Entity) {
            root.removeChild(holder)
        }

        override fun bounds(holder: Entity): Pair<Vector3, Vector3> =
            holder.getVisualBounds(null).let { root.convertPositionTo(it.min, null) to root.convertPositionTo(it.max, null) }
    }
}

private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }
