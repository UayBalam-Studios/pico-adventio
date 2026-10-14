package com.uaybalam.adventio.ui.windows.theater

import android.os.Process
import android.os.SystemClock
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.core.run.ConfirmArm
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.data.content.PreviewContent
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import com.uaybalam.adventio.platform.DebugCommand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the one theater window (one-window design). Setup routes and story mode live in the
 * same state; UI intents and debug commands go through the same paths (TECH-03).
 */
class TheaterViewModel(private val container: AppContainer) {
    private val content: PreviewContent = container.previewContent
    private val scope = container.appScope
    private val _state = MutableStateFlow(TheaterUiState(catalog = buildCatalog()))
    val state: StateFlow<TheaterUiState> = _state.asStateFlow()

    private var session: TheaterSession? = null
    private val resetArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private var openRequestedAtMs: Long? = null
    private var windowShownLogged = false

    init {
        scope.launch { container.debugCommands.collect(::onDebugCommand) }
    }

    fun attach(session: TheaterSession) {
        this.session = session
        _state.value.story?.let { session.startStory(it.storyId) }
    }

    fun detach(session: TheaterSession) {
        if (this.session === session) this.session = null
    }

    /** The window was closed with its system control (SP-07): the story is abandoned and setup returns to Story. */
    fun onWindowClosed(session: TheaterSession) {
        if (this.session === session && _state.value.story != null) endStory(reason = REASON_WINDOW_CLOSED)
    }

    fun onWindowShown() {
        if (windowShownLogged) return
        windowShownLogged = true
        CyLog.evt("launch_window_shown", "elapsed_ms" to SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())
    }

    fun onStoryShown() {
        val requestedAt = openRequestedAtMs ?: return
        openRequestedAtMs = null
        CyLog.evt("theater_opened", "ms" to container.clock() - requestedAt)
    }

    fun onLifecycle(foreground: Boolean) {
        CyLog.evt("lifecycle", "container" to "theater", "state" to if (foreground) "foreground" else "background")
        if (_state.value.story == null) return
        if (foreground) session?.resume(PAUSE_SYSTEM) else session?.pause(PAUSE_SYSTEM)
    }

    fun onEvent(event: TheaterEvent) {
        when (event) {
            TheaterEvent.Play -> navigate { push(LobbyRoute.DIFFICULTY) }
            TheaterEvent.OpenSettings -> navigate { push(LobbyRoute.SETTINGS) }
            TheaterEvent.Back -> {
                disarmReset()
                navigate { pop() }
            }
            TheaterEvent.PrimaryAction -> primaryAction()
            is TheaterEvent.SelectDifficulty -> selectDifficulty(event.difficulty)
            is TheaterEvent.SelectCompanion -> selectCompanion(event.companionId)
            is TheaterEvent.SelectGenre -> selectGenre(event.genreId)
            is TheaterEvent.SelectStory -> selectStory(event.storyId)
            TheaterEvent.BeginStory -> beginStory()
            TheaterEvent.EndStory -> endStory(reason = REASON_USER)
            TheaterEvent.RunProbe -> runProbe()
            is TheaterEvent.SetVideoVolume -> setVideoVolume(event.volume)
            TheaterEvent.CommitVideoVolume -> settingChanged("video_volume", _state.value.settings.videoVolume)
            is TheaterEvent.SetSoundEffects -> updateSetting("sfx", event.on) { it.copy(soundEffects = event.on) }
            is TheaterEvent.SetTextScale -> updateSetting("text_scale", event.scale) { it.copy(textScale = event.scale) }
            is TheaterEvent.SetReduceMotion -> updateSetting("reduce_motion", event.on) { it.copy(reduceMotion = event.on) }
            is TheaterEvent.SetLanguage ->
                if (_state.value.story == null) updateSetting("language", event.tag) { it.copy(language = event.tag) }
            TheaterEvent.ResetProgress -> resetProgress()
        }
    }

