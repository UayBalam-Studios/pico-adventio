package com.uaybalam.adventio.domain

import androidx.annotation.MainThread
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.minigame.GameMoment
import com.uaybalam.adventio.core.minigame.MinigameClock
import com.uaybalam.adventio.core.minigame.MinigameContext
import com.uaybalam.adventio.core.minigame.MinigameEffect
import com.uaybalam.adventio.core.minigame.MinigameInput
import com.uaybalam.adventio.core.minigame.MinigameLife
import com.uaybalam.adventio.core.minigame.MinigameMachine
import com.uaybalam.adventio.core.minigame.MinigamePhase
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.gate.GateEvent
import com.uaybalam.adventio.core.minigame.gate.GateGame
import com.uaybalam.adventio.core.minigame.gate.GateInput
import com.uaybalam.adventio.core.minigame.gate.GatePart
import com.uaybalam.adventio.core.minigame.gate.GateRig
import com.uaybalam.adventio.core.minigame.gate.GateSetup
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.GateState
import com.uaybalam.adventio.core.minigame.gate.GateStep
import com.uaybalam.adventio.core.minigame.gate.KeySymbol
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.ecs.minigame.GateHit
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.HeadPose
import com.uaybalam.adventio.platform.RoomStageDoor
import com.uaybalam.adventio.ui.stages.room.GateHudPanel
import com.uaybalam.adventio.ui.stages.room.RoomSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/** What the gate's HUD says now, beside a step: a wrong key's cost, a part not yet (or done), or to hold a part. */
enum class GateNotice { WRONG_KEY, NOT_YET, DONE, HOLD }

/**
 * The gate's HUD (2026-11-25): the step to do (GateStep.entries' index; their count once barred), a spin step's share
 * turned, the floor bolts set, the whole seconds left and whether that's the warning's, whether the key tray is open, a
 * passing notice, the result, and whether the run is paused.
 */
data class GateHudUi(
    val step: Int,
    val progress: Float,
    val boltsSet: Int,
    val leftS: Int,
    val hurry: Boolean,
    val trayOpen: Boolean,
    val notice: GateNotice?,
    val result: MinigameResult?,
    val paused: Boolean,
)

/**
 * Runs Gatehouse Lockdown (2026-11-25, phase 1: started by DBG `gate start`, outside the story's flow). Its lifecycle is
 * [MinigameMachine]'s, as the ballista's is: started, it minimizes the window (PICO allows that only while a Stage is
 * open), stands the gate and runs; over, it holds the end for END_HOLD_S, then fades the gate and brings the window back.
 * Every way out brings the window back first. Its context's moment is CHOOSE while a start is asked for (phase 2 makes it
 * the run's gate slot), its pause the run's, if a run is on, and Reduce Motion or no room blocks it (D-23: it isn't
 * offered). It steps the gate game once a frame while it's played, turns the room's gestures into its inputs, and logs as
 * `gate_*` (the machine's `minigame_*` events renamed). Main thread only.
 */
