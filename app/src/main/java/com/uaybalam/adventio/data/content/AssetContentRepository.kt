package com.uaybalam.adventio.data.content

import android.content.res.AssetManager
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.ContentCodec
import com.uaybalam.adventio.core.content.ContentValidator
import com.uaybalam.adventio.core.content.Lobby
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The content the app runs on (FR-20, §3 loading and error states). */
sealed interface ContentState {
    data object Loading : ContentState

    data class Ready(val bundle: ContentBundle, val skipped: Int) : ContentState

    data class Failed(val reason: String) : ContentState
}

interface ContentRepository {
    val state: StateFlow<ContentState>
}

/**
 * Reads `content/genres.json`, `content/companions.json`, every `content/stories/` file,
 * `content/lobby.json` and `props/catalog.json` on IO at app start, then validates them (FR-21). An invalid story
 * is skipped (`story_invalid`); a missing or invalid lobby shows no lobby props (`lobby_invalid`); invalid genres,
 * companions or catalog fail the whole load. Hidden genres and stories (2026-11-27) are validated with the rest, then
 * left out of the bundle ([ContentBundle.shown], `content_hidden`).
 */
class AssetContentRepository(
    private val assets: AssetManager,
    scope: CoroutineScope,
    private val clock: () -> Long,
) : ContentRepository {
    private val _state = MutableStateFlow<ContentState>(ContentState.Loading)
    override val state: StateFlow<ContentState> = _state.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { _state.value = load() }
    }

    private fun load(): ContentState {
        val startedAt = clock()
        return try {
            val genres = ContentCodec.genres(read(GENRES))
            val companions = ContentCodec.companions(read(COMPANIONS))
            val catalog = ContentCodec.catalog(read(CATALOG))
            val errors = ContentValidator.genres(genres) + ContentValidator.companions(companions) + ContentValidator.catalog(catalog)
            if (errors.isNotEmpty()) return failed(errors.first().toString())
            val genreIds = genres.map { it.id }.toSet()
            val stories = mutableListOf<Story>()
            var skipped = 0
            for (file in assets.list(STORIES).orEmpty().filter { it.endsWith(".json") }.sorted()) {
                val story = runCatching { ContentCodec.story(read("$STORIES/$file")) }.getOrNull()
                val reason =
                    when {
                        story == null -> "unreadable"
                        stories.any { it.id == story.id } -> "duplicate id"
                        else -> ContentValidator.story(story, genreIds, catalog).firstOrNull()?.toString()
                    }
                if (story == null || reason != null) {
                    CyLog.evt("story_invalid", "id" to (story?.id ?: file), "reason" to reason)
                    skipped++
                } else {
                    stories += story
                }
            }
            val lobby = readLobby(catalog)
            CyLog.evt(
                "content_loaded",
                "genres" to genres.size,
                "companions" to companions.size,
                "stories" to stories.size,
                "skipped" to skipped,
                "lobby_props" to lobby.props.size,
                "ms" to clock() - startedAt,
            )
            val all = ContentBundle(genres.sortedBy { it.order }, companions, stories, catalog, lobby)
            val bundle = all.shown()
            if (bundle != all) {
                CyLog.evt(
                    "content_hidden",
                    "genres" to all.genres.filter { it !in bundle.genres }.joinToString(",") { it.id }.ifEmpty { null },
                    "stories" to all.stories.filter { it !in bundle.stories }.joinToString(",") { it.id },
                    "shown" to bundle.stories.size,
                )
            }
            ContentState.Ready(bundle, skipped)
        } catch (e: Exception) {
            failed("${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** The lobby's props are decorative: a missing or invalid file never fails the load, it just shows none. */
    private fun readLobby(catalog: PropCatalog): Lobby {
        val lobby =
            runCatching { ContentCodec.lobby(read(LOBBY)) }.getOrElse {
                CyLog.evt("lobby_invalid", "reason" to "${it.javaClass.simpleName}: ${it.message}")
                return Lobby()
            }
        ContentValidator.lobby(lobby, catalog).firstOrNull()?.let {
            CyLog.evt("lobby_invalid", "reason" to it.toString())
            return Lobby()
        }
        return lobby
    }

    private fun failed(reason: String): ContentState {
        CyLog.evt("content_failed", "reason" to reason)
        return ContentState.Failed(reason)
    }

    private fun read(path: String): String = assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }

    private companion object {
        const val GENRES = "content/genres.json"
        const val COMPANIONS = "content/companions.json"
        const val STORIES = "content/stories"
        const val LOBBY = "content/lobby.json"
        const val CATALOG = "props/catalog.json"
    }
}
