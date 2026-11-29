package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The Last Word over the real assets (2026-11-29): `assets/minigame/stopword.json`, `nine_glyphs.json` and the three models
 * from tools/blender/build_nine_console.py. The models have every node the app moves, lights or copies; the measures agree
 * with StopWordConfigCore's copy, which the JVM tests play with; and every glyph can be drawn.
 */
class StopWordFilesTest {
    private val dir: File = TestContent.assetsDir.resolve("minigame")
    private val info = StopWordCodec.info(dir.resolve("stopword.json").readText())
    private val tongue = StopWordCodec.tongue(dir.resolve(info.files.glyphs).readText())

    @Test
    fun theModels_haveEveryNodeAndLightTheAppUses() {
        val console = glb(info.files.console)
        val lever = glb(info.files.lever)
        val cable = glb(info.files.cable)
        assertEquals(emptyList<String>(), info.nodes.consoleNodes.filterNot { it in names(console, "nodes") })
        assertEquals(emptyList<String>(), (info.nodes.leverNodes + info.shards).filterNot { it in names(lever, "nodes") })
        assertEquals(emptyList<String>(), info.nodes.cableNodes.filterNot { it in names(cable, "nodes") })
        assertEquals(emptyList<String>(), info.lights.filterNot { it in names(console, "materials") })
        assertTrue(info.shards.size in 30..60)
    }

    /** The lamp and the beacon are lit apart: each has a material of its own. */
    @Test
    fun theLampAndTheBeacon_haveTheirOwnLights() {
        val lever = glb(info.files.lever)
        val lamp = materialsOf(lever, info.nodes.lamp)
        val beacon = materialsOf(lever, info.nodes.beacon)
        assertEquals(1, lamp.size)
        assertEquals(1, beacon.size)
        assertTrue("$lamp and $beacon", lamp != beacon)
    }

    /** What the player sees at once: the console, the lever and all four cables reared up, near the gate's 68,000 triangles. */
    @Test
    fun theModels_keepToTheirTriangles() {
        val console = triangles(glb(info.files.console)).values.sum()
        val lever = triangles(glb(info.files.lever)).values.sum()
        val cable = triangles(glb(info.files.cable))
        val pose = Cables.pose(0, 1f, 0f, 0f, Vec3(0f, 1.5f, StopWordConfigCore.AHEAD_M))
        val lit = pose.links.indices.count { it % StopWordConfigCore.LIT_LINK_EVERY == 0 }
        val one = cable.getValue(info.nodes.head) + lit * cable.getValue(info.nodes.linkLit) + (pose.links.size - lit) * cable.getValue(info.nodes.link)
        val all = console + lever + StopWordConfigCore.CABLES * one
        println("The Last Word's triangles: console $console, lever $lever, a reared cable $one, all $all")
        assertTrue("$all triangles", all <= MAX_TRIANGLES)
    }

    @Test
    fun theTargets_areWhereTheirPartsAre() {
        near(StopWordCodec.vec(info.pads.left), StopWordCodec.vec(info.targets.padL.center))
        near(StopWordCodec.vec(info.pads.right), StopWordCodec.vec(info.targets.padR.center))
        val pane = info.targets.pane
        assertTrue(pane.center[1] + pane.size[1] / 2f > info.lever.strike[1] && pane.center[1] - pane.size[1] / 2f < info.lever.strike[1])
        assertEquals(info.lever.strike[2], pane.center[2], TOLERANCE_M)
        assertEquals("never too thin to point at", StopWordConfigCore.TARGET_MIN_M, pane.grown(StopWordConfigCore.TARGET_GROW, StopWordConfigCore.TARGET_MIN_M).z, 0f)
    }

    @Test
    fun theMeasures_agreeWithTheConfig() {
        near(Vec3(0f, StopWordConfigCore.SCREEN_Y_M, StopWordConfigCore.SCREEN_Z_M), StopWordCodec.vec(info.screen.center))
        assertEquals(listOf(StopWordConfigCore.SCREEN_W_M, StopWordConfigCore.SCREEN_H_M), info.screen.size)
        assertEquals(StopWordConfigCore.SCREEN_LEAN_DEG, info.screen.leanDeg, 0f)
        near(Vec3(StopWordConfigCore.AXLE_X_M, StopWordConfigCore.AXLE_Y_M, StopWordConfigCore.AXLE_Z_M), StopWordCodec.vec(info.lever.axle))
        near(Vec3(StopWordConfigCore.STRIKE_X_M, StopWordConfigCore.STRIKE_Y_M, StopWordConfigCore.STRIKE_Z_M), StopWordCodec.vec(info.lever.strike))
        assertEquals(StopWordConfigCore.LEVER_REST_DEG, info.lever.restDeg, 0f)
        assertEquals(StopWordConfigCore.LEVER_THROW_DEG, info.lever.throwDeg, 0f)
        assertEquals(StopWordConfigCore.LINK_PITCH_M, info.cable.pitch, 0f)
        assertEquals(StopWordConfigCore.HEAD_LENGTH_M, info.cable.headLength, 0f)
    }

