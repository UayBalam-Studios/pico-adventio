package com.uaybalam.adventio.core.creature

import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.content.TestContent
import kotlinx.serialization.json.Json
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
 * The creatures over the real assets (2026-10-29): every story's creature has its model (`creatures/<model>.glb`) and
 * its timing (`creatures/<model>.json`), the model holds every clip by name, and the roam loop closes on itself.
 */
class CreatureFilesTest {
    private val dir: File = TestContent.assetsDir.resolve(FOLDER)
    private val models = TestContent.stories.mapNotNull { it.creature?.model }.distinct()

    @Test
    fun everyStoryCreature_hasItsModelAndTiming() {
        val missing = models.flatMap { m -> listOf("$m.glb", "$m.json") }.filterNot { dir.resolve(it).isFile }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun everyModel_hasEveryClip_namedInItsGlb_andTiming() {
        for (model in models) {
            val named = glbAnimationNames(dir.resolve("$model.glb"))
            assertEquals(model, emptyList<String>(), CreatureConfigCore.CLIPS.filterNot { it in named })
            val info = CreatureCodec.info(dir.resolve("$model.json").readText())
            assertEquals(model, emptyList<String>(), CreatureConfigCore.CLIPS.filter { info.clip(it) == null })
        }
    }

    @Test
    fun theRoamLoop_closesOnItself() {
        for (model in models) {
            val track = CreatureCodec.info(dir.resolve("$model.json").readText()).roam
            val start = track.at(0f)
            val end = track.at(track.seconds - 1e-4f)
            assertTrue(model, kotlin.math.abs(start.position.x - end.position.x) < 0.02f && kotlin.math.abs(start.position.z - end.position.z) < 0.02f)
        }
    }

    /**
     * The flame baked into a model: the app hides its materials by name while the Editor's fire layer carries the breath
     * (2026-11-24), so a rebuilt model must keep them, or the blobs would burn beside the layer.
     */
    @Test
    fun everyModel_keepsItsBakedFireMaterials_forTheAppToHide() {
        for (model in models) {
            val named = glbMaterialNames(dir.resolve("$model.glb")).filter { it.startsWith(CreatureConfigCore.FIRE_MATERIAL_PREFIX) }
            assertEquals(model, CreatureConfigCore.FIRE_MATERIALS, named.size)
        }
    }

    /** The names of a GLB's animations, from its JSON chunk (glTF 2.0 binary: a 12-byte header, then the JSON chunk). */
    private fun glbAnimationNames(file: File): List<String> = glbNames(file, "animations")

    private fun glbMaterialNames(file: File): List<String> = glbNames(file, "materials")

    private fun glbNames(
        file: File,
        key: String,
    ): List<String> {
        val bytes = file.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val length = buffer.getInt(12)
        val gltf = Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
        return gltf[key]?.jsonArray.orEmpty().map { it.jsonObject["name"]?.jsonPrimitive?.content.orEmpty() }
    }

    private companion object {
        const val FOLDER = "creatures"
    }
}
