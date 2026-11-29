package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.log.Evt

/**
 * The run engine (FR-06–FR-10, FR-12), a pure reducer: `reduce(state, action) -> (state, effects)` with time
 * passed in. Actions that don't apply to the current phase are ignored and emit `run_ignored` (the app logs
 * it in debug builds only). While paused, only Resume and Exit apply. From PRESENT(0) on, every phase change
 * saves the run for Resume, and [restore] starts a saved run again at the start of its scene (FR-22).
 */
object RunEngine {
    /**
     * FR-22 Resume: the run of [setup] at PRESENT([start].scene). The option orders are drawn from the seed
     * again, the RNG replays [start]'s step-2 draws, and the charges and revealed scenes are the scene's, so the
     * same choices meet the same cards and Hard-timeout picks as before; a GUARD call or catch made in the scene
     * is undone with it (2026-11-28). Timestamps start at [nowMs] and the run isn't paused.
     */
    fun restore(setup: RunSetup, script: RunScript, start: SceneStart, nowMs: Long): RunStep {
        require(start.scene in script.scenes.indices) { "scene ${start.scene} is out of range" }
        val step = Reduction(RunState.initial(setup, script))
        step.restore(start, nowMs)
        return RunStep(step.state, step.effects)
    }

    fun reduce(state: RunState, action: RunAction): RunStep {
        val step = Reduction(state)
        when (action) {
            is RunAction.Start -> if (state.phase == RunPhase.Idle) step.start(action.nowMs) else step.ignore(action)
            is RunAction.Pause -> step.pause(action)
            is RunAction.Resume -> step.resume(action)
            is RunAction.Exit -> step.exit(action)
            is RunAction.Tick -> if (!state.paused && !state.finished) step.tick(action.nowMs)
            is RunAction.Continue -> step.guarded(action) { continueRun(action.nowMs) }
            is RunAction.Choose -> step.guarded(action) { choose(action.optionId, action.nowMs, action.by) }
            is RunAction.UseAbility -> step.guarded(action) { useAbility() }
            is RunAction.GateEnded -> step.guarded(action) { gateEnded(action.outcome, action.nowMs) }
            is RunAction.BreachEnded -> step.guarded(action) { breachEnded(action.outcome, action.nowMs) }
            is RunAction.ConsoleEnded -> step.guarded(action) { consoleEnded(action.outcome, action.nowMs) }
        }
        return RunStep(step.state, step.effects)
    }

    /** The minimum time in a phase before Continue applies, or null when Continue never applies there. */
    fun minContinueMs(phase: RunPhase): Long? =
        when (phase) {
            RunPhase.Intro, RunPhase.Prelude -> RunConfig.INTRO_MIN_MS
            is RunPhase.Safe, is RunPhase.Rescue, is RunPhase.ConsoleWon -> RunConfig.BEAT_MIN_MS
            // The cut waits on the lever; only a game that can't run leaves it to Continue.
            is RunPhase.ConsoleCut -> if (phase.skipped) RunConfig.BEAT_MIN_MS else null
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
        saveRng(drawOrders(now))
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

    fun restore(start: SceneStart, now: Long) {
        val rng = drawOrders(now)
        repeat(start.rngDraws) { rng.nextLong() }
        saveRng(rng)
        state = state.copy(charges = start.charges.coerceIn(0, state.script.charges), revealed = start.revealed)
        log("snapshot_restored", "run" to run, "scene" to start.scene)
        enter(RunPhase.Present(start.scene), now)
    }

    /** FR-05 step 1: every scene's option order, drawn first so the seed alone reproduces them. */
    private fun drawOrders(now: Long): Rng {
        val rng = Rng.seeded(state.setup.seed)
        val order = state.script.scenes.map { rng.shuffled(it.optionIds) }
        state = state.copy(order = order, orderDraws = rng.draws, startedAtMs = now)
        return rng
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
            is RunPhase.Flip -> flipped(phase, now)
            // Nothing rescues after a DANGER (2026-11-28): the story ends.
            is RunPhase.Danger -> enter(RunPhase.Lost(phase.scene, phase.optionId), now)
            // Intro, Prelude, Safe, Rescue and Epilogue: Continue becomes allowed now; nothing else changes. (The gate has no deadline.)
            else -> state = state.copy(deadlineAtMs = null)
        }
    }

