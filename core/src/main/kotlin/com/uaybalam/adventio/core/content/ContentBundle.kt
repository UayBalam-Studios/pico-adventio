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
}
