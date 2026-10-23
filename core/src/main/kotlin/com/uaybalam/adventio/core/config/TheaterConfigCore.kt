package com.uaybalam.adventio.core.config

/**
 * Theater window geometry in dp at SCALE 1.0 (D-18, SP-03). The dp layout's origin is the window's
 * top-left; SpatialView coordinates are centered on the window, +y up (D-22).
 */
object TheaterConfigCore {
    const val WINDOW_WIDTH_DP = 2640f
    const val WINDOW_HEIGHT_DP = 1712f
    const val WING_WIDTH_DP = 520f
    const val SCREEN_WIDTH_DP = 1600f
    const val SCREEN_HEIGHT_DP = 900f
    const val CONSOLE_GAP_DP = 32f
    const val CONSOLE_HEIGHT_DP = 780f
    /** The mockups' 30 px screen corner at × 1.43 (1120 → 1600 dp); UiConfig.SCREEN_CORNER_DP matches it. */
    const val VIDEO_CORNER_DP = 43f

    /** The genre themes' screen corners (Theater.dc.html screenRadius 22, 6 and 4 px at × 1.43); UiTheme picks one. */
    const val FANTASY_SCREEN_CORNER_DP = 31f
    const val SCIFI_SCREEN_CORNER_DP = 9f
    const val ACTION_SCREEN_CORNER_DP = 6f
    const val VIDEO_Z_M = -0.02f

    /** A Planar window's depth, fixed by PICO OS (6.1 design docs, "Planar Window"): the box 3D content must stay in. */
    const val WINDOW_DEPTH_DP = 640f

    /** Screen center relative to the window center (856 − 450), +y up. */
    const val SCREEN_CENTER_Y_DP = 406f

    /** Screen bottom edge relative to the window center (856 − 900): the props' ground line. */
    const val GROUND_LINE_Y_DP = -44f
}

/** Prop slots around the screen (SP-05): dx from the screen's center line in dp, z in meters. */
enum class TheaterSlot(val dxDp: Float, val zM: Float) {
    LEFT_FLANK(-930f, 0.06f),
    RIGHT_FLANK(930f, 0.06f),
    LEFT_OUTER(-1120f, -0.12f),
    RIGHT_OUTER(1120f, -0.12f),
    LEFT_FRONT(-760f, 0.16f),
    RIGHT_FRONT(760f, 0.16f),
}
