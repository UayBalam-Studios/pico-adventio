package com.uaybalam.adventio.ecs

import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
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

    /**
     * Whether each prop appears as soon as it stands, or the whole set together once the last is ready. A room set
     * can hold up to MAX_STORY_PROPS props loading one after another, so it fills one by one (the human's decision,
     * 2026-10-28); around the window the set appears together, as it always has.
     */
    val appearEach: Boolean

    val logFields: Array<Pair<String, Any?>>

    /** A Planar window is a box from its plane to [depthM] in front; PICO clips 3D content outside it (2026-10-21). */
    data class DepthBox(val depthM: Float, val constraints: PropConstraints)

    /** Around the screen: PropPlanner's slots for the screen's size ([layout]), inside the window's box. */
    class Window(
        private val metersPerDp: Float,
        private val layout: TheaterLayout,
    ) : PropLayout {
        private val constraints = PropConstraints(TheaterConfig.FRONT_ALLOWED, TheaterConfig.BEHIND_ALLOWED)

        override fun plan(
            props: List<PropRef>,
            catalog: PropCatalog,
        ): List<PropPlacement> = PropPlanner.plan(props, catalog, constraints, metersPerDp, TheaterConfig.SCALE, layout)

        override val box = DepthBox(TheaterConfigCore.WINDOW_DEPTH_DP * metersPerDp, constraints)

        override val appearEach = false

        override val logFields: Array<Pair<String, Any?>> =
            arrayOf("front_allowed" to TheaterConfig.FRONT_ALLOWED, "behind_allowed" to TheaterConfig.BEHIND_ALLOWED, "screen" to layout.size.name)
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

        override val appearEach = true
    }
}
