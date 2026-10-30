package com.uaybalam.adventio.core.config

/** FR-21 length limits, in characters (code points), any language. */
object ContentLimits {
    const val STORY_TITLE = 40
    const val LOGLINE = 110
    const val INTRO = 640 // FR-21 says 320; doubled for a fuller setup (2026-10-29). The console's narration scrolls.
    const val ANCHOR = 140
    const val SETTING_VIDEO = 170
    const val SETTING_AUDIO = 140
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
    const val FAIL_LINE = 100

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

    /** A swinging part (2026-10-22): up to this many degrees each way, and one swing there and back in this many seconds. */
    const val MAX_SWING_DEG = 45
    const val MIN_SWING_PERIOD_S = 1
    const val MAX_SWING_PERIOD_S = 10
}
