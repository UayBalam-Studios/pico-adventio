package com.uaybalam.adventio.core.creature

import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.content.StoryCreature
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.RunDriver
import com.uaybalam.adventio.core.run.RunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/** Rukul in the room (2026-10-29): what he does in each phase, how pause and Reduce Motion hold him, and where he stands. */
class CreatureTest {
    private val rukul = StoryCreature("rukul", fallOn = listOf("s3-a"), breatheOn = listOf("s1-c", "s2-a", "s3-c"))

    private fun act(
        phase: RunPhase,
        vararg chosen: String,
    ) = CreatureMoments.act(phase, chosen.toList(), rukul)

    @Test
    fun heRoams_whileTheStoryPlays() {
        listOf(RunPhase.Idle, RunPhase.Intro, RunPhase.Present(0), RunPhase.Choose(1), RunPhase.Flip(1, "s2-b")).forEach {
            assertEquals(it.label, CreatureAct.ROAM, act(it, "s1-a"))
        }
        assertEquals(CreatureAct.ROAM, act(RunPhase.Safe(0, "s1-a"), "s1-a"))
        assertEquals(CreatureAct.ROAM, act(RunPhase.Won, "s1-a", "s2-b"))
    }

    /** A creature that arrives in the prelude (Rukul's Wrath, 2026-11-25) isn't there for the intro, the gate or a gate loss. */
    @Test
    fun beforeHeArrives_heIsntThere() {
        val late = rukul.copy(arrives = "prelude")
        val before = listOf(RunPhase.Idle, RunPhase.Intro, RunPhase.Gate, RunPhase.Danger(null, "gate"), RunPhase.Lost(null, "gate"))
        before.forEach { assertEquals(it.label, CreatureAct.NONE, CreatureMoments.act(it, emptyList(), late)) }
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Prelude, emptyList(), late))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Present(0), emptyList(), late))
        // One arriving in scene 2 waits through scene 1.
        val later = rukul.copy(arrives = "s2")
        assertEquals(CreatureAct.NONE, CreatureMoments.act(RunPhase.Choose(0), emptyList(), later))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Present(1), listOf("s1-a"), later))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Won, listOf("s1-a", "s2-b"), later))
        // By default he's there from the intro, as before.
        assertEquals(CreatureAct.ROAM, act(RunPhase.Gate))
    }

    @Test
    fun aLosingPickInBreatheOn_breathesFire_thenHovers() {
        assertEquals(CreatureAct.BREATH, act(RunPhase.Danger(0, "s1-c"), "s1-c"))
        assertEquals(CreatureAct.HOVER, act(RunPhase.Lost(0, "s1-c"), "s1-c"))
    }

    /** GUARD's catch (2026-11-28) comes at the flip, before any DANGER: a caught pick in `breatheOn` never brings him in. */
    @Test
    fun aCaughtPickInBreatheOn_neverBringsHimIn() {
        assertEquals(CreatureAct.ROAM, act(RunPhase.Rescue(0, "s1-c"), "s1-c"))
        assertEquals(CreatureAct.ROAM, act(RunPhase.Choose(0, again = true)))
        assertEquals(CreatureAct.ROAM, act(RunPhase.Flip(0, "s1-a"), "s1-a"))
    }

    @Test
    fun aLosingPickNotInBreatheOn_leavesHimRoaming() {
        val calm = rukul.copy(breatheOn = listOf("s3-c"))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Danger(0, "s1-c"), listOf("s1-c"), calm))
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Lost(0, "s1-c"), listOf("s1-c"), calm))
    }

    @Test
    fun theWinningShot_dropsHim_andHeStaysDown() {
        assertEquals(CreatureAct.FALL, act(RunPhase.Safe(2, "s3-a"), "s1-a", "s2-b", "s3-a"))
        assertEquals(CreatureAct.DOWN, act(RunPhase.Epilogue, "s1-a", "s2-b", "s3-a"))
        assertEquals(CreatureAct.DOWN, act(RunPhase.Won, "s1-a", "s2-b", "s3-a"))
    }

    @Test
    fun theFlip_ofTheWinningShot_keepsHimFlying_untilItsOutcome() {
        // The engine records the pick as it enters FLIP: the flip still shows him in the air.
        assertEquals(CreatureAct.ROAM, act(RunPhase.Flip(2, "s3-a"), "s1-a", "s2-b", "s3-a"))
    }

    @Test
    fun aRealRun_dropsHimAtTheOutcome_notAtTheFlip() {
        // The Sunlit Grove fixture: s1-a is safe, s1-b losing.
        val creature = StoryCreature("rukul", fallOn = listOf("s1-a"), breatheOn = listOf("s1-b"))
        val run = RunDriver().toFirstChoice()
        fun now() = CreatureMoments.act(run.phase, run.state.chosen.values, creature)
        run.choose("s1-a")
        assertEquals(RunPhase.Flip(0, "s1-a"), run.phase)
        assertEquals(CreatureAct.ROAM, now())
        run.elapse()
        assertEquals(RunPhase.Safe(0, "s1-a"), run.phase)
        assertEquals(CreatureAct.FALL, now())
        run.toNextChoice().choose("s2-a")
        assertEquals(CreatureAct.DOWN, now())
    }

    @Test
    fun theMinigame_directsHim_whileTheRunWaitsOnIt() {
        assertEquals(CreatureAct.DIRECTED, CreatureMoments.act(RunPhase.Choose(2), listOf("s1-a", "s2-b"), rukul, MinigameCreature.RUNNING))
        // Anywhere else (a pick came while it ran) the run's moment wins.
        assertEquals(CreatureAct.ROAM, CreatureMoments.act(RunPhase.Flip(2, "s3-c"), listOf("s3-c"), rukul, MinigameCreature.RUNNING))
        assertEquals(CreatureAct.NONE, CreatureMoments.act(RunPhase.Abandoned("user"), emptyList(), rukul, MinigameCreature.RUNNING))
        assertEquals(CreatureAct.NONE, CreatureMoments.act(RunPhase.Choose(2), emptyList(), null, MinigameCreature.RUNNING))
    }

    @Test
    fun felledInTheGame_heFallsWhereHeHung_andTheWinDoesntDropHimAgain() {
        val felled = MinigameCreature.FELLED
        val picks = listOf("s1-a", "s2-b", "s3-a")
        assertEquals(CreatureAct.FALL, CreatureMoments.act(RunPhase.Choose(2), picks.dropLast(1), rukul, felled))
        for (phase in listOf(RunPhase.Flip(2, "s3-a"), RunPhase.Safe(2, "s3-a"), RunPhase.Epilogue, RunPhase.Won)) {
            assertEquals(phase.label, CreatureAct.DOWN, CreatureMoments.act(phase, picks, rukul, felled))
        }
    }

    @Test
    fun survivingTheGame_heHovers_thenBreathesHisFire() {
        val survived = MinigameCreature.SURVIVED
        val picks = listOf("s1-a", "s2-b", "s3-c")
        assertEquals(CreatureAct.HOVER, CreatureMoments.act(RunPhase.Choose(2), picks.dropLast(1), rukul, survived))
        assertEquals(CreatureAct.HOVER, CreatureMoments.act(RunPhase.Flip(2, "s3-c"), picks, rukul, survived))
        assertEquals(CreatureAct.BREATH, CreatureMoments.act(RunPhase.Danger(2, "s3-c"), picks, rukul, survived))
        assertEquals(CreatureAct.HOVER, CreatureMoments.act(RunPhase.Lost(2, "s3-c"), picks, rukul, survived))
    }

    @Test
    fun reduceMotion_leavesADirectedCreatureToTheGame() {
        assertEquals(CreatureAct.DIRECTED, CreatureState(CreatureAct.DIRECTED, reduceMotion = true).shown)
    }

    @Test
    fun noCreature_orAnAbandonedRun_showsNone() {
        assertEquals(CreatureAct.NONE, CreatureMoments.act(RunPhase.Intro, emptyList(), null))
        assertEquals(CreatureAct.NONE, act(RunPhase.Abandoned("user")))
    }

    @Test
    fun reduceMotion_perchesHim_orLaysHimDown_andFreezes() {
        assertEquals(CreatureAct.HOVER, CreatureState(CreatureAct.ROAM, reduceMotion = true).shown)
        assertEquals(CreatureAct.HOVER, CreatureState(CreatureAct.BREATH, reduceMotion = true).shown)
        assertEquals(CreatureAct.DOWN, CreatureState(CreatureAct.FALL, reduceMotion = true).shown)
        assertEquals(CreatureAct.NONE, CreatureState(CreatureAct.NONE, reduceMotion = true).shown)
        assertTrue(CreatureState(CreatureAct.ROAM, reduceMotion = true).frozen)
    }

    @Test
    fun commands_followTheActAndThePause() {
        val roam = CreatureState(CreatureAct.ROAM)
        assertEquals(listOf(CreatureCommand.Show(CreatureAct.ROAM, CreatureAct.NONE, false)), CreatureControl.commands(CreatureState(), roam))
        assertEquals(listOf(CreatureCommand.Freeze), CreatureControl.commands(roam, roam.copy(paused = true)))
        assertEquals(listOf(CreatureCommand.Unfreeze), CreatureControl.commands(roam.copy(paused = true), roam))
        // A new act while paused shows, frozen.
        assertEquals(
            listOf(CreatureCommand.Show(CreatureAct.BREATH, CreatureAct.ROAM, false), CreatureCommand.Freeze),
            CreatureControl.commands(roam, CreatureState(CreatureAct.BREATH, paused = true)),
        )
        // Reduce Motion while roaming: perched and still.
        assertEquals(
            listOf(CreatureCommand.Show(CreatureAct.HOVER, CreatureAct.ROAM, true), CreatureCommand.Freeze),
            CreatureControl.commands(roam, roam.copy(reduceMotion = true)),
        )
        assertEquals(emptyList<CreatureCommand>(), CreatureControl.commands(roam, roam))
    }

    // ---- the roam path and where he stands ----

    private val track = RoamTrack(listOf(listOf(0f, 0f, 2f, 1f, 170f), listOf(1f, 1f, 2f, 0f, -170f + 360f), listOf(2f, 0f, 2f, 1f, 170f + 360f)))

    @Test
    fun theTrack_interpolatesAndWraps() {
        val half = track.at(0.5f)
        assertEquals(0.5f, half.position.x, 1e-4f)
        assertEquals(0.5f, half.position.z, 1e-4f)
        // Between 170 and 190 (−170 unwrapped) the yaw passes 180, not 0.
        assertEquals(180f, abs(half.yawDeg), 1e-3f)
        assertEquals(track.at(0.25f).position, track.at(2.25f).position)
        assertEquals(track.at(1.75f).position, track.at(-0.25f).position)
    }

    private val window = RoomPlanner.fallbackPose("test")

    /** A window 2 m to the user's right, facing them (turned 90 degrees), and opened 0.3 m higher than the path's. */
    private val turned = TheaterPose(Vec3(2f, 1.7f, 0f), Vec3(0f, 0f, 1f), Vec3(-1f, 0f, 0f), RoomPlanner.SOURCE_WINDOW)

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
    fun theRoamHolder_standsAtTheWindowsFloorPoint_turnedLikeIt() {
        val holder = CreatureStaging.roamHolder(window)
        assertVec(Vec3(0f, 0f, -1.75f), holder.position)
        assertEquals(0f, holder.yawDeg, 1e-4f)
        val turnedHolder = CreatureStaging.roamHolder(turned)
        assertVec(Vec3(2f, 0.3f, 0f), turnedHolder.position)
        assertEquals(-90f, turnedHolder.yawDeg, 1e-3f)
    }

    @Test
    fun aHigherWindow_liftsHim_aLowerOneDoesnt_andTheLiftIsCapped() {
        assertEquals(0f, CreatureStaging.lift(window), 1e-4f)
        assertEquals(0.3f, CreatureStaging.lift(turned), 1e-4f)
        assertEquals(0f, CreatureStaging.lift(window.copy(center = Vec3(0f, 1.1f, -1.75f))), 1e-4f)
        assertEquals(CreatureConfigCore.MAX_LIFT_M, CreatureStaging.lift(window.copy(center = Vec3(0f, 2.5f, -1.75f))), 1e-4f)
    }

    @Test
    fun aPathPoint_mapsThroughTheWindowsAxes() {
        // 1 m right of the screen's center line (+z, for a user facing +x), 2 m up, 0.5 m toward the user, heading 10 degrees.
        val place = CreatureStaging.onPath(turned, RoamSample(Vec3(1f, 2f, 0.5f), 10f))
        assertVec(Vec3(2f - 0.5f, 2.3f, 1f), place.position)
        assertEquals(-80f, place.yawDeg, 1e-3f)
    }

    private val breath = CreatureBreath(1f, 1.2f, 2.5f, 2.8f, 1.6f, listOf(0f, -0.1f, 0.8f), listOf(0f, -0.342f, 0.94f))

    @Test
    fun theFire_reachesTheUsersEyes_fromTheirLeft() {
        val user = Vec3.ZERO
        val place = CreatureStaging.breath(window, breath, user)
        val mouth = CreatureStaging.turn(Vec3(0f, -0.1f, 0.8f), place.yawDeg)
        val aim = CreatureStaging.turn(Vec3(0f, -0.342f, 0.94f), place.yawDeg)
        val reach = CreatureConfigCore.BREATH_REACH_M
        val hit = Vec3(place.position.x + mouth.x + aim.x * reach, place.position.y + mouth.y + aim.y * reach, place.position.z + mouth.z + aim.z * reach)
        assertVec(Vec3(0f, window.center.y, 0f), hit)
        // Left of the user (−x, as they face the screen along −z) and ahead of them, facing them.
        assertTrue(place.position.x < 0f && place.position.z < 0f)
        val toUser = Vec3(-place.position.x, 0f, -place.position.z)
        assertEquals(CreatureStaging.yawOf(toUser), place.yawDeg, 0.5f)
        assertEquals(CreatureConfigCore.BREATH_SIDE_DEG, Math.toDegrees(kotlin.math.atan2(-place.position.x.toDouble(), -place.position.z.toDouble())).toFloat(), 1f)
    }

    /** [v] turned by the quaternion [q] (x, y, z, w): q v q*. */
    private fun rotate(
        q: List<Float>,
        v: Vec3,
    ): Vec3 {
        val (x, y, z, w) = q
        // t = 2 (q.xyz × v); v' = v + w t + q.xyz × t
        val tx = 2f * (y * v.z - z * v.y)
        val ty = 2f * (z * v.x - x * v.z)
        val tz = 2f * (x * v.y - y * v.x)
        return Vec3(v.x + w * tx + (y * tz - z * ty), v.y + w * ty + (z * tx - x * tz), v.z + w * tz + (x * ty - y * tx))
    }

    @Test
    fun theFireEffect_turnsItsPlusZ_alongTheFlame() {
        val forward = Vec3(0f, 0f, 1f)
        for (aim in listOf(listOf(0f, -0.342f, 0.94f), listOf(-0.0132f, -0.4071f, 0.9133f), listOf(1f, 0f, 0f), listOf(0f, 0f, 1f), listOf(0f, 0f, -2f))) {
            val q = CreatureStaging.fireTurn(aim)
            assertEquals("unit", 1f, sqrt(q.sumOf { (it * it).toDouble() }.toFloat()), 1e-4f)
            val n = sqrt(aim.sumOf { (it * it).toDouble() }.toFloat())
            assertVec(Vec3(aim[0] / n, aim[1] / n, aim[2] / n), rotate(q, forward), 1e-3f)
        }
    }

    @Test
    fun theFall_landsStraightBelow_andTheDownSpotIsOnTheFloor() {
        val fall = CreatureFall(0.9f, 2.2f, 0.33f)
        val from = CreaturePlace(Vec3(1f, 2f, -1f), 40f)
        assertEquals(CreaturePlace(Vec3(1f, 0.33f, -1f), 40f), CreatureStaging.landing(from, fall))
        val down = CreatureStaging.down(turned, fall)
        assertEquals(0.33f, down.position.y, 1e-4f)
        assertEquals(hypot(CreatureConfigCore.DOWN_X_M, CreatureConfigCore.DOWN_Z_M), hypot(down.position.x - 2f, down.position.z - 0f), 1e-4f)
    }

    @Test
    fun turning_followsTheYawConvention() {
        assertVec(Vec3(1f, 0f, 0f), CreatureStaging.turn(Vec3(0f, 0f, 1f), 90f))
        // Facing the screen (−z), a positive turn goes to the user's left (−x).
        assertVec(Vec3(-1f, 0f, 0f), CreatureStaging.turn(Vec3(0f, 0f, -1f), 90f))
        assertEquals(90f, CreatureStaging.yawOf(Vec3(1f, 0f, 0f)), 1e-4f)
        assertEquals(-170f, CreatureStaging.normalizedYaw(190f), 1e-4f)
    }
}
