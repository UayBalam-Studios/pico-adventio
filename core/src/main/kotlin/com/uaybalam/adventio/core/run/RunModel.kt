package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.SceneMinigame
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.log.Evt

/**
 * One run's fixed inputs (FR-04). [difficulty] is the story's (2026-10-20); [seed] is in 0..2_147_483_647;
 * [runNumber] counts runs in this app session.
 */
data class RunSetup(
    val runId: String,
    val storyId: String,
    val companionId: String,
    val difficulty: Difficulty,
    val seed: Long,
    val runNumber: Int,
)

/** Why the run is paused (FR-06, FR-12): USER from the pause menu, SYSTEM from the window lifecycle. */
enum class PauseReason { USER, SYSTEM }

/** Run phases (FR-06); [label] is the PRD's name, used in `run_phase` events. Scenes are 0-based. */
sealed interface RunPhase {
    val label: String
    val scene: Int? get() = null

    data object Idle : RunPhase {
        override val label = "IDLE"
    }

    data object Intro : RunPhase {
        override val label = "INTRO"
    }

    // No COMPANION phase: the intro's Continue goes straight to scene 1 (the entrance beat was removed, 2026-10-20), or to
    // the story's gate or its prelude when it has them.

    /**
     * A story's gate (2026-11-25): the run waits here, after the intro, while the gate's mini-game is offered and played.
     * Its result ([RunAction.GateEnded]) goes on to the story (the prelude, else scene 1), or plays a loss from DANGER.
     */
    data object Gate : RunPhase {
        override val label = "GATE"
    }

    /**
     * A story's breach (Hold the Gate, 2026-11-27): the run waits here after scene [scene] (0-based), the one the breach
     * follows, while its game is offered and played. Its result ([RunAction.BreachEnded]) goes on to the next scene (or
     * the epilogue), or plays a loss from DANGER as the gate's does. Like the gate it has no Continue, and it's never
     * saved: the run is saved as scene [scene] began, so Resume replays that scene.
     */
    data class Breach(override val scene: Int) : RunPhase {
        override val label = "BREACH"
    }

    /**
     * A story's console game (The Last Word, 2026-11-29): the run waits here after scene [scene] (0-based), the one the
     * console follows, while its words are offered and played. Its result ([RunAction.ConsoleEnded]) goes on to the cut, or
     * plays a loss from DANGER. Like the breach it has no Continue and it's never saved.
     */
    data class Console(override val scene: Int) : RunPhase {
        override val label = "CONSOLE"
    }

    /**
     * The cut between the console's words and its lever (2026-11-29): the window is back with the cut's clip and text, and
     * the run waits on the lever's part. [skipped]: the game can't run (or its lever can't), so Continue goes on instead.
     */
    data class ConsoleCut(override val scene: Int, val skipped: Boolean = false) : RunPhase {
        override val label = "CONSOLE_CUT"
    }

    /** The console's game is won (2026-11-29): its outcome, played like a safe option's; Continue goes on to the story. */
    data class ConsoleWon(override val scene: Int) : RunPhase {
        override val label = "CONSOLE_WON"
    }

    /**
     * A story's prelude (2026-11-25): a beat between the intro and scene 1, played like the intro (its clip looped,
     * Continue after the intro's minimum, never saved).
     */
    data object Prelude : RunPhase {
        override val label = "PRELUDE"
    }

    data class Present(override val scene: Int) : RunPhase {
        override val label = "PRESENT"
    }

    /**
     * The scene's cards are up for a pick. [again] (2026-11-28): they're dealt again after GUARD took the fall for a
     * losing pick ([RunState.caught]): the situation's voice doesn't play again, the scene's mini-game isn't offered
     * again, and only a card can be picked.
     */
    data class Choose(override val scene: Int, val again: Boolean = false) : RunPhase {
        override val label = "CHOOSE"
    }

    data class Flip(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "FLIP"
    }

    data class Safe(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "SAFE"
    }

