package com.uaybalam.adventio.domain

import android.content.res.AssetManager
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.core.creature.CreaturePlace
import com.uaybalam.adventio.core.minigame.BallistaCodec
import com.uaybalam.adventio.core.minigame.BallistaRig
import com.uaybalam.adventio.core.minigame.BallistaStep
import com.uaybalam.adventio.core.minigame.RukulMove
import com.uaybalam.adventio.ecs.minigame.BallistaPart
import com.uaybalam.adventio.ui.stages.room.MinigameHud
import com.uaybalam.adventio.ui.stages.room.RoomSession
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.annotation.MainThread
import com.uaybalam.adventio.config.CreatureConfig
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.content.SceneMinigame
import com.uaybalam.adventio.core.creature.CreatureCodec
import com.uaybalam.adventio.core.minigame.Aim
import com.uaybalam.adventio.core.minigame.BallistaEvent
import com.uaybalam.adventio.core.minigame.BallistaGame
import com.uaybalam.adventio.core.minigame.BallistaInput
import com.uaybalam.adventio.core.minigame.BallistaSetup
import com.uaybalam.adventio.core.minigame.BallistaStaging
import com.uaybalam.adventio.core.minigame.BallistaState
import com.uaybalam.adventio.core.minigame.GameMoment
import com.uaybalam.adventio.core.minigame.HitPart
import com.uaybalam.adventio.core.minigame.HitTrack
import com.uaybalam.adventio.core.minigame.HitTrackCodec
import com.uaybalam.adventio.core.minigame.MinigameClock
import com.uaybalam.adventio.core.minigame.MinigameContext
import com.uaybalam.adventio.core.minigame.MinigameEffect
import com.uaybalam.adventio.core.minigame.MinigameInput
import com.uaybalam.adventio.core.minigame.MinigameLife
import com.uaybalam.adventio.core.minigame.MinigameMachine
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.RukulTiming
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.ChoiceBy
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.HeadPose
import com.uaybalam.adventio.platform.RoomStageDoor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** How DBG `minigame_minimize` has the window go when a game starts: hidden (as played), left up, or refused. */
enum class MinimizeMode { ON, OFF, FAIL }

/** A gesture on one of the ballista's parts (the room's SpatialView detectors). */
sealed interface BallistaGesture {
    data object Tap : BallistaGesture

    /** A pinch held down ([down]) or let go. */
    data class Press(val down: Boolean) : BallistaGesture

    /** A pinch-drag moved by [delta] (Stage meters, +y up). */
    data class Drag(val delta: Vec3) : BallistaGesture
}

/**
 * The HUD beside the ballista (2026-11-23): what to do next, his head hits and his fireballs out of three, whether a
 * burst just flared, whether he's drawing breath, and whether the run is paused.
 */
data class BallistaHudUi(
    val step: BallistaStep,
    val hits: Int,
    val burns: Int,
    val flare: Boolean,
    val attacking: Boolean,
    val paused: Boolean,
)

/**
 * Runs a scene's mini-game for one run (the ballista, 2026-11-23): feeds [MinigameMachine] the run's moment and the
 * window's and the room's lifecycle, carries out what it says (the window through [door], the pick and the pauses through
 * [run]), and steps the ballista game once a frame while it's played. Run-scoped: the view model makes one with each run
 * of a story with a mini-game scene, and [dispose] brings the window back first. Phase 2 has no ballista in the room yet:
 * the game is played through DBG `minigame_input` and `minigame_rukul`, and its pieces stand at once. Main thread only.
 */
