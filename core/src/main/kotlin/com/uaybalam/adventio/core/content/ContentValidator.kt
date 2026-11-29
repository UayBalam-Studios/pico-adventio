package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.ContentLimits
import com.uaybalam.adventio.core.config.RoomConfigCore
import kotlin.math.abs

/** One FR-21 violation: the object it belongs to, the field, and what's wrong. */
data class ValidationError(val id: String, val field: String, val message: String) {
    override fun toString(): String = "$id.$field: $message"
}

/**
 * Content validation (FR-21), pure: used at runtime by the content repository and by unit tests over the
 * real asset files. An empty list means valid.
 */
object ContentValidator {
    private val SCENE_IDS = (1..ContentLimits.SCENES_PER_STORY).map { "s$it" }
    private val MOMENTS = listOf(ClipIds.INTRO, ClipIds.PRELUDE) + SCENE_IDS + ClipIds.EPILOGUE
    private val OPTION_LETTERS = ('a' until 'a' + ContentLimits.MAX_OPTIONS_PER_SCENE).toList()
    private const val LOBBY_ID = "lobby"
    private val ACCENT = Regex("^#[0-9A-Fa-f]{6}$")

    /**
     * A prop effect's name: its bundle's and scene's name, lower case as asset file names are (2026-10-26). A prop
     * display's name follows the same rule (2026-11-09).
     */
    private val EFFECT_NAME = Regex("^[a-z][a-z0-9_]*$")

    /** A story's score (2026-10-28): the name of `music/<name>.mp3`, lower case as asset file names are. */
    private val MUSIC_NAME = Regex("^[a-z][a-z0-9_]*$")

    fun genres(genres: List<Genre>): List<ValidationError> =
        buildList {
            if (genres.isEmpty()) add(ValidationError("genres", "genres", "no genres"))
            duplicates(genres.map { it.id }).forEach { add(ValidationError(it, "id", "duplicate genre id")) }
            genres.filterNot { ACCENT.matches(it.accent) }.forEach { add(ValidationError(it.id, "accent", "not #RRGGBB: ${it.accent}")) }
        }

    fun catalog(catalog: PropCatalog): List<ValidationError> =
        buildList {
            duplicates(catalog.props.map { it.id }).forEach { add(ValidationError(it, "id", "duplicate prop id")) }
            catalog.props.filter { it.heightDp <= 0f || it.halfWidthFrac <= 0f }.forEach {
                add(ValidationError(it.id, "size", "heightDp and halfWidthFrac must be positive"))
            }
            catalog.props.forEach { asset -> asset.swing?.let { addAll(swing(asset.id, it)) } }
            catalog.props.filter { it.effect != null && !EFFECT_NAME.matches(it.effect) }.forEach {
                add(ValidationError(it.id, "effect", "${it.effect}: expected a lower-case name of letters, digits and underscores"))
            }
            // Only the name: an invalid catalog fails all content, so the bundle and the material are the tests' and
            // the content editor's to check, and the app keeps the model's own material when either is missing.
            catalog.props.filter { it.display != null && !EFFECT_NAME.matches(it.display) }.forEach {
                add(ValidationError(it.id, "display", "${it.display}: expected a lower-case name of letters, digits and underscores"))
            }
        }

    /** A swinging part (2026-10-22): a named part, up to MAX_SWING_DEG each way, one swing in a period in range. */
    private fun swing(id: String, swing: PropSwing): List<ValidationError> =
        buildList {
            if (swing.part.isBlank()) add(ValidationError(id, "swing.part", "the swinging part has no name"))
            if (!(swing.degrees > 0f && swing.degrees <= ContentLimits.MAX_SWING_DEG)) {
                add(ValidationError(id, "swing.degrees", "${swing.degrees}, expected more than 0 and at most ${ContentLimits.MAX_SWING_DEG}"))
            }
            if (!(swing.periodS >= ContentLimits.MIN_SWING_PERIOD_S && swing.periodS <= ContentLimits.MAX_SWING_PERIOD_S)) {
                add(ValidationError(id, "swing.periodS", "${swing.periodS} s, expected ${ContentLimits.MIN_SWING_PERIOD_S} to ${ContentLimits.MAX_SWING_PERIOD_S}"))
            }
        }

