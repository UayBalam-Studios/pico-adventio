package com.uaybalam.adventio.ui.windows.theater

import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.data.content.PreviewCompanion
import com.uaybalam.adventio.data.content.PreviewGenre
import com.uaybalam.adventio.data.content.PreviewStory

/** Settings shown in UI-07. Phase 1 keeps them in memory; Phase 3 persists them. */
data class SettingsUi(
    val videoVolume: Int = 80,
    val soundEffects: Boolean = true,
    val textScale: Float = 1f,
    val reduceMotion: Boolean = false,
    val language: String = LANGUAGE_SYSTEM,
    val resetArmed: Boolean = false,
) {
    companion object {
        const val LANGUAGE_SYSTEM = "system"
        const val LANGUAGE_EN = "en"
        const val LANGUAGE_ZH = "zh-CN"
        val TEXT_SCALES = listOf(1f, 1.25f, 1.5f)
    }
}

/** The story mode of the theater window. Phase 1 shows the probe console here. */
data class StoryUi(
    val storyId: String,
    val storyTitle: String,
    val genreId: String,
    val companionId: String,
    val difficulty: Difficulty,
    val probeRunning: Boolean = false,
    val probeStatus: String? = null,
)

data class GenreUi(val genre: PreviewGenre, val enabled: Boolean, val won: Int, val total: Int)

/** What the setup screens can show; Phase 1 builds it from PreviewContent, Phase 2 from the content files. */
data class SetupCatalog(
    val companions: List<PreviewCompanion> = emptyList(),
    val genres: List<GenreUi> = emptyList(),
    val stories: List<PreviewStory> = emptyList(),
    val storiesTotal: Int = 0,
    val achievementsTotal: Int = 0,
) {
    fun companion(id: String?): PreviewCompanion? = companions.firstOrNull { it.id == id }

    fun genre(id: String?): PreviewGenre? = genres.firstOrNull { it.genre.id == id }?.genre

    fun story(id: String?): PreviewStory? = stories.firstOrNull { it.id == id }

    fun storiesFor(genreId: String?): List<PreviewStory> = stories.filter { it.genreId == genreId }
}

data class TheaterUiState(
    val catalog: SetupCatalog = SetupCatalog(),
    val nav: LobbyNav = LobbyNav(),
    val selection: LobbySelection = LobbySelection(),
    val settings: SettingsUi = SettingsUi(),
    val story: StoryUi? = null,
    val storiesWon: Int = 0,
    val achievementsEarned: Int = 0,
)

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

    data object EndStory : TheaterEvent

    data object RunProbe : TheaterEvent

    data class SetVideoVolume(val volume: Int) : TheaterEvent

    /** The slider was released; logs `settings_changed` once per drag. */
    data object CommitVideoVolume : TheaterEvent

    data class SetSoundEffects(val on: Boolean) : TheaterEvent

    data class SetTextScale(val scale: Float) : TheaterEvent

    data class SetReduceMotion(val on: Boolean) : TheaterEvent

    data class SetLanguage(val tag: String) : TheaterEvent

    data object ResetProgress : TheaterEvent
}
