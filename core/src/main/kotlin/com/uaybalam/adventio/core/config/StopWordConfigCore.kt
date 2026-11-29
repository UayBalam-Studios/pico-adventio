package com.uaybalam.adventio.core.config

/**
 * The Last Word, Arcology Nine's game at the end of scene 3 (the human's request, 2026-11-28): find the one word of Nine's
 * tongue that shuts it down, on its console, before you're fluent; then break the glass and pull the lever. Code name
 * "stopword". The figures are the prototype's (claude.ai/artifact/8NktfkvGVPypn38xNfgRre); StopWordSimTest checks the
 * balance. Positions are in the console frame: origin on the floor at the console's middle, x to the player's right, y up,
 * z back toward the player, as the gate's yard frame. Where things stand is a first guess, tuned on the headset (phase 4).
 */
object StopWordConfigCore {
    // ---- the words ----

    /** Nine's glyphs (nine_glyphs.json); a board draws its words from some of them. */
    const val GLYPHS = 12

    /** A word holds a glyph at most this often. */
    const val MAX_REPEAT = 2

    /** A false word's other glyphs: this share copies another false word's glyph at that place, so the words look alike. */
    const val COPY_SHARE = 0.55

    /** Two words on a board differ in at least this many places. */
    const val MIN_DIFFERENCE = 2

    /** A false word is drawn at most this often under every rule, then only told apart from the others. */
    const val DECOY_TRIES = 400

    /**
     * The levels, by the story's difficulty: how many words, their length, the glyphs they use, the tries, and how many
     * glyphs each false word shares in place with the stop word (the more alike, the less a wrong word tells).
     */
    const val EASY_LENGTH = 4
    const val EASY_ALPHABET = 8
    const val EASY_TRIES = 4
    val EASY_NEAR = listOf(0, 1, 1, 1, 1, 2, 2, 2)

