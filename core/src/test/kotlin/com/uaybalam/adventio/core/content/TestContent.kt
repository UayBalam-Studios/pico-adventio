package com.uaybalam.adventio.core.content

import java.io.File

/**
 * The real app assets, located through the system properties `core/build.gradle.kts` sets for tests. The
 * content editor (tools/content_editor) changes them; tests that need particular content use [Fixtures].
 */
object TestContent {
    val contentDir: File = dir("contentDir")
    val propsDir: File = dir("propsDir")
    val videoDir: File = dir("videoDir")

    /** `assets/voice` (2026-10-27): a story's voice tracks, `voice/<storyId>/<clip name>.mp3`. */
    val voiceDir: File = dir("voiceDir")

    /** `assets/music` (2026-10-28): the scores stories name in `music`, `music/<name>.mp3`. */
    val musicDir: File = dir("musicDir")

    /** `assets/sfx` (2026-11-18): the creature's and the props' sounds, `sfx/<name>.<mp3|ogg|wav>` or `sfx/PH_<name>.wav`. */
    val sfxDir: File = dir("sfxDir")

    /** `app/src/main/assets`, where Spatial Editor bundles go (`pico-cli editor pack`). */
    val assetsDir: File get() = propsDir.parentFile

    val genres: List<Genre> by lazy { ContentCodec.genres(contentDir.resolve("genres.json").readText()) }
    val companions: List<Companion> by lazy { ContentCodec.companions(contentDir.resolve("companions.json").readText()) }
    val catalog: PropCatalog by lazy { ContentCodec.catalog(propsDir.resolve("catalog.json").readText()) }
    val lobby: Lobby by lazy { ContentCodec.lobby(contentDir.resolve("lobby.json").readText()) }
    val stories: List<Story> by lazy {
        contentDir.resolve("stories").listFiles { file -> file.extension == "json" }.orEmpty().sortedBy { it.name }.map { ContentCodec.story(it.readText()) }
    }

    /** `docs/video/pending-clips.txt`: the clip ids that have no video yet, one per line; `#` starts a comment. */
    val pendingClips: Set<String> by lazy {
        file("pendingClips").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
    }

    private fun dir(property: String): File = path(property).also { check(it.isDirectory) { "$property is not a directory: $it" } }

    private fun file(property: String): File = path(property).also { check(it.isFile) { "$property is not a file: $it" } }

    private fun path(property: String): File =
        File(System.getProperty(property) ?: error("system property $property is not set; run the tests through Gradle"))
}
