package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.SoundConfigCore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The positional sounds over the real assets (2026-11-18): every sound the app plays for the stories' creatures and the
 * catalog's props has a file in `sfx/` (a final one, or its `PH_` placeholder from tools/gen_placeholder_sfx.py), and
 * `sfx/` holds nothing else, in the exact lower-case names Android's AssetManager needs.
 */
class SfxFilesTest {
    private val files: Set<String> = TestContent.sfxDir.list().orEmpty().toSet()
    private val names = SoundConfigCore.names(TestContent.stories.mapNotNull { it.creature?.model })

    @Test
    fun everySound_hasAFile() {
        assertEquals(emptyList<String>(), names.filter { SoundConfigCore.fileFor(it, files) == null }.sorted())
    }

    @Test
    fun everyFile_isASoundTheAppPlays() {
        val known =
            names.flatMap { name -> SoundConfigCore.EXTENSIONS.map { name + it } + (SoundConfigCore.PLACEHOLDER_PREFIX + name + SoundConfigCore.PLACEHOLDER_EXTENSION) }.toSet()
        assertEquals(emptyList<String>(), files.filterNot { it in known }.sorted())
    }

    @Test
    fun theCatalogsEffectsAndDisplays_withASound_haveOne() {
        val effects = TestContent.catalog.props.mapNotNull { it.effect }.filter { it in SoundConfigCore.EFFECT_SOUNDS }
        val displays = TestContent.catalog.props.mapNotNull { it.display }.filter { it in SoundConfigCore.DISPLAY_SOUNDS }
        val sounds = effects.map { SoundConfigCore.EFFECT_SOUNDS.getValue(it) } + displays.map { SoundConfigCore.DISPLAY_SOUNDS.getValue(it) }
        assertEquals(emptyList<String>(), sounds.filter { SoundConfigCore.fileFor(it, files) == null })
    }
}
