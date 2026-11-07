package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.settings.Settings
import com.uaybalam.adventio.data.StoreQueue
import com.uaybalam.adventio.data.settings.SettingsStore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The saved settings (FR-23, DATA-05), read on IO when the app starts (`settings_loaded`) and saved on every change.
 * Until the load ends, [settings] holds the defaults. Changes can be asked for from any thread.
 */
class SettingsRepository(
    private val store: SettingsStore,
    scope: CoroutineScope,
) {
    private val queue = StoreQueue("settings", scope)
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    init {
        queue.post {
            val loaded = store.load()
            _settings.value = loaded
            CyLog.evt(
                "settings_loaded",
                "sfx" to loaded.soundEffects,
                "text_scale" to loaded.textScale,
                "reduce_motion" to loaded.reduceMotion,
                "narration" to loaded.narration,
                "music" to loaded.music,
                "screen_size" to loaded.screenSize.name,
            )
        }
    }

    fun update(change: (Settings) -> Settings) {
        queue.post {
            val next = change(_settings.value)
            if (next != _settings.value) {
                _settings.value = next
                store.save(next)
            }
        }
    }
}
