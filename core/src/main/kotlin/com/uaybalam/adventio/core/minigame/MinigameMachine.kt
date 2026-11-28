package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.creature.MinigameCreature
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunPhase

/** A scene's mini-game, from offer to pick (2026-11-23). */
enum class MinigamePhase {
    /** Not on offer: another scene, or something blocks it. */
    IDLE,
    OFFERED,

    /** Pressed: the window minimizes and the game's pieces stand in the room. */
    STARTING,
    RUNNING,

    /** Over or stopped: the window comes back, then a result becomes the scene's pick. */
    ENDING,

    /** Its result is the scene's pick, or the run moved on: not offered again this run. */
    DONE,

    /** The window couldn't be minimized: the scene's cards for the rest of the run. */
    FALLBACK,
}

/** Where the run stands for the game's scene. */
enum class GameMoment { NONE, PRESENT, CHOOSE }

/** The [GameMoment] of a scene's game (the app's MinigameDirector). */
object MinigameMoments {
    /**
     * The game of [scene] is on in that scene's PRESENT and CHOOSE, but not once its cards are dealt again after GUARD took
     * the fall for one (2026-11-28): only a card can be picked then, so a game that finishes loading isn't offered.
     */
    fun of(
        phase: RunPhase,
        scene: Int,
    ): GameMoment =
        when {
            phase is RunPhase.Present && phase.scene == scene -> GameMoment.PRESENT
            phase is RunPhase.Choose && phase.scene == scene && !phase.again -> GameMoment.CHOOSE
            else -> GameMoment.NONE
        }
}

/**
 * The run as the game needs it: the [moment] in the game's scene, whether the run is [paused], and what [blocked] it
 * (MinigameMachine.BLOCK_*), or null when it can be played.
 */
data class MinigameContext(val moment: GameMoment = GameMoment.NONE, val paused: Boolean = false, val blocked: String? = null)

/**
 * The game's lifecycle state. [minimized]: the window's minimize was answered (it's [windowHidden] unless DBG skipped
 * it). [placed]: its pieces stand in the room. [restoring]: the window was asked back and the game waits for it.
 * [userPaused]: the player brought the window back by hand, so the run was paused (USER). [roomPaused]: the room went to
 * the background while the window was hidden, so the run was paused (SYSTEM). [attempt] numbers the starts, so a late
 * timer is ignored.
 */
data class MinigameLife(
    val phase: MinigamePhase = MinigamePhase.IDLE,
    val context: MinigameContext = MinigameContext(),
    val result: MinigameResult? = null,
    val minimized: Boolean = false,
    val windowHidden: Boolean = false,
    val placed: Boolean = false,
    val restoring: Boolean = false,
    val userPaused: Boolean = false,
    val roomPaused: Boolean = false,
    val attempt: Int = 0,
    val startedAtMs: Long = 0L,
    val endReason: String? = null,
) {
    /** What the console shows in place of the cards, or null for the cards. */
    val status: MinigameStatus?
        get() =
            when (phase) {
                MinigamePhase.OFFERED -> MinigameStatus.OFFERED
                MinigamePhase.STARTING -> MinigameStatus.PREPARING
                MinigamePhase.RUNNING -> MinigameStatus.RUNNING
                MinigamePhase.ENDING -> MinigameStatus.ENDING
                else -> null
            }

    /** What the game did with the run's creature: playing him, felled, or survived (for the rest of the run). */
    val creature: MinigameCreature
        get() =
            when {
                result == MinigameResult.WIN -> MinigameCreature.FELLED
                result == MinigameResult.LOSE -> MinigameCreature.SURVIVED
                phase == MinigamePhase.STARTING || phase == MinigamePhase.RUNNING -> MinigameCreature.RUNNING
                else -> MinigameCreature.NONE
            }

    /** The theater window's lifecycle is the game's now: it's hiding the window, has hidden it, or is bringing it back. */
    val ownsWindow: Boolean get() = windowHidden || restoring || phase == MinigamePhase.STARTING

    /** The game's clock runs: it's being played and the run isn't paused. */
    val playing: Boolean get() = phase == MinigamePhase.RUNNING && !context.paused

    /** What the run and the window show of it. */
    val view: MinigameView get() = MinigameView(status, creature, holdsWindow = windowHidden || restoring, result = result)
}

