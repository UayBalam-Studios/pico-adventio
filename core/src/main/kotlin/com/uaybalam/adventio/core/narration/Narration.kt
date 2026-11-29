package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

/**
 * Voice narration (the human's decisions, 2026-10-27; a deviation from PRD D-02, D-27 and AUD-03): the console text of
 * a beat can have a voice track named like the beat's clip (`intro`, `gate-offer` for the gate's offer and `gate` for its
 * loss in a story with a gate (2026-11-25), `prelude` in a story with one, a scene id for its situation, an option id for
 * its outcome, `breach-offer` and `breach` in a story with a breach (2026-11-27), `console-offer`, `console-cut` and
 * `console-win` in a story with a console game (2026-11-29), `epilogue`). A track starts when its
 * text appears, plays once, and stops when the player moves on: Continue, a card pick for a scene, "Bar the gate" for the
 * gate's offer or "Hold the gate" for the breach's ([NarrationHold]). A losing outcome keeps its
 * voice from DANGER into LOST, where the same text stays; the rescue line, the flip and the results have none, nor have
 * the cards dealt again after GUARD took the fall (2026-11-28), so the situation's voice doesn't play twice.
 */
object NarrationBeats {
    fun of(phase: RunPhase, story: Story): String? =
        when (phase) {
            RunPhase.Intro -> ClipIds.INTRO
            RunPhase.Gate -> ClipIds.GATE_OFFER
            is RunPhase.Breach -> ClipIds.BREACH_OFFER
            is RunPhase.Console -> ClipIds.CONSOLE_OFFER
            is RunPhase.ConsoleCut -> ClipIds.CONSOLE_CUT
            is RunPhase.ConsoleWon -> ClipIds.CONSOLE_WIN
            RunPhase.Prelude -> ClipIds.PRELUDE
            is RunPhase.Present -> story.scenes.getOrNull(phase.scene)?.id
            is RunPhase.Choose -> if (phase.again) null else story.scenes.getOrNull(phase.scene)?.id
            is RunPhase.Safe -> phase.optionId
            is RunPhase.Danger -> phase.optionId
            is RunPhase.Lost -> phase.optionId
            RunPhase.Epilogue -> ClipIds.EPILOGUE
            else -> null
        }
}

/**
 * Whether the narration waits on a mini-game (a scene's, 2026-11-23; the gate's, 2026-11-25): while either is being
 * played (starting, running or ending: its window is hidden or about to be); after a scene game's result until that
 * result is the scene's pick; and after the gate's result until it reaches the run (the gate settles just before its
 * pick does, and its offer's voice would start again for an instant). "Readying the gate…" doesn't hold it: the offer is
 * read while the gate gets ready. The breach's game (2026-11-27) and the console's (2026-11-29) hold it as the gate's does.
 */
object NarrationHold {
    fun held(
        minigame: MinigameView,
        gate: MinigameView,
        phase: RunPhase,
        breach: MinigameView = MinigameView(),
        console: MinigameView = MinigameView(),
    ): Boolean =
        minigame.holdsNarration || gate.holdsNarration || breach.holdsNarration || console.holdsNarration || (minigame.result != null && phase is RunPhase.Choose) ||
            (gate.result != null && phase == RunPhase.Gate) || (breach.result != null && phase is RunPhase.Breach) ||
            (console.result != null && (phase is RunPhase.Console || phase is RunPhase.ConsoleCut && !phase.skipped))
}

/** What the run wants from the narration: the [track] of the current beat (null for none, or with narration off) and whether the run is [paused]. */
data class NarrationState(val track: String? = null, val paused: Boolean = false)

/**
 * What the narration player holds (2026-11-27): the [track] of [storyId] it plays for run [owner], and whether that voice
 * is still to be heard out ([pending]: preparing, playing or paused). It holds nothing once a track finishes, fails or
 * stops.
 */
data class VoiceStatus(
    val owner: String? = null,
    val storyId: String? = null,
    val track: String? = null,
    val pending: Boolean = false,
)

/**
 * Continue waits for the narration (the human's request and picks, 2026-11-27): the beat's voice holds Continue while
 * it's still to be heard out, the first time it plays in the session. A voice heard to its end before ([heardBefore]: a
 * Try again, Play again or Restart) doesn't hold it, so Continue comes after the beat's minimum time as before; nor does a
 * beat without a voice, Narration off, a missing file, or a voice that failed or stopped.
 */
object NarrationGate {
    fun holdsContinue(
        runId: String,
        narrated: NarrationState,
        voice: VoiceStatus,
        heardBefore: Boolean,
    ): Boolean = narrated.track != null && !heardBefore && voice.owner == runId && voice.track == narrated.track && voice.pending
}

sealed interface NarrationCommand {
    /** Starts [track] from its beginning; a track that starts while the run is paused waits for RESUME. */
    data class Play(val track: String, val paused: Boolean) : NarrationCommand

    data class Stop(val reason: String) : NarrationCommand

    data object Pause : NarrationCommand

    data object Resume : NarrationCommand
}

object NarrationControl {
    const val REASON_CONTINUE = "continue"
    const val REASON_CHOICE = "choice"
    const val REASON_EXIT = "exit"
    const val REASON_NEXT = "next"
    const val REASON_OFF = "off"
    const val REASON_RUN_ENDED = "run_ended"

    /** A scene's mini-game began (2026-11-23): its text's voice waits, and plays again if the game stops without a result. */
    const val REASON_MINIGAME = "minigame"

    /**
     * What the player does when the run goes from [from] to [to]: a new track stops the old one ([reason]) and plays;
     * the same track is never played again, so a finished one stays silent; a pause or resume follows the run's.
     */
    fun commands(
        from: NarrationState,
        to: NarrationState,
        reason: String,
    ): List<NarrationCommand> =
        when {
            from.track != to.track ->
                listOfNotNull(
                    from.track?.let { NarrationCommand.Stop(reason) },
                    to.track?.let { NarrationCommand.Play(it, to.paused) },
                )
            to.track == null -> emptyList()
            !from.paused && to.paused -> listOf(NarrationCommand.Pause)
            from.paused && !to.paused -> listOf(NarrationCommand.Resume)
            else -> emptyList()
        }

    /** Why a track stops after [action]: the player's Continue or card pick, an exit, or the run moving on by itself. */
    fun reasonFor(action: RunAction?): String =
        when (action) {
            is RunAction.Continue -> REASON_CONTINUE
            is RunAction.Choose -> REASON_CHOICE
            is RunAction.Exit -> REASON_EXIT
            else -> REASON_NEXT
        }
}
