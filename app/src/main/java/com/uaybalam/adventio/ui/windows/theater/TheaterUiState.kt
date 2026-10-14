package com.uaybalam.adventio.ui.windows.theater

import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Genre
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.progress.AchievementId
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunUi

/** Settings shown in UI-07. Phase 2 keeps them in memory; Phase 3 persists them. Clip audio is never played. */
data class SettingsUi(
    val soundEffects: Boolean = true,
    val textScale: Float = 1f,
    val reduceMotion: Boolean = false,
    val language: String = LANGUAGE_SYSTEM,
) {
    companion object {
        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_EN = "en"
        const val LANGUAGE_ZH = "zh-CN"
        val TEXT_SCALES = listOf(1f, 1.25f, 1.5f)
    }
}

enum class ContentStatus { LOADING, READY, FAILED }

data class GenreUi(val genre: Genre, val enabled: Boolean, val won: Int, val total: Int)

/** A story card (UI-05): the intro thumbnail from the ClipLibrary and the "Won on" badge from progress. */
data class StoryCardUi(val story: Story, val thumbnail: String?, val wonOn: Difficulty?)

/** What the setup screens show, from the loaded content, the clip library and progress. */
data class SetupCatalog(
    val companions: List<Companion> = emptyList(),
    val genres: List<GenreUi> = emptyList(),
    val stories: List<StoryCardUi> = emptyList(),
    val storiesTotal: Int = 0,
    val achievementsTotal: Int = AchievementId.entries.size,
) {
    fun companion(id: String?): Companion? = companions.firstOrNull { it.id == id }

    fun genre(id: String?): Genre? = genres.firstOrNull { it.genre.id == id }?.genre

    fun story(id: String?): StoryCardUi? = stories.firstOrNull { it.story.id == id }

    fun storiesFor(genreId: String?): List<StoryCardUi> = stories.filter { it.story.genre == genreId }
}

/** The run's fixed facts (UI-08, UI-09); a restart is a new [runId]. */
data class StoryHeader(
    val runId: String,
    val storyId: String,
    val storyTitle: String,
    val genreId: String,
    val genreAccent: String?,
    val companionId: String,
    val companionName: String,
    val abilityName: String,
    val abilityKind: AbilityKind,
    val difficulty: Difficulty,
)

/** The pause menu (UI-11): Restart and Exit need a second tap within CONFIRM_ARM_MS. */
data class PauseMenuUi(val restartArmed: Boolean = false, val exitArmed: Boolean = false)

/** Story mode of the theater window. */
data class StoryUi(
    val header: StoryHeader,
    val run: RunUi,
    val earned: List<AchievementId> = emptyList(),
    val pauseMenu: PauseMenuUi = PauseMenuUi(),
)

data class TheaterUiState(
    val contentStatus: ContentStatus = ContentStatus.LOADING,
    val catalog: SetupCatalog = SetupCatalog(),
    val nav: LobbyNav = LobbyNav(),
    val selection: LobbySelection = LobbySelection(),
    val settings: SettingsUi = SettingsUi(),
    val resetArmed: Boolean = false,
    val story: StoryUi? = null,
    val storiesWon: Int = 0,
    val achievementsEarned: Int = 0,
)

/** The Results buttons (FR-11, UI-12). */
enum class ResultAction { PLAY_AGAIN, TRY_AGAIN, CHANGE_COMPANION, CHANGE_STORY, LOBBY }

sealed interface TheaterEvent {
    data object Play : TheaterEvent

    data object OpenSettings : TheaterEvent

    data object Back : TheaterEvent

    /** The console's main action on a setup step (Continue, Choose {name}, Begin story, Done). */
    data object PrimaryAction : TheaterEvent

    data class SelectDifficulty(val difficulty: Difficulty) : TheaterEvent

    data class SelectCompanion(val companionId: String) : TheaterEvent

    data class SelectGenre(val genreId: String) : TheaterEvent

    data class SelectStory(val storyId: String) : TheaterEvent

    data object BeginStory : TheaterEvent

    // Story mode (FR-06–FR-12).
    data object ContinueRun : TheaterEvent

    data class ChooseOption(val optionId: String) : TheaterEvent

    data object UseAbility : TheaterEvent

    data object PauseRun : TheaterEvent

    data object ResumeRun : TheaterEvent

    data object RestartStory : TheaterEvent

    data object ExitStory : TheaterEvent

    data class Result(val action: ResultAction) : TheaterEvent

    // Settings (UI-07).
    data class SetSoundEffects(val on: Boolean) : TheaterEvent

    data class SetTextScale(val scale: Float) : TheaterEvent

    data class SetReduceMotion(val on: Boolean) : TheaterEvent

    data class SetLanguage(val tag: String) : TheaterEvent

    data object ResetProgress : TheaterEvent
}
