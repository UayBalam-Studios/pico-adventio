package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.props.Vec3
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The gate over the real assets (2026-11-25): `minigame/gate.glb`, `windlass.glb`, `gate_keys.glb` and `gate.json` from
 * tools/blender/build_gate.py. The models have every node the app moves or hangs a target or a beacon on; the travels
 * agree with GateConfigCore's copy, which the JVM tests play with; and where GateStaging stands things, the windlass is
 * clear of the gate's frame and the left leaf's swing, and the open leaves and the windlass are clear of the player.
 */
class GateFilesTest {
    private val dir: File = TestContent.assetsDir.resolve("minigame")
    private val info = GateCodec.info(dir.resolve("gate.json").readText())

    @Test
    fun theModels_haveEveryNodeTheAppUses() {
        val gate = glbNodeNames(dir.resolve(info.files.gate))
        val windlass = glbNodeNames(dir.resolve(info.files.windlass))
        val keys = glbNodeNames(dir.resolve(info.files.keys))
        val all = gate + windlass + keys
        assertEquals(emptyList<String>(), info.nodes.gateNodes.filterNot { it in gate })
        assertEquals(emptyList<String>(), listOf(info.nodes.windlass, info.nodes.drum).filterNot { it in windlass })
        assertEquals(emptyList<String>(), (listOf(info.nodes.keys) + info.nodes.keyNodes.values).filterNot { it in keys })
        assertEquals(emptyList<String>(), (info.beacons.values.map { it.node } + info.targets.values.map { it.node }).filterNot { it in all })
    }

    @Test
    fun everyPartHasATargetAndABeacon_andEveryKeyATarget() {
        for (part in GatePart.entries) {
            assertNotNull(part.key, info.target(part))
            assertNotNull(part.key, info.beacon(part))
        }
        for (key in KeySymbol.entries) {
            assertNotNull(key.node, info.keyTarget(key))
            assertNotNull(key.node, info.keyNode(key))
        }
    }

    @Test
    fun theTravels_agreeWithTheConfig() {
        val rig = info.rig
        val default = GateRig.DEFAULT
        assertEquals(default.leafOpenDeg, rig.leafOpenDeg, TOLERANCE)
        assertEquals(default.haspOpenDeg, rig.haspOpenDeg, TOLERANCE)
        assertEquals(default.boltTurnDeg, rig.boltTurnDeg, TOLERANCE)
        assertEquals(default.topBoltM, rig.topBoltM, TOLERANCE)
        assertEquals(default.drawbarM, rig.drawbarM, TOLERANCE)
        assertEquals(default.floorRaiseM, rig.floorRaiseM, TOLERANCE)
        assertEquals(default.latchDropM, rig.latchDropM, TOLERANCE)
        assertEquals(default.lockLift, rig.lockLift)
        assertEquals(default.floorLiftM, rig.floorLiftM, TOLERANCE)
        assertEquals(default.keyFrontM, rig.keyFrontM, TOLERANCE)
        assertEquals(default.keyInM, rig.keyInM, TOLERANCE)
        assertEquals(default.keyOutM, rig.keyOutM, TOLERANCE)
        assertEquals(default.keyLockScale, rig.keyLockScale, TOLERANCE)
        assertEquals(default.upperKeyhole, rig.upperKeyhole)
        assertEquals(default.lowerKeyhole, rig.lowerKeyhole)
        assertEquals(default.keyHeightM, rig.keyHeightM, TOLERANCE)
        // Every key is as tall, and its box no wider than the tray's spacing.
        for (key in KeySymbol.entries) {
            val box = requireNotNull(info.keyTarget(key))
            assertEquals(rig.keyHeightM, box.size[1], TOLERANCE)
            assertTrue(box.size[0] < GateConfigCore.TRAY_SPACING_M)
        }
    }

    @Test
    fun theKeyholes_areOnThePadlocks_inFront() {
        val upper = info.rig.upperKeyhole
        val lower = info.rig.lowerKeyhole
        assertTrue(upper.y > lower.y)
        assertTrue(upper.z > 0f && lower.z > 0f)
        assertTrue(upper.y < info.floor.gate.heightM)
    }

