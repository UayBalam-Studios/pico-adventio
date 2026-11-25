package com.uaybalam.adventio.core.creature

import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** When a breath's fire burns (2026-11-24): the story's stream and the mini-game's flare, and where the flare points. */
class FireWindowTest {
    private val breath =
        CreatureBreath(
            fireStartS = 1.0f,
            fireFullS = 1.22f,
            fireFadeS = 2.55f,
            fireGoneS = 2.85f,
            fireLengthM = 1.6f,
            mouthAtFireM = listOf(-0.0004f, 0.0151f, 0.937f),
            aim = listOf(-0.0132f, -0.4071f, 0.9133f),
        )

    @Test
    fun theStream_burnsFromItsStart_toItsFade() {
        assertFalse(FireWindow.STREAM.burning(breath, 0.99f))
        assertTrue(FireWindow.STREAM.burning(breath, 1.0f))
        assertTrue(FireWindow.STREAM.burning(breath, 2.5f))
        assertFalse(FireWindow.STREAM.burning(breath, 2.55f))
    }

    @Test
    fun theFlare_spitsTheFireball_thenGoesOut() {
        val end = breath.fireFullS + CreatureConfigCore.FLARE_TAIL_S
        assertEquals(end, FireWindow.FLARE.endS(breath), 1e-6f)
        assertFalse(FireWindow.FLARE.burning(breath, 0.99f))
        assertTrue("the fireball leaves inside it", FireWindow.FLARE.burning(breath, breath.fireFullS))
        assertTrue(FireWindow.FLARE.burning(breath, end - 0.01f))
        assertFalse(FireWindow.FLARE.burning(breath, end))
        assertFalse("well short of the stream's end", FireWindow.FLARE.burning(breath, 2.0f))
    }

    @Test
    fun aReadingThatJumpsOverTheFlare_stillLightsIt() {
        // Read at 0.9 s, then at 1.9 s (a frame a second): the flare's 1.0–1.57 s fell between the two readings.
        assertTrue(FireWindow.FLARE.burning(breath, 0.9f, 1.9f))
        assertFalse("then it goes out", FireWindow.FLARE.burning(breath, 1.9f, 2.9f))
        assertFalse("not before it starts", FireWindow.FLARE.burning(breath, 0.5f, 0.99f))
        assertTrue("a single reading is the point check", FireWindow.FLARE.burning(breath, 1.3f, 1.3f))
        assertFalse(FireWindow.STREAM.burning(breath, 2.6f, 3.0f))
    }

    @Test
    fun theFlare_neverOutlastsTheStream() {
        val short = breath.copy(fireFadeS = breath.fireFullS + 0.1f)
        assertEquals(short.fireFadeS, FireWindow.FLARE.endS(short), 1e-6f)
        assertTrue(FireWindow.FLARE.endS(breath) <= FireWindow.STREAM.endS(breath))
    }

    @Test
    fun theFlaresAim_pointsFromHisMouth_atTheTarget() {
        for (yaw in listOf(0f, 35f, -120f, 180f)) {
            val place = CreaturePlace(Vec3(1.2f, 2.0f, -6.5f), yaw)
            val target = Vec3(0.1f, 1.6f, 1.75f)
            val aim = CreatureStaging.aimToward(place, breath, target)
            // His frame to the Stage, as his holder turns it: the mouth, then the aim from it.
            val mouth = CreatureStaging.turn(Vec3(breath.mouthAtFireM[0], breath.mouthAtFireM[1], breath.mouthAtFireM[2]), yaw)
            val from = Vec3(place.position.x + mouth.x, place.position.y + mouth.y, place.position.z + mouth.z)
            val out = CreatureStaging.turn(Vec3(aim[0], aim[1], aim[2]), yaw)
            val expected = unit(Vec3(target.x - from.x, target.y - from.y, target.z - from.z))
            val actual = unit(out)
            assertEquals("yaw $yaw x", expected.x, actual.x, 1e-4f)
            assertEquals("yaw $yaw y", expected.y, actual.y, 1e-4f)
            assertEquals("yaw $yaw z", expected.z, actual.z, 1e-4f)
        }
    }

    @Test
    fun aTargetStraightAhead_aimsAlongHisFacing() {
        val place = CreaturePlace(Vec3(0f, 2f, 0f), 0f)
        val mouthY = 2f + breath.mouthAtFireM[1]
        val aim = CreatureStaging.aimToward(place, breath, Vec3(breath.mouthAtFireM[0], mouthY, 10f))
        val u = unit(Vec3(aim[0], aim[1], aim[2]))
        assertEquals(0f, u.x, 1e-4f)
        assertEquals(0f, u.y, 1e-4f)
        assertEquals(1f, u.z, 1e-4f)
    }

    private fun unit(v: Vec3): Vec3 {
        val l = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        return Vec3(v.x / l, v.y / l, v.z / l)
    }
}
