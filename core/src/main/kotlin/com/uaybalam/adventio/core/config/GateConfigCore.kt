package com.uaybalam.adventio.core.config

/**
 * Gatehouse Lockdown, Rukul's Wrath's first mini-game (the human's decisions, 2026-11-25): the player bars the castle
 * gate in six steps, in order, before the goblin army reaches it. Positions are in the yard frame GateStaging builds:
 * origin on the floor at the gate's middle, x to the player's right, y up, z back toward the player (the gate stands
 * toward where the theater window stood). The motions are the prototype's (claude.ai/artifact/5Y9m2URRWXxAAjjUj6Ggkd).
 * Every figure is a first guess, to be tuned on the headset (phase 3).
 */
object GateConfigCore {
    // ---- the countdown ----

    /** The goblin army reaches the gate this long after the game starts, and the gate falls. */
    const val TIME_S = 90f

    /** A wrong key costs this much of the time left. */
    const val WRONG_KEY_PENALTY_S = 5f

    /** From this much time left, the HUD's countdown turns to the warning colour (it never flashes: PRD SP-09). */
    const val HURRY_S = 15f

    // ---- turning: pinch and hold turns the windlass and the crank at a steady speed ----

    /** The windlass winds the leaves shut in WIND_TURNS turns; the crank drives the drawbar across in CRANK_TURNS. */
    const val WIND_TURNS = 2f
    const val CRANK_TURNS = 2f

    /** Holding the windlass or the crank turns it this fast. */
    const val WIND_TURNS_PER_S = 0.5f
    const val CRANK_TURNS_PER_S = 0.6f

    /** A ratchet click every 1/TICKS_PER_TURN of a turn. */
    const val TICKS_PER_TURN = 12

    /** Which way the drum and the crank turn, about their own +z (the prototype's: the crank clockwise seen from the front). */
    const val DRUM_SIGN = 1f
    const val CRANK_SIGN = -1f

    // ---- the motions, in seconds of the game's clock (the prototype's tweens) ----

    /** The leaves bang shut after the last wind; the drawbar clunks home after the last turn of the crank. */
    const val SHUT_S = 0.3f
    const val BAR_HOME_S = 0.25f

    /** The top bolt slides into its keeper. */
    const val BOLT_SLIDE_S = 0.56f

    /** A padlock lifts up and out, its hasp swings shut under it, and it settles: then the key tray opens. */
    const val LOCK_LIFT_S = 0.3f
    const val HASP_CLOSE_S = 0.56f
    const val LOCK_LOWER_S = 0.32f

    /** The keys rise into the tray, each TRAY_STAGGER_S after the one before. */
    const val TRAY_KEY_S = 0.48f
    const val TRAY_STAGGER_S = 0.08f

    /** The right key: the others sink away while it flies to the keyhole, goes in, turns, latches the lock, turns back and pulls out. */
    const val KEY_LEAVE_S = 0.38f
    const val KEY_FLY_S = 0.72f
    const val KEY_IN_S = 0.3f
    const val KEY_TURN_S = 0.36f
    const val LATCH_S = 0.22f
    const val LATCH_HOLD_S = 0.26f
    const val KEY_BACK_S = 0.26f
    const val KEY_OUT_S = 0.44f

    /** A wrong key shakes this long (the time it costs is taken at once). */
    const val WRONG_KEY_S = 0.52f

    /** A floor bolt lifts, turns back in its guides, drops into its socket and bounces. */
    const val FLOOR_LIFT_S = 0.16f
    const val FLOOR_TURN_S = 0.36f
    const val FLOOR_DROP_S = 0.26f
    const val FLOOR_BOUNCE_S = 0.12f
    const val FLOOR_BOUNCE_M = 0.012f

    /** Time out: the leaves burst open (and the bars slide back) this fast. */
    const val BREACH_S = 0.6f
    const val BREACH_BARS_S = 0.15f

    /** After the result, the game holds this long (the HUD's last word) before it fades out. */
    const val END_HOLD_S = 2.5f

    // ---- the key tray, which opens by the padlock when it's pinched ----

