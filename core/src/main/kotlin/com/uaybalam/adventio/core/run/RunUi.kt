package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Story

/** An option card's face (UI-10, FR-10): the option text, or the back after the flip. */
enum class CardFace { FRONT, SAFE, LOSING }

data class CardUi(
    val optionId: String,
    val text: String,
    val enabled: Boolean,
    /** REVEAL marked this losing card: warning icon + "Danger" + error border (UI-10). */
    val marked: Boolean,
    val face: CardFace,
    /** Not the chosen card, from FLIP on: 40% opacity (FR-10). */
    val dimmed: Boolean,
)

/** The RESCUE beat's lead-in, "Or so you thought — {name} came to your rescue with {ability}." (§6.9 `rescue_line`). */
data class RescueUi(val companionName: String, val abilityName: String)

/** The Hard countdown (FR-09): frozen while paused; [warning] at ≤ 5 s. */
data class TimerUi(val remainingMs: Long, val warning: Boolean)

enum class RunOutcome { WON, LOST }

/**
 * The console projection (UI-09, UI-12), pure. Text comes straight from the content; the app wraps it in its
 * localized strings (the rescue lead-in, "A losing choice", headlines and buttons).
 */
data class RunUi(
    val phase: String,
    /** 0-based; null outside the scenes. */
    val scene: Int?,
    val narration: String,
    /** The COMPANION beat: "{name} is with you…". */
    val entrance: Boolean,
    val rescue: RescueUi?,
    val hint: String?,
    /** DANGER and LOST: the losing option's text, for the "A losing choice · {text}" note. */
    val losingChoice: String?,
    /** LOST after a failed GAMBLE: the companion's fail line. */
    val failLine: String?,
    val cards: List<CardUi>,
    val continueVisible: Boolean,
    val continueEnabled: Boolean,
    val revealVisible: Boolean,
    val revealEnabled: Boolean,
    val charges: Int,
    val maxCharges: Int,
    val timer: TimerUi?,
    val paused: Boolean,
    val userPaused: Boolean,
    val outcome: RunOutcome?,
)

/** Builds [RunUi]; a plain object so `Companion` here means the content type, not a companion object. */
object RunUiProjection {
    fun project(state: RunState, story: Story, companion: Companion, nowMs: Long): RunUi {
        val phase = state.phase
        val scene = phase.scene
        val sceneData = scene?.let { story.scene(it) }
        val chosenOption = scene?.let { state.chosen[it] }?.let { story.option(it) }
        val effectiveNow = state.pausedAtMs ?: nowMs
        val minContinue = RunEngine.minContinueMs(phase)
        val narration =
            when (phase) {
                RunPhase.Idle, RunPhase.Intro, is RunPhase.Abandoned -> story.setting.intro
                RunPhase.Meeting -> companion.presentation
                is RunPhase.Present, is RunPhase.Choose, is RunPhase.Flip -> sceneData?.situation.orEmpty()
                is RunPhase.Safe, is RunPhase.Danger, is RunPhase.Lost -> chosenOption?.outcome.orEmpty()
                is RunPhase.Rescue -> companion.ability.rescueLine.orEmpty()
                RunPhase.Epilogue, RunPhase.Won -> story.epilogue.text
            }
        val showHint = state.script.hints && scene != null && scene in state.hinted && (phase is RunPhase.Present || phase is RunPhase.Choose)
        val reveal = state.script.abilityKind == AbilityKind.REVEAL && scene != null && phase !is RunPhase.Lost
        return RunUi(
            phase = phase.label,
            scene = scene,
            narration = narration,
            entrance = phase == RunPhase.Meeting,
            rescue = if (phase is RunPhase.Rescue) RescueUi(companion.name, companion.ability.name) else null,
            hint = if (showHint) sceneData?.hint else null,
            losingChoice = if (phase is RunPhase.Danger || phase is RunPhase.Lost) chosenOption?.text else null,
            failLine = if ((phase as? RunPhase.Lost)?.gambleFailed == true) companion.ability.failLine else null,
            cards = cards(state, story),
            continueVisible = minContinue != null,
            continueEnabled = minContinue != null && !state.paused && nowMs - state.phaseAtMs >= minContinue,
            revealVisible = reveal,
            revealEnabled = reveal && AbilityRules.canReveal(state),
            charges = state.charges,
            maxCharges = state.script.charges,
            timer =
                if (phase is RunPhase.Choose) {
                    state.deadlineAtMs?.let { deadline ->
                        val remaining = (deadline - effectiveNow).coerceAtLeast(0L)
                        TimerUi(remaining, remaining <= RunConfig.TIMER_WARNING_MS)
                    }
                } else {
                    null
                },
            paused = state.paused,
            userPaused = PauseReason.USER in state.pauses,
            outcome =
                when (phase) {
                    RunPhase.Won -> RunOutcome.WON
                    is RunPhase.Lost -> RunOutcome.LOST
                    else -> null
                },
        )
    }

    private fun cards(state: RunState, story: Story): List<CardUi> {
        val phase = state.phase
        val scene = phase.scene ?: return emptyList()
        if (phase is RunPhase.Lost) return emptyList()
        val chosen = state.chosen[scene]
        val choosing = phase is RunPhase.Choose && !state.paused
        return state.order[scene].map { optionId ->
            val option = requireNotNull(story.option(optionId))
            val isChosen = optionId == chosen
            CardUi(
                optionId = optionId,
                text = option.text,
                enabled = choosing,
                marked = scene in state.revealed && option.losing,
                face = if (isChosen) (if (option.losing) CardFace.LOSING else CardFace.SAFE) else CardFace.FRONT,
                dimmed = chosen != null && !isChosen,
            )
        }
    }
}