/**
 * What the run shows of its mini-game: the console's [status] (null: the cards), what it did with the creature, and
 * whether it [holdsWindow] (hidden, or coming back): the hidden screen's clip waits, the room's props hold still, and while
 * it's being played the narration waits too. [result]: how it ended, until the run's next run (its pick follows it).
 * [readying] (the gate's, 2026-11-25): the PREPARING shown is "Readying the gate…" while nothing has started (a room still
 * opening, models still loading), so the narration goes on.
 */
data class MinigameView(
    val status: MinigameStatus? = null,
    val creature: MinigameCreature = MinigameCreature.NONE,
    val holdsWindow: Boolean = false,
    val result: MinigameResult? = null,
    val readying: Boolean = false,
) {
    val holdsNarration: Boolean
        get() = !readying && (status == MinigameStatus.PREPARING || status == MinigameStatus.RUNNING || status == MinigameStatus.ENDING)
}

sealed interface MinigameInput {
    /** The run's moment, its pause and what blocks the game, after every run step and whenever they change. */
    data class Context(val context: MinigameContext) : MinigameInput

    /** "Man the ballista" (or DBG `minigame start`). */
    data object Start : MinigameInput

    /** The window's minimize answered: [ok] (null: no window), and whether it's [hidden] (DBG may skip hiding it). */
    data class Minimized(val ok: Boolean?, val hidden: Boolean) : MinigameInput

    /** The game's pieces stand in the room. */
    data object Placed : MinigameInput

    /** The game is over (or DBG `minigame win|lose`), for [reason]. */
    data class Ended(val result: MinigameResult, val reason: String) : MinigameInput

    /** Ends the game without a result (DBG `minigame stop`, an exit, the run moving on, the room going away). */
    data class Stop(val reason: String) : MinigameInput

    /** The window's restore answered: [ok] (null: no window). */
    data class Restored(val ok: Boolean?) : MinigameInput

    /** The theater window's lifecycle: ON_START ([foreground]) or ON_STOP. */
    data class Window(val foreground: Boolean) : MinigameInput

    /** The room Stage's lifecycle: ON_START ([foreground]) or ON_STOP. */
    data class Room(val foreground: Boolean) : MinigameInput

    /** The wait for the window to come back, of start [attempt], ran out. */
    data class RestoreExpired(val attempt: Int) : MinigameInput
}

sealed interface MinigameEffect {
    data object MinimizeWindow : MinigameEffect

    data object RestoreWindow : MinigameEffect

    /** Stand the game's pieces in the room; [MinigameInput.Placed] comes back. */
    data object Place : MinigameEffect

    /** Start the game's clock and Rukul's part in it. */
    data object Begin : MinigameEffect

    /** Stop the game's clock. */
    data object Halt : MinigameEffect

    /** Fade the game's pieces out. */
    data object Remove : MinigameEffect

    /** The result becomes the scene's pick (`by=minigame`). */
    data class Pick(val result: MinigameResult) : MinigameEffect

    data class PauseRun(val reason: PauseReason) : MinigameEffect

    data class ResumeRun(val reason: PauseReason) : MinigameEffect

    /** Start the wait for the window: [MinigameInput.RestoreExpired] comes back if it runs out. */
    data class ExpireRestore(val attempt: Int) : MinigameEffect

    data class Log(val evt: Evt) : MinigameEffect
}

/** A step: the new state, what to do, and whether a lifecycle event was the game's ([handled]) or the app's as usual. */
data class MinigameStep(val state: MinigameLife, val effects: List<MinigameEffect>, val handled: Boolean = true)

/**
 * A scene's mini-game lifecycle (2026-11-23), a pure reducer like the room's: offered while the run is at the game's scene
 * and nothing blocks it; pressed, it minimizes the window (PICO allows that only while a Stage is open) and stands its
 * pieces, then runs; over, it brings the window back before its result becomes the scene's pick. Every way out brings the
 * window back first. While it hides the window, the window's ON_STOP and ON_START are expected (not the run's pause), a
 * window the player brings back by hand pauses the run (USER) until they resume it, and the room going to the background
 * pauses it (SYSTEM).
 */