    /**
     * The tray stands TRAY_OUT_M in front of the padlock's keyhole, on the line from it to the eyes (the human's note
     * from the headset, 2026-11-25: closer to the door; it stood 0.55 m from the eyes), its keys standing across that
     * line: two on each side, TRAY_SPACING_M apart, with TRAY_GAP_M more between the middle two, so the lock's symbol
     * shows between them (2026-11-25, the emulator, a bow hid it). 0.4 m clears the padlock as it lifts out
     * (LOCK_LIFT_Z_M) and keeps the tray in front of the gate's face (GateFilesTest). Tuned farther out, it stays at
     * least TRAY_NEAREST_EYES_M from the eyes.
     */
    const val TRAY_OUT_M = 0.4f
    const val TRAY_NEAREST_EYES_M = 0.3f
    const val TRAY_SPACING_M = 0.105f
    const val TRAY_GAP_M = 0.12f

    /** A key's height, blade tip to bow, in the tray (gate.json's key targets; GateFilesTest checks it). */
    const val KEY_HEIGHT_M = 0.1546f

    /** The keys rise into the tray from this far below it (and sink back as much), never from below the floor. */
    const val TRAY_RISE_M = 0.32f

    /** In the tray each key bobs and turns a little, and a wrong one shakes (rad/s rates, degrees and meters). */
    const val TRAY_BOB_M = 0.005f
    const val TRAY_BOB_RATE = 2.1f
    const val TRAY_BOB_PHASE = 1.3f
    const val TRAY_WOBBLE_DEG = 10.3f
    const val TRAY_WOBBLE_RATE = 0.9f
    const val KEY_SHAKE_DEG = 11.5f
    const val KEY_SHAKE_RATE = 48f

    // ---- the beacons over the part to use next: a slow pulse (0.5 Hz, well under PRD SP-09's 3 Hz) ----
    const val BEACON_PULSE_RATE = 3.2f
    const val BEACON_PULSE_SCALE = 0.12f
    const val BEACON_OPACITY = 0.55f
    const val BEACON_OPACITY_SWING = 0.25f

    /** A beacon stands this far in front of its spot, toward the eyes. */
    const val BEACON_TOWARD_EYE_M = 0.03f

    // ---- where it stands ----

    /** The gate's middle stands this far ahead of the player's head, on the floor, toward where the window stood. */
    const val GATE_AHEAD_M = 2.8f

    /** Closer than this to the window (on the floor), the gate faces along the window's own facing instead. */
    const val MIN_WINDOW_DISTANCE_M = 0.3f

    /** Without a head pose, the player's eyes are taken at the Stage's origin, at the window's height (RoomConfigCore). */
    const val FALLBACK_EYE_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    /**
     * The windlass stands to the player's left, its spokes toward them (yaw 180: its drum's +z toward the gate): 1.95 m
     * left of the gate's middle and 1.3 m in front of it, its far end clear of the left jamb and the left leaf's swing
     * (GateFilesTest checks it).
     */
    const val WINDLASS_X_M = -1.95f
    const val WINDLASS_Z_M = 1.3f
    const val WINDLASS_YAW_DEG = 180f

    /** The goblins' drums: a loop that comes closer behind the gate as the time runs out, so it grows louder. */
    const val DRUMS_FAR_M = 12f
    const val DRUMS_NEAR_M = 3.5f
    const val DRUMS_HEIGHT_M = 1.2f

    /**
     * The HUD, an attachment panel beside the gate's right jamb and a little in front of it, turned toward the player
     * (2026-11-27: closer to the door, the human's request; it hung 1.4 m from the player, low on their right). Its corners
     * stay out of the gate's frame and the right leaf's swing, and from eyes HUD_CLEAR_EYES_M high neither the open right
     * leaf (the windlass step) nor the jamb hides it (GateFilesTest). It hangs about 2.8 m away, so it's drawn at twice the
     * scale of a panel at arm's length (a room panel comes out about 1 mm a dp at scale 1, BallistaConfig.HUD_SCALE) and
     * reads about as large. HUD_HALF_WIDTH_M and HUD_HALF_HEIGHT_M are half its size at scale 1 (GateConfig.HUD_WIDTH_DP,
     * and about its height). Here rather than in GateConfig so DBG `gate_tune` can move it (phase 3); Hold the Gate's HUD
     * stands at the same spot (BreachConfigCore).
     */
    const val HUD_X_M = 2.0f
    const val HUD_Y_M = 1.35f
    const val HUD_Z_M = 0.85f
    const val HUD_SCALE = 2f
    const val HUD_HALF_WIDTH_M = 0.25f
    const val HUD_HALF_HEIGHT_M = 0.25f
    val HUD_CLEAR_EYES_M = listOf(1.1f, 1.6f, 1.9f)

