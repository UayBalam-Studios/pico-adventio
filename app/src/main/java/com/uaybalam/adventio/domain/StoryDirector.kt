package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureMoments
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.music.MusicCommand
import com.uaybalam.adventio.core.music.MusicControl
import com.uaybalam.adventio.core.music.MusicState
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.narration.NarrationCommand
import com.uaybalam.adventio.core.narration.NarrationControl
import com.uaybalam.adventio.core.narration.NarrationGate
import com.uaybalam.adventio.core.narration.NarrationHold
import com.uaybalam.adventio.core.narration.NarrationState
import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.props.DisplayMoments
import com.uaybalam.adventio.core.props.SwingMoments
import com.uaybalam.adventio.core.run.Autoplay
import com.uaybalam.adventio.core.run.AutoplayMode
import com.uaybalam.adventio.core.run.AutoplayMove
import com.uaybalam.adventio.core.run.ChoiceBy
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunEffect
import com.uaybalam.adventio.core.run.RunEngine
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.RunScript
import com.uaybalam.adventio.core.run.SceneStart
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.core.run.RunState
import com.uaybalam.adventio.core.run.RunStep
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.run.RunUiProjection
import com.uaybalam.adventio.data.audio.MusicPlayer
import com.uaybalam.adventio.data.audio.NarrationPlayer
import com.uaybalam.adventio.data.video.ClipLibrary
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.ui.windows.theater.TheaterSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs one story (TECH-11): feeds actions to the pure RunEngine and executes its effects. Beats go through
 * the Director to the window's clip player, ticks become Main delays, the finish updates progress, and the
 * snapshot effects save or delete the run for Resume (FR-22). A run starts at its introduction ([start]) or
 * again at the start of a saved scene ([restore]). It outlives a window recreation: [attach] re-cues the
 * current clip in the new window. DBG `autoplay` ([autoplay]) makes the run play itself. After each step it tells
 * the window whether the story's swinging props move in the current moment (2026-10-22), and the narration player
 * which voice track the current text has (2026-10-27): Continue or a card pick stops it, the run's pause pauses it,
 * and [dispose] stops it. It also keeps the story's score going under the run (2026-10-28, MusicControl): the run's
 * pause pauses it, an exit or [dispose] fades it out, and the next run of the same story picks it up where it is.
 * Neither depends on the window, so a recreated window doesn't restart them. And it tells the window what the
 * story's creature does in the room (2026-10-29, CreatureMoments). A scene's mini-game (2026-11-23, MinigameDirector) tells
 * it where the game stands ([setMinigame]): the console shows it in place of the cards, the creature follows it, the
 * narration and the hidden screen's clip wait while it's played, and its result is the scene's pick (`by=minigame`).
 * Continue waits for the beat's voice the first time it plays in the session (2026-11-27, NarrationGate): the console keeps
 * it dimmed, [continueRun] refuses it (`continue_held`), and autoplay presses it once the voice is heard out.
 * Main thread only.
 */
