package com.uaybalam.adventio.ui.windows.theater

import android.os.Process
import android.os.SystemClock
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.core.book.BookView
import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.nav.LobbyNav
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.progress.SnapshotPolicy
import com.uaybalam.adventio.core.room.RoomEffect
import com.uaybalam.adventio.core.room.RoomInput
import com.uaybalam.adventio.core.room.RoomMeshLabels
import com.uaybalam.adventio.core.room.RoomMeshMode
import com.uaybalam.adventio.core.room.RoomOpenResult
import com.uaybalam.adventio.core.room.RoomStage
import com.uaybalam.adventio.core.room.RoomStageMachine
import com.uaybalam.adventio.core.room.StoryPropsSpace
import com.uaybalam.adventio.core.run.AutoplayMode
import com.uaybalam.adventio.core.run.ConfirmArm
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.core.settings.Settings
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.data.content.ContentState
import com.uaybalam.adventio.domain.SnapshotState
import com.uaybalam.adventio.domain.StoryDirector
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.minigame.HitPart
import com.uaybalam.adventio.core.minigame.MinigameMachine
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.breach.BreachTarget
import com.uaybalam.adventio.core.minigame.breach.BreachTune
import com.uaybalam.adventio.core.minigame.breach.BreachTuning
import com.uaybalam.adventio.core.minigame.breach.BreachTunings
import com.uaybalam.adventio.core.minigame.gate.GateTune
import com.uaybalam.adventio.core.minigame.gate.GateTuning
import com.uaybalam.adventio.core.minigame.gate.GateTunings
import com.uaybalam.adventio.core.minigame.stopword.StopWordInput
import com.uaybalam.adventio.core.minigame.stopword.StopWordTune
import com.uaybalam.adventio.core.minigame.stopword.StopWordTuning
import com.uaybalam.adventio.core.minigame.stopword.StopWordTunings
import com.uaybalam.adventio.domain.BallistaGesture
import com.uaybalam.adventio.domain.BreachDirector
import com.uaybalam.adventio.domain.BreachHudUi
import com.uaybalam.adventio.domain.BreachInputs
import com.uaybalam.adventio.domain.BallistaHudUi
import com.uaybalam.adventio.domain.MinigameDirector
import com.uaybalam.adventio.ecs.minigame.BallistaPart
import com.uaybalam.adventio.domain.MinigameInputs
import com.uaybalam.adventio.domain.GateBlock
import com.uaybalam.adventio.domain.GateDirector
import com.uaybalam.adventio.domain.GateHudUi
import com.uaybalam.adventio.domain.GateInputs
import com.uaybalam.adventio.ecs.minigame.GateHit
import com.uaybalam.adventio.ecs.minigame.StopWordHit
import com.uaybalam.adventio.domain.StopWordDirector
import com.uaybalam.adventio.domain.StopWordHudUi
import com.uaybalam.adventio.domain.StopWordInputs
import com.uaybalam.adventio.domain.StopWordScreenUi
import com.uaybalam.adventio.domain.MinimizeMode
import com.uaybalam.adventio.ecs.RoomMeshSettings
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AppContainer
import com.uaybalam.adventio.platform.DebugCommand
import com.uaybalam.adventio.platform.RoomStageDoor
import com.uaybalam.adventio.ui.stages.room.RoomPropsSettings
import com.uaybalam.adventio.ui.stages.room.RoomSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * State holder of the one theater window (one-window design): the setup routes and story mode. A run is a
 * [StoryDirector]; Begin story, Restart and Play again create one in place, the Title's Resume restores the
 * saved run (FR-22), and Results, Exit story and a window close leave story mode back into setup. Progress, the
 * saved run and the settings persist through their repositories. UI intents and debug commands take the same
 * paths (TECH-03).
 */
class TheaterViewModel(private val container: AppContainer) {
    private val scope = container.appScope
    private val clock = container.clock
    private val epochClock = container.epochClock
    private val content = container.contentRepository
    private val clips = container.clipLibrary
    private val progress = container.progressRepository
    private val snapshots = container.snapshotRepository
    private val settings = container.settingsRepository
    private val art = container.artSource

    private val _state = MutableStateFlow(TheaterUiState())
    val state: StateFlow<TheaterUiState> = _state.asStateFlow()

    private var session: TheaterSession? = null

    /**
     * The room Stage (branch room-stage-props, 2026-10-26): its door, its content while it's open, and its state. A story
     * begun or resumed opens it and leaving the story closes it; [RoomStageMachine] says where the story's props stand.
     * Inputs that arrive while one is being reduced queue behind it.
     */
    private val door = RoomStageDoor(container.app, scope, clock)
    private var room: RoomSession? = null
    private var roomStage = RoomStage()
    private val roomInputs = ArrayDeque<RoomInput>()
    private var reducingRoom = false
    private var holdJob: Job? = null

    /** DBG `room_props`, `room_scale` and `room_fail` (not saved). */
    private var roomEnabled = RoomConfig.ENABLED
    private var roomSettings = RoomPropsSettings(RoomConfig.SCALE)
    private var roomFail: RoomOpenResult? = null

    /** The room's world mesh (2026-11-18; DBG `room_mesh`, `room_mesh_labels`; not saved). */
    private var roomMesh = RoomMeshSettings()
    private var director: StoryDirector? = null

    /**
     * The running story's mini-game scene (the ballista, 2026-11-23), run-scoped like [director]: it hides the window
     * while it's played and brings it back before any way out. DBG `minigame_enabled`, `minigame_minimize` and
     * `minigame_spheres` (not saved).
     */
    private var minigame: MinigameDirector? = null
    private var minigameEnabled = MinigameConfig.ENABLED
    private var minimizeMode = MinimizeMode.ON
    private var minigameSpheres = false
    private val _minigameHud = MutableStateFlow<BallistaHudUi?>(null)

    /** The ballista's HUD while a game is on (the room composes its attachment panel from it). */
    val minigameHud: StateFlow<BallistaHudUi?> = _minigameHud.asStateFlow()

    /**
     * Gatehouse Lockdown (2026-11-25): the run's gate, for a story with one (phase 2), offered while the run waits in GATE
     * and started by "Bar the gate". Like the ballista's game it hides the window while it's played and brings it back
     * before any way out.
     */
    private var gate: GateDirector? = null
    private val _gateHud = MutableStateFlow<GateHudUi?>(null)

    /** DBG `gate_tune`'s figures for the gate's next game (phase 3; not saved): GateConfigCore's until tuned. */
    private var gateTuning = GateTuning.DEFAULT

    /** The gate's HUD while its game is on (the room composes its attachment panel from it). */
    val gateHud: StateFlow<GateHudUi?> = _gateHud.asStateFlow()

    /**
     * Hold the Gate (2026-11-27): the run's breach, for a story with one, offered while the run waits in BREACH after the
     * scene it follows and started by "Hold the gate". Like the gate it hides the window while it's played.
     */
    private var breach: BreachDirector? = null
    private val _breachHud = MutableStateFlow<BreachHudUi?>(null)

    /** DBG `breach_tune`'s figures for the breach's next game (not saved): BreachConfigCore's until tuned. */
    private var breachTuning = BreachTuning.DEFAULT

    /** The breach's HUD while its game is on (the room composes its attachment panel from it). */
    val breachHud: StateFlow<BreachHudUi?> = _breachHud.asStateFlow()

    /**
     * The Last Word (2026-11-29): the run's console game, for a story with one, offered while the run waits on its words, then
     * on its lever, and started by the console's button. Like the gate it hides the window while it's played.
     */
    private var stopword: StopWordDirector? = null
    private val _stopWordHud = MutableStateFlow<StopWordHudUi?>(null)
    private val _stopWordScreen = MutableStateFlow<StopWordScreenUi?>(null)

    /** DBG `stopword_tune`'s figures for the next game (not saved): StopWordConfigCore's and the story's until tuned. */
    private var stopWordTuning = StopWordTuning.DEFAULT

    /** The scanner and Nine's screen while the game is on (the room composes their attachment panels from them). */
    val stopWordHud: StateFlow<StopWordHudUi?> = _stopWordHud.asStateFlow()
    val stopWordScreen: StateFlow<StopWordScreenUi?> = _stopWordScreen.asStateFlow()
    private var directorJob: Job? = null
    private val resetArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private val restartArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private val exitArm = ConfirmArm(UiConfig.CONFIRM_ARM_MS)
    private var forcedSeed: Long? = null

    /** DBG `run_difficulty`: the difficulty new runs play at instead of the story's (2026-10-23); not saved. */
    private var difficultyOverride: Difficulty? = null

    /** DBG `prop_swap`: one catalog asset placed in another's stead in the prop sets placed from now on (2026-10-26). */
    private var propSwap: Pair<String, String>? = null
    private var runNumber = 0

    /** Begin story or Resume is laying the book down (2026-11-16); the run starts once it lies. */
    private var beginning = false

    /** DBG `autoplay` sent while the book lies down: it applies to the run that starts then. */
    private var pendingAutoplay: String? = null

