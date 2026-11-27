package com.uaybalam.adventio.core.video

/**
 * A video frame's luma as gray (2026-11-27). A held clip fades to the grayscale copy of its last frame, which is that
 * frame's luma plane: Y' is the Rec. 709 weighted sum of the gamma-encoded R'G'B' the panel shows, so drawn as R = G = B
 * it's exactly the frame without its colour. Limited-range video (16–235, the clips' `tv` range) expands to 0–255.
 */
object Luma {
    private const val LIMITED_BLACK = 16
    private const val LIMITED_SPAN = 219
    private const val FULL_SPAN = 255

    /** The 0–255 gray of a luma sample [y]; [limited] is the video's range. */
    fun gray(y: Int, limited: Boolean): Int {
        if (!limited) return y.coerceIn(0, FULL_SPAN)
        val scaled = ((y - LIMITED_BLACK) * FULL_SPAN + LIMITED_SPAN / 2) / LIMITED_SPAN
        return scaled.coerceIn(0, FULL_SPAN)
    }

    /** A 256-entry table of [gray] for every luma byte, for converting a whole plane. */
    fun table(limited: Boolean): IntArray = IntArray(FULL_SPAN + 1) { gray(it, limited) }
}
