package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.TestContent
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.log.Evt

/** Plays a run of the real Sunlit Grove through [RunEngine], collecting every effect, with time under test control. */
class RunDriver(
    companionId: String = "aldric",
    difficulty: Difficulty = Difficulty.NORMAL,
    seed: Long = 4242L,
) {
    val story = TestContent.sunlitGrove
    val companion = TestContent.companion(companionId)
    var state: RunState =
        RunState.initial(
            RunSetup("run-1", story.id, companionId, difficulty, seed, runNumber = 1),
            RunScript.of(story, requireNotNull(companion.ability.abilityKind), difficulty),
        )
        private set
    val effects = mutableListOf<RunEffect>()
    var now: Long = 0L
        private set

    val events: List<Evt> get() = effects.filterIsInstance<RunEffect.Log>().map { it.evt }
    val beats: List<BeatKind> get() = effects.filterIsInstance<RunEffect.Cue>().map { it.beat.kind }
    val phase: RunPhase get() = state.phase

    fun act(action: RunAction): RunStep = RunEngine.reduce(state, action).also { step ->
        state = step.state
        effects += step.effects
    }

    fun at(timeMs: Long): RunDriver = apply { now = timeMs }

    fun start(): RunDriver = apply { act(RunAction.Start(now)) }

    fun tick(): RunDriver = apply { act(RunAction.Tick(now)) }

    fun press(): RunDriver = apply { act(RunAction.Continue(now)) }

    fun choose(optionId: String): RunDriver = apply { act(RunAction.Choose(optionId, now)) }

    fun ability(): RunDriver = apply { act(RunAction.UseAbility(now)) }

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

    /** From INTRO to CHOOSE(0). */
    fun toFirstChoice(): RunDriver = apply {
        if (state.phase == RunPhase.Idle) start()
        proceed() // INTRO → COMPANION
        proceed() // COMPANION → PRESENT(0)
        elapse() // PRESENT(0) → CHOOSE(0)
    }

    /** In CHOOSE(k): picks [optionId], lets the flip end, and for a losing pick lets DANGER resolve too. */
    fun pick(optionId: String): RunDriver = apply {
        choose(optionId)
        elapse() // FLIP → SAFE or DANGER
        if (state.phase is RunPhase.Danger) elapse() // DANGER → RESCUE or LOST
    }

    /** From SAFE(k) or RESCUE(k) to CHOOSE(k + 1). */
    fun toNextChoice(): RunDriver = apply {
        proceed()
        elapse()
    }

    fun eventsNamed(name: String): List<Evt> = events.filter { it.name == name }

    companion object {
        fun fieldOf(evt: Evt, key: String): Any? = evt.fields.firstOrNull { it.first == key }?.second
    }
}