class StoryDirector(
    val setup: RunSetup,
    val story: Story,
    val companion: Companion,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val epochClock: () -> Long,
    private val progress: ProgressRepository,
    private val snapshots: SnapshotRepository,
    private val clips: ClipLibrary,
    private val narration: NarrationPlayer,
    private var narrationOn: Boolean,
    private val music: MusicPlayer,
    private var musicOn: Boolean,
    private val logIgnored: Boolean,
) {
    private val script = RunScript.of(story, requireNotNull(companion.ability.abilityKind))
    private var state = RunState.initial(setup, script)

    /** The scene's mini-game as MinigameDirector last said; declared before [_ui], whose first projection reads it. */
    private var minigame = MinigameView()

    /**
     * The story's gate as GateDirector last said (2026-11-25), its own slot: it holds the window and shows the console's
     * row as the scene's game does, but never directs the creature, and its result is the run's gate action, not a pick.
     */
    private var gate = MinigameView()

    /**
     * The story's breach as BreachDirector last said (Hold the Gate, 2026-11-27), its own slot as the gate's: it holds the
     * window and shows the console's row while the run waits on it, never directs the creature, and its result is the
     * run's breach action.
     */
    private var breach = MinigameView()

    /** The story's console game as StopWordDirector last said (The Last Word, 2026-11-29), its own slot as the breach's. */
    private var console = MinigameView()

    /** The voice the run asked the player for; declared before [_ui], whose first projection reads it (NarrationGate). */
    private var narrated = NarrationState()
    private val _ui = MutableStateFlow(project())
    val ui: StateFlow<RunUi> = _ui.asStateFlow()

    private var session: TheaterSession? = null
    private var currentCue: ClipCue? = null
    private var tickJob: Job? = null
    private var refreshJob: Job? = null
    private var autoplayMode: AutoplayMode? = null
    private var autoplayJob: Job? = null
    private var swingDuring: List<String> = story.swingDuring
    private var swinging = false
    private var scored = MusicState()
    private var lastAction: RunAction? = null
    private var creatureAct = CreatureAct.NONE
    private var creatureOverride: CreatureAct? = null
    private var displayOn = true

    /** The console's lever is slammed (2026-11-29): the props' displays are off from then on, whatever the moment. */
    private var darkened = false
    private var displayOverride: Boolean? = null

    /** Called after every run step (the mini-game's director follows the run's moment and pause). */
    var onStep: (() -> Unit)? = null

    // Continue and the beat's voice (2026-11-27): whether Continue showed enabled and the voice held it at the last
    // projection (for `continue_ready`), whether autoplay waits on the voice to press it, and whether a step is applying.
    private var continueShown = false
    private var voiceHeld = false
    private var awaitingVoice = false
    private var stepping = false
    private var voiceJob: Job? = null

    init {
        // Every change in the voice re-projects the console, so Continue lights up the moment the voice is heard out.
        voiceJob = scope.launch { narration.voice.collect { onVoice() } }
    }

    val phase: RunPhase get() = state.phase
    val currentClipId: String? get() = currentCue?.clipId
    val charges: Int get() = state.charges

    /** `dump_state` (2026-11-28): the scene GUARD is called for, and the card it caught in each scene. */
    val guardedScene: Int? get() = state.guardedScene
    val caught: Map<Int, String> get() = state.caught
    val finished: Boolean get() = state.finished
    val paused: Boolean get() = state.paused

    fun attach(session: TheaterSession) {
        this.session = session
        currentCue?.let { session.cue(it, clips.resolve(it.clipId)) }
        // A new run (Restart, Play again) attaches to the session the last one left: if that one was paused (Restart
        // from the pause menu), the session's media and props stay paused unless the new run says otherwise.
        val pause = state.pauses.firstOrNull()
        if (pause != null) session.pause(pause.name) else session.resume(RESUME_REASON)
        session.swing(swinging)
        session.display(displayOn)
        session.creature(creatureAct)
        session.holdClip(holdsWindow())
    }

    fun detach(session: TheaterSession) {
        if (this.session === session) this.session = null
    }

    /** Plays the current clip again, after the probe borrowed the player. */
    fun recue() {
        currentCue?.let { cue -> session?.cue(cue, clips.resolve(cue.clipId)) }
    }

    fun start() = dispatch(RunAction.Start(clock()))

    /** FR-22 Resume: the saved run again, at PRESENT([start].scene) with that scene's charges and draws. */
    fun restore(start: SceneStart) {
        lastAction = null
        applyStep(RunEngine.restore(setup, script, start, clock()))
    }

    /** Continue, unless the beat's voice holds it (2026-11-27): DBG `continue` waits for it like the button. */
    fun continueRun() {
        if (RunEngine.minContinueMs(state.phase) != null && voiceHolds()) {
            CyLog.evt("continue_held", "run" to setup.runId, "phase" to state.phase.label, "track" to narrated.track)
            return
        }
        dispatch(RunAction.Continue(clock()))
    }

    /** `dump_state`'s Continue (2026-11-27): open, waiting on the voice, the beat's minimum time or a pause, or none here. */
    val continueGate: String
        get() =
            when {
                RunEngine.minContinueMs(state.phase) == null -> "none"
                _ui.value.continueEnabled -> "open"
                voiceHolds() -> "voice"
                state.paused -> "paused"
                else -> "time"
            }

    fun choose(
        optionId: String,
        by: ChoiceBy = ChoiceBy.USER,
    ) = dispatch(RunAction.Choose(optionId, clock(), by))

    /** DBG `choose 1|2|3`: the option at that position in the shown order of the current scene. */
    fun optionAt(position: Int): String? = state.phase.scene?.let { state.order.getOrNull(it)?.getOrNull(position - 1) }

    /**
     * The console's ability button, or DBG `ability`: only while the console has it enabled (2026-11-28), so no charge is
     * spent on cards a scene's game hides (`ability_refused`).
     */
    fun useAbility() {
        if (!project().abilityEnabled) {
            CyLog.evt("ability_refused", "run" to setup.runId, "phase" to state.phase.label)
            return
        }
        dispatch(RunAction.UseAbility(clock()))
    }

    /** The story's gate is over (GateDirector, 2026-11-25): won, lost, or skipped when it couldn't run. */
    fun gateEnded(outcome: GateOutcome) = dispatch(RunAction.GateEnded(outcome, clock()))

    /** The story's breach is over (BreachDirector, 2026-11-27): held, breached, or skipped when it couldn't run. */
    fun breachEnded(outcome: GateOutcome) = dispatch(RunAction.BreachEnded(outcome, clock()))

    /** A part of the story's console game is over (StopWordDirector, 2026-11-29): won, lost, or skipped when it couldn't run. */
    fun consoleEnded(outcome: GateOutcome) = dispatch(RunAction.ConsoleEnded(outcome, clock()))

    /** The console's lever slams (2026-11-29): the props' displays go dark at once, before the run hears of the win. */
    fun darken() {
        darkened = true
        updateDisplay()
    }

    fun pause(reason: PauseReason) = dispatch(RunAction.Pause(reason, clock()))

    fun resume(reason: PauseReason) = dispatch(RunAction.Resume(reason, clock()))

    fun exit(reason: String) = dispatch(RunAction.Exit(reason, clock()))

    /** DBG `autoplay` (Phase 4): this run plays itself through [mode]'s picks; null stops it. */
    fun autoplay(mode: AutoplayMode?) {
        autoplayMode = mode
        CyLog.evt("autoplay", "run" to setup.runId, "mode" to (mode?.name?.lowercase() ?: AUTOPLAY_OFF))
        planAutoplay()
    }

    /** DBG `swing_during`: this run's swinging props move in [moments] instead of the story's; null goes back to the story's. */
    fun swingDuring(moments: List<String>?) {
        swingDuring = moments ?: story.swingDuring
        CyLog.evt("swing_during", "run" to setup.runId, "moments" to swingDuring.joinToString(",").ifEmpty { NO_MOMENTS })
        updateSwing()
    }

    /** DBG `creature`: the story's creature shows [act] instead of the run's; null goes back to the run's. */
    fun creature(act: CreatureAct?) {
        creatureOverride = act
        CyLog.evt("creature_override", "run" to setup.runId, "act" to (act?.name?.lowercase() ?: CREATURE_STORY))
        updateCreature()
    }

    /** DBG `display`: the props' displays [on] or off instead of the run's moment; null goes back to the run's. */
    fun display(on: Boolean?) {
        displayOverride = on
        CyLog.evt("display_override", "run" to setup.runId, "on" to (on?.let { if (it) DISPLAY_ON else DISPLAY_OFF } ?: DISPLAY_STORY))
        updateDisplay()
    }

    /**
     * Where the scene's mini-game stands (MinigameDirector, 2026-11-23): the console's row, what it did with the creature,
     * whether it holds the window (the hidden screen's clip waits), and while it's played the narration waits.
     */
    fun setMinigame(next: MinigameView) {
        if (next == minigame) return
        val before = minigame
        val heldBefore = narrationHeld()
        minigame = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        updateCreature()
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    /**
     * Where the story's gate stands (GateDirector, 2026-11-25): the console's row while the run waits on it, and whether
     * it holds the window (the hidden screen's clip waits, and while it's played the narration does).
     */
    fun setGate(next: MinigameView) {
        if (next == gate) return
        val before = gate
        val heldBefore = narrationHeld()
        gate = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    /**
     * Where the story's breach stands (BreachDirector, 2026-11-27), as [setGate] does for the gate: the console's row while
     * the run waits on it, and whether it holds the window (and the narration while it's played).
     */
    fun setBreach(next: MinigameView) {
        if (next == breach) return
        val before = breach
        val heldBefore = narrationHeld()
        breach = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    /**
     * Where the story's console game stands (StopWordDirector, 2026-11-29), as [setBreach] does for the breach: the console's row
     * while the run waits on its words or its lever, and whether it holds the window (and the narration while it's played).
     */
    fun setConsole(next: MinigameView) {
        if (next == console) return
        val before = console
        val heldBefore = narrationHeld()
        console = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    /** Whether a game holds the window (the hidden screen's clip waits). */
    private fun holdsWindow(): Boolean = minigame.holdsWindow || gate.holdsWindow || breach.holdsWindow || console.holdsWindow

    /** The narration waits while a game is played, and after a game's result until the run hears it (NarrationHold). */
    private fun narrationHeld(): Boolean = NarrationHold.held(minigame, gate, state.phase, breach, console)

    /** The Narration setting: off stops the voice; on plays the current text's track from its beginning. */
    fun setNarration(on: Boolean) {
        if (on == narrationOn) return
        narrationOn = on
        updateNarration(if (on) NarrationControl.REASON_NEXT else NarrationControl.REASON_OFF)
        publish()
    }

    /** The Music setting: off fades the score out; on plays it again from its beginning. */
    fun setMusic(on: Boolean) {
        if (on == musicOn) return
        musicOn = on
        updateMusic(if (on) MusicControl.REASON_NEXT else MusicControl.REASON_OFF)
    }

    fun dispose() {
        tickJob?.cancel()
        refreshJob?.cancel()
        autoplayJob?.cancel()
        voiceJob?.cancel()
        narration.stop(setup.runId, NarrationControl.REASON_RUN_ENDED)
        music.stop(setup.runId, MusicControl.REASON_RUN_ENDED)
        onStep = null
    }

    private fun dispatch(action: RunAction) {
        lastAction = action
        applyStep(RunEngine.reduce(state, action))
    }

    private fun applyStep(step: RunStep) {
        // A step re-plans autoplay, so a Continue it was waiting on the voice for is dropped; while it applies, the voice's
        // changes (a new track starting) wait for its own publish.
        awaitingVoice = false
        stepping = true
        try {
            state = step.state
            step.effects.forEach(::execute)
            updateSwing()
            updateDisplay()
            updateCreature()
            updateNarration(NarrationControl.reasonFor(lastAction))
            updateMusic(MusicControl.reasonFor(lastAction))
        } finally {
            stepping = false
        }
        publish()
        planAutoplay()
        onStep?.invoke()
    }

    /** Whether the beat's voice holds Continue: still to be heard out, and not heard to its end before (NarrationGate). */
    private fun voiceHolds(): Boolean {
        val track = narrated.track ?: return false
        return NarrationGate.holdsContinue(setup.runId, narrated, narration.voice.value, narration.heard(story.id, track))
    }

    /** The player's voice changed: the console follows, and a Continue autoplay waited on goes ahead once it's heard out. */
    private fun onVoice() {
        if (stepping) return
        publish()
        if (awaitingVoice && !voiceHolds()) {
            awaitingVoice = false
            // Posted, not run here: the voice changes inside the player's own callbacks, which the next track mustn't
            // start from (it broke that track, F153). By the time it runs, a step may have moved the run on.
            val phase = state.phase
            scope.launch(Dispatchers.Main) { if (state.phase == phase && autoplayMode != null) continueRun() }
        }
    }

    /** Keeps the story's score in line with the run (MusicState: from the intro to the results) and its pause. */
    private fun updateMusic(reason: String) {
        val next = MusicState.of(state.phase, story, state.paused, musicOn)
        for (command in MusicControl.commands(scored, next, reason)) {
            when (command) {
                is MusicCommand.Play -> music.play(setup.runId, story.id, command.track, command.paused)
                is MusicCommand.Stop -> music.stop(setup.runId, command.reason)
                MusicCommand.Pause -> music.pause(setup.runId)
                MusicCommand.Resume -> music.resume(setup.runId)
            }
        }
        scored = next
    }

    /** Brings the narration in line with the current text (NarrationBeats) and the run's pause (NarrationControl). */
    private fun updateNarration(reason: String) {
        val next = NarrationState(if (narrationOn && !narrationHeld()) NarrationBeats.of(state.phase, story) else null, state.paused)
        for (command in NarrationControl.commands(narrated, next, reason)) {
            when (command) {
                is NarrationCommand.Play -> narration.play(setup.runId, story.id, command.track, command.paused)
                is NarrationCommand.Stop -> narration.stop(setup.runId, command.reason)
                NarrationCommand.Pause -> narration.pause(setup.runId)
                NarrationCommand.Resume -> narration.resume(setup.runId)
            }
        }
        narrated = next
    }

    /** Tells the window what the story's creature does now (CreatureMoments), or what DBG `creature` asked for. */
    private fun updateCreature() {
        val act = creatureOverride ?: CreatureMoments.act(state.phase, state.chosen.values, story.creature, minigame.creature)
        if (act == creatureAct) return
        CyLog.evt("creature_moment", "run" to setup.runId, "phase" to state.phase.label, "from" to creatureAct.name.lowercase(), "to" to act.name.lowercase())
        creatureAct = act
        session?.creature(act)
    }

    /** Tells the window when the run's moment turns the props' displays on or off (DisplayMoments), or DBG `display`. */
    private fun updateDisplay() {
        val on = displayOverride ?: (!darkened && DisplayMoments.on(state.phase))
        if (on == displayOn) return
        displayOn = on
        CyLog.evt("prop_display_moment", "run" to setup.runId, "phase" to state.phase.label, "on" to on)
        session?.display(on)
    }

    /** Tells the window when the current moment starts or stops the swinging props (SwingMoments). */
    private fun updateSwing() {
        val on = SwingMoments.on(state.phase, story, swingDuring)
        if (on == swinging) return
        swinging = on
        CyLog.evt("prop_swing_moment", "run" to setup.runId, "moment" to SwingMoments.of(state.phase, story), "on" to on)
        session?.swing(on)
    }

    private fun execute(effect: RunEffect) {
        when (effect) {
            is RunEffect.Cue -> cue(effect.beat)
            is RunEffect.ScheduleTick -> schedule(effect.atMs)
            RunEffect.CancelTick -> tickJob?.cancel()
            is RunEffect.Finished -> progress.recordFinished(setup, effect.won)
            is RunEffect.Log -> if (logIgnored || effect.evt.name != RUN_IGNORED) CyLog.evt(effect.evt)
            is RunEffect.PauseMedia -> session?.pause(effect.reason.name)
            RunEffect.ResumeMedia -> session?.resume(RESUME_REASON)
            is RunEffect.SaveSnapshot -> snapshots.save(RunSnapshot.of(setup, effect.start, epochClock()))
            is RunEffect.DeleteSnapshot -> snapshots.clear(effect.reason)
        }
    }

    private fun cue(beat: Beat) {
        val cue = Director.cue(beat, setup.storyId)
        CyLog.evt("clip_cued", "run" to setup.runId, "beat" to beat.kind.name, "clip" to cue.clipId, "loop" to cue.loop)
        currentCue = cue
        session?.cue(cue, clips.resolve(cue.clipId))
    }

    private fun schedule(atMs: Long) {
        tickJob?.cancel()
        runAt(atMs, { tickJob = it }) { dispatch(RunAction.Tick(clock())) }
    }

    /**
     * Schedules autoplay's next move for the state just applied, through the same actions as the buttons. Any step
     * re-plans it, so a pause (or the run's end) cancels it and Resume plans it again on the shifted phase time.
     */
    private fun planAutoplay() {
        autoplayJob?.cancel()
        val move = autoplayMode?.let { Autoplay.next(state, it, RunConfig.AUTOPLAY_CHOOSE_DELAY_MS) } ?: return
        runAt(move.atMs, { autoplayJob = it }) {
            when (move) {
                is AutoplayMove.Choose -> choose(move.optionId, move.by)
                // Continue waits for the beat's voice like the button (2026-11-27); onVoice presses it once it's heard out.
                is AutoplayMove.Continue -> if (voiceHolds()) awaitingVoice = true else continueRun()
                is AutoplayMove.Gate -> gateEnded(move.outcome)
                is AutoplayMove.Breach -> breachEnded(move.outcome)
                is AutoplayMove.Console -> consoleEnded(move.outcome)
            }
        }
    }

    /**
     * Runs [action] at [atMs] (clock time). The job goes to [keep] before it starts: on Main.immediate a job that is
     * already due runs at once, and the step it applies may keep its own successor, which assigning the launched job
     * afterwards would overwrite, leaving that successor running where nothing can cancel it.
     */
    private fun runAt(atMs: Long, keep: (Job) -> Unit, action: () -> Unit) {
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                delay((atMs - clock()).coerceAtLeast(0L))
                action()
            }
        keep(job)
        job.start()
    }

    /** Publishes the projection; while the Hard countdown runs it refreshes every 250 ms. Logs Continue lighting up. */
    private fun publish() {
        val holds = voiceHolds()
        val ui = project(holds)
        _ui.value = ui
        if (ui.continueEnabled && !continueShown) {
            CyLog.evt("continue_ready", "run" to setup.runId, "phase" to state.phase.label, "by" to if (voiceHeld) "voice" else "time", "ms" to clock() - state.phaseAtMs)
        }
        continueShown = ui.continueEnabled
        voiceHeld = holds
        val counting = state.phase is RunPhase.Choose && state.deadlineAtMs != null && !state.paused
        if (counting && refreshJob?.isActive != true) {
            refreshJob =
                scope.launch {
                    while (isActive) {
                        delay(COUNTDOWN_REFRESH_MS)
                        _ui.value = project()
                    }
                }
        } else if (!counting) {
            refreshJob?.cancel()
        }
    }

    private fun project(holds: Boolean = voiceHolds()): RunUi =
        RunUiProjection.project(state, story, companion, clock(), minigame.status, gate.status, holds, breach = breach.status, console = console.status)
}

private const val RUN_IGNORED = "run_ignored"
private const val RESUME_REASON = "RUN"
private const val COUNTDOWN_REFRESH_MS = 250L
private const val AUTOPLAY_OFF = "off"
private const val NO_MOMENTS = "none"
private const val CREATURE_STORY = "story"
private const val DISPLAY_ON = "on"
private const val DISPLAY_OFF = "off"
private const val DISPLAY_STORY = "story"
