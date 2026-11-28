package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.minigame.HudSight
import com.uaybalam.adventio.core.minigame.gate.GateCodec
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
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
import java.security.MessageDigest

/**
 * Hold the Gate over the real assets (2026-11-27): `minigame/breach_kit.glb` and `breach.json` from
 * tools/blender/build_breach_kit.py, measured on the shipped `gate.glb`. Every part has its facts, every node they name
 * is in the kit or the gate, the kit was measured on this gate, the knocks agree with the gate's travels, the panels lie
 * on their leaves, and the HUD beside the gate's right jamb hides none of the parts from the player's eyes, nor the jamb
 * any of it.
 */
class BreachFilesTest {
    private val dir: File = TestContent.assetsDir.resolve("minigame")
    private val info = BreachCodec.info(dir.resolve("breach.json").readText())
    private val gateInfo = GateCodec.info(dir.resolve("gate.json").readText())
    private val gate = glbJson(dir.resolve(info.files.gate))
    private val kit = glbJson(dir.resolve(info.files.kit))

    @Test
    fun everyPart_hasItsFacts() {
        for (target in BreachTarget.entries) {
            assertNotNull(target.id, info.box(target))
            assertNotNull(target.id, info.node(target))
            assertNotNull(target.id, info.strike(target))
        }
        BreachTarget.PANELS.forEach { assertEquals(target(it), 3, info.panel(it)?.cracks?.size) }
        assertEquals(BreachTarget.entries.map { it.id }.toSet(), info.neighbours.keys)
        for ((id, near) in info.neighbours) {
            assertTrue(id, id !in near)
            assertTrue(id, near.all { BreachTarget.of(it) != null })
        }
    }

    @Test
    fun everyNode_isInTheKitOrTheGate() {
        val kitNodes = names(kit)
        val gateNodes = names(gate)
        val inKit =
            listOf(info.pieces.board, info.pieces.nail, info.pieces.hammer, info.pieces.axe) +
                info.panels.values.flatMap { it.cracks + it.hole } + info.hinges.values.map { it.pin }
        val inGate = info.panels.values.map { it.node } + info.hinges.values.map { it.node } + info.locks.values.flatMap { listOf(it.node, it.part) }
        assertEquals(emptyList<String>(), inKit.filterNot { it in kitNodes })
        assertEquals(emptyList<String>(), inGate.filterNot { it in gateNodes })
    }