    /** DBG `book_jump`: the next route change puts the book there at once instead of moving it. */
    private var jumpBook = false
    private var bookJob: Job? = null
    private var openRequestedAtMs: Long? = null
    private var windowShownLogged = false
    private var clipsReported = false
    private var defaultsApplied = false

    init {
        scope.launch { container.debugCommands.collect(::onDebugCommand) }
        scope.launch {
            val media = combine(clips.ready, art.ready) { clipsReady, artReady -> clipsReady && artReady }
            combine(content.state, media, progress.progress, progress.loaded, snapshots.state) { contentState, mediaReady, progress, progressLoaded, snapshot ->
                CatalogInputs(contentState, mediaReady, progress, progressLoaded, snapshot)
            }.collect(::refreshCatalog)
        }
        scope.launch {
            settings.settings.collect { saved ->
                _state.update {
                    it.copy(
                        settings =
                            it.settings.copy(
                                soundEffects = saved.soundEffects,
                                textScale = saved.textScale,
                                reduceMotion = saved.reduceMotion,
                                narration = saved.narration,
                                music = saved.music,
                                screenSize = saved.screenSize,
                            ),
                    )
                }
                director?.setNarration(saved.narration)
                director?.setMusic(saved.music)
                minigame?.refresh()
                gate?.refresh()
                breach?.refresh()
                stopword?.refresh()
            }
        }
        // The UI theme on screen (2026-10-23): the video panel takes its screen corner.
        scope.launch {
            _state.map { ThemeChoice(it.uiTheme(), it.story?.header?.genreId, it.themeOverride) }.distinctUntilChanged().collect { choice ->
                CyLog.evt(
                    "ui_theme",
                    "theme" to choice.theme.name,
                    "genre" to choice.genreId,
                    "fallback" to UiTheme.isFallback(choice.genreId),
                    "override" to (choice.override != null),
                    "corner_dp" to choice.theme.screenCornerDp,
                )
                session?.setTheme(choice.theme)
            }
        }
        // The storybook (2026-11-16): the book follows the lobby route, and a run sends it away below the window.
        scope.launch {
            _state.map { BookView.forRoute(it.nav.current) }.distinctUntilChanged().collect { view ->
                val jump = jumpBook
                jumpBook = false
                session?.showBook(view, jump)
            }
        }
    }

    private data class ThemeChoice(val theme: UiTheme, val genreId: String?, val override: UiTheme?)

    fun attach(session: TheaterSession) {
        this.session = session
        session.setTheme(_state.value.uiTheme())
        session.showBook(BookView.forRoute(_state.value.nav.current), jump = true)
        bookJob?.cancel()
        bookJob = scope.launch { session.bookMoving.collect { moving -> _state.update { it.copy(bookMoving = moving) } } }
        bundle()?.let { session.setLobby(swapped(it.lobby.props), it.catalog) }
        routeProps()
        val run = director ?: return
        session.enterStory(run.story.copy(props = swapped(run.story.props)), requireNotNull(bundle()).catalog, run.setup.runId)
        run.attach(session)
    }

    fun detach(session: TheaterSession) {
        if (this.session !== session) return
        director?.detach(session)
        this.session = null
        bookJob?.cancel()
        bookJob = null
        _state.update { it.copy(bookMoving = false) }
    }

    /**
     * The window was closed with its system control (SP-07): the run is abandoned and setup returns to Story. The
     * saved run is kept, so the Title offers Resume (FR-22).
     */
    fun onWindowClosed(session: TheaterSession) {
        if (this.session === session && director != null) abandon(RunAction.Exit.WINDOW_CLOSED)
    }

    /** The theater window lends its navigator while it's composed: PICO opens a Stage through a window's navigator. */
    fun attachStageDoor(navigator: SpatialNavigator) = door.attach(navigator)

    fun detachStageDoor(navigator: SpatialNavigator) = door.detach(navigator)

    /** The room Stage's view is ready (it opened, or came back). */
    fun onRoomReady(room: RoomSession) {
        this.room = room
        room.setMesh(roomMesh)
        room.onBallistaReady = { minigame?.refresh() }
        if (stopword != null) room.preloadStopWord()
        room.onGateReady = { gate?.refresh() }
        room.onBreachReady = { breach?.refresh() }
        room.onStopWordReady = { stopword?.refresh() }
        if (minigame != null) room.preloadBallista()
        if (gate != null) room.preloadGate()
        if (breach != null) room.preloadBreach()
        CyLog.evt("room_ready", "space" to door.spaceState())
        reduceRoom(RoomInput.Ready)
    }

    /** The room Stage's composition went away: closed by the system, or ([recreating]) its Activity is being recreated. */
    fun onRoomGone(
        room: RoomSession,
        recreating: Boolean,
    ) {
        // A room the app closed was let go when the close finished.
        if (this.room !== room) return
        this.room = null
        CyLog.evt("room_gone", "recreating" to recreating, "space" to door.spaceState())
        reduceRoom(RoomInput.Gone(recreating))
    }

    private fun reduceRoom(input: RoomInput) {
        roomInputs.addLast(input)
        if (reducingRoom) return
        reducingRoom = true
        try {
            while (roomInputs.isNotEmpty()) {
                val step = RoomStageMachine.reduce(roomStage, roomInputs.removeFirst(), clock())
                roomStage = step.state
                step.effects.forEach(::runRoomEffect)
            }
        } finally {
            reducingRoom = false
        }
        routeProps()
    }

    private fun runRoomEffect(effect: RoomEffect) {
        when (effect) {
            is RoomEffect.Open -> door.open(roomFail) { reduceRoom(RoomInput.Opened(effect.attempt, it)) }
            RoomEffect.Close ->
                door.close {
                    room = null
                    reduceRoom(RoomInput.Closed)
                }
            is RoomEffect.ExpireHold -> {
                holdJob?.cancel()
                holdJob =
                    scope.launch {
                        delay(RoomConfig.HOLD_MS)
                        reduceRoom(RoomInput.HoldExpired(effect.attempt))
                    }
            }
            is RoomEffect.Log -> CyLog.evt(effect.evt)
        }
    }

