package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TheaterGeometryTest {
    private val metersPerDp = 0.001f
    private val medium = TheaterLayout.of(ScreenSize.MEDIUM)

    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x, actual.x, EPS)
        assertEquals(expected.y, actual.y, EPS)
        assertEquals(expected.z, actual.z, EPS)
    }

    @Test
    fun slots_atScaleOne() {
        assertVec(Vec3(-1.050f, -0.135f, 0.06f), TheaterGeometry.slotPosition(medium, TheaterSlot.LEFT_FLANK, metersPerDp, 1f))
        assertVec(Vec3(1.160f, -0.135f, -0.12f), TheaterGeometry.slotPosition(medium, TheaterSlot.RIGHT_OUTER, metersPerDp, 1f))
        assertVec(Vec3(0.880f, -0.135f, 0.16f), TheaterGeometry.slotPosition(medium, TheaterSlot.RIGHT_FRONT, metersPerDp, 1f))
    }

    @Test
    fun videoPanel_onThePlane_keepsSizeAndHeight() {
        val behind = TheaterGeometry.videoPanel(medium, metersPerDp, 1f)
        val plane = TheaterGeometry.videoPanel(medium, metersPerDp, 1f, zM = 0f)
        assertEquals(0f, plane.center.z, 0f)
        assertEquals(behind.center.y, plane.center.y, 0f)
        assertEquals(behind.widthM, plane.widthM, 0f)
    }

    @Test
    fun videoPanel_fillsTheScreenRegion() {
        val panel = TheaterGeometry.videoPanel(medium, metersPerDp, 1f)
        assertEquals(1.840f, panel.widthM, EPS)
        assertEquals(1.035f, panel.heightM, EPS)
        assertVec(Vec3(0f, 0.3825f, -0.02f), panel.center)
    }

    /** The sizes (2026-11-07): Small is the original screen, Medium the default. */
    @Test
    fun screenSizes_areSixteenByNine_andMediumIsTheDefault() {
        assertEquals(ScreenSize.MEDIUM, ScreenSize.DEFAULT)
        assertEquals(1600f, ScreenSize.SMALL.widthDp, 0f)
        for (size in ScreenSize.entries) assertEquals(size.name, 16f / 9f, size.widthDp / size.heightDp, 1e-4f)
        assertEquals(ScreenSize.MEDIUM, ScreenSize.fromName("HUGE"))
        assertEquals(ScreenSize.MEDIUM, ScreenSize.fromName(null))
        assertEquals(ScreenSize.LARGE, ScreenSize.fromName("LARGE"))
    }

    /**
     * SP-03 at every size: the screen and the console, after the gap, sit inside the window and centered in it; the console
     * may grow to 780 dp where there's room (Large: 600). The center and the ground line follow the screen.
     */
    @Test
    fun everySize_fitsTheWindow() {
        val c = TheaterConfigCore
        for (size in ScreenSize.entries) {
            val l = TheaterLayout.of(size)
            val stack = l.screenHeightDp + c.CONSOLE_GAP_DP + l.consoleHeightDp
            assertTrue(size.name, stack <= c.WINDOW_HEIGHT_DP)
            assertEquals(size.name, c.WINDOW_HEIGHT_DP - stack, 2 * l.screenTopDp, 0f)
            assertEquals(size.name, c.WINDOW_WIDTH_DP, l.screenWidthDp + 2 * l.screenLeftDp, 0f)
            assertEquals(size.name, c.WINDOW_WIDTH_DP, c.CONSOLE_WIDTH_DP + 2 * l.consoleLeftDp, 0f)
            assertEquals(size.name, l.screenTopDp + l.screenHeightDp + c.CONSOLE_GAP_DP, l.consoleTopDp, 0f)
            assertEquals(size.name, c.WINDOW_HEIGHT_DP / 2 - l.screenTopDp - l.screenHeightDp / 2, l.screenCenterYDp, 0f)
            assertEquals(size.name, l.screenCenterYDp - l.screenHeightDp / 2, l.groundLineYDp, 0f)
        }
        assertEquals(780f, TheaterLayout.of(ScreenSize.SMALL).consoleHeightDp, 0f)
        assertEquals(45f, TheaterLayout.of(ScreenSize.SMALL).screenTopDp, 0f)
        assertEquals(735f, TheaterLayout.of(ScreenSize.MEDIUM).consoleHeightDp, 0f)
        assertEquals(600f, TheaterLayout.of(ScreenSize.LARGE).consoleHeightDp, 0f)
    }

    /** SP-05 at every size: flanks and outers beside the screen, the outers beyond the flanks, all inside the window. */
    @Test
    fun everySize_standsTheSlotsBesideTheScreen() {
        for (size in ScreenSize.entries) {
            val l = TheaterLayout.of(size)
            val edge = l.screenWidthDp / 2
            for (slot in TheaterSlot.entries) {
                val dx = l.slotDxDp(slot)
                assertEquals("$size $slot", slot.side.toFloat(), Math.signum(dx), 0f)
                assertTrue("$size $slot", abs(dx) < TheaterConfigCore.WINDOW_WIDTH_DP / 2)
                when (slot.kind) {
                    SlotKind.FLANK -> assertEquals("$size $slot", edge + 130f, abs(dx), 0f)
                    SlotKind.FRONT -> assertTrue("$size $slot", abs(dx) < edge && abs(l.frontFallbackDxDp(slot)) > edge)
                    SlotKind.OUTER -> assertTrue("$size $slot", abs(dx) > edge + TheaterConfigCore.FLANK_FROM_EDGE_DP)
                }
            }
        }
        assertEquals(1240f, TheaterLayout.of(ScreenSize.LARGE).slotDxDp(TheaterSlot.RIGHT_OUTER), 0f)
        assertEquals(1160f, TheaterLayout.of(ScreenSize.SMALL).slotDxDp(TheaterSlot.RIGHT_OUTER), 0f)
    }

    @Test
    fun scale_shrinksXYAndPanel_butNotZ() {
        assertVec(Vec3(-0.840f, -0.108f, 0.06f), TheaterGeometry.slotPosition(medium, TheaterSlot.LEFT_FLANK, metersPerDp, 0.8f))
        val panel = TheaterGeometry.videoPanel(medium, metersPerDp, 0.8f)
        assertEquals(1.472f, panel.widthM, EPS)
        assertEquals(0.828f, panel.heightM, EPS)
        assertVec(Vec3(0f, 0.306f, -0.02f), panel.center)
    }

    private companion object {
        const val EPS = 1e-5f
    }
}
