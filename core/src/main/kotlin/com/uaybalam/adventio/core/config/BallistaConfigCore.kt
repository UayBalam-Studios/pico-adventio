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

    // ---- the gesture targets and the bolt rack (BallistaFilesTest checks them against the real models) ----

    /** The crank grips' targets: a box this big round each lever's knob. */
    const val GRIP_TARGET_M = 0.24f

    /**
     * The trigger lever (assets/minigame/trigger.glb, tools/blender/build_trigger.py) stands on ballista.json's trigger
     * point, the stock's top right edge beside the claw: its pivot there, its arm raked back toward the player, its
     * handle out to the right. Its target is the box round it, TRIGGER_WIDTH/HEIGHT/DEPTH_M about TRIGGER_TARGET_X/Y/Z_M
     * from the pivot, grown TRIGGER_TARGET_GROW times (BallistaFilesTest keeps the model inside the box).
     */
    const val TRIGGER_WIDTH_M = 0.12f
    const val TRIGGER_HEIGHT_M = 0.23f
    const val TRIGGER_DEPTH_M = 0.09f
    const val TRIGGER_TARGET_X_M = 0.045f
    const val TRIGGER_TARGET_Y_M = 0.088f
    const val TRIGGER_TARGET_Z_M = 0.022f
    const val TRIGGER_TARGET_GROW = 1.6f

    /**
     * Fired, the lever swings its handle back toward the player TRIGGER_PULL_DEG in TRIGGER_PULL_S, then settles back
     * over TRIGGER_RETURN_S, on the game's clock (it freezes with the run's pause).
     */
    const val TRIGGER_PULL_DEG = 32f
    const val TRIGGER_PULL_S = 0.08f
    const val TRIGGER_RETURN_S = 0.4f

    /**
     * The bolt rack's middle on the floor, turned to face the player: about 73 degrees to their right, 1.9 m away. Beside
     * the handles (0.7, 0.9), the machine swung through it and a pinch meant for the rack could land on the trigger (the
     * human's report, 2026-11-23).
     */
    const val RACK_X_M = 1.85f
    const val RACK_Z_M = 1.2f

    /** The rack's size (assets/minigame/bolt_rack.glb, tools/blender/build_bolts.py: the iron bands stand out past its 0.56 m base); its target is this box. */
    const val RACK_WIDTH_M = 0.59f
    const val RACK_DEPTH_M = 0.3f
    const val RACK_HEIGHT_M = 1.54f

    /** Its bolts are the model's nodes rack_bolt_0..2, left to right; the one taken hides while a bolt is loaded. */
    const val RACK_BOLT_NODE = "rack_bolt_"
    const val RACK_BOLTS = 3

    /** However the ballista is aimed, its floor outline (ballista.json's footprint) passes the rack's at least this far off. */
    const val RACK_SWING_GAP_M = 0.35f

    /**
     * A gaze from the player's eyes to any part of the rack passes the grips' and the trigger's targets at least this far
     * off, at every aim, with the levers at rest (where they stand whenever a bolt is to be loaded).
     */
    const val RACK_VIEW_GAP_DEG = 2f

    /** The rack stands at most this far round to the player's right, so a turn of the head finds it. */
    const val RACK_MAX_TURN_DEG = 80f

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

    /** The aim guide: AIM_GUIDE_DOTS dots along the predicted flight, out to where it reaches Rukul's range, and the ring of his head's hit zone there. */
    const val AIM_GUIDE_DOTS = 16

    /**
     * The guide's dots flow toward the ring, this many slots a second (each moves on to the next one's place): every spot
     * on the path sees a dot pass twice a second, under PRD SP-09's 3 Hz.
     */
    const val AIM_GUIDE_FLOW_HZ = 2f

    /** The game steps in slices of at most this, and a frame longer than MAX_FRAME_S counts as that long. */
    const val SUBSTEP_S = 1f / 120f
    const val MAX_FRAME_S = 0.1f

    // ---- Rukul ----

    /**
     * His three spots: left, middle and right, SPOT_AZIMUTH_DEG apart, his pivot SPOT_HEIGHT_M up, the middle one
     * MIDDLE_LIFT_M higher. Hovering, his head rides 0.54 m above his pivot (F131): at 2.0 m it takes at most 17 degrees
     * of the carriage's 20 to hit, and a middle spot 0.2 m higher took 18.8. Lower, his breath (down to 1.9 m below his
     * pivot) would reach the floor.
     */
    const val SPOT_AZIMUTH_DEG = 24f
    const val SPOT_HEIGHT_M = 2.0f
    const val MIDDLE_LIFT_M = 0f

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

    /** Three head hits fell him; his fifth fireball ends the game (the player's five lives, the human's call, 2026-11-24: was three). */
    const val HEAD_HITS_TO_WIN = 3
    const val BURNS_TO_LOSE = 5

    /**
     * His hit spheres while he hovers, in his own frame (x, y up, z the way he faces) from his pivot: the means of the
     * hover track baked from his rig (creatures/rukul.hits.json, tools/blender/rukul_hits.py; BallistaFilesTest keeps
     * them within 5 cm of it). The game plays the baked track, clip by clip; these stand in only without the file.
     */
    const val HEAD_X_M = 0f
    const val HEAD_Y_M = 0.54f
    const val HEAD_Z_M = 0.64f
    const val HEAD_RADIUS_M = 0.28f
    const val CHEST_X_M = 0f
    const val CHEST_Y_M = 0.17f
    const val CHEST_Z_M = 0.17f
    const val CHEST_RADIUS_M = 0.32f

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
