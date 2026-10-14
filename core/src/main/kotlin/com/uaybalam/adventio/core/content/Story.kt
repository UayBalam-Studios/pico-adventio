package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.TheaterSlot
import kotlinx.serialization.Serializable

/**
 * A story (§6.2, §6.4). Player-facing fields: title, logline, setting.intro, scene situation and hint, option
 * text and outcome, epilogue text. The other text fields are shot briefs and are never shown.
 */
@Serializable
data class Story(
    val id: String,
    val genre: String,
    val title: String,
    val logline: String,
    val setting: Setting,
    val props: List<PropRef> = emptyList(),
    val scenes: List<Scene>,
    val epilogue: Epilogue,
) {
    fun scene(index: Int): Scene = scenes[index]

    fun option(optionId: String): Option? = scenes.firstNotNullOfOrNull { scene -> scene.options.firstOrNull { it.id == optionId } }
}

@Serializable
data class Setting(val intro: String, val anchor: String, val video: String, val audio: String)

@Serializable
data class Scene(
    val id: String,
    val situation: String,
    val video: String,
    val hint: String,
    val options: List<Option>,
) {
    val losingOption: Option? get() = options.singleOrNull { it.losing }
}

@Serializable
data class Option(
    val id: String,
    val text: String,
    val losing: Boolean,
    val outcome: String,
    val video: String,
)

@Serializable
data class Epilogue(val text: String, val video: String)

/** `slot` stays a string so an unknown slot is a validation error (FR-21); [theaterSlot] is null then. */
@Serializable
data class PropRef(val asset: String, val slot: String, val yawDeg: Float = 0f) {
    val theaterSlot: TheaterSlot? get() = TheaterSlot.entries.firstOrNull { it.name == slot }
}
