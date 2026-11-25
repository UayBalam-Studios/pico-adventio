package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Where the ballista stands, and that Rukul's head can be hit from every spot within the carriage's limits (2026-11-23). */
class BallistaStagingTest {
    private fun assertVec(
        expected: Vec3,
        actual: Vec3,
        delta: Float = 1e-4f,
    ) {
        assertEquals("x", expected.x, actual.x, delta)
        assertEquals("y", expected.y, actual.y, delta)
        assertEquals("z", expected.z, actual.z, delta)
    }

    @Test
    fun itStandsAhead_pointingAtTheWindow() {
        val range = BallistaStaging.place(RoomPlanner.fallbackPose("test"), Vec3(0f, 1.645f, 0f))
        assertVec(Vec3(0f, 0f, -BallistaConfigCore.AHEAD_M), range.origin)
        assertVec(Vec3(1f, 0f, 0f), range.right)
        assertVec(Vec3(0f, 0f, 1f), range.back)
        assertVec(Vec3(0f, 1.645f, BallistaConfigCore.AHEAD_M), range.eye)
        assertEquals(BallistaStaging.HEAD_HMD, range.head)
        // The middle spot, straight downrange beyond where the window stood.
        val middle = range.toStage(BallistaStaging.spot(BallistaStaging.MIDDLE))
        assertVec(Vec3(0f, BallistaConfigCore.SPOT_HEIGHT_M + BallistaConfigCore.MIDDLE_LIFT_M, -BallistaConfigCore.AHEAD_M - BallistaConfigCore.SPOT_DISTANCE_M), middle)
        assertEquals(0f, range.yawToStage(0f), 1e-4f)
    }

    @Test
    fun aWindowToTheSide_turnsTheRange() {
        // A window 2 m to the user's right, facing them.
        val window = TheaterPose(Vec3(2f, 1.7f, 0f), Vec3(0f, 0f, 1f), Vec3(-1f, 0f, 0f), RoomPlanner.SOURCE_WINDOW)
        val range = BallistaStaging.place(window, Vec3(0f, 1.6f, 0f))
        assertVec(Vec3(BallistaConfigCore.AHEAD_M, 0f, 0f), range.origin)
        assertVec(Vec3(0f, 0f, 1f), range.right)
        assertVec(Vec3(-1f, 0f, 0f), range.back)
        // Facing the player (range yaw 0) is facing −x in the Stage.
        assertEquals(-90f, range.yawToStage(0f), 1e-3f)
    }

    @Test
    fun withoutAHeadPose_orTooCloseToTheWindow() {
        val fallback = BallistaStaging.place(RoomPlanner.fallbackPose("test"), null)
        assertEquals(BallistaStaging.HEAD_ORIGIN, fallback.head)
        assertEquals(BallistaConfigCore.FALLBACK_EYE_HEIGHT_M, fallback.eye.y, 1e-6f)
        // Standing at the window: along its facing, away from it.
        val window = RoomPlanner.fallbackPose("test")
        val close = BallistaStaging.place(window, Vec3(window.center.x, 1.6f, window.center.z + 0.1f))
        assertVec(Vec3(0f, 0f, 1f), close.back)
    }

    @Test
    fun heFacesThePlayer_fromEverySpot() {
        val eye = Vec3(0f, 1.645f, BallistaConfigCore.AHEAD_M)
        assertEquals(0f, BallistaStaging.facing(BallistaStaging.spot(BallistaStaging.MIDDLE), eye), 1e-3f)
        assertTrue("the left spot turns him toward +x", BallistaStaging.facing(BallistaStaging.spot(BallistaStaging.LEFT), eye) > 0f)
        assertTrue(BallistaStaging.facing(BallistaStaging.spot(BallistaStaging.RIGHT), eye) < 0f)
    }

    /**
     * Every spot's head, at the top and bottom of his bob, standing or seated: an aim within the limits whose bolt passes
     * through it.
     */
    @Test
    fun hisHead_isReachableFromEverySpot() {
        val rig = BallistaRig.DEFAULT
        for (eyeHeight in listOf(1.645f, 1.2f)) {
            val eye = Vec3(0f, eyeHeight, BallistaConfigCore.AHEAD_M)
            for (spot in 0 until BallistaStaging.SPOTS) {
                for (timeS in listOf(BallistaConfigCore.BOB_PERIOD_S / 4f, 3f * BallistaConfigCore.BOB_PERIOD_S / 4f)) {
                    val rukul = Rukul(spot = spot, from = spot, moveAtS = 99f, attackAtS = 99f)
                    val pose = RukulBrain.pose(rukul, timeS, eye)
                    val head = HitTrack.DEFAULT.spheres(pose).first { it.part == HitPart.HEAD }
                    val label = "eyes $eyeHeight, ${BallistaStaging.spotName(spot)}, t $timeS"
                    val found = BallistaGame.aimAtPoint(head.center, rig)
                    assertNotNull(label, found)
                    val aim = found!!
                    assertTrue(label, aim.withinLimits)
                    assertTrue("$label: margin in yaw", abs(aim.yawDeg) < BallistaConfigCore.YAW_LIMIT_DEG - 2f)
                    assertTrue("$label: margin in pitch", aim.pitchDeg < BallistaConfigCore.PITCH_MAX_DEG - 2f && aim.pitchDeg > BallistaConfigCore.PITCH_MIN_DEG + 2f)
                    assertTrue("$label: the bolt passes through", passesThrough(aim, rig, head))
                }
            }
        }
    }

