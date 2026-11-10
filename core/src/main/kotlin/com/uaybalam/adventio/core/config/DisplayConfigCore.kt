package com.uaybalam.adventio.core.config

/**
 * A prop's display (2026-11-09: Arcology Nine's tower shows Nine's eye on its screens): how its picture zooms, and how
 * it powers on and shuts down. A zoom is a magnification of a screen's crop of the picture: at 1 the picture fills the
 * screen (the model's crop, made in tools/blender/build_a9_tower.py), above 1 it grows about the screen's middle.
 */
object DisplayConfigCore {
    /** The zoom's range and one sweep's length: the picture eases from ZOOM_MIN to ZOOM_MAX and back, over and over. */
    const val ZOOM_MIN = 1.0f
    const val ZOOM_MAX = 1.3f
    const val ZOOM_SWEEP_S = 8f

    /** A new run's power-on: a plain fade up. */
    const val POWER_ON_MS = 400L

    /** The shutdown under Reduce Motion: a plain fade down, no flicker (D-23). */
    const val FADE_OFF_MS = 800L

    /**
     * The shutdown when a won run reaches its epilogue (the human's choice: quick flickers, then off), as (ms, level):
     * the level runs from 1, the power it started at, to 0, dark. Two dips, then a fast fade. PRD SP-09 allows nothing
     * to flash faster than MAX_FLASH_HZ, so the dips stand 350 ms apart; a third would stretch the shutdown past a second.
     */
    val FLICKER_OFF: List<Pair<Long, Float>> =
        listOf(0L to 1f, 70L to 0.15f, 170L to 1f, 350L to 1f, 420L to 0.1f, 540L to 0.8f, 1000L to 0f)

    /** SP-09: no flashing faster than this. A flash is a dip whose level then rises again by FLASH_DELTA or more. */
    const val MAX_FLASH_HZ = 3f
    const val FLASH_DELTA = 0.1f
}