    fun companions(companions: List<Companion>): List<ValidationError> =
        buildList {
            if (companions.isEmpty()) add(ValidationError("companions", "companions", "no companions"))
            duplicates(companions.map { it.id }).forEach { add(ValidationError(it, "id", "duplicate companion id")) }
            duplicates(companions.map { it.name }).forEach { add(ValidationError(it, "name", "duplicate companion name")) }
            duplicates(companions.map { it.ability.name }).forEach { add(ValidationError(it, "ability.name", "duplicate ability name")) }
            companions.forEach { addAll(companion(it)) }
        }

    private fun companion(companion: Companion): List<ValidationError> =
        buildList {
            val id = companion.id
            val ability = companion.ability
            val kind = ability.abilityKind
            when {
                kind == null -> add(ValidationError(id, "ability.kind", "unknown kind ${ability.kind}"))
                // AbilityKind.rescues is the rule: GUARD has a rescue line, REVEAL and TIME have none (2026-11-28).
                kind.rescues -> if (ability.rescueLine.isNullOrBlank()) add(ValidationError(id, "ability.rescueLine", "${ability.kind} needs a rescueLine"))
                ability.rescueLine != null -> add(ValidationError(id, "ability.rescueLine", "${ability.kind} has no rescueLine"))
            }
            length(id, "name", companion.name, ContentLimits.COMPANION_NAME)
            length(id, "title", companion.title, ContentLimits.COMPANION_TITLE)
            length(id, "backstory", companion.backstory, ContentLimits.BACKSTORY)
            length(id, "personality.tag", companion.personality.tag, ContentLimits.PERSONALITY_TAG)
            length(id, "personality.line", companion.personality.line, ContentLimits.PERSONALITY_LINE)
            length(id, "equipment.name", companion.equipment.name, ContentLimits.EQUIPMENT_NAME)
            length(id, "presentation", companion.presentation, ContentLimits.PRESENTATION)
            length(id, "ability.name", ability.name, ContentLimits.ABILITY_NAME)
            length(id, "ability.rescueLine", ability.rescueLine, ContentLimits.RESCUE_LINE)
        }

    /**
     * The lobby's props (`content/lobby.json`): the same rules as a story's, but they stand only around the window, so
     * each has a slot, at most MAX_WINDOW_PROPS, and none has a room spot.
     */
    fun lobby(lobby: Lobby, catalog: PropCatalog): List<ValidationError> =
        buildList {
            addAll(props(LOBBY_ID, lobby.props, catalog, ContentLimits.MAX_WINDOW_PROPS))
            lobby.props.forEachIndexed { j, prop ->
                if (prop.slot == null) add(ValidationError(LOBBY_ID, "props[$j].slot", "a lobby prop needs a slot"))
                if (prop.room != null) add(ValidationError(LOBBY_ID, "props[$j].room", "only a story's props stand in the room"))
            }
        }

