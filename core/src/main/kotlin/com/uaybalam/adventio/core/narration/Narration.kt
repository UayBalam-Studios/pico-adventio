package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

/**
 * Voice narration (the human's decisions, 2026-10-27; a deviation from PRD D-02, D-27 and AUD-03): the console text of
 * a beat can have a voice track named like the beat's clip (`intro`, `prelude` in a story with one, a scene id for its
 * situation, an option id for its outcome, `gate` for the gate's loss (2026-11-25), `epilogue`). The gate's offer has none. A track starts when its text appears, plays once, and stops when the player moves on: Continue,
 * or a card pick for a scene. A losing outcome keeps its voice from DANGER into LOST, where the same text stays; the
 * rescue line, the flip and the results have none.
 */
object NarrationBeats {
    fun of(phase: RunPhase, story: Story): String? =
        when (phase) {
            RunPhase.Intro -> ClipIds.INTRO
            RunPhase.Prelude -> ClipIds.PRELUDE
            is RunPhase.Present, is RunPhase.Choose -> phase.scene?.let { story.scenes.getOrNull(it)?.id }
            is RunPhase.Safe -> phase.optionId
            is RunPhase.Danger -> phase.optionId
            is RunPhase.Lost -> phase.optionId
            RunPhase.Epilogue -> ClipIds.EPILOGUE
            else -> null
        }
}

/** What the run wants from the narration: the [track] of the current beat (null for none, or with narration off) and whether the run is [paused]. */
data class NarrationState(val track: String? = null, val paused: Boolean = false)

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
