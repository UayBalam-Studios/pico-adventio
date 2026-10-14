package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.log.Evt

/**
 * The run engine (FR-06–FR-10, FR-12), a pure reducer: `reduce(state, action) -> (state, effects)` with time
 * passed in. Actions that don't apply to the current phase are ignored and emit `run_ignored` (the app logs
 * it in debug builds only). While paused, only Resume and Exit apply.
 */
object RunEngine {
    fun reduce(state: RunState, action: RunAction): RunStep {
        val step = Reduction(state)
        when (action) {
            is RunAction.Start -> if (state.phase == RunPhase.Idle) step.start(action.nowMs) else step.ignore(action)
            is RunAction.Pause -> step.pause(action)
            is RunAction.Resume -> step.resume(action)
            is RunAction.Exit -> step.exit(action)
            is RunAction.Tick -> if (!state.paused && !state.finished) step.tick(action.nowMs)
            is RunAction.Continue -> step.guarded(action) { continueRun(action.nowMs) }
            is RunAction.Choose -> step.guarded(action) { choose(action.optionId, action.nowMs, byTimeout = false) }
            is RunAction.UseAbility -> step.guarded(action) { useAbility() }
        }
        return RunStep(step.state, step.effects)
    }

    /** The minimum time in a phase before Continue applies, or null when Continue never applies there. */
    fun minContinueMs(phase: RunPhase): Long? =
        when (phase) {
            RunPhase.Intro -> RunConfig.INTRO_MIN_MS
            RunPhase.Meeting, is RunPhase.Safe, is RunPhase.Rescue -> RunConfig.BEAT_MIN_MS
            RunPhase.Epilogue -> RunConfig.EPILOGUE_MIN_MS
            else -> null
        }
}

private class Reduction(var state: RunState) {
    val effects = mutableListOf<RunEffect>()
    private val run: String get() = state.setup.runId

    fun ignore(action: RunAction) = log("run_ignored", "action" to action.label, "phase" to state.phase.label)

    /** Runs [block] when the run is live and unpaused; an action it rejects (returns false) is ignored. */
    fun guarded(action: RunAction, block: Reduction.() -> Boolean) {
        if (state.paused || state.finished || state.phase == RunPhase.Idle || !block()) ignore(action)
    }

    fun start(now: Long) {
        val rng = Rng.seeded(state.setup.seed)
        val order = state.script.scenes.map { rng.shuffled(it.optionIds) }
        state = state.copy(order = order, startedAtMs = now, rngState = rng.state, rngDraws = rng.draws)
        log(
            "run_started",
            "run" to run,
            "story" to state.setup.storyId,
            "companion" to state.setup.companionId,
            "difficulty" to state.setup.difficulty.name,
            "seed" to state.setup.seed,
        )
        enter(RunPhase.Intro, now)
    }

    fun tick(now: Long) {
        val deadline = state.deadlineAtMs ?: return
        if (now < deadline) {
            effects += RunEffect.ScheduleTick(deadline)
            return
        }
        when (val phase = state.phase) {
            is RunPhase.Present -> enter(RunPhase.Choose(phase.scene), now)
            is RunPhase.Choose -> timeout(phase.scene, now)
            is RunPhase.Flip ->
                enter(
                    if (state.isLosing(phase.scene, phase.optionId)) RunPhase.Danger(phase.scene, phase.optionId) else RunPhase.Safe(phase.scene, phase.optionId),
                    now,
                )
            is RunPhase.Danger -> resolveDanger(phase, now)
            // Intro, Meeting, Safe, Rescue and Epilogue: Continue becomes allowed now; nothing else changes.
            else -> state = state.copy(deadlineAtMs = null)
        }
    }

    fun continueRun(now: Long): Boolean {
        val phase = state.phase
        val min = RunEngine.minContinueMs(phase) ?: return false
        if (now - state.phaseAtMs < min) return false
        when (phase) {
            RunPhase.Intro -> enter(RunPhase.Meeting, now)
            RunPhase.Meeting -> enter(RunPhase.Present(0), now)
            is RunPhase.Safe -> next(phase.scene, now)
            is RunPhase.Rescue -> next(phase.scene, now)
            RunPhase.Epilogue -> enter(RunPhase.Won, now)
            else -> return false
        }
        return true
    }

