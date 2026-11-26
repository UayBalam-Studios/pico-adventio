package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.floor

/** The player's inputs: from the gestures on the gate's parts and the keys, and DBG `gate_input`. */
sealed interface GateInput {
    val label: String

    /** The windlass or the crank held ([on]) or let go: held, it turns while its step is the one to do. */
    data class Hold(val part: GatePart, val on: Boolean) : GateInput {
        override val label = "hold_${part.label}"
    }

    /** A pinch on a part: the top bolt, a padlock or a floor bolt does its step. */
    data class Pinch(val part: GatePart) : GateInput {
        override val label = "pinch_${part.label}"
    }

    /** A key picked from the tray. */
    data class PickKey(val key: KeySymbol) : GateInput {
        override val label = "key_${key.label}"
    }

    /** DBG `gate_input wind:<turns>|crank:<turns>`: the windlass or the crank turned on by [turns] at once. */
    data class Turn(val part: GatePart, val turns: Float) : GateInput {
        override val label = "turn_${part.label}"
    }
}

/** The motions the gate plays, each [seconds] long on the game's clock; while one plays the gate is busy. */
enum class GateMotion(val seconds: Float) {
    /** The leaves bang shut after the last wind. */
    SHUT(GateConfigCore.SHUT_S),

    /** The drawbar clunks home after the last turn of the crank. */
    BAR_HOME(GateConfigCore.BAR_HOME_S),
    SLIDE_BOLT(GateConfigCore.BOLT_SLIDE_S),

    /** A padlock lifts, its hasp swings shut under it, and it settles (then the tray opens). */
    CLOSE_HASP(GateConfigCore.LOCK_LIFT_S + GateConfigCore.HASP_CLOSE_S + GateConfigCore.LOCK_LOWER_S),

    /** The keys rise into the tray. */
    TRAY_IN(GateConfigCore.TRAY_KEY_S + (KeySymbol.entries.size - 1) * GateConfigCore.TRAY_STAGGER_S),
    WRONG_KEY(GateConfigCore.WRONG_KEY_S),

    /** The right key flies to the keyhole, goes in, turns, latches the lock, turns back and pulls out as it fades. */
    INSERT_KEY(
        GateConfigCore.KEY_FLY_S + GateConfigCore.KEY_IN_S + GateConfigCore.KEY_TURN_S + GateConfigCore.LATCH_S + GateConfigCore.LATCH_HOLD_S +
            GateConfigCore.KEY_BACK_S + GateConfigCore.KEY_OUT_S,
    ),

    /** A floor bolt lifts, turns back, drops into its socket and bounces. */
    DROP_BOLT(GateConfigCore.FLOOR_LIFT_S + GateConfigCore.FLOOR_TURN_S + GateConfigCore.FLOOR_DROP_S + GateConfigCore.FLOOR_BOUNCE_S),

    /** Time out: the leaves burst open. */
    BREACH(GateConfigCore.BREACH_S),
    ;

    companion object {
        /** INSERT_KEY's moments: the key in (a click), the lock latched. */
        const val KEY_CLICK_S = GateConfigCore.KEY_FLY_S + GateConfigCore.KEY_IN_S
        const val KEY_LATCH_S = KEY_CLICK_S + GateConfigCore.KEY_TURN_S + GateConfigCore.LATCH_S

        /** CLOSE_HASP's moment: the hasp home. */
        const val HASP_HOME_S = GateConfigCore.LOCK_LIFT_S + GateConfigCore.HASP_CLOSE_S

        /** DROP_BOLT's moment: the rod in its socket. */
        const val BOLT_HOME_S = GateConfigCore.FLOOR_LIFT_S + GateConfigCore.FLOOR_TURN_S + GateConfigCore.FLOOR_DROP_S
    }
}

/** A motion playing: on [part] (and with [key], for the keys' motions), from [atS] on the game's clock. */
data class GateAction(val motion: GateMotion, val part: GatePart?, val atS: Float, val key: KeySymbol? = null) {
    val endsAtS: Float get() = atS + motion.seconds
}

/** The key tray, open for [lock]'s padlock since [openedAtS]: its keys left to right, and the one picked (flying to the lock). */
data class KeyTray(val lock: GatePart, val order: List<KeySymbol>, val openedAtS: Float, val picked: KeySymbol? = null)