    /** One story's structure, props and lengths; [genreIds] and [catalog] come from the already-validated files. */
    fun story(story: Story, genreIds: Set<String>, catalog: PropCatalog): List<ValidationError> =
        buildList {
            val id = story.id
            if (story.genre !in genreIds) add(ValidationError(id, "genre", "unknown genre ${story.genre}"))
            if (story.level == null) add(ValidationError(id, "difficulty", "unknown difficulty ${story.difficulty}"))
            if (story.scenes.map { it.id } != SCENE_IDS) {
                add(ValidationError(id, "scenes", "scene ids must be ${SCENE_IDS.joinToString()} in order, found ${story.scenes.joinToString { it.id }}"))
            }
            duplicates(story.scenes.flatMap { scene -> scene.options.map { it.id } }).forEach { add(ValidationError(id, "options", "duplicate option id $it")) }
            story.scenes.forEach { scene ->
                addAll(options(id, scene))
                length(id, "${scene.id}.situation", scene.situation, ContentLimits.SITUATION)
                length(id, "${scene.id}.video", scene.video, ContentLimits.SCENE_VIDEO)
                length(id, "${scene.id}.hint", scene.hint, ContentLimits.HINT)
                scene.options.forEach { option ->
                    length(id, "${option.id}.text", option.text, ContentLimits.OPTION_TEXT)
                    length(id, "${option.id}.outcome", option.outcome, ContentLimits.OUTCOME)
                    length(id, "${option.id}.video", option.video, ContentLimits.OPTION_VIDEO)
                }
            }
            addAll(props(id, story.props, catalog, ContentLimits.MAX_STORY_PROPS))
            story.props.forEachIndexed { j, prop ->
                val spot = prop.room
                if (spot != null) {
                    addAll(roomSpot(id, j, spot))
                } else if (prop.slot == null) {
                    add(ValidationError(id, "props[$j].room", "a prop without a slot stands only in the room, so it needs a room spot"))
                }
            }
            addAll(swingDuring(story))
            story.prelude?.let { prelude ->
                if (prelude.text.isBlank()) add(ValidationError(id, "prelude.text", "empty: a story without a prelude leaves the key out"))
                if (prelude.video.isBlank()) add(ValidationError(id, "prelude.video", "empty shot brief"))
                length(id, "prelude.video", prelude.video, ContentLimits.PRELUDE_VIDEO)
            }
            story.gate?.let { addAll(gate(id, it)) }
            story.breach?.let { addAll(breach(story, it)) }
            story.console?.let { addAll(console(story, it)) }
            listOf("music" to story.music, "openingMusic" to story.openingMusic).forEach { (field, music) ->
                if (music != null && !MUSIC_NAME.matches(music)) add(ValidationError(id, field, "$music: expected a lower-case name of letters, digits and underscores"))
            }
            story.creature?.let { addAll(creature(story, it)) }
            addAll(minigames(story))
            length(id, "title", story.title, ContentLimits.STORY_TITLE)
            length(id, "logline", story.logline, ContentLimits.LOGLINE)
            length(id, "setting.anchor", story.setting.anchor, ContentLimits.ANCHOR)
            length(id, "setting.video", story.setting.video, ContentLimits.SETTING_VIDEO)
            length(id, "setting.audio", story.setting.audio, ContentLimits.SETTING_AUDIO)
            length(id, "epilogue.text", story.epilogue.text, ContentLimits.EPILOGUE_TEXT)
            length(id, "epilogue.video", story.epilogue.video, ContentLimits.EPILOGUE_VIDEO)
        }

    /**
     * A scene's options (2026-10-20): 2 or 3, at least one safe and one losing, with ids `sN-a`, `sN-b`, `sN-c` in
     * letter order. Removing an option leaves the others' ids alone, so every option keeps its own clip.
     */
    private fun options(id: String, scene: Scene): List<ValidationError> =
        buildList {
            val field = "${scene.id}.options"
            val count = scene.options.size
            if (count !in ContentLimits.MIN_OPTIONS_PER_SCENE..ContentLimits.MAX_OPTIONS_PER_SCENE) {
                add(ValidationError(id, field, "expected ${ContentLimits.MIN_OPTIONS_PER_SCENE} to ${ContentLimits.MAX_OPTIONS_PER_SCENE} options, found $count"))
            }
            val losing = scene.options.count { it.losing }
            if (losing == 0 || losing == count) {
                add(ValidationError(id, field, "expected at least 1 safe and 1 losing option, found $losing losing of $count"))
            }
            val allowed = OPTION_LETTERS.map { "${scene.id}-$it" }
            scene.options.forEach {
                when {
                    !it.id.startsWith("${scene.id}-") -> add(ValidationError(id, field, "option id ${it.id} does not start with ${scene.id}-"))
                    it.id !in allowed -> add(ValidationError(id, field, "option id ${it.id} is not one of ${allowed.joinToString()}"))
                }
            }
            val known = scene.options.map { it.id }.filter { it in allowed }
            if (known != known.sortedBy { allowed.indexOf(it) }) {
                add(ValidationError(id, field, "option ids must be in letter order, found ${known.joinToString()}"))
            }
        }

    /** Story ids must be unique across files; returns the ids that appear more than once. */
    fun duplicateStoryIds(stories: List<Story>): List<String> = duplicates(stories.map { it.id })

    private fun MutableList<ValidationError>.length(id: String, field: String, value: String?, max: Int) {
        val count = value?.let { it.codePointCount(0, it.length) } ?: return
        if (count > max) add(ValidationError(id, field, "$count characters, at most $max"))
    }

