package com.uaybalam.adventio.config

import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode

/**
 * The room props experiment (branch room-stage-props, 2026-10-26): while a story runs, its props stand around the
 * user's room in a PICO Stage opened in Full Space with the Mixed (passthrough) style.
 */
object RoomConfig {
    /** The Stage's id in `mainApp`; a Stage other than the default one needs no manifest entry. */
    const val STAGE_ID = "room"

    /**
     * The user's real hands and arms in the room (2026-11-18): Visible draws them in front of the room's content, as the
     * world mesh lets real furniture hide it (PICO 6.1 `UpperLimbRenderMode`; Default follows the system setting).
     */
    val UPPER_LIMB = UpperLimbRenderMode.Visible

    /** Whether a story opens the room (DBG `room_props` turns it off and on for the next stories). */
    const val ENABLED = true

    /** Room props stand at this many times their size around the window (the human's pick, 2026-10-26: a pine is 1.52 m). */
    const val SCALE = 2.5f
    const val SCALE_MIN = 0.5f
    const val SCALE_MAX = 5f

    /** How long a story's props wait out of sight for the room to open, before they stand around the window instead. */
    const val HOLD_MS = 2500L

    /**
     * Right after the room opens, the window's pose can still convert through the Stage's frame from before it lined up
     * with the user (2026-10-26, emulator: 1.65 m low and turned 23°, for up to 1.15 s after the room was ready, or not
     * at all). So the pose is read no sooner than [POSE_SETTLE_MIN_MS] after the room is ready, sampled every
     * [POSE_SAMPLE_MS] until two samples in a row agree within [POSE_AGREE_M], for at most [POSE_SETTLE_MAX_MS].
     */
    const val POSE_SETTLE_MIN_MS = 1500L
    const val POSE_SAMPLE_MS = 100L
    const val POSE_SETTLE_MAX_MS = 3000L
    const val POSE_AGREE_M = 0.01f

    /**
     * While props stand in the room, the window's pose is read again every [POSE_WATCH_MS]; when the window has moved
     * more than [POSE_MOVED_M] (the user moved it, or the Stage lined up late), the props stand again around it.
     */
    const val POSE_WATCH_MS = 2000L
    const val POSE_MOVED_M = 0.05f

    /** The size props are measured in when the window hasn't measured its own yet (the emulator's, Phase 1). */
    const val FALLBACK_METERS_PER_DP = 0.0008f

    /** The Stage's SpatialView only hosts entities, so its 2D size doesn't matter. */
    const val SPATIAL_VIEW_DP = 1

    /** The codes [com.uaybalam.adventio.platform.RoomStageDoor] gives an open that failed before PICO answered. */
    const val ERROR_EXCEPTION = -1
    const val ERROR_NO_WINDOW = -2
}