/** What happened in a frame, for the app's views, sounds, HUD and logs. */
sealed interface GateEvent {
    /** A ratchet click of the windlass or the crank: [ticks] in its step so far. */
    data class Tick(val part: GatePart, val ticks: Int) : GateEvent

    /** The leaves banged shut. */
    data object Shut : GateEvent

    /** Iron home: the drawbar, the top bolt, a hasp or a floor bolt's rod. */
    data class Clunk(val part: GatePart) : GateEvent

    /** A small click: the top bolt starting, a key going in, a floor bolt lifting. */
    data class Click(val part: GatePart) : GateEvent

    /** A padlock's shackle snapped shut. */
    data class Latch(val lock: GatePart) : GateEvent

    data class TrayOpened(val lock: GatePart, val order: List<KeySymbol>) : GateEvent

    /** A wrong key: the time it cost is gone, [leftS] remains. */
    data class WrongKey(val key: KeySymbol, val lock: GatePart, val leftS: Float) : GateEvent

    data class KeyLocked(val key: KeySymbol, val lock: GatePart) : GateEvent

    /** A floor bolt dropped home: [set] of the two so far. */
    data class BoltDropped(val part: GatePart, val set: Int) : GateEvent

    data class StepDone(val step: GateStep, val atS: Float, val leftS: Float) : GateEvent

    /**
     * An input that didn't apply, and why: `not_yet` (a later step's part), `done` (an earlier one's), `busy` (a motion
     * playing), `hold` (a part turned by holding), `tray` (pick a key first), `no_tray`, `over`.
     */
    data class Rejected(val input: String, val reason: String, val part: GatePart?) : GateEvent

    data class Over(val result: MinigameResult, val atS: Float, val leftS: Float) : GateEvent
}

/**
 * The game's whole state, immutable, on its own clock [timeS] (it stops while the run is paused). [leftS] is the countdown;
 * [stepIndex] the step to do (GateStep.entries.size once barred) and [progress] a spin step's share turned; [holding] the
 * part held; [motion] the motion playing; [tray] the key tray while open; [floorSet] the floor bolts dropped. After the
 * [result] (at [endedAtS]) the clock goes on, for the last motions and the end's hold. [breachFrom] is how open the leaves
 * stood when the gate fell. [rules] are the ones it started with.
 */
data class GateState(
    val timeS: Float = 0f,
    val leftS: Float = GateConfigCore.TIME_S,
    val stepIndex: Int = 0,
    val progress: Float = 0f,
    val holding: GatePart? = null,
    val motion: GateAction? = null,
    val tray: KeyTray? = null,
    val floorSet: Set<GatePart> = emptySet(),
    val wrongKeys: Int = 0,
    val result: MinigameResult? = null,
    val endedAtS: Float? = null,
    val breachFrom: Float = 1f,
    val rngState: Long,
    val rngDraws: Int,
    val rules: GateRules = GateRules.DEFAULT,
) {
    /** The step to do, or null once the gate is barred. */
    val step: GateStep? get() = GateStep.entries.getOrNull(stepIndex)

    val busy: Boolean get() = motion != null

    /** How far the windlass has wound the leaves shut, and the crank driven the drawbar across: 0 to 1. */
    val wound: Float get() = spun(GateStep.WIND)
    val cranked: Float get() = spun(GateStep.CRANK)

    /** The parts to use now (their beacons show): none while the tray is open, a motion plays or it's over. */
    val targets: List<GatePart>
        get() {
            val s = step ?: return emptyList()
            if (result != null || tray != null || motion != null) return emptyList()
            return s.parts.filterNot { it in floorSet }
        }

    private fun spun(spin: GateStep): Float =
        when {
            stepIndex > spin.ordinal -> 1f
            stepIndex == spin.ordinal -> progress
            else -> 0f
        }
}

data class GateFrame(val state: GateState, val events: List<GateEvent>)

/**
 * The rules a game is played by: the countdown, a wrong key's cost, and how many turns the windlass and the crank take
 * and how fast holding turns them. GateConfigCore's by default; DBG `gate_tune` changes them for the next game
 * (GateTuning, phase 3), and a game keeps the rules it started with ([GateState.rules]).
 */