    /** The handle hangs straight above its axle when upright, where the lever's rest starts from. */
    @Test
    fun theHandle_turnsAboutTheAxle() {
        near(StopWordCodec.vec(info.lever.handle), StopWordStaging.handle(0f))
    }

    @Test
    fun theWords_fitTheScreen() {
        assertTrue(StopWordConfigCore.WORDS_HALF_W_M < info.screen.size[0] / 2f)
        assertTrue(StopWordConfigCore.WORDS_TOP_M < info.screen.size[1] / 2f)
        assertTrue(StopWordConfigCore.WORDS_BOTTOM_M > -info.screen.size[1] / 2f)
    }

    @Test
    fun thePads_standEitherSideOfTheScreen_withinReachOfTheDesk() {
        val left = StopWordCodec.vec(info.pads.left)
        val right = StopWordCodec.vec(info.pads.right)
        assertTrue(left.x < 0f && right.x > 0f)
        assertEquals(left.x, -right.x, 1e-3f)
        for (pad in listOf(left, right)) {
            assertTrue(pad.y in 0.7f..0.9f)
            assertTrue(pad.z + info.pads.size[1] / 2f < StopWordConfigCore.DESK_FRONT_M)
            assertTrue(-pad.x + info.pads.size[0] / 2f < StopWordConfigCore.CONSOLE_HALF_W_M)
        }
    }

    @Test
    fun theTongue_hasEveryGlyphABoardCanUse() {
        assertEquals(StopWordConfigCore.GLYPHS, tongue.glyphs.size)
        assertEquals(tongue.glyphs.size, tongue.glyphs.map { it.id }.toSet().size)
        assertEquals(tongue.glyphs.size, tongue.glyphs.map { it.name }.toSet().size)
        assertEquals("no two glyphs look the same", tongue.glyphs.size, tongue.glyphs.map { it.paths to it.dots }.toSet().size)
        assertTrue(tongue.stroke > 0f)
    }

    /** Every path keeps to the commands the app's drawing reads, inside the glyphs' box (a curve's control may lie just outside). */
    @Test
    fun everyGlyph_canBeDrawn() {
        for (glyph in tongue.glyphs + tongue.query) {
            assertTrue(glyph.id, glyph.paths.isNotEmpty())
            for (path in glyph.paths) {
                assertTrue("${glyph.id}: $path", GlyphPaths.parse(path).first() is GlyphStep.Move)
                assertTrue("${glyph.id}: $path", path.startsWith("M"))
                assertTrue("${glyph.id}: $path", COMMANDS.matches(path))
                val numbers = NUMBER.findAll(path).map { it.value.toFloat() }.toList()
                assertTrue("${glyph.id}: $path", numbers.all { it in -CONTROL_OUT..BOX_H + CONTROL_OUT })
            }
            for (dot in glyph.dots) {
                assertEquals(glyph.id, 3, dot.size)
                assertTrue(glyph.id, dot[0] in 0f..BOX_W && dot[1] in 0f..BOX_H && dot[2] > 0f)
            }
        }
    }

    private fun glb(file: String): JsonObject {
        val bytes = dir.resolve(file).readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        return Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
    }

    private fun names(
        gltf: JsonObject,
        what: String,
    ): Set<String> = gltf[what]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.toSet()

    private fun primitives(
        gltf: JsonObject,
        node: JsonObject,
    ): List<JsonObject> {
        val mesh = node["mesh"]?.jsonPrimitive?.int ?: return emptyList()
        return gltf.getValue("meshes").jsonArray[mesh].jsonObject.getValue("primitives").jsonArray.map { it.jsonObject }
    }

    private fun materialsOf(
        gltf: JsonObject,
        name: String,
    ): Set<Int> {
        val node = gltf.getValue("nodes").jsonArray.map { it.jsonObject }.first { it["name"]?.jsonPrimitive?.content == name }
        return primitives(gltf, node).map { it.getValue("material").jsonPrimitive.int }.toSet()
    }

    /** Each node's triangles. */
    private fun triangles(gltf: JsonObject): Map<String, Int> =
        gltf.getValue("nodes").jsonArray.map { it.jsonObject }.associate { node ->
            val count = primitives(gltf, node).sumOf { gltf.getValue("accessors").jsonArray[it.getValue("indices").jsonPrimitive.int].jsonObject.getValue("count").jsonPrimitive.int / 3 }
            node.getValue("name").jsonPrimitive.content to count
        }

    private fun near(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(expected.x, actual.x, TOLERANCE_M)
        assertEquals(expected.y, actual.y, TOLERANCE_M)
        assertEquals(expected.z, actual.z, TOLERANCE_M)
    }

    private companion object {
        const val TOLERANCE_M = 0.0005f
        const val MAX_TRIANGLES = 85_000
        const val BOX_W = NineTongue.BOX_W
        const val BOX_H = NineTongue.BOX_H
        const val CONTROL_OUT = 6f
        val COMMANDS = Regex("[MLHVQZ0-9. -]+")
        val NUMBER = Regex("-?[0-9.]+")
    }
}