    @Test
    fun theWindlass_clearsTheGateAndTheLeftLeaf() {
        val corners = windlassCorners()
        val gate = info.floor.gate
        // In front of the gate's frame (its jambs reach gate.zM's front), or beside it.
        for (c in corners) assertTrue("corner $c inside the gate's frame", c.z > gate.zM[1] + MARGIN_M || c.x < gate.xM[0] - MARGIN_M)
        // The left leaf swings between shut (along +x from its hinge) and open (LEAF_OPEN_DEG toward the player): every
        // corner stays out of that wedge, as far as the leaf reaches and its thickness.
        val hinge = info.floor.hingesX.getValue("left")
        val reach = info.floor.leafReachM.getValue("left") + LEAF_THICKNESS_M
        for (c in corners) {
            val dx = c.x - hinge
            val distance = sqrt(dx * dx + c.z * c.z)
            val angle = Math.toDegrees(kotlin.math.atan2(c.z.toDouble(), dx.toDouble())).toFloat()
            val inWedge = distance < reach && angle > -MARGIN_DEG && angle < GateConfigCore.LEAF_OPEN_DEG + MARGIN_DEG
            assertTrue("corner $c in the left leaf's swing ($distance m, $angle deg)", !inWedge)
            assertTrue("corner $c behind the leaf's hinge line", c.x < hinge - LEAF_THICKNESS_M || distance >= reach)
        }
    }

    @Test
    fun theOpenLeavesAndTheWindlass_stayClearOfThePlayer() {
        val player = Vec3(0f, 0f, GateConfigCore.GATE_AHEAD_M)
        val open = Math.toRadians(GateConfigCore.LEAF_OPEN_DEG.toDouble()).toFloat()
        // As the gate stands, and as near as DBG gate_tune's `ahead` lets it stand (phase 3).
        val nearest = requireNotNull(GateConfigCore.TUNE_RANGES["ahead"]).start
        for (ahead in listOf(GateConfigCore.GATE_AHEAD_M, nearest)) {
            for (side in listOf("left", "right")) {
                val reach = info.floor.leafReachM.getValue(side) + LEAF_THICKNESS_M
                assertTrue("the $side leaf reaches ${reach * sin(open)} m toward the player $ahead m away", ahead - reach * sin(open) >= PLAYER_CLEAR_M)
            }
        }
        for (c in windlassCorners()) {
            val d = sqrt((c.x - player.x) * (c.x - player.x) + (c.z - player.z) * (c.z - player.z))
            assertTrue("the windlass's corner $c is $d m from the player", d >= PLAYER_CLEAR_M)
        }
        // The key tray opens between the player and the gate's front, for either padlock.
        val eye = Vec3(0f, GateConfigCore.FALLBACK_EYE_HEIGHT_M, GateConfigCore.GATE_AHEAD_M)
        for (hole in listOf(info.rig.upperKeyhole, info.rig.lowerKeyhole)) assertTrue(GateStaging.trayCenter(eye, hole).z > info.floor.gate.zM[1])
    }

    /** The windlass's floor corners in the yard frame, where GateStaging stands it (turned WINDLASS_YAW_DEG about +y). */
    private fun windlassCorners(): List<Vec3> {
        val w = info.floor.windlass
        val yaw = Math.toRadians(GateStaging.WINDLASS_YAW_DEG.toDouble())
        val c = cos(yaw).toFloat()
        val s = sin(yaw).toFloat()
        val at = GateStaging.windlass()
        return listOf(w.xM[0] to w.zM[0], w.xM[0] to w.zM[1], w.xM[1] to w.zM[0], w.xM[1] to w.zM[1]).map { (x, z) ->
            Vec3(at.x + x * c + z * s, 0f, at.z - x * s + z * c)
        }
    }

    /** The names of a GLB's nodes, from its JSON chunk. */
    private fun glbNodeNames(file: File): Set<String> {
        val bytes = file.readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val gltf = Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
        return gltf["nodes"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.toSet()
    }

    private companion object {
        const val TOLERANCE = 1e-4f
        const val MARGIN_M = 0.05f
        const val MARGIN_DEG = 5f
        const val LEAF_THICKNESS_M = 0.2f
        const val PLAYER_CLEAR_M = 0.6f
    }
}
