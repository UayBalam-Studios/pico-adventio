package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.minigame.gate.GateCodec
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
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
 * on their leaves, and the HUD at its default spot hides none of the parts from the player's eyes.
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

    /** Seen from eyes low, middle and high, the HUD's bottom edge lands above every part's box (grown as the game grows it). */
    @Test
    fun theHud_hidesNoPart() {
        val top =
            BreachTarget.entries.maxOf { target ->
                val box = requireNotNull(info.box(target))
                val grown = box.grown(BreachConfigCore.TARGET_GROW, BreachConfigCore.TARGET_MIN_M)
                nodeY(requireNotNull(info.node(target))) + box.center[1] + grown.y / 2f
            }
        val hud = Vec3(BreachConfigCore.HUD_X_M, BreachConfigCore.HUD_Y_M, BreachConfigCore.HUD_Z_M)
        for (eyeY in BreachConfigCore.HUD_CLEAR_EYES_M) {
            val eye = Vec3(0f, eyeY, GateConfigCore.GATE_AHEAD_M)
            val shadow = requireNotNull(BreachStaging.hudShadowTopM(eye, hud))
            assertTrue("eyes at $eyeY m: the HUD hides the gate up to $shadow m, its parts reach $top m", shadow > top)
        }
    }

    /** A gate node's height from the floor: the leaves and the gate's root stand on it. */
    private fun nodeY(name: String): Float {
        val node = gate["nodes"]!!.jsonArray.map { it.jsonObject }.first { it["name"]?.jsonPrimitive?.content == name }
        return node["translation"]?.jsonArray?.get(1)?.jsonPrimitive?.float ?: 0f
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
    }
}