    /**
     * A losing pick's outcome; [scene] is null for the gate's loss (2026-11-25), which comes before scene 1. The breach's
     * loss (2026-11-27) carries the scene it follows and the option id `breach` (ClipIds.BREACH).
     */
    data class Danger(override val scene: Int?, val optionId: String) : RunPhase {
        override val label = "DANGER"
    }

    /**
     * The companion took the fall (the human's decisions, 2026-11-28): GUARD was called before the pick, and [optionId]
     * in [scene] was a losing card, so the run never reaches DANGER. Continue deals the scene's cards again, with that card
     * face-up and out of play (`Choose(scene, again = true)`). Nothing rescues after a DANGER any more.
     */
    data class Rescue(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "RESCUE"
    }

    data object Epilogue : RunPhase {
        override val label = "EPILOGUE"
    }

    data object Won : RunPhase {
        override val label = "WON"
    }

    /** The story ends: a losing pick, or a lost gate or breach. [scene] is null at the gate. */
    data class Lost(override val scene: Int?, val optionId: String) : RunPhase {
        override val label = "LOST"
    }

    data class Abandoned(val reason: String) : RunPhase {
        override val label = "ABANDONED"
    }
}

/** Run inputs (FR-06). Time is always passed in, so the engine stays pure. */
sealed interface RunAction {
    val nowMs: Long
    val label: String

    data class Start(override val nowMs: Long) : RunAction {
        override val label = "start"
    }

    data class Tick(override val nowMs: Long) : RunAction {
        override val label = "tick"
    }

    data class Continue(override val nowMs: Long) : RunAction {
        override val label = "continue"
    }

    /** A pick in CHOOSE: a card ([ChoiceBy.USER]), or a mini-game's result ([ChoiceBy.MINIGAME], only its win or loss). */
    data class Choose(val optionId: String, override val nowMs: Long, val by: ChoiceBy = ChoiceBy.USER) : RunAction {
        override val label = "choose"
    }

    data class UseAbility(override val nowMs: Long) : RunAction {
        override val label = "ability"
    }

    /** The story's gate is over (2026-11-25): won, lost, or [GateOutcome.SKIPPED] when it couldn't run. Only in GATE. */
    data class GateEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "gate"
    }

    /** The story's breach is over (Hold the Gate, 2026-11-27): held, breached, or skipped when it couldn't run. Only in BREACH. */
    data class BreachEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "breach"
    }

    /**
     * A part of the story's console game is over (The Last Word, 2026-11-29): in CONSOLE its words (the stop word found, lost,
     * or skipped when the game couldn't run), in CONSOLE_CUT its lever (slammed, or skipped). Only there.
     */
    data class ConsoleEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "console"
    }

    data class Pause(val reason: PauseReason, override val nowMs: Long) : RunAction {
        override val label = "pause"
    }

    data class Resume(val reason: PauseReason, override val nowMs: Long) : RunAction {
        override val label = "resume"
    }

    /** Abandons the run: `reason` is [USER] (Exit story) or [WINDOW_CLOSED]. */
    data class Exit(val reason: String, override val nowMs: Long) : RunAction {
        override val label = "exit"

        companion object {
            /** Exit story (FR-12): the saved run is deleted (FR-22). */
            const val USER = "user"

            /** The window's system close control (SP-07): the saved run is kept for Resume. */
            const val WINDOW_CLOSED = "window_closed"
        }
    }
}

/**
 * How the story's gate ended (2026-11-25), and its breach (2026-11-27): SKIPPED when it couldn't run (Reduce Motion, no
 * room, a refused window).
 */
enum class GateOutcome { WIN, LOSE, SKIPPED }

/**
 * Whether this phase is one of the breach's (2026-11-27): the game on offer, or its loss's DANGER or LOST. They carry the
 * scene the breach follows, but none of that scene's cards, hint or Reveal belong to them.
 */
val RunPhase.atBreach: Boolean
    get() =
        when (this) {
            is RunPhase.Breach -> true
            is RunPhase.Danger -> optionId == ClipIds.BREACH
            is RunPhase.Lost -> optionId == ClipIds.BREACH
            else -> false
        }

