package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The book stays inside the theater window's box (2026-11-16): x and y inside the window, z in front of the plane and inside 640 dp. */
class BookGeometryTest {
    private val k = 0.0008f
    private val halfW = TheaterConfigCore.WINDOW_WIDTH_DP / 2 * k
    private val halfH = TheaterConfigCore.WINDOW_HEIGHT_DP / 2 * k
    private val zMin = BookConfigCore.BOX_CLEARANCE_DP * k
    private val zMax = (TheaterConfigCore.WINDOW_DEPTH_DP - BookConfigCore.BOX_CLEARANCE_DP) * k

    private fun assertInside(
        what: String,
        points: List<Vec3>,
    ) {
        for (p in points) {
            assertTrue("$what x=${p.x}", p.x in -halfW..halfW)
            assertTrue("$what y=${p.y}", p.y in -halfH..halfH)
            assertTrue("$what z=${p.z}", p.z in zMin..zMax)
        }
    }

    @Test
    fun everyMotion_staysInsideTheWindowsBox_atEverySize() {
        for (size in ScreenSize.entries) {
            val layout = TheaterLayout.of(size)
            val closed = BookGeometry.closed(layout, k)
            val open = BookGeometry.open(layout, k)
            val lying = BookGeometry.lying(layout, k)
            for (step in 0..40) {
                val f = step / 40f
                assertInside("$size open $f", BookGeometry.points(BookGeometry.lerp(closed, open, f), k))
                assertInside("$size lay down $f", BookGeometry.points(BookGeometry.lerp(open, lying, f), k))
                assertInside("$size turn $f", BookGeometry.points(open, k, leafP = f))
            }
        }
    }

    @Test
    fun away_theWholeBookIsBelowTheWindow() {
        val away = BookGeometry.away(k)
        assertTrue(BookGeometry.points(away, k).all { it.y < -halfH })
    }

    @Test
    fun open_isCentredOnTheScreen_andClosed_isCentredToo() {
        val layout = TheaterLayout.of(ScreenSize.MEDIUM)
        val open = BookGeometry.points(BookGeometry.open(layout, k), k)
        val closed = BookGeometry.points(BookGeometry.closed(layout, k), k)
        val openMid = (open.maxOf { it.x } + open.minOf { it.x }) / 2
        assertEquals(0f, openMid, 1e-4f)
        // The closed book turns a little about its spine, so its centre sits near, not exactly on, the centre line.
        val closedMid = (closed.maxOf { it.x } + closed.minOf { it.x }) / 2
        assertTrue("closed mid $closedMid", kotlin.math.abs(closedMid) < 0.02f)
        val centreY = layout.screenCenterYDp * k
        assertEquals(centreY, (open.maxOf { it.y } + open.minOf { it.y }) / 2, 1e-4f)
    }

    @Test
    fun lying_topEdgeOnTheScreensBottomEdge_bottomEdgeTowardTheUser() {
        val layout = TheaterLayout.of(ScreenSize.MEDIUM)
        val lying = BookGeometry.points(BookGeometry.lying(layout, k), k)
        assertTrue(lying.maxOf { it.z } > BookConfigCore.SPINE_Z_DP * k + 0.3f)
        assertTrue(lying.maxOf { it.y } <= layout.groundLineYDp * k + 0.02f)
    }
}
