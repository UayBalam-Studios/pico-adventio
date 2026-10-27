package com.uaybalam.adventio.ecs

import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.props.PropConstraints
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.core.props.PropPlanner

/**
 * How a [PropRenderer] plans a set (branch room-stage-props, 2026-10-26), whether a box bounds it, and what
 * `props_placed` adds about it.
 */
sealed interface PropLayout {
    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
    ): List<PropPlacement>

    /** The box the props must stay inside, or null where nothing bounds them. */
    val box: DepthBox?

    val logFields: Array<Pair<String, Any?>>

    /** A Planar window is a box from its plane to [depthM] in front; PICO clips 3D content outside it (2026-10-21). */
    data class DepthBox(val depthM: Float, val constraints: PropConstraints)

    /** Around the screen: PropPlanner's slots, inside the window's box. */
    class Window(private val metersPerDp: Float) : PropLayout {
        private val constraints = PropConstraints(TheaterConfig.FRONT_ALLOWED, TheaterConfig.BEHIND_ALLOWED)

        override fun plan(
            props: List<PropRef>,
            catalog: PropCatalog,
        ): List<PropPlacement> = PropPlanner.plan(props, catalog, constraints, metersPerDp, TheaterConfig.SCALE)

        override val box = DepthBox(TheaterConfigCore.WINDOW_DEPTH_DP * metersPerDp, constraints)

        override val logFields: Array<Pair<String, Any?>> = arrayOf("front_allowed" to TheaterConfig.FRONT_ALLOWED, "behind_allowed" to TheaterConfig.BEHIND_ALLOWED)
    }

    /** In the room: the placements RoomSession planned, in Stage meters, with what it logs about them. */
    class Room(
        private val placements: List<PropPlacement>,
        override val logFields: Array<Pair<String, Any?>>,
    ) : PropLayout {
        override fun plan(
            props: List<PropRef>,
            catalog: PropCatalog,
        ): List<PropPlacement> = placements

        override val box: DepthBox? = null
    }
}
