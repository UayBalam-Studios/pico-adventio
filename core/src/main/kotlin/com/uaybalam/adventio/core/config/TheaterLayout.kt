package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_GAP_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_HEIGHT_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_WIDTH_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.WINDOW_HEIGHT_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.WINDOW_WIDTH_DP
import kotlin.math.max
import kotlin.math.min

/**
 * The theater window's layout for one [ScreenSize] (2026-11-07), in dp at SCALE 1.0. The window keeps its size; the screen
 * sits centered across it, the console under it after the gap, and the two are centered top to bottom. The console may
 * grow to CONSOLE_HEIGHT_DP where the window has the room, less under a taller screen (Large: 600 dp, so its tallest
 * text scrolls). Offsets ending in `LeftDp`/`TopDp` are from the window's top-left (the dp layout); `YDp` values are from
 * the window's center, +y up (SpatialView, D-22).
 */
data class TheaterLayout(val size: ScreenSize) {
    val screenWidthDp: Float get() = size.widthDp
    val screenHeightDp: Float get() = size.heightDp
    val consoleHeightDp: Float get() = min(CONSOLE_HEIGHT_DP, WINDOW_HEIGHT_DP - screenHeightDp - CONSOLE_GAP_DP)
    val screenLeftDp: Float get() = (WINDOW_WIDTH_DP - screenWidthDp) / 2
    val screenTopDp: Float get() = (WINDOW_HEIGHT_DP - (screenHeightDp + CONSOLE_GAP_DP + consoleHeightDp)) / 2
    val consoleLeftDp: Float get() = (WINDOW_WIDTH_DP - CONSOLE_WIDTH_DP) / 2
    val consoleTopDp: Float get() = screenTopDp + screenHeightDp + CONSOLE_GAP_DP

    /** The screen's center relative to the window's center, +y up. */
    val screenCenterYDp: Float get() = WINDOW_HEIGHT_DP / 2 - screenTopDp - screenHeightDp / 2

    /** The screen's bottom edge relative to the window's center: the props' ground line. */
    val groundLineYDp: Float get() = WINDOW_HEIGHT_DP / 2 - screenTopDp - screenHeightDp

    private val screenEdgeDp: Float get() = screenWidthDp / 2

    /** A slot's dx from the screen's center line (SP-05): its kind's distance from the screen's edge, on its side. */
    fun slotDxDp(slot: TheaterSlot): Float =
        slot.side *
            when (slot.kind) {
                SlotKind.FLANK -> screenEdgeDp + TheaterConfigCore.FLANK_FROM_EDGE_DP
                SlotKind.FRONT -> screenEdgeDp + TheaterConfigCore.FRONT_FROM_EDGE_DP
                SlotKind.OUTER ->
                    max(WINDOW_WIDTH_DP / 2 - TheaterConfigCore.OUTER_FROM_WINDOW_EDGE_DP, screenEdgeDp + TheaterConfigCore.OUTER_MIN_FROM_EDGE_DP)
            }

    /** Where a front slot moves when nothing may stand in front of the panel: just outside the screen's edge. */
    fun frontFallbackDxDp(slot: TheaterSlot): Float = slot.side * (screenEdgeDp + TheaterConfigCore.FRONT_FALLBACK_FROM_EDGE_DP)

    companion object {
        val DEFAULT = TheaterLayout(ScreenSize.DEFAULT)

        fun of(size: ScreenSize): TheaterLayout = if (size == ScreenSize.DEFAULT) DEFAULT else TheaterLayout(size)
    }
}