    const val NORMAL_LENGTH = 5
    const val NORMAL_ALPHABET = 10
    const val NORMAL_TRIES = 4
    val NORMAL_NEAR = listOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2)

    const val HARD_LENGTH = 6
    const val HARD_ALPHABET = 12
    const val HARD_TRIES = 3
    val HARD_NEAR = listOf(0, 1, 1, 1, 2, 2, 2, 2, 2, 3, 3)

    /** Only Hard has a clock (the cables carry the pressure): Nine's patience. */
    const val NO_CLOCK_S = 0f
    const val HARD_TIME_S = 120f

    /** The scanner finds this many false words scratched out, this often; a truth strikes out this many. */
    const val SCANS = 1
    const val SCAN_STRIKES = 2
    const val TRUTH_STRIKES = 1

    /** Striking out leaves at least this many words to speak. */
    const val MIN_OPEN = 2

    /**
     * Two pinches speak a word, so a slip of the hand costs no try: the first chooses it, the second speaks it, no sooner
     * than this after (one pinch can arrive as a press and a tap).
     */
    const val CONFIRM_MIN_S = 0.35f

    /** The clock ticks each second of its last TICK_FROM_S, and turns to the warning colour in its last HURRY_S. */
    const val TICK_FROM_S = 5
    const val HURRY_S = 20f

    // ---- the lever: held, it comes down at a steady speed; let go, it springs back ----
    const val LEVER_REST_DEG = 8f
    const val LEVER_THROW_DEG = 92f
    const val LEVER_DEG_PER_S = 190f
    const val LEVER_BACK_DEG_PER_S = 260f

    // ---- the end ----

    /** Once the stop word is spoken, the cables sink and Nine's eye shuts; then the window comes back on the cut (2026-11-29). */
    const val STOP_HOLD_S = 2.6f

    /** The console fades out in the hold's last moments, before the window comes back: both at once overran a frame's graphics time (F168). */
    const val FADE_BEFORE_END_S = 0.75f

    /** After the slam the screen breaks up and the tower goes dark; then the window comes back on the clip's own slam. */
    const val WIN_HOLD_S = 2.2f

    /** After the last wrong word the cables lunge; then the window comes back on the loss's clip. */
    const val LOSE_HOLD_S = 2.6f

    /** A frame longer than this counts as this long. */
    const val MAX_FRAME_S = 0.1f

    /** The words come from the run's seed and this, so the same run lays the same board. */
    const val SEED_SALT = 0x510E527FL

    // ---- the motions (StopWordPoses), seconds and degrees ----

    /** Nine's eye: how open it is with no wrong word and at full fluency, when stopped, and how long it takes to change. */
    const val EYE_REST = 0.30f
    const val EYE_FULL = 1f
    const val EYE_STOPPED = 0.12f
    const val EYE_MOVE_S = 1.1f

    /** A cable rises after its wrong word, sinks once Nine is stopped, and lunges after the last wrong word. */
    const val CABLES = 4
    const val CABLE_RISE_S = 2.2f
    const val CABLE_SINK_S = 1.2f
    const val LUNGE_AFTER_S = 0.9f
    const val LUNGE_S = 0.55f

    /** A lunging cable stops this short of the eyes (comfort), and the cables sway this much at rest rates (rad/s). */
    const val LUNGE_STOP_M = 0.8f
    const val SWAY_M = 0.05f
    const val BOB_M = 0.03f
    const val SWAY_RATE = 0.9f
    const val BOB_RATE = 1.3f
    const val SWAY_PHASE = 1.7f

    /** A cable is strung of at most this many pieces (a lunge at a tall player takes the most); its curve is measured in this many steps. */
    const val CABLE_LINKS = 16
    const val CABLE_STEPS = 64

    /** Every LIT_LINK_EVERY-th piece from the head carries a band of light. A piece is two links, so a cable takes half the draw calls (F168). */
    const val LIT_LINK_EVERY = 2

    /** Halfway up, a rising cable's head swings this far over its own neck, up and toward the player. */
    const val CABLE_UNCOIL_M = 0.10f

    /** The head sits this far back from the curve's end. */
    const val CABLE_HEAD_BACK_M = 0.03f

    /** The beacon's pulse (Hz), under PRD SP-09's 3 Hz. */
    const val BEACON_HZ = 0.9f

    /** The console's lights after the slam: (seconds, level) steps. Two dips, at least a third of a second apart (SP-09). */
    val SLAM_POWER = listOf(0f to 0.35f, 0.12f to 0.95f, 0.47f to 0.4f, 0.59f to 0.9f)

    /** The screen breaks up in bars that change this often (under 3 Hz). */
    const val BREAKUP_STEP_S = 0.36f

    /** The shards: their speed out from the strike, up and toward the player, their spin, gravity, and how long they show. */
    const val SHARD_OUT = 2.0f
    const val SHARD_UP_M_S = 0.5f
    const val SHARD_BACK_M_S = 0.35f
    const val SHARD_FORWARD_M_S = 0.45f
    const val SHARD_SPIN_DEG_S = 420f
    const val SHARD_GRAVITY = 6.5f
    const val SHARD_FLOOR_M = 0.012f
    const val SHARD_SHOW_S = 3.5f
    const val SHARD_FADE_S = 0.8f

    // ---- the staging ----

    /** The console's middle stands this far ahead of the player's head, toward where the window stood; its desk, 0.14 m nearer. */
    const val AHEAD_M = 1.0f
    const val DESK_FRONT_M = 0.135f

    /** The lever's pedestal, to the console's right, turned toward the player. */
    const val LEVER_X_M = 1.44f
    const val LEVER_Z_M = -0.22f
    const val LEVER_YAW_DEG = -24f

    /** The scanner (the HUD) hangs over the screen, turned toward the player and down to them; half its size at scale 1. */
    const val HUD_X_M = 0f
    const val HUD_Y_M = 1.84f
    const val HUD_Z_M = -0.62f
    const val HUD_SCALE = 1.4f
    const val HUD_HALF_WIDTH_M = 0.30f
    const val HUD_HALF_HEIGHT_M = 0.15f

    /** The eyes the staging is checked from: seated, standing, tall. */
    val EYES_M = listOf(1.1f, 1.5f, 1.9f)

    /** Nine's words are drawn on a panel on the screen's face, this far in front of it, at this scale (about 1 mm a dp at 1). */
    const val WORDS_PANEL_OUT_M = 0.006f
    const val WORDS_PANEL_SCALE = 1f

    // ---- the gesture targets ----

    /** A word's target is its cell grown by this; the glass and the lever take boxes at least this thick. */
    const val TARGET_GROW = 1.1f
    const val TARGET_MIN_M = 0.16f

    // ---- the models' measures: stopword.json's (tools/blender/build_nine_console.py); StopWordFilesTest checks they agree ----
    const val SCREEN_Y_M = 1.1622f
    const val SCREEN_Z_M = -0.5703f
    const val SCREEN_W_M = 1.18f
    const val SCREEN_H_M = 0.52f
    const val SCREEN_LEAN_DEG = 28f

    /** The words' area on the screen's face, from its middle: half its width, and its bottom and top. */
    const val WORDS_HALF_W_M = 0.54f
    const val WORDS_BOTTOM_M = -0.20f
    const val WORDS_TOP_M = 0.11f

    const val AXLE_X_M = 0.035f
    const val AXLE_Y_M = 0.742f
    const val AXLE_Z_M = 0f
    const val HANDLE_UP_M = 0.222f
    const val STRIKE_X_M = 0.045f
    const val STRIKE_Y_M = 0.9f
    const val STRIKE_Z_M = 0.225f
    const val LINK_PITCH_M = 0.124f
    const val HEAD_LENGTH_M = 0.156f

    /**
     * How far the console's body reaches to its sides (its hoses lie on the floor out to
     * 1.21 m), and the pedestal's footprint: its body's half width, and its hoses', which hang behind PEDESTAL_HOSES_Z_M.
     * Measured on the models.
     */
    const val CONSOLE_HALF_W_M = 1.03f
    const val PEDESTAL_HALF_W_M = 0.287f
    const val PEDESTAL_HOSES_HALF_W_M = 0.362f
    const val PEDESTAL_HOSES_Z_M = -0.05f
    const val PEDESTAL_BACK_M = 0.332f
    const val PEDESTAL_FRONT_M = 0.286f

    // ---- DBG stopword_tune: the range each knob of StopWordTunings takes; a value outside it is refused ----
    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to 0f..600f,
            "tries" to 1f..8f,
            "scans" to 0f..5f,
            "scan_strikes" to 1f..8f,
            "confirm" to 0f..2f,
            "lever_speed" to 20f..720f,
            "ahead" to 0.7f..4f,
            "lever_x" to -3f..3f,
            "lever_z" to -3f..2f,
            "lever_yaw" to -90f..90f,
            "hud_x" to -3f..3f,
            "hud_y" to 0.2f..3f,
            "hud_z" to -3f..2f,
            "hud_scale" to 0.25f..4f,
            "words_scale" to 0.25f..4f,
            "target_grow" to 1f..2f,
            "target_min" to 0.02f..0.6f,
        )
}
