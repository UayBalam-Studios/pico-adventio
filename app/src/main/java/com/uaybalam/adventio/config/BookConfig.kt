package com.uaybalam.adventio.config

/**
 * The storybook's 3D parts (2026-11-16, Claude Design's prototype): texture sizes, how its surfaces take the light, the
 * genre ribbons and the renderer's waits. Sizes in dp scale like the window's (BookConfigCore holds the book's own).
 */
object BookConfig {
    /** The cover is painted in the prototype's 1200 × 1668 design space, then drawn at this size. */
    const val COVER_DESIGN_W = 1200f
    const val COVER_DESIGN_H = 1668f
    const val COVER_TEX_W = 1024
    const val COVER_TEX_H = 1424

    /** The cover's metal and roughness maps (gold foil, satin ribbons, cloth), and the boards' cloth. */
    const val MAP_TEX_W = 512
    const val MAP_TEX_H = 712

    /** Blank paper under the page panels: half the panels' pixels (2 px per dp), like the leaf's snapshots. */
    const val PAPER_TEX_W = 525
    const val PAPER_TEX_H = 722

    /** How the surfaces take the light (the prototype's materials). */
    const val FOIL_METALLIC = 1f
    const val FOIL_ROUGHNESS = 0.27f
    const val SATIN_ROUGHNESS = 0.59f
    const val CLOTH_ROUGHNESS = 0.88f
    const val EDGE_ROUGHNESS = 0.95f

    /** The cloth's weave: a line every [CLOTH_LINE_STEP] pixels, and the grain's strength and size. */
    const val CLOTH_LINE_STEP = 4
    const val CLOTH_LINE_LIGHT = 0.05f
    const val CLOTH_LINE_DARK = 0.08f
    const val CLOTH_GRAIN = 0.22f
    const val CLOTH_VIGNETTE = 0.3f
    const val GRAIN_SIZE = 256
    const val GRAIN_SEED = 7L

    /** Three genre ribbons hang from the bottom of the block beside the spine, fanning a little. */
    const val RIBBON_W_DP = 18f
    const val RIBBON_LONG_DP = 168f
    const val RIBBON_MID_DP = 147f
    const val RIBBON_SHORT_DP = 131f
    const val RIBBON_SPREAD_DP = 22f
    const val RIBBON_X_DP = 16f
    const val RIBBON_TOP_DP = 13f
    const val RIBBON_FAN_DEG = 7f
    const val RIBBON_NOTCH = 0.6f
    const val RIBBON_Z_DP = 1f
    const val RIBBON_STEP_DP = 0.4f

    /** The blank paper lies this far over the block, under the panels; the leaf's two faces this far apart. */
    const val PAGE_Z_DP = 0.5f
    const val LEAF_LAYER_DP = 0.6f
    const val SPINE_SEGMENTS = 16

    /**
     * PICO's EulerAngles against the right-hand rule the book's geometry uses: +1 where they agree. The first build's
     * closed book, turned with −1, swung its fore-edge behind the window plane (F92).
     */
    const val YAW_SIGN = 1f
    const val PITCH_SIGN = 1f
    const val ROLL_SIGN = 1f

    /** A turn waits this long at most for the incoming page to be drawn before it captures it. */
    const val STAGE_TIMEOUT_MS = 800L

    /** Frames a staged page gets after its first draw before it is captured (its pictures decode from the cache). */
    const val STAGE_SETTLE_FRAMES = 6

    /** Frames a swapped page gets to draw before the leaf over it moves or goes. */
    const val SETTLE_FRAMES = 2

    /** Begin story waits for the book to lie down at most its motions' time and this much more. */
    const val LAY_DOWN_SLACK_MS = 2500L
}