class MinigameDirector(
    private val run: StoryDirector,
    private val scene: Int,
    private val game: SceneMinigame,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val door: RoomStageDoor,
    private val assets: AssetManager,
    private val blocked: () -> String?,
    private val minimizeMode: () -> MinimizeMode,
    private val windowPose: () -> TheaterPose?,
    private val holdLayout: (Boolean) -> Unit,
    private val room: () -> RoomSession?,
    private val hud: MutableStateFlow<BallistaHudUi?>,
    private val showSpheres: () -> Boolean,
) {
    private var life = MinigameLife()
    private var published = MinigameView()
    private val inputs = ArrayDeque<MinigameInput>()
    private var reducing = false
    private var disposed = false
    private var restoreJob: Job? = null
    private var placeJob: Job? = null
    private var frameJob: Job? = null
    private var setup: BallistaSetup? = null
    private var range: RangePlacement? = null
    private var ballista: BallistaState? = null
    private var flareUntilMs = 0L
    private val pending = ArrayDeque<BallistaInput>()
    private var frames = FrameStats()

    val view: MinigameView get() = life.view

    /** `dump_state`'s `minigame=`: its phase, the console's status, the creature, whether it holds the window, and the game. */
    val summary: String
        get() {
            val head = "${life.phase.name.lowercase()},${life.status?.name?.lowercase() ?: NONE},${life.creature.name.lowercase()},hidden=${life.windowHidden}"
            val play =
                ballista?.let {
                    ",${it.step.name.lowercase()},hits=${it.hits}/${BallistaConfigCore.HEAD_HITS_TO_WIN},burns=${it.burns}/${BallistaConfigCore.BURNS_TO_LOSE}," +
                        "aim=${fmt(it.aim.yawDeg)}/${fmt(it.aim.pitchDeg)},rukul=${it.rukul.move.name.lowercase()}@${BallistaStaging.spotName(it.rukul.spot)},t=${fmt(it.timeS)}"
                }
            return head + play.orEmpty()
        }

    /** The run's moment, its pause or what blocks the game changed. */
    fun refresh() = feed(MinigameInput.Context(context()))

    /** "Man the ballista" (or DBG `minigame start`). */
    fun start() = feed(MinigameInput.Start)

    /** DBG `minigame win|lose`: ends the game the way playing it would. */
    fun end(result: MinigameResult) = feed(MinigameInput.Ended(result, REASON_DBG))

    fun stop(reason: String) = feed(MinigameInput.Stop(reason))

    /** The theater window's ON_START or ON_STOP; true when it was the game's (the app's own SYSTEM pause doesn't apply). */
    fun onWindow(foreground: Boolean): Boolean = feedHandled(MinigameInput.Window(foreground))

    /** The room Stage's ON_START or ON_STOP; true when it was the game's. */
    fun onRoom(foreground: Boolean): Boolean = feedHandled(MinigameInput.Room(foreground))

    /** A player's (or DBG's) input for the next frame, while the game is played. */
    fun input(input: BallistaInput): Boolean {
        if (!life.playing) {
            CyLog.evt("minigame_rejected", "action" to input.label, "reason" to "not_playing", "phase" to life.phase.name.lowercase())
            return false
        }
        pending.addLast(input)
        return true
    }

    /**
     * A gesture on a ballista part: the rack loads; a grip held winds until it's cocked, then dragged it swings the
     * carriage (the drag in the range frame: right and up); the trigger fires.
     */
    fun onGesture(
        part: BallistaPart,
        gesture: BallistaGesture,
    ) {
        val state = ballista ?: return
        val input =
            when (part) {
                BallistaPart.RACK -> if (gesture == BallistaGesture.Tap) BallistaInput.Rack else null
                BallistaPart.TRIGGER -> if (gesture == BallistaGesture.Tap) BallistaInput.Trigger else null
                BallistaPart.GRIP ->
                    when (gesture) {
                        is BallistaGesture.Press -> if (!gesture.down || !state.crank.cocked) BallistaInput.Hold(gesture.down) else null
                        is BallistaGesture.Drag ->
                            range?.takeIf { state.crank.cocked }?.let { r ->
                                val d = gesture.delta
                                BallistaInput.Tiller(d.x * r.right.x + d.z * r.right.z, d.y)
                            }
                        BallistaGesture.Tap -> null
                    }
            } ?: return
        if (life.playing) pending.addLast(input)
    }

    /** DBG `minigame_input aim:head|aim:chest`: the aim that hits his [part] where he is now. */
    fun aimAt(part: HitPart): Boolean {
        val state = ballista
        val setup = setup
        val aim = if (state != null && setup != null) BallistaGame.aimAt(state, setup, part) else null
        if (aim == null) {
            CyLog.evt("minigame_rejected", "action" to "aim_${part.name.lowercase()}", "reason" to if (state == null) "not_playing" else "unreachable")
            return false
        }
        return input(BallistaInput.SetAim(aim))
    }

    /** The run ends or a new one begins: the game stops, bringing the window back first. */
    fun dispose(reason: String) {
        if (disposed) return
        stop(reason)
        disposed = true
        frameJob?.cancel()
        placeJob?.cancel()
        restoreJob?.cancel()
        if (published.holdsWindow) holdLayout(false)
    }

    private fun context(): MinigameContext {
        val phase = run.phase
        val moment =
            when {
                phase is RunPhase.Present && phase.scene == scene -> GameMoment.PRESENT
                phase is RunPhase.Choose && phase.scene == scene -> GameMoment.CHOOSE
                else -> GameMoment.NONE
            }
        return MinigameContext(moment, run.paused, blocked())
    }

    /** Whether the game takes [input] (as the machine would say now), then feeds it. */
    private fun feedHandled(input: MinigameInput): Boolean {
        if (disposed) return false
        val handled = MinigameMachine.reduce(life, input, clock()).handled
        feed(input)
        return handled
    }

    /** Inputs that arrive while one is being reduced (an effect's answer, a pick's run step) queue behind it. */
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
                // The run hears of a result before it becomes its pick, so FLIP finds him felled, not still directed.
                publish()
                step.effects.forEach(::execute)
            }
        } finally {
            reducing = false
        }
    }

    private fun publish() {
        val view = life.view
        if (view == published) return
        if (view.holdsWindow != published.holdsWindow) holdLayout(view.holdsWindow)
        published = view
        run.setMinigame(view)
    }

    private fun execute(effect: MinigameEffect) {
        when (effect) {
            MinigameEffect.MinimizeWindow -> minimize()
            MinigameEffect.RestoreWindow -> feed(MinigameInput.Restored(door.restoreWindow()))
            MinigameEffect.Place -> place()
            MinigameEffect.Begin -> begin()
            MinigameEffect.Halt -> halt()
            // A placement still under way stops (a refused minimize), and the ballista and its HUD fade out.
            MinigameEffect.Remove -> {
                placeJob?.cancel()
                room()?.ballista?.hide()
                hud.value = null
            }
            is MinigameEffect.Pick -> run.choose(if (effect.result == MinigameResult.WIN) game.win else game.lose, ChoiceBy.MINIGAME)
            is MinigameEffect.PauseRun -> run.pause(effect.reason)
            is MinigameEffect.ResumeRun -> run.resume(effect.reason)
            is MinigameEffect.ExpireRestore -> {
                restoreJob?.cancel()
                restoreJob =
                    scope.launch {
                        delay(MinigameConfig.RESTORE_WAIT_MS)
                        feed(MinigameInput.RestoreExpired(effect.attempt))
                    }
            }
            is MinigameEffect.Log -> CyLog.evt(effect.evt)
        }
    }

    private fun minimize() {
        val answer =
            when (minimizeMode()) {
                MinimizeMode.ON -> door.minimizeWindow().let { MinigameInput.Minimized(it, hidden = it == true) }
                MinimizeMode.OFF -> MinigameInput.Minimized(ok = true, hidden = false)
                MinimizeMode.FAIL -> MinigameInput.Minimized(ok = false, hidden = false)
            }
        feed(answer)
    }

    /**
     * Where the game stands: the window's pose when the props last stood, the head's (or the Stage's origin), and Rukul's
     * breath timing from his `<model>.json`. Phase 3 also stands the ballista here.
     */
    private fun place() {
        placeJob?.cancel()
        placeJob =
            scope.launch {
                val head = HeadPose.read()
                val window = windowPose() ?: RoomPlanner.fallbackPose(NO_POSE)
                val placement = BallistaStaging.place(window, head)
                val timing = timing()
                val rig = rig()
                val (track, hits) = hits()
                range = placement
                setup = BallistaSetup(placement.eye, rig = rig, timing = timing, track = track)
                logPlace(placement, window, timing, hits)
                room()?.let { r ->
                    r.ballista?.show(placement)
                    r.hangHud(MinigameHud.PANEL_ID, Vector3(BallistaConfig.HUD_X_M, BallistaConfig.HUD_Y_M, BallistaConfig.HUD_Z_M), BallistaConfig.HUD_YAW_DEG, BallistaConfig.HUD_SCALE)
                }
                feed(MinigameInput.Placed)
            }
    }

    /** The ballista's rig from `minigame/ballista.json`, or the config's copy without it. */
    private suspend fun rig(): BallistaRig =
        runCatching {
            withContext(Dispatchers.IO) { assets.open("${BallistaConfig.FOLDER}/${BallistaConfig.MODEL}.json").bufferedReader().use { BallistaCodec.info(it.readText()).rig } }
        }.getOrElse {
            // A game removed while it loads must not go on to stand the ballista.
            if (it is CancellationException) throw it
            CyLog.evt("ballista_missing", "file" to "json", "reason" to it.javaClass.simpleName, "for" to "rig")
            BallistaRig.DEFAULT
        }

    private suspend fun timing(): RukulTiming {
        val model = run.story.creature?.model ?: return RukulTiming.DEFAULT
        return runCatching {
            withContext(Dispatchers.IO) { assets.open("${CreatureConfig.FOLDER}/$model.json").bufferedReader().use { RukulTiming.of(CreatureCodec.info(it.readText())) } }
        }.getOrElse {
            if (it is CancellationException) throw it
            CyLog.evt("minigame_timing_missing", "model" to model, "error" to it.javaClass.simpleName)
            RukulTiming.DEFAULT
        }
    }

    /** His hit spheres per clip from his `<model>.hits.json` (tools/blender/rukul_hits.py), or the config's hover spheres without it; and which. */
    private suspend fun hits(): Pair<HitTrack, String> {
        val model = run.story.creature?.model ?: return HitTrack.DEFAULT to HITS_DEFAULT
        return runCatching {
            withContext(Dispatchers.IO) { assets.open("${CreatureConfig.FOLDER}/$model${MinigameConfig.HITS_SUFFIX}").bufferedReader().use { HitTrackCodec.track(it.readText()) } } to HITS_FILE
        }.getOrElse {
            if (it is CancellationException) throw it
            CyLog.evt("minigame_hits_missing", "model" to model, "error" to it.javaClass.simpleName)
            HitTrack.DEFAULT to HITS_DEFAULT
        }
    }

    private fun logPlace(
        range: RangePlacement,
        window: TheaterPose,
        timing: RukulTiming,
        hits: String,
    ) {
        val spots = (0 until BallistaStaging.SPOTS).joinToString("|") { fmt(range.toStage(BallistaStaging.spot(it))) }
        CyLog.evt(
            "minigame_place",
            "pivot" to fmt(range.origin),
            "facing_deg" to fmt(range.yawToStage(0f)),
            "eye" to fmt(range.eye),
            "head" to range.head,
            "window" to window.source,
            "spots" to spots,
            "fire_s" to fmt(timing.fireS),
            "hits" to hits,
        )
    }

    /** The game's clock: one step a frame while it's played, none while the run is paused. */
    private fun begin() {
        val setup = setup ?: return
        val start = BallistaGame.start(run.setup.seed, scene)
        ballista = start
        pending.clear()
        frames = FrameStats()
        CyLog.evt("minigame_start", "run" to run.setup.runId, "seed" to run.setup.seed, "scene" to scene, "attempt" to life.attempt, "first_attack_s" to fmt(start.rukul.attackAtS))
        frameJob?.cancel()
        frameJob =
            scope.launch {
                var last: Long? = null
                while (isActive) {
                    val now = awaitFrameNanos()
                    val playing = life.playing
                    val dt = MinigameClock.dt(last, now, playing)
                    last = now
                    if (!playing) {
                        ballista?.let(::publishHud)
                        continue
                    }
                    frames.add(dt)
                    val batch = buildList { while (pending.isNotEmpty()) add(pending.removeFirst()) }
                    val frame = BallistaGame.step(ballista ?: break, batch, dt, setup)
                    ballista = frame.state
                    frame.events.forEach { report(it, frame.state) }
                    show(frame.state, setup, frame.events)
                    val result = frame.state.result ?: continue
                    logFrames()
                    feed(MinigameInput.Ended(result, if (result == MinigameResult.WIN) REASON_HITS else REASON_BURNS))
                    break
                }
            }
    }

    /** The frame in the room: the ballista, Rukul where the game has him, and the HUD. */
    private fun show(
        state: BallistaState,
        setup: BallistaSetup,
        events: List<BallistaEvent>,
    ) {
        val r = room()
        r?.ballista?.update(state, setup, events, showSpheres())
        val placement = range
        if (r != null && placement != null) {
            val pose = BallistaGame.rukul(state, setup)
            // His breath flares toward the player's eyes, where its fireball flies (FireWindow.FLARE, 2026-11-24).
            r.directCreature(CreaturePlace(placement.toStage(pose.position), placement.yawToStage(pose.yawDeg)), pose.clip, placement.toStage(setup.eye))
        }
        if (events.any { it is BallistaEvent.Burst }) flareUntilMs = clock() + MinigameConfig.HUD_FLARE_MS
        publishHud(state)
    }

    private fun publishHud(state: BallistaState) {
        room()?.ballista?.setPaused(life.context.paused)
        val next =
            BallistaHudUi(
                step = state.step,
                hits = state.hits,
                burns = state.burns,
                flare = clock() < flareUntilMs,
                attacking = state.rukul.move == RukulMove.BREATH,
                paused = life.context.paused,
            )
        if (hud.value != next) hud.value = next
    }

    private fun halt() {
        if (frameJob?.isActive == true) logFrames()
        frameJob?.cancel()
        frameJob = null
    }

    private fun logFrames() {
        val f = frames
        if (f.count == 0) return
        CyLog.evt("minigame_frames", "frames" to f.count, "fps_avg" to fmt(f.count / f.totalS), "fps_min" to fmt(1f / f.maxDtS))
        frames = FrameStats()
    }

    private fun report(
        event: BallistaEvent,
        state: BallistaState,
    ) {
        when (event) {
            BallistaEvent.Loaded -> CyLog.evt("minigame_step", "action" to "load")
            is BallistaEvent.Click ->
                if (event.clicks % MinigameConfig.WIND_LOG_CLICKS == 0) CyLog.evt("minigame_wind", "clicks" to event.clicks, "turns" to fmt(state.crank.turns))
            BallistaEvent.Cocked -> CyLog.evt("minigame_step", "action" to "cocked")
            is BallistaEvent.Fired -> CyLog.evt("minigame_fire", "bolt" to event.bolt, "yaw" to fmt(event.aim.yawDeg), "pitch" to fmt(event.aim.pitchDeg))
            is BallistaEvent.Hit ->
                CyLog.evt("minigame_hit", "bolt" to event.bolt, "part" to event.part.name.lowercase(), "dist_m" to fmt(event.distM), "hits" to event.hits, "at" to fmt(event.at))
            is BallistaEvent.Missed -> CyLog.evt("minigame_miss", "bolt" to event.bolt, "nearest_m" to fmt(event.nearestHeadM))
            is BallistaEvent.Glide ->
                CyLog.evt("minigame_rukul", "action" to "glide", "from" to BallistaStaging.spotName(event.from), "to" to BallistaStaging.spotName(event.to))
            is BallistaEvent.Attack -> CyLog.evt("minigame_rukul", "action" to "attack", "spot" to BallistaStaging.spotName(event.spot))
            BallistaEvent.Interrupted -> CyLog.evt("minigame_rukul", "action" to "interrupted")
            is BallistaEvent.FireballOut -> CyLog.evt("minigame_fireball", "id" to event.id, "state" to "out")
            is BallistaEvent.Burst -> CyLog.evt("minigame_fireball", "id" to event.id, "state" to "burst", "burns" to event.burns)
            is BallistaEvent.Rejected -> CyLog.evt("minigame_step", "action" to event.input, "rejected" to event.reason)
            is BallistaEvent.Over ->
                CyLog.evt(
                    "minigame_over",
                    "result" to event.result.name.lowercase(),
                    "shots" to state.shots,
                    "hits" to state.hits,
                    "chest" to state.chestHits,
                    "burns" to state.burns,
                    "s" to fmt(state.timeS),
                )
        }
    }

    /** Frame pacing while the game is played, for `minigame_frames`. */
    private class FrameStats {
        var count = 0
            private set
        var totalS = 0f
            private set
        var maxDtS = 0f
            private set

        fun add(dt: Float) {
            if (dt <= 0f) return
            count++
            totalS += dt
            if (dt > maxDtS) maxDtS = dt
        }
    }

    private companion object {
        const val NONE = "-"
        const val NO_POSE = "no_pose"
        const val REASON_DBG = "dbg"
        const val REASON_HITS = "hits"
        const val REASON_BURNS = "burns"
        const val HITS_FILE = "file"
        const val HITS_DEFAULT = "default"

        fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun fmt(v: Vec3): String = String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)
    }
}

