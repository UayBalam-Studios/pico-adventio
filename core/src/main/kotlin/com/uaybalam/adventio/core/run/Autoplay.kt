package com.uaybalam.adventio.core.run

/** DBG `autoplay` (PRD Phase 4 task 5): which card an autoplayed run picks in every scene. */
enum class AutoplayMode {
    SAFE,
    LOSING,
    ;

    companion object {
        fun parse(value: String): AutoplayMode? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

/** The next thing an autoplayed run does, at [atMs] (run time). */
sealed interface AutoplayMove {
    val atMs: Long

    data class Choose(val optionId: String, override val atMs: Long, val by: ChoiceBy = ChoiceBy.USER) : AutoplayMove

    data class Continue(override val atMs: Long) : AutoplayMove

    /** The story's gate's result (2026-11-25), given without playing it. */
    data class Gate(val outcome: GateOutcome, override val atMs: Long) : AutoplayMove

    /** The story's breach's result (2026-11-27), given without playing it. */
    data class Breach(val outcome: GateOutcome, override val atMs: Long) : AutoplayMove
}

/**
 * Debug autoplay (PRD Phase 4 task 5), pure. In CHOOSE it picks the first safe card in the shown order (or the first
 * losing one) [chooseDelayMs] after the cards are enabled; in a mini-game scene (2026-11-23) it never starts the game but
 * gives its result, the win (or the loss), and so it does at the story's gate (2026-11-25) and its breach (2026-11-27);
 * in a phase that waits for Continue it presses Continue as soon as that is allowed. PRESENT, FLIP and DANGER move on by themselves, and a paused or finished run does nothing.
 */
object Autoplay {
    fun next(state: RunState, mode: AutoplayMode, chooseDelayMs: Long): AutoplayMove? {
        if (state.paused || state.finished) return null
        return when (val phase = state.phase) {
            is RunPhase.Choose -> {
                val at = state.phaseAtMs + chooseDelayMs
                val game = state.script.scenes[phase.scene].minigame
                if (game != null) {
                    AutoplayMove.Choose(if (mode == AutoplayMode.LOSING) game.lose else game.win, at, ChoiceBy.MINIGAME)
                } else {
                    AutoplayMove.Choose(state.order[phase.scene].first { state.isLosing(phase.scene, it) == (mode == AutoplayMode.LOSING) }, at)
                }
            }
            RunPhase.Gate -> AutoplayMove.Gate(if (mode == AutoplayMode.LOSING) GateOutcome.LOSE else GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            is RunPhase.Breach -> AutoplayMove.Breach(if (mode == AutoplayMode.LOSING) GateOutcome.LOSE else GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            else -> RunEngine.minContinueMs(phase)?.let { AutoplayMove.Continue(state.phaseAtMs + it) }
        }
    }
}
