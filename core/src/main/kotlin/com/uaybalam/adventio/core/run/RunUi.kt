package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.minigame.MinigameStatus

/** An option card's face (UI-10, FR-10): the option text, or the back after the flip. */
enum class CardFace { FRONT, SAFE, LOSING }

data class CardUi(
    val optionId: String,
    val text: String,
    val enabled: Boolean,
    /** REVEAL marked this losing card (one per scene): warning icon + "Danger" + error border (UI-10). */
    val marked: Boolean,
    /** The back after the flip; the card GUARD caught (2026-11-28) keeps its LOSING back, and can't be picked, when the cards are dealt again. */
    val face: CardFace,
    /** Not the chosen card, from FLIP on: 40% opacity (FR-10). */
    val dimmed: Boolean,
)

/** The RESCUE beat's lead-in, "{name} took the fall with {ability}." (`rescue_line`; GUARD's catch at the flip, 2026-11-28). */
data class RescueUi(val companionName: String, val abilityName: String)

/** The Hard countdown (FR-09): frozen while paused; [warning] at ≤ 5 s. */
data class TimerUi(val remainingMs: Long, val warning: Boolean)

enum class RunOutcome { WON, LOST }

/**
 * A mini-game's console row: a scene's (2026-11-23), in place of its cards while the game is on offer, or the story's gate
 * (2026-11-25) while the run waits on it. The game, where it stands, and whether its button takes a press (the run
 * waiting on it, unpaused, offered). [lever]: the console game's second part (2026-11-29), after its cut.
 */
data class MinigameUi(val kind: MinigameKind, val status: MinigameStatus, val enabled: Boolean, val lever: Boolean = false)

/**
 * The console projection (UI-09, UI-12), pure. Text comes straight from the content; the app wraps it in its
 * localized strings (the rescue lead-in, "A losing choice", headlines and buttons).
 */
data class RunUi(
    val phase: String,
    /** 0-based; null outside the scenes. */
    val scene: Int?,
    val narration: String,
    val rescue: RescueUi?,
    val hint: String?,
    /** DANGER and LOST: the losing option's text, for the "A losing choice · {text}" note. */
    val losingChoice: String?,
    val cards: List<CardUi>,
    val continueVisible: Boolean,
    val continueEnabled: Boolean,
    /** The ability button: REVEAL's and GUARD's (2026-11-28; TIME has none), in a scene's beats while its cards are the pick. */
    val abilityVisible: Boolean,
    val abilityEnabled: Boolean,
    /** GUARD is called for the scene's pick (2026-11-28): the button shows it ready until the pick's flip is over. */
    val abilityReady: Boolean,
    val charges: Int,
    val maxCharges: Int,
    val timer: TimerUi?,
    val paused: Boolean,
    val userPaused: Boolean,
    val outcome: RunOutcome?,
    /**
     * The mini-game row: a scene's while its game is on offer in PRESENT and CHOOSE (the cards and the ability button don't
     * show then), the gate's in GATE, or the breach's in BREACH (2026-11-27).
     */
    val minigame: MinigameUi? = null,
)

