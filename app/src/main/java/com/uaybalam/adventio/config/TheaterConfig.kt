package com.uaybalam.adventio.config

import com.uaybalam.adventio.core.config.TheaterConfigCore

/** Tunables of the theater window (D-18, SP-03, SP-05, TECH-08). */
object TheaterConfig {
    /** One factor for the whole window; the manifest's defaultsize must match (2640x1712 × SCALE). */
    const val SCALE = 1.0f
    const val VIDEO_Z_M = TheaterConfigCore.VIDEO_Z_M

    /**
     * Where the panel goes when content behind the window plane is hidden: 1 mm in front of the plane, so it
     * never fights the window's own surface. The screen overlays float above it (UiConfig.OVERLAY_Z_DP).
     */
    const val VIDEO_PLANE_Z_M = 0.001f

    /** SortAsUIElementComponent bias for the video panel: negative draws it before (under) the 2D UI. */
    const val VIDEO_SORT_BIAS_M = -0.05f
    const val PROP_FADE_MS = 400L

    /**
     * How many model templates a prop renderer keeps between sets. A set's own models are never evicted while it's
     * placed, even when it uses more (a story has up to MAX_STORY_PROPS props, 2026-10-28).
     */
    const val PROP_CACHE_MAX = 8

    /**
     * Swinging props (2026-10-22): a swing eases in over [SWING_START_S] and back to rest over [SWING_SETTLE_S]; each
     * further swinging prop of a set starts [SWING_PHASE_STEP] of a sweep later, so two bells don't swing in step.
     */
    const val SWING_START_S = 1.0f
    const val SWING_SETTLE_S = 1.5f
    const val SWING_PHASE_STEP = 0.3f

    /**
     * From the Phase 1 probe answers (R-05, R-06). The headset checks haven't run yet, so both keep the PRD's
     * default (true); see docs/PROGRESS.md.
     */
    const val FRONT_ALLOWED = true
    const val LIT_PROPS = true

    /**
     * Whether 3D content behind the window plane shows. On the emulator it doesn't (Phase 2: with the
     * SpatialView on the window plane, the two outer props at z −0.12 vanished), so the outer slots use
     * PropPlanner's in-front fallback until the headset's "behind" answer says otherwise.
     */
    const val BEHIND_ALLOWED = false

    /** SP-04's VIDEO_Z_M, or the window plane when [BEHIND_ALLOWED] is false. */
    fun videoZ(): Float = if (BEHIND_ALLOWED) VIDEO_Z_M else VIDEO_PLANE_Z_M

    fun windowWidthDp(): Float = TheaterConfigCore.WINDOW_WIDTH_DP * SCALE

    fun windowHeightDp(): Float = TheaterConfigCore.WINDOW_HEIGHT_DP * SCALE
}
