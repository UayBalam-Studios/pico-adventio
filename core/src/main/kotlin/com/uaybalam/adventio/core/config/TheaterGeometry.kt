package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.props.Vec3

/** The video panel's size and center in SpatialView meters (SP-04). */
data class PanelGeometry(val widthM: Float, val heightM: Float, val cornerRadiusM: Float, val center: Vec3)

/** Converts the dp layout of [TheaterConfigCore] into SpatialView meters. z values are never scaled. */
object TheaterGeometry {
    fun slotPosition(slot: TheaterSlot, metersPerDp: Float, scale: Float): Vec3 {
        val k = metersPerDp * scale
        return Vec3(slot.dxDp * k, TheaterConfigCore.GROUND_LINE_Y_DP * k, slot.zM)
    }

    /**
     * [zM] is SP-04's VIDEO_Z_M unless the platform hides content behind the window plane. [cornerDp] is the UI
     * theme's screen corner (UiTheme.screenCornerDp); the lobby's is VIDEO_CORNER_DP.
     */
    fun videoPanel(
        metersPerDp: Float,
        scale: Float,
        zM: Float = TheaterConfigCore.VIDEO_Z_M,
        cornerDp: Float = TheaterConfigCore.VIDEO_CORNER_DP,
    ): PanelGeometry {
        val k = metersPerDp * scale
        return PanelGeometry(
            widthM = TheaterConfigCore.SCREEN_WIDTH_DP * k,
            heightM = TheaterConfigCore.SCREEN_HEIGHT_DP * k,
            cornerRadiusM = cornerDp * k,
            center = Vec3(0f, TheaterConfigCore.SCREEN_CENTER_Y_DP * k, zM),
        )
    }
}
