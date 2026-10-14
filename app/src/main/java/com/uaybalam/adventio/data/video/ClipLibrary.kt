package com.uaybalam.adventio.data.video

import android.content.res.AssetManager
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A clip as bundled (FR-16): asset paths of its video and thumbnail; [placeholder] when what's there is `PH_`. */
data class ClipAsset(val clipId: String, val video: String?, val thumbnail: String?, val placeholder: Boolean)

/**
 * Indexes `assets/video/` once on IO (FR-16): one folder per story and per companion. For each clip
 * `<name>.mp4` beats `<name>.mov` beats `PH_<name>.mp4`, and `<name>.jpg` beats `PH_<name>.jpg`, so final
 * clips replace placeholders by name. Debug builds can hide one clip (DBG `hide_clip`): its video is missing.
 */
class ClipLibrary(
    private val assets: AssetManager,
    scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val index = MutableStateFlow<Map<String, Set<String>>?>(null)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private var indexMs = 0L

    @Volatile
    var hiddenClip: String? = null

    init {
        scope.launch(Dispatchers.IO) {
            val startedAt = clock()
            index.value = build()
            indexMs = clock() - startedAt
            _ready.value = true
        }
    }

    fun resolve(clipId: String): ClipAsset {
        val folder = clipId.substringBeforeLast('/')
        val name = clipId.substringAfterLast('/')
        val files = index.value?.get(folder).orEmpty()
        val video = if (clipId == hiddenClip) null else listOf("$name.mp4", "$name.mov", "PH_$name.mp4").firstOrNull { it in files }
        val thumbnail = listOf("$name.jpg", "PH_$name.jpg").firstOrNull { it in files }
        return ClipAsset(
            clipId = clipId,
            video = video?.let { "$ROOT/$folder/$it" },
            thumbnail = thumbnail?.let { "$ROOT/$folder/$it" },
            placeholder = (video ?: thumbnail)?.startsWith("PH_") == true,
        )
    }

    /** `clips_indexed final ph missing ms` over the clip ids the loaded content expects. */
    fun report(expected: List<String>) {
        val assets = expected.map(::resolve)
        CyLog.evt(
            "clips_indexed",
            "final" to assets.count { it.video != null && !it.placeholder },
            "ph" to assets.count { it.video != null && it.placeholder },
            "missing" to assets.count { it.video == null },
            "ms" to indexMs,
        )
    }

    private fun build(): Map<String, Set<String>> =
        buildMap {
            for (folder in assets.list(ROOT).orEmpty()) {
                if (folder == ClipIds.COMPANIONS_FOLDER) {
                    for (companion in assets.list("$ROOT/$folder").orEmpty()) {
                        put("$folder/$companion", assets.list("$ROOT/$folder/$companion").orEmpty().toSet())
                    }
                } else {
                    put(folder, assets.list("$ROOT/$folder").orEmpty().toSet())
                }
            }
        }

    private companion object {
        const val ROOT = "video"
    }
}