    @Test
    fun aBoltsTurn_pointsItsTip_andKeepsItsTopVaneUp() {
        val grooveAtRest = Vec3(0f, kotlin.math.sin(Math.toRadians(BallistaConfigCore.PITCH_REST_DEG.toDouble())).toFloat(), -kotlin.math.cos(Math.toRadians(BallistaConfigCore.PITCH_REST_DEG.toDouble())).toFloat())
        val directions = listOf(grooveAtRest, Vec3(0f, 0f, -1f), Vec3(0.3f, -0.2f, -0.9f), Vec3(-0.5f, 0.4f, -0.7f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0.2f, -0.95f, 0.1f))
        for (dir in directions) {
            val q = Flight.upright(dir)
            assertEquals("$dir: a unit turn", 1f, q.sumOf { (it * it).toDouble() }.toFloat(), 1e-4f)
            assertVec(dir * (1f / dir.length()), turned(q, Vec3(0f, 0f, 1f)), 1e-4f)
            assertEquals("$dir: no roll, its side stays level", 0f, turned(q, Vec3(1f, 0f, 0f)).y, 1e-4f)
            assertTrue("$dir: its top vane up", turned(q, Vec3(0f, 1f, 0f)).y >= -1e-4f)
        }
        // Loaded, it lies along the groove with its top vane straight up in the carriage (fireTurn would roll it under).
        val loaded = turned(Flight.upright(grooveAtRest), Vec3(0f, 1f, 0f))
        assertTrue(loaded.y > 0.98f)
        val rolled = com.uaybalam.adventio.core.creature.CreatureStaging.fireTurn(listOf(grooveAtRest.x, grooveAtRest.y, grooveAtRest.z))
        assertTrue(turned(rolled, Vec3(0f, 1f, 0f)).y < 0f)
    }

    @Test
    fun aFireballsBurst_bloomsAwayFromTheEyes() {
        val eye = Vec3(0f, 1.65f, 1.75f)
        val points = listOf(Vec3(0f, 1.7f, 1.15f), Vec3(0.3f, 1.9f, 1.2f), Vec3(-0.4f, 1.5f, 1.3f), Vec3(0f, 1.65f, 2.35f))
        for (at in points) {
            val q = BallistaStaging.burstTurn(eye, at)
            val away = at - eye
            // Its cone's axis (+z) runs from the eye through the burst, so every flame moves off away from the player.
            assertVec(away * (1f / away.length()), turned(q, Vec3(0f, 0f, 1f)), 1e-4f)
            assertTrue("$at: in front of the eye", turned(q, Vec3(0f, 0f, 1f)).dot(away) > 0f)
        }
    }

    @Test
    fun theTriggerPull_snapsBack_thenSettles() {
        assertEquals(0f, TriggerPull.angleDeg(-1f), 0f)
        assertEquals(0f, TriggerPull.angleDeg(0f), 0f)
        assertEquals("pulled all the way", BallistaConfigCore.TRIGGER_PULL_DEG, TriggerPull.angleDeg(BallistaConfigCore.TRIGGER_PULL_S), 1e-3f)
        val halfBack = TriggerPull.angleDeg(BallistaConfigCore.TRIGGER_PULL_S + BallistaConfigCore.TRIGGER_RETURN_S / 2f)
        assertEquals("halfway back", BallistaConfigCore.TRIGGER_PULL_DEG / 2f, halfBack, 1e-3f)
        assertEquals("at rest again", 0f, TriggerPull.angleDeg(BallistaConfigCore.TRIGGER_PULL_S + BallistaConfigCore.TRIGGER_RETURN_S), 0f)
        assertEquals(0f, TriggerPull.angleDeg(5f), 0f)
    }

    /** [v] turned by the quaternion [q] (x, y, z, w). */
    private fun turned(
        q: List<Float>,
        v: Vec3,
    ): Vec3 {
        val (x, y, z, w) = q
        val tx = 2f * (y * v.z - z * v.y)
        val ty = 2f * (z * v.x - x * v.z)
        val tz = 2f * (x * v.y - y * v.x)
        return Vec3(v.x + w * tx + (y * tz - z * ty), v.y + w * ty + (z * tx - x * tz), v.z + w * tz + (x * ty - y * tx))
    }

    private fun passesThrough(
        aim: Aim,
        rig: BallistaRig,
        sphere: HitSphere,
    ): Boolean {
        val start = rig.muzzleAt(aim)
        val velocity = aim.direction * BallistaConfigCore.BOLT_SPEED_MPS
        var t = 0f
        while (t < BallistaConfigCore.BOLT_LIFE_S) {
            val a = Flight.at(start, velocity, t)
            val b = Flight.at(start, velocity, t + BallistaConfigCore.SUBSTEP_S)
            if ((Flight.closest(a, b, sphere.center) - sphere.center).length() <= sphere.radius * 0.25f) return true
            t += BallistaConfigCore.SUBSTEP_S
        }
        return false
    }
}