class GateDirector(
    private val run: () -> StoryDirector?,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val door: RoomStageDoor,
    private val blocked: () -> String?,
    private val minimizeMode: () -> MinimizeMode,
    private val windowPose: () -> TheaterPose?,
    private val holdLayout: (Boolean) -> Unit,
    private val room: () -> RoomSession?,
    private val hud: MutableStateFlow<GateHudUi?>,
    private val seed: () -> Long,
) {
    private var life = MinigameLife()
    private var holdsWindow = false
    private val inputs = ArrayDeque<MinigameInput>()
    private var reducing = false
    private var disposed = false
    private var armed = false
    private var wantStart = false
    private var restoreJob: Job? = null
    private var placeJob: Job? = null
    private var frameJob: Job? = null
    private var setup: GateSetup? = null
    private var placement: RangePlacement? = null
    private var game: GateState? = null
    private val pending = ArrayDeque<GateInput>()
    private var notice: GateNotice? = null
    private var noticeUntilS = 0f
    private val pressedAtMs = mutableMapOf<GateHit, Long>()
    private var frames = 0
    private var framesS = 0f
    private var firstFrameNanos = 0L
    private var lastFrameNanos = 0L

    /** The phase of its lifecycle (DONE once its result is in, or stopped for good). */
    val phase: MinigamePhase get() = life.phase

    /** Whether it's under way: starting, played, or bringing the window back. */
    val active: Boolean get() = life.phase == MinigamePhase.STARTING || life.phase == MinigamePhase.RUNNING || life.phase == MinigamePhase.ENDING

    /** `dump_state`'s `gate=`: its phase, the step, the share turned, the time left, the wrong keys and the result. */
    val summary: String
        get() {
            val head = "${life.phase.name.lowercase()},hidden=${life.windowHidden}"
            val play =
                game?.let {
                    ",${it.step?.label ?: "barred"},${fmt(it.progress)},left=${fmt(it.leftS)},bolts=${it.floorSet.size},wrong=${it.wrongKeys}," +
                        "tray=${it.tray?.order?.joinToString("|") { k -> k.label } ?: "-"},${it.result?.name?.lowercase() ?: "-"},t=${fmt(it.timeS)}"
                }
            return head + play.orEmpty()
        }

    /** Asks for a game (DBG `gate start`): it starts as soon as it's on offer (the models loaded, nothing blocking). */
    fun start() {
        armed = true
        wantStart = true
        refresh()
    }

    /** DBG `gate win|lose`: ends the game the way playing it would. */
    fun end(result: MinigameResult) = feed(MinigameInput.Ended(result, REASON_DBG))

    fun stop(reason: String) {
        wantStart = false
        feed(MinigameInput.Stop(reason))
        armed = false
        refresh()
    }

    /** The run's pause, the room or what blocks the game changed. */
    fun refresh() {
        feed(MinigameInput.Context(context()))
        if (wantStart && life.phase == MinigamePhase.OFFERED) {
            wantStart = false
            feed(MinigameInput.Start)
        }
    }

    /** The theater window's ON_START or ON_STOP; true when it was the game's (the app's own SYSTEM pause doesn't apply). */
    fun onWindow(foreground: Boolean): Boolean = feedHandled(MinigameInput.Window(foreground))

    /** The room Stage's ON_START or ON_STOP; true when it was the game's. */
    fun onRoom(foreground: Boolean): Boolean = feedHandled(MinigameInput.Room(foreground))

    /** A DBG input for the next frame, while the game is played. */
    fun input(input: GateInput): Boolean {
        if (!life.playing) {
            CyLog.evt("gate_rejected", "action" to input.label, "reason" to "not_playing", "phase" to life.phase.name.lowercase())
            return false
        }
        pending.addLast(input)
        return true
    }

    /**
     * A gesture on a part or a key: a press on the windlass or the crank holds it (its release lets go); a press on any
     * other part pinches it, and a press on a key picks it. A tap does the same when no press came just before it (some
     * input paths may only tap); a tap on the windlass or the crank, unheld, tells the player to hold it.
     */
    fun onGesture(
        hit: GateHit,
        gesture: BallistaGesture,
    ) {
        if (!life.playing) return
        val now = clock()
        val spinning = hit is GateHit.Part && GateStep.of(hit.part).spin
        val input =
            when (gesture) {
                is BallistaGesture.Press ->
                    when {
                        hit is GateHit.Part && spinning -> GateInput.Hold(hit.part, gesture.down)
                        !gesture.down -> null
                        else -> {
                            pressedAtMs[hit] = now
                            pinch(hit)
                        }
                    }
                BallistaGesture.Tap ->
                    when {
                        spinning -> null
                        now - (pressedAtMs[hit] ?: Long.MIN_VALUE / 2) < GateConfig.TAP_AFTER_PRESS_MS -> null
                        else -> pinch(hit)
                    }
                is BallistaGesture.Drag -> null
            } ?: return
        pending.addLast(input)
    }

    private fun pinch(hit: GateHit): GateInput =
        when (hit) {
            is GateHit.Part -> GateInput.Pinch(hit.part)
            is GateHit.Key -> GateInput.PickKey(hit.key)
        }

    /** The run ends or a new one begins: the game stops, bringing the window back first. */
    fun dispose(reason: String) {
        if (disposed) return
        stop(reason)
        disposed = true
        frameJob?.cancel()
        placeJob?.cancel()
        restoreJob?.cancel()
        if (holdsWindow) holdLayout(false)
        hud.value = null
    }

    private fun context(): MinigameContext = MinigameContext(if (armed) GameMoment.CHOOSE else GameMoment.NONE, run()?.paused == true, blocked())

    /** Whether the game takes [input] (as the machine would say now), then feeds it. */
    private fun feedHandled(input: MinigameInput): Boolean {
        if (disposed) return false
        val handled = MinigameMachine.reduce(life, input, clock()).handled
        feed(input)
        return handled
    }

    /** Inputs that arrive while one is being reduced (an effect's answer) queue behind it. */
    @MainThread
    private fun feed(input: MinigameInput) {
        if (disposed) return
        inputs.addLast(input)
        if (reducing) return
        reducing = true
        try {
            while (inputs.isNotEmpty()) {
                val step = MinigameMachine.reduce(life, inputs.removeFirst(), clock())
                life = step.state
                val holds = life.view.holdsWindow
                if (holds != holdsWindow) {
                    holdsWindow = holds
                    holdLayout(holds)
                }
                step.effects.forEach(::execute)
            }
        } finally {
            reducing = false
        }
    }

    private fun execute(effect: MinigameEffect) {
        when (effect) {
            MinigameEffect.MinimizeWindow -> minimize()
            MinigameEffect.RestoreWindow -> feed(MinigameInput.Restored(door.restoreWindow()))
            MinigameEffect.Place -> place()
            MinigameEffect.Begin -> begin()
            MinigameEffect.Halt -> halt()
            MinigameEffect.Remove -> {
                placeJob?.cancel()
                room()?.gate?.hide()
                hud.value = null
            }
            // Phase 1 plays the gate outside the story: its result is logged, and phase 2 hands it to the run.
            is MinigameEffect.Pick -> {
                armed = false
                CyLog.evt("gate_result", "result" to effect.result.name.lowercase(), "run" to run()?.setup?.runId)
            }
            is MinigameEffect.PauseRun -> run()?.pause(effect.reason)
            is MinigameEffect.ResumeRun -> run()?.resume(effect.reason)
            is MinigameEffect.ExpireRestore -> {
                restoreJob?.cancel()
                restoreJob =
                    scope.launch {
                        delay(MinigameConfig.RESTORE_WAIT_MS)
                        feed(MinigameInput.RestoreExpired(effect.attempt))
                    }
            }
            is MinigameEffect.Log -> CyLog.evt(renamed(effect.evt))
        }
    }

    /** The machine's `minigame_*` events, as the gate's. */
    private fun renamed(evt: Evt): Evt = if (evt.name.startsWith(MACHINE_PREFIX)) evt.copy(name = GATE_PREFIX + evt.name.removePrefix(MACHINE_PREFIX)) else evt

    private fun minimize() {
        val answer =
            when (minimizeMode()) {
                MinimizeMode.ON -> door.minimizeWindow().let { MinigameInput.Minimized(it, hidden = it == true) }
                MinimizeMode.OFF -> MinigameInput.Minimized(ok = true, hidden = false)
                MinimizeMode.FAIL -> MinigameInput.Minimized(ok = false, hidden = false)
            }
        feed(answer)
    }

    /** Where the gate stands: toward where the window stood when the props last stood, ahead of the head (or the Stage's origin). */
    private fun place() {
        placeJob?.cancel()
        placeJob =
            scope.launch {
                val head = HeadPose.read()
                val window = windowPose() ?: RoomPlanner.fallbackPose(NO_POSE)
                val at = GateStaging.place(window, head)
                val r = room()
                val rig = r?.gate?.facts?.rig ?: GateRig.DEFAULT
                placement = at
                setup = GateSetup(at.eye, rig)
                CyLog.evt(
                    "gate_place",
                    "origin" to fmt(at.origin),
                    "facing_deg" to fmt(at.yawToStage(0f)),
                    "eye" to fmt(at.eye),
                    "head" to at.head,
                    "window" to window.source,
                    "windlass" to fmt(at.toStage(GateStaging.windlass)),
                    "tray" to fmt(at.toStage(GateStaging.trayCenter(at.eye, rig.upperKeyhole, rig.keyHeightM))),
                )
                r?.let {
                    it.gate?.show(at)
                    it.hangHud(GateHudPanel.PANEL_ID, Vector3(GateConfig.HUD_X_M, GateConfig.HUD_Y_M, GateConfig.HUD_Z_M), hudYaw(at.eye), GateConfig.HUD_SCALE, it.gate?.anchor)
                }
                feed(MinigameInput.Placed)
            }
    }

    /** The HUD's yaw in the yard frame, its face (+z) toward the eyes. */
    private fun hudYaw(eye: Vec3): Float = Math.toDegrees(kotlin.math.atan2((eye.x - GateConfig.HUD_X_M).toDouble(), (eye.z - GateConfig.HUD_Z_M).toDouble())).toFloat()

    /** The game's clock: one step a frame while it's played, none while the run is paused; the end held, then over. */
    private fun begin() {
        val setup = setup ?: return
        val seed = seed()
        game = GateGame.start(seed)
        notice = null
        noticeUntilS = 0f
        pending.clear()
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
        CyLog.evt("gate_start", "run" to run()?.setup?.runId, "seed" to seed, "attempt" to life.attempt, "time_s" to GateConfigCore.TIME_S)
        frameJob?.cancel()
        frameJob =
            scope.launch {
                var last: Long? = null
                while (isActive) {
                    val now = awaitFrameNanos()
                    val playing = life.playing
                    val dt = MinigameClock.dt(last, now, playing)
                    last = now
                    val state = game ?: break
                    if (!playing) {
                        room()?.gate?.setPaused(life.context.paused)
                        publishHud(state)
                        continue
                    }
                    room()?.gate?.setPaused(false)
                    if (dt > 0f) {
                        frames++
                        framesS += dt
                        if (firstFrameNanos == 0L) firstFrameNanos = now
                        lastFrameNanos = now
                    }
                    val batch = buildList { while (pending.isNotEmpty()) add(pending.removeFirst()) }
                    val frame = GateGame.step(state, batch, dt)
                    game = frame.state
                    frame.events.forEach { report(it, frame.state) }
                    room()?.gate?.update(frame.state, setup, frame.events)
                    publishHud(frame.state)
                    val result = frame.state.result ?: continue
                    val ended = frame.state.endedAtS ?: frame.state.timeS
                    if (frame.state.timeS - ended < GateConfigCore.END_HOLD_S) continue
                    logFrames()
                    feed(MinigameInput.Ended(result, if (result == MinigameResult.WIN) REASON_BARRED else REASON_TIME))
                    break
                }
            }
    }

    private fun publishHud(state: GateState) {
        if (state.timeS >= noticeUntilS) notice = null
        val next =
            GateHudUi(
                step = state.stepIndex,
                progress = floor(state.progress / GateConfig.HUD_METER_STEP) * GateConfig.HUD_METER_STEP,
                boltsSet = state.floorSet.size,
                leftS = ceil(state.leftS).toInt(),
                hurry = state.leftS <= GateConfigCore.HURRY_S,
                trayOpen = state.tray != null,
                notice = notice,
                result = state.result,
                paused = life.context.paused,
            )
        if (hud.value != next) hud.value = next
    }

    private fun notify(
        next: GateNotice,
        state: GateState,
    ) {
        notice = next
        noticeUntilS = state.timeS + GateConfig.NOTICE_S
    }

    private fun halt() {
        if (frameJob?.isActive == true) logFrames()
        frameJob?.cancel()
        frameJob = null
    }

    /** `gate_frames`: the frames played, the real frame rate, and the game's seconds per real one (under 1 when frames came slower than MAX_FRAME_S). */
    private fun logFrames() {
        if (frames == 0) return
        val realS = (lastFrameNanos - firstFrameNanos) / NANOS_PER_S
        CyLog.evt("gate_frames", "frames" to frames, "fps_real" to fmt(if (realS > 0f) frames / realS else 0f), "game_per_real" to fmt(if (realS > 0f) framesS / realS else 0f))
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
    }

    private fun report(
        event: GateEvent,
        state: GateState,
    ) {
        when (event) {
            is GateEvent.Tick -> if (event.ticks % GateConfig.TICK_LOG_EVERY == 0) CyLog.evt("gate_turn", "part" to event.part.label, "ticks" to event.ticks, "progress" to fmt(state.progress))
            GateEvent.Shut -> CyLog.evt("gate_motion", "motion" to "shut")
            is GateEvent.Clunk -> CyLog.evt("gate_motion", "motion" to "clunk", "part" to event.part.label)
            is GateEvent.Click -> Unit
            is GateEvent.Latch -> CyLog.evt("gate_motion", "motion" to "latch", "part" to event.lock.label)
            is GateEvent.TrayOpened -> CyLog.evt("gate_tray", "lock" to event.lock.label, "order" to event.order.joinToString("|") { it.label })
            is GateEvent.WrongKey -> {
                notify(GateNotice.WRONG_KEY, state)
                CyLog.evt("gate_key", "key" to event.key.label, "lock" to event.lock.label, "right" to false, "left_s" to fmt(event.leftS))
            }
            is GateEvent.KeyLocked -> CyLog.evt("gate_key", "key" to event.key.label, "lock" to event.lock.label, "right" to true, "left_s" to fmt(state.leftS))
            is GateEvent.BoltDropped -> CyLog.evt("gate_motion", "motion" to "bolt", "part" to event.part.label, "set" to event.set)
            is GateEvent.StepDone -> CyLog.evt("gate_step", "step" to event.step.label, "at_s" to fmt(event.atS), "left_s" to fmt(event.leftS))
            is GateEvent.Rejected -> {
                when (event.reason) {
                    "not_yet" -> notify(GateNotice.NOT_YET, state)
                    "done" -> notify(GateNotice.DONE, state)
                    "hold" -> notify(GateNotice.HOLD, state)
                }
                CyLog.evt("gate_rejected", "action" to event.input, "reason" to event.reason)
            }
            is GateEvent.Over ->
                CyLog.evt("gate_over", "result" to event.result.name.lowercase(), "at_s" to fmt(event.atS), "left_s" to fmt(event.leftS), "wrong" to state.wrongKeys, "step" to (state.step?.label ?: "barred"))
        }
    }

    private companion object {
        const val NO_POSE = "no_pose"
        const val REASON_DBG = "dbg"
        const val REASON_BARRED = "barred"
        const val REASON_TIME = "time"
        const val MACHINE_PREFIX = "minigame_"
        const val NANOS_PER_S = 1e9f
        const val GATE_PREFIX = "gate_"

        fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun fmt(v: Vec3): String = String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)
    }
}

