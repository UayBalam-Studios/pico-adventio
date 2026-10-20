package com.uaybalam.adventio.core.content

/**
 * A frozen copy of the content (`core/src/test/resources/fixtures/`, 2026-10-14) for tests that depend on
 * particular stories and companions. The content editor never touches it, so editing the real content can't
 * break those tests; [TestContent] still checks the real files.
 */
object Fixtures {
    val genres: List<Genre> by lazy { ContentCodec.genres(text("content/genres.json")) }
    val companions: List<Companion> by lazy { ContentCodec.companions(text("content/companions.json")) }
    val catalog: PropCatalog by lazy { ContentCodec.catalog(text("props/catalog.json")) }
    val sunlitGrove: Story by lazy { ContentCodec.story(text("content/stories/fantasy-sunlit-grove.json")) }
    val lobby: Lobby by lazy { ContentCodec.lobby(text("content/lobby.json")) }

    fun companion(id: String): Companion = companions.first { it.id == id }

    private fun text(path: String): String =
        requireNotNull(Fixtures::class.java.getResource("/fixtures/$path")) { "missing test fixture $path" }.readText()
}
