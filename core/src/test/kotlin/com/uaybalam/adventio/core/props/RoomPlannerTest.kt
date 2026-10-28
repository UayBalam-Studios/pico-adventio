package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.RoomSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * Room placement (branch room-stage-props, 2026-10-26) against the frozen catalog, with props at 2.5× the window's
 * 0.0008 m/dp: the pine (760 dp, half-width 0.3) stands 1.52 m tall. The nominal window is PICO's: 1.75 m ahead, facing
 * the user at the Stage origin. A spot is relative to the window: x to its right, z from it toward the user.
 */
class RoomPlannerTest {
    private val catalog = Fixtures.catalog
    private val nominal = RoomPlanner.fallbackPose("test")

    private fun place(
        slot: TheaterSlot,
        yawDeg: Float = 0f,
        room: RoomSpot? = null,
        pose: TheaterPose = nominal,
        heightScaleM: Float = HEIGHT_SCALE_M,
    ): PropPlacement = RoomPlanner.plan(listOf(PropRef("pine_tree", slot.name, yawDeg, room)), catalog, pose, heightScaleM).single()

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

    @Test
    fun withoutASpot_eachSlotStandsAtItsDefault_turnedByItsWindowYaw() {
        assertVec(Vec3(-1.45f, 0f, -1.65f), place(TheaterSlot.LEFT_FLANK).position)
        assertVec(Vec3(1.45f, 0f, -1.65f), place(TheaterSlot.RIGHT_FLANK).position)
        assertVec(Vec3(-2.0f, 0f, -2.75f), place(TheaterSlot.LEFT_OUTER).position)
        assertVec(Vec3(2.0f, 0f, -2.75f), place(TheaterSlot.RIGHT_OUTER).position)
        assertVec(Vec3(-1.3f, 0f, -0.4f), place(TheaterSlot.LEFT_FRONT).position)
        assertVec(Vec3(1.3f, 0f, -0.4f), place(TheaterSlot.RIGHT_FRONT).position)
        val turned = place(TheaterSlot.LEFT_FLANK, yawDeg = 30f)
        assertEquals(30f, turned.yawDeg, 1e-4f)
        assertEquals(1.52f, turned.scale, 1e-4f)
        assertEquals(1f, turned.fit, 0f)
    }

    @Test
    fun aSpot_placesAndTurnsTheProp_relativeToTheWindow() {
        val p = place(TheaterSlot.LEFT_FLANK, yawDeg = 30f, room = RoomSpot(0.5f, -2f, 45f))
        assertVec(Vec3(0.5f, 0f, -3.75f), p.position)
        assertEquals(45f, p.yawDeg, 1e-4f)
    }

    @Test
    fun aTurnedWindow_turnsThePlacesAndTheYaws() {
        // The window on the user's left, facing them: its right axis points along −z and it faces +x (yaw 90°).
        val pose = window(Vec3(-1.75f, 1.4f, 0f), 0f, -1f)
        assertEquals(RoomPlanner.SOURCE_WINDOW, pose.source)
        assertEquals(90f, RoomPlanner.yawDeg(pose), 1e-3f)
        val p = place(TheaterSlot.LEFT_FLANK, room = RoomSpot(-1.45f, 0.1f, 20f), pose = pose)
        assertVec(Vec3(-1.65f, 0f, 1.45f), p.position)
        assertEquals(110f, p.yawDeg, 1e-3f)
    }

    @Test
    fun aNearWindow_keepsThePropsAheadOfTheUser() {
        // 1.2 m away, the fronts' default z of 1.35 would stand behind the user: they stay 0.3 m ahead instead.
        val pose = window(Vec3(0f, 1.4f, -1.2f), 1f, 0f)
        assertVec(Vec3(-1.3f, 0f, -RoomConfigCore.AHEAD_MARGIN_M), place(TheaterSlot.LEFT_FRONT, pose = pose).position)
        // The flanks stand where their spot says.
        assertVec(Vec3(1.45f, 0f, -1.1f), place(TheaterSlot.RIGHT_FLANK, pose = pose).position)
    }