    fun choose(optionId: String, now: Long, byTimeout: Boolean): Boolean {
        val scene = (state.phase as? RunPhase.Choose)?.scene ?: return false
        if (optionId !in state.order[scene]) return false
        state = state.copy(chosen = state.chosen + (scene to optionId))
        log(
            "choice_made",
            "run" to run,
            "scene" to scene,
            "option" to optionId,
            "losing" to state.isLosing(scene, optionId),
            "by" to if (byTimeout) "timeout" else "user",
        )
        enter(RunPhase.Flip(scene, optionId), now)
        return true
    }

    fun useAbility(): Boolean {
        if (!AbilityRules.canReveal(state)) return false
        val scene = (state.phase as RunPhase.Choose).scene
        state = state.copy(charges = state.charges - 1, revealed = state.revealed + scene)
        log("ability_used", "run" to run, "kind" to state.script.abilityKind.name, "scene" to scene, "charges_left" to state.charges)
        return true
    }

    fun pause(action: RunAction.Pause) {
        if (state.finished || state.phase == RunPhase.Idle || action.reason in state.pauses) {
            ignore(action)
            return
        }
        val first = state.pauses.isEmpty()
        state = state.copy(pauses = state.pauses + action.reason, pausedAtMs = if (first) action.nowMs else state.pausedAtMs)
        log("run_paused", "run" to run, "reason" to action.reason.name)
        if (first) {
            effects += RunEffect.CancelTick
            effects += RunEffect.PauseMedia(action.reason)
        }
    }

    fun resume(action: RunAction.Resume) {
        if (action.reason !in state.pauses) {
            ignore(action)
            return
        }
        val remaining = state.pauses - action.reason
        log("run_resumed", "run" to run, "reason" to action.reason.name)
        if (remaining.isNotEmpty()) {
            state = state.copy(pauses = remaining)
            return
        }
        // The last reason cleared: every pending deadline and phase timestamp shifts by the paused duration.
        val shift = action.nowMs - (state.pausedAtMs ?: action.nowMs)
        state =
            state.copy(
                pauses = remaining,
                pausedAtMs = null,
                pausedTotalMs = state.pausedTotalMs + shift,
                phaseAtMs = state.phaseAtMs + shift,
                deadlineAtMs = state.deadlineAtMs?.plus(shift),
            )
        if (!state.finished) {
            effects += RunEffect.ResumeMedia
            state.deadlineAtMs?.let { effects += RunEffect.ScheduleTick(it) }
        }
    }

    fun exit(action: RunAction.Exit) {
        if (state.finished || state.phase == RunPhase.Idle) {
            ignore(action)
            return
        }
        val from = state.phase
        state = state.copy(phase = RunPhase.Abandoned(action.reason), phaseAtMs = action.nowMs, deadlineAtMs = null)
        log("run_phase", "run" to run, "from" to from.label, "to" to state.phase.label, "scene" to from.scene)
        log("run_abandoned", "run" to run, "reason" to action.reason)
        effects += RunEffect.CancelTick
    }

    private fun timeout(scene: Int, now: Long) {
        val rng = rng()
        val options = state.order[scene]
        val pick = options[rng.nextInt(options.size)]
        saveRng(rng)
        choose(pick, now, byTimeout = true)
    }

    private fun resolveDanger(phase: RunPhase.Danger, now: Long) {
        if (!AbilityRules.canRescue(state)) {
            enter(RunPhase.Lost(phase.scene, phase.optionId, gambleFailed = false), now)
            return
        }
        val kind = state.script.abilityKind
        val saved =
            when (kind) {
                AbilityKind.GAMBLE -> {
                    val rng = rng()
                    val win = rng.nextDouble() < state.script.gambleWinChance
                    saveRng(rng)
                    win
                }
                else -> true
            }
        state = state.copy(charges = state.charges - 1)
        log("rescue", "run" to run, "scene" to phase.scene, "kind" to kind.name, "result" to if (saved) "saved" else "failed")
        effects += RunEffect.Rescue(kind, saved)
        enter(if (saved) RunPhase.Rescue(phase.scene) else RunPhase.Lost(phase.scene, phase.optionId, gambleFailed = true), now)
    }

