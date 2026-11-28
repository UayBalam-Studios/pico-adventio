package com.uaybalam.adventio.core.config

/**
 * Where a story's creature stands in the room (2026-10-29), in the room frame RoomConfigCore uses: x right of the
 * screen's center line, y up from the floor, z from the screen plane toward the user. Rukul's clips and roam path come
 * from tools/blender/build_rukul.py, drawn around Rukul's Wrath's props with the window's center PATH_WINDOW_HEIGHT_M up.
 */
object CreatureConfigCore {
    /**
     * The creature stays away from the story's breach (Hold the Gate, the human's decision, 2026-11-27): his roam was
     * fitted to the room's props, not to the gate that stands there for the game. False keeps him circling instead.
     */
    const val AWAY_AT_BREACH = true

    /** The window height the roam path was drawn for (RoomConfigCore.FALLBACK_HEIGHT_M). */
    const val PATH_WINDOW_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    /**
     * A window opened higher than that lifts the whole creature by the difference, at most MAX_LIFT_M, so his pass in
     * front of the screen stays above it (the window draws over room content, F45). A lower window doesn't lower him:
     * his clearance from the props was checked at the path's height.
     */
    const val MAX_LIFT_M = 0.4f

    /**
     * The fire breath: he stands turned BREATH_SIDE_DEG to the user's left of the line from the user to the screen, so
     * his fire doesn't cross the window (which would draw over it), facing the user, at the distance where his flame,
     * leaving the mouth along its aim, reaches the user's eyes BREATH_REACH_M out. The flame is fireLengthM long.
     */
    const val BREATH_SIDE_DEG = 35f
    const val BREATH_REACH_M = 1.5f

    /**
     * The mini-game's spit (FireWindow.FLARE, the human's pick, 2026-11-24): his fire flares from the breath's start until
     * this long after its full fire, when the fireball leaves, instead of streaming 1.6 m for over a second at 8 m.
     */
    const val FLARE_TAIL_S = 0.35f

    /** Reduce Motion: he perches still here, left of the screen and in front of the left pine, turned toward the user. */
    const val PERCH_X_M = -2.3f
    const val PERCH_Y_M = 1.95f
    const val PERCH_Z_M = 0.35f
    const val PERCH_YAW_DEG = 35f

    /**
     * Where he lies when the run comes back after his fall (a Resume): right of the screen and toward the user, in
     * front of the right pine, his head toward the screen's center line (2026-10-29, after the props moved back).
     */
    const val DOWN_X_M = 2.5f
    const val DOWN_Z_M = 0.8f
    const val DOWN_YAW_DEG = -90f

    /**
     * The fire breath baked into a creature model (tools/blender/build_rukul.py's FIRE_MATERIALS): its glTF materials are
     * named with this prefix. The app hides them while the Editor's fire layer carries the breath (2026-11-24);
     * CreatureFilesTest checks the model still has them.
     */
    const val FIRE_MATERIAL_PREFIX = "Rukul_fire_"
    const val FIRE_MATERIALS = 7

    /** The clips every creature model has (named animations in its GLB). */
    val CLIPS = listOf("roam", "hover", "glide", "breath", "fall", "down")
}