/** DBG `minigame_input`'s argument: `rack`, `wind:<turns>`, `hold:on|off`, `aim:<yaw>,<pitch>`, `tiller:<dx>,<dy>`, `fire`. */
object MinigameInputs {
    fun parse(arg: String): BallistaInput? {
        val (name, value) = arg.trim().lowercase(Locale.US).split(':', limit = 2).let { it[0] to it.getOrNull(1) }
        return when (name) {
            "rack" -> BallistaInput.Rack
            "fire" -> BallistaInput.Trigger
            "wind" -> value?.toFloatOrNull()?.let { BallistaInput.Crank(it) }
            "hold" ->
                when (value) {
                    "on" -> BallistaInput.Hold(true)
                    "off" -> BallistaInput.Hold(false)
                    else -> null
                }
            "aim" -> pair(value)?.let { (yaw, pitch) -> BallistaInput.SetAim(Aim(yaw, pitch)) }
            "tiller" -> pair(value)?.let { (dx, dy) -> BallistaInput.Tiller(dx, dy) }
            else -> null
        }
    }

    /** `minigame_rukul`'s argument: `left|middle|right` (a glide there), `attack`, `hold` or `go`. */
    fun rukul(arg: String): BallistaInput? =
        when (arg.trim().lowercase(Locale.US)) {
            "left" -> BallistaInput.RukulTo(BallistaStaging.LEFT)
            "middle" -> BallistaInput.RukulTo(BallistaStaging.MIDDLE)
            "right" -> BallistaInput.RukulTo(BallistaStaging.RIGHT)
            "attack" -> BallistaInput.RukulAttack
            "hold" -> BallistaInput.RukulHold(true)
            "go" -> BallistaInput.RukulHold(false)
            else -> null
        }

    private fun pair(value: String?): Pair<Float, Float>? {
        val parts = value?.split(',') ?: return null
        if (parts.size != 2) return null
        val a = parts[0].toFloatOrNull() ?: return null
        val b = parts[1].toFloatOrNull() ?: return null
        return a to b
    }
}