    private fun primaryAction() {
        val s = _state.value
        when (s.nav.current) {
            LobbyRoute.TITLE -> onEvent(TheaterEvent.Play)
            LobbyRoute.DIFFICULTY -> if (s.selection.difficulty != null) navigate { advance() }
            LobbyRoute.COMPANION -> if (s.selection.companionId != null) navigate { advance() }
            LobbyRoute.GENRE -> if (s.selection.genreId != null) navigate { advance() }
            LobbyRoute.STORY -> beginStory()
            LobbyRoute.SETTINGS -> onEvent(TheaterEvent.Back)
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
        }
    }

    private fun selectDifficulty(difficulty: Difficulty): Boolean {
        _state.update { it.copy(selection = it.selection.withDifficulty(difficulty)) }
        CyLog.evt("difficulty_selected", "id" to difficulty.name)
        return true
    }

    private fun selectCompanion(companionId: String): Boolean {
        if (content.companion(companionId) == null) return false
        _state.update { it.copy(selection = it.selection.withCompanion(companionId)) }
        CyLog.evt("companion_selected", "id" to companionId)
        return true
    }

    private fun selectGenre(genreId: String): Boolean {
        if (_state.value.catalog.genres.none { it.genre.id == genreId && it.enabled }) return false
        _state.update { it.copy(selection = it.selection.withGenre(genreId)) }
        CyLog.evt("genre_selected", "id" to genreId)
        return true
    }

    private fun selectStory(storyId: String): Boolean {
        val story = content.story(storyId) ?: return false
        _state.update { it.copy(selection = it.selection.withStory(story.id, story.genreId)) }
        CyLog.evt("story_selected", "id" to story.id)
        return true
    }

    private fun beginStory() {
        val s = _state.value
        val selection = s.selection
        if (s.story != null || !selection.beginEnabled()) return
        val story = content.story(selection.storyId) ?: return
        val companionId = selection.companionId ?: return
        val difficulty = selection.difficulty ?: return
        CyLog.evt("theater_open_requested", "story" to story.id, "companion" to companionId, "difficulty" to difficulty.name)
        openRequestedAtMs = container.clock()
        _state.update { it.copy(story = StoryUi(story.id, story.title, story.genreId, companionId, difficulty)) }
        navigate { runStarted() }
        session?.startStory(story.id)
    }

    private fun endStory(reason: String) {
        if (_state.value.story == null) return
        session?.endStory()
        _state.update { it.copy(story = null) }
        navigate { runEnded(LobbyRoute.STORY) }
        CyLog.evt("theater_closed", "reason" to reason)
    }

    private fun runProbe() {
        val story = _state.value.story
        val session = session
        if (story == null || session == null) {
            CyLog.evt("probe_skipped", "reason" to if (story == null) "not_in_story" else "no_window")
            return
        }
        if (story.probeRunning) return
        updateStory { it.copy(probeRunning = true, probeStatus = null) }
        scope.launch {
            val results = session.runProbe { status -> updateStory { it.copy(probeStatus = status) } }
            val summary = results.joinToString(" · ") { "${it.mode.name} ${if (it.ok) "ok" else "failed"}" }
            updateStory { it.copy(probeRunning = false, probeStatus = summary) }
        }
    }

