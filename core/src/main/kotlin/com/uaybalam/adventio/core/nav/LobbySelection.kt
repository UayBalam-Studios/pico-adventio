package com.uaybalam.adventio.core.nav

/** The picks that set up a run (FR-02). The difficulty is the story's (2026-10-20). */
data class LobbySelection(
    val companionId: String? = null,
    val genreId: String? = null,
    val storyId: String? = null,
) {
    fun withCompanion(companionId: String): LobbySelection = copy(companionId = companionId)

    /** Changing the genre clears the story. */
    fun withGenre(genreId: String): LobbySelection = if (genreId == this.genreId) this else copy(genreId = genreId, storyId = null)

    /** Picking a story also picks its genre. */
    fun withStory(storyId: String, genreId: String): LobbySelection = copy(genreId = genreId, storyId = storyId)

    fun beginEnabled(storyValid: Boolean = true): Boolean = companionId != null && genreId != null && storyId != null && storyValid
}
