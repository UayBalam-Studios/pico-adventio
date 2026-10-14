package com.uaybalam.adventio.core.content

/**
 * Expected clip ids (FR-16): a story's intro, s1–s3, its 9 option ids and epilogue under `{storyId}/`; a
 * companion's presentation, plus rescue for GUARD and GAMBLE, under `companions/{companionId}/`.
 */
object ClipIds {
    const val INTRO = "intro"
    const val EPILOGUE = "epilogue"
    const val PRESENTATION = "presentation"
    const val RESCUE = "rescue"
    const val COMPANIONS_FOLDER = "companions"

    fun storyClip(storyId: String, name: String): String = "$storyId/$name"

    fun companionClip(companionId: String, name: String): String = "$COMPANIONS_FOLDER/$companionId/$name"

    fun story(story: Story): List<String> {
        val names = listOf(INTRO) + story.scenes.map { it.id } + story.scenes.flatMap { scene -> scene.options.map { it.id } } + EPILOGUE
        return names.map { storyClip(story.id, it) }
    }

    fun companion(companion: Companion): List<String> {
        val names = if (companion.ability.abilityKind?.rescues == true) listOf(PRESENTATION, RESCUE) else listOf(PRESENTATION)
        return names.map { companionClip(companion.id, it) }
    }
}