    private fun next(scene: Int, now: Long) = enter(if (scene + 1 < state.script.scenes.size) RunPhase.Present(scene + 1) else RunPhase.Epilogue, now)

    /** A phase change: logs `run_phase` and applies the new phase's beat, events and next deadline. */
    private fun enter(phase: RunPhase, now: Long) {
        val from = state.phase
        state = state.copy(phase = phase, phaseAtMs = now, deadlineAtMs = null)
        log("run_phase", "run" to run, "from" to from.label, "to" to phase.label, "scene" to phase.scene)
        when (phase) {
            RunPhase.Intro -> cueWithDeadline(Beat(BeatKind.SETTING), now + RunConfig.INTRO_MIN_MS)
            RunPhase.Meeting -> cueWithDeadline(Beat(BeatKind.COMPANION), now + RunConfig.BEAT_MIN_MS)
            is RunPhase.Present -> {
                effects += RunEffect.Cue(Beat(BeatKind.SCENARIO, phase.scene))
                log("options_shown", "run" to run, "scene" to phase.scene, "order" to state.order[phase.scene].joinToString(","))
                showHint(phase.scene)
                deadline(now + RunConfig.PRESENT_MS)
            }
            is RunPhase.Choose -> state.script.decisionMs?.let { deadline(now + it) }
            is RunPhase.Flip -> deadline(now + RunConfig.FLIP_MS)
            is RunPhase.Safe -> cueWithDeadline(Beat(BeatKind.SAFE, phase.scene, phase.optionId), now + RunConfig.BEAT_MIN_MS)
            is RunPhase.Danger -> cueWithDeadline(Beat(BeatKind.DANGER, phase.scene, phase.optionId), now + RunConfig.DANGER_MS)
            is RunPhase.Rescue -> cueWithDeadline(Beat(BeatKind.RESCUE, phase.scene), now + RunConfig.BEAT_MIN_MS)
            RunPhase.Epilogue -> cueWithDeadline(Beat(BeatKind.EPILOGUE), now + RunConfig.EPILOGUE_MIN_MS)
            RunPhase.Won -> {
                log("run_won", "run" to run, "story" to state.setup.storyId, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = true, scene = null)
            }
            is RunPhase.Lost -> {
                effects += RunEffect.Cue(Beat(BeatKind.LOSS, phase.scene, phase.optionId))
                log("run_lost", "run" to run, "story" to state.setup.storyId, "scene" to phase.scene, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = false, scene = phase.scene)
            }
            else -> Unit
        }
        if (state.deadlineAtMs == null) effects += RunEffect.CancelTick
    }

    private fun cueWithDeadline(beat: Beat, deadlineAtMs: Long) {
        effects += RunEffect.Cue(beat)
        deadline(deadlineAtMs)
    }

    private fun deadline(atMs: Long) {
        state = state.copy(deadlineAtMs = atMs)
        effects += RunEffect.ScheduleTick(atMs)
    }

    /** FR-08: on Easy, a scene's hint shows in its PRESENT and CHOOSE phases (`hint_shown` once per scene). */
    private fun showHint(scene: Int) {
        if (!state.script.hints || scene in state.hinted || !state.script.scenes[scene].hasHint) return
        state = state.copy(hinted = state.hinted + scene)
        log("hint_shown", "run" to run, "scene" to scene)
    }

    private fun activeMs(now: Long): Long = now - state.startedAtMs - state.pausedTotalMs

    private fun rng(): Rng = Rng.restore(state.rngState, state.rngDraws)

    private fun saveRng(rng: Rng) {
        state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }

    private fun log(name: String, vararg fields: Pair<String, Any?>) {
        effects += RunEffect.Log(Evt(name, *fields))
    }
}