data class GateRules(
    val timeS: Float = GateConfigCore.TIME_S,
    val wrongKeyPenaltyS: Float = GateConfigCore.WRONG_KEY_PENALTY_S,
    val windTurns: Float = GateConfigCore.WIND_TURNS,
    val crankTurns: Float = GateConfigCore.CRANK_TURNS,
    val windTurnsPerS: Float = GateConfigCore.WIND_TURNS_PER_S,
    val crankTurnsPerS: Float = GateConfigCore.CRANK_TURNS_PER_S,
) {
    /** How many turns a spin step takes, and how fast holding turns it. */
    fun turns(step: GateStep): Float = if (step == GateStep.WIND) windTurns else crankTurns

    fun turnsPerS(step: GateStep): Float = if (step == GateStep.WIND) windTurnsPerS else crankTurnsPerS

    companion object {
        val DEFAULT = GateRules()
    }
}

/**
 * Gatehouse Lockdown (2026-11-25), a pure step function: `step(state, inputs, dt) -> (state, events)`. Inputs apply at the
 * frame's start, then time runs on: the countdown, the part being turned, and the motion playing, each event at its own
 * moment (a motion that ends, a spin that's full, the time running out), in order. The six steps in order bar the gate
 * (WIN); the countdown running out, wrong keys included, lets it fall (LOSE). Its random numbers (the tray's order) are
 * its own, seeded from the run's seed, so the same run lays the same trays.
 */
object GateGame {
    /** A new game by [rules] (its countdown full), its random numbers seeded from the run's [seed]. */
    fun start(
        seed: Long,
        rules: GateRules = GateRules.DEFAULT,
    ): GateState {
        val rng = Rng.seeded(seed xor GateConfigCore.SEED_SALT)
        return GateState(leftS = rules.timeS, rngState = rng.state, rngDraws = rng.draws, rules = rules)
    }

    /** [dtS] is clamped to MAX_FRAME_S. Once over, only the clock moves (no inputs, no events). */
    fun step(
        state: GateState,
        inputs: List<GateInput>,
        dtS: Float,
    ): GateFrame {
        val h = dtS.coerceIn(0f, GateConfigCore.MAX_FRAME_S)
        if (state.result != null) return GateFrame(state.copy(timeS = state.timeS + h), emptyList())
        val run = GateStepper(state)
        inputs.forEach(run::apply)
        run.advance(h)
        return GateFrame(run.state, run.events)
    }

    /** The ratchet clicks a spin step has made at [progress], by [rules]. */
    fun ticks(
        step: GateStep,
        progress: Float,
        rules: GateRules = GateRules.DEFAULT,
    ): Int = floor(progress * rules.turns(step) * GateConfigCore.TICKS_PER_TURN + TICK_EPSILON).toInt()

    /** Float sums land a hair under a whole click; this keeps 2.0 turns at 24 clicks. */
    private const val TICK_EPSILON = 1e-4f
}

private class GateStepper(var state: GateState) {
    val events = mutableListOf<GateEvent>()
    private val rng = Rng.restore(state.rngState, state.rngDraws)

    fun apply(input: GateInput) {
        val s = state
        val step = s.step
        when (input) {
            is GateInput.Hold ->
                when {
                    !input.on -> if (s.holding == input.part) state = s.copy(holding = null)
                    step == null -> reject(input, "over", input.part)
                    input.part !in step.parts -> reject(input, order(input.part), input.part)
                    !step.spin -> reject(input, "pinch", input.part)
                    s.busy -> reject(input, "busy", input.part)
                    else -> state = s.copy(holding = input.part)
                }
            is GateInput.Pinch ->
                when {
                    step == null -> reject(input, "over", input.part)
                    s.tray != null -> reject(input, "tray", input.part)
                    input.part in s.floorSet -> reject(input, "done", input.part)
                    input.part !in step.parts -> reject(input, order(input.part), input.part)
                    step.spin -> reject(input, "hold", input.part)
                    s.busy -> reject(input, "busy", input.part)
                    step == GateStep.TOP_BOLT -> begin(GateMotion.SLIDE_BOLT, input.part, s.timeS)
                    step == GateStep.PAD_UPPER || step == GateStep.PAD_LOWER -> begin(GateMotion.CLOSE_HASP, input.part, s.timeS)
                    else -> begin(GateMotion.DROP_BOLT, input.part, s.timeS)
                }
            is GateInput.PickKey -> pick(input)
            is GateInput.Turn ->
                when {
                    step == null || !step.spin || input.part !in step.parts -> reject(input, if (step == null) "over" else order(input.part), input.part)
                    s.busy -> reject(input, "busy", input.part)
                    else -> {
                        turn(step, input.turns / s.rules.turns(step))
                        if (state.progress >= 1f) spun(state.timeS)
                    }
                }
        }
        save()
    }

