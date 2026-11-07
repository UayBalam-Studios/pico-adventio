package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.SlotKind
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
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

/**
 * How a placed prop is adjusted to stand inside the window's box (2026-10-21): moved [shiftM] along z, then
 * scaled by [scale] about its pivot (< 1 only for a prop deeper than the box).
 */
data class DepthFit(val shiftM: Float, val scale: Float)

/**
 * Where one prop stands, in SpatialView meters (D-22) around the window or Stage meters in the room; [fit] < 1 means it
 * was shrunk to stay inside the window. [index] is the prop's place in its set's list; [slot] is null for a room-only
 * prop (2026-10-28), which the logs and the content editor call by its [label] instead ([propLabel]).
 */
data class PropPlacement(
    val assetId: String,
    val slot: TheaterSlot?,
    val index: Int,
    val label: String,
    val position: Vec3,
    val yawDeg: Float,
    val scale: Float,
    val fit: Float,
)

/**
 * What the logs and the content editor call a set's prop [index]: its slot, or `ROOM_<k>` for the k-th prop without a
 * slot in list order (a room-only prop, 2026-10-28), so adding or removing a slotted prop doesn't renumber them.
 */
fun propLabel(
    props: List<PropRef>,
    index: Int,
): String = props[index].slot ?: "ROOM_${props.subList(0, index + 1).count { it.slot == null }}"

/**
 * Prop planning (FR-24), pure. x = the slot's dx for the screen size × k, y = the screen's bottom edge, z from the slot
 * table, with k = metersPerDp × SCALE; scale = heightDp × k ÷ the nominal 1.0 m height × fit, where
 * fit = min(1, (1350 − 16 − |dx|) ÷ (halfWidthFrac × heightDp)) keeps the prop inside the window.
 */
object PropPlanner {
    const val NOMINAL_HEIGHT_M = 1.0f
    const val EDGE_MARGIN_DP = 16f
    const val BEHIND_Z_M = -0.04f
    const val OUTER_FALLBACK_Z_M = 0.02f

    /** How far a prop stays inside the window's box, from its back wall (the window plane) and its front. */
    const val PLANE_CLEARANCE_M = 0.005f

    /**
     * Keeps a placed prop inside the window's box (2026-10-21). A Planar WindowContainer is a box from the window
     * plane (its back wall) to [boxDepthM] in front, and PICO clips 3D content outside it. The slots stand only a
     * few cm in front of the plane while deep or turned models reach further back, so a prop whose back, at
     * [backZ] (SpatialView meters), crosses the plane comes forward, and one whose front, at [frontZ], crosses the
     * front goes back. A prop deeper than the box also shrinks about its pivot at [pivotZ], like the width fit.
     * Nothing changes when [PropConstraints.behindAllowed] says content behind the plane shows.
     */
    fun depthFit(
        pivotZ: Float,
        backZ: Float,
        frontZ: Float,
        boxDepthM: Float,
        constraints: PropConstraints,
    ): DepthFit {
        if (constraints.behindAllowed) return DepthFit(0f, 1f)
        val near = PLANE_CLEARANCE_M
        val far = boxDepthM - PLANE_CLEARANCE_M
        val extent = frontZ - backZ
        val scale = if (extent > far - near) (far - near) / extent else 1f
        val back = pivotZ + (backZ - pivotZ) * scale
        val front = pivotZ + (frontZ - pivotZ) * scale
        val shift =
            when {
                back < near -> near - back
                front > far -> far - front
                else -> 0f
            }
        return DepthFit(shift, scale)
    }

    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        constraints: PropConstraints,
        metersPerDp: Float,
        scale: Float,
        layout: TheaterLayout = TheaterLayout.DEFAULT,
    ): List<PropPlacement> {
        val k = metersPerDp * scale
        val halfWidthDp = TheaterConfigCore.WINDOW_WIDTH_DP / 2f
        // A room-only prop has no slot, so it doesn't stand around the window, like a prop in an unknown slot.
        return props.mapIndexedNotNull { index, ref ->
            val slot = ref.theaterSlot ?: return@mapIndexedNotNull null
            val asset = catalog.asset(ref.asset) ?: return@mapIndexedNotNull null
            val (dxDp, zM) = slotOffset(layout, slot, constraints)
            val fit = min(1f, (halfWidthDp - EDGE_MARGIN_DP - abs(dxDp)) / (asset.halfWidthFrac * asset.heightDp))
            PropPlacement(
                assetId = asset.id,
                slot = slot,
                index = index,
                label = slot.name,
                position = Vec3(dxDp * k, layout.groundLineYDp * k, zM),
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
    private fun slotOffset(
        layout: TheaterLayout,
        slot: TheaterSlot,
        constraints: PropConstraints,
    ): Pair<Float, Float> {
        val dxDp = layout.slotDxDp(slot)
        if (constraints.frontAllowed) {
            return dxDp to if (slot.kind == SlotKind.OUTER && !constraints.behindAllowed) OUTER_FALLBACK_Z_M else slot.zM
        }
        return when (slot.kind) {
            SlotKind.FLANK -> dxDp to BEHIND_Z_M
            SlotKind.FRONT -> layout.frontFallbackDxDp(slot) to BEHIND_Z_M
            SlotKind.OUTER -> dxDp to slot.zM
        }
    }
}
