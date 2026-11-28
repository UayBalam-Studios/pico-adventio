package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The gate's pose from the game's state (the prototype's START and its tweens): open at the start, at rest once barred,
 * and the keys' tray and flight.
 */
class GatePosesTest {
    private val rig = GateRig.DEFAULT
    private val eye = Vec3(0f, 1.6f, GateConfigCore.GATE_AHEAD_M)
    private val setup = GateSetup(eye, rig)

    @Test
    fun theStart_isThePrototypes() {
        val pose = GatePoses.of(GateGame.start(1L), setup)
        assertEquals(-rig.leafOpenDeg, pose.leafLDeg, 1e-4f)
        assertEquals(rig.leafOpenDeg, pose.leafRDeg, 1e-4f)
        assertEquals(rig.haspOpenDeg, pose.haspUDeg, 0f)
        assertEquals(rig.haspOpenDeg, pose.haspLDeg, 0f)
        assertEquals(-rig.latchDropM, pose.bodyUM, 0f)
        assertEquals(-rig.latchDropM, pose.bodyLM, 0f)
        assertEquals(rig.floorRaiseM to -rig.boltTurnDeg, pose.floorLM to pose.floorLDeg)
        assertEquals(rig.floorRaiseM to rig.boltTurnDeg, pose.floorRM to pose.floorRDeg)
        assertEquals(0f, pose.topBoltM, 0f)
        assertEquals(0f, pose.drawbarM, 0f)
        assertTrue(pose.keys.isEmpty())
        assertEquals(listOf(GatePart.WINDLASS), pose.beacons)
    }

    @Test
    fun aBarredGate_standsAtRest() {
        val run = GateDriver().toFloor().input(GateInput.Pinch(GatePart.FLOOR_LEFT)).run(GateMotion.DROP_BOLT.seconds + 0.05f)
        run.input(GateInput.Pinch(GatePart.FLOOR_RIGHT)).run(GateMotion.DROP_BOLT.seconds + 0.05f)
        val pose = GatePoses.of(run.state, setup)
        assertEquals(0f, pose.leafLDeg, 1e-4f)
        assertEquals(0f, pose.leafRDeg, 1e-4f)
        assertEquals(rig.topBoltM, pose.topBoltM, 1e-5f)
        assertEquals(rig.drawbarM, pose.drawbarM, 1e-5f)
        assertEquals(0f, pose.haspUDeg, 0f)
        assertEquals(0f, pose.bodyUM, 0f)
        assertEquals(0f, pose.bodyLM, 0f)
        assertEquals(0f to 0f, pose.floorLM to pose.floorLDeg)
        assertEquals(0f to 0f, pose.floorRM to pose.floorRDeg)
        assertEquals(GateConfigCore.CRANK_SIGN * GateConfigCore.CRANK_TURNS * 360f, pose.crankDeg, 1e-3f)
        assertEquals(GateConfigCore.DRUM_SIGN * GateConfigCore.WIND_TURNS * 360f, pose.drumDeg, 1e-3f)
        assertTrue(pose.beacons.isEmpty())
    }

    @Test
    fun winding_closesTheLeavesSmoothly() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, true))
        var last = GatePoses.of(run.state, setup).leafRDeg
        repeat(8) {
            run.run(0.5f)
            val now = GatePoses.of(run.state, setup).leafRDeg
            assertTrue("$now after $last", now <= last + 1e-4f)
            last = now
        }
        assertEquals(0f, last, 1e-3f)
    }

    @Test
    fun theTray_laysTheKeysLeftToRight_inFrontOfTheLock() {
        val run = GateDriver().wind().slideBolt().openTray(GatePart.PAD_UPPER)
        val tray = requireNotNull(run.state.tray)
        val pose = GatePoses.of(run.state, setup)
        assertEquals(KeySymbol.entries.size, pose.keys.size)
        val xs = tray.order.map { requireNotNull(pose.keys[it]).at.x }
        assertEquals(xs.sorted(), xs)
        val center = GateStaging.trayCenter(eye, rig.upperKeyhole, rig.keyHeightM)
        for (k in pose.keys.values) {
            assertEquals(center.z, k.at.z, 1e-5f)
            assertTrue(abs(k.at.y - center.y) <= GateConfigCore.TRAY_BOB_M + 1e-5f)
            assertEquals(1f, k.scale, 0f)
        }
        // The tray stands TRAY_OUT_M in front of the keyhole (the human's note, 2026-11-25: closer to the door), on the
        // line to the eyes, so ahead of them and below them.
        val hole = rig.upperKeyhole
        val fromLock = Vec3(center.x - hole.x, center.y + rig.keyHeightM / 2f - hole.y, center.z - hole.z)
        assertEquals(GateConfigCore.TRAY_OUT_M, sqrt(fromLock.x * fromLock.x + fromLock.y * fromLock.y + fromLock.z * fromLock.z), 1e-4f)
        assertTrue(center.z > hole.z && center.z < eye.z && center.y < eye.y)
    }

    /** 2026-11-25: by the lower padlock the tray stands low; for low eyes its keys would rise from below the floor. */
    @Test
    fun byTheLowerPadlock_theKeysNeverRiseThroughTheFloor() {
        val low = GateSetup(Vec3(0f, 1.1f, GateConfigCore.GATE_AHEAD_M), rig)
        val home = GateStaging.traySlot(low.eye, rig.lowerKeyhole, 0, rig.keyHeightM)
        assertTrue("the tray stands ${home.y} m up, less than the keys rise", home.y < GateConfigCore.TRAY_RISE_M)
        val run = GateDriver().wind().slideBolt().lock(GatePart.PAD_UPPER).crank().input(GateInput.Pinch(GatePart.PAD_LOWER))
        var lowest = Float.MAX_VALUE
        var seen = 0
        repeat(60) {
            run.run(0.05f)
            for (k in GatePoses.of(run.state, low).keys.values) {
                lowest = minOf(lowest, k.at.y)
                seen++
            }
        }
        assertTrue("no key was in the tray", seen > 0)
        assertTrue("a key's tip went down to $lowest m", lowest >= -GateConfigCore.TRAY_BOB_M - 1e-5f)
        // Risen, they stand in the tray.
        for (k in GatePoses.of(run.state, low).keys.values) assertTrue(abs(k.at.y - home.y) <= GateConfigCore.TRAY_BOB_M + 1e-5f)
    }

    /** 2026-11-25, the emulator: a key's bow hid the padlock's symbol. The line to each keyhole passes between the keys. */
    @Test
    fun theLineToTheKeyhole_passesBetweenTheKeys() {
        for (lock in listOf(GatePart.PAD_UPPER, GatePart.PAD_LOWER)) {
            val hole = rig.keyhole(lock)
            val center = GateStaging.trayCenter(eye, hole, rig.keyHeightM)
            // Where the line from the eyes to the keyhole crosses the tray's depth.
            val u = (center.z - eye.z) / (hole.z - eye.z)
            val cross = Vec3(eye.x + (hole.x - eye.x) * u, eye.y + (hole.y - eye.y) * u, center.z)
            assertTrue("$lock: the line crosses at ${cross.y}, the keys stand ${center.y} to ${center.y + rig.keyHeightM}", cross.y > center.y && cross.y < center.y + rig.keyHeightM)
            val halfKey = KEY_HALF_WIDTH_M
            for (slot in KeySymbol.entries.indices) {
                val at = GateStaging.traySlot(eye, hole, slot, rig.keyHeightM)
                assertTrue("$lock: slot $slot at ${at.x} covers the line at ${cross.x}", abs(at.x - cross.x) > halfKey)
            }
        }
    }

    @Test
    fun theRightKey_fliesIntoTheKeyhole_turns_andFades() {
        val run = GateDriver().wind().slideBolt().openTray(GatePart.PAD_UPPER).input(GateInput.PickKey(KeySymbol.MOON))
        val hole = rig.upperKeyhole
        run.run(GateConfigCore.KEY_FLY_S + GateConfigCore.KEY_IN_S + 0.01f)
        val inside = requireNotNull(GatePoses.of(run.state, setup).keys[KeySymbol.MOON])
        assertEquals(hole.x, inside.at.x, 1e-4f)
        assertEquals(hole.y - rig.latchDropM, inside.at.y, 1e-4f)
        assertEquals(hole.z - rig.keyInM, inside.at.z, 1e-4f)
        assertEquals(rig.keyLockScale, inside.scale, 1e-5f)
        // Bow out: the key's +y (blade to bow) points at the player.
        val up = inside.turn.rotate(Vec3(0f, 1f, 0f))
        assertTrue("bow along $up", up.z > 0.99f)
        // The other keys have sunk away.
        assertEquals(setOf(KeySymbol.MOON), GatePoses.of(run.state, setup).keys.keys)
        // 0.02 s before the motion ends (0.01 s were run past the key going in).
        run.run(GateMotion.INSERT_KEY.seconds - GateConfigCore.KEY_FLY_S - GateConfigCore.KEY_IN_S - 0.03f)
        val leaving = requireNotNull(GatePoses.of(run.state, setup).keys[KeySymbol.MOON])
        assertTrue(leaving.opacity < 0.2f)
        assertTrue(leaving.at.z > hole.z)
    }

    @Test
    fun theFallenGate_burstsOpen() {
        val run = GateDriver().wind().run(GateConfigCore.TIME_S)
        val falling = GatePoses.of(run.state, setup)
        assertTrue(falling.leafRDeg > 0f)
        run.run(GateConfigCore.BREACH_S + 0.05f)
        val fallen = GatePoses.of(run.state, setup)
        assertEquals(rig.leafOpenDeg, fallen.leafRDeg, 1e-3f)
        assertEquals(0f, fallen.topBoltM, 0f)
    }

    private companion object {
        /** Half a key's width at its bow (gate.json's key targets: 0.067 m). */
        const val KEY_HALF_WIDTH_M = 0.034f
    }

    @Test
    fun theBeacons_pulseSlowly() {
        val period = 2f * Math.PI.toFloat() / GateConfigCore.BEACON_PULSE_RATE
        // PRD SP-09: nothing flashes faster than 3 Hz.
        assertTrue(1f / period < 3f)
    }

    /** A HUD straight ahead isn't turned; one off to the side turns its face to the eyes, its width across the line to them. */
    @Test
    fun aHud_facesTheEyes() {
        val ahead = Vec3(0f, 1.35f, 1f)
        assertEquals(0f, GateStaging.hudYawDeg(eye, ahead), 1e-4f)
        val straight = GateStaging.hudCorners(eye, ahead, 0.25f, 0.2f, 2f)
        listOf(-0.5f, 0.5f, 0.5f, -0.5f).zip(straight).forEach { (x, c) -> assertEquals(x, c.x, 1e-5f) }
        listOf(0.95f, 0.95f, 1.75f, 1.75f).zip(straight).forEach { (y, c) -> assertEquals(y, c.y, 1e-5f) }
        straight.forEach { assertEquals(1f, it.z, 1e-6f) }

        val side = Vec3(GateConfigCore.HUD_X_M, GateConfigCore.HUD_Y_M, GateConfigCore.HUD_Z_M)
        val (leftBottom, rightBottom) = GateStaging.hudCorners(eye, side, 0.25f, 0.2f, 2f)
        val across = Vec3(rightBottom.x - leftBottom.x, 0f, rightBottom.z - leftBottom.z)
        val toEye = Vec3(eye.x - side.x, 0f, eye.z - side.z)
        assertEquals(1f, sqrt(across.x * across.x + across.z * across.z), 1e-5f)
        assertEquals(0f, across.x * toEye.x + across.z * toEye.z, 1e-5f)
        // Its left edge (as the player sees it) is the one nearer the gate's middle.
        assertTrue(leftBottom.x < rightBottom.x)
    }

    /** The line from the eyes through a point meets the gate's plane twice as far out when the point is halfway there. */
    @Test
    fun onGatePlane_projectsFromTheEyes() {
        val halfway = Vec3(1f, 1.2f, eye.z / 2f)
        val seen = requireNotNull(GateStaging.onGatePlane(eye, halfway))
        assertEquals(2f, seen.x, 1e-5f)
        assertEquals(eye.y + 2f * (halfway.y - eye.y), seen.y, 1e-5f)
        assertEquals(0f, seen.z, 0f)
        assertEquals(null, GateStaging.onGatePlane(eye, Vec3(0f, 1f, -0.5f)))
        assertEquals(null, GateStaging.onGatePlane(eye, Vec3(0f, 1f, eye.z + 0.5f)))
    }
}
