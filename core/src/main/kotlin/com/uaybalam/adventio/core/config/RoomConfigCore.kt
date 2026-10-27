package com.uaybalam.adventio.core.config

/**
 * Where a story's props stand in the room (branch room-stage-props, 2026-10-26), in Stage meters: +y up from the real
 * floor, the user at the Stage origin facing −Z. An offset is measured from its [RoomAnchor] along the theater window's
 * right ([RoomOffset.rightM], negative to the left) and from the window toward the user ([RoomOffset.forwardM]).
 */
enum class RoomAnchor {
    /** The floor point under the theater window's center. */
    THEATER,

    /** The floor point under the user, along the window's axes: it keeps a prop beside the user wherever the window is. */
    USER,
}

data class RoomOffset(val anchor: RoomAnchor, val rightM: Float, val forwardM: Float)

/** A room layout: the right-hand slots' offsets; each left-hand slot mirrors its pair. */
enum class RoomLayout(
    private val flank: RoomOffset,
    private val outer: RoomOffset,
    private val front: RoomOffset,
) {
    /** The default (the human's pick, 2026-10-26): flanks beside the screen, outers out to the sides, fronts beside the user. */
    AROUND_YOU(RoomOffset(RoomAnchor.THEATER, 1.45f, 0.10f), RoomOffset(RoomAnchor.THEATER, 2.30f, 0.90f), RoomOffset(RoomAnchor.USER, 1.30f, 0.15f)),

    /** The window's arrangement, spaced out for room-size props: outers behind the flanks, fronts nearest the user. */
    FRAMING(RoomOffset(RoomAnchor.THEATER, 1.60f, 0.00f), RoomOffset(RoomAnchor.THEATER, 2.60f, -0.60f), RoomOffset(RoomAnchor.THEATER, 1.30f, 1.00f)),

    /** Like [AROUND_YOU], with the fronts behind the user. */
    ALL_AROUND(RoomOffset(RoomAnchor.THEATER, 1.45f, 0.10f), RoomOffset(RoomAnchor.THEATER, 2.30f, 0.90f), RoomOffset(RoomAnchor.USER, 1.00f, 1.15f)),
    ;

    fun offset(slot: TheaterSlot): RoomOffset =
        when (slot) {
            TheaterSlot.RIGHT_FLANK -> flank
            TheaterSlot.RIGHT_OUTER -> outer
            TheaterSlot.RIGHT_FRONT -> front
            TheaterSlot.LEFT_FLANK -> flank.mirrored()
            TheaterSlot.LEFT_OUTER -> outer.mirrored()
            TheaterSlot.LEFT_FRONT -> front.mirrored()
        }

    private fun RoomOffset.mirrored() = copy(rightM = -rightM)

    companion object {
        fun parse(name: String): RoomLayout? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

object RoomConfigCore {
    /** Where the window is taken to stand when its pose can't be measured: PICO opens it about 1.75 m ahead. */
    const val FALLBACK_DISTANCE_M = 1.75f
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
}
