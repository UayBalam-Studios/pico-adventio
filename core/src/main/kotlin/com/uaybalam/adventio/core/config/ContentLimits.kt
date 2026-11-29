package com.uaybalam.adventio.core.config

/** FR-21 length limits, in characters (code points), any language. */
object ContentLimits {
    const val STORY_TITLE = 40
    const val LOGLINE = 110
    // A story's introduction has no limit (the human's decision, 2026-11-09): FR-21's 320 became 640 on 2026-10-29,
    // and the console's narration scrolls whatever its length.
    const val ANCHOR = 140
    const val SETTING_VIDEO = 170
    const val SETTING_AUDIO = 140
    const val PRELUDE_VIDEO = 170

    /**
     * A story's gate (2026-11-25): its offer shares the console with the game's row, its outcome is an option's, and its
     * two clips' briefs (the offer's and the loss's) are any clip's.
     */
    const val GATE_OFFER = 300
    const val GATE_OFFER_VIDEO = 170
    const val GATE_OUTCOME = 260
    const val GATE_VIDEO = 170

    /**
     * A story's breach (Hold the Gate, 2026-11-27), the game between two scenes: its texts and briefs share the gate's
     * limits, for the same reasons.
     */
    const val BREACH_OFFER = 300
    const val BREACH_OFFER_VIDEO = 170
    const val BREACH_OUTCOME = 260
    const val BREACH_VIDEO = 170

    /**
     * A story's console game (The Last Word, 2026-11-29): its texts are beats of their own that tell the story, so they run
     * longer than a scene's (the console scrolls); its win's is an outcome.
     */
    const val CONSOLE_OFFER = 360
    const val CONSOLE_OFFER_VIDEO = 170
    const val CONSOLE_CUT = 400
    const val CONSOLE_CUT_VIDEO = 170
    const val CONSOLE_WIN = 300
    const val CONSOLE_WIN_VIDEO = 170

    const val SITUATION = 300
    const val SCENE_VIDEO = 170
    const val HINT = 130
    const val OPTION_TEXT = 48
    const val OUTCOME = 260
    const val OPTION_VIDEO = 170
    const val EPILOGUE_TEXT = 320
    const val EPILOGUE_VIDEO = 170

    const val COMPANION_NAME = 24
    const val COMPANION_TITLE = 32
    const val BACKSTORY = 300
    const val PERSONALITY_TAG = 16
    const val PERSONALITY_LINE = 80
    const val EQUIPMENT_NAME = 40
    const val PRESENTATION = 170
    const val ABILITY_NAME = 24
    const val RESCUE_LINE = 140

    const val SCENES_PER_STORY = 3

    /** A scene has 2 or 3 options (2026-10-20), with ids from `sN-a` up to the MAX_OPTIONS_PER_SCENE-th letter. */
    const val MIN_OPTIONS_PER_SCENE = 2
    const val MAX_OPTIONS_PER_SCENE = 3

    /**
     * A story stands up to MAX_STORY_PROPS props (2026-10-28): the slotted ones, one per window slot, and room-only ones.
     * Around the window only the slots exist, so the lobby has at most MAX_WINDOW_PROPS, one per slot.
     */
    const val MAX_STORY_PROPS = 16
    const val MAX_WINDOW_PROPS = 6

    /** A story plays at most this many of its scenes as a mini-game (2026-11-23). */
    const val MAX_MINIGAMES_PER_STORY = 1

    /** A swinging part (2026-10-22): up to this many degrees each way, and one swing there and back in this many seconds. */
    const val MAX_SWING_DEG = 45
    const val MIN_SWING_PERIOD_S = 1
    const val MAX_SWING_PERIOD_S = 10
}