    /** The story's props go where the room's state says; the mini-game hears whether the room is there to play in. */
    private fun routeProps() {
        session?.route(roomStage.space, room, roomSettings)
        minigame?.refresh()
        gate?.refresh()
        breach?.refresh()
        stopword?.refresh()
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

    /**
     * Window lifecycle (SP-07, FR-12): background and foreground feed the SYSTEM pause reason, unless a mini-game hid or
     * brought back the window (2026-11-23): then they're the game's.
     */
    fun onLifecycle(foreground: Boolean) {
        CyLog.evt("lifecycle", "container" to "theater", "state" to if (foreground) "foreground" else "background")
        if (gate?.onWindow(foreground) == true) return
        if (breach?.onWindow(foreground) == true) return
        if (stopword?.onWindow(foreground) == true) return
        if (minigame?.onWindow(foreground) == true) return
        val run = director ?: return
        if (run.finished) return
        if (foreground) run.resume(PauseReason.SYSTEM) else run.pause(PauseReason.SYSTEM)
    }

    /** A gesture on one of the ballista's parts in the room. */
    fun onBallistaGesture(
        part: BallistaPart,
        gesture: BallistaGesture,
    ) {
        minigame?.onGesture(part, gesture)
    }

    /** A gesture on one of the gate's parts or keys in the room. */
    fun onGateGesture(
        hit: GateHit,
        gesture: BallistaGesture,
    ) {
        gate?.onGesture(hit, gesture)
    }

    /** A gesture on one of the breach's parts in the room (2026-11-27). */
    fun onBreachGesture(
        target: BreachTarget,
        gesture: BallistaGesture,
    ) {
        breach?.onGesture(target, gesture)
    }

    /** A gesture on one of The Last Word's parts in the room (2026-11-29). */
    fun onStopWordGesture(
        hit: StopWordHit,
        gesture: BallistaGesture,
    ) {
        stopword?.onGesture(hit, gesture)
    }

    /** A word pinched on Nine's screen, or a button on the scanner. */
    fun onStopWordInput(input: StopWordInput) {
        stopword?.input(input)
    }

    /** The room Stage's ON_START and ON_STOP (2026-11-23): while a mini-game hides the window, they pause and resume the run. */
    fun onRoomLifecycle(foreground: Boolean) {
        gate?.onRoom(foreground)
        breach?.onRoom(foreground)
        stopword?.onRoom(foreground)
        minigame?.onRoom(foreground)
    }

    fun onEvent(event: TheaterEvent) {
        if (lobbyBusy() && event.movesTheBook()) return
        when (event) {
            TheaterEvent.Play -> navigate { push(LobbyRoute.GENRE) }
            TheaterEvent.RestoreRun -> restoreRun()
            TheaterEvent.OpenSettings -> navigate { push(LobbyRoute.SETTINGS) }
            TheaterEvent.Back -> {
                disarmReset()
                navigate { pop() }
            }
            TheaterEvent.PrimaryAction -> primaryAction()
            is TheaterEvent.SelectCompanion -> selectCompanion(event.companionId)
            is TheaterEvent.SelectGenre -> selectGenre(event.genreId)
            is TheaterEvent.SelectStory -> selectStory(event.storyId)
            TheaterEvent.BeginStory -> beginStory()
            TheaterEvent.ContinueRun -> director?.continueRun()
            is TheaterEvent.ChooseOption -> director?.choose(event.optionId)
            // "Man the ballista" in its scene, "Bar the gate" while the run waits on the story's gate (2026-11-25), and
            // "Hold the gate" while it waits on its breach (2026-11-27).
            TheaterEvent.StartMinigame ->
                when (director?.phase) {
                    RunPhase.Gate -> gate?.start()
                    is RunPhase.Breach -> breach?.start()
                    is RunPhase.Console, is RunPhase.ConsoleCut -> stopword?.start()
                    else -> minigame?.start()
                }
            TheaterEvent.UseAbility -> director?.useAbility()
            TheaterEvent.PauseRun -> director?.pause(PauseReason.USER)
            TheaterEvent.ResumeRun -> {
                disarmPauseMenu()
                director?.resume(PauseReason.USER)
            }
            TheaterEvent.RestartStory -> if (twoTap(restartArm) { copy(restartArmed = it) }) restart()
            TheaterEvent.ExitStory -> if (twoTap(exitArm) { copy(exitArmed = it) }) abandon(RunAction.Exit.USER)
            is TheaterEvent.Result -> result(event.action)
            is TheaterEvent.SetSoundEffects -> changeSetting("sfx", event.on) { it.copy(soundEffects = event.on) }
            is TheaterEvent.SetTextScale ->
                Settings.textScaleOrNull(event.scale)?.let { scale -> changeSetting("text_scale", scale) { it.copy(textScale = scale) } }
            is TheaterEvent.SetReduceMotion -> changeSetting("reduce_motion", event.on) { it.copy(reduceMotion = event.on) }
            is TheaterEvent.SetNarration -> changeSetting("narration", event.on) { it.copy(narration = event.on) }
            is TheaterEvent.SetMusic -> changeSetting("music", event.on) { it.copy(music = event.on) }
            is TheaterEvent.SetScreenSize -> changeSetting("screen_size", event.size.name) { it.copy(screenSize = event.size) }
            is TheaterEvent.SetLanguage ->
                if (_state.value.story == null) {
                    _state.update { it.copy(settings = it.settings.copy(language = event.tag)) }
                    settingChanged("language", event.tag)
                }
            TheaterEvent.ResetProgress -> resetProgress()
        }
    }

    /** While the book moves or lies down for a story, the lobby's buttons and the pages' cards wait (2026-11-16). */
    private fun lobbyBusy(): Boolean = _state.value.story == null && (beginning || _state.value.bookMoving)

    private fun TheaterEvent.movesTheBook(): Boolean =
        when (this) {
            TheaterEvent.Play, TheaterEvent.RestoreRun, TheaterEvent.OpenSettings, TheaterEvent.Back, TheaterEvent.PrimaryAction, TheaterEvent.BeginStory -> true
            is TheaterEvent.SelectCompanion, is TheaterEvent.SelectGenre, is TheaterEvent.SelectStory -> true
            else -> false
        }

    private fun bundle(): ContentBundle? = (content.state.value as? ContentState.Ready)?.bundle

    /** What the setup screens are built from: the content, the clip library, progress and the saved run. */
    private data class CatalogInputs(
        val content: ContentState,
        /** The clip library and the bundled art are indexed. */
        val mediaReady: Boolean,
        val progress: Progress,
        val progressLoaded: Boolean,
        val snapshot: SnapshotState,
    )

    private fun refreshCatalog(inputs: CatalogInputs) {
        val (contentState, mediaReady, progress, progressLoaded, snapshot) = inputs
        val bundle = (contentState as? ContentState.Ready)?.bundle
        // Play waits for the saved progress and run too, so the lobby defaults and Resume are known (FR-02, FR-22).
        val status =
            when {
                contentState is ContentState.Failed -> ContentStatus.FAILED
                bundle != null && mediaReady && progressLoaded && snapshot != SnapshotState.Loading -> ContentStatus.READY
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
                            GenreUi(
                                genre = genre,
                                enabled = stories.isNotEmpty(),
                                won = stories.count { it.id in progress.completed },
                                total = stories.size,
                                art = if (mediaReady) art.genre(genre.id) else null,
                            )
                        },
                    stories =
                        bundle.stories.map { story ->
                            val thumbnail = if (mediaReady) cardThumbnail(story) else null
                            StoryCardUi(story, thumbnail, won = story.id in progress.completed)
                        },
                    storiesTotal = bundle.stories.size,
                    companionArt = if (mediaReady) bundle.companions.mapNotNull { c -> art.companion(c.id)?.let { c.id to it } }.toMap() else emptyMap(),
                )
            }
        // The lobby's props stand as soon as both the content and the window are there (whichever comes last).
        if (bundle != null) session?.setLobby(bundle.lobby.props, bundle.catalog)
        val storyIds = bundle?.stories?.map { it.id }?.toSet().orEmpty()
        val resume = if (status == ContentStatus.READY && bundle != null) resumeOffer(snapshot, bundle) else null
        _state.update {
            it.copy(contentStatus = status, catalog = catalog, storiesWon = progress.wonCount(storyIds), resume = resume)
        }
        if (bundle != null && mediaReady && !clipsReported) {
            clipsReported = true
            clips.report(bundle.stories.flatMap(ClipIds::story))
        }
        if (status == ContentStatus.READY && !defaultsApplied) {
            defaultsApplied = true
            applyLastPicks(progress, catalog)
        }
    }

    /**
     * A story card's picture: its intro clip's thumbnail, or, while the intro has only a PH_ still, its prelude's final
     * one (2026-11-25: Rukul's Wrath's old intro clip became its prelude's).
     */
    private fun cardThumbnail(story: Story): String? {
        val intro = clips.resolve(ClipIds.storyClip(story.id, ClipIds.INTRO))
        if (!intro.placeholder || story.prelude == null) return intro.thumbnail
        val prelude = clips.resolve(ClipIds.storyClip(story.id, ClipIds.PRELUDE))
        return if (prelude.thumbnail != null && !prelude.placeholder) prelude.thumbnail else intro.thumbnail
    }

    /**
     * FR-22: the Title offers the saved run when it can still be resumed with this content. One that can't is deleted
     * with its reason. While a run plays, the snapshot is that run's own and always passes.
     */
    private fun resumeOffer(snapshot: SnapshotState, bundle: ContentBundle): ResumeUi? {
        val saved = (snapshot as? SnapshotState.Saved)?.snapshot ?: return null
        val reason = SnapshotPolicy.check(saved, epochClock(), bundle)
        if (reason != null) {
            snapshots.clear(reason)
            return null
        }
        return ResumeUi(storyTitle = requireNotNull(bundle.story(saved.storyId)).title, sceneNumber = saved.scene + 1)
    }

    /** FR-02 from Phase 3: the lobby starts from the last picks, once the content and progress are loaded. */
    private fun applyLastPicks(progress: Progress, catalog: SetupCatalog) {
        if (_state.value.selection != LobbySelection()) return
        val selection =
            progress.last.toSelection(
                companionIds = catalog.companions.map { it.id }.toSet(),
                playableGenreIds = catalog.genres.filter { it.enabled }.map { it.genre.id }.toSet(),
            )
        _state.update { it.copy(selection = selection) }
        CyLog.evt("lobby_defaults", "companion" to selection.companionId, "genre" to selection.genreId)
    }

    /** Genre, then Story, then Companion, whose main action begins the story (FR-01; the story's difficulty, 2026-10-20). */
    private fun primaryAction() {
        val s = _state.value
        when (s.nav.current) {
            LobbyRoute.TITLE -> onEvent(TheaterEvent.Play)
            LobbyRoute.GENRE -> if (s.selection.genreId != null) navigate { advance() }
            LobbyRoute.STORY -> if (s.selection.storyId != null) navigate { advance() }
            LobbyRoute.COMPANION -> beginStory()
            LobbyRoute.SETTINGS -> onEvent(TheaterEvent.Back)
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
        }
    }

    private fun selectCompanion(companionId: String): Boolean {
        if (_state.value.catalog.companion(companionId) == null) return false
        select { it.withCompanion(companionId) }
        CyLog.evt("companion_selected", "id" to companionId)
        return true
    }

    private fun selectGenre(genreId: String): Boolean {
        if (_state.value.catalog.genres.none { it.genre.id == genreId && it.enabled }) return false
        select { it.withGenre(genreId) }
        CyLog.evt("genre_selected", "id" to genreId)
        return true
    }

    private fun selectStory(storyId: String): Boolean {
        val story = bundle()?.story(storyId) ?: return false
        select { it.withStory(story.id, story.genre) }
        CyLog.evt("story_selected", "id" to story.id, "difficulty" to story.difficulty)
        return true
    }

    /** Every pick is saved as the next session's default (FR-02, DATA-03 `last`). */
    private fun select(change: (LobbySelection) -> LobbySelection) {
        _state.update { it.copy(selection = change(it.selection)) }
        progress.recordPicks(_state.value.selection)
    }

    private fun beginStory() {
        val s = _state.value
        if (beginning || s.story != null || s.contentStatus != ContentStatus.READY || !s.selection.beginEnabled()) return
        val bundle = bundle() ?: return
        val story = bundle.story(s.selection.storyId) ?: return
        val companion = bundle.companion(s.selection.companionId) ?: return
        // The story's own difficulty (2026-10-20); a loaded story has passed FR-21, so it's a known one. A debug
        // override (DBG `run_difficulty`) takes its place.
        val difficulty = difficultyOverride ?: story.level ?: return
        afterBookLaysDown {
            CyLog.evt("theater_open_requested", "story" to story.id, "companion" to companion.id, "difficulty" to difficulty.name)
            openRequestedAtMs = clock()
            navigate { runStarted() }
            // The run's rules (RunScript) follow its story's difficulty, so an override plays a copy set to it.
            startRun(difficultyOverride?.let { story.copy(difficulty = it.name) } ?: story, companion, difficulty, previousRunId = null)
        }
    }

    /**
     * Begin story and Resume (2026-11-16): the book turns to its blank spread and lies down first; the run starts once
     * it lies, and the screen fades in as the book slides away. Without a window, or if the book doesn't lie down in
     * time, the run starts anyway.
     */
    private fun afterBookLaysDown(start: () -> Unit) {
        beginning = true
        scope.launch {
            val started = clock()
            val window = session
            val laid = window?.layDownBook() ?: false
            CyLog.evt("book_lay_down", "ms" to clock() - started, "laid" to laid, "window" to (window != null))
            beginning = false
            if (_state.value.story == null) start()
        }
    }

    /**
     * FR-22: the Title's Resume. The saved run is checked against the content again and deleted (the restored run
     * saves itself again at once), then it starts in the open window at the start of its scene.
     */
    private fun restoreRun() {
        val s = _state.value
        if (s.story != null || s.contentStatus != ContentStatus.READY) return
        val bundle = bundle() ?: return
        val snapshot = (snapshots.state.value as? SnapshotState.Saved)?.snapshot ?: return
        SnapshotPolicy.check(snapshot, epochClock(), bundle)?.let { reason ->
            snapshots.clear(reason)
            return
        }
        val story = bundle.story(snapshot.storyId) ?: return
        val companion = bundle.companion(snapshot.companionId) ?: return
        if (beginning) return
        afterBookLaysDown {
            snapshots.clear(REASON_RESUMED)
            runNumber = maxOf(runNumber, snapshot.runNumber)
            // The run's picks become the selection, so Results can route back to Companion or Story (FR-11).
            select { LobbySelection(companion.id, story.genre, story.id) }
            CyLog.evt("theater_open_requested", "story" to story.id, "companion" to companion.id, "difficulty" to snapshot.difficulty.name, "restore" to true)
            openRequestedAtMs = clock()
            navigate { runStarted() }
            startRun(story, companion, snapshot.difficulty, previousRunId = null, restore = snapshot)
        }
    }

    /**
     * A run of [story] in the open window: a new one (Begin story, Restart story, Play again, Try again), which
     * replaces any saved run, or the saved one again ([restore]).
     */
    private fun startRun(
        story: Story,
        companion: Companion,
        difficulty: Difficulty,
        previousRunId: String?,
        restore: RunSnapshot? = null,
    ) {
        // A game under way brings the window back before its run goes.
        minigame?.dispose(if (previousRunId != null) STOP_RESTART else MinigameMachine.STOP_EXIT)
        minigame = null
        gate?.dispose(if (previousRunId != null) STOP_RESTART else MinigameMachine.STOP_EXIT)
        gate = null
        _gateHud.value = null
        breach?.dispose(if (previousRunId != null) STOP_RESTART else MinigameMachine.STOP_EXIT)
        breach = null
        _breachHud.value = null
        stopword?.dispose(if (previousRunId != null) STOP_RESTART else MinigameMachine.STOP_EXIT)
        stopword = null
        directorJob?.cancel()
        director?.dispose()
        val setup =
            restore?.setup ?: RunSetup(UUID.randomUUID().toString(), story.id, companion.id, difficulty, forcedSeed ?: container.newSeed(), ++runNumber)
        if (restore == null) {
            forcedSeed = null
            snapshots.clear(REASON_NEW_RUN)
        }
        val run =
            StoryDirector(
                setup,
                story,
                companion,
                scope,
                clock,
                epochClock,
                progress,
                snapshots,
                clips,
                container.narrationPlayer,
                settings.settings.value.narration,
                container.musicPlayer,
                settings.settings.value.music,
                container.debugHooks.enabled,
            )
        director = run
        minigame = minigameFor(run)
        if (minigame != null) room?.preloadBallista()
        gate = gateFor(run)
        if (gate != null) room?.preloadGate()
        breach = breachFor(run)
        if (breach != null) room?.preloadBreach()
        stopword = stopWordFor(run)
        if (stopword != null) room?.preloadStopWord()
        // The run's every step reaches its mini-games: the ballista's scene, the gate (DBG, phase 1) and the breach.
        run.onStep = {
            minigame?.refresh()
            gate?.refresh()
            breach?.refresh()
            stopword?.refresh()
        }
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
                companionArt = art.companion(companion.id),
                abilityName = companion.ability.name,
                abilityKind = requireNotNull(companion.ability.abilityKind),
                difficulty = difficulty,
            )
        _state.update { it.copy(story = StoryUi(header, run.ui.value)) }
        directorJob =
            scope.launch {
                run.ui.collect { ui -> _state.update { s -> s.story?.let { s.copy(story = it.copy(run = ui)) } ?: s } }
            }
        // A story begun or resumed opens the room; Restart, Play again and Try again keep the one that's open.
        if (previousRunId == null) reduceRoom(RoomInput.Want(roomEnabled, if (restore != null) REASON_RESUMED else REASON_BEGIN))
        session?.let { window ->
            window.enterStory(story.copy(props = swapped(story.props)), requireNotNull(bundle()).catalog, setup.runId)
            run.attach(window)
        }
        if (restore != null) run.restore(restore.sceneStart) else run.start()
        pendingAutoplay?.let(::autoplay)
        pendingAutoplay = null
    }

    /** The run's mini-game, when its story has a scene that plays one; it follows the run's every step. */
    private fun minigameFor(run: StoryDirector): MinigameDirector? {
        val scene = run.story.scenes.indexOfFirst { it.minigame != null }.takeIf { it >= 0 } ?: return null
        val game = requireNotNull(run.story.scenes[scene].minigame)
        val director =
            MinigameDirector(
                run = run,
                scene = scene,
                game = game,
                scope = scope,
                clock = clock,
                door = door,
                assets = container.app.assets,
                blocked = ::minigameBlock,
                minimizeMode = { minimizeMode },
                windowPose = { room?.lastPose },
                holdLayout = { on -> room?.holdLayout(on) },
                room = { room },
                hud = _minigameHud,
                showSpheres = { minigameSpheres },
            )
        return director
    }

    /** What keeps the game from being offered now: DBG, Reduce Motion (D-23: the cards), or no room to play it in. */
    private fun minigameBlock(): String? =
        when {
            !minigameEnabled -> MinigameMachine.BLOCK_DISABLED
            _state.value.settings.reduceMotion -> MinigameMachine.BLOCK_REDUCE_MOTION
            roomStage.space != StoryPropsSpace.ROOM || room == null -> MinigameMachine.BLOCK_NO_ROOM
            room?.ballista?.ready != true -> MinigameMachine.BLOCK_LOADING
            else -> null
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

    /**
     * Exit story or a closed window: `run_abandoned` (FR-12, SP-07), then the lobby's cover: the book comes back up,
     * stands and closes (the storybook, 2026-11-16; setup used to reopen at Story).
     */
    private fun abandon(reason: String) {
        val run = director ?: return
        if (!run.finished) run.exit(reason)
        leaveStory(LobbyRoute.TITLE, reason)
    }

    private fun leaveStory(target: LobbyRoute, reason: String) {
        // The window comes back before the room closes: PICO restores a window only while a Stage is open.
        minigame?.dispose(MinigameMachine.STOP_EXIT)
        minigame = null
        _minigameHud.value = null
        gate?.dispose(MinigameMachine.STOP_EXIT)
        gate = null
        _gateHud.value = null
        breach?.dispose(MinigameMachine.STOP_EXIT)
        breach = null
        _breachHud.value = null
        stopword?.dispose(MinigameMachine.STOP_EXIT)
        stopword = null
        directorJob?.cancel()
        director?.dispose()
        director = null
        session?.leaveStory()
        // Leaving the story closes the room, and everything standing in it goes with it.
        reduceRoom(RoomInput.Want(false, reason))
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
            clearProgress()
        } else {
            _state.update { it.copy(resetArmed = true) }
            scope.launch {
                delay(UiConfig.CONFIRM_ARM_MS)
                if (!resetArm.isArmed(clock())) _state.update { it.copy(resetArmed = false) }
            }
        }
    }

    /** FR-23 Reset progress: the won stories, the stats, the last picks (and the lobby's picks) and the saved run. */
    private fun clearProgress() {
        progress.reset()
        snapshots.clear(REASON_RESET)
        _state.update { it.copy(selection = LobbySelection()) }
        settingChanged("reset_progress", 1)
    }

    private fun disarmReset() {
        resetArm.reset()
        _state.update { it.copy(resetArmed = false) }
    }

    /** A saved setting (FR-23, DATA-05); the screen follows once SettingsRepository has it. */
    private fun changeSetting(key: String, value: Any, change: (Settings) -> Settings) {
        settings.update(change)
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

    // Debug commands (§5.7, Phase 1–4 rows, and text_scale and reduce_motion from Phase 5) behave like the UI intents.
    private fun onDebugCommand(command: DebugCommand) {
        val arg = command.arg?.trim().orEmpty()
        when (command.cmd.trim().lowercase()) {
            "route" -> LobbyRoute.parse(arg)?.let(::goTo)
            // Setup is Genre → Story → Companion since 2026-10-20: each pick goes on to the next step, and the
            // companion, the last one, stays on its screen for `begin`.
            // A hidden genre or story (2026-11-27) isn't in the bundle, so it's refused like an unknown one.
            "genre" -> if (selectGenre(arg.uppercase())) goTo(LobbyRoute.STORY) else CyLog.evt("debug_rejected", "cmd" to "genre", "arg" to arg)
            "story" -> if (selectStory(arg)) goTo(LobbyRoute.COMPANION) else CyLog.evt("debug_rejected", "cmd" to "story", "arg" to arg)
            "companion" -> if (selectCompanion(arg)) goTo(LobbyRoute.COMPANION)
            "begin" -> beginStory()
            "restore" -> restoreRun()
            "seed" -> arg.toLongOrNull()?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.let { forcedSeed = it }
            "continue" -> director?.continueRun()
            "choose" -> director?.let { run -> (arg.toIntOrNull()?.let(run::optionAt) ?: arg).let(run::choose) }
            "ability" -> director?.useAbility()
            "autoplay" -> autoplay(arg)
            "swing_during" -> swingDuring(arg)
            "creature" -> creature(arg)
            "display" -> display(arg)
            "display_fallback" -> displayFallback(arg)
            "creature_fire_baked" -> creatureFireBaked(arg)
            "book_jump" -> bookJump(arg)
            "book_curl" -> onOff(arg)?.let { on -> session?.setBookCurl(on) }
            "prop_swap" -> propSwap(arg)
            "room_props" -> onOff(arg)?.let(::roomProps)
            "room_scale" -> arg.toFloatOrNull()?.let(::roomScale)
            "room_replace" -> replaceRoomProps("replace")
            "room_fail" -> roomFail(arg)
            "room_mesh" -> roomMeshMode(arg)
            "room_mesh_labels" -> roomMeshLabels(arg)
            "room_mesh_probe" -> roomMeshProbe(arg)
            "room_hands" -> roomHands(arg)
            "minigame" -> minigameCommand(arg)
            "minigame_enabled" -> onOff(arg)?.let(::setMinigameEnabled)
            "minigame_minimize" -> minimize(arg)
            "minigame_input" -> minigameInput(arg)
            "minigame_rukul" -> minigameRukul(arg)
            "minigame_spheres" -> onOff(arg)?.let(::setMinigameSpheres)
            "gate" -> gateCommand(arg)
            "gate_input" -> gateInput(arg)
            "gate_tune" -> gateTune(arg)
            "breach" -> breachCommand(arg)
            "breach_input" -> breachInput(arg)
            "breach_tune" -> breachTune(arg)
            "stopword" -> stopWordCommand(arg)
            "stopword_input" -> stopWordInput(arg)
            "stopword_tune" -> stopWordTune(arg)
            "ui_theme" -> uiTheme(arg)
            "hover_card" -> hoverCard(arg)
            "run_difficulty" -> runDifficulty(arg)
            "pause" -> director?.pause(PauseReason.USER)
            "resume" -> director?.resume(PauseReason.USER)
            "background" -> director?.pause(PauseReason.SYSTEM)
            "foreground" -> director?.resume(PauseReason.SYSTEM)
            "restart" -> restart()
            "end_story", "exit_story" -> abandon(RunAction.Exit.USER)
            "results" -> resultAction(arg)?.let(::result)
            "hide_clip" -> hideClip(arg)
            "complete_story" -> completeStory(arg)
            "reset_progress" -> clearProgress()
            "text_scale" -> arg.toFloatOrNull()?.let { onEvent(TheaterEvent.SetTextScale(it)) }
            "reduce_motion" -> onOff(arg)?.let { onEvent(TheaterEvent.SetReduceMotion(it)) }
            "sfx" -> onOff(arg)?.let { onEvent(TheaterEvent.SetSoundEffects(it)) }
            "narration" -> onOff(arg)?.let { onEvent(TheaterEvent.SetNarration(it)) }
            "music" -> onOff(arg)?.let { onEvent(TheaterEvent.SetMusic(it)) }
            "screen_size" -> ScreenSize.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }?.let { onEvent(TheaterEvent.SetScreenSize(it)) }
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
    /** DBG `book_jump cover|genre|story|companion|settings` (2026-11-16): that route, with the book there at once. */
    private fun bookJump(arg: String) {
        val view = BookView.parse(arg)?.takeIf { it != BookView.BLANK && it != BookView.AWAY } ?: return
        if (_state.value.story != null) return
        val route =
            when (view) {
                BookView.GENRE -> LobbyRoute.GENRE
                BookView.STORY -> LobbyRoute.STORY
                BookView.COMPANION -> LobbyRoute.COMPANION
                BookView.SETTINGS -> LobbyRoute.SETTINGS
                else -> LobbyRoute.TITLE
            }
        CyLog.evt("book_jump", "view" to view.name)
        if (route == _state.value.nav.current) {
            session?.showBook(view, jump = true)
        } else {
            jumpBook = true
            goTo(route)
        }
    }

    private fun goTo(route: LobbyRoute) {
        if (_state.value.story != null) return
        when (route) {
            LobbyRoute.TITLE -> navigate { resetTo(LobbyRoute.TITLE) }
            LobbyRoute.SETTINGS -> navigate { resetTo(LobbyRoute.TITLE).push(LobbyRoute.SETTINGS) }
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
            else -> navigate { runEnded(route) }
        }
    }

    /** DBG `autoplay safe|losing|off` (Phase 4): the current run plays itself; the next run starts without it. */
    private fun autoplay(arg: String) {
        val run = director
        if (run == null) {
            if (beginning) pendingAutoplay = arg
            return
        }
        if (arg.equals(AUTOPLAY_OFF, ignoreCase = true)) run.autoplay(null) else AutoplayMode.parse(arg)?.let(run::autoplay)
    }

    /**
     * DBG `swing_during intro,s1,…|none|story` (2026-10-22): the moments when the current run's swinging props move,
     * in place of the story's (`story` goes back to them). The story file doesn't change.
     */
    private fun swingDuring(arg: String) {
        val run = director ?: return
        when (arg.lowercase()) {
            SWING_STORY -> run.swingDuring(null)
            SWING_NONE -> run.swingDuring(emptyList())
            else -> run.swingDuring(arg.split(',').map { it.trim() }.filter { it.isNotEmpty() })
        }
    }

    /**
     * DBG `creature roam|breath|hover|fall|down|none|story` (2026-10-29): the current run's creature shows that act
     * instead of the run's (`story` goes back to it). Only a story with a creature, in the room, shows one.
     */
    private fun creature(arg: String) {
        val run = director ?: return
        if (arg.equals(CREATURE_STORY, ignoreCase = true)) {
            run.creature(null)
        } else {
            CreatureAct.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }?.let(run::creature)
                ?: CyLog.evt("creature_rejected", "arg" to arg)
        }
    }

    /**
     * DBG `display on|off|story` (2026-11-09): the props' displays on or off instead of the current run's moment
     * (`story` goes back to it), so the shutdown can be seen without playing to the epilogue.
     */
    private fun display(arg: String) {
        val run = director ?: return
        if (arg.equals(DISPLAY_STORY, ignoreCase = true)) {
            run.display(null)
        } else {
            onOff(arg)?.let(run::display) ?: CyLog.evt("display_rejected", "arg" to arg)
        }
    }

    /**
     * DBG `display_fallback on|off` (2026-11-09): copies placed from now on keep their model's own screens, as when the
     * bundle is missing (`room_replace` stands the room's props again).
     */
    private fun displayFallback(arg: String) {
        val on = onOff(arg)
        if (on == null) {
            CyLog.evt("display_rejected", "arg" to arg)
            return
        }
        session?.setDisplayFallback(on)
        CyLog.evt("display_fallback", "on" to on)
    }

    /**
     * DBG `creature_fire_baked on|off` (2026-11-24): the creature's baked fire drawn again beside the Editor's fire layer
     * (on), or hidden as it is whenever the layer is loaded (off), for comparing the two. Nothing is saved.
     */
    private fun creatureFireBaked(arg: String) {
        val on = onOff(arg)
        if (on == null) {
            CyLog.evt("creature_fire_baked_rejected", "arg" to arg)
            return
        }
        session?.setCreatureBakedFire(on)
        CyLog.evt("creature_fire_baked", "on" to on)
    }

    /**
     * DBG `prop_swap <from>:<to>|none` (2026-10-26): the prop sets placed from now on (a story begun, the lobby on the
     * next window) stand catalog asset <to> wherever theirs has <from>, for trying a prop without editing a story. Both
     * must be catalog assets; `none` ends it.
     */
    private fun propSwap(arg: String) {
        val catalog = bundle()?.catalog ?: return
        propSwap =
            if (arg.equals(SWAP_NONE, ignoreCase = true)) {
                null
            } else {
                val parts = arg.split(':').map { it.trim() }
                if (parts.size != 2 || parts.any { catalog.asset(it) == null }) {
                    CyLog.evt("prop_swap_rejected", "arg" to arg)
                    return
                }
                parts[0] to parts[1]
            }
        CyLog.evt("prop_swap", "from" to propSwap?.first, "to" to propSwap?.second)
    }

    private fun swapped(props: List<PropRef>): List<PropRef> {
        val (from, to) = propSwap ?: return props
        return props.map { if (it.asset == from) it.copy(asset = to) else it }
    }

    /** DBG `room_props on|off` (branch room-stage-props): whether stories begun from now on open the room. */
    private fun roomProps(on: Boolean) {
        roomEnabled = on
        CyLog.evt("room_props", "enabled" to on)
    }

    /** DBG `room_scale <f>`: the room props' size, times their size around the window; the room's props stand again. */
    private fun roomScale(scale: Float) {
        roomSettings = roomSettings.copy(scale = scale.coerceIn(RoomConfig.SCALE_MIN, RoomConfig.SCALE_MAX))
        replaceRoomProps("scale")
    }

    /** The room's props stand again with the current settings, from where the window stands now (DBG `room_replace`). */
    private fun replaceRoomProps(reason: String) {
        val replaced = session?.replaceRoomProps(roomSettings) == true
        CyLog.evt("room_replace", "reason" to reason, "replaced" to replaced, "scale" to roomSettings.scale)
    }

    /** DBG `room_fail not_allowed|error|none`: the room's next openings get that answer instead of opening (`none` ends it). */
    private fun roomFail(arg: String) {
        roomFail =
            when (arg.lowercase()) {
                FAIL_NOT_ALLOWED -> RoomOpenResult.NotAllowed
                FAIL_ERROR -> RoomOpenResult.Error(RoomConfig.ERROR_EXCEPTION, "debug")
                FAIL_NONE -> null
                else -> return
            }
        CyLog.evt("room_fail", "answer" to arg.lowercase())
    }

    /** DBG `room_mesh occlude|wire|off` (2026-11-18): what the room's world mesh does, now and in the rooms to come. */
    private fun roomMeshMode(arg: String) {
        val mode = RoomMeshMode.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }
        if (mode == null) {
            CyLog.evt("room_mesh_rejected", "arg" to arg)
            return
        }
        setRoomMesh(roomMesh.copy(mode = mode))
    }

    /** DBG `room_mesh_labels furniture|nofloor|all`: which real surfaces hide the room's content (the human's pick is furniture). */
    private fun roomMeshLabels(arg: String) {
        val labels = RoomMeshLabels.entries.firstOrNull { it.name.replace("_", "").equals(arg.replace("_", ""), ignoreCase = true) }
        if (labels == null) {
            CyLog.evt("room_mesh_rejected", "arg" to arg)
            return
        }
        setRoomMesh(roomMesh.copy(labels = labels))
    }

    /** DBG `room_mesh_probe x,y,z|off`: a bright test cube at that point in the room's Stage meters, to see what hides it. */
    private fun roomMeshProbe(arg: String) {
        val at = arg.split(',').mapNotNull { it.trim().toFloatOrNull() }.takeIf { it.size == 3 }
        if (at == null && !arg.equals(PROBE_OFF, ignoreCase = true)) {
            CyLog.evt("room_mesh_rejected", "arg" to arg)
            return
        }
        room?.setMeshProbe(at?.let { Vector3(it[0], it[1], it[2]) })
    }

    private fun setRoomMesh(next: RoomMeshSettings) {
        roomMesh = next
        room?.setMesh(next)
    }

    /** DBG `minigame start|win|lose|stop` (2026-11-23): win and lose end the game the way playing it would. */
    private fun minigameCommand(arg: String) {
        val game = minigame
        if (game == null) {
            CyLog.evt("minigame_rejected", "action" to arg, "reason" to "no_game")
            return
        }
        when (arg.lowercase()) {
            "start" -> game.start()
            "win" -> game.end(MinigameResult.WIN)
            "lose" -> game.end(MinigameResult.LOSE)
            "stop" -> game.stop(MinigameMachine.STOP_USER)
            else -> CyLog.evt("minigame_rejected", "action" to arg, "reason" to "bad_arg")
        }
    }

    /** DBG `minigame_enabled on|off`: whether scenes offer their mini-game (off: the cards). */
    private fun setMinigameEnabled(on: Boolean) {
        minigameEnabled = on
        CyLog.evt("minigame_enabled", "on" to on)
        minigame?.refresh()
    }

    /** DBG `minigame_spheres on|off`: draw Rukul's hit spheres where the game has them, to check them against his model (not saved). */
    private fun setMinigameSpheres(on: Boolean) {
        minigameSpheres = on
        CyLog.evt("minigame_spheres", "on" to on)
    }

    /** DBG `minigame_rukul left|middle|right|attack|hold|go`: what Rukul does next in the game being played. */
    private fun minigameRukul(arg: String) {
        val game = minigame ?: return CyLog.evt("minigame_rejected", "action" to "rukul", "reason" to "no_game")
        val input = MinigameInputs.rukul(arg) ?: return CyLog.evt("minigame_rejected", "action" to "rukul", "reason" to "bad_arg", "arg" to arg)
        game.input(input)
    }

    /** DBG `minigame_minimize on|off|fail`: games started from now on hide the window, leave it up, or get a refusal. */
    private fun minimize(arg: String) {
        val mode = MinimizeMode.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }
        if (mode == null) {
            CyLog.evt("minigame_rejected", "action" to "minimize", "reason" to "bad_arg", "arg" to arg)
            return
        }
        minimizeMode = mode
        CyLog.evt("minigame_minimize", "mode" to mode.name.lowercase())
    }

    /** DBG `minigame_input rack|wind:<turns>|hold:on|off|aim:<yaw>,<pitch>|aim:head|aim:chest|tiller:<dx>,<dy>|fire`. */
    private fun minigameInput(arg: String) {
        val game = minigame ?: return CyLog.evt("minigame_rejected", "action" to "input", "reason" to "no_game")
        when (arg.lowercase()) {
            "aim:head" -> game.aimAt(HitPart.HEAD)
            "aim:chest" -> game.aimAt(HitPart.CHEST)
            else -> MinigameInputs.parse(arg)?.let(game::input) ?: CyLog.evt("minigame_rejected", "action" to "input", "reason" to "bad_arg", "arg" to arg)
        }
    }

    /**
     * DBG `gate start|stop|win|lose` (Gatehouse Lockdown, 2026-11-25): start presses "Bar the gate" while the run waits on
     * the story's gate; win and lose end the game the way playing it would; stop ends it without a result (it's offered
     * again).
     */
    private fun gateCommand(arg: String) {
        when (arg.lowercase()) {
            "start" -> gate?.start() ?: CyLog.evt("gate_rejected", "action" to arg, "reason" to "no_game")
            "win" -> gate?.end(MinigameResult.WIN) ?: CyLog.evt("gate_rejected", "action" to arg, "reason" to "no_game")
            "lose" -> gate?.end(MinigameResult.LOSE) ?: CyLog.evt("gate_rejected", "action" to arg, "reason" to "no_game")
            "stop" -> gate?.stop(MinigameMachine.STOP_USER) ?: CyLog.evt("gate_rejected", "action" to arg, "reason" to "no_game")
            else -> CyLog.evt("gate_rejected", "action" to arg, "reason" to "bad_arg")
        }
    }

    /** DBG `gate_input wind:hold|wind:release|wind:<turns>|crank:hold|crank:release|crank:<turns>|top|pad_u|pad_l|floor_l|floor_r|key:<symbol>`. */
    private fun gateInput(arg: String) {
        val game = gate ?: return CyLog.evt("gate_rejected", "action" to "input", "reason" to "no_game")
        if (GateInputs.parse(arg)?.let(game::input) == null) CyLog.evt("gate_rejected", "action" to "input", "reason" to "bad_arg", "arg" to arg)
    }

    /**
     * DBG `gate_tune key=value[,key=value…]|reset|show` (phase 3, 2026-11-25): the gate's figures for its next game
     * (GateTuning's knobs; not saved). A game keeps what it was placed with, so `gate stop` then `gate start` plays the new
     * ones. It logs `gate_tune changed tuned all`, or `gate_tune_rejected arg reason key` (nothing changed).
     */
    private fun gateTune(arg: String) {
        when (val tune = GateTunings.parse(gateTuning, arg)) {
            is GateTune.Applied -> {
                gateTuning = tune.tuning
                CyLog.evt(
                    "gate_tune",
                    "changed" to tune.changed.joinToString("|").ifEmpty { GateTunings.NONE },
                    "tuned" to GateTunings.describe(gateTuning, onlyTuned = true),
                    "all" to GateTunings.describe(gateTuning),
                    "applies" to "next_game",
                )
            }
            is GateTune.Refused -> CyLog.evt("gate_tune_rejected", "arg" to arg, "reason" to tune.reason, "key" to tune.key)
        }
    }

    /**
     * DBG `breach start|stop|win|lose` (Hold the Gate, 2026-11-27), as `gate` does for the gate: start presses "Hold the
     * gate" while the run waits on the story's breach; win and lose end the game the way playing it would; stop ends it
     * without a result (it's offered again).
     */
    private fun breachCommand(arg: String) {
        when (arg.lowercase()) {
            "start" -> breach?.start() ?: CyLog.evt("breach_rejected", "action" to arg, "reason" to "no_game")
            "win" -> breach?.end(MinigameResult.WIN) ?: CyLog.evt("breach_rejected", "action" to arg, "reason" to "no_game")
            "lose" -> breach?.end(MinigameResult.LOSE) ?: CyLog.evt("breach_rejected", "action" to arg, "reason" to "no_game")
            "stop" -> breach?.stop(MinigameMachine.STOP_USER) ?: CyLog.evt("breach_rejected", "action" to arg, "reason" to "no_game")
            else -> CyLog.evt("breach_rejected", "action" to arg, "reason" to "bad_arg")
        }
    }

    /** DBG `breach_input <part>:press|release|hit|fix|ram|time:<s>|integrity:<v>` (BreachInputs). */
    private fun breachInput(arg: String) {
        val game = breach ?: return CyLog.evt("breach_rejected", "action" to "input", "reason" to "no_game")
        if (BreachInputs.parse(arg)?.let(game::input) == null) CyLog.evt("breach_rejected", "action" to "input", "reason" to "bad_arg", "arg" to arg)
    }

    /**
     * DBG `breach_tune key=value[,key=value…]|reset|show` (2026-11-27): the breach's figures for its next game
     * (BreachTuning's knobs; not saved). A game keeps what it was placed with, so `breach stop` then `breach start` plays
     * the new ones. It logs `breach_tune changed tuned all`, or `breach_tune_rejected arg reason key` (nothing changed).
     */
    private fun breachTune(arg: String) {
        when (val tune = BreachTunings.parse(breachTuning, arg)) {
            is BreachTune.Applied -> {
                breachTuning = tune.tuning
                CyLog.evt(
                    "breach_tune",
                    "changed" to tune.changed.joinToString("|").ifEmpty { BreachTunings.NONE },
                    "tuned" to BreachTunings.describe(breachTuning, onlyTuned = true),
                    "all" to BreachTunings.describe(breachTuning),
                    "applies" to "next_game",
                )
            }
            is BreachTune.Refused -> CyLog.evt("breach_tune_rejected", "arg" to arg, "reason" to tune.reason, "key" to tune.key)
        }
    }

    /**
     * DBG `stopword start|stop|win|lose` (The Last Word, 2026-11-29), as `breach` does for the breach: start presses the console's
     * button while the run waits on the words or the lever; win and lose end that part the way playing it would; stop ends it
     * without a result (it's offered again).
     */
    private fun stopWordCommand(arg: String) {
        when (arg.lowercase()) {
            "start" -> stopword?.start() ?: CyLog.evt("stopword_rejected", "action" to arg, "reason" to "no_game")
            "win" -> stopword?.end(MinigameResult.WIN) ?: CyLog.evt("stopword_rejected", "action" to arg, "reason" to "no_game")
            "lose" -> stopword?.end(MinigameResult.LOSE) ?: CyLog.evt("stopword_rejected", "action" to arg, "reason" to "no_game")
            "stop" -> stopword?.stop(MinigameMachine.STOP_USER) ?: CyLog.evt("stopword_rejected", "action" to arg, "reason" to "no_game")
            else -> CyLog.evt("stopword_rejected", "action" to arg, "reason" to "bad_arg")
        }
    }

    /** DBG `stopword_input word:<n>|speak|stop|scan|truth|glass|lever:hold|lever:release|lever:<degrees>` (StopWordInputs). */
    private fun stopWordInput(arg: String) {
        val game = stopword ?: return CyLog.evt("stopword_rejected", "action" to "input", "reason" to "no_game")
        if (arg.trim().equals("stop", ignoreCase = true)) return game.solve()
        if (StopWordInputs.parse(arg)?.let(game::input) == null) CyLog.evt("stopword_rejected", "action" to "input", "reason" to "bad_arg", "arg" to arg)
    }

    /**
     * DBG `stopword_tune key=value[,key=value…]|reset|show` (2026-11-29): the game's figures for its next game
     * (StopWordTuning's knobs; not saved). It logs `stopword_tune changed tuned all`, or `stopword_tune_rejected`.
     */
    private fun stopWordTune(arg: String) {
        when (val tune = StopWordTunings.parse(stopWordTuning, arg)) {
            is StopWordTune.Applied -> {
                stopWordTuning = tune.tuning
                CyLog.evt(
                    "stopword_tune",
                    "changed" to tune.changed.joinToString("|").ifEmpty { StopWordTunings.NONE },
                    "tuned" to StopWordTunings.describe(stopWordTuning, onlyTuned = true),
                    "all" to StopWordTunings.describe(stopWordTuning),
                )
            }
            is StopWordTune.Refused -> CyLog.evt("stopword_tune_rejected", "arg" to arg, "reason" to tune.reason, "key" to tune.key)
        }
    }

    /** The run's console game, when its story has one (2026-11-29): it follows the run's every step, as the breach's does. */
    private fun stopWordFor(run: StoryDirector): StopWordDirector? {
        if (run.story.console == null) return null
        return StopWordDirector(
            run = run,
            scope = scope,
            clock = clock,
            door = door,
            blocked = ::stopWordBlock,
            minimizeMode = { minimizeMode },
            windowPose = { room?.lastPose },
            holdLayout = { on -> room?.holdLayout(on) },
            room = { room },
            hud = _stopWordHud,
            screen = _stopWordScreen,
            tuning = { stopWordTuning },
        )
    }

    /** What keeps The Last Word from starting now: the gate's reasons, with its own models. */
    private fun stopWordBlock(): GateBlock? =
        when {
            _state.value.settings.reduceMotion -> GateBlock(MinigameMachine.BLOCK_REDUCE_MOTION, final = true)
            roomStage.space == StoryPropsSpace.HOLD -> GateBlock(BLOCK_ROOM_OPENING, final = false)
            roomStage.space != StoryPropsSpace.ROOM || room == null -> GateBlock(MinigameMachine.BLOCK_NO_ROOM, final = true)
            room?.stopword?.failed == true -> GateBlock(BLOCK_UNAVAILABLE, final = true)
            room?.stopword?.ready != true -> GateBlock(MinigameMachine.BLOCK_LOADING, final = false)
            else -> null
        }

    /** The run's breach, when its story has one (2026-11-27): it follows the run's every step, as the gate's does. */
    private fun breachFor(run: StoryDirector): BreachDirector? {
        if (run.story.breach == null) return null
        return BreachDirector(
            run = run,
            scope = scope,
            clock = clock,
            door = door,
            blocked = ::breachBlock,
            minimizeMode = { minimizeMode },
            windowPose = { room?.lastPose },
            holdLayout = { on -> room?.holdLayout(on) },
            room = { room },
            hud = _breachHud,
            tuning = { breachTuning },
        )
    }

    /** What keeps the breach's game from starting now: the gate's reasons, with the breach's own models. */
    private fun breachBlock(): GateBlock? =
        when {
            _state.value.settings.reduceMotion -> GateBlock(MinigameMachine.BLOCK_REDUCE_MOTION, final = true)
            roomStage.space == StoryPropsSpace.HOLD -> GateBlock(BLOCK_ROOM_OPENING, final = false)
            roomStage.space != StoryPropsSpace.ROOM || room == null -> GateBlock(MinigameMachine.BLOCK_NO_ROOM, final = true)
            room?.breach?.failed == true -> GateBlock(BLOCK_UNAVAILABLE, final = true)
            room?.breach?.ready != true -> GateBlock(MinigameMachine.BLOCK_LOADING, final = false)
            else -> null
        }

    /** The run's gate, when its story has one (2026-11-25); like the ballista's director, it follows the run's every step. */
    private fun gateFor(run: StoryDirector): GateDirector? {
        if (run.story.gate == null) return null
        return GateDirector(
            run = run,
            scope = scope,
            clock = clock,
            door = door,
            blocked = ::gateBlock,
            minimizeMode = { minimizeMode },
            windowPose = { room?.lastPose },
            holdLayout = { on -> room?.holdLayout(on) },
            room = { room },
            hud = _gateHud,
            tuning = { gateTuning },
        )
    }

    /**
     * What keeps the gate's game from starting now. For good, so the story goes on without it: Reduce Motion (D-23), no
     * room to play it in, or models that wouldn't load. For a moment, so it waits: the room still opening, or the models
     * still loading.
     */
    private fun gateBlock(): GateBlock? =
        when {
            _state.value.settings.reduceMotion -> GateBlock(MinigameMachine.BLOCK_REDUCE_MOTION, final = true)
            roomStage.space == StoryPropsSpace.HOLD -> GateBlock(BLOCK_ROOM_OPENING, final = false)
            roomStage.space != StoryPropsSpace.ROOM || room == null -> GateBlock(MinigameMachine.BLOCK_NO_ROOM, final = true)
            room?.gate?.failed == true -> GateBlock(BLOCK_UNAVAILABLE, final = true)
            room?.gate?.ready != true -> GateBlock(MinigameMachine.BLOCK_LOADING, final = false)
            else -> null
        }

    private fun roomHands(arg: String) {
        val hands = UpperLimbRenderMode.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) }
        if (hands == null) {
            CyLog.evt("room_mesh_rejected", "arg" to arg)
            return
        }
        door.hands = hands
        CyLog.evt("room_hands", "hands" to hands.name.lowercase())
    }

    /** DBG `ui_theme lobby|fantasy|scifi|action|auto` (2026-10-23): the story UI in that theme; `auto` follows the genre. */
    private fun uiTheme(arg: String) {
        val override = if (arg.equals(THEME_AUTO, ignoreCase = true)) null else UiTheme.entries.firstOrNull { it.name.equals(arg, ignoreCase = true) } ?: return
        _state.update { it.copy(themeOverride = override) }
        CyLog.evt("ui_theme_override", "theme" to (override?.name ?: THEME_AUTO))
    }

    /** DBG `hover_card 1|2|3|none` (2026-10-23): that card, in the shown order, looks hovered without a pointer. */
    private fun hoverCard(arg: String) {
        val card = arg.toIntOrNull()?.takeIf { it > 0 }
        if (card == null && !arg.equals(HOVER_NONE, ignoreCase = true)) return
        _state.update { it.copy(hoverCard = card) }
        CyLog.evt("hover_card", "card" to (card ?: HOVER_NONE))
    }

    /**
     * DBG `run_difficulty easy|normal|hard|story` (2026-10-23): runs begun from now on play at that difficulty (its
     * hints, charges and countdown) instead of the story's, until `story`. The story file doesn't change; a run saved
     * under it is dropped on Resume (`difficulty_changed`), and a finished one counts in progress at that difficulty.
     */
    private fun runDifficulty(arg: String) {
        difficultyOverride = if (arg.equals(DIFFICULTY_STORY, ignoreCase = true)) null else Difficulty.parse(arg) ?: return
        CyLog.evt("run_difficulty", "difficulty" to (difficultyOverride?.name ?: DIFFICULTY_STORY))
    }

    private fun onOff(arg: String): Boolean? =
        when (arg.lowercase()) {
            "on", "1", "true" -> true
            "off", "0", "false" -> false
            else -> null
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
        val story = bundle()?.story(storyId) ?: return
        progress.recordWin(story.id, story.level ?: return)
    }

    private fun dumpState() {
        val s = _state.value
        val run = director
        val last = progress.progress.value.last
        CyLog.evt(
            "state",
            "route" to s.nav.current.name,
            "run" to run?.setup?.runId,
            "phase" to run?.phase?.label,
            "scene" to run?.phase?.scene,
            "clip" to run?.currentClipId,
            "clip_state" to session?.clipState,
            "clip_pos_ms" to session?.clipPositionMs,
            "clip_gray" to session?.clipGray,
            "props" to session?.propsPlaced,
            "swing" to session?.swingSummary,
            "effects" to session?.effectSummary,
            "display" to session?.displaySummary,
            "prop_swap" to propSwap?.let { "${it.first}:${it.second}" },
            "swing_tweens" to session?.swingControllers,
            "charges" to run?.charges,
            // GUARD (2026-11-28): the scene it's called for, and the cards it caught.
            "guard" to (run?.guardedScene?.let { "s${it + 1}" } ?: "-"),
            "caught" to (run?.caught?.values?.joinToString(",")?.ifEmpty { null } ?: "-"),
            "selection" to listOf(s.selection.companionId, s.selection.genreId, s.selection.storyId).joinToString("/") { it ?: "-" },
            "last" to listOf(last.companionId, last.genreId).joinToString("/") { it ?: "-" },
            "saved_scene" to (snapshots.state.value as? SnapshotState.Saved)?.snapshot?.scene,
            "resume" to s.resume?.let { "${it.storyTitle} · ${it.sceneNumber}" },
            "sfx" to s.settings.soundEffects,
            "text_scale" to s.settings.textScale,
            "reduce_motion" to s.settings.reduceMotion,
            "narration_on" to s.settings.narration,
            "narration" to container.narrationPlayer.summary,
            "continue_gate" to run?.continueGate,
            "music_on" to s.settings.music,
            "music" to container.musicPlayer.summary,
            "screen_size" to s.settings.screenSize.name,
            "ui_theme" to s.uiTheme().name,
            "theme_override" to s.themeOverride?.name,
            "hover_card" to s.hoverCard,
            "run_difficulty" to difficultyOverride?.name,
            "space" to door.spaceState(),
            "room" to roomStage.phase.name.lowercase(),
            "props_space" to roomStage.space.name.lowercase(),
            "room_props" to room?.placedCount,
            "room_swing" to room?.swingCount,
            "room_effects" to room?.effectSummary,
            "room_display" to room?.displaySummary,
            "room_pose" to room?.poseSummary,
            "room_mesh" to (room?.meshSummary ?: "${roomMesh.mode.name.lowercase()},no_room"),
            "room_hands" to door.hands.name.lowercase(),
            "sounds" to container.objectSounds.summary,
            "creature" to session?.creatureSummary,
            "book" to session?.bookSummary,
            "room_enabled" to roomEnabled,
            "room_scale" to roomSettings.scale,
            "minigame" to (minigame?.summary ?: NO_MINIGAME),
            "minigame_enabled" to minigameEnabled,
            "minigame_spheres" to minigameSpheres,
            "minigame_minimize" to minimizeMode.name.lowercase(),
            "gate" to (gate?.summary ?: NO_MINIGAME),
            "gate_model" to room?.gate?.summary,
            "gate_tune" to GateTunings.describe(gateTuning, onlyTuned = true),
            "breach" to (breach?.summary ?: NO_MINIGAME),
            "breach_model" to room?.breach?.summary,
            "breach_tune" to BreachTunings.describe(breachTuning, onlyTuned = true),
            "stopword" to (stopword?.summary ?: NO_MINIGAME),
            "stopword_model" to room?.stopword?.summary,
            "stopword_tune" to StopWordTunings.describe(stopWordTuning, onlyTuned = true),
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

private const val REASON_END = "end"

/** Why a story wants the room: begun from the Companion step, or resumed from the Title (REASON_RESUMED). */
private const val REASON_BEGIN = "begin"

/** DBG `room_fail` answers. */
private const val FAIL_NOT_ALLOWED = "not_allowed"
private const val FAIL_ERROR = "error"
private const val FAIL_NONE = "none"

// The `snapshot_cleared` reasons the view model gives (FR-22, FR-23); the engine gives `won`, `lost` and `exit`.
private const val REASON_RESUMED = "resumed"
private const val REASON_NEW_RUN = "new_run"
private const val REASON_RESET = "reset"

/** DBG `autoplay off`. */
private const val AUTOPLAY_OFF = "off"

/** A game stopped by Restart, Play again or Try again; `dump_state` for a story without one. */
private const val STOP_RESTART = "restart"

// The gate's own block reasons (2026-11-25): the room still opening (it waits), its models failed to load (it's skipped).
private const val BLOCK_ROOM_OPENING = "room_opening"
private const val BLOCK_UNAVAILABLE = "unavailable"
private const val NO_MINIGAME = "none"

/** DBG `swing_during story` and `swing_during none`. */
private const val SWING_STORY = "story"
private const val SWING_NONE = "none"

/** DBG `creature story`. */
private const val CREATURE_STORY = "story"

/** DBG `display story`. */
private const val DISPLAY_STORY = "story"

/** DBG `room_mesh_probe off`. */
private const val PROBE_OFF = "off"

/** DBG `prop_swap none`. */
private const val SWAP_NONE = "none"

/** DBG `ui_theme auto`, `hover_card none` and `run_difficulty story`. */
private const val THEME_AUTO = "auto"
private const val HOVER_NONE = "none"
private const val DIFFICULTY_STORY = "story"