object MinigameMachine {
    const val BLOCK_NO_ROOM = "no_room"
    const val BLOCK_LOADING = "loading"
    const val BLOCK_REDUCE_MOTION = "reduce_motion"
    const val BLOCK_DISABLED = "disabled"

    const val STOP_USER = "user"
    const val STOP_RUN_MOVED = "run_moved"
    const val STOP_EXIT = "exit"
    const val STOP_MINIMIZE_FAILED = "minimize_failed"

    fun reduce(
        state: MinigameLife,
        input: MinigameInput,
        nowMs: Long,
    ): MinigameStep {
        val step = Reducer(state, nowMs)
        step.handle(input)
        return MinigameStep(step.state, step.effects, step.handled)
    }

    internal fun log(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): MinigameEffect = MinigameEffect.Log(Evt(name, *fields))
}

private class Reducer(var state: MinigameLife, private val now: Long) {
    val effects = mutableListOf<MinigameEffect>()
    var handled = true

    fun handle(input: MinigameInput) {
        when (input) {
            is MinigameInput.Context -> context(input.context)
            MinigameInput.Start -> start()
            is MinigameInput.Minimized -> minimized(input.ok, input.hidden)
            MinigameInput.Placed -> placed()
            is MinigameInput.Ended -> ended(input.result, input.reason)
            is MinigameInput.Stop -> stop(input.reason)
            is MinigameInput.Restored -> restored(input.ok)
            is MinigameInput.Window -> window(input.foreground)
            is MinigameInput.Room -> room(input.foreground)
            is MinigameInput.RestoreExpired ->
                if (state.restoring && input.attempt == state.attempt) {
                    effects += log("minigame_window", "action" to "restore_wait", "result" to "expired")
                    state = state.copy(restoring = false, windowHidden = false)
                    settle()
                }
        }
    }

    private fun context(next: MinigameContext) {
        val before = state.context
        state = state.copy(context = next)
        when (state.phase) {
            MinigamePhase.IDLE -> offer(announceBlock = before.moment == GameMoment.NONE || before.blocked != next.blocked)
            MinigamePhase.OFFERED ->
                when {
                    next.moment == GameMoment.NONE -> to(MinigamePhase.IDLE, "left_scene")
                    next.blocked != null -> {
                        to(MinigamePhase.IDLE, next.blocked)
                        effects += offerLog(false, next.blocked)
                    }
                }
            MinigamePhase.STARTING, MinigamePhase.RUNNING ->
                when {
                    next.moment != GameMoment.CHOOSE -> stop(MinigameMachine.STOP_RUN_MOVED)
                    next.blocked != null -> stop(next.blocked)
                    // The player resumed the run after bringing the window back by hand: back to the ballista.
                    before.paused && !next.paused && state.userPaused && state.phase == MinigamePhase.RUNNING -> {
                        state = state.copy(userPaused = false)
                        effects += MinigameEffect.MinimizeWindow
                    }
                }
            MinigamePhase.ENDING -> settle()
            MinigamePhase.DONE, MinigamePhase.FALLBACK -> Unit
        }
    }

    /** IDLE: on offer once the run is at the game's scene and nothing blocks it; a new block is logged once. */
    private fun offer(announceBlock: Boolean) {
        val c = state.context
        if (state.phase != MinigamePhase.IDLE || c.moment == GameMoment.NONE) return
        val blocked = c.blocked
        if (blocked == null) {
            to(MinigamePhase.OFFERED, "offer")
            effects += offerLog(true, null)
        } else if (announceBlock) {
            effects += offerLog(false, blocked)
        }
    }