    /**
     * A story's or the lobby's props (SP-05, FR-24): at most [max], a slot (when given) that's known and used once, and
     * catalog assets. Whether a prop needs a slot is the caller's rule.
     */
    private fun props(
        id: String,
        props: List<PropRef>,
        catalog: PropCatalog,
        max: Int,
    ): List<ValidationError> =
        buildList {
            if (props.size > max) add(ValidationError(id, "props", "${props.size} props, at most $max"))
            props.filter { it.slot != null && it.theaterSlot == null }.forEach { add(ValidationError(id, "props", "unknown slot ${it.slot}")) }
            duplicates(props.mapNotNull { it.slot }).forEach { add(ValidationError(id, "props", "duplicate slot $it")) }
            props.filter { catalog.asset(it.asset) == null }.forEach { add(ValidationError(id, "props", "unknown asset ${it.asset}")) }
        }

    /**
     * A prop's room spot (branch room-stage-props, 2026-10-26): within [RoomConfigCore.SPOT_MAX_SIDE_M] of the screen's
     * center line, at most [RoomConfigCore.SPOT_MAX_BEHIND_M] behind the screen, and ahead of where the user stands
     * (props never stand behind the user).
     */
    private fun roomSpot(
        id: String,
        index: Int,
        spot: RoomSpot,
    ): List<ValidationError> =
        buildList {
            val field = "props[$index].room"
            if (!spot.x.isFinite() || !spot.z.isFinite() || !spot.yawDeg.isFinite()) {
                add(ValidationError(id, field, "x, z and yawDeg must be numbers"))
                return@buildList
            }
            if (abs(spot.x) > RoomConfigCore.SPOT_MAX_SIDE_M) add(ValidationError(id, field, "x ${spot.x} is more than ${RoomConfigCore.SPOT_MAX_SIDE_M} m to the side"))
            if (spot.z < -RoomConfigCore.SPOT_MAX_BEHIND_M) add(ValidationError(id, field, "z ${spot.z} is more than ${RoomConfigCore.SPOT_MAX_BEHIND_M} m behind the screen"))
            if (spot.z > RoomConfigCore.SPOT_MAX_FORWARD_M) {
                add(ValidationError(id, field, "z ${spot.z} isn't ahead of the user: at most ${RoomConfigCore.SPOT_MAX_FORWARD_M} m from the screen"))
            }
        }

    /**
     * When the story's swinging props move (2026-10-22): each moment once, from intro, prelude (only in a story with one,
     * 2026-11-25), the scene ids and epilogue.
     */
    private fun swingDuring(story: Story): List<ValidationError> =
        buildList {
            val id = story.id
            val moments = story.swingDuring
            moments.filter { it !in MOMENTS }.forEach { add(ValidationError(id, "swingDuring", "unknown moment $it, expected one of ${MOMENTS.joinToString()}")) }
            if (story.prelude == null && ClipIds.PRELUDE in moments) add(ValidationError(id, "swingDuring", "moment ${ClipIds.PRELUDE} needs the story's prelude"))
            duplicates(moments).forEach { add(ValidationError(id, "swingDuring", "moment $it is listed twice")) }
        }

    /**
     * A story's gate (2026-11-25): the GATE game, with its offer and that clip's shot brief, its loss's outcome and that
     * clip's shot brief, none of them blank (a story without a gate leaves the key out).
     */
    private fun gate(
        id: String,
        gate: StoryGate,
    ): List<ValidationError> =
        buildList {
            if (gate.game != MinigameKind.GATE) add(ValidationError(id, "gate.kind", "${gate.kind}: a story's opening game is the ${MinigameKind.GATE}"))
            if (gate.offer.isBlank()) add(ValidationError(id, "gate.offer", "empty: a story without a gate leaves the key out"))
            if (gate.offerVideo.isBlank()) add(ValidationError(id, "gate.offerVideo", "empty shot brief"))
            if (gate.outcome.isBlank()) add(ValidationError(id, "gate.outcome", "empty: the console's text when the gate falls"))
            if (gate.video.isBlank()) add(ValidationError(id, "gate.video", "empty shot brief"))
            length(id, "gate.offer", gate.offer, ContentLimits.GATE_OFFER)
            length(id, "gate.offerVideo", gate.offerVideo, ContentLimits.GATE_OFFER_VIDEO)
            length(id, "gate.outcome", gate.outcome, ContentLimits.GATE_OUTCOME)
            length(id, "gate.video", gate.video, ContentLimits.GATE_VIDEO)
        }