/**
 * DBG `gate_input`'s argument: `wind:hold|wind:release|wind:<turns>`, `crank:hold|crank:release|crank:<turns>`, `top`,
 * `pad_u`, `pad_l`, `floor_l`, `floor_r`, `key:<sun|moon|star|crown>`.
 */
object GateInputs {
    fun parse(arg: String): GateInput? {
        val (name, value) = arg.trim().lowercase(Locale.US).split(':', limit = 2).let { it[0] to it.getOrNull(1) }
        return when (name) {
            "wind" -> spin(GatePart.WINDLASS, value)
            "crank" -> spin(GatePart.CRANK, value)
            "top" -> GateInput.Pinch(GatePart.TOP_BOLT)
            "pad_u" -> GateInput.Pinch(GatePart.PAD_UPPER)
            "pad_l" -> GateInput.Pinch(GatePart.PAD_LOWER)
            "floor_l" -> GateInput.Pinch(GatePart.FLOOR_LEFT)
            "floor_r" -> GateInput.Pinch(GatePart.FLOOR_RIGHT)
            "key" -> value?.let(KeySymbol::parse)?.let { GateInput.PickKey(it) }
            else -> null
        }
    }

    private fun spin(
        part: GatePart,
        value: String?,
    ): GateInput? =
        when (value) {
            "hold" -> GateInput.Hold(part, true)
            "release" -> GateInput.Hold(part, false)
            else -> value?.toFloatOrNull()?.let { GateInput.Turn(part, it) }
        }
}
