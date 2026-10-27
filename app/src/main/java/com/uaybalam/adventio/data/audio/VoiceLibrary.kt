package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import com.uaybalam.adventio.config.NarrationConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Indexes `assets/voice/` once on IO (2026-10-27): one folder per story, one `<clip name>.mp3` per voiced beat, with
 * the exact names AssetManager needs. Until the index is ready, and for a beat without a file, there's no track.
 */
class VoiceLibrary(
    private val assets: AssetManager,
    scope: CoroutineScope,
) {
    private val index = MutableStateFlow<Map<String, Set<String>>?>(null)

    init {
        scope.launch(Dispatchers.IO) { index.value = build() }
    }

    /** The asset path of [track] (a clip name) for [storyId], or null when it has no voice. */
    fun resolve(
        storyId: String,
        track: String,
    ): String? {
        val file = track + NarrationConfig.EXTENSION
        return if (file in index.value?.get(storyId).orEmpty()) "${NarrationConfig.VOICE_DIR}/$storyId/$file" else null
    }

    private fun build(): Map<String, Set<String>> =
        buildMap {
            for (folder in assets.list(NarrationConfig.VOICE_DIR).orEmpty()) {
                put(folder, assets.list("${NarrationConfig.VOICE_DIR}/$folder").orEmpty().toSet())
            }
        }
}
