package com.uaybalam.adventio.config

/**
 * Story scores (the human's request, 2026-10-28): a story's `music` names `assets/music/<name>.mp3`, looped under the
 * whole run through Android's MediaPlayer, non-positional (PICO's 6.1 docs, "Choose the right audio API": application-
 * wide background music uses the native players in simple cases). It sits under the narration and dips while a voice
 * speaks. Clip audio stays muted (VideoConfig.CLIP_AUDIO).
 */
object MusicConfig {
    const val MUSIC_DIR = "music"
    const val EXTENSION = ".mp3"

    /** The score's own volume, times the headset's media volume; the narration plays at NarrationConfig.VOLUME. */
    const val VOLUME = 0.5f

    /** The score's volume while the narration speaks. */
    const val DUCKED_VOLUME = 0.18f

    /** Fades: in when a score starts, back up when it resumes or a run of the same story keeps it. */
    const val FADE_IN_MS = 1500L
    const val RESUME_FADE_MS = 400L

    /** Fades: out when the story ends, and before the run's pause pauses it. */
    const val FADE_OUT_MS = 1200L
    const val PAUSE_FADE_MS = 250L

    /** The dip under a voice, and the way back up. */
    const val DUCK_FADE_MS = 400L

    /**
     * A track giving way to another (a story's opening music to its score at the prelude, 2026-11-26; the human's pick
     * of a crossfade): the new one fades in as the old one fades out, both over this long, once the new one is ready.
     */
    const val CROSSFADE_MS = 3000L

    /** A fade sets the volume this often. */
    const val FADE_STEP_MS = 40L
}
