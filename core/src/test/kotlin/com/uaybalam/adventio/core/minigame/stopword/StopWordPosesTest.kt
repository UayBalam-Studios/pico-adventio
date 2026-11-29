package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.length
import com.uaybalam.adventio.core.minigame.minus
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** What the console shows for a game's state (2026-11-29): Nine's eye, the cables, the lever, the glass and the lights. */
class StopWordPosesTest {
    private val setup = StopWordSetup(Vec3(0f, 1.5f, StopWordConfigCore.AHEAD_M))

    private fun StopWordDriver.pose(): StopWordPose = StopWordPoses.of(state, setup)

    // ---- Nine's eye, the lamp and the beacon ----

    @Test
    fun theEye_opensWithEachWrongWord_andAllButShutsWhenStopped() {
        val game = StopWordDriver()
        var last = game.pose().eyeOpen
        assertEquals(StopWordConfigCore.EYE_REST, last, 0f)
        repeat(3) {
            game.wrong(1).run(2f)
            assertTrue(game.pose().eyeOpen > last)
            last = game.pose().eyeOpen
        }
        game.stop().run(2f)
        assertEquals(StopWordConfigCore.EYE_STOPPED, game.pose().eyeOpen, 1e-4f)
        val lost = StopWordDriver().wrong(4).run(2f)
        assertEquals(StopWordConfigCore.EYE_FULL, lost.pose().eyeOpen, 1e-4f)
    }

    /** No change of the eye jumps: it eases, also into the stop. */
    @Test
    fun theEye_neverJumps() {
        val game = StopWordDriver()
        var last = game.pose().eyeOpen

        fun frames(seconds: Float) {
            repeat((seconds / StopWordDriver.FRAME_S).toInt()) {
                game.frame(emptyList(), StopWordDriver.FRAME_S)
                assertTrue(abs(game.pose().eyeOpen - last) < 0.06f)
                last = game.pose().eyeOpen
            }
        }
        game.wrong(1)
        frames(2f)
        game.wrong(1)
        frames(2f)
        game.stop()
        frames(2f)
    }

    @Test
    fun theLamp_tellsWhetherTheGlassIsLive() {
        val game = StopWordDriver()
        assertEquals(StopWordLamp.LIVE, game.pose().lamp)
        assertEquals("the alarm is quiet until the shutdown is armed", 0f, game.pose().beacon, 0f)
        game.stop()
        assertEquals(StopWordLamp.SAFE, game.pose().lamp)
        assertEquals(StopWordPoses.beacon(game.state.timeS), game.pose().beacon, 0f)
        game.input(StopWordInput.Glass, StopWordInput.Pull(200f))
        assertEquals(StopWordLamp.DARK, game.pose().lamp)
        assertEquals(StopWordLamp.LIVE, StopWordDriver().wrong(4).pose().lamp)
    }

    /** PRD SP-09: nothing flashes faster than 3 Hz. */
    @Test
    fun nothingFlashesFasterThanThreeTimesASecond() {
        assertTrue(StopWordConfigCore.BEACON_HZ < 3f)
        assertTrue(1f / StopWordConfigCore.BREAKUP_STEP_S < 3f)
        val values = (0..600).map { StopWordPoses.beacon(it / 120f) }
        assertTrue(values.all { it in 0f..1f })
        val steps = StopWordConfigCore.SLAM_POWER
        val dips = steps.indices.filter { it == 0 && steps[0].second < 1f || it > 0 && steps[it].second < steps[it - 1].second }.map { steps[it].first }
        assertEquals(2, dips.size)
        dips.zipWithNext { a, b -> assertTrue("$a to $b", b - a >= 1f / 3f) }
    }

