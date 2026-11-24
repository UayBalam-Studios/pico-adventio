package com.uaybalam.adventio.config

/** The ballista mini-game in the app (2026-11-23); its rules are BallistaConfigCore's. */
object MinigameConfig {
    /** Offered at all (DBG `minigame_enabled` turns it off for a run's testing; not saved). */
    const val ENABLED = true

    /** After asking for the window back, the game waits this long for its ON_START before going on without it. */
    const val RESTORE_WAIT_MS = 2_500L

    /**
     * The head's position is read once when the game stands: up to HEAD_POLLS tries, HEAD_POLL_MS apart. The tracker's
     * first samples after it starts are an empty pose at the origin (2026-11-23, the emulator), so a head below
     * HEAD_MIN_Y_M isn't taken.
     */
    const val HEAD_POLLS = 30
    const val HEAD_POLL_MS = 50L
    const val HEAD_MIN_Y_M = 0.3f

    /** A creature's hit spheres per clip: `creatures/<model>` + this (tools/blender/rukul_hits.py). */
    const val HITS_SUFFIX = ".hits.json"

    /** `minigame_wind` logs once per turn of the windlass, not every click. */
    const val WIND_LOG_CLICKS = 12

    /**
     * A fireball's burst flares the HUD for this long: once, well under the 3 Hz that PRD SP-09 forbids (bursts come seconds
     * apart).
     */
    const val HUD_FLARE_MS = 600L
}