    /**
     * A story's console game (The Last Word, 2026-11-29): the STOPWORD, after one of its scenes (not the one its breach
     * follows), with its three texts and their shot briefs, and a losing option of that scene for its loss.
     */
    private fun console(
        story: Story,
        console: StoryConsole,
    ): List<ValidationError> =
        buildList {
            val id = story.id
            if (console.game != MinigameKind.STOPWORD) add(ValidationError(id, "console.kind", "${console.kind}: a story's console game is the ${MinigameKind.STOPWORD}"))
            val scenes = story.scenes.map { it.id }
            val scene = story.scenes.firstOrNull { it.id == console.after }
            if (scene == null) add(ValidationError(id, "console.after", "${console.after}: expected one of ${scenes.joinToString()}"))
            if (scene != null && story.breach?.after == console.after) add(ValidationError(id, "console.after", "${console.after} already leads to the story's breach"))
            if (scene?.minigame != null) add(ValidationError(id, "console.after", "${console.after} is played as a mini-game, and the console follows a scene's cards"))
            for ((field, text) in listOf("offer" to console.offer, "cut" to console.cut, "win" to console.win)) {
                if (text.isBlank()) add(ValidationError(id, "console.$field", "empty: the console's text"))
            }
            length(id, "console.offer", console.offer, ContentLimits.CONSOLE_OFFER)
            length(id, "console.cut", console.cut, ContentLimits.CONSOLE_CUT)
            length(id, "console.win", console.win, ContentLimits.CONSOLE_WIN)
            length(id, "console.offerVideo", console.offerVideo, ContentLimits.CONSOLE_OFFER_VIDEO)
            length(id, "console.cutVideo", console.cutVideo, ContentLimits.CONSOLE_CUT_VIDEO)
            length(id, "console.winVideo", console.winVideo, ContentLimits.CONSOLE_WIN_VIDEO)
            for ((field, brief) in listOf("offerVideo" to console.offerVideo, "cutVideo" to console.cutVideo, "winVideo" to console.winVideo)) {
                if (brief.isBlank()) add(ValidationError(id, "console.$field", "empty shot brief"))
            }
            val lose = scene?.options?.firstOrNull { it.id == console.lose }
            if (scene != null && lose == null) add(ValidationError(id, "console.lose", "${console.lose} is not an option of ${scene.id}"))
            if (lose != null && !lose.losing) add(ValidationError(id, "console.lose", "${console.lose} is a safe option, expected a losing one"))
        }

    /**
     * A story's breach (Hold the Gate, 2026-11-27): the BREACH game after one of the story's scenes, with its offer and
     * that clip's shot brief, its loss's outcome and that clip's shot brief, none of them blank (a story without one
     * leaves the key out).
     */
    private fun breach(
        story: Story,
        breach: StoryBreach,
    ): List<ValidationError> =
        buildList {
            val id = story.id
            if (breach.game != MinigameKind.BREACH) add(ValidationError(id, "breach.kind", "${breach.kind}: a story's game between two scenes is the ${MinigameKind.BREACH}"))
            val scenes = story.scenes.map { it.id }
            if (breach.after !in scenes) add(ValidationError(id, "breach.after", "${breach.after}: expected one of ${scenes.joinToString()}"))
            if (breach.offer.isBlank()) add(ValidationError(id, "breach.offer", "empty: a story without a breach leaves the key out"))
            if (breach.offerVideo.isBlank()) add(ValidationError(id, "breach.offerVideo", "empty shot brief"))
            if (breach.outcome.isBlank()) add(ValidationError(id, "breach.outcome", "empty: the console's text when the gate is breached"))
            if (breach.video.isBlank()) add(ValidationError(id, "breach.video", "empty shot brief"))
            length(id, "breach.offer", breach.offer, ContentLimits.BREACH_OFFER)
            length(id, "breach.offerVideo", breach.offerVideo, ContentLimits.BREACH_OFFER_VIDEO)
            length(id, "breach.outcome", breach.outcome, ContentLimits.BREACH_OUTCOME)
            length(id, "breach.video", breach.video, ContentLimits.BREACH_VIDEO)
        }

