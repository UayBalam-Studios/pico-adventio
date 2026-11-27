package com.uaybalam.adventio.core.config

/** Clip playback timings (FR-15, FR-17). */
object PlaybackConfig {
    const val PREPARE_TIMEOUT_MS = 3_000L
    const val THUMB_FADE_MS = 150L
    const val LOSS_FADE_MS = 2_000L

    /** A held clip's last frame turns fully gray over this long (the human's pick, 2026-11-27). */
    const val GRAY_FADE_MS = 5_000L
}
