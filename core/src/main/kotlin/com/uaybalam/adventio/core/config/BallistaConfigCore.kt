package com.uaybalam.adventio.core.config

/**
 * The ballista mini-game (the human's decisions, 2026-11-23: the finale of Rukul's Wrath). Positions are in the range
 * frame BallistaStaging builds: origin on the floor under the ballista's pivot, x to the player's right, y up, z back
 * toward the player (downrange is −z, toward where the theater window stood). Rukul's yaw 0 faces +z, as a creature's
 * yaw does in the room. Every figure here is a first guess, to be tuned on the headset (phase 4).
 */
object BallistaConfigCore {
    // ---- where it stands ----

    /**
     * The ballista's hinge stands this far ahead of the player's head, on the floor, toward where the window stood: its
     * handles, 1.14 m behind the hinge, are then about 0.6 m in front of them.
     */
    const val AHEAD_M = 1.75f

    /** Closer than this to the window (on the floor), the range points along the window's own facing instead. */
    const val MIN_WINDOW_DISTANCE_M = 0.3f

    /** Without a head pose, the player's eyes are taken at the Stage's origin, at the window's height (RoomConfigCore). */
    const val FALLBACK_EYE_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    // ---- the ballista's rig: assets/minigame/ballista.json's (tools/blender/build_ballista.py); BallistaFilesTest checks they agree ----

    /**
     * The carriage's hinge (the front posts' top) above the floor; the bolt leaves the groove MUZZLE_FORWARD_M ahead of it
     * along the groove and MUZZLE_UP_M above that line.
     */
    const val PIVOT_HEIGHT_M = 0.6336f
    const val MUZZLE_FORWARD_M = 0.5004f
    const val MUZZLE_UP_M = 0.2988f

    /** The handles (the windlass levers) stand this far behind the hinge: the tiller's arm. */
    const val HANDLE_BACK_M = 1.1405f

    // ---- aiming by the handles ----

    /**
     * The carriage swings this far each way, and tips the groove this far down and up. Below 0 degrees the rear support
     * would stretch past half again its height.
     */
    const val YAW_LIMIT_DEG = 34f
    const val PITCH_MIN_DEG = 0f
    const val PITCH_MAX_DEG = 20f

    /** The groove's tilt as the model was built (ballista.json's restPitchDeg): where the game starts, straight downrange. */
    const val PITCH_REST_DEG = 8.454f

    /**
     * A handle moved d meters turns the carriage by d / HANDLE_BACK_M radians times TILLER_GAIN. Like a real tiller, the
     * muzzle swings the other way from the hand (TILLER_INVERTED): push the handles right and it turns left.
     */
    const val TILLER_GAIN = 1f
    const val TILLER_INVERTED = true

    // ---- winding ----

    /** Two turns of the windlass cock it, a ratchet click every 30 degrees (24 clicks). */
    const val TURNS_TO_COCK = 2f
    const val CLICKS_PER_TURN = 12

    /** Holding a crank grip turns the windlass this fast. */
    const val WIND_TURNS_PER_S = 1.1f

    // ---- the bolt's flight: the web mockup's (spots 35 units out, 74 units/s, 5.4 units/s²), scaled to the room ----

    /** Rukul's spots stand this far from the hinge (8.25 m from the player). */
    const val SPOT_DISTANCE_M = 6.5f
    const val MOCKUP_SPOT_DISTANCE = 35f
    const val MOCKUP_BOLT_SPEED = 74f
    const val MOCKUP_GRAVITY = 5.4f
    const val FLIGHT_SCALE = SPOT_DISTANCE_M / MOCKUP_SPOT_DISTANCE
    const val BOLT_SPEED_MPS = MOCKUP_BOLT_SPEED * FLIGHT_SCALE
    const val GRAVITY_MPS2 = MOCKUP_GRAVITY * FLIGHT_SCALE