    @Test
    fun theSlam_dipsTheLights_andBreaksUpTheScreen() {
        val game = StopWordDriver().stop().input(StopWordInput.Glass)
        assertNull(game.pose().breakup)
        assertEquals(1f, game.pose().power, 0f)
        game.input(StopWordInput.Pull(200f))
        assertEquals(0.35f, game.pose().power, 0f)
        assertEquals(0, game.pose().breakup)
        game.run(StopWordConfigCore.BREAKUP_STEP_S + 0.05f)
        assertEquals(1, game.pose().breakup)
        assertEquals(StopWordConfigCore.LEVER_THROW_DEG, game.pose().leverDeg, 0f)
        assertNull("a loss breaks nothing up", StopWordDriver().wrong(4).run(1f).pose().breakup)
    }

    /** The app holds the end (WIN_HOLD_S, LOSE_HOLD_S) until its motions have played. */
    @Test
    fun theEndsHolds_coverTheirMotions() {
        val fade = StopWordConfigCore.FADE_BEFORE_END_S
        assertTrue(StopWordConfigCore.WIN_HOLD_S - fade >= StopWordConfigCore.SLAM_POWER.last().first + StopWordConfigCore.BREAKUP_STEP_S)
        assertTrue(StopWordConfigCore.LOSE_HOLD_S - fade >= StopWordConfigCore.LUNGE_AFTER_S + StopWordConfigCore.LUNGE_S)
        assertTrue(StopWordConfigCore.STOP_HOLD_S - fade >= StopWordConfigCore.CABLE_SINK_S)
        assertTrue(StopWordConfigCore.STOP_HOLD_S - fade >= StopWordConfigCore.EYE_MOVE_S)
        assertTrue(StopWordConfigCore.HURRY_S > StopWordConfigCore.TICK_FROM_S)
    }

    // ---- the cables ----

    @Test
    fun aCableRisesForEachWrongWord_andTheySinkOnceNineIsStopped() {
        val game = StopWordDriver()
        assertEquals(listOf(0f, 0f, 0f, 0f), game.pose().cables.map { it.rise })
        for (n in 1..3) {
            game.wrong(1).run(StopWordConfigCore.CABLE_RISE_S)
            assertEquals(List(4) { if (it < n) 1f else 0f }, game.pose().cables.map { it.rise })
        }
        game.stop().run(StopWordConfigCore.CABLE_SINK_S)
        game.pose().cables.forEach { assertEquals(0f, it.rise, 1e-4f) }
    }