/** Whether this phase is one of the console game's own (2026-11-29): its words, its cut or its win. Its loss is a losing option's. */
val RunPhase.atConsole: Boolean get() = this is RunPhase.Console || this is RunPhase.ConsoleCut || this is RunPhase.ConsoleWon

/**
 * Where a pick came from (`choice_made by=`): a card, the Hard countdown running out (FR-09), or a scene's mini-game
 * (2026-11-23), whose win and loss are two of the scene's options.
 */
enum class ChoiceBy {
    USER,
    TIMEOUT,
    MINIGAME,
}

/** Run outputs (FR-06); the app's StoryDirector executes them. */
sealed interface RunEffect {
    data class Cue(val beat: Beat) : RunEffect

    /** The next deadline (an automatic transition, the Hard timeout, or when Continue becomes allowed). */
    data class ScheduleTick(val atMs: Long) : RunEffect

    data object CancelTick : RunEffect

    data class Log(val evt: Evt) : RunEffect

    data class Finished(val won: Boolean, val scene: Int?) : RunEffect

    /** The run became paused; the video pauses with it (FR-12). */
    data class PauseMedia(val reason: PauseReason) : RunEffect

    data object ResumeMedia : RunEffect

    /** FR-22: save the run for Resume, restored at PRESENT([start].scene). Sent at every phase change from PRESENT(0) on. */
    data class SaveSnapshot(val start: SceneStart) : RunEffect

    /** FR-22: the saved run can't be resumed any more ([reason]: `won`, `lost` or `exit`). */
    data class DeleteSnapshot(val reason: String) : RunEffect
}

/**
 * The run as it stood when scene [scene] began (FR-22): a snapshot restores the run at PRESENT([scene]) from it,
 * so a scene interrupted anywhere replays from its start, with the charges it began with. [rngDraws] counts only
 * FR-05 step-2 draws: Hard-timeout picks (GAMBLE's rolls went with its rescue, 2026-11-28).
 */
data class SceneStart(val scene: Int, val charges: Int, val revealed: Set<Int>, val rngDraws: Int)

/**
 * One scene as the engine needs it: option ids in content order (2 or 3), the losing ones, whether it has a hint, and its
 * [minigame] (2026-11-23), whose win and loss a [ChoiceBy.MINIGAME] pick must be. A mini-game scene has no Hard countdown.
 */
data class SceneScript(val optionIds: List<String>, val losingIds: Set<String>, val hasHint: Boolean, val minigame: SceneMinigame? = null)

/** The static facts of a run, from the story (its scenes and difficulty) and the companion's ability (FR-03, FR-08). */
data class RunScript(
    val scenes: List<SceneScript>,
    val abilityKind: AbilityKind,
    val charges: Int,
    val hints: Boolean,
    val decisionMs: Long?,
    /** The story has a prelude (2026-11-25): the intro's Continue leads to it, and its Continue to scene 1. */
    val prelude: Boolean = false,
    /** The story has a gate (2026-11-25): the intro's Continue leads to it, and its result to the prelude (or scene 1). */
    val gate: Boolean = false,
    /** The scene the story's breach follows (2026-11-27), 0-based: that scene's Continue leads to it. Null without one. */
    val breachAfter: Int? = null,
    /** The scene the story's console game follows (2026-11-29), 0-based, and the losing option its loss plays. Null without one. */
    val consoleAfter: Int? = null,
    val consoleLose: String? = null,
) {
    companion object {
        /** [story] has passed FR-21, so its difficulty is a known one. */
        fun of(story: Story, abilityKind: AbilityKind): RunScript {
            val difficulty = requireNotNull(story.level) { "unknown difficulty ${story.difficulty}" }
            return RunScript(
                scenes =
                    story.scenes.map { scene ->
                        SceneScript(
                            optionIds = scene.options.map { it.id },
                            losingIds = scene.options.filter { it.losing }.map { it.id }.toSet(),
                            hasHint = scene.hint.isNotBlank(),
                            minigame = scene.minigame,
                        )
                    },
                abilityKind = abilityKind,
                charges = AbilityRules.charges(abilityKind, difficulty),
                hints = AbilityRules.hintsShown(difficulty),
                decisionMs = RunConfig.decisionMs(difficulty),
                prelude = story.prelude != null,
                gate = story.gate != null,
                breachAfter = story.breachScene,
                consoleAfter = story.consoleScene,
                consoleLose = story.console?.lose,
            )
        }
    }
}

