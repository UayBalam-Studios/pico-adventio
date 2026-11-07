package com.uaybalam.adventio.core.settings

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import kotlin.math.abs

/**
 * The saved settings (FR-23, DATA-05). Sound effects play from Phase 5; Text size (UI-15) and Reduce motion (D-23)
 * apply from Phase 3. Narration (2026-10-27) plays the stories' voice tracks, and Music (2026-10-28) their scores.
 * Screen size (2026-11-07) sets how big the video screen stands in the window.
 * Language isn't here: Phase 4 keeps it in the platform's per-app locale (FR-25).
 */
data class Settings(
    val soundEffects: Boolean = true,
    val textScale: Float = SettingsConfig.DEFAULT_TEXT_SCALE,
    val reduceMotion: Boolean = false,
    val narration: Boolean = true,
    val music: Boolean = true,
    val screenSize: ScreenSize = ScreenSize.DEFAULT,
) {
    companion object {
        /** One of [SettingsConfig.TEXT_SCALES], or null when [value] is none of them. */
        fun textScaleOrNull(value: Float): Float? = SettingsConfig.TEXT_SCALES.firstOrNull { abs(it - value) < SettingsConfig.TEXT_SCALE_TOLERANCE }

        /** A stored text scale that isn't one of the choices reads as 100%. */
        fun textScaleOf(value: Float): Float = textScaleOrNull(value) ?: SettingsConfig.DEFAULT_TEXT_SCALE
    }
}