    private fun start() {
        val c = state.context
        val refusal =
            when {
                state.phase != MinigamePhase.OFFERED -> "not_offered"
                c.moment != GameMoment.CHOOSE -> "not_choosing"
                c.paused -> "paused"
                else -> null
            }
        if (refusal != null) {
            effects += MinigameMachine.log("minigame_rejected", "action" to "start", "reason" to refusal, "phase" to state.phase.name.lowercase())
            return
        }
        state =
            state.copy(
                phase = MinigamePhase.STARTING,
                result = null,
                minimized = false,
                windowHidden = false,
                placed = false,
                restoring = false,
                userPaused = false,
                attempt = state.attempt + 1,
                startedAtMs = now,
                endReason = null,
            )
        effects += stateLog(MinigamePhase.OFFERED, MinigamePhase.STARTING, "start")
        effects += MinigameEffect.MinimizeWindow
        effects += MinigameEffect.Place
    }

    private fun minimized(
        ok: Boolean?,
        hidden: Boolean,
    ) {
        effects += MinigameMachine.log("minigame_window", "action" to "minimize", "ok" to ok, "hidden" to hidden, "phase" to state.phase.name.lowercase())
        when (state.phase) {
            MinigamePhase.STARTING ->
                if (ok == true) {
                    state = state.copy(minimized = true, windowHidden = hidden)
                    run()
                } else {
                    // The cards come back for the rest of the run.
                    effects += MinigameEffect.Remove
                    effects += MinigameMachine.log("minigame_fallback", "reason" to if (ok == null) "no_window" else MinigameMachine.STOP_MINIMIZE_FAILED)
                    to(MinigamePhase.FALLBACK, MinigameMachine.STOP_MINIMIZE_FAILED)
                }
            MinigamePhase.RUNNING ->
                if (ok == true) {
                    state = state.copy(windowHidden = hidden)
                } else {
                    effects += MinigameMachine.log("minigame_fallback", "reason" to MinigameMachine.STOP_MINIMIZE_FAILED)
                    stop(MinigameMachine.STOP_MINIMIZE_FAILED)
                }
            else -> Unit
        }
    }

    private fun placed() {
        if (state.phase != MinigamePhase.STARTING) return
        state = state.copy(placed = true)
        run()
    }

    /** STARTING to RUNNING once the window is out of the way and the pieces stand. */
    private fun run() {
        if (state.phase != MinigamePhase.STARTING || !state.minimized || !state.placed) return
        to(MinigamePhase.RUNNING, "ready")
        effects += MinigameEffect.Begin
    }

    private fun ended(
        result: MinigameResult,
        why: String,
    ) {
        if (state.phase != MinigamePhase.RUNNING && state.phase != MinigamePhase.STARTING) {
            effects += MinigameMachine.log("minigame_rejected", "action" to "end", "reason" to "not_running", "phase" to state.phase.name.lowercase())
            return
        }
        effects += MinigameMachine.log("minigame_end", "result" to result.name.lowercase(), "reason" to why, "ms" to now - state.startedAtMs)
        state = state.copy(result = result, endReason = why)
        leave(why, releaseRoomPause = false)
    }

    private fun stop(why: String) {
        when (state.phase) {
            MinigamePhase.OFFERED -> to(MinigamePhase.IDLE, why)
            MinigamePhase.STARTING, MinigamePhase.RUNNING -> {
                effects += MinigameMachine.log("minigame_end", "result" to "none", "reason" to why, "ms" to now - state.startedAtMs)
                state = state.copy(result = null, endReason = why)
                leave(why, releaseRoomPause = true)
            }
            // Out while the window comes back: the pick (if any) is dropped.
            MinigamePhase.ENDING -> {
                state = state.copy(result = null, endReason = why)
                settle()
            }
            else -> Unit
        }
    }

    /** Out of the game: its clock stops, its pieces fade, and the window comes back first if it was hidden. */
    private fun leave(
        why: String,
        releaseRoomPause: Boolean,
    ) {
        effects += MinigameEffect.Halt
        effects += MinigameEffect.Remove
        if (releaseRoomPause && state.roomPaused) {
            state = state.copy(roomPaused = false)
            effects += MinigameEffect.ResumeRun(PauseReason.SYSTEM)
        }
        to(MinigamePhase.ENDING, why)
        if (state.windowHidden) {
            state = state.copy(restoring = true)
            effects += MinigameEffect.RestoreWindow
            effects += MinigameEffect.ExpireRestore(state.attempt)
        }
        settle()
    }

