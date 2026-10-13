package com.uaybalam.adventio.config

import com.uaybalam.adventio.core.config.TheaterConfigCore

/** Tunables of the theater window (D-18, SP-03, SP-05). */
object TheaterConfig {
    /** One factor for the whole window; the manifest's defaultsize must match (2640x1460 × SCALE). */
    const val SCALE = 1.0f
    const val VIDEO_Z_M = TheaterConfigCore.VIDEO_Z_M
    const val PROP_FADE_MS = 400L

    /** From the Phase 1 probe answers (R-05, R-06); both default to true until the device check. */
    const val FRONT_ALLOWED = true
    const val LIT_PROPS = true

    /** Placeholder GLBs are 1.0 m tall with the pivot at the bottom center (§6.6). */
    const val PROP_NOMINAL_HEIGHT_M = 1.0f
    const val PROBE_MARKER_HEIGHT_M = 0.05f

    fun windowWidthDp(): Float = TheaterConfigCore.WINDOW_WIDTH_DP * SCALE

    fun windowHeightDp(): Float = TheaterConfigCore.WINDOW_HEIGHT_DP * SCALE
}
