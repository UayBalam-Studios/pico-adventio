package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.content.TestContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The ballista over the real assets (2026-11-23): `minigame/ballista.glb` and `ballista.json` from
 * tools/blender/build_ballista.py. The model has every node the app moves and every marker; the rig facts agree with
 * BallistaConfigCore's copy, which the JVM tests play with; and the real rig reaches Rukul's head from every spot.
 */
class BallistaFilesTest {
    private val dir: File = TestContent.assetsDir.resolve("minigame")
    private val info = BallistaCodec.info(dir.resolve("ballista.json").readText())

    @Test
    fun theModel_hasEveryNodeTheAppMoves_andEveryMarker() {
        val names = glbNodeNames(dir.resolve("ballista.glb"))
        val nodes = info.nodes
        val wanted = listOf(nodes.yaw, nodes.pitch, nodes.windlass, nodes.drum, nodes.rearSupport) + nodes.levers + info.carriage.keys.filter { it != "windlass" && it != "drum" } + info.grips.keys
        assertEquals(emptyList<String>(), wanted.filterNot { it in names })
    }

    @Test
    fun theRigFacts_agreeWithTheConfig() {
        val rig = info.rig
        val default = BallistaRig.DEFAULT
        assertEquals(default.pivotHeightM, rig.pivotHeightM, TOLERANCE)
        assertEquals(default.handleBackM, rig.handleBackM, TOLERANCE)
        assertEquals(default.muzzle.y, rig.muzzle.y, TOLERANCE)
        assertEquals(default.muzzle.z, rig.muzzle.z, TOLERANCE)
        assertEquals(BallistaConfigCore.PITCH_REST_DEG, info.restPitchDeg, 0.01f)
        for (name in listOf("muzzle", "nock_relaxed", "nock_cocked", "arm_tip_L", "arm_tip_R", "trigger", "rear_rest", "windlass", "drum")) {
            assertNotNull(name, info.point(name))
        }
        assertNotNull(info.grip("grip_L"))
        assertNotNull(info.grip("grip_R"))
    }

    @Test
    fun theRestPose_isTheConfigsRest_andWithinTheLimits() {
        assertTrue(Aim.REST.withinLimits)
        // The muzzle at rest, from the rig, matches the marker turned by the rest pitch.
        val marker = info.point("muzzle")!!
        val fromRig = info.rig.muzzleAt(Aim.REST)
        assertEquals(marker.y + info.hingeHeightM, fromRig.y, 0.002f)
        assertEquals(marker.z, fromRig.z, 0.002f)
    }

    @Test
    fun theNock_drawsBackAlongTheGroove() {
        val relaxed = info.point("nock_relaxed")!!
        val cocked = info.point("nock_cocked")!!
        assertTrue("the claw is behind the bow", cocked.z > relaxed.z)
        assertTrue(info.boltLengthM > cocked.z - info.point("muzzle")!!.z)
    }

    @Test
    fun theRealRig_reachesHisHeadFromEverySpot() {
        val rig = info.rig
        for (spot in 0 until BallistaStaging.SPOTS) {
            val rukul = Rukul(spot = spot, from = spot, moveAtS = 99f, attackAtS = 99f)
            val pose = RukulBrain.pose(rukul, 0f, Vec3Fixture.eye)
            val head = HitTrack.DEFAULT.spheres(pose).first { it.part == HitPart.HEAD }
            val aim = BallistaGame.aimAtPoint(head.center, rig)
            assertNotNull(BallistaStaging.spotName(spot), aim)
            assertTrue(BallistaStaging.spotName(spot), aim!!.withinLimits)
        }
    }

    /** The names of a GLB's nodes, from its JSON chunk. */
    private fun glbNodeNames(file: File): Set<String> {
        val bytes = file.readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val gltf = Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
        return gltf["nodes"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.toSet()
    }

    private object Vec3Fixture {
        val eye = com.uaybalam.adventio.core.props.Vec3(0f, 1.645f, BallistaConfigCore.AHEAD_M)
    }

    private companion object {
        const val TOLERANCE = 1e-3f
    }
}
