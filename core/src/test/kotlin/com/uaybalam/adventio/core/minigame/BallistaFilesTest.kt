package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The ballista over the real assets (2026-11-23): `minigame/ballista.glb` and `ballista.json` from
 * tools/blender/build_ballista.py, `bolt.glb` and `bolt_rack.glb` from tools/blender/build_bolts.py. The model has every
 * node the app moves and every marker; the rig facts agree with BallistaConfigCore's copy, which the JVM tests play with;
 * the real rig reaches Rukul's head from every spot; and the bolt rack stands clear of the swinging machine, where a gaze
 * at it can't land on the grips or the trigger.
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

    @Test
    fun theRack_standsClearOfTheBallistasSwing() {
        val footprint = requireNotNull(info.footprint) { "ballista.json has no footprint: run tools/blender/build_ballista.py" }
        assertTrue("the outline covers the aim's pitch", footprint.pitchDeg[0] <= BallistaConfigCore.PITCH_MIN_DEG && footprint.pitchDeg[1] >= BallistaConfigCore.PITCH_MAX_DEG)
        assertTrue(footprint.points.size >= 3)
        val rack = BallistaStaging.rack
        var closest = Float.MAX_VALUE
        var yaw = -BallistaConfigCore.YAW_LIMIT_DEG
        while (yaw <= BallistaConfigCore.YAW_LIMIT_DEG + 1e-3f) {
            // As the turntable swings it: about +y by -yaw.
            val outline = footprint.points.map { (x, z) -> Aim(yaw, 0f).turn(Vec3(x, 0f, z)) }
            assertFalse("yaw $yaw: the rack stands inside the ballista's outline", inside(rack, outline))
            closest = minOf(closest, outline.indices.minOf { i -> floorDistance(rack, outline[i], outline[(i + 1) % outline.size]) })
            yaw += YAW_STEP_DEG
        }
        assertTrue("the swing passes ${closest - rackRadius} m from the rack", closest - rackRadius >= BallistaConfigCore.RACK_SWING_GAP_M)
    }

    @Test
    fun aGazeAtTheRack_neverLandsOnTheGripsOrTheTrigger() {
        val rack = BallistaStaging.rack
        var worst = Float.MAX_VALUE
        var where = ""
        for (eyeHeight in EYE_HEIGHTS) {
            val eye = Vec3(0f, eyeHeight, BallistaConfigCore.AHEAD_M)
            var yaw = -BallistaConfigCore.YAW_LIMIT_DEG
            while (yaw <= BallistaConfigCore.YAW_LIMIT_DEG + 1e-3f) {
                for (k in 0 until PITCH_SAMPLES) {
                    val pitch = BallistaConfigCore.PITCH_MIN_DEG + (BallistaConfigCore.PITCH_MAX_DEG - BallistaConfigCore.PITCH_MIN_DEG) * k / (PITCH_SAMPLES - 1)
                    for ((name, target) in targets(Aim(yaw, pitch))) {
                        val (center, radius) = target
                        val toTarget = center - eye
                        var h = 0f
                        while (h <= BallistaConfigCore.RACK_HEIGHT_M + 1e-3f) {
                            val toRack = Vec3(rack.x, h, rack.z) - eye
                            val gap = angleDeg(toTarget, toRack) - deg(atan(rackRadius / toRack.length())) - deg(atan(radius / toTarget.length()))
                            if (gap < worst) {
                                worst = gap
                                where = "$name, eyes $eyeHeight m, yaw $yaw, pitch $pitch, the rack at $h m"
                            }
                            h += RACK_HEIGHT_STEP_M
                        }
                    }
                }
                yaw += 1f
            }
        }
        assertTrue("the gaze passes ${"%.1f".format(worst)} degrees off ($where)", worst >= BallistaConfigCore.RACK_VIEW_GAP_DEG)
    }

    @Test
    fun theRack_isATurnOfTheHeadAway_facingThePlayer() {
        val eye = Vec3Fixture.eye
        val rack = BallistaStaging.rack
        // Round to the right from straight ahead (-z).
        val turn = deg(atan2(rack.x - eye.x, eye.z - rack.z))
        assertTrue("turn $turn", turn > 0f && turn <= BallistaConfigCore.RACK_MAX_TURN_DEG)
        assertTrue("clear of the player", hypot(rack.x - eye.x, rack.z - eye.z) - rackRadius >= RoomConfigCore.USER_CLEARANCE_M)
        val yaw = Math.toRadians(BallistaStaging.rackYawDeg(eye).toDouble())
        val toEye = Vec3(eye.x - rack.x, 0f, eye.z - rack.z)
        val front = Vec3(kotlin.math.sin(yaw).toFloat(), 0f, kotlin.math.cos(yaw).toFloat())
        assertEquals("its front faces the player", 1f, front.dot(toEye) / toEye.length(), 1e-4f)
    }

    @Test
    fun theBoltModels_fitTheRig_andTheRack() {
        val bolt = glbBounds(dir.resolve("bolt.glb"))
        assertEquals("the bolt is ballista.json's length", info.boltLengthM, bolt.second.z - bolt.first.z, 0.01f)
        assertEquals("centered on its origin", 0f, bolt.second.z + bolt.first.z, 0.01f)
        assertTrue("slim", bolt.second.x - bolt.first.x < 0.2f && bolt.second.y - bolt.first.y < 0.2f)

        val rackFile = dir.resolve("bolt_rack.glb")
        val names = glbNodeNames(rackFile)
        val bolts = (0 until BallistaConfigCore.RACK_BOLTS).map { "${BallistaConfigCore.RACK_BOLT_NODE}$it" }
        assertEquals(emptyList<String>(), bolts.filterNot { it in names })
        val (lo, hi) = glbBounds(rackFile)
        assertEquals("on the floor", 0f, lo.y, 0.005f)
        assertEquals("its height", BallistaConfigCore.RACK_HEIGHT_M, hi.y, 0.02f)
        assertTrue("within its width", -lo.x <= BallistaConfigCore.RACK_WIDTH_M / 2f + 0.001f && hi.x <= BallistaConfigCore.RACK_WIDTH_M / 2f + 0.001f)
        assertTrue("within its depth", -lo.z <= BallistaConfigCore.RACK_DEPTH_M / 2f + 0.001f && hi.z <= BallistaConfigCore.RACK_DEPTH_M / 2f + 0.001f)
    }

    /** The grips' knobs and the trigger's target at [aim], with the radius round each that covers its box; the levers at rest. */
    private fun targets(aim: Aim): Map<String, Pair<Vec3, Float>> {
        val tipped = Aim(aim.yawDeg, aim.pitchDeg - info.restPitchDeg)
        val pivot = Vec3(0f, info.hingeHeightM, 0f)
        val windlass = info.point("windlass")!!
        val trigger = info.point("trigger")!!
        val gripRadius = BallistaConfigCore.GRIP_TARGET_M * sqrt(3f) / 2f
        val triggerRadius =
            BallistaConfigCore.TRIGGER_TARGET_GROW / 2f *
                sqrt(BallistaConfigCore.TRIGGER_WIDTH_M * BallistaConfigCore.TRIGGER_WIDTH_M + BallistaConfigCore.TRIGGER_LENGTH_M * BallistaConfigCore.TRIGGER_LENGTH_M + BallistaConfigCore.TRIGGER_DEPTH_M * BallistaConfigCore.TRIGGER_DEPTH_M)
        return info.grips.keys.associateWith { pivot + tipped.turn(windlass + info.grip(it)!!) to gripRadius } +
            ("trigger" to (pivot + tipped.turn(Vec3(trigger.x, trigger.y - BallistaConfigCore.TRIGGER_LENGTH_M / 2f, trigger.z)) to triggerRadius))
    }

    private val rackRadius = hypot(BallistaConfigCore.RACK_WIDTH_M / 2f, BallistaConfigCore.RACK_DEPTH_M / 2f)

    /** Whether [p] lies inside the convex [outline], across the floor (x, z). */
    private fun inside(
        p: Vec3,
        outline: List<Vec3>,
    ): Boolean {
        val sides = outline.indices.map { i ->
            val a = outline[i]
            val b = outline[(i + 1) % outline.size]
            (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x)
        }
        return sides.all { it > 0f } || sides.all { it < 0f }
    }

    /** How far [p] is from the segment [a]-[b], across the floor. */
    private fun floorDistance(
        p: Vec3,
        a: Vec3,
        b: Vec3,
    ): Float {
        val c = Flight.closest(Vec3(a.x, 0f, a.z), Vec3(b.x, 0f, b.z), Vec3(p.x, 0f, p.z))
        return hypot(p.x - c.x, p.z - c.z)
    }

    private fun angleDeg(
        a: Vec3,
        b: Vec3,
    ): Float = deg(acos((a.dot(b) / (a.length() * b.length())).coerceIn(-1f, 1f)))

    private fun deg(rad: Float): Float = Math.toDegrees(rad.toDouble()).toFloat()

    /** A GLB's JSON chunk. */
    private fun glbJson(file: File): JsonObject {
        val bytes = file.readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        return Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
    }

    /** The names of a GLB's nodes, from its JSON chunk. */
    private fun glbNodeNames(file: File): Set<String> = glbJson(file)["nodes"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.toSet()

    /** A GLB's bounds (low, high corners): each mesh's POSITION min and max carried through its node and the nodes above it. */
    private fun glbBounds(file: File): Pair<Vec3, Vec3> {
        val gltf = glbJson(file)
        val nodes = gltf["nodes"]!!.jsonArray.map { it.jsonObject }
        val parents = mutableMapOf<Int, Int>()
        nodes.forEachIndexed { i, node -> node["children"]?.jsonArray?.forEach { parents[it.jsonPrimitive.int] = i } }
        val accessors = gltf["accessors"]!!.jsonArray.map { it.jsonObject }
        val meshes = gltf["meshes"]!!.jsonArray.map { it.jsonObject }
        var lo = Vec3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        var hi = Vec3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        nodes.forEachIndexed { i, node ->
            val mesh = node["mesh"]?.jsonPrimitive?.int ?: return@forEachIndexed
            for (primitive in meshes[mesh]["primitives"]!!.jsonArray) {
                val position = accessors[primitive.jsonObject["attributes"]!!.jsonObject["POSITION"]!!.jsonPrimitive.int]
                val min = position["min"]!!.jsonArray.map { it.jsonPrimitive.float }
                val max = position["max"]!!.jsonArray.map { it.jsonPrimitive.float }
                for (corner in 0 until 8) {
                    var p = Vec3(if (corner and 1 == 0) min[0] else max[0], if (corner and 2 == 0) min[1] else max[1], if (corner and 4 == 0) min[2] else max[2])
                    var at: Int? = i
                    while (at != null) {
                        p = throughNode(nodes[at], p)
                        at = parents[at]
                    }
                    lo = Vec3(minOf(lo.x, p.x), minOf(lo.y, p.y), minOf(lo.z, p.z))
                    hi = Vec3(maxOf(hi.x, p.x), maxOf(hi.y, p.y), maxOf(hi.z, p.z))
                }
            }
        }
        return lo to hi
    }

    /** [p] through a glTF node's scale, rotation and translation. */
    private fun throughNode(
        node: JsonObject,
        p: Vec3,
    ): Vec3 {
        val s = node["scale"]?.jsonArray?.map { it.jsonPrimitive.float } ?: listOf(1f, 1f, 1f)
        val (x, y, z, w) = node["rotation"]?.jsonArray?.map { it.jsonPrimitive.float } ?: listOf(0f, 0f, 0f, 1f)
        val t = node["translation"]?.jsonArray?.map { it.jsonPrimitive.float } ?: listOf(0f, 0f, 0f)
        val v = Vec3(p.x * s[0], p.y * s[1], p.z * s[2])
        val tx = 2f * (y * v.z - z * v.y)
        val ty = 2f * (z * v.x - x * v.z)
        val tz = 2f * (x * v.y - y * v.x)
        return Vec3(v.x + w * tx + (y * tz - z * ty) + t[0], v.y + w * ty + (z * tx - x * tz) + t[1], v.z + w * tz + (x * ty - y * tx) + t[2])
    }

    private object Vec3Fixture {
        val eye = com.uaybalam.adventio.core.props.Vec3(0f, 1.645f, BallistaConfigCore.AHEAD_M)
    }

    private companion object {
        const val TOLERANCE = 1e-3f

        /** The swing and the gaze are checked this finely. */
        const val YAW_STEP_DEG = 0.25f
        const val PITCH_SAMPLES = 5
        const val RACK_HEIGHT_STEP_M = 0.05f

        /** Seated to tall: the range takes the eyes' height from the headset when the game starts. */
        val EYE_HEIGHTS = listOf(1.15f, 1.45f, 1.645f, 1.85f)
    }
}
