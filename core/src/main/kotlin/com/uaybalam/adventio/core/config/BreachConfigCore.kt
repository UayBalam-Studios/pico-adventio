package com.uaybalam.adventio.core.config

/**
 * Hold the Gate (the human's request, 2026-11-27), Rukul's Wrath's game between scenes 1 and 2: a battering ram pounds
 * the barred gate for TIME_S while the player hammers its damage back. The round's figures are the web prototype's final
 * TUNING (claude.ai/artifact/ErvyJwx9sbqL4TVVpEnTAf), where an idle player loses at about 33 s and quick-to-slow players
 * hold out; DBG `breach_tune` changes some of them for the next game (BreachTuning).
 */
object BreachConfigCore {
    // ---- the round ----
    const val TIME_S = 60f

    /**
     * The shortest hold: DBG `breach_tune time` can't go under it, nor a TIME companion's shorter hold (2026-11-28: the
     * reinforcements come RunConfig.TIME_BONUS_S sooner, AbilityRules.breachRules).
     */
    const val MIN_TIME_S = 10f
    const val INTEGRITY = 100f

    /** The ram's first blow after the start, then its gap between blows: GAP_S[i] until UNTIL_S[i] into the round, then the last. */
    const val FIRST_HIT_S = 1.6f
    val RAM_UNTIL_S = listOf(15f, 30f, 45f)
    val RAM_GAP_S = listOf(3.2f, 2.7f, 2.3f, 1.9f)

    /** Each gap is stretched or shrunk by up to this share, at random. */
    const val RAM_JITTER = 0.15f

    /** From this far into the round, a blow damages two parts this often. */
    const val SECOND_TARGET_FROM_S = 30f
    const val SECOND_TARGET_CHANCE = 0.35f

    /** Every blow shakes this much integrity out of the gate; a blow on planks already broken through, this much more. */
    const val HIT_INTEGRITY = 0.8f
    const val OVER_HIT_INTEGRITY = 3f

    /** A blow picks the kind of part by these weights (a lock only when in place, a hinge only below its worst), then a part. */
    const val WEIGHT_PANEL = 0.6f
    const val WEIGHT_HINGE = 0.2f
    const val WEIGHT_LOCK = 0.2f

    /** A panel's weight by row, bottom (1) to top (4): the middle rows take the ram's blows most. */
    val PANEL_ROW_WEIGHT = listOf(1.2f, 2f, 2f, 1f)

    /** From AXE_FROM_S, axes chop at a random panel every AXE_EVERY_MIN_S to AXE_EVERY_MAX_S. */
    const val AXE_FROM_S = 25f
    const val AXE_EVERY_MIN_S = 4f
    const val AXE_EVERY_MAX_S = 6f

    /** Integrity lost per second by each damaged part, by level (index 0 is sound). */
    val DRAIN_PANEL = listOf(0f, 0.3f, 0.75f, 1.6f)
    val DRAIN_HINGE = listOf(0f, 0.45f, 1f)
    val DRAIN_LOCK = listOf(0f, 0.8f)

    /** Hammering a level back takes this long, by kind. */
    const val REPAIR_PANEL_S = 0.6f
    const val REPAIR_HINGE_S = 0.5f
    const val REPAIR_LOCK_S = 0.7f

    /** Hammering left off keeps its progress KEEP_PROGRESS_S, then loses PROGRESS_DECAY_PER_S of a level a second. */
    const val KEEP_PROGRESS_S = 2f
    const val PROGRESS_DECAY_PER_S = 0.5f

    /** The hammer strikes once every STRIKE_EVERY_S while held on damage; its swing's phase at rest. */
    const val STRIKE_EVERY_S = 0.23f
    const val STRIKE_REST_PHASE = 0.55f

    /** The integrity bar's bands: warning at or below WARN_AT, bad at or below BAD_AT. */
    const val WARN_AT = 60f
    const val BAD_AT = 30f

    /** The countdown ticks each second of its last TICK_FROM_S, and turns to the warning colour in its last FINAL_S. */
    const val TICK_FROM_S = 5
    const val FINAL_S = 10

    /** The held gate's rating: at least RATING_UNBREAKABLE % left is "Unbreakable", at least RATING_WELL "Well held". */
    const val RATING_UNBREAKABLE = 70
    const val RATING_WELL = 40

    /** Once over, the game holds the end this long (the breach, or the held gate) before its result goes to the run. */
    const val END_HOLD_S = 2.5f

    /** A frame longer than this counts as this long (the prototype's clamp). */
    const val MAX_FRAME_S = 0.05f

    /** The ram's random numbers come from the run's seed and this, so the same run plays the same siege. */
    const val SEED_SALT = 0x3C6EF372L

    // ---- the motions (BreachPoses), seconds and degrees ----
    const val PIN_MOVE_S = 0.18f
    const val BOLT_MOVE_S = 0.26f
    const val DRAWBAR_MOVE_S = 0.38f
    const val FLOOR_MOVE_S = 0.38f

