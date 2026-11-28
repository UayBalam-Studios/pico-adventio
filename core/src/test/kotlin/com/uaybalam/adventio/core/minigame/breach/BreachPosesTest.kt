package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/** Hold the Gate's looks from the game's state (2026-11-27): the prototype's motions, offsets from the barred gate. */
class BreachPosesTest {
    private val knock = BreachKnock(topBoltM = 0.18f, drawbarM = 0.36f, crankDeg = 194.8f, floorM = 0.18f, floorDeg = 90f, pinRiseM = listOf(0f, 0.036f, 0.075f))
    private val quiet = BreachRules(firstHitS = 1000f, axeFromS = 1000f)

    @Test
    fun aNewRound_isTheBarredGate() {
        val pose = BreachPoses.of(BreachDriver(rules = quiet).state, knock)
        assertEquals(0f, pose.leafLDeg, 0f)
        assertEquals(0f, pose.topBoltM + pose.drawbarM + pose.crankDeg + pose.floorLM + pose.floorRM, 0f)
        assertTrue(pose.pins.values.all { it == 0f })
        assertTrue(pose.panels.values.all { it.crack == 0 && it.hole == 0f && it.board == null && it.axe == null })
        assertTrue(pose.beacons.isEmpty())
        assertNull(pose.hammer)
    }

    @Test
    fun aKnockedLock_movesOutOverItsTime_andBackWhenMended() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.DRAWBAR), BreachInput.Hit(BreachTarget.FLOOR_L))
        assertEquals(0f, BreachPoses.of(run.state, knock).drawbarM, 1e-6f)
        run.run(BreachConfigCore.DRAWBAR_MOVE_S + 0.02f)
        val out = BreachPoses.of(run.state, knock)
        assertEquals(knock.drawbarM, out.drawbarM, 1e-4f)
        assertEquals(knock.crankDeg, out.crankDeg, 1e-2f)
        assertEquals(knock.floorM, out.floorLM, 1e-4f)
        assertEquals(-knock.floorDeg, out.floorLDeg, 1e-2f)
        run.input(BreachInput.Fix(BreachTarget.DRAWBAR)).run(BreachConfigCore.DRAWBAR_MOVE_S + 0.02f)
        assertEquals(0f, BreachPoses.of(run.state, knock).drawbarM, 1e-4f)
    }

    @Test
    fun aLooseLowerPin_risesByLevel_andAnUpperOneDrops() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.HINGE_RL)).run(0.3f)
        assertEquals(0.036f, BreachPoses.of(run.state, knock).pins.getValue(BreachTarget.HINGE_RL), 1e-4f)
        run.input(BreachInput.Hit(BreachTarget.HINGE_RL)).run(0.3f)
        assertEquals(0.075f, BreachPoses.of(run.state, knock).pins.getValue(BreachTarget.HINGE_RL), 1e-4f)
        // The arch leaves no room above the upper knuckles, so their pins drop out of the bottom instead.
        run.input(BreachInput.Hit(BreachTarget.HINGE_RU)).run(0.3f)
        assertEquals(-0.036f, BreachPoses.of(run.state, knock).pins.getValue(BreachTarget.HINGE_RU), 1e-4f)
    }

    @Test
    fun theLeaves_springAfterABlow_andSettle() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Ram).run(0.01f)
        val jolt = BreachPoses.of(run.state, knock)
        assertTrue(jolt.leafLDeg < 0f && jolt.leafRDeg > 0f)
        assertTrue(abs(jolt.leafRDeg) <= BreachConfigCore.JOLT_DEG)
        run.run(1.5f)
        val settled = BreachPoses.of(run.state, knock)
        assertEquals(0f, settled.leafLDeg, 1e-3f)
        assertEquals(0f, settled.leafRDeg, 1e-3f)
    }

    @Test
    fun brokenPlanks_showCracks_aHole_andAnAxe() {
        val run = BreachDriver(rules = quiet)
        repeat(3) { run.input(BreachInput.Hit(BreachTarget.PANEL_L2)) }
        val panel = BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_L2)
        assertEquals(3, panel.crack)
        assertEquals(1f, panel.hole, 0f)
        assertNotNull(panel.axe)
        val axe = panel.axe!!
        assertTrue(axe.thrust in 0f..1f)
        assertEquals(BreachConfigCore.AXE_YAW_DEG, abs(axe.yawDeg), 0f)
    }

    @Test
    fun aBoard_dropsOn_thenItsNailsGoIn_andABrokenOneFalls() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.PANEL_R1), BreachInput.Fix(BreachTarget.PANEL_R1))
        val dropping = BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_R1).board!!
        assertEquals(BreachConfigCore.BOARD_DROP_M, dropping.dropM, 1e-4f)
        assertEquals(0, dropping.nails)
        assertTrue(abs(dropping.tiltDeg) <= BreachConfigCore.BOARD_TILT_DEG)
        run.run(0.6f)
        val nailed = BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_R1).board!!
        assertEquals(0f, nailed.dropM, 1e-4f)
        assertEquals(BreachConfigCore.NAILS, nailed.nails)
        run.input(BreachInput.Hit(BreachTarget.PANEL_R1)).run(0.1f)
        val broken = BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_R1)
        assertNull(broken.board)
        val falling = broken.falling!!
        assertEquals(nailed.tiltDeg, falling.tiltDeg, 0f)
        assertTrue(falling.fallen > 0f)
        run.run(BreachConfigCore.BOARD_BREAK_S)
        assertNull(BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_R1).falling)
    }

    @Test
    fun theBreach_growsItsHole() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.PANEL_L4), BreachInput.Integrity(0.01f)).run(0.1f)
        val panel = BreachPoses.of(run.state, knock).panels.getValue(BreachTarget.PANEL_L4)
        assertEquals(BreachConfigCore.BREACH_HOLE_SCALE, panel.hole, 0f)
        assertEquals(3, panel.crack)
    }

    @Test
    fun beacons_markTheDamage_pulsingUnderThreeHertz() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.PANEL_L1), BreachInput.Hit(BreachTarget.TOP_BOLT))
        val beacons = BreachPoses.of(run.state, knock).beacons
        assertEquals(setOf(BreachTarget.PANEL_L1, BreachTarget.TOP_BOLT), beacons.keys)
        assertEquals(1, beacons.getValue(BreachTarget.PANEL_L1).severity)
        assertEquals(2, beacons.getValue(BreachTarget.TOP_BOLT).severity)
        assertTrue((1..3).all { BreachPoses.pulseRate(it) / (2 * PI) < 3.0 })
        assertTrue(beacons.values.all { it.opacity in 0.35f..0.7f })
    }

    @Test
    fun theHammer_swingsWhileADamagedPartIsHeld() {
        val run = BreachDriver(rules = quiet).input(BreachInput.Hit(BreachTarget.HINGE_LL), BreachInput.Press(BreachTarget.HINGE_LL, true)).run(0.1f)
        val hammer = BreachPoses.of(run.state, knock).hammer!!
        assertEquals(BreachTarget.HINGE_LL, hammer.target)
        assertTrue(hammer.swingDeg in 0f..BreachConfigCore.HAMMER_SWING_DEG)
        assertEquals(0f, BreachPoses.lift(1f), 1e-6f)
        assertEquals(1f, BreachPoses.lift(BreachConfigCore.HAMMER_LIFT_SHARE), 1e-6f)
    }
}
