package com.uaybalam.adventio.core.config

/**
 * The room's world mesh (2026-11-18): PICO's spatial mesh of the user's room, drawn as an occluder so that real things
 * hide the story's props and creature behind them. Labels are PICO's `SemanticLabelType` names, so `:core` stays free of
 * the SDK.
 */
object RoomMeshConfigCore {
    const val FLOOR_LABEL = "FLOOR"

    /**
     * What hides content by default (the human's pick, 2026-11-18): furniture and people. Walls, the ceiling, doors,
     * windows, openings, curtains, wall art, beams, stairways and the floor never do, so the stories' room sets (built as
     * if the room had no walls) keep their size. UNKNOWN stays out: nothing hides behind something PICO can't name.
     */
    val FURNITURE_LABELS =
        setOf(
            "TABLE",
            "SOFA",
            "CHAIR",
            "BED",
            "CABINET",
            "PLANT",
            "LAMP",
            "SCREEN",
            "REFRIGERATOR",
            "WASHING_MACHINE",
            "COLUMN",
            "HUMAN",
        )

    /** A triangle hides content when at least this many of its three vertices carry a label that does. */
    const val KEEP_VOTES = 2

    /** At most this many occluding triangles stand at once; an anchor that would pass it waits (`room_mesh_budget`). */
    const val MAX_TRIANGLES = 150_000

    /** An anchor's mesh is rebuilt at most this often, however often PICO updates it. */
    const val UPDATE_MIN_MS = 500L

    /** `room_mesh_anchor` names this many of an anchor's labels, the commonest first. */
    const val LOG_LABELS = 4
}
