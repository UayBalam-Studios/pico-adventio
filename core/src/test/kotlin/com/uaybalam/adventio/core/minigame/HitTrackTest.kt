package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Rukul's hit spheres per clip (2026-11-24, F131): which clip, at what time, turned with him. */
class HitTrackTest {
    // One frame a second: frames at 0, 1 and 2 s.
    private val hover =
        HitClip(
            seconds = 2f,
            loop = true,
            headRadiusM = 0.3f,
            chestRadiusM = 0.4f,
            head = listOf(listOf(0f, 0f, 0f), listOf(0f, 1f, 0f), listOf(0f, 0f, 0f)),
            chest = listOf(listOf(0f, 0f, 1f), listOf(0f, 0f, 1f), listOf(0f, 0f, 1f)),
        )
    private val breath =
        HitClip(
            seconds = 2f,
            loop = false,
            headRadiusM = 0.25f,
            chestRadiusM = 0.35f,
            head = listOf(listOf(0f, 0f, 0f), listOf(0f, 2f, 0f), listOf(0f, 4f, 0f)),
            chest = listOf(listOf(0f, 0f, 0f), listOf(0f, 0f, 0f), listOf(0f, 0f, 0f)),
        )
    private val track = HitTrack(fps = 1f, clips = mapOf(RukulClips.HOVER to hover, RukulClips.BREATH to breath))
    private val at = Vec3(1f, 2f, 3f)

    private fun pose(
        clip: String,
        t: Float,
        yaw: Float = 0f,
    ) = RukulPose(at, yaw, clip, t)

    private fun sphere(
        pose: RukulPose,
        part: HitPart,
    ) = track.spheres(pose).first { it.part == part }

    private fun assertVec(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals("x", expected.x, actual.x, 1e-4f)
        assertEquals("y", expected.y, actual.y, 1e-4f)
        assertEquals("z", expected.z, actual.z, 1e-4f)
    }

    @Test
    fun aLoop_goesRoundAndRound_blendingBetweenFrames() {
        assertVec(Vec3(1f, 2f, 3f), sphere(pose(RukulClips.HOVER, 0f), HitPart.HEAD).center)
        assertVec(Vec3(1f, 2.5f, 3f), sphere(pose(RukulClips.HOVER, 0.5f), HitPart.HEAD).center)
        assertVec(Vec3(1f, 3f, 3f), sphere(pose(RukulClips.HOVER, 1f), HitPart.HEAD).center)
        assertVec(Vec3(1f, 2.5f, 3f), sphere(pose(RukulClips.HOVER, 2.5f), HitPart.HEAD).center)
        assertVec(Vec3(1f, 2.5f, 3f), sphere(pose(RukulClips.HOVER, 4.5f), HitPart.HEAD).center)
    }

    @Test
    fun aClipPlayedOnce_holdsItsEnd() {
        assertVec(Vec3(1f, 5f, 3f), sphere(pose(RukulClips.BREATH, 1.5f), HitPart.HEAD).center)
        assertVec(Vec3(1f, 6f, 3f), sphere(pose(RukulClips.BREATH, 9f), HitPart.HEAD).center)
        assertEquals(0.25f, sphere(pose(RukulClips.BREATH, 1f), HitPart.HEAD).radius)
        assertEquals(0.35f, sphere(pose(RukulClips.BREATH, 1f), HitPart.CHEST).radius)
    }

    @Test
    fun aClipWithoutATrack_usesTheHovers() {
        assertVec(sphere(pose(RukulClips.HOVER, 0.5f), HitPart.HEAD).center, sphere(pose(RukulClips.FALL, 0.5f), HitPart.HEAD).center)
    }

    @Test
    fun theSpheres_turnWithHim_headFirst() {
        val spheres = track.spheres(pose(RukulClips.HOVER, 0f, yaw = 90f))
        assertEquals(listOf(HitPart.HEAD, HitPart.CHEST), spheres.map { it.part })
        // His chest, 1 m ahead of his pivot, is 1 m to +x once he faces +x.
        assertVec(Vec3(2f, 2f, 3f), spheres[1].center)
        assertEquals(0.4f, spheres[1].radius)
    }

    @Test
    fun theDefault_isTheConfigsHoverSpheres_atAnyTimeOrClip() {
        for (clip in listOf(RukulClips.HOVER, RukulClips.GLIDE, RukulClips.BREATH)) {
            val head = HitTrack.DEFAULT.spheres(RukulPose(at, 0f, clip, 1.7f)).first { it.part == HitPart.HEAD }
            assertVec(Vec3(1f + BallistaConfigCore.HEAD_X_M, 2f + BallistaConfigCore.HEAD_Y_M, 3f + BallistaConfigCore.HEAD_Z_M), head.center)
            assertEquals(BallistaConfigCore.HEAD_RADIUS_M, head.radius)
        }
    }

    @Test
    fun theCodec_readsAFile_andRefusesABrokenOne() {
        val good =
            """{"fps":24,"extra":1,"clips":{"hover":{"seconds":0,"loop":true,"headRadiusM":0.3,"chestRadiusM":0.4,"lowestM":-1,""" +
                """"head":[[0,0.5,0.6]],"chest":[[0,0.2,0.2]]}}}"""
        val track = HitTrackCodec.track(good)
        assertEquals(24f, track.fps)
        assertEquals(-1f, track.clips.getValue(RukulClips.HOVER).lowestM)
        val uneven = good.replace(""""chest":[[0,0.2,0.2]]""", """"chest":[[0,0.2,0.2],[0,0.2,0.2]]""")
        assertThrows(IllegalArgumentException::class.java) { HitTrackCodec.track(uneven) }
        val noRadius = good.replace(""""headRadiusM":0.3""", """"headRadiusM":0""")
        assertThrows(IllegalArgumentException::class.java) { HitTrackCodec.track(noRadius) }
    }
}
