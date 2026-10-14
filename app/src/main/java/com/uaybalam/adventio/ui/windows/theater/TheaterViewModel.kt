package com.uaybalam.adventio.ui.windows.theater

import android.os.Process
import android.os.SystemClock
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.core.config.AchievementConfig
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.run.ConfirmArm
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.data.content.ContentState
import com.uaybalam.adventio.domain.StoryDirector
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import com.uaybalam.adventio.platform.DebugCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * State holder of the one theater window (one-window design): the setup routes and story mode. A run is a
 * [StoryDirector]; Begin story, Restart and Play again create one in place, and Results, Exit story and a
 * window close leave story mode back into setup. UI intents and debug commands take the same paths (TECH-03).
 */
class TheaterViewModel(private val container: AppContainer) {
    private val scope = container.appScope
    private val clock = container.clock
    private val content = container.contentRepository
    private val clips = container.clipLibrary
    private val progress = container.progressRepository

    private val _state = MutableStateFlow(TheaterUiState())
    val state: StateFlow<TheaterUiState> = _state.asStateFlow()

    private var session: TheaterSession? = null
    private var director: StoryDirector? = null
    private var directorJob: Job? = null
    private val resetArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private val restartArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private val exitArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private var forcedSeed: Long? = null
    private var runNumber = 0
    private var openRequestedAtMs: Long? = null
    private var windowShownLogged = false
    private var clipsReported = false

    init {
        scope.launch { container.debugCommands.collect(::onDebugCommand) }
        scope.launch {
            combine(content.state, progress.progress, clips.ready) { contentState, progress, clipsReady ->
                Triple(contentState, progress, clipsReady)
            }.collect { (contentState, progress, clipsReady) -> refreshCatalog(contentState, progress, clipsReady) }
        }
    }

    fun attach(session: TheaterSession) {
        this.session = session
        val run = director ?: return
        session.enterStory(run.story, requireNotNull(bundle()).catalog, run.setup.runId)
        run.attach(session)
    }

    fun detach(session: TheaterSession) {
        if (this.session !== session) return
        director?.detach(session)
        this.session = null
    }

    /** The window was closed with its system control (SP-07): the run is abandoned and setup returns to Story. */
    fun onWindowClosed(session: TheaterSession) {
        if (this.session === session && director != null) abandon(REASON_WINDOW_CLOSED)
    }

    fun onWindowShown() {
        if (windowShownLogged) return
        windowShownLogged = true
        CyLog.evt("launch_window_shown", "elapsed_ms" to SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())
    }

    fun onStoryShown() {
        val requestedAt = openRequestedAtMs ?: return
        openRequestedAtMs = null
        CyLog.evt("theater_opened", "ms" to clock() - requestedAt)
    }

