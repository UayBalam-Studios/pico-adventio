package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.run.Difficulty
import kotlinx.serialization.Serializable

/**
 * A story (§6.2, §6.4). Player-facing fields: title, logline, setting.intro, scene situation and hint, option
 * text and outcome, epilogue text. The other text fields are shot briefs and are never shown.
 *
 * [difficulty] is the story's own since 2026-10-20 (the lobby no longer asks for one), NORMAL when the file has
 * none. It stays a string so an unknown name is a validation error (FR-21); [level] is null then.
 *
 * [swingDuring] lists the moments when the story's swinging props move (2026-10-22): `intro`, scene ids and
 * `epilogue`. They hang still the rest of the time.
 *
 * [music] names the story's score (2026-10-28): `assets/music/<music>.mp3`, which loops under the whole run. Stories
 * may share a score; a story without one plays none.
 */
@Serializable
data class Story(
    val id: String,
    val genre: String,
    val difficulty: String = "NORMAL",
    val title: String,
    val logline: String,
    val setting: Setting,
    val props: List<PropRef> = emptyList(),
    val swingDuring: List<String> = emptyList(),
    val music: String? = null,
    val scenes: List<Scene>,
    val epilogue: Epilogue,
) {
    val level: Difficulty? get() = Difficulty.entries.firstOrNull { it.name == difficulty }

    fun scene(index: Int): Scene = scenes[index]

    fun option(optionId: String): Option? = scenes.firstNotNullOfOrNull { scene -> scene.options.firstOrNull { it.id == optionId } }
}

@Serializable
data class Setting(val intro: String, val anchor: String, val video: String, val audio: String)

/** A scene shows 2 or 3 options, at least one safe and one losing (2026-10-20). */
@Serializable
data class Scene(
    val id: String,
    val situation: String,
    val video: String,
    val hint: String,
    val options: List<Option>,
)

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

/**
 * `slot` stays a string so an unknown slot is a validation error (FR-21); [theaterSlot] is null then. A story's prop may
 * have a [room] spot (branch room-stage-props, 2026-10-26): where it stands while the story's props stand around the
 * user's room; without one it stands at its slot's default spot. A story's prop without a slot (2026-10-28) is a
 * room-only prop: it needs a room spot, and stands only in the room, never around the window.
 */
@Serializable
data class PropRef(val asset: String, val slot: String? = null, val yawDeg: Float = 0f, val room: RoomSpot? = null) {
    val theaterSlot: TheaterSlot? get() = TheaterSlot.entries.firstOrNull { it.name == slot }
}

/**
 * A prop's spot in the room, set in the content editor, relative to the theater window and on the floor: [x] meters
 * right of the screen's center line, [z] meters from the screen plane toward the user (negative: behind the screen),
 * turned [yawDeg] about the vertical (0 faces the same way as the screen, toward the user, as a window yaw does).
 */
@Serializable
data class RoomSpot(val x: Float, val z: Float, val yawDeg: Float = 0f)