    /** A bolt flies this long at most (or to the floor), and counts as this thick for its hits. */
    const val BOLT_LIFE_S = 2.5f
    const val BOLT_RADIUS_M = 0.03f

    /** A chest hit glances off: the bolt bounces with this share of its speed and hits nothing more. */
    const val RICOCHET_SPEED = 0.35f

    /** The aim guide: the predicted flight's first AIM_GUIDE_S seconds, as AIM_GUIDE_DOTS dots. */
    const val AIM_GUIDE_S = 0.3f
    const val AIM_GUIDE_DOTS = 6

    /** The game steps in slices of at most this, and a frame longer than MAX_FRAME_S counts as that long. */
    const val SUBSTEP_S = 1f / 120f
    const val MAX_FRAME_S = 0.1f

    // ---- Rukul ----

    /** His three spots: left, middle and right, SPOT_AZIMUTH_DEG apart, his pivot SPOT_HEIGHT_M up (the middle one higher). */
    const val SPOT_AZIMUTH_DEG = 24f
    const val SPOT_HEIGHT_M = 2.0f
    const val MIDDLE_LIFT_M = 0.2f

    /** He hangs at a spot for a while, then glides to a neighbouring one, rising GLIDE_ARC_M on the way. */
    const val HOVER_MIN_S = 3f
    const val HOVER_MAX_S = 6f
    const val GLIDE_S = 2.2f
    const val GLIDE_ARC_M = 0.35f

    /** Hovering, he bobs this much, once a BOB_PERIOD_S. */
    const val BOB_M = 0.08f
    const val BOB_PERIOD_S = 2.5f

    /** He breathes a fireball every ATTACK_MIN_S to ATTACK_MAX_S; a chest hit brings the next one to at most CHEST_HIT_ATTACK_S away. */
    const val ATTACK_MIN_S = 10f
    const val ATTACK_MAX_S = 13f
    const val CHEST_HIT_ATTACK_S = 3f

    /** A head hit while he draws breath, before the fireball leaves, chokes it off (a reward for a quick shot). */
    const val HEAD_HIT_INTERRUPTS = true

    /** Three head hits fell him; his third fireball ends the game. */
    const val HEAD_HITS_TO_WIN = 3
    const val BURNS_TO_LOSE = 3

    /**
     * His hit spheres, in his own frame (x right, y up, z forward, the way he faces) from his pivot: the head around his
     * mouth (CreatureBreath.mouthAtFireM is 0.94 m ahead), the chest below and behind it (his hips hang about 45 cm below
     * the pivot). Phase 3 bakes them per clip from his rig (rukul.hits.json); these stand in until then.
     */
    const val HEAD_X_M = 0f
    const val HEAD_Y_M = 0.05f
    const val HEAD_Z_M = 0.85f
    const val HEAD_RADIUS_M = 0.28f
    const val CHEST_X_M = 0f
    const val CHEST_Y_M = -0.3f
    const val CHEST_Z_M = 0.25f
    const val CHEST_RADIUS_M = 0.42f

    // ---- his fireball ----

    /** It leaves his mouth at the breath clip's full fire and flies this long, bursting BURST_SHORT_M short of the eyes. */
    const val FIREBALL_FLIGHT_S = 1.4f
    const val BURST_SHORT_M = 0.6f

    /** The breath clip's timing when the app has none (rukul.json's breath: fireFullS 1.22 of 3.4167 s). */
    const val BREATH_FIRE_S = 1.22f
    const val BREATH_CLIP_S = 3.4167f

    /** Where his mouth is at full fire, in his own frame (rukul.json's breath.mouthAtFireM). */
    const val MOUTH_X_M = 0f
    const val MOUTH_Y_M = 0.015f
    const val MOUTH_Z_M = 0.937f

    // ---- the game's own random numbers ----

    /** Mixed with the run's seed and the scene, so a game replays alike for the same run (a Resume) and differs between scenes. */
    const val SEED_SALT = 0x5DEECE66DL
}