    /** Window lifecycle (SP-07, FR-12): background and foreground feed the SYSTEM pause reason. */
    fun onLifecycle(foreground: Boolean) {
        CyLog.evt("lifecycle", "container" to "theater", "state" to if (foreground) "foreground" else "background")
        val run = director ?: return
        if (run.finished) return
        if (foreground) run.resume(PauseReason.SYSTEM) else run.pause(PauseReason.SYSTEM)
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
            TheaterEvent.ContinueRun -> director?.continueRun()
            is TheaterEvent.ChooseOption -> director?.choose(event.optionId)
            TheaterEvent.UseAbility -> director?.useAbility()
            TheaterEvent.PauseRun -> director?.pause(PauseReason.USER)
            TheaterEvent.ResumeRun -> {
                disarmPauseMenu()
                director?.resume(PauseReason.USER)
            }
            TheaterEvent.RestartStory -> if (twoTap(restartArm) { copy(restartArmed = it) }) restart()
            TheaterEvent.ExitStory -> if (twoTap(exitArm) { copy(exitArmed = it) }) abandon(REASON_USER)
            is TheaterEvent.Result -> result(event.action)
            is TheaterEvent.SetSoundEffects -> updateSetting("sfx", event.on) { it.copy(soundEffects = event.on) }
            is TheaterEvent.SetTextScale -> updateSetting("text_scale", event.scale) { it.copy(textScale = event.scale) }
            is TheaterEvent.SetReduceMotion -> updateSetting("reduce_motion", event.on) { it.copy(reduceMotion = event.on) }
            is TheaterEvent.SetLanguage ->
                if (_state.value.story == null) updateSetting("language", event.tag) { it.copy(language = event.tag) }
            TheaterEvent.ResetProgress -> resetProgress()
        }
    }

    private fun bundle(): ContentBundle? = (content.state.value as? ContentState.Ready)?.bundle

    private fun refreshCatalog(contentState: ContentState, progress: Progress, clipsReady: Boolean) {
        val bundle = (contentState as? ContentState.Ready)?.bundle
        val status =
            when {
                contentState is ContentState.Failed -> ContentStatus.FAILED
                bundle != null && clipsReady -> ContentStatus.READY
                else -> ContentStatus.LOADING
            }
        val catalog =
            if (bundle == null) {
                SetupCatalog()
            } else {
                SetupCatalog(
                    companions = bundle.companions,
                    genres =
                        bundle.genres.map { genre ->
                            val stories = bundle.storiesFor(genre.id)
                            GenreUi(genre, enabled = stories.isNotEmpty(), won = stories.count { it.id in progress.completed }, total = STORIES_PER_GENRE)
                        },
                    stories =
                        bundle.stories.map { story ->
                            val thumbnail = if (clipsReady) clips.resolve(ClipIds.storyClip(story.id, ClipIds.INTRO)).thumbnail else null
                            StoryCardUi(story, thumbnail, progress.completed[story.id]?.best)
                        },
                    storiesTotal = AchievementConfig.EVERY_PATH.size,
                )
            }
        _state.update {
            it.copy(contentStatus = status, catalog = catalog, storiesWon = progress.completed.size, achievementsEarned = progress.achievements.size)
        }
        if (bundle != null && clipsReady && !clipsReported) {
            clipsReported = true
            clips.report(bundle.stories.flatMap(ClipIds::story) + bundle.companions.flatMap(ClipIds::companion))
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
        if (_state.value.catalog.companion(companionId) == null) return false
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
        val story = bundle()?.story(storyId) ?: return false
        _state.update { it.copy(selection = it.selection.withStory(story.id, story.genre)) }
        CyLog.evt("story_selected", "id" to story.id)
        return true
    }

    private fun beginStory() {
        val s = _state.value
        if (s.story != null || s.contentStatus != ContentStatus.READY || !s.selection.beginEnabled()) return
        val bundle = bundle() ?: return
        val story = bundle.story(s.selection.storyId) ?: return
        val companion = bundle.companion(s.selection.companionId) ?: return
        val difficulty = s.selection.difficulty ?: return
        CyLog.evt("theater_open_requested", "story" to story.id, "companion" to companion.id, "difficulty" to difficulty.name)
        openRequestedAtMs = clock()
        navigate { runStarted() }
        startRun(story, companion, difficulty, previousRunId = null)
    }

    /** A new run of [story] in the open window (Begin story, Restart story, Play again, Try again). */
    private fun startRun(
        story: Story,
        companion: Companion,
        difficulty: Difficulty,
        previousRunId: String?,
    ) {
        directorJob?.cancel()
        director?.dispose()
        val setup = RunSetup(UUID.randomUUID().toString(), story.id, companion.id, difficulty, forcedSeed ?: container.newSeed(), ++runNumber)
        forcedSeed = null
        val run = StoryDirector(setup, story, companion, scope, clock, progress, clips, container.debugHooks.enabled)
        director = run
        previousRunId?.let { CyLog.evt("run_restarted", "old" to it, "new" to setup.runId) }
        restartArm.reset()
        exitArm.reset()
        val header =
            StoryHeader(
                runId = setup.runId,
                storyId = story.id,
                storyTitle = story.title,
                genreId = story.genre,
                genreAccent = bundle()?.genre(story.genre)?.accent,
                companionId = companion.id,
                companionName = companion.name,
                abilityName = companion.ability.name,
                abilityKind = requireNotNull(companion.ability.abilityKind),
                difficulty = difficulty,
            )
        _state.update { it.copy(story = StoryUi(header, run.ui.value)) }
        directorJob =
            scope.launch {
                combine(run.ui, run.earned) { ui, earned -> ui to earned }.collect { (ui, earned) ->
                    _state.update { s -> s.story?.let { s.copy(story = it.copy(run = ui, earned = earned)) } ?: s }
                }
            }
        session?.let { window ->
            window.enterStory(story, requireNotNull(bundle()).catalog, setup.runId)
            run.attach(window)
        }
        run.start()
    }

    private fun restart() {
        val run = director ?: return
        startRun(run.story, run.companion, run.setup.difficulty, previousRunId = run.setup.runId)
    }

    /** FR-11 Results routing, in the one window. */
    private fun result(action: ResultAction) {
        if (director?.finished != true) return
        when (action) {
            ResultAction.PLAY_AGAIN, ResultAction.TRY_AGAIN -> restart()
            ResultAction.CHANGE_COMPANION -> leaveStory(LobbyRoute.COMPANION, REASON_END)
            ResultAction.CHANGE_STORY -> leaveStory(LobbyRoute.STORY, REASON_END)
            ResultAction.LOBBY -> leaveStory(LobbyRoute.TITLE, REASON_END)
        }
    }

    /** Exit story or a closed window: `run_abandoned`, then setup at Story (FR-12, SP-07). */
    private fun abandon(reason: String) {
        val run = director ?: return
        if (!run.finished) run.exit(reason)
        leaveStory(LobbyRoute.STORY, reason)
    }

    private fun leaveStory(target: LobbyRoute, reason: String) {
        directorJob?.cancel()
        director?.dispose()
        director = null
        session?.leaveStory()
        _state.update { it.copy(story = null) }
        navigate { runEnded(target) }
        CyLog.evt("theater_closed", "reason" to reason)
    }

    /** Two-tap confirmation (FR-12, UI-11): true on the confirming tap; the armed label clears after the window. */
    private fun twoTap(arm: ConfirmArm, set: PauseMenuUi.(Boolean) -> PauseMenuUi): Boolean {
        val confirmed = arm.tap(clock())
        updatePauseMenu { it.set(!confirmed) }
        if (!confirmed) {
            scope.launch {
                delay(UiConfig.CONFIRM_ARM_MS)
                if (!arm.isArmed(clock())) updatePauseMenu { it.set(false) }
            }
        }
        return confirmed
    }

    private fun disarmPauseMenu() {
        restartArm.reset()
        exitArm.reset()
        updatePauseMenu { PauseMenuUi() }
    }

    private fun updatePauseMenu(transform: (PauseMenuUi) -> PauseMenuUi) {
        _state.update { s -> s.story?.let { s.copy(story = it.copy(pauseMenu = transform(it.pauseMenu))) } ?: s }
    }

    private fun resetProgress() {
        if (resetArm.tap(clock())) {
            _state.update { it.copy(resetArmed = false) }
            progress.reset()
            settingChanged("reset_progress", 1)
        } else {
            _state.update { it.copy(resetArmed = true) }
            scope.launch {
                delay(UiConfig.CONFIRM_ARM_MS)
                if (!resetArm.isArmed(clock())) _state.update { it.copy(resetArmed = false) }
            }
        }
    }

    private fun disarmReset() {
        resetArm.reset()
        _state.update { it.copy(resetArmed = false) }
    }

    private fun updateSetting(key: String, value: Any, transform: (SettingsUi) -> SettingsUi) {
        _state.update { it.copy(settings = transform(it.settings)) }
        settingChanged(key, value)
    }

    private fun settingChanged(key: String, value: Any) {
        CyLog.evt("settings_changed", "key" to key, "value" to value)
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

    // Debug commands (§5.7, Phase 1 and Phase 2 rows) behave like the UI intents.
    private fun onDebugCommand(command: DebugCommand) {
        val arg = command.arg?.trim().orEmpty()
        when (command.cmd.trim().lowercase()) {
            "route" -> LobbyRoute.parse(arg)?.let(::goTo)
            "difficulty" -> Difficulty.parse(arg)?.let { if (selectDifficulty(it)) goTo(LobbyRoute.COMPANION) }
            "companion" -> if (selectCompanion(arg)) goTo(LobbyRoute.GENRE)
            "genre" -> if (selectGenre(arg.uppercase())) goTo(LobbyRoute.STORY)
            "story" -> if (selectStory(arg)) goTo(LobbyRoute.STORY)
            "begin" -> beginStory()
            "seed" -> arg.toLongOrNull()?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.let { forcedSeed = it }
            "continue" -> director?.continueRun()
            "choose" -> director?.let { run -> (arg.toIntOrNull()?.let(run::optionAt) ?: arg).let(run::choose) }
            "ability" -> director?.useAbility()
            "pause" -> director?.pause(PauseReason.USER)
            "resume" -> director?.resume(PauseReason.USER)
            "background" -> director?.pause(PauseReason.SYSTEM)
            "foreground" -> director?.resume(PauseReason.SYSTEM)
            "restart" -> restart()
            "end_story", "exit_story" -> abandon(REASON_USER)
            "results" -> resultAction(arg)?.let(::result)
            "hide_clip" -> hideClip(arg)
            "complete_story" -> completeStory(arg)
            "reset_progress" -> {
                progress.reset()
                settingChanged("reset_progress", 1)
            }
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

    private fun resultAction(arg: String): ResultAction? =
        when (arg.lowercase()) {
            "play_again" -> ResultAction.PLAY_AGAIN
            "try_again" -> ResultAction.TRY_AGAIN
            "change_companion" -> ResultAction.CHANGE_COMPANION
            "change_story" -> ResultAction.CHANGE_STORY
            "lobby" -> ResultAction.LOBBY
            else -> null
        }

    private fun hideClip(arg: String) {
        val clipId = arg.takeUnless { it.isBlank() || it.equals("none", ignoreCase = true) }
        clips.hiddenClip = clipId
        container.debugHooks.setHiddenClip(container.app, clipId)
    }

    private fun completeStory(storyId: String) {
        val bundle = bundle() ?: return
        if (bundle.story(storyId) == null) return
        val selection = _state.value.selection
        val companionId = selection.companionId ?: bundle.companions.first().id
        progress.recordWin(storyId, companionId, selection.difficulty ?: Difficulty.NORMAL)
    }

    private fun dumpState() {
        val s = _state.value
        val run = director
        CyLog.evt(
            "state",
            "route" to s.nav.current.name,
            "run" to run?.setup?.runId,
            "phase" to run?.phase?.label,
            "scene" to run?.phase?.scene,
            "clip" to run?.currentClipId,
            "clip_state" to session?.clipState,
            "clip_pos_ms" to session?.clipPositionMs,
            "props" to session?.propsPlaced,
            "charges" to run?.charges,
        )
    }

    private fun runProbe() {
        val window = session
        if (window == null) {
            CyLog.evt("probe_skipped", "reason" to "no_window")
            return
        }
        scope.launch {
            window.runProbe { }
            director?.recue()
        }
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
}

private const val REASON_USER = "user"
private const val REASON_END = "end"
private const val REASON_WINDOW_CLOSED = "window_closed"

/** "n of 2 won" (§6.4): every genre ships two stories, whichever are installed now. */
private const val STORIES_PER_GENRE = 2