/** Builds [RunUi]; a plain object so `Companion` here means the content type, not a companion object. */
object RunUiProjection {
    /**
     * [minigame] is where the current scene's mini-game stands (the app's MinigameDirector), or null when it isn't on
     * offer: then the scene shows its cards as any other does (2026-11-23). [gate] is where the story's gate stands (the
     * app's GateDirector, 2026-11-25), shown while the run waits on it in GATE. [voiceHolds] is the beat's voice holding
     * Continue (NarrationGate, 2026-11-27): the button stays dimmed until it's heard out. [breach] is where the story's
     * breach stands (the app's BreachDirector, 2026-11-27), shown while the run waits on it in BREACH; the breach's beats
     * carry the scene before them but none of its cards, hint, Reveal or losing-choice note.
     */
    fun project(
        state: RunState,
        story: Story,
        companion: Companion,
        nowMs: Long,
        minigame: MinigameStatus? = null,
        gate: MinigameStatus? = null,
        voiceHolds: Boolean = false,
        breach: MinigameStatus? = null,
        console: MinigameStatus? = null,
    ): RunUi {
        val phase = state.phase
        val scene = phase.scene
        // The breach and the console's game carry the scene before them, but show none of its cards.
        val atBreach = phase.atBreach || phase.atConsole || state.consoleLost
        val game = minigameUi(state, minigame) ?: gateUi(state, gate) ?: breachUi(state, breach) ?: consoleUi(state, console)
        val sceneData = scene?.let { story.scene(it) }
        val chosenOption = scene?.let { state.chosen[it] }?.let { story.option(it) }
        val effectiveNow = state.pausedAtMs ?: nowMs
        val minContinue = RunEngine.minContinueMs(phase)
        val narration =
            when (phase) {
                RunPhase.Idle, RunPhase.Intro, is RunPhase.Abandoned -> story.setting.intro
                RunPhase.Gate -> story.gate?.offer.orEmpty()
                is RunPhase.Breach -> story.breach?.offer.orEmpty()
                is RunPhase.Console -> story.console?.offer.orEmpty()
                is RunPhase.ConsoleCut -> story.console?.cut.orEmpty()
                is RunPhase.ConsoleWon -> story.console?.win.orEmpty()
                RunPhase.Prelude -> story.prelude?.text.orEmpty()
                is RunPhase.Present, is RunPhase.Choose, is RunPhase.Flip -> sceneData?.situation.orEmpty()
                is RunPhase.Safe -> chosenOption?.outcome.orEmpty()
                is RunPhase.Danger -> outcome(story, phase.scene, phase.optionId)
                is RunPhase.Lost -> outcome(story, phase.scene, phase.optionId)
                is RunPhase.Rescue -> companion.ability.rescueLine.orEmpty()
                RunPhase.Epilogue, RunPhase.Won -> story.epilogue.text
            }
        val showHint = state.script.hints && scene != null && scene in state.hinted && (phase is RunPhase.Present || phase is RunPhase.Choose)
        val byGame = scene != null && scene in state.minigamePicks
        // REVEAL's and GUARD's button (TIME works by itself), only while the scene's cards are the pick: never at the gate or
        // the breach, nor while a scene's game is on offer or after its result (2026-11-28: Rook doesn't help in mini-games).
        val ability = state.script.abilityKind != AbilityKind.TIME && scene != null && !atBreach && phase !is RunPhase.Lost && game == null && !byGame
        return RunUi(
            phase = phase.label,
            scene = scene,
            narration = narration,
            rescue = if (phase is RunPhase.Rescue) RescueUi(companion.name, companion.ability.name) else null,
            hint = if (showHint) sceneData?.hint else null,
            // A mini-game's loss wasn't a card the player chose, so it has no "A losing choice" note (nor has the gate's).
            losingChoice = if ((phase is RunPhase.Danger || phase is RunPhase.Lost) && scene != null && !byGame && !atBreach) chosenOption?.text else null,
            cards = if (game != null || byGame || atBreach) emptyList() else cards(state, story),
            continueVisible = minContinue != null,
            continueEnabled = minContinue != null && !state.paused && nowMs - state.phaseAtMs >= minContinue && !voiceHolds,
            abilityVisible = ability,
            abilityEnabled = ability && AbilityRules.canUse(state),
            abilityReady = ability && AbilityRules.guardReady(state),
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
            minigame = game,
        )
    }

    /** The scene's mini-game row: on offer ([status] given) in its scene's PRESENT and CHOOSE, its button live in CHOOSE. */
    private fun minigameUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        val phase = state.phase
        if (status == null || (phase !is RunPhase.Present && phase !is RunPhase.Choose)) return null
        val kind = state.script.scenes[phase.scene ?: return null].minigame?.game ?: return null
        return MinigameUi(kind, status, enabled = phase is RunPhase.Choose && !state.paused && status == MinigameStatus.OFFERED)
    }

    /** The gate's row (2026-11-25): while the run waits on it in GATE ([status] given), its button live when offered. */
    private fun gateUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        if (status == null || state.phase != RunPhase.Gate) return null
        return MinigameUi(MinigameKind.GATE, status, enabled = !state.paused && status == MinigameStatus.OFFERED)
    }

    /** The breach's row (2026-11-27): while the run waits on it in BREACH ([status] given), its button live when offered. */
    private fun breachUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        if (status == null || state.phase !is RunPhase.Breach) return null
        return MinigameUi(MinigameKind.BREACH, status, enabled = !state.paused && status == MinigameStatus.OFFERED)
    }

    /** The console game's row (2026-11-29): while the run waits on its words, then on its lever ([status] given), its button live when offered. */
    private fun consoleUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        val phase = state.phase
        if (status == null || !(phase is RunPhase.Console || phase is RunPhase.ConsoleCut && !phase.skipped)) return null
        return MinigameUi(MinigameKind.STOPWORD, status, enabled = !state.paused && status == MinigameStatus.OFFERED, lever = phase is RunPhase.ConsoleCut)
    }

    /** A loss's outcome text: the losing option's, the gate's ([scene] null, 2026-11-25) or the breach's (2026-11-27). */
    private fun outcome(
        story: Story,
        scene: Int?,
        optionId: String,
    ): String =
        when {
            scene == null -> story.gate?.outcome.orEmpty()
            optionId == ClipIds.BREACH -> story.breach?.outcome.orEmpty()
            else -> story.option(optionId)?.outcome.orEmpty()
        }

    private fun cards(state: RunState, story: Story): List<CardUi> {
        val phase = state.phase
        val scene = phase.scene ?: return emptyList()
        if (phase is RunPhase.Lost) return emptyList()
        val chosen = state.chosen[scene]
        val caught = state.caught[scene]
        val choosing = phase is RunPhase.Choose && !state.paused
        val marked = state.revealedCard(scene)
        return state.order[scene].map { optionId ->
            val isChosen = optionId == chosen
            CardUi(
                optionId = optionId,
                text = requireNotNull(story.option(optionId)).text,
                enabled = choosing && optionId != caught,
                marked = optionId == marked,
                face =
                    when {
                        isChosen -> if (state.isLosing(scene, optionId)) CardFace.LOSING else CardFace.SAFE
                        optionId == caught -> CardFace.LOSING
                        else -> CardFace.FRONT
                    },
                dimmed = chosen != null && !isChosen,
            )
        }
    }
}
