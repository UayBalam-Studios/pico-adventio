package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.RoomSpot
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FR-24 with metersPerDp 0.001 at the default screen size (Medium), against the frozen catalog: the content editor changes the real one (a final model
 * brings its own measured width), so exact sizes need the placeholder values.
 */
class PropPlannerTest {
    private val catalog = Fixtures.catalog
    private val front = PropConstraints(frontAllowed = true)

    private fun plan(slot: TheaterSlot, constraints: PropConstraints = front, scale: Float = 1f) =
        PropPlanner.plan(listOf(PropRef("pine_tree", slot.name)), catalog, constraints, metersPerDp = 0.001f, scale = scale).single()

    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x, actual.x, 1e-4f)
        assertEquals(expected.y, actual.y, 1e-4f)
        assertEquals(expected.z, actual.z, 1e-4f)
    }

    /** A room-only prop (2026-10-28) doesn't stand around the window; the slotted props keep their place in the list. */
    @Test
    fun roomOnlyProps_dontStandAroundTheWindow() {
        val props = listOf(PropRef("pine_tree", room = RoomSpot(-2f, -2f)), PropRef("pine_tree", TheaterSlot.LEFT_FLANK.name))
        val placed = PropPlanner.plan(props, catalog, front, metersPerDp = 0.001f, scale = 1f).single()
        assertEquals(TheaterSlot.LEFT_FLANK, placed.slot)
        assertEquals(1, placed.index)
        assertEquals("LEFT_FLANK", placed.label)
    }

    @Test
    fun pineAtLeftFlank_fitsWithoutShrinking() {
        val placement = plan(TheaterSlot.LEFT_FLANK)
        assertVec(Vec3(-1.05f, -0.135f, 0.06f), placement.position)
        assertEquals(0.76f, placement.scale, 1e-4f)
        assertEquals(1f, placement.fit, 0f)
    }

    @Test
    fun pineAtRightOuter_isScaledToFit() {
        val placement = plan(TheaterSlot.RIGHT_OUTER)
        assertEquals(174f / 228f, placement.fit, 1e-4f)
        assertEquals(0.76f * 174f / 228f, placement.scale, 1e-4f)
        assertEquals(0.58f, placement.scale, 1e-3f)
    }

    @Test
    fun frontNotAllowed_movesFrontsAndFlanksBehind() {
        val behind = PropConstraints(frontAllowed = false)
        assertVec(Vec3(-0.99f, -0.135f, -0.04f), plan(TheaterSlot.LEFT_FRONT, behind).position)
        assertEquals(-0.04f, plan(TheaterSlot.LEFT_FLANK, behind).position.z, 0f)
        assertEquals(-0.04f, plan(TheaterSlot.RIGHT_FLANK, behind).position.z, 0f)
    }

    @Test
    fun behindNotAllowed_bringsOutersJustInFront() {
        val noBehind = PropConstraints(frontAllowed = true, behindAllowed = false)
        assertVec(Vec3(1.16f, -0.135f, PropPlanner.OUTER_FALLBACK_Z_M), plan(TheaterSlot.RIGHT_OUTER, noBehind).position)
        assertEquals(PropPlanner.OUTER_FALLBACK_Z_M, plan(TheaterSlot.LEFT_OUTER, noBehind).position.z, 0f)
        assertEquals(0.06f, plan(TheaterSlot.LEFT_FLANK, noBehind).position.z, 0f)
        assertEquals(0.16f, plan(TheaterSlot.RIGHT_FRONT, noBehind).position.z, 0f)
    }

    /** The window is a box from its plane (the back wall) to 640 dp in front (2026-10-21). */
    @Test
    fun depthFit_keepsPropsInsideTheWindowBox() {
        val noBehind = PropConstraints(frontAllowed = true, behindAllowed = false)
        val box = TheaterConfigCore.WINDOW_DEPTH_DP * 0.0008f // 0.512 m
        val c = PropPlanner.PLANE_CLEARANCE_M
        // The left-flank bookshelf turned 30 degrees, reaching 0.103 m back from its pivot at 0.06: forward, same size.
        val shelf = PropPlanner.depthFit(0.06f, 0.06f - 0.103f, 0.163f, box, noBehind)
        assertEquals(c + 0.043f, shelf.shiftM, 1e-5f)
        assertEquals(1f, shelf.scale, 0f)
        // Already inside: unchanged.
        assertEquals(DepthFit(0f, 1f), PropPlanner.depthFit(0.16f, 0.1f, 0.3f, box, noBehind))
        // Past the front: back.
        val forward = PropPlanner.depthFit(0.4f, 0.2f, 0.6f, box, noBehind)
        assertEquals(box - c - 0.6f, forward.shiftM, 1e-5f)
        assertEquals(1f, forward.scale, 0f)
        // The right-flank pine turned 25 degrees, 0.58 m deep: shrunk to the box, then forward to the plane.
        val pine = PropPlanner.depthFit(0.06f, 0.06f - 0.29f, 0.06f + 0.29f, box, noBehind)
        assertEquals((box - 2 * c) / 0.58f, pine.scale, 1e-4f)
        assertEquals(c, 0.06f - 0.29f * pine.scale + pine.shiftM, 1e-5f)
        assertEquals(box - c, 0.06f + 0.29f * pine.scale + pine.shiftM, 1e-4f)
        // Content behind the plane shows: nothing changes.
        assertEquals(DepthFit(0f, 1f), PropPlanner.depthFit(0.06f, -0.3f, 0.9f, box, PropConstraints(frontAllowed = true, behindAllowed = true)))
    }

    @Test
    fun scale08_scalesXYAndSize_notZ() {
        val full = plan(TheaterSlot.LEFT_FLANK)
        val small = plan(TheaterSlot.LEFT_FLANK, scale = 0.8f)
        assertEquals(full.position.x * 0.8f, small.position.x, 1e-5f)
        assertEquals(full.position.y * 0.8f, small.position.y, 1e-5f)
        assertEquals(full.position.z, small.position.z, 0f)
        assertEquals(full.scale * 0.8f, small.scale, 1e-5f)
    }
}
