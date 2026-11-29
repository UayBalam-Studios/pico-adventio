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
 * may share a score; a story without one plays none. [openingMusic] (the human's request, 2026-11-26) names another
 * track from the same folder for the story's opening: it loops from the intro through the gate until the story starts
 * (its prelude, or scene 1), where the score takes over with a crossfade (MusicMoments.opening).
 * [creature] is a creature that flies around the room while the story plays (2026-10-29): Rukul in Rukul's Wrath.
 *
 * [prelude] is an optional beat between the intro and the first scene (the human's decision, 2026-11-25: Rukul's Wrath
 * opens with the scouts' warning, then the prelude shows the siege arriving). A story without one goes from its intro
 * straight to scene 1.
 *
 * [gate] is an optional mini-game between the intro and the prelude (Gatehouse Lockdown, the human's decisions,
 * 2026-11-25): win it and the story goes on; lose it and its outcome plays like a losing pick's.
 *
 * A [hidden] story (the human's request, 2026-11-27) stays in the files and passes validation, but the app leaves it out
 * ([ContentBundle.shown]), so the lobby never offers it; so does a story whose genre is hidden. It comes last so the
 * class's positional uses keep their meaning; the files write it after `difficulty`.
 *
 * [breach] is an optional mini-game between two scenes (Hold the Gate, the human's request, 2026-11-27): after the scene
 * it names, the run waits on it; win it and the next scene starts, lose it and its outcome plays like a losing pick's.
 * It comes after [hidden] for the same reason; the files write it after `prelude`.
 *
 * [console] is an optional mini-game at the end of a scene (The Last Word, the human's request, 2026-11-29): the scene's
 * safe outcome leads to it, in two parts with a cut between them; win it and its own outcome follows, lose it and a losing
 * option's plays. The files write it after `breach`.
 */
@Serializable
data class Story(
    val id: String,
    val genre: String,
    val difficulty: String = "NORMAL",
    val title: String,
    val logline: String,
    val setting: Setting,
    val gate: StoryGate? = null,
    val prelude: Prelude? = null,
    val props: List<PropRef> = emptyList(),
    val swingDuring: List<String> = emptyList(),
    val music: String? = null,
    val openingMusic: String? = null,
    val creature: StoryCreature? = null,
    val scenes: List<Scene>,
    val epilogue: Epilogue,
    val hidden: Boolean = false,
    val breach: StoryBreach? = null,
    val console: StoryConsole? = null,
) {
    val level: Difficulty? get() = Difficulty.entries.firstOrNull { it.name == difficulty }

    /** The 0-based index of the scene the story's [breach] follows, or null without one (or one naming no scene). */
    val breachScene: Int? get() = breach?.let { breach -> scenes.indexOfFirst { it.id == breach.after }.takeIf { it >= 0 } }

    /** The 0-based index of the scene the story's [console] follows, or null without one (or one naming no scene). */
    val consoleScene: Int? get() = console?.let { console -> scenes.indexOfFirst { it.id == console.after }.takeIf { it >= 0 } }

    /**
     * Whether the story has a timed mini-game, where a TIME companion's bonus counts (2026-11-28): the gate's countdown,
     * the breach's hold, or the console's words on Hard. A scene's ballista isn't timed.
     */
    val hasTimedGame: Boolean get() = gate != null || breach != null || (console != null && level == Difficulty.HARD)

    fun scene(index: Int): Scene = scenes[index]

    fun option(optionId: String): Option? = scenes.firstNotNullOfOrNull { scene -> scene.options.firstOrNull { it.id == optionId } }

    /** Scene [index]'s mini-game, or null when it has none. */
    fun minigame(index: Int): SceneMinigame? = scenes.getOrNull(index)?.minigame
}

@Serializable
data class Setting(val intro: String, val anchor: String, val video: String, val audio: String)

/** The prelude's console [text] and its clip's shot brief, [video] (clip `prelude`, ClipIds.PRELUDE). */
@Serializable
data class Prelude(val text: String, val video: String)

/**
 * The story's opening mini-game, between the intro and the prelude (Gatehouse Lockdown, 2026-11-25): [kind] names the
 * game (GATE), [offer] is the console's text while it's on offer, [outcome] the console's text when the player loses it
 * (through DANGER and the results; no companion rescues it, 2026-11-28), and [video] the shot brief of that loss's clip (clip
 * `gate`, ClipIds.GATE). [offerVideo] is the shot brief of the offer's own clip (clip `gate-offer`, ClipIds.GATE_OFFER),
 * which loops while the gate waits, as a scene's does (the human's request, 2026-11-25); it comes last so the class's
 * older positional uses keep their meaning, and the files write it after [offer]. A win, or a game that can't run, goes
 * on to the story. [kind] stays a string so an unknown game is a validation error; [game] is null then.
 */
@Serializable
data class StoryGate(val kind: String, val offer: String, val outcome: String, val video: String, val offerVideo: String = "") {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

/**
 * The story's mini-game between two scenes (Hold the Gate, 2026-11-27), laid out as [StoryGate]: [kind] names the game
 * (BREACH), [after] the id of the scene it follows, [offer] the console's text while it's on offer and [offerVideo] the
 * shot brief of its offer's clip (clip `breach-offer`, ClipIds.BREACH_OFFER), [outcome] the console's text when the gate
 * is breached (through DANGER and the results; no companion rescues it, 2026-11-28) and [video] that loss's clip's shot brief
 * (clip `breach`, ClipIds.BREACH). A win, or a game that can't run, goes on to the next scene. [kind] stays a string so
 * an unknown game is a validation error; [game] is null then.
 */
@Serializable
data class StoryBreach(val kind: String, val after: String, val offer: String, val offerVideo: String, val outcome: String, val video: String) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

/**
 * A scene shows 2 or 3 options, at least one safe and one losing (2026-10-20). A scene with a [minigame] (2026-11-23)
 * offers that game in place of its cards; the cards come back when the game can't run.
 */
@Serializable
data class Scene(
    val id: String,
    val situation: String,
    val video: String,
    val hint: String,
    val minigame: SceneMinigame? = null,
    val options: List<Option>,
)

/**
 * A scene played as a mini-game (the human's decisions, 2026-11-23: the ballista finale of Rukul's Wrath): [kind] names
 * the game, and its result becomes the scene's pick, [win] (a safe option) when the player wins and [lose] (a losing one)
 * when they lose, so its outcome clip, narration and the rest of the run follow as they would from the cards. [kind]
 * stays a string so an unknown game is a validation error; [game] is null then.
 */
@Serializable
data class SceneMinigame(val kind: String, val win: String, val lose: String) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

/**
 * The story's console game, after a scene (The Last Word, 2026-11-29): [kind] names the game (STOPWORD) and [after] the id of
 * the scene it follows. It's played in two parts. [offer] is the console's text while the words are on offer, over their
 * clip (`console-offer`, brief [offerVideo]). Once the stop word is spoken the window comes back with the cut: [cut] over its
 * clip (`console-cut`, [cutVideo]), which says why the glass can be broken now and offers the lever. The lever slammed,
 * [win] follows over its clip (`console-win`, [winVideo]), then the story. Lost, the story ends as the losing option [lose]
 * of that scene does: its outcome, its clip and its voice. A game that can't run plays its texts with Continue instead.
 * [kind] stays a string so an unknown game is a validation error; [game] is null then.
 */
@Serializable
data class StoryConsole(
    val kind: String,
    val after: String,
    val offer: String,
    val offerVideo: String,
    val cut: String,
    val cutVideo: String,
    val win: String,
    val winVideo: String,
    val lose: String,
) {
    val game: MinigameKind? get() = MinigameKind.entries.firstOrNull { it.name == kind }
}

/** The mini-games: a scene can play the ballista, a story can open with the gate, hold it between two scenes, and end at a console. */
enum class MinigameKind {
    /** Shoot the story's creature down with a ballista: three head hits win, his fifth fireball loses. */
    BALLISTA,

    /** Bar the castle gate in six steps before the goblin army arrives (a story's opening game, never a scene's). */
    GATE,

    /**
     * Hold the barred gate against a battering ram for 60 s, hammering its damage back (Hold the Gate, 2026-11-27; a
     * story's game between two scenes, never a scene's).
     */
    BREACH,

    /** Find the word that shuts Nine down, then break the glass and pull the lever (The Last Word, 2026-11-29; a story's console game, never a scene's). */
    STOPWORD,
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

/**
 * A story's creature (the human's request, 2026-10-29): [model] names `creatures/<model>.glb`, a skinned model with its
 * clips, and `creatures/<model>.json`, their timing and the roam path (both from tools/blender/build_rukul.py). While
 * the story plays in the room it roams around the story's props; it breathes fire at the user on the losing options in
 * [breatheOn], and falls out of the sky on the safe options in [fallOn], then lies where it fell for the rest of the run.
 * It [arrives] at a moment of the story (2026-11-25): `intro` (from the start), `prelude` or a scene's id. Before then it
 * isn't in the room (Rukul's Wrath: he arrives in the prelude, after the scouts' warning and the gate).
 */
@Serializable
data class StoryCreature(
    val model: String,
    val fallOn: List<String> = emptyList(),
    val breatheOn: List<String> = emptyList(),
    val arrives: String = ClipIds.INTRO,
)