    @Test
    fun onHard_theLastWrongWord_raisesTheLastCable() {
        val game = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD)).wrong(1).run(StopWordConfigCore.CABLE_RISE_S)
        assertEquals(listOf(1f, 1f, 0f, 0f), game.pose().cables.map { it.rise })
        game.wrong(1).run(StopWordConfigCore.CABLE_RISE_S)
        assertEquals(listOf(1f, 1f, 1f, 0f), game.pose().cables.map { it.rise })
    }

    /** A lost game sends all four at the player, however few were up, and they stop short of the eyes. */
    @Test
    fun aLoss_sendsEveryCable_shortOfTheEyes() {
        val timedOut = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD)).run(StopWordConfigCore.HARD_TIME_S + 0.01f)
        for (game in listOf(StopWordDriver().wrong(4), timedOut)) {
            assertTrue(game.pose().cables.all { it.lunge == 0f })
            game.run(StopWordConfigCore.LUNGE_AFTER_S + StopWordConfigCore.LUNGE_S)
            for (cable in game.pose().cables) {
                assertEquals(1f, cable.rise, 1e-4f)
                assertEquals(1f, cable.lunge, 1e-4f)
            }
        }
    }

    @Test
    fun theLunge_neverReachesTheEyes() {
        for (height in StopWordConfigCore.EYES_M) {
            val eye = Vec3(0f, height, StopWordConfigCore.AHEAD_M)
            for (cable in 0 until StopWordConfigCore.CABLES) {
                for (step in 0..20) {
                    val pose = Cables.pose(cable, 1f, step / 20f, step * 0.3f, eye)
                    val tip = tip(pose)
                    val gap = (tip - eye).length()
                    assertTrue("cable $cable at ${step / 20f}, eyes $height m: $gap m", gap >= LUNGE_GAP_M)
                }
            }
        }
    }

    /** The links lie a pitch apart along the curve, from the head back into the console, with enough of them to reach. */
    @Test
    fun theLinks_followTheirHead_aPitchApart() {
        for (cable in 0 until StopWordConfigCore.CABLES) {
            val risingThenLunging = (0..10).map { it / 10f to 0f } + (1..10).map { 1f to it / 10f }
            for ((rise, lunge) in risingThenLunging) {
                for (height in StopWordConfigCore.EYES_M) {
                    val pose = Cables.pose(cable, rise, lunge, 2.4f, setup.eye.copy(y = height))
                    val at = "cable $cable rise $rise lunge $lunge, eyes at $height m"
                    val first = (pose.head.at - pose.links.first().at).length()
                    assertTrue("$at: the first piece is $first m from the head", first in StopWordConfigCore.LINK_PITCH_M * 0.55f..StopWordConfigCore.LINK_PITCH_M * 0.77f)
                    pose.links.zipWithNext { a, b ->
                        val gap = (a.at - b.at).length()
                        assertTrue("$at: $gap m", gap in StopWordConfigCore.LINK_PITCH_M * 0.65f..StopWordConfigCore.LINK_PITCH_M * 1.02f)
                    }
                    val socket = (pose.links.last().at - pose.points.first()).length()
                    assertTrue("$at ends $socket m from its socket", socket <= StopWordConfigCore.LINK_PITCH_M * 1.5f)
                }
            }
        }
    }

    @Test
    fun everyLink_pointsAlongItsCable() {
        val pose = Cables.pose(1, 1f, 0f, 0f, setup.eye)
        val line = listOf(pose.head) + pose.links
        line.zipWithNext { ahead, behind ->
            val along = ahead.at - behind.at
            val up = behind.turn.rotate(Vec3(0f, 1f, 0f))
            val cos = (along.x * up.x + along.y * up.y + along.z * up.z) / along.length()
            assertTrue("$cos", cos > 0.85f)
        }
    }

    /** Frame to frame, no link jumps, at rest or rising. */
    @Test
    fun theCables_moveSmoothly() {
        val game = StopWordDriver().wrong(1)
        var before = game.pose().cables[0]
        repeat(240) {
            game.frame(emptyList(), StopWordDriver.FRAME_S)
            val now = game.pose().cables[0]
            assertTrue((now.head.at - before.head.at).length() < 0.06f)
            before = now
        }
    }

    /** A cable that's up stands beside the words, wherever the player's eyes are: the words stay readable. */
    @Test
    fun theCables_neverHideTheWords() {
        for (height in StopWordConfigCore.EYES_M + listOf(1.3f, 1.7f)) {
            for (side in listOf(-0.25f, 0f, 0.25f)) {
                val eye = Vec3(side, height, StopWordConfigCore.AHEAD_M)
                for (cable in 0 until StopWordConfigCore.CABLES) {
                    for (t in 0..60) {
                        for (rise in listOf(0.25f, 0.5f, 0.75f, 1f)) {
                            val pose = Cables.pose(cable, rise, 0f, t * 0.35f, eye)
                            val pieces = (listOf(pose.head) + pose.links).map { it.at } + tip(pose)
                            for (at in pieces) {
                                for (dx in listOf(-CABLE_RADIUS_M, 0f, CABLE_RADIUS_M)) {
                                    val seen = StopWordStaging.seenOnScreen(eye, at.copy(x = at.x + dx)) ?: continue
                                    assertFalse("cable $cable at rise $rise hides $seen from $eye", StopWordStaging.overWords(seen))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theCables_stayAboveTheFloor_andClearOfThePlayer() {
        for (cable in 0 until StopWordConfigCore.CABLES) {
            for (rise in listOf(0f, 0.5f, 1f)) {
                for (t in 0..30) {
                    val pose = Cables.pose(cable, rise, 0f, t * 0.7f, setup.eye)
                    for (piece in listOf(pose.head) + pose.links) {
                        assertTrue("cable $cable rise $rise: ${piece.at}", piece.at.y > 0f)
                        assertTrue("cable $cable rise $rise: ${piece.at}", piece.at.z < StopWordConfigCore.AHEAD_M - 0.4f)
                    }
                }
            }
        }
    }

    // ---- the glass ----

    @Test
    fun theGlass_breaksOnce_andItsShardsFallToTheFloorAndFade() {
        val game = StopWordDriver().stop()
        assertTrue(game.pose().paneWhole)
        assertNull(game.pose().sinceBreakS)
        game.input(StopWordInput.Glass)
        assertFalse(game.pose().paneWhole)
        assertEquals(0f, game.pose().sinceBreakS!!, 0f)
        for (index in 0 until SHARDS) {
            val home = home(index)
            assertEquals(0f, Shards.pose(index, home, STRIKE, 0f).offset.length(), 0f)
            assertEquals(1f, Shards.pose(index, home, STRIKE, 0f).opacity, 0f)
            val end = Shards.pose(index, home, STRIKE, StopWordConfigCore.SHARD_SHOW_S)
            assertEquals(StopWordConfigCore.SHARD_FLOOR_M, home.y + end.offset.y, 1e-3f)
            assertEquals(0f, end.opacity, 1e-4f)
            assertEquals(end.offset, Shards.pose(index, home, STRIKE, 60f).offset)
        }
    }

    /** The player breaks it by hand: no shard flies at their face. */
    @Test
    fun noShard_fliesAtThePlayersEyes() {
        for (height in StopWordConfigCore.EYES_M) {
            val eye = Vec3(0f, height, StopWordConfigCore.AHEAD_M)
            for (index in 0 until SHARDS) {
                for (t in 0..70) {
                    val pose = Shards.pose(index, home(index), STRIKE, t * 0.05f)
                    val at = StopWordStaging.fromLever(home(index).let { Vec3(it.x + pose.offset.x, it.y + pose.offset.y, it.z + pose.offset.z) })
                    assertTrue("shard $index at ${t * 0.05f} s: ${(at - eye).length()} m from eyes at $height m", (at - eye).length() > SHARD_GAP_M)
                }
            }
        }
    }

    @Test
    fun theShards_flyTheSameEveryTime_butNotAllAlike() {
        assertEquals(Shards.pose(3, home(3), STRIKE, 0.4f), Shards.pose(3, home(3), STRIKE, 0.4f))
        assertEquals(SHARDS, (0 until SHARDS).map { Shards.pose(it, STRIKE, STRIKE, 0.4f).offset }.toSet().size)
    }

    // ---- helpers ----

    @Test
    fun turnTo_takesUpToADirection() {
        for (d in listOf(Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), Vec3(0.6f, -0.8f, 0f), Vec3(0f, -1f, 0f))) {
            val turned: Vec3 = CableCurve.turnTo(d).rotate(Vec3(0f, 1f, 0f))
            assertTrue("$d became $turned", (turned - d).length() < 1e-3f)
            assertEquals(1f, norm(CableCurve.turnTo(d)), 1e-4f)
        }
    }

    private fun norm(q: Quat4): Float = sqrt(q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w)

    /** The front of a head: HEAD_LENGTH_M along it. */
    private fun tip(pose: CablePose): Vec3 {
        val ahead = pose.head.turn.rotate(Vec3(0f, StopWordConfigCore.HEAD_LENGTH_M, 0f))
        return Vec3(pose.head.at.x + ahead.x, pose.head.at.y + ahead.y, pose.head.at.z + ahead.z)
    }

    /** Shards spread over the front pane, around where it's struck. */
    private fun home(index: Int): Vec3 = Vec3(STRIKE.x + (index % 4 - 1.5f) * 0.08f, STRIKE.y + (index / 4 - 2) * 0.1f, STRIKE.z)

    private companion object {
        const val SHARDS = 20
        const val CABLE_RADIUS_M = 0.04f
        const val LUNGE_GAP_M = 0.6f
        const val SHARD_GAP_M = 0.45f
        val STRIKE = Vec3(StopWordConfigCore.STRIKE_X_M, StopWordConfigCore.STRIKE_Y_M, StopWordConfigCore.STRIKE_Z_M)
    }
}