    // ---- the gesture targets: each part's box from gate.json, grown and never thinner than a minimum ----
    const val TARGET_GROW = 1.3f
    const val TARGET_MIN_M = 0.18f
    const val KEY_TARGET_MIN_M = 0.08f

    // ---- DBG gate_tune (phase 3, 2026-11-25): the range each knob of GateTunings takes; a value outside it is refused ----

    /**
     * Knob key to its range. `ahead` starts where the open leaves still clear the player by 0.6 m (GateFilesTest); the
     * windlass and the HUD can be put anywhere in reach, and only the defaults are checked against the gate.
     */
    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to 10f..600f,
            "penalty" to 0f..60f,
            "hurry" to 0f..120f,
            "wind_turns" to 0.25f..10f,
            "crank_turns" to 0.25f..10f,
            "wind_speed" to 0.05f..5f,
            "crank_speed" to 0.05f..5f,
            "ahead" to 2.1f..8f,
            "windlass_x" to -5f..5f,
            "windlass_z" to 0f..5f,
            "tray_out" to 0.25f..2.5f,
            "hud_x" to -4f..4f,
            "hud_y" to 0.2f..3f,
            "hud_z" to -1f..5f,
            "hud_scale" to 0.25f..4f,
            "target_grow" to 1f..4f,
            "target_min" to 0.02f..0.8f,
            "key_target_min" to 0.02f..0.4f,
            "drums_far" to 1f..40f,
            "drums_near" to 0.5f..40f,
        )

    // ---- the frame clock and the game's random numbers ----

    /** A frame longer than this counts as this long. */
    const val MAX_FRAME_S = 0.1f

    /** The key tray's order is drawn from the run's seed and this, so the same run lays the same tray. */
    const val SEED_SALT = 0x6A09E667L

    // ---- the rig: assets/minigame/gate.json's (tools/blender/build_gate.py); GateFilesTest checks they agree ----

    /** The leaves start swung open toward the player; the hasps start folded back; the floor bolts start turned in their guides. */
    const val LEAF_OPEN_DEG = 78f
    const val HASP_OPEN_DEG = -165f
    const val BOLT_TURN_DEG = 90f

    /** How far the top bolt and the drawbar slide along +x, and how far the floor bolts start raised. */
    const val TOP_BOLT_M = 0.18f
    const val DRAWBAR_M = 0.69f
    const val FLOOR_RAISE_M = 0.18f

    /** The padlocks' bodies start this far down (their shackles open), and rise as they latch. */
    const val LATCH_DROP_M = 0.024f

    /** A padlock lifts this much up and out (+z) while its hasp closes; a floor bolt lifts this much before it turns. */
    const val LOCK_LIFT_Y_M = 0.042f
    const val LOCK_LIFT_Z_M = 0.114f
    const val FLOOR_LIFT_M = 0.024f

    /** The key stops KEY_FRONT_M in front of the keyhole, goes KEY_IN_M in, and pulls KEY_OUT_M back out; in the lock it's this much bigger than in the tray. */
    const val KEY_FRONT_M = 0.075f
    const val KEY_IN_M = 0.012f
    const val KEY_OUT_M = 0.1f
    const val KEY_LOCK_SCALE = 1.5f

    /** The keyholes in the gate's frame, the bodies at rest. */
    const val UPPER_KEYHOLE_X_M = 0.051f
    const val UPPER_KEYHOLE_Y_M = 1.3365f
    const val UPPER_KEYHOLE_Z_M = 0.0735f
    const val LOWER_KEYHOLE_X_M = 0.051f
    const val LOWER_KEYHOLE_Y_M = 0.2715f
    const val LOWER_KEYHOLE_Z_M = 0.0735f
}
