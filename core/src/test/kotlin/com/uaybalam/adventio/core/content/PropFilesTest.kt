package com.uaybalam.adventio.core.content

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The prop models over the real assets (§6.6): every catalog entry has a model the app can load (its final `file`,
 * or its `ph` placeholder), and every model in `props/` belongs to an entry. File names must match exactly, as
 * Android's AssetManager requires. The content editor's Props tab keeps both sides in step. A prop's effect has its
 * bundle in `assets/`.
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

    private companion object {
        const val GLB = ".glb"
        const val BUNDLE = ".bundle"
    }
}
