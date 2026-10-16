package com.uaybalam.adventio.data.art

import android.content.res.AssetManager
import com.uaybalam.adventio.config.ArtConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where optional art comes from (§6.10, D-21): an asset path, or null, and then placeholder art shows (UI-13). */
interface ArtSource {
    val ready: StateFlow<Boolean>

    fun companion(id: String): String?

    fun genre(id: String): String?
}

/**
 * The PNGs in `art/companions/` and `art/genres/`. A file counts only when it is named exactly `<id>.png`, as
 * Android's AssetManager matches names exactly. [list] returns a folder's file names, or null when it is missing.
 */
class ArtIndex(private val companions: Set<String>, private val genres: Set<String>) {
    fun companion(id: String): String? = path(ArtConfig.COMPANIONS, companions, id)

    fun genre(id: String): String? = path(ArtConfig.GENRES, genres, id)

    private fun path(folder: String, names: Set<String>, id: String): String? {
        val name = id + ArtConfig.EXTENSION
        return if (name in names) "${ArtConfig.ROOT}/$folder/$name" else null
    }

    companion object {
        fun build(list: (String) -> Array<String>?): ArtIndex =
            ArtIndex(
                companions = list("${ArtConfig.ROOT}/${ArtConfig.COMPANIONS}").orEmpty().toSet(),
                genres = list("${ArtConfig.ROOT}/${ArtConfig.GENRES}").orEmpty().toSet(),
            )
    }
}

/**
 * Bundled art (§6.10), listed once on IO at start. Debug builds log `art_missing kind id` the first time an id
 * has no art, once per id and process.
 */
class BundledArtSource(
    private val assets: AssetManager,
    scope: CoroutineScope,
    private val logMissing: Boolean,
) : ArtSource {
    @Volatile
    private var index: ArtIndex? = null
    private val _ready = MutableStateFlow(false)
    override val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val reported = mutableSetOf<String>()

    init {
        scope.launch(Dispatchers.IO) {
            index = ArtIndex.build { dir -> assets.list(dir) }
            _ready.value = true
        }
    }

    override fun companion(id: String): String? = lookup(KIND_COMPANION, id) { companion(id) }

    override fun genre(id: String): String? = lookup(KIND_GENRE, id) { genre(id) }

    private fun lookup(kind: String, id: String, find: ArtIndex.() -> String?): String? {
        val current = index ?: return null
        val path = current.find()
        if (path == null && logMissing && synchronized(reported) { reported.add("$kind/$id") }) {
            CyLog.evt("art_missing", "kind" to kind, "id" to id)
        }
        return path
    }

    private companion object {
        const val KIND_COMPANION = "companion"
        const val KIND_GENRE = "genre"
    }
}
