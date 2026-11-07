package com.uaybalam.adventio.core.settings

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** FR-23, DATA-05: the text scales a saved setting can hold, and the screen size (2026-11-07). */
class SettingsTest {
    @Test
    fun textScales_areTheThreeChoices() {
        assertEquals(listOf(1f, 1.25f, 1.5f), SettingsConfig.TEXT_SCALES)
        assertEquals(
            Settings(soundEffects = true, textScale = 1f, reduceMotion = false, narration = true, music = true, screenSize = ScreenSize.MEDIUM),
            Settings(),
        )
    }

    @Test
    fun anUnknownTextScale_readsAs100Percent() {
        assertEquals(1.25f, Settings.textScaleOf(1.25f))
        assertEquals(1.5f, Settings.textScaleOf(1.5000001f))
        assertEquals(1f, Settings.textScaleOf(2f))
        assertEquals(1f, Settings.textScaleOf(Float.NaN))
        assertNull(Settings.textScaleOrNull(1.3f))
    }
}
