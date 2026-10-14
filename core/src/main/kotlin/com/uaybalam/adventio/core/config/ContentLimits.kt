package com.uaybalam.adventio.core.config

/** FR-21 length limits, in characters (code points), any language. */
object ContentLimits {
    const val STORY_TITLE = 40
    const val LOGLINE = 110
    const val INTRO = 320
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
    const val EQUIPMENT_VISUAL = 90
    const val VISUAL = 110
    const val PRESENTATION = 170
    const val ABILITY_NAME = 24
    const val RESCUE_LINE = 140
    const val FAIL_LINE = 100
    const val VIDEO_CUE = 80

    const val SCENES_PER_STORY = 3
    const val OPTIONS_PER_SCENE = 3
    const val MAX_PROPS = 6
}
