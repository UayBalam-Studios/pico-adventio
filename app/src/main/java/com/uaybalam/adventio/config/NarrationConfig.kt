package com.uaybalam.adventio.config

/**
 * Voice narration (the human's decisions, 2026-10-27): a story's tracks are `assets/voice/<storyId>/<clip name>.mp3`,
 * played once each through Android's MediaPlayer, non-positional (PICO's 6.1 docs leave audio that needs no spatial
 * processing to the native players). Clip audio stays muted (VideoConfig.CLIP_AUDIO).
 */
object NarrationConfig {
    const val VOICE_DIR = "voice"
    const val EXTENSION = ".mp3"

    /** The player's own volume, times the headset's media volume. */
    const val VOLUME = 1f
}
