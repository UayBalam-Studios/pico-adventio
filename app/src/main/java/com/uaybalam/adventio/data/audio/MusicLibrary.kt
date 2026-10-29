package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import com.uaybalam.adventio.config.MusicConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Indexes `assets/music/` once on IO (2026-10-28): one `<name>.mp3` per score, with the exact names AssetManager needs.
 * Until the index is ready, and for a name without a file, there's no score.
 */
class MusicLibrary(
    private val assets: AssetManager,
    scope: CoroutineScope,
) {
    private val index = MutableStateFlow<Set<String>?>(null)

    init {
        scope.launch(Dispatchers.IO) { index.value = assets.list(MusicConfig.MUSIC_DIR).orEmpty().toSet() }
    }

    /** The asset path of the score named [name] (a story's `music`), or null when there's no such file. */
    fun resolve(name: String): String? {
        val file = name + MusicConfig.EXTENSION
        return if (file in index.value.orEmpty()) "${MusicConfig.MUSIC_DIR}/$file" else null
    }
}