    /** The leaves spring after a blow: A·e^(−DECAY·t)·cos(FREQ·t)·DEG, never more than BACK_DEG away from the player. */
    const val JOLT_DECAY = 6f
    const val JOLT_FREQ = 21f
    const val JOLT_DEG = 1.4f
    const val JOLT_BACK_DEG = 0.6f
    const val JOLT_BLOW = 1f
    const val JOLT_BREACH = 2.4f

    /** The axe through broken planks thrusts once every AXE_CYCLE_S. */
    const val AXE_CYCLE_S = 1.5f
    const val AXE_YAW_DEG = 38f

    /** The hammer's swing: up in HAMMER_LIFT_SHARE of a strike, down in the rest, striking past HAMMER_CONTACT. */
    const val HAMMER_SWING_DEG = 38f
    const val HAMMER_LIFT_SHARE = 0.6f
    const val HAMMER_CONTACT = 0.92f

    /** A board drops onto mended planks, then its four nails go in; a broken board falls away and fades. */
    const val BOARD_DROP_S = 0.16f
    const val BOARD_DROP_M = 0.13f
    const val NAIL_FIRST_S = 0.07f
    const val NAIL_EVERY_S = 0.08f
    const val NAILS = 4
    const val BOARD_TILT_DEG = 8f
    const val BOARD_SHIFT = 0.15f
    const val BOARD_BREAK_S = 0.62f

    /** The breach: the worst panel's hole grows this much. */
    const val BREACH_HOLE_SCALE = 2.07f

    /** The beacons pulse at BEACON_PULSE + BEACON_PULSE_PER_SEVERITY × severity rad/s: 0.4 to 1.2 Hz, under SP-09's 3 Hz. */
    const val BEACON_PULSE = 2.5f
    const val BEACON_PULSE_PER_SEVERITY = 1.6f
    const val BEACON_PANEL_M = 0.24f
    const val BEACON_PART_M = 0.17f

    // ---- the staging (yard frame, as Gatehouse Lockdown's: the gate at the origin, the player at +z) ----

    /**
     * The HUD stands where Gatehouse Lockdown's does (GateConfigCore.HUD_*, 2026-11-27: it hung above the player's line to
     * the gate, 1.2 m from them): beside the gate's right jamb, a little in front of it, turned toward the player and drawn
     * at twice the scale, since it hangs about 2.8 m away. Seen from eyes HUD_CLEAR_EYES_M high, it hides none of the gate's
     * parts and the jamb hides none of it (BreachFilesTest). HUD_HALF_WIDTH_M and HUD_HALF_HEIGHT_M are half the panel's
     * size at scale 1 (BreachConfig.HUD_* at about 1 mm a dp).
     */
    const val HUD_X_M = GateConfigCore.HUD_X_M
    const val HUD_Y_M = GateConfigCore.HUD_Y_M
    const val HUD_Z_M = GateConfigCore.HUD_Z_M
    const val HUD_SCALE = GateConfigCore.HUD_SCALE
    const val HUD_HALF_WIDTH_M = 0.28f
    const val HUD_HALF_HEIGHT_M = 0.15f
    val HUD_CLEAR_EYES_M = GateConfigCore.HUD_CLEAR_EYES_M

    /** The hammer's handle, from its grip toward its head: up, to the left and toward the gate (the prototype's). */
    const val HAMMER_HANDLE_X = -0.42f
    const val HAMMER_HANDLE_Y = 0.72f
    const val HAMMER_HANDLE_Z = -0.55f

    /** The hammer's face stands this far in front of the part it strikes. */
    const val HAMMER_OUT_M = 0.012f

    /** The gesture targets: each part's box from breach.json, grown and never thinner than a minimum. */
    const val TARGET_GROW = 1.2f
    const val TARGET_MIN_M = 0.16f

    /** The unseen ram sounds from behind the gate, at this height and depth. */
    const val RAM_HEIGHT_M = 1.2f
    const val RAM_BEHIND_M = 1.5f

    // ---- DBG breach_tune: the range each knob of BreachTunings takes; a value outside it is refused ----
    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to MIN_TIME_S..600f,
            "first_hit" to 0f..30f,
            "pace" to 0.25f..4f,
            "hit" to 0f..20f,
            "over_hit" to 0f..40f,
            "axe_from" to 0f..600f,
            "repair" to 0.1f..5f,
            "drain" to 0f..5f,
            "ahead" to 2.1f..8f,
            "hud_x" to -4f..4f,
            "hud_y" to 0.2f..5f,
            "hud_z" to -1f..5f,
            "hud_scale" to 0.25f..4f,
            "target_grow" to 1f..4f,
            "target_min" to 0.02f..0.8f,
            "snap" to 0f..1f,
        )
}
