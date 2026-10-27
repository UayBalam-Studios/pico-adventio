package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomConfigCore
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * The theater window's pose in the room (branch room-stage-props, 2026-10-26), from its center and the points 1 m along
 * its +x and +z axes in Stage meters, as the app measures them: a believable pose, or the fallback with a reason.
 */
class TheaterPoseTest {
    private val center = Vec3(0f, 1.59f, -1.75f)

    private fun pose(
        center: Vec3 = this.center,
        plusX: Vec3 = Vec3(center.x + 1f, center.y, center.z),
        plusZ: Vec3 = Vec3(center.x, center.y, center.z + 1f),
    ): TheaterPose = RoomPlanner.theaterPose(center, plusX, plusZ)

    private fun assertVec(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(expected.x, actual.x, 1e-4f)
        assertEquals(expected.y, actual.y, 1e-4f)
        assertEquals(expected.z, actual.z, 1e-4f)
    }

    private fun assertFallback(
        reason: String,
        pose: TheaterPose,
    ) {
        assertEquals(RoomPlanner.SOURCE_FALLBACK, pose.source)
        assertEquals(reason, pose.reason)
    }

    @Test
    fun aWindowStraightAhead_isMeasured() {
        // The emulator's reading (docs/evidence/room-props/spike).
        val p = pose()
        assertEquals(RoomPlanner.SOURCE_WINDOW, p.source)
        assertVec(center, p.center)
        assertVec(Vec3(1f, 0f, 0f), p.right)
        assertVec(Vec3(0f, 0f, 1f), p.facing)
    }

    @Test
    fun aWindowTiltedBack_stillFacesTheUserOnTheFloor() {
        val tilt = Math.toRadians(20.0)
        val p = pose(plusZ = Vec3(center.x, center.y + sin(tilt).toFloat(), center.z + cos(tilt).toFloat()))
        assertEquals(RoomPlanner.SOURCE_WINDOW, p.source)
        assertVec(Vec3(0f, 0f, 1f), p.facing)
    }

    @Test
    fun aMeasurementThatCantBeRight_fallsBackWithItsReason() {
        assertFallback("nan", pose(center = Vec3(Float.NaN, 1.59f, -1.75f)))
        assertFallback("scale", pose(plusX = Vec3(3f, center.y, center.z)))
        assertFallback("tilt", pose(plusX = Vec3(0.3f, center.y + 0.954f, center.z)))
        assertFallback("mirrored", pose(plusZ = Vec3(center.x, center.y, center.z - 1f)))
        assertFallback("distance", pose(center = Vec3(0f, 1.59f, -0.3f)))
        assertFallback("distance", pose(center = Vec3(0f, 1.59f, -7f)))
        assertFallback("height", pose(center = Vec3(0f, 3.5f, -1.75f)))
        assertFallback("height", pose(center = Vec3(0f, 0.1f, -1.75f)))
        // Turned half round: its right is −x and it faces away from the user.
        assertFallback("facing", pose(plusX = Vec3(-1f, center.y, center.z), plusZ = Vec3(0f, center.y, center.z - 1f)))
    }

    @Test
    fun theFallback_isPicosUsualWindow() {
        val p = RoomPlanner.fallbackPose("test")
        assertVec(Vec3(0f, RoomConfigCore.FALLBACK_HEIGHT_M, -RoomConfigCore.FALLBACK_DISTANCE_M), p.center)
        assertVec(Vec3(1f, 0f, 0f), p.right)
        assertVec(Vec3(0f, 0f, 1f), p.facing)
    }
}
