package com.uaybalam.adventio.core.content

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The prop models over the real assets (§6.6): every catalog entry has a model the app can load (its final `file`,
 * or its `ph` placeholder), and every model in `props/` belongs to an entry. File names must match exactly, as
 * Android's AssetManager requires. The content editor's Props tab keeps both sides in step. A prop's effect has its
 * bundle in `assets/`; so does a prop's display, whose name is also a material of the prop's model.
 */
class PropFilesTest {
    private val files: Set<String> = TestContent.propsDir.list().orEmpty().toSet()

    @Test
    fun everyCatalogProp_hasAModel() {
        val missing = TestContent.catalog.props.filter { it.file !in files && (it.ph == null || it.ph !in files) }.map { it.id }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun everyModel_belongsToACatalogProp() {
        val known =
            TestContent.catalog.props.flatMap { prop ->
                listOfNotNull(prop.file, prop.ph, prop.ph?.removeSuffix(GLB)?.plus("_unlit$GLB"))
            }.toSet()
        assertEquals(emptyList<String>(), files.filter { it.endsWith(GLB) && it !in known }.sorted())
    }

    /** A prop's particle effect (2026-10-26) is a bundle `pico-cli editor pack` put in `assets/`. */
    @Test
    fun everyEffect_hasItsBundle() {
        val missing = TestContent.catalog.props.mapNotNull { it.effect }.distinct().filterNot { TestContent.assetsDir.resolve(it + BUNDLE).isFile }
        assertEquals(emptyList<String>(), missing)
    }

    /** A prop's display (2026-11-09) is a bundle `pico-cli editor pack` put in `assets/`, with its shader graph. */
    @Test
    fun everyDisplay_hasItsBundle() {
        val missing = TestContent.catalog.props.mapNotNull { it.display }.distinct().filterNot { TestContent.assetsDir.resolve(it + BUNDLE).isFile }
        assertEquals(emptyList<String>(), missing)
    }

    /** The app finds a display's screens by their material's name in the model it loads (the final file, else the placeholder). */
    @Test
    fun everyDisplay_namesAMaterialOfItsModel() {
        val missing =
            TestContent.catalog.props.filter { it.display != null }.filterNot { prop ->
                val file = if (prop.file in files) prop.file else prop.ph
                file != null && prop.display in glbMaterialNames(TestContent.propsDir.resolve(file))
            }.map { "${it.id}: ${it.display}" }
        assertEquals(emptyList<String>(), missing)
    }

    /** The names of a GLB's materials, from its JSON chunk (glTF 2.0 binary: a 12-byte header, then the JSON chunk). */
    private fun glbMaterialNames(file: File): List<String> {
        val bytes = file.readBytes()
        val length = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(12)
        val gltf = Json.parseToJsonElement(String(bytes, 20, length, Charsets.UTF_8)).jsonObject
        return gltf["materials"]?.jsonArray.orEmpty().map { it.jsonObject["name"]?.jsonPrimitive?.content.orEmpty() }
    }

    private companion object {
        const val GLB = ".glb"
        const val BUNDLE = ".bundle"
    }
}
