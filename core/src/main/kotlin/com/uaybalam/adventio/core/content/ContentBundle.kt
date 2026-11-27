package com.uaybalam.adventio.core.content

/** Everything the app reads from `assets/content/` and `assets/props/catalog.json` (FR-20), already validated. */
data class ContentBundle(
    val genres: List<Genre>,
    val companions: List<Companion>,
    val stories: List<Story>,
    val catalog: PropCatalog,
    val lobby: Lobby = Lobby(),
) {
    fun genre(id: String?): Genre? = genres.firstOrNull { it.id == id }

    fun companion(id: String?): Companion? = companions.firstOrNull { it.id == id }

    fun story(id: String?): Story? = stories.firstOrNull { it.id == id }

    fun storiesFor(genreId: String?): List<Story> = stories.filter { it.genre == genreId }

    /**
     * What the app runs on (the human's request, 2026-11-27): this bundle without its hidden genres and hidden stories,
     * and without the stories of a hidden genre. Everything downstream (the lobby's pages, the last picks, Resume, the
     * won count, DBG `genre` and `story`) then knows only what's shown. Hidden content was validated with the rest.
     */
    fun shown(): ContentBundle {
        val genres = genres.filterNot { it.hidden }
        val genreIds = genres.map { it.id }.toSet()
        return copy(genres = genres, stories = stories.filter { !it.hidden && it.genre in genreIds })
    }
}
