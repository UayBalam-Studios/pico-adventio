package com.uaybalam.adventio.config

/**
 * The room props experiment (branch room-stage-props, 2026-10-26): while a story runs, its props stand around the
 * user's room in a PICO Stage opened in Full Space with the Mixed (passthrough) style.
 */
object RoomConfig {
    /** The Stage's id in `mainApp`; a Stage other than the default one needs no manifest entry. */
    const val STAGE_ID = "room"

    /** The Stage's SpatialView only hosts entities, so its 2D size doesn't matter. */
    const val SPATIAL_VIEW_DP = 1

    // The spike's probe (DBG `room_probe`, temporary): crate markers and two readings of the window's pose.
    const val PROBE_MARKER_HEIGHT_M = 0.3f
    const val PROBE_FLOOR_DISTANCE_M = 1.5f
    const val PROBE_SCREEN_OFFSET_M = 0.4f
    const val PROBE_POSE_REPEAT_MS = 1000L
}