    private fun pick(input: GateInput.PickKey) {
        val s = state
        val tray = s.tray
        when {
            tray == null -> reject(input, "no_tray", null)
            s.busy -> reject(input, "busy", tray.lock)
            input.key == GateKeys.of(tray.lock) -> {
                state = s.copy(tray = tray.copy(picked = input.key))
                begin(GateMotion.INSERT_KEY, tray.lock, s.timeS, input.key)
            }
            else -> {
                val left = (s.leftS - s.rules.wrongKeyPenaltyS).coerceAtLeast(0f)
                state = s.copy(leftS = left, wrongKeys = s.wrongKeys + 1)
                events += GateEvent.WrongKey(input.key, tray.lock, left)
                begin(GateMotion.WRONG_KEY, tray.lock, s.timeS, input.key)
                if (left <= 0f) lost(s.timeS)
            }
        }
    }

    /** Time runs on by [h]: every event at its own moment, in order, until the frame's end (or the result). */
    fun advance(h: Float) {
        val stop = state.timeS + h
        var t = state.timeS
        while (state.result == null) {
            val lose = t + state.leftS
            val motionEnd = state.motion?.endsAtS
            val spinEnd = spinEndAt(t)
            val next = minOf(stop, lose, motionEnd ?: Float.MAX_VALUE, spinEnd ?: Float.MAX_VALUE)
            run(t, next)
            t = next
            when {
                motionEnd != null && t >= motionEnd -> finish(requireNotNull(state.motion), t)
                spinEnd != null && t >= spinEnd -> spun(t)
                t >= lose -> lost(t)
                else -> break
            }
        }
        state = state.copy(timeS = stop)
        save()
    }

    /** From [t0] to [t1]: the countdown, the part being turned and its clicks, the motion's moments. */
    private fun run(
        t0: Float,
        t1: Float,
    ) {
        val dt = t1 - t0
        if (dt <= 0f) return
        state = state.copy(leftS = (state.leftS - dt).coerceAtLeast(0f))
        val step = state.step
        if (step != null && step.spin && state.holding in step.parts && state.motion == null) {
            turn(step, dt * state.rules.turnsPerS(step) / state.rules.turns(step))
        }
        val motion = state.motion ?: return
        val a = t0 - motion.atS
        val b = t1 - motion.atS
        fun crossed(at: Float) = at > a && at <= b
        val part = motion.part ?: return
        when (motion.motion) {
            GateMotion.CLOSE_HASP -> if (crossed(GateMotion.HASP_HOME_S)) events += GateEvent.Clunk(part)
            GateMotion.INSERT_KEY -> {
                if (crossed(GateMotion.KEY_CLICK_S)) events += GateEvent.Click(part)
                if (crossed(GateMotion.KEY_LATCH_S)) events += GateEvent.Latch(part)
            }
            GateMotion.DROP_BOLT -> if (crossed(GateMotion.BOLT_HOME_S)) events += GateEvent.Clunk(part)
            else -> Unit
        }
    }

    /** A spin step turned on by [share] of its whole (up to full), with a click for every one it passes. */
    private fun turn(
        step: GateStep,
        share: Float,
    ) {
        if (share <= 0f) return
        val before = state.progress
        val after = (before + share).coerceAtMost(1f)
        state = state.copy(progress = after)
        val part = step.parts.first()
        for (tick in GateGame.ticks(step, before, state.rules) + 1..GateGame.ticks(step, after, state.rules)) events += GateEvent.Tick(part, tick)
    }

