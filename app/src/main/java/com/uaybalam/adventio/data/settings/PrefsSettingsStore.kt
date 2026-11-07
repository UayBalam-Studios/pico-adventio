package com.uaybalam.adventio.data.settings

import android.content.Context
import androidx.core.content.edit
import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.core.settings.Settings

/** Where the settings live (FR-23). Called on IO only. */
interface SettingsStore {
    fun load(): Settings

    fun save(settings: Settings)
}

/**
 * SharedPreferences `adventio_prefs` (DATA-05): `sfx`, `text_scale`, `reduce_motion`, `narration`, `music` and `screen_size`.
 * There is no `video_volume`, since clip audio is never played. A text scale that isn't one of the choices reads as 100%,
 * and a screen size that isn't one of the sizes as the default.
 */
class PrefsSettingsStore(private val context: Context) : SettingsStore {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    override fun load(): Settings {
        val defaults = Settings()
        return Settings(
            soundEffects = prefs.getBoolean(KEY_SFX, defaults.soundEffects),
            textScale = Settings.textScaleOf(prefs.getFloat(KEY_TEXT_SCALE, SettingsConfig.DEFAULT_TEXT_SCALE)),
            reduceMotion = prefs.getBoolean(KEY_REDUCE_MOTION, defaults.reduceMotion),
            narration = prefs.getBoolean(KEY_NARRATION, defaults.narration),
            music = prefs.getBoolean(KEY_MUSIC, defaults.music),
            screenSize = ScreenSize.fromName(prefs.getString(KEY_SCREEN_SIZE, null)),
        )
    }

    override fun save(settings: Settings) {
        prefs.edit(commit = true) {
            putBoolean(KEY_SFX, settings.soundEffects)
            putFloat(KEY_TEXT_SCALE, settings.textScale)
            putBoolean(KEY_REDUCE_MOTION, settings.reduceMotion)
            putBoolean(KEY_NARRATION, settings.narration)
            putBoolean(KEY_MUSIC, settings.music)
            putString(KEY_SCREEN_SIZE, settings.screenSize.name)
        }
    }

    private companion object {
        const val PREFS = "adventio_prefs"
        const val KEY_SFX = "sfx"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_REDUCE_MOTION = "reduce_motion"
        const val KEY_NARRATION = "narration"
        const val KEY_MUSIC = "music"
        const val KEY_SCREEN_SIZE = "screen_size"
    }
}
