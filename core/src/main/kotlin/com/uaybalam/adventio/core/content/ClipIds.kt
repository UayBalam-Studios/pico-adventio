package com.uaybalam.adventio.core.content

/**
 * Expected clip ids (FR-16): a story's intro, its prelude when it has one (2026-11-25), s1–s3, its option ids and
 * epilogue under `{storyId}/`. Companions have no clips (their entrance and rescue clips are descoped, 2026-10-19).
 */
object ClipIds {
    const val INTRO = "intro"
    const val PRELUDE = "prelude"
    const val EPILOGUE = "epilogue"

    fun storyClip(storyId: String, name: String): String = "$storyId/$name"

    fun story(story: Story): List<String> {
        val names =
            listOf(INTRO) + listOfNotNull(story.prelude?.let { PRELUDE }) + story.scenes.map { it.id } +
                story.scenes.flatMap { scene -> scene.options.map { it.id } } + EPILOGUE
        return names.map { storyClip(story.id, it) }
    }
}
