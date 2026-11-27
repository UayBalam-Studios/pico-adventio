package com.uaybalam.adventio.ui.windows.theater

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Genre
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.theme.UiTheme

/**
 * Settings shown in UI-07. Sound effects, Narration, Music, Text size, Reduce motion and Screen size are saved (SettingsRepository);
 * Language stays in memory until Phase 4 keeps it in the per-app locale (FR-25). Clip audio is never played. While the app is
 * English only, Language is English and its control is hidden (SettingsConfig.SHOW_LANGUAGE, 2026-11-27); with the Chinese UI
 * its default goes back to following the headset ([LANGUAGE_SYSTEM]).
 */
data class SettingsUi(
    val soundEffects: Boolean = true,
    val textScale: Float = SettingsConfig.DEFAULT_TEXT_SCALE,
    val reduceMotion: Boolean = false,
    val narration: Boolean = true,
    val music: Boolean = true,
    val screenSize: ScreenSize = ScreenSize.DEFAULT,
    val language: String = LANGUAGE_EN,
) {
    companion object {
        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_EN = "en"
        const val LANGUAGE_ZH = "zh-CN"
    }
}

/** The Title's Resume offer (UI-01, FR-22): the saved run's story and its 1-based scene. */
data class ResumeUi(val storyTitle: String, val sceneNumber: Int)

enum class ContentStatus { LOADING, READY, FAILED }

/** A genre card (UI-04); [art] is its bundled image (§6.10), or null for placeholder art. */
data class GenreUi(val genre: Genre, val enabled: Boolean, val won: Int, val total: Int, val art: String? = null)

/** A story card (UI-05): the intro thumbnail from the ClipLibrary and the "Won" badge from progress. */
data class StoryCardUi(val story: Story, val thumbnail: String?, val won: Boolean)

/**
 * What the setup screens show, from the loaded content, the clip library, the bundled art and progress.
 * [companionArt] maps a companion id to its portrait (§6.10); a companion without one isn't in it.
 */
data class SetupCatalog(
    val companions: List<Companion> = emptyList(),
    val genres: List<GenreUi> = emptyList(),
    val stories: List<StoryCardUi> = emptyList(),
    val storiesTotal: Int = 0,
    val companionArt: Map<String, String> = emptyMap(),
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
    val companionArt: String?,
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
    val pauseMenu: PauseMenuUi = PauseMenuUi(),
)

/**
 * The theater window's state. [themeOverride] (DBG `ui_theme`) puts the story UI in another theme; [hoverCard]
 * (DBG `hover_card`, 1-based in the shown order) shows that option card hovered.
 */
data class TheaterUiState(
    val contentStatus: ContentStatus = ContentStatus.LOADING,
    val catalog: SetupCatalog = SetupCatalog(),
    val nav: LobbyNav = LobbyNav(),
    val selection: LobbySelection = LobbySelection(),
    val settings: SettingsUi = SettingsUi(),
    val resetArmed: Boolean = false,
    val story: StoryUi? = null,
    val storiesWon: Int = 0,
    val resume: ResumeUi? = null,
    val themeOverride: UiTheme? = null,
    val hoverCard: Int? = null,
    /** The storybook is moving (2026-11-16): the paper console dims and the lobby's buttons wait. */
    val bookMoving: Boolean = false,
)

/**
 * The UI theme on screen (docs/ui/mockups, 2026-10-23): the lobby's on the setup screens; in story mode the story's
 * genre's, or [TheaterUiState.themeOverride] when a debug command set one.
 */
fun TheaterUiState.uiTheme(): UiTheme = story?.let { themeOverride ?: UiTheme.forStory(it.header.genreId) } ?: UiTheme.LOBBY

/** The Results buttons (FR-11, UI-12). */
enum class ResultAction { PLAY_AGAIN, TRY_AGAIN, CHANGE_COMPANION, CHANGE_STORY, LOBBY }

sealed interface TheaterEvent {
    data object Play : TheaterEvent

    /** The Title's Resume (FR-22): the saved run again, at the start of its scene. */
    data object RestoreRun : TheaterEvent

    data object OpenSettings : TheaterEvent

    data object Back : TheaterEvent

    /** The console's main action on a setup step (Continue, Begin story, Done). */
    data object PrimaryAction : TheaterEvent

    data class SelectCompanion(val companionId: String) : TheaterEvent

    data class SelectGenre(val genreId: String) : TheaterEvent

    data class SelectStory(val storyId: String) : TheaterEvent

    data object BeginStory : TheaterEvent

    // Story mode (FR-06–FR-12).
    data object ContinueRun : TheaterEvent

    data class ChooseOption(val optionId: String) : TheaterEvent

    /** A scene's mini-game, in place of its cards: "Man the ballista" (2026-11-23). */
    data object StartMinigame : TheaterEvent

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

    data class SetNarration(val on: Boolean) : TheaterEvent

    data class SetMusic(val on: Boolean) : TheaterEvent

    data class SetScreenSize(val size: ScreenSize) : TheaterEvent

    data class SetLanguage(val tag: String) : TheaterEvent

    data object ResetProgress : TheaterEvent
}
