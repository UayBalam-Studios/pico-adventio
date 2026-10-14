package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

class TheaterGeometryTest {
    private val metersPerDp = 0.001f

    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x, actual.x, EPS)
        assertEquals(expected.y, actual.y, EPS)
        assertEquals(expected.z, actual.z, EPS)
    }

    @Test
    fun slots_atScaleOne() {
        assertVec(Vec3(-0.930f, -0.170f, 0.06f), TheaterGeometry.slotPosition(TheaterSlot.LEFT_FLANK, metersPerDp, 1f))
        assertVec(Vec3(1.120f, -0.170f, -0.12f), TheaterGeometry.slotPosition(TheaterSlot.RIGHT_OUTER, metersPerDp, 1f))
    }

    @Test
    fun videoPanel_onThePlane_keepsSizeAndHeight() {
        val behind = TheaterGeometry.videoPanel(metersPerDp, 1f)
        val plane = TheaterGeometry.videoPanel(metersPerDp, 1f, zM = 0f)
        assertEquals(0f, plane.center.z, 0f)
        assertEquals(behind.center.y, plane.center.y, 0f)
        assertEquals(behind.widthM, plane.widthM, 0f)
    }

    @Test
    fun videoPanel_fillsTheScreenRegion() {
        val panel = TheaterGeometry.videoPanel(metersPerDp, 1f)
        assertEquals(1.600f, panel.widthM, EPS)
        assertEquals(0.900f, panel.heightM, EPS)
        assertVec(Vec3(0f, 0.280f, -0.02f), panel.center)
    }

    @Test
    fun scale_shrinksXYAndPanel_butNotZ() {
        assertVec(Vec3(-0.744f, -0.136f, 0.06f), TheaterGeometry.slotPosition(TheaterSlot.LEFT_FLANK, metersPerDp, 0.8f))
        val panel = TheaterGeometry.videoPanel(metersPerDp, 0.8f)
        assertEquals(1.280f, panel.widthM, EPS)
        assertEquals(0.720f, panel.heightM, EPS)
        assertVec(Vec3(0f, 0.224f, -0.02f), panel.center)
    }

    private companion object {
        const val EPS = 1e-5f
    }
}
