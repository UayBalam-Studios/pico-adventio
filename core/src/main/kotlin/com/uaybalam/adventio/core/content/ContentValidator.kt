package com.uaybalam.adventio.core.content

import com.uaybalam.adventio.core.config.ContentLimits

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
    private const val LOBBY_ID = "lobby"
    private val ACCENT = Regex("^#[0-9A-Fa-f]{6}$")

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
            when (ability.abilityKind) {
                null -> add(ValidationError(id, "ability.kind", "unknown kind ${ability.kind}"))
                AbilityKind.REVEAL ->
                    if (ability.rescueLine != null || ability.failLine != null) {
                        add(ValidationError(id, "ability", "REVEAL has no rescueLine or failLine"))
                    }
                AbilityKind.GUARD, AbilityKind.GAMBLE -> {
                    if (ability.rescueLine.isNullOrBlank()) add(ValidationError(id, "ability.rescueLine", "${ability.kind} needs a rescueLine"))
                    if (ability.abilityKind == AbilityKind.GAMBLE && ability.failLine.isNullOrBlank()) {
                        add(ValidationError(id, "ability.failLine", "GAMBLE needs a failLine"))
                    }
                }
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
            length(id, "ability.failLine", ability.failLine, ContentLimits.FAIL_LINE)
        }

    /** The lobby's props (`content/lobby.json`): the same rules as a story's. */
    fun lobby(lobby: Lobby, catalog: PropCatalog): List<ValidationError> = props(LOBBY_ID, lobby.props, catalog)

    /** One story's structure, props and lengths; [genreIds] and [catalog] come from the already-validated files. */
    fun story(story: Story, genreIds: Set<String>, catalog: PropCatalog): List<ValidationError> =
        buildList {
            val id = story.id
            if (story.genre !in genreIds) add(ValidationError(id, "genre", "unknown genre ${story.genre}"))
            if (story.scenes.map { it.id } != SCENE_IDS) {
                add(ValidationError(id, "scenes", "scene ids must be ${SCENE_IDS.joinToString()} in order, found ${story.scenes.joinToString { it.id }}"))
            }
            duplicates(story.scenes.flatMap { scene -> scene.options.map { it.id } }).forEach { add(ValidationError(id, "options", "duplicate option id $it")) }
            story.scenes.forEach { scene ->
                if (scene.options.size != ContentLimits.OPTIONS_PER_SCENE) {
                    add(ValidationError(id, "${scene.id}.options", "${scene.options.size} options, expected ${ContentLimits.OPTIONS_PER_SCENE}"))
                }
                val losing = scene.options.count { it.losing }
                if (losing != 1) add(ValidationError(id, "${scene.id}.options", "$losing losing options, expected 1"))
                scene.options.filterNot { it.id.startsWith("${scene.id}-") }.forEach {
                    add(ValidationError(id, "${scene.id}.options", "option id ${it.id} does not start with ${scene.id}-"))
                }
                length(id, "${scene.id}.situation", scene.situation, ContentLimits.SITUATION)
                length(id, "${scene.id}.video", scene.video, ContentLimits.SCENE_VIDEO)
                length(id, "${scene.id}.hint", scene.hint, ContentLimits.HINT)
                scene.options.forEach { option ->
                    length(id, "${option.id}.text", option.text, ContentLimits.OPTION_TEXT)
                    length(id, "${option.id}.outcome", option.outcome, ContentLimits.OUTCOME)
                    length(id, "${option.id}.video", option.video, ContentLimits.OPTION_VIDEO)
                }
            }
            addAll(props(id, story.props, catalog))
            length(id, "title", story.title, ContentLimits.STORY_TITLE)
            length(id, "logline", story.logline, ContentLimits.LOGLINE)
            length(id, "setting.intro", story.setting.intro, ContentLimits.INTRO)
            length(id, "setting.anchor", story.setting.anchor, ContentLimits.ANCHOR)
            length(id, "setting.video", story.setting.video, ContentLimits.SETTING_VIDEO)
            length(id, "setting.audio", story.setting.audio, ContentLimits.SETTING_AUDIO)
            length(id, "epilogue.text", story.epilogue.text, ContentLimits.EPILOGUE_TEXT)
            length(id, "epilogue.video", story.epilogue.video, ContentLimits.EPILOGUE_VIDEO)
        }

    /** Story ids must be unique across files; returns the ids that appear more than once. */
    fun duplicateStoryIds(stories: List<Story>): List<String> = duplicates(stories.map { it.id })

    private fun MutableList<ValidationError>.length(id: String, field: String, value: String?, max: Int) {
        val count = value?.let { it.codePointCount(0, it.length) } ?: return
        if (count > max) add(ValidationError(id, field, "$count characters, at most $max"))
    }

    /** A story's or the lobby's props (SP-05, FR-24): at most MAX_PROPS, known and unique slots, catalog assets. */
    private fun props(id: String, props: List<PropRef>, catalog: PropCatalog): List<ValidationError> =
        buildList {
            if (props.size > ContentLimits.MAX_PROPS) add(ValidationError(id, "props", "${props.size} props, at most ${ContentLimits.MAX_PROPS}"))
            props.filter { it.theaterSlot == null }.forEach { add(ValidationError(id, "props", "unknown slot ${it.slot}")) }
            duplicates(props.map { it.slot }).forEach { add(ValidationError(id, "props", "duplicate slot $it")) }
            props.filter { catalog.asset(it.asset) == null }.forEach { add(ValidationError(id, "props", "unknown asset ${it.asset}")) }
        }

    private fun duplicates(values: List<String>): List<String> = values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toList()
}
