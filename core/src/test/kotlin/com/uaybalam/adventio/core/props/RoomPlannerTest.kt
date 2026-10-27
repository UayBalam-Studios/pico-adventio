package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomAnchor
import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.config.RoomLayout
import com.uaybalam.adventio.core.config.RoomOffset
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.PropRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Room placement (branch room-stage-props, 2026-10-26) against the frozen catalog, with props at 2.5× the window's
 * 0.0008 m/dp: the pine (760 dp, half-width 0.3) stands 1.52 m tall. The nominal window is PICO's: 1.75 m ahead,
 * facing the user at the Stage origin.
 */
class RoomPlannerTest {
    private val catalog = Fixtures.catalog
    private val nominal = RoomPlanner.fallbackPose("test")

    private fun place(
        slot: TheaterSlot,
        yawDeg: Float = 0f,
        pose: TheaterPose = nominal,
        heightScaleM: Float = HEIGHT_SCALE_M,
    ): PropPlacement = RoomPlanner.plan(listOf(PropRef("pine_tree", slot.name, yawDeg)), catalog, pose, RoomLayout.AROUND_YOU, heightScaleM).single()

    private fun placeAt(offset: RoomOffset): PropPlacement =
        RoomPlanner.plan(listOf(PropRef("pine_tree", TheaterSlot.LEFT_FLANK.name)), catalog, nominal, { offset }, HEIGHT_SCALE_M).single()

    /** A measured window at [center] whose right axis is ([rx], 0, [rz]). */
    private fun window(
        center: Vec3,
        rx: Float,
        rz: Float,
    ): TheaterPose = RoomPlanner.theaterPose(center, Vec3(center.x + rx, center.y, center.z + rz), Vec3(center.x - rz, center.y, center.z + rx))

    private fun assertVec(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(expected.x, actual.x, 1e-4f)
        assertEquals(expected.y, actual.y, 1e-4f)
        assertEquals(expected.z, actual.z, 1e-4f)
    }

    private fun degrees(
        y: Double,
        x: Double,
    ): Float = Math.toDegrees(atan2(y, x)).toFloat()

    @Test
    fun leftFlank_standsBesideTheScreen_onTheFloor_facingTheUser() {
        val p = place(TheaterSlot.LEFT_FLANK)
        assertVec(Vec3(-1.45f, 0f, -1.65f), p.position)
        assertEquals(degrees(1.45, 1.65), p.yawDeg, 1e-3f)
        assertEquals(1.52f, p.scale, 1e-4f)
        assertEquals(1f, p.fit, 0f)
    }

    @Test
    fun theContentYaw_turnsThePropAfterItFacesTheUser() {
        val p = place(TheaterSlot.RIGHT_FLANK, yawDeg = 30f)
        assertVec(Vec3(1.45f, 0f, -1.65f), p.position)
        assertEquals(degrees(-1.45, 1.65) + 30f, p.yawDeg, 1e-3f)
    }

    @Test
    fun theOuters_standOutToTheSides_nearerTheUser() {
        assertVec(Vec3(-2.30f, 0f, -0.85f), place(TheaterSlot.LEFT_OUTER).position)
        assertVec(Vec3(2.30f, 0f, -0.85f), place(TheaterSlot.RIGHT_OUTER).position)
    }

    @Test
    fun theFronts_standBesideTheUser_whereverTheWindowIs() {
        for (distance in listOf(1.2f, 3f)) {
            val pose = window(Vec3(0f, 1.4f, -distance), 1f, 0f)
            assertEquals(RoomPlanner.SOURCE_WINDOW, pose.source)
            assertVec(Vec3(-1.30f, 0f, 0.15f), place(TheaterSlot.LEFT_FRONT, pose = pose).position)
            assertVec(Vec3(1.30f, 0f, 0.15f), place(TheaterSlot.RIGHT_FRONT, pose = pose).position)
        }
    }

    @Test
    fun aTurnedWindow_turnsTheLayoutWithIt() {
        // The window on the user's left, facing them: its right axis points along −z.
        val pose = window(Vec3(-1.75f, 1.4f, 0f), 0f, -1f)
        assertEquals(RoomPlanner.SOURCE_WINDOW, pose.source)
        assertVec(Vec3(-1.65f, 0f, 1.45f), place(TheaterSlot.LEFT_FLANK, pose = pose).position)
        assertVec(Vec3(-1.65f, 0f, -1.45f), place(TheaterSlot.RIGHT_FLANK, pose = pose).position)
    }