    private fun setVideoVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        _state.update { it.copy(settings = it.settings.copy(videoVolume = clamped)) }
        session?.setVolume(clamped / 100f)
    }

    private fun resetProgress() {
        if (resetArm.tap(container.clock())) {
            _state.update { it.copy(settings = it.settings.copy(resetArmed = false)) }
            settingChanged("reset_progress", 1)
        } else {
            _state.update { it.copy(settings = it.settings.copy(resetArmed = true)) }
            scope.launch {
                delay(UiConfig.CONFIRM_ARM_MS)
                if (!resetArm.isArmed(container.clock())) _state.update { it.copy(settings = it.settings.copy(resetArmed = false)) }
            }
        }
    }

    private fun disarmReset() {
        resetArm.reset()
        _state.update { it.copy(settings = it.settings.copy(resetArmed = false)) }
    }

    private fun updateSetting(key: String, value: Any, transform: (SettingsUi) -> SettingsUi) {
        _state.update { it.copy(settings = transform(it.settings)) }
        settingChanged(key, value)
    }

    private fun settingChanged(key: String, value: Any) {
        CyLog.evt("settings_changed", "key" to key, "value" to value)
    }

    private fun updateStory(transform: (StoryUi) -> StoryUi) {
        _state.update { s -> s.story?.let { s.copy(story = transform(it)) } ?: s }
    }

    private fun navigate(transform: LobbyNav.() -> LobbyNav) {
        val before = _state.value.nav
        val after = before.transform()
        if (after == before) return
        _state.update { it.copy(nav = after) }
        if (before.current != after.current) {
            CyLog.evt("lobby_route", "from" to before.current.name, "to" to after.current.name)
        }
    }

    // Debug commands (§5.7, Phase 1 rows) behave like the UI intents.
    private fun onDebugCommand(command: DebugCommand) {
        val arg = command.arg?.trim().orEmpty()
        when (command.cmd.trim().lowercase()) {
            "route" -> LobbyRoute.parse(arg)?.let(::goTo)
            "difficulty" -> Difficulty.parse(arg)?.let { if (selectDifficulty(it)) goTo(LobbyRoute.COMPANION) }
            "companion" -> if (selectCompanion(arg)) goTo(LobbyRoute.GENRE)
            "genre" -> if (selectGenre(arg.uppercase())) goTo(LobbyRoute.STORY)
            "story" -> if (selectStory(arg)) goTo(LobbyRoute.STORY)
            "begin" -> beginStory()
            "end_story" -> endStory(reason = REASON_USER)
            "dump_state" -> dumpState()
            "probe" -> runProbe()
            "probe_result" -> probeResult(arg)
            "video_backend" ->
                if (arg == VideoConfig.BACKEND_CYPRESS || arg == VideoConfig.BACKEND_POSTER) {
                    container.debugHooks.setVideoBackend(container.app, arg)
                    settingChanged("video_backend", arg)
                }
            else -> CyLog.evt("debug_cmd_unknown", "cmd" to command.cmd)
        }
    }

    /** Same as navigating there from the Title screen; ignored while a story plays. */
    private fun goTo(route: LobbyRoute) {
        if (_state.value.story != null) return
        when (route) {
            LobbyRoute.TITLE -> navigate { resetTo(LobbyRoute.TITLE) }
            LobbyRoute.SETTINGS -> navigate { resetTo(LobbyRoute.TITLE).push(LobbyRoute.SETTINGS) }
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
            else -> navigate { runEnded(route) }
        }
    }

    private fun dumpState() {
        val s = _state.value
        CyLog.evt(
            "state",
            "route" to s.nav.current.name,
            "run" to s.story?.storyId,
            "phase" to if (s.story != null) "PROBE" else null,
            "scene" to null,
            "clip" to session?.clipId,
            "clip_state" to session?.clipState,
            "clip_pos_ms" to session?.clipPositionMs,
            "props" to session?.propsPlaced,
            "charges" to null,
        )
    }

    private fun probeResult(answers: String) {
        val values = answers.split(' ', ',').mapNotNull { part -> part.split('=').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        container.debugHooks.recordProbeResult(container.app, answers)
        CyLog.evt(
            "probe_props",
            "front_ok" to values["front"],
            "behind_ok" to values["behind"],
            "lit_ok" to values["lit"],
            "hold_ok" to values["hold"],
        )
    }

    private fun buildCatalog(): SetupCatalog =
        SetupCatalog(
            companions = content.companions,
            genres =
                content.genres.map { genre ->
                    GenreUi(genre, enabled = content.storiesFor(genre.id).isNotEmpty(), won = 0, total = content.storiesPerGenre)
                },
            stories = content.stories,
            storiesTotal = content.storiesTotal,
            achievementsTotal = content.achievementsTotal,
        )

    private companion object {
        const val PAUSE_SYSTEM = "SYSTEM"
        const val REASON_USER = "user"
        const val REASON_WINDOW_CLOSED = "window_closed"
    }
}
