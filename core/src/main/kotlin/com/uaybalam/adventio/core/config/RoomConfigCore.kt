package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.content.RoomSpot

/**
 * Where a story's props stand in the room (branch room-stage-props, 2026-10-26), in meters relative to the theater
 * window, on the floor: x right of the screen's center line, z from the screen plane toward the user. Each prop's spot
 * is set in the content editor (the human's decision: they stand toward the screen, around it, never behind the user,
 * turned as set and not toward the user); a prop without one stands at its slot's default spot. The constants are
 * floats with an `f` so the content editor reads them (kotlin_facts).
 */
object RoomConfigCore {
    /** The default spots, from the human's sketch: flanks beside the screen, a little in front of it… */
    const val FLANK_SPOT_X_M = 1.45f
    const val FLANK_SPOT_Z_M = 0.1f

    /** …outers behind the screen, out to the sides… */
    const val OUTER_SPOT_X_M = 2.0f
    const val OUTER_SPOT_Z_M = -1.0f

    /** …and fronts beside the user, a little ahead. */
    const val FRONT_SPOT_X_M = 1.3f
    const val FRONT_SPOT_Z_M = 1.35f

    /** A spot stands at most this far to either side of the screen's center line, and this far behind the screen. */
    const val SPOT_MAX_SIDE_M = 4f
    const val SPOT_MAX_BEHIND_M = 4f

    /**
     * Where the user is taken to stand: PICO opens the window about this far ahead of them. A spot stays at least
     * [AHEAD_MARGIN_M] ahead of it, and in the app a prop stays that far ahead of the user wherever the window is.
     */
    const val FALLBACK_DISTANCE_M = 1.75f
    const val AHEAD_MARGIN_M = 0.3f

    /** The window's height when its pose can't be measured. */
    const val FALLBACK_HEIGHT_M = 1.4f

    /** A measured pose is believed only inside these bounds: the window's horizontal distance from the user and its height. */
    const val POSE_MIN_DISTANCE_M = 0.5f
    const val POSE_MAX_DISTANCE_M = 6f
    const val POSE_MIN_HEIGHT_M = 0.2f
    const val POSE_MAX_HEIGHT_M = 3f

    /** The window must face the user: the cosine between its facing and the direction to the user, on the floor. */
    const val POSE_MIN_FACING_COS = 0.5f

    /** Points 1 m along the window's axes must come back this far from its center (no odd scale between the containers). */
    const val POSE_AXIS_MIN_M = 0.5f
    const val POSE_AXIS_MAX_M = 2f

    /** The window's right axis, flattened onto the floor, must keep this share of its length (a window rolled on its side fails). */
    const val POSE_MIN_LEVEL = 0.7f

    /** How far beside the screen and the console a prop's silhouette must stay, at the window plane (the window draws over nearer room content). */
    const val PANEL_MARGIN_M = 0.1f

    /** No prop stands closer to the user than this, edge to feet; a nearer one is pushed outward. */
    const val USER_CLEARANCE_M = 0.5f

    /** The farthest a spot may stand toward the user: [AHEAD_MARGIN_M] ahead of where they're taken to stand. */
    const val SPOT_MAX_FORWARD_M = FALLBACK_DISTANCE_M - AHEAD_MARGIN_M

    /** Where a prop without a spot stands: its slot's default spot (left slots mirrored), turned by its window yaw. */
    fun defaultSpot(
        slot: TheaterSlot,
        yawDeg: Float,
    ): RoomSpot =
        when (slot) {
            TheaterSlot.RIGHT_FLANK -> RoomSpot(FLANK_SPOT_X_M, FLANK_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_FLANK -> RoomSpot(-FLANK_SPOT_X_M, FLANK_SPOT_Z_M, yawDeg)
            TheaterSlot.RIGHT_OUTER -> RoomSpot(OUTER_SPOT_X_M, OUTER_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_OUTER -> RoomSpot(-OUTER_SPOT_X_M, OUTER_SPOT_Z_M, yawDeg)
            TheaterSlot.RIGHT_FRONT -> RoomSpot(FRONT_SPOT_X_M, FRONT_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_FRONT -> RoomSpot(-FRONT_SPOT_X_M, FRONT_SPOT_Z_M, yawDeg)
        }
}