    /**
     * A story's creature (2026-10-29): a model name like an effect's, falling only on the story's safe options and
     * breathing fire only on its losing ones, each option listed once. It arrives at a moment the story has (2026-11-25):
     * `intro`, `prelude` (only in a story with one) or a scene's id.
     */
    private fun creature(
        story: Story,
        creature: StoryCreature,
    ): List<ValidationError> =
        buildList {
            val id = story.id
            if (!EFFECT_NAME.matches(creature.model)) {
                add(ValidationError(id, "creature.model", "${creature.model}: expected a lower-case name of letters, digits and underscores"))
            }
            val arrivals = listOf(ClipIds.INTRO) + listOfNotNull(story.prelude?.let { ClipIds.PRELUDE }) + story.scenes.map { it.id }
            if (creature.arrives !in arrivals) add(ValidationError(id, "creature.arrives", "${creature.arrives}: expected one of ${arrivals.joinToString()}"))
            for ((field, ids, losing) in listOf(Triple("creature.fallOn", creature.fallOn, false), Triple("creature.breatheOn", creature.breatheOn, true))) {
                duplicates(ids).forEach { add(ValidationError(id, field, "option $it is listed twice")) }
                ids.forEach { optionId ->
                    val option = story.option(optionId)
                    when {
                        option == null -> add(ValidationError(id, field, "unknown option $optionId"))
                        option.losing != losing -> add(ValidationError(id, field, "$optionId is ${if (option.losing) "a losing" else "a safe"} option, expected ${if (losing) "losing" else "safe"} ones"))
                    }
                }
            }
        }

    /**
     * A story's mini-game scenes (2026-11-23): at most [ContentLimits.MAX_MINIGAMES_PER_STORY], each a known game whose
     * [SceneMinigame.win] is one of its scene's safe options and [SceneMinigame.lose] one of its losing ones. The ballista
     * is played against the story's creature, so a BALLISTA scene needs one, falling on its win and breathing fire on
     * its loss.
     */
    private fun minigames(story: Story): List<ValidationError> =
        buildList {
            val id = story.id
            val games = story.scenes.filter { it.minigame != null }
            if (games.size > ContentLimits.MAX_MINIGAMES_PER_STORY) {
                add(ValidationError(id, "scenes", "${games.size} mini-game scenes (${games.joinToString { it.id }}), at most ${ContentLimits.MAX_MINIGAMES_PER_STORY}"))
            }
            for (scene in games) {
                val game = scene.minigame ?: continue
                val field = "${scene.id}.minigame"
                if (game.game == null) add(ValidationError(id, "$field.kind", "unknown mini-game ${game.kind}, expected one of ${MinigameKind.entries.joinToString()}"))
                if (game.game == MinigameKind.GATE) add(ValidationError(id, "$field.kind", "the ${MinigameKind.GATE} is a story's opening game (its gate), never a scene's"))
                if (game.game == MinigameKind.STOPWORD) add(ValidationError(id, "$field.kind", "the ${MinigameKind.STOPWORD} is a story's console game, never a scene's"))
                if (game.game == MinigameKind.BREACH) add(ValidationError(id, "$field.kind", "the ${MinigameKind.BREACH} is a story's game between two scenes (its breach), never a scene's"))
                for ((key, optionId, losing) in listOf(Triple("win", game.win, false), Triple("lose", game.lose, true))) {
                    val option = scene.options.firstOrNull { it.id == optionId }
                    when {
                        option == null -> add(ValidationError(id, "$field.$key", "$optionId is not an option of ${scene.id}"))
                        option.losing != losing -> add(ValidationError(id, "$field.$key", "$optionId is ${if (option.losing) "a losing" else "a safe"} option, expected ${if (losing) "a losing" else "a safe"} one"))
                    }
                }
                if (game.game == MinigameKind.BALLISTA) {
                    val creature = story.creature
                    when {
                        creature == null -> add(ValidationError(id, field, "a ballista is played against the story's creature, and the story has none"))
                        else -> {
                            if (game.win !in creature.fallOn) add(ValidationError(id, "$field.win", "${game.win} must be in creature.fallOn: winning shoots the creature down"))
                            if (game.lose !in creature.breatheOn) add(ValidationError(id, "$field.lose", "${game.lose} must be in creature.breatheOn: losing is his fire"))
                        }
                    }
                }
            }
        }

    private fun duplicates(values: List<String>): List<String> = values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toList()
}
