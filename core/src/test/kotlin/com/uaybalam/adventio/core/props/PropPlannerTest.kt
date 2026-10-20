package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.PropRef
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FR-24 with metersPerDp 0.001, against the frozen catalog: the content editor changes the real one (a final model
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

    @Test
    fun pineAtLeftFlank_fitsWithoutShrinking() {
        val placement = plan(TheaterSlot.LEFT_FLANK)
        assertVec(Vec3(-0.93f, -0.044f, 0.06f), placement.position)
        assertEquals(0.76f, placement.scale, 1e-4f)
        assertEquals(1f, placement.fit, 0f)
    }

    @Test
    fun pineAtRightOuter_isScaledToFit() {
        val placement = plan(TheaterSlot.RIGHT_OUTER)
        assertEquals(184f / 228f, placement.fit, 1e-4f)
        assertEquals(0.76f * 184f / 228f, placement.scale, 1e-4f)
        assertEquals(0.613f, placement.scale, 1e-3f)
    }

    @Test
    fun frontNotAllowed_movesFrontsAndFlanksBehind() {
        val behind = PropConstraints(frontAllowed = false)
        assertVec(Vec3(-0.87f, -0.044f, -0.04f), plan(TheaterSlot.LEFT_FRONT, behind).position)
        assertEquals(-0.04f, plan(TheaterSlot.LEFT_FLANK, behind).position.z, 0f)
        assertEquals(-0.04f, plan(TheaterSlot.RIGHT_FLANK, behind).position.z, 0f)
    }

    @Test
    fun behindNotAllowed_bringsOutersJustInFront() {
        val noBehind = PropConstraints(frontAllowed = true, behindAllowed = false)
        assertVec(Vec3(1.12f, -0.044f, PropPlanner.OUTER_FALLBACK_Z_M), plan(TheaterSlot.RIGHT_OUTER, noBehind).position)
        assertEquals(PropPlanner.OUTER_FALLBACK_Z_M, plan(TheaterSlot.LEFT_OUTER, noBehind).position.z, 0f)
        assertEquals(0.06f, plan(TheaterSlot.LEFT_FLANK, noBehind).position.z, 0f)
        assertEquals(0.16f, plan(TheaterSlot.RIGHT_FRONT, noBehind).position.z, 0f)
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
