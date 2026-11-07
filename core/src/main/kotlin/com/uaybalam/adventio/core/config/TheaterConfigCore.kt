package com.uaybalam.adventio.core.config

/**
 * Theater window geometry in dp at SCALE 1.0 (D-18, SP-03). The dp layout's origin is the window's
 * top-left; SpatialView coordinates are centered on the window, +y up (D-22).
 */
object TheaterConfigCore {
    /**
     * The window is at the most PICO OS gives one on the emulator: a larger window is clamped to 5400×3600 px (2700×1800
     * dp at 2 px per dp; 2026-11-06), and the layout then no longer lines up with it.
     */
    const val WINDOW_WIDTH_DP = 2700f
    const val WINDOW_HEIGHT_DP = 1800f

    /**
     * The console keeps its own size whatever the screen's (the human's decision, 2026-11-07): 1600 dp wide, centered under
     * the screen, and up to 780 dp tall where the window has the room (TheaterLayout.consoleHeightDp).
     */
    const val CONSOLE_GAP_DP = 30f
    const val CONSOLE_WIDTH_DP = 1600f
    const val CONSOLE_HEIGHT_DP = 780f

    /**
     * Where the slots stand (SP-05), in dp from the screen's edge: the flanks just outside it, the fronts just inside it
     * (in front of the panel), and the fronts' fallback outside it. The outers stand [OUTER_FROM_WINDOW_EDGE_DP] inside the
     * window's edge, but never nearer the screen's edge than [OUTER_MIN_FROM_EDGE_DP], so they stay beyond the flanks.
     */
    const val FLANK_FROM_EDGE_DP = 130f
    const val FRONT_FROM_EDGE_DP = -40f
    const val FRONT_FALLBACK_FROM_EDGE_DP = 70f
    const val OUTER_FROM_WINDOW_EDGE_DP = 190f
    const val OUTER_MIN_FROM_EDGE_DP = 200f

    /** The mockups' 30 px screen corner at × 1.43 (1120 → 1600 dp); UiConfig.SCREEN_CORNER_DP matches it. */
    const val VIDEO_CORNER_DP = 43f

    /** The genre themes' screen corners (Theater.dc.html screenRadius 22, 6 and 4 px at × 1.43); UiTheme picks one. */
    const val FANTASY_SCREEN_CORNER_DP = 31f
    const val SCIFI_SCREEN_CORNER_DP = 9f
    const val ACTION_SCREEN_CORNER_DP = 6f
    const val VIDEO_Z_M = -0.02f

    /** A Planar window's depth, fixed by PICO OS (6.1 design docs, "Planar Window"): the box 3D content must stay in. */
    const val WINDOW_DEPTH_DP = 640f
}

/**
 * The video screen's size, a setting (the human's decision, 2026-11-07): Small is the original 1600×900, Medium (the
 * default) and Large grow into the window's wings. The window keeps its size; TheaterLayout places the screen in it.
 */
enum class ScreenSize(val widthDp: Float, val heightDp: Float) {
    SMALL(1600f, 900f),
    MEDIUM(1840f, 1035f),
    LARGE(2080f, 1170f),
    ;

    companion object {
        val DEFAULT = MEDIUM

        /** A stored name that isn't one of the sizes reads as [DEFAULT]. */
        fun fromName(name: String?): ScreenSize = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** Which way a slot stands from the screen, and how far (TheaterLayout.slotDxDp). */
enum class SlotKind { FLANK, OUTER, FRONT }

/** Prop slots around the screen (SP-05): [side] −1 left or +1 right of the screen's center line, [kind], z in meters. */
enum class TheaterSlot(val side: Int, val kind: SlotKind, val zM: Float) {
    LEFT_FLANK(-1, SlotKind.FLANK, 0.06f),
    RIGHT_FLANK(1, SlotKind.FLANK, 0.06f),
    LEFT_OUTER(-1, SlotKind.OUTER, -0.12f),
    RIGHT_OUTER(1, SlotKind.OUTER, -0.12f),
    LEFT_FRONT(-1, SlotKind.FRONT, 0.16f),
    RIGHT_FRONT(1, SlotKind.FRONT, 0.16f),
}