    @Test
    fun theSizeChangesTheScale_notThePlace() {
        val normal = place(TheaterSlot.LEFT_FLANK)
        val double = place(TheaterSlot.LEFT_FLANK, heightScaleM = HEIGHT_SCALE_M * 2)
        assertEquals(normal.scale * 2, double.scale, 1e-4f)
        assertVec(normal.position, double.position)
    }

    @Test
    fun unknownSlotsAndAssets_areSkipped() {
        val props = listOf(PropRef("pine_tree", "NOWHERE"), PropRef("no_such_prop", TheaterSlot.LEFT_FLANK.name), PropRef("pine_tree", TheaterSlot.RIGHT_FLANK.name))
        val placements = RoomPlanner.plan(props, catalog, nominal, RoomLayout.AROUND_YOU, HEIGHT_SCALE_M)
        assertEquals(listOf(TheaterSlot.RIGHT_FLANK), placements.map { it.slot })
    }

    @Test
    fun everyLayout_mirrorsItsLeftSlotsFromItsRight() {
        val pairs =
            listOf(
                TheaterSlot.LEFT_FLANK to TheaterSlot.RIGHT_FLANK,
                TheaterSlot.LEFT_OUTER to TheaterSlot.RIGHT_OUTER,
                TheaterSlot.LEFT_FRONT to TheaterSlot.RIGHT_FRONT,
            )
        for (layout in RoomLayout.entries) {
            for ((left, right) in pairs) {
                val r = layout.offset(right)
                assertEquals("$layout $left", r.copy(rightM = -r.rightM), layout.offset(left))
                assertTrue("$layout $right stands to the right", r.rightM > 0f)
            }
        }
        assertEquals(RoomLayout.ALL_AROUND, RoomLayout.parse("all_around"))
    }

    @Test
    fun aPropTooCloseToTheUser_isPushedOutward() {
        val p = placeAt(RoomOffset(RoomAnchor.USER, 0.2f, 0f))
        val r = 0.3f * 1.52f
        assertVec(Vec3(RoomConfigCore.USER_CLEARANCE_M + r, 0f, 0f), p.position)
    }

    @Test
    fun theFaceYaw_pointsAPropsFrontAtTheUser() {
        // At yaw 0 a prop's front faces +z; a turn by the yaw takes (0, 0, 1) to (sin, 0, cos).
        for (at in listOf(Vec3(2f, 0f, 0f), Vec3(-1f, 0f, -3f), Vec3(0f, 0f, -2f), Vec3(1.5f, 0f, 1.5f))) {
            val yaw = Math.toRadians(RoomPlanner.faceYawDeg(at, Vec3.ZERO).toDouble())
            val length = sqrt(at.x * at.x + at.z * at.z)
            assertEquals("$at", -at.x / length, sin(yaw).toFloat(), 1e-4f)
            assertEquals("$at", -at.z / length, cos(yaw).toFloat(), 1e-4f)
        }
    }

    @Test
    fun onlyAPropBetweenTheUserAndThePanels_blocksThem() {
        val pine = requireNotNull(catalog.asset("pine_tree"))
        fun blocks(p: PropPlacement) = RoomPlanner.blocksPanels(p, pine, nominal, PANEL_HALF_WIDTH_M)
        assertTrue("in front of the screen", blocks(placeAt(RoomOffset(RoomAnchor.THEATER, 0f, 0.8f))))
        assertTrue("half across the console's edge", blocks(placeAt(RoomOffset(RoomAnchor.THEATER, 0.9f, 0.5f))))
        assertFalse("beside the screen", blocks(place(TheaterSlot.LEFT_FLANK)))
        assertFalse("behind the window plane", blocks(placeAt(RoomOffset(RoomAnchor.THEATER, 0f, -0.8f))))
        assertFalse("beside the user", blocks(place(TheaterSlot.RIGHT_FRONT)))
    }

    private companion object {
        /** 0.0008 m/dp (the emulator's) × 2.5, the room size. */
        const val HEIGHT_SCALE_M = 0.002f

        /** The screen's and console's half-width: 800 dp at 0.0008 m/dp. */
        const val PANEL_HALF_WIDTH_M = 0.64f
    }
}