    /** When the part held fills its step, at the speed it turns; null while nothing turns. */
    private fun spinEndAt(t: Float): Float? {
        val s = state
        val step = s.step ?: return null
        if (!step.spin || s.holding !in step.parts || s.motion != null) return null
        return t + (1f - s.progress) * s.rules.turns(step) / s.rules.turnsPerS(step)
    }

    /** A spin step is full: the hold lets go, and the leaves bang shut or the drawbar clunks home. */
    private fun spun(at: Float) {
        val step = state.step ?: return
        state = state.copy(progress = 1f, holding = null)
        begin(if (step == GateStep.WIND) GateMotion.SHUT else GateMotion.BAR_HOME, step.parts.first(), at)
    }

    private fun begin(
        motion: GateMotion,
        part: GatePart?,
        at: Float,
        key: KeySymbol? = null,
    ) {
        state = state.copy(motion = GateAction(motion, part, at, key))
        when (motion) {
            GateMotion.SHUT -> events += GateEvent.Shut
            GateMotion.BAR_HOME -> part?.let { events += GateEvent.Clunk(it) }
            GateMotion.SLIDE_BOLT, GateMotion.DROP_BOLT -> part?.let { events += GateEvent.Click(it) }
            else -> Unit
        }
    }

    /** [action] has ended at [at]: what it leads to. */
    private fun finish(
        action: GateAction,
        at: Float,
    ) {
        val part = action.part
        when (action.motion) {
            GateMotion.SHUT, GateMotion.BAR_HOME -> stepDone(at)
            GateMotion.SLIDE_BOLT -> {
                part?.let { events += GateEvent.Clunk(it) }
                stepDone(at)
            }
            GateMotion.CLOSE_HASP -> {
                val lock = requireNotNull(part)
                val order = rng.shuffled(KeySymbol.entries)
                state = state.copy(tray = KeyTray(lock, order, at))
                events += GateEvent.TrayOpened(lock, order)
                begin(GateMotion.TRAY_IN, lock, at)
            }
            GateMotion.TRAY_IN, GateMotion.WRONG_KEY, GateMotion.BREACH -> state = state.copy(motion = null)
            GateMotion.INSERT_KEY -> {
                val lock = requireNotNull(part)
                state = state.copy(tray = null)
                events += GateEvent.KeyLocked(GateKeys.of(lock), lock)
                stepDone(at)
            }
            GateMotion.DROP_BOLT -> {
                val bolt = requireNotNull(part)
                val set = state.floorSet + bolt
                state = state.copy(floorSet = set, motion = null)
                events += GateEvent.BoltDropped(bolt, set.size)
                if (set.containsAll(GateStep.FLOOR.parts)) stepDone(at)
            }
        }
    }

    private fun stepDone(at: Float) {
        val s = state
        val step = s.step ?: return
        val next = s.stepIndex + 1
        state = s.copy(stepIndex = next, progress = 0f, holding = null, motion = null)
        events += GateEvent.StepDone(step, at, s.leftS)
        if (next >= GateStep.entries.size) {
            state = state.copy(result = MinigameResult.WIN, endedAtS = at)
            events += GateEvent.Over(MinigameResult.WIN, at, s.leftS)
        }
    }

    /** The countdown ran out at [at]: the gate falls, its leaves bursting open from where they stood. */
    private fun lost(at: Float) {
        val s = state
        val open = GatePoses.openness(s)
        state = s.copy(leftS = 0f, result = MinigameResult.LOSE, endedAtS = at, holding = null, tray = null, breachFrom = open, motion = GateAction(GateMotion.BREACH, null, at))
        events += GateEvent.Over(MinigameResult.LOSE, at, 0f)
    }

    /** `not_yet` for a part of a later step, `done` for one of an earlier step. */
    private fun order(part: GatePart): String = if (GateStep.of(part).ordinal < state.stepIndex) "done" else "not_yet"

    private fun reject(
        input: GateInput,
        reason: String,
        part: GatePart?,
    ) {
        events += GateEvent.Rejected(input.label, reason, part)
    }

    private fun save() {
        state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }
}
