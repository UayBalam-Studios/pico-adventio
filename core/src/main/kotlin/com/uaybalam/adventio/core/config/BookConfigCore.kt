package com.uaybalam.adventio.core.config

/**
 * The storybook lobby (2026-11-16, after Claude Design's prototype): a navy hardcover book in the theater window whose
 * cover opens onto spreads of instructions and choices, whose pages turn with a curl, and which lies down and slides
 * away when a story begins. Sizes are in dp, like the window's (the page's Compose panels and its 3D parts scale the
 * same way, by the window's METERS_PER_DP): the prototype's 2.0 × 2.75 page, 0.05 overhang, 0.045 boards and 0.075
 * block per half, at a 525 dp page. A Planar window is only 640 dp deep, and a cover or page swinging over the spine
 * reaches one page width toward the user, so the page can't be much wider. Timings are the prototype's.
 */
object BookConfigCore {
    const val PAGE_W_DP = 525f
    const val PAGE_H_DP = 722f
    const val OVERHANG_DP = 13f
    const val BOARD_DP = 12f
    const val BLOCK_DP = 20f

    /** The pages' plane (the spine's hinge) stands this far in front of the window plane, so the closed book's back stays in front of it. */
    const val SPINE_Z_DP = 44f

    /** The closed book turns this far about its spine (the far edge toward the user) to show its depth; the prototype's −0.3 rad. */
    const val CLOSED_YAW_DEG = -12f

    /** The turning leaf lies this far in front of the pages, above their panels; the panels this far. */
    const val LEAF_LIFT_DP = 6f
    const val PANEL_LIFT_DP = 2.5f

    /** Lying down at Begin story: tipped back about its top edge, scaled so its depth stays inside the window's box. */
    const val LYING_TILT_DEG = 65f
    const val LYING_SCALE = 0.85f

    /** How far below the window's bottom edge the book's top edge goes when it slides away. */
    const val AWAY_MARGIN_DP = 75f

    /** Clearance kept from the window plane and the box's front (the props' PLANE_CLEARANCE_M at 0.0008 m/dp). */
    const val BOX_CLEARANCE_DP = 6f

    const val OPEN_MS = 1400L
    const val CLOSE_MS = 1200L
    const val TURN_MS = 950L
    const val CROSSFADE_MS = 420L
    const val LAY_DOWN_MS = 1700L
    const val SLIDE_MS = 900L
    const val STAND_UP_MS = 1500L

    /** The screen fades in while the book slides away, and out before it comes back. */
    const val SCREEN_IN_MS = 900L
    const val SCREEN_OUT_MS = 500L

    /** Under Reduce motion (D-23) every motion takes this share of its time, and page turns are crossfades. */
    const val REDUCED_FACTOR = 0.45f

    /** The curl (PageCurl): segments across the page, the bend that lifts the leaf's free edge, and its power along the page. */
    const val CURL_SEGMENTS = 40
    const val CURL_BEND = 0.5f
    const val CURL_BEND_POWER = 1.3f
}