/**
 * The run's whole state (FR-06), immutable. [phaseAtMs] and [deadlineAtMs] shift forward by the paused time
 * when the last pause reason clears. [order] is each scene's shown option order (FR-05, FR-07), drawn with the
 * first [orderDraws] draws. [sceneStart] is the current scene's start, kept for the snapshot (FR-22).
 */
data class RunState(
    val setup: RunSetup,
    val script: RunScript,
    val phase: RunPhase = RunPhase.Idle,
    val phaseAtMs: Long = 0L,
    val deadlineAtMs: Long? = null,
    val startedAtMs: Long = 0L,
    val order: List<List<String>> = emptyList(),
    val chosen: Map<Int, String> = emptyMap(),
    val charges: Int = script.charges,
    val revealed: Set<Int> = emptySet(),
    val hinted: Set<Int> = emptySet(),
    val pauses: Set<PauseReason> = emptySet(),
    val pausedAtMs: Long? = null,
    val pausedTotalMs: Long = 0L,
    val rngState: Long = Rng.seeded(setup.seed).state,
    val rngDraws: Int = 0,
    val orderDraws: Int = 0,
    val sceneStart: SceneStart? = null,
    /** The scenes whose pick was their mini-game's result (2026-11-23): their cards never show. */
    val minigamePicks: Set<Int> = emptySet(),
    /** The scene GUARD was called for (2026-11-28): its next pick, if it's a losing card, is caught at the flip. */
    val guardedScene: Int? = null,
    /** The card GUARD caught in each scene (2026-11-28): face-up as losing, and out of play when the cards are dealt again. */
    val caught: Map<Int, String> = emptyMap(),
) {
    val paused: Boolean get() = pauses.isNotEmpty()

    val finished: Boolean get() = phase is RunPhase.Won || phase is RunPhase.Lost || phase is RunPhase.Abandoned

    /**
     * The console game's loss (2026-11-29): DANGER or LOST with the losing option it names, which isn't the card the player
     * picked in that scene (that one led to the console).
     */
    val consoleLost: Boolean
        get() {
            val lost =
                when (val p = phase) {
                    is RunPhase.Danger -> p.scene to p.optionId
                    is RunPhase.Lost -> p.scene to p.optionId
                    else -> return false
                }
            return script.consoleAfter != null && lost.first == script.consoleAfter && lost.second == script.consoleLose && chosen[script.consoleAfter] != lost.second
        }

    fun isLosing(scene: Int, optionId: String): Boolean = optionId in script.scenes[scene].losingIds

    /**
     * The card REVEAL marked in [scene] (FR-08), or null while it isn't used there. With two losing cards it marks
     * the first one in the shown order, which is random to the player but costs no RNG draw, so seeds and Resume
     * replay the same runs (2026-10-20).
     */
    fun revealedCard(scene: Int): String? = if (scene in revealed) order[scene].firstOrNull { isLosing(scene, it) } else null

    /** The cards that can still be picked in [scene], in the shown order: all of them but the one GUARD caught (2026-11-28). */
    fun pickable(scene: Int): List<String> = order[scene].filterNot { it == caught[scene] }

    companion object {
        fun initial(setup: RunSetup, script: RunScript): RunState = RunState(setup = setup, script = script)
    }
}

/** A reducer step: the new state and what to do about it. */
data class RunStep(val state: RunState, val effects: List<RunEffect>)