    @Test
    fun aPropTooCloseToTheUser_isPushedOutward() {
        val p = place(TheaterSlot.LEFT_FLANK, room = RoomSpot(0.2f, RoomConfigCore.SPOT_MAX_FORWARD_M))
        val r = 0.3f * 1.52f
        val needed = RoomConfigCore.USER_CLEARANCE_M + r
        // The spot stood at (0.2, −0.3): it goes straight out from the user's feet to the clearance.
        val length = sqrt(0.2f * 0.2f + 0.3f * 0.3f)
        assertVec(Vec3(0.2f / length * needed, 0f, -0.3f / length * needed), p.position)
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
        assertEquals(listOf(TheaterSlot.RIGHT_FLANK), RoomPlanner.plan(props, catalog, nominal, HEIGHT_SCALE_M).map { it.slot })
        // An unknown slot stays skipped even with a spot of its own.
        assertEquals(emptyList<PropPlacement>(), RoomPlanner.plan(listOf(PropRef("pine_tree", "NOWHERE", room = RoomSpot(0f, -2f))), catalog, nominal, HEIGHT_SCALE_M))
    }

    /** Room-only props (2026-10-28): no slot, standing at their own spot, labelled ROOM_<k> among themselves. */
    @Test
    fun roomOnlyProps_standAtTheirSpots_withTheirOwnLabels() {
        val props =
            listOf(
                PropRef("pine_tree", TheaterSlot.LEFT_FLANK.name),
                PropRef("pine_tree", room = RoomSpot(-2.6f, -2.2f, 20f)),
                PropRef("pine_tree", TheaterSlot.RIGHT_FLANK.name),
                PropRef("pine_tree", room = RoomSpot(2.6f, -2.2f, -20f)),
                PropRef("pine_tree"),
            )
        val placements = RoomPlanner.plan(props, catalog, nominal, HEIGHT_SCALE_M)
        // The last has no slot and no spot, so it has nowhere to stand.
        assertEquals(listOf("LEFT_FLANK", "ROOM_1", "RIGHT_FLANK", "ROOM_2"), placements.map { it.label })
        assertEquals(listOf(0, 1, 2, 3), placements.map { it.index })
        assertEquals(listOf(TheaterSlot.LEFT_FLANK, null, TheaterSlot.RIGHT_FLANK, null), placements.map { it.slot })
        assertVec(Vec3(-2.6f, 0f, -3.95f), placements[1].position)
        assertEquals(20f, placements[1].yawDeg, 1e-4f)
        assertEquals("ROOM_3", propLabel(props, 4))
    }

    @Test
    fun theDefaultSpots_mirrorLeftFromRight_andStayAheadOfTheUser() {
        val pairs =
            listOf(
                TheaterSlot.LEFT_FLANK to TheaterSlot.RIGHT_FLANK,
                TheaterSlot.LEFT_OUTER to TheaterSlot.RIGHT_OUTER,
                TheaterSlot.LEFT_FRONT to TheaterSlot.RIGHT_FRONT,
            )
        for ((left, right) in pairs) {
            val r = RoomConfigCore.defaultSpot(right, 10f)
            assertEquals("$left", r.copy(x = -r.x), RoomConfigCore.defaultSpot(left, 10f))
            assertTrue("$right stands to the right", r.x > 0f)
            assertTrue("$right stands ahead of the user", r.z <= RoomConfigCore.SPOT_MAX_FORWARD_M)
        }
    }

    @Test
    fun onlyAPropBetweenTheUserAndThePanels_blocksThem() {
        val pine = requireNotNull(catalog.asset("pine_tree"))
        fun blocks(p: PropPlacement) = RoomPlanner.blocksPanels(p, pine, nominal, PANEL_HALF_WIDTH_M)
        assertTrue("in front of the screen", blocks(place(TheaterSlot.LEFT_FLANK, room = RoomSpot(0f, 0.8f))))
        assertTrue("half across the console's edge", blocks(place(TheaterSlot.LEFT_FLANK, room = RoomSpot(0.9f, 0.5f))))
        assertFalse("beside the screen", blocks(place(TheaterSlot.LEFT_FLANK)))
        assertFalse("behind the window plane", blocks(place(TheaterSlot.LEFT_FLANK, room = RoomSpot(0f, -0.8f))))
        assertFalse("beside the user", blocks(place(TheaterSlot.RIGHT_FRONT)))
    }

    private companion object {
        /** 0.0008 m/dp (the emulator's) × 2.5, the room size. */
        const val HEIGHT_SCALE_M = 0.002f

        /** The screen's and console's half-width: 800 dp at 0.0008 m/dp. */
        const val PANEL_HALF_WIDTH_M = 0.64f
    }
}