    private fun restored(ok: Boolean?) {
        effects += MinigameMachine.log("minigame_window", "action" to "restore", "ok" to ok, "phase" to state.phase.name.lowercase())
        if (ok != true && state.restoring) {
            // It won't come back by itself: go on without waiting.
            state = state.copy(restoring = false, windowHidden = false)
            settle()
        }
    }

    /**
     * ENDING, once the window is back: the result becomes the scene's pick when the run waits on it, unpaused; without a
     * result the game goes back on offer (or to the cards, after a failed minimize).
     */
    private fun settle() {
        if (state.phase != MinigamePhase.ENDING || state.restoring) return
        val result = state.result
        val c = state.context
        when {
            result == null ->
                if (state.endReason == MinigameMachine.STOP_MINIMIZE_FAILED) {
                    to(MinigamePhase.FALLBACK, MinigameMachine.STOP_MINIMIZE_FAILED)
                } else {
                    to(MinigamePhase.IDLE, state.endReason)
                    offer(announceBlock = true)
                }
            c.moment != GameMoment.CHOOSE -> {
                // The run moved on another way (a DBG pick): the game's result is no one's pick.
                state = state.copy(result = null)
                to(MinigamePhase.DONE, MinigameMachine.STOP_RUN_MOVED)
            }
            c.paused -> Unit
            else -> {
                to(MinigamePhase.DONE, "pick")
                effects += MinigameEffect.Pick(result)
            }
        }
    }

    private fun window(foreground: Boolean) {
        val s = state
        if (!foreground) {
            if (s.ownsWindow) {
                effects += lifecycle("theater", "stop", "expected")
            } else {
                handled = false
            }
            return
        }
        when {
            s.restoring -> {
                effects += lifecycle("theater", "start", "restored")
                state = s.copy(restoring = false, windowHidden = false)
                settle()
            }
            s.windowHidden && (s.phase == MinigamePhase.STARTING || s.phase == MinigamePhase.RUNNING) -> {
                // The player brought the window back by hand: the run waits for them (the console says where the game is).
                effects += lifecycle("theater", "start", "user_restore")
                state = s.copy(windowHidden = false, userPaused = true)
                effects += MinigameEffect.PauseRun(PauseReason.USER)
            }
            else -> handled = false
        }
    }

    private fun room(foreground: Boolean) {
        val s = state
        val ours = s.windowHidden && (s.phase == MinigamePhase.STARTING || s.phase == MinigamePhase.RUNNING || s.phase == MinigamePhase.ENDING)
        when {
            !foreground && ours && !s.roomPaused -> {
                effects += lifecycle("room", "stop", "pause")
                state = s.copy(roomPaused = true)
                effects += MinigameEffect.PauseRun(PauseReason.SYSTEM)
            }
            foreground && s.roomPaused -> {
                effects += lifecycle("room", "start", "resume")
                state = s.copy(roomPaused = false)
                effects += MinigameEffect.ResumeRun(PauseReason.SYSTEM)
            }
            else -> handled = false
        }
    }

    /** A phase change, logged as it happens (one input can make several: ENDING to IDLE to OFFERED). */
    private fun to(
        phase: MinigamePhase,
        why: String?,
    ) {
        if (state.phase == phase) return
        effects += stateLog(state.phase, phase, why)
        state = state.copy(phase = phase)
    }

    private fun stateLog(
        from: MinigamePhase,
        to: MinigamePhase,
        why: String?,
    ): MinigameEffect = MinigameMachine.log("minigame_state", "from" to from.name.lowercase(), "to" to to.name.lowercase(), "reason" to why, "attempt" to state.attempt)

    private fun offerLog(
        offered: Boolean,
        blocked: String?,
    ): MinigameEffect = MinigameMachine.log("minigame_offer", "offered" to offered, "reason" to blocked, "moment" to state.context.moment.name.lowercase())

    private fun lifecycle(
        container: String,
        event: String,
        action: String,
    ): MinigameEffect = MinigameMachine.log("minigame_lifecycle", "container" to container, "event" to event, "action" to action, "phase" to state.phase.name.lowercase())

    private fun log(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): MinigameEffect = MinigameMachine.log(name, *fields)
}