    @Test
    fun theKit_wasMeasuredOnTheShippedGate() {
        val digest = MessageDigest.getInstance("SHA-256").digest(dir.resolve(info.files.gate).readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("rebuild the kit (tools/blender/build_breach_kit.py) after rebuilding the gate", digest, info.gateSha256)
    }

    @Test
    fun theKnocks_agreeWithTheGatesTravels() {
        assertEquals(gateInfo.travel.topBoltM, info.knock.topBoltM, TOLERANCE)
        assertEquals(gateInfo.travel.floorRaiseM, info.knock.floorM, TOLERANCE)
        assertEquals(gateInfo.travel.boltTurnDeg, info.knock.floorDeg, TOLERANCE)
        assertTrue(info.knock.drawbarM in 0f..gateInfo.travel.drawbarM)
        assertEquals(BreachKind.HINGE.max + 1, info.knock.pinRiseM.size)
        assertEquals(0f, info.knock.pinRiseM.first(), 0f)
    }

    @Test
    fun thePanels_lieOnTheirLeaves() {
        for ((id, p) in info.panels) {
            val (x0, x1, y0, y1) = p.rect
            assertTrue(id, x1 > x0 && y1 > y0)
            assertTrue("$id centre ${p.center} outside ${p.rect}", p.center[0] in x0..x1 && p.center[1] in y0..y1)
            assertTrue(id, y0 >= 0f && y1 <= gateInfo.floor.gate.heightM)
            assertTrue("$id is wider than its leaf", x1 - x0 < LEAF_WIDTH_M)
            assertTrue("$id: the face ${p.faceZ} isn't behind the frame's front ${p.frontZ}", p.faceZ <= p.frontZ)
            assertTrue(id, p.node in setOf(gateInfo.nodes.leafL, gateInfo.nodes.leafR))
        }
    }

    /**
     * The HUD beside the gate's right jamb (2026-11-27), seen from eyes low, middle and high: the rectangle its corners
     * frame on the gate's plane overlaps no part's box (grown as the game grows it), and the right jamb hides none of it.
     */
    @Test
    fun theHud_hidesNoPart() {
        val hud = Vec3(BreachConfigCore.HUD_X_M, BreachConfigCore.HUD_Y_M, BreachConfigCore.HUD_Z_M)
        val frame = gateInfo.floor.gate
        val hinge = gateInfo.floor.hingesX.getValue("right")
        for (eyeY in BreachConfigCore.HUD_CLEAR_EYES_M) {
            val eye = Vec3(0f, eyeY, GateConfigCore.GATE_AHEAD_M)
            val corners = GateStaging.hudCorners(eye, hud, BreachConfigCore.HUD_HALF_WIDTH_M, BreachConfigCore.HUD_HALF_HEIGHT_M, BreachConfigCore.HUD_SCALE)
            val seen = corners.map { requireNotNull(GateStaging.onGatePlane(eye, it)) { "the HUD's corner $it isn't between the eyes and the gate" } }
            val x0 = seen.minOf { it.x }
            val x1 = seen.maxOf { it.x }
            val y0 = seen.minOf { it.y }
            val y1 = seen.maxOf { it.y }
            for (target in BreachTarget.entries) {
                val box = requireNotNull(info.box(target))
                val grown = box.grown(BreachConfigCore.TARGET_GROW, BreachConfigCore.TARGET_MIN_M)
                val at = nodeAt(requireNotNull(info.node(target)))
                val cx = at.x + box.center[0]
                val cy = at.y + box.center[1]
                val overlaps = x0 < cx + grown.x / 2f && x1 > cx - grown.x / 2f && y0 < cy + grown.y / 2f && y1 > cy - grown.y / 2f
                assertTrue("eyes at $eyeY m: the HUD hides the ${target.label} (${target.id})", !overlaps)
            }
            for (c in corners) {
                assertTrue(
                    "the right jamb hides the HUD's corner $c from eyes $eyeY m high",
                    !HudSight.passesNear(eye, c, hinge, frame.xM[1], frame.zM[0], frame.zM[1], JAMB_MARGIN_M),
                )
            }
        }
    }

    /** A gate node's place in the gate's frame: its offset plus its parents' (the gate at rest turns and scales none of them). */
    private fun nodeAt(name: String): Vec3 {
        val nodes = gate["nodes"]!!.jsonArray.map { it.jsonObject }
        val parent = mutableMapOf<Int, Int>()
        nodes.forEachIndexed { i, node -> node["children"]?.jsonArray?.forEach { parent[it.jsonPrimitive.int] = i } }
        var index: Int? = nodes.indexOfFirst { it["name"]?.jsonPrimitive?.content == name }
        require(index != -1) { "the gate has no node $name" }
        var at = Vec3(0f, 0f, 0f)
        while (index != null) {
            val node = nodes[index]
            require("rotation" !in node && "scale" !in node) { "${node["name"]} is turned or scaled; nodeAt only adds offsets" }
            val t = node["translation"]?.jsonArray?.map { it.jsonPrimitive.float }
            if (t != null) at = Vec3(at.x + t[0], at.y + t[1], at.z + t[2])
            index = parent[index]
        }
        return at
    }

    private fun target(t: BreachTarget) = t.id

    private fun names(gltf: JsonObject): Set<String> = gltf["nodes"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.toSet()

    private fun glbJson(file: File): JsonObject {
        val bytes = file.readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        return Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
    }

    private companion object {
        const val TOLERANCE = 1e-3f
        const val LEAF_WIDTH_M = 1.6f
        const val JAMB_MARGIN_M = 0.05f
    }
}
