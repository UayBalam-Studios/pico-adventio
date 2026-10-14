package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import kotlin.math.abs
import kotlin.math.min

/**
 * From the probe (R-05): when [frontAllowed] is false, nothing stands in front of the video panel. When
 * [behindAllowed] is false (content behind the window plane is hidden), the outer slots stand just in front of
 * the plane instead, still behind the flanks.
 */
data class PropConstraints(val frontAllowed: Boolean, val behindAllowed: Boolean = true)

/** Where one prop stands, in SpatialView meters (D-22); [fit] < 1 means it was shrunk to stay inside the window. */
data class PropPlacement(
    val assetId: String,
    val slot: TheaterSlot,
    val position: Vec3,
    val yawDeg: Float,
    val scale: Float,
    val fit: Float,
)

/**
 * Prop planning (FR-24), pure. x = dx × k, y = the screen's bottom edge, z from the slot table, with
 * k = metersPerDp × SCALE; scale = heightDp × k ÷ the nominal 1.0 m height × fit, where
 * fit = min(1, (1320 − 16 − |dx|) ÷ (halfWidthFrac × heightDp)) keeps the prop inside the window.
 */
object PropPlanner {
    const val NOMINAL_HEIGHT_M = 1.0f
    const val EDGE_MARGIN_DP = 16f
    const val BEHIND_Z_M = -0.04f
    const val FRONT_FALLBACK_DX_DP = 870f
    const val OUTER_FALLBACK_Z_M = 0.02f

    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        constraints: PropConstraints,
        metersPerDp: Float,
        scale: Float,
    ): List<PropPlacement> {
        val k = metersPerDp * scale
        val halfWidthDp = TheaterConfigCore.WINDOW_WIDTH_DP / 2f
        return props.mapNotNull { ref ->
            val slot = ref.theaterSlot ?: return@mapNotNull null
            val asset = catalog.asset(ref.asset) ?: return@mapNotNull null
            val (dxDp, zM) = slotOffset(slot, constraints)
            val fit = min(1f, (halfWidthDp - EDGE_MARGIN_DP - abs(dxDp)) / (asset.halfWidthFrac * asset.heightDp))
            PropPlacement(
                assetId = asset.id,
                slot = slot,
                position = Vec3(dxDp * k, TheaterConfigCore.GROUND_LINE_Y_DP * k, zM),
                yawDeg = ref.yawDeg,
                scale = asset.heightDp * k / NOMINAL_HEIGHT_M * fit,
                fit = fit,
            )
        }
    }

    /**
     * dx (dp) and z (m) of a slot. Without front placement, flanks go behind the panel and fronts move out;
     * without behind placement, the outers come just in front of the plane.
     */
    private fun slotOffset(slot: TheaterSlot, constraints: PropConstraints): Pair<Float, Float> {
        if (constraints.frontAllowed) {
            val outer = slot == TheaterSlot.LEFT_OUTER || slot == TheaterSlot.RIGHT_OUTER
            return slot.dxDp to if (outer && !constraints.behindAllowed) OUTER_FALLBACK_Z_M else slot.zM
        }
        return when (slot) {
            TheaterSlot.LEFT_FLANK, TheaterSlot.RIGHT_FLANK -> slot.dxDp to BEHIND_Z_M
            TheaterSlot.LEFT_FRONT -> -FRONT_FALLBACK_DX_DP to BEHIND_Z_M
            TheaterSlot.RIGHT_FRONT -> FRONT_FALLBACK_DX_DP to BEHIND_Z_M
            TheaterSlot.LEFT_OUTER, TheaterSlot.RIGHT_OUTER -> slot.dxDp to slot.zM
        }
    }
}
