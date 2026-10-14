package com.uaybalam.adventio.core.content

import java.io.File

/** The real app assets, located through the system properties `core/build.gradle.kts` sets for tests. */
object TestContent {
    val contentDir: File = dir("contentDir")
    val propsDir: File = dir("propsDir")
    val videoDir: File = dir("videoDir")

    val genres: List<Genre> by lazy { ContentCodec.genres(contentDir.resolve("genres.json").readText()) }
    val companions: List<Companion> by lazy { ContentCodec.companions(contentDir.resolve("companions.json").readText()) }
    val catalog: PropCatalog by lazy { ContentCodec.catalog(propsDir.resolve("catalog.json").readText()) }
    val stories: List<Story> by lazy {
        contentDir.resolve("stories").listFiles { file -> file.extension == "json" }.orEmpty().sortedBy { it.name }.map { ContentCodec.story(it.readText()) }
    }

    val sunlitGrove: Story get() = stories.first { it.id == "fantasy-sunlit-grove" }

    fun companion(id: String): Companion = companions.first { it.id == id }

    private fun dir(property: String): File {
        val path = System.getProperty(property) ?: error("system property $property is not set; run the tests through Gradle")
        return File(path).also { check(it.isDirectory) { "$property is not a directory: $path" } }
    }
}
