package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.log.Evt

/**
 * Plays a run of a fixture story (the Sunlit Grove unless given) through [RunEngine], collecting every effect, with
 * time under test control. A run's difficulty is its story's (2026-10-20): [difficulty], when given, is set on a
 * copy of [story]; the Sunlit Grove fixture has none, so NORMAL.
 */
class RunDriver(
    companionId: String = "aldric",
    difficulty: Difficulty? = null,
    seed: Long = 4242L,
    story: Story = Fixtures.sunlitGrove,
) {
    val story: Story = if (difficulty == null) story else story.copy(difficulty = difficulty.name)
    val companion = Fixtures.companion(companionId)
    var state: RunState =
        RunState.initial(
            RunSetup("run-1", this.story.id, companionId, requireNotNull(this.story.level), seed, runNumber = 1),
            RunScript.of(this.story, requireNotNull(companion.ability.abilityKind)),
        )
        private set
    val effects = mutableListOf<RunEffect>()
    var now: Long = 0L
        private set

    val events: List<Evt> get() = effects.filterIsInstance<RunEffect.Log>().map { it.evt }
    val beats: List<BeatKind> get() = effects.filterIsInstance<RunEffect.Cue>().map { it.beat.kind }
    val phase: RunPhase get() = state.phase

    /** The scene starts saved so far (FR-22), one per phase change from PRESENT(0) on. */
    val saved: List<SceneStart> get() = effects.filterIsInstance<RunEffect.SaveSnapshot>().map { it.start }
    val deleted: List<String> get() = effects.filterIsInstance<RunEffect.DeleteSnapshot>().map { it.reason }

    fun act(action: RunAction): RunStep = RunEngine.reduce(state, action).also { step ->
        state = step.state
        effects += step.effects
    }

    fun at(timeMs: Long): RunDriver = apply { now = timeMs }

    fun start(): RunDriver = apply { act(RunAction.Start(now)) }

    /** Starts this run from a snapshot's scene start instead (FR-22). */
    fun restore(start: SceneStart): RunDriver = apply {
        val step = RunEngine.restore(state.setup, state.script, start, now)
        state = step.state
        effects += step.effects
    }

    fun tick(): RunDriver = apply { act(RunAction.Tick(now)) }

    fun press(): RunDriver = apply { act(RunAction.Continue(now)) }

    fun choose(
        optionId: String,
        by: ChoiceBy = ChoiceBy.USER,
    ): RunDriver = apply { act(RunAction.Choose(optionId, now, by)) }

    fun ability(): RunDriver = apply { act(RunAction.UseAbility(now)) }

    /** The story's gate ends with [outcome] (2026-11-25). */
    fun gate(outcome: GateOutcome): RunDriver = apply { act(RunAction.GateEnded(outcome, now)) }

    /** The story's breach ends with [outcome] (2026-11-27). */
    fun breach(outcome: GateOutcome): RunDriver = apply { act(RunAction.BreachEnded(outcome, now)) }

    /** A part of the story's console game ends with [outcome] (2026-11-29). */
    fun console(outcome: GateOutcome): RunDriver = apply { act(RunAction.ConsoleEnded(outcome, now)) }

    fun pause(reason: PauseReason): RunDriver = apply { act(RunAction.Pause(reason, now)) }

    fun resume(reason: PauseReason): RunDriver = apply { act(RunAction.Resume(reason, now)) }

    /** Jumps to the pending deadline and ticks there. */
    fun elapse(): RunDriver = apply {
        val deadline = requireNotNull(state.deadlineAtMs) { "no pending deadline in ${state.phase}" }
        at(deadline).tick()
    }

    /** Waits until Continue is allowed (ticking at the unlock time) and presses it. */
    fun proceed(): RunDriver = apply {
        state.deadlineAtMs?.let { at(it).tick() }
        press()
    }

    /** From INTRO (through a won gate and the prelude, in a story with them) to CHOOSE(0). */
    fun toFirstChoice(): RunDriver = apply {
        if (state.phase == RunPhase.Idle) start()
        proceed() // INTRO → PRESENT(0), or the gate, or the prelude
        if (state.phase == RunPhase.Gate) gate(GateOutcome.WIN) // GATE → the prelude, or PRESENT(0)
        if (state.phase == RunPhase.Prelude) proceed() // PRELUDE → PRESENT(0)
        elapse() // PRESENT(0) → CHOOSE(0)
    }

    /**
     * In CHOOSE(k): picks [optionId] and lets the flip end (SAFE, DANGER, or RESCUE when GUARD was called for a losing
     * card), and for a losing pick lets DANGER end in LOST too (nothing rescues after a danger, 2026-11-28).
     */
    fun pick(optionId: String): RunDriver = apply {
        choose(optionId)
        elapse() // FLIP → SAFE, DANGER or RESCUE
        if (state.phase is RunPhase.Danger) elapse() // DANGER → LOST
    }

    /** From RESCUE(k), GUARD's catch (2026-11-28): Continue deals scene k's cards again, CHOOSE(k, again). */
    fun again(): RunDriver = apply { proceed() }

    /** From SAFE(k) to CHOOSE(k + 1), through a held breach when the story has one after scene k. */
    fun toNextChoice(): RunDriver = apply {
        proceed()
        if (state.phase is RunPhase.Breach) breach(GateOutcome.WIN) // BREACH(k) → PRESENT(k + 1)
        elapse()
    }

    fun eventsNamed(name: String): List<Evt> = events.filter { it.name == name }

    companion object {
        fun fieldOf(evt: Evt, key: String): Any? = evt.fields.firstOrNull { it.first == key }?.second
    }
}