    fun continueRun(now: Long): Boolean {
        val phase = state.phase
        val min = RunEngine.minContinueMs(phase) ?: return false
        if (now - state.phaseAtMs < min) return false
        when (phase) {
            RunPhase.Intro -> afterIntro(now)
            RunPhase.Prelude -> enter(RunPhase.Present(0), now)
            is RunPhase.Safe -> afterScene(phase.scene, now)
            is RunPhase.Rescue -> dealAgain(phase, now)
            is RunPhase.ConsoleCut -> enter(RunPhase.ConsoleWon(phase.scene), now)
            is RunPhase.ConsoleWon -> next(phase.scene, now)
            RunPhase.Epilogue -> enter(RunPhase.Won, now)
            else -> return false
        }
        return true
    }

    /**
     * A pick in CHOOSE: any shown card but the one GUARD caught (2026-11-28); a mini-game's result only in its scene, only
     * its win or loss (2026-11-23), and never once the cards are dealt again.
     */
    fun choose(optionId: String, now: Long, by: ChoiceBy): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        val scene = phase.scene
        if (optionId !in state.order[scene] || optionId == state.caught[scene]) return false
        if (by == ChoiceBy.MINIGAME) {
            if (phase.again) return false
            val game = state.script.scenes[scene].minigame ?: return false
            if (optionId != game.win && optionId != game.lose) return false
            state = state.copy(minigamePicks = state.minigamePicks + scene)
        }
        state = state.copy(chosen = state.chosen + (scene to optionId))
        log(
            "choice_made",
            "run" to run,
            "scene" to scene,
            "option" to optionId,
            "losing" to state.isLosing(scene, optionId),
            "by" to by.name.lowercase(),
        )
        enter(RunPhase.Flip(scene, optionId), now)
        return true
    }

    /**
     * The story's gate is over (2026-11-25), only while the run waits on it: a win, or a game that couldn't run, goes on to
     * the story; a loss plays as a losing pick's does, from DANGER (there are no cards, so no FLIP) to LOST, with the gate's
     * outcome, its clip and its voice under the id `gate`. No companion rescues it (2026-11-28).
     */
    fun gateEnded(outcome: GateOutcome, now: Long): Boolean {
        if (state.phase != RunPhase.Gate) return false
        log("gate_ended", "run" to run, "outcome" to outcome.name.lowercase())
        when (outcome) {
            GateOutcome.WIN, GateOutcome.SKIPPED -> enter(storyStart(), now)
            GateOutcome.LOSE -> enter(RunPhase.Danger(null, ClipIds.GATE), now)
        }
        return true
    }

    /**
     * The story's breach is over (Hold the Gate, 2026-11-27), only while the run waits on it: a held gate, or a game that
     * couldn't run, goes on to the next scene; a breach plays as the gate's loss does, from DANGER, under the id `breach`.
     */
    fun breachEnded(outcome: GateOutcome, now: Long): Boolean {
        val phase = state.phase as? RunPhase.Breach ?: return false
        log("breach_ended", "run" to run, "scene" to phase.scene, "outcome" to outcome.name.lowercase())
        when (outcome) {
            GateOutcome.WIN, GateOutcome.SKIPPED -> next(phase.scene, now)
            GateOutcome.LOSE -> enter(RunPhase.Danger(phase.scene, ClipIds.BREACH), now)
        }
        return true
    }

    /**
     * A part of the story's console game is over (The Last Word, 2026-11-29), only while the run waits on it. The words: found,
     * they lead to the cut; lost, the story ends as the losing option the console names does; a game that couldn't run plays
     * its cut with Continue. The lever: slammed, its win follows; skipped, Continue goes on from the cut.
     */
    fun consoleEnded(outcome: GateOutcome, now: Long): Boolean {
        val phase = state.phase
        val scene = phase.scene ?: return false
        val part = if (phase is RunPhase.Console) "words" else "lever"
        if (phase !is RunPhase.Console && !(phase is RunPhase.ConsoleCut && !phase.skipped)) return false
        // The lever can't be lost: it has no clock and no wrong move.
        if (phase is RunPhase.ConsoleCut && outcome == GateOutcome.LOSE) return false
        log("console_ended", "run" to run, "scene" to scene, "part" to part, "outcome" to outcome.name.lowercase())
        when {
            outcome == GateOutcome.LOSE -> enter(RunPhase.Danger(scene, requireNotNull(state.script.consoleLose)), now)
            outcome == GateOutcome.SKIPPED -> enter(RunPhase.ConsoleCut(scene, skipped = true), now)
            phase is RunPhase.Console -> enter(RunPhase.ConsoleCut(scene), now)
            else -> enter(RunPhase.ConsoleWon(scene), now)
        }
        return true
    }

    /**
     * The console's ability button in CHOOSE (FR-08): REVEAL marks the scene's losing card; GUARD is called for the scene's
     * next pick (2026-11-28), and the charge is spent now, whatever that pick turns out to be.
     */
    fun useAbility(): Boolean {
        val scene = (state.phase as? RunPhase.Choose)?.scene ?: return false
        state =
            when {
                AbilityRules.canReveal(state) -> state.copy(charges = state.charges - 1, revealed = state.revealed + scene)
                AbilityRules.canGuard(state) -> state.copy(charges = state.charges - 1, guardedScene = scene)
                else -> return false
            }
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
        // Exit story ends the saved run too; a closed window keeps it for Resume (FR-22, SP-07).
        if (action.reason == RunAction.Exit.USER && state.sceneStart != null) effects += RunEffect.DeleteSnapshot(DELETED_ON_EXIT)
    }

    /** The Hard countdown ran out (FR-09): a random card, never the one GUARD caught (choose() would refuse it, and the run would wait at 0:00). */
    private fun timeout(scene: Int, now: Long) {
        val rng = rng()
        val options = state.pickable(scene)
        val pick = options[rng.nextInt(options.size)]
        saveRng(rng)
        choose(pick, now, ChoiceBy.TIMEOUT)
    }

    /**
     * The flip is over: a safe card's outcome, or a losing card's DANGER, unless GUARD was called for this pick and it's a
     * card, not a mini-game's result (2026-11-28): then the companion takes the fall before the danger (RESCUE). The call
     * is over either way.
     */
    private fun flipped(phase: RunPhase.Flip, now: Long) {
        val guarded = state.guardedScene == phase.scene
        state = state.copy(guardedScene = null)
        when {
            !state.isLosing(phase.scene, phase.optionId) -> enter(RunPhase.Safe(phase.scene, phase.optionId), now)
            guarded && phase.scene !in state.minigamePicks -> {
                log("rescue", "run" to run, "scene" to phase.scene, "option" to phase.optionId, "kind" to state.script.abilityKind.name)
                enter(RunPhase.Rescue(phase.scene, phase.optionId), now)
            }
            else -> enter(RunPhase.Danger(phase.scene, phase.optionId), now)
        }
    }

    /** After the companion took the fall (2026-11-28): the scene's cards again, the caught one face-up and out of play. */
    private fun dealAgain(phase: RunPhase.Rescue, now: Long) {
        state = state.copy(chosen = state.chosen - phase.scene, caught = state.caught + (phase.scene to phase.optionId))
        enter(RunPhase.Choose(phase.scene, again = true), now)
    }

    /**
     * Out of the intro (the companion's entrance beat was removed, 2026-10-20): to the story's gate when it has one
     * (2026-11-25), else on to the story.
     */
    private fun afterIntro(now: Long) = enter(if (state.script.gate) RunPhase.Gate else storyStart(), now)

    /** Where the story itself starts: its prelude, or scene 1. */
    private fun storyStart(): RunPhase = if (state.script.prelude) RunPhase.Prelude else RunPhase.Present(0)

    /** Out of [scene] (its safe outcome): to the story's breach or its console game when it follows that scene, else on. */
    private fun afterScene(scene: Int, now: Long) {
        when (scene) {
            state.script.breachAfter -> enter(RunPhase.Breach(scene), now)
            state.script.consoleAfter -> enter(RunPhase.Console(scene), now)
            else -> next(scene, now)
        }
    }

    /** After [scene], the next scene, or the epilogue after the last. */
    private fun next(scene: Int, now: Long) = enter(if (scene + 1 < state.script.scenes.size) RunPhase.Present(scene + 1) else RunPhase.Epilogue, now)

    /**
     * A phase change: logs `run_phase` and applies the new phase's beat, events and next deadline. From PRESENT(0)
     * until the run ends it also saves the run as it stood when the current scene began (FR-22).
     */
    private fun enter(phase: RunPhase, now: Long) {
        val from = state.phase
        state = state.copy(phase = phase, phaseAtMs = now, deadlineAtMs = null)
        log("run_phase", "run" to run, "from" to from.label, "to" to phase.label, "scene" to phase.scene)
        when (phase) {
            RunPhase.Intro -> cueWithDeadline(Beat(BeatKind.SETTING), now + RunConfig.INTRO_MIN_MS)
            // The gate (2026-11-25) waits on its game: its offer's clip loops, as a scene's does; no deadline, no Continue.
            RunPhase.Gate -> effects += RunEffect.Cue(Beat(BeatKind.GATE))
            // The breach (2026-11-27) waits on its game as the gate does; the run stays saved as its scene began.
            is RunPhase.Breach -> effects += RunEffect.Cue(Beat(BeatKind.BREACH, phase.scene))
            // The console's game (2026-11-29) waits on its words, then on its lever; the run stays saved as its scene began.
            is RunPhase.Console -> effects += RunEffect.Cue(Beat(BeatKind.CONSOLE, phase.scene))
            is RunPhase.ConsoleCut -> {
                effects += RunEffect.Cue(Beat(BeatKind.CONSOLE_CUT, phase.scene))
                if (phase.skipped) deadline(now + RunConfig.BEAT_MIN_MS)
            }
            is RunPhase.ConsoleWon -> cueWithDeadline(Beat(BeatKind.CONSOLE_WON, phase.scene), now + RunConfig.BEAT_MIN_MS)
            // Like the intro, the prelude comes before PRESENT(0), so it's never saved: Resume starts at a scene.
            RunPhase.Prelude -> cueWithDeadline(Beat(BeatKind.PRELUDE), now + RunConfig.INTRO_MIN_MS)
            is RunPhase.Present -> {
                state = state.copy(sceneStart = SceneStart(phase.scene, state.charges, state.revealed, state.rngDraws - state.orderDraws))
                effects += RunEffect.Cue(Beat(BeatKind.SCENARIO, phase.scene))
                log("options_shown", "run" to run, "scene" to phase.scene, "order" to state.order[phase.scene].joinToString(","))
                showHint(phase.scene)
                deadline(now + RunConfig.PRESENT_MS)
            }
            // A mini-game scene has no Hard countdown (2026-11-23): the game is played against its own clock.
            is RunPhase.Choose -> if (state.script.scenes[phase.scene].minigame == null) state.script.decisionMs?.let { deadline(now + it) }
            is RunPhase.Flip -> deadline(now + RunConfig.FLIP_MS)
            is RunPhase.Safe -> cueWithDeadline(Beat(BeatKind.SAFE, phase.scene, phase.optionId), now + RunConfig.BEAT_MIN_MS)
            is RunPhase.Danger -> cueWithDeadline(Beat(BeatKind.DANGER, phase.scene, phase.optionId), now + RunConfig.DANGER_MS)
            // The companion's catch (2026-11-28) has no clip: the scene's clip keeps holding, and the danger never plays.
            is RunPhase.Rescue -> deadline(now + RunConfig.BEAT_MIN_MS)
            RunPhase.Epilogue -> cueWithDeadline(Beat(BeatKind.EPILOGUE), now + RunConfig.EPILOGUE_MIN_MS)
            RunPhase.Won -> {
                log("run_won", "run" to run, "story" to state.setup.storyId, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = true, scene = null)
                effects += RunEffect.DeleteSnapshot(DELETED_ON_WIN)
            }
            is RunPhase.Lost -> {
                effects += RunEffect.Cue(Beat(BeatKind.LOSS, phase.scene, phase.optionId))
                log("run_lost", "run" to run, "story" to state.setup.storyId, "scene" to phase.scene, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = false, scene = phase.scene)
                effects += RunEffect.DeleteSnapshot(DELETED_ON_LOSS)
            }
            else -> Unit
        }
        if (!state.finished) state.sceneStart?.let { effects += RunEffect.SaveSnapshot(it) }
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

// The `snapshot_cleared` reasons the engine gives (FR-22).
private const val DELETED_ON_WIN = "won"
private const val DELETED_ON_LOSS = "lost"
private const val DELETED_ON_EXIT = "exit"
