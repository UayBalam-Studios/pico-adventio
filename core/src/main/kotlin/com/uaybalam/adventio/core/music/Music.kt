package com.uaybalam.adventio.core.music

import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

/**
 * A story's score (the human's request, 2026-10-28; a deviation from PRD D-02, D-27 and AUD-03): the story's `music`
 * names `music/<name>.mp3`, which loops under the whole run, from the intro through the results. It stops when the
 * story ends (an exit, the results' routes back to setup, a closed window), and the run's pause pauses it. Restart,
 * Play again and Try again begin a new run of the same story, and the player carries the score on through them.
 */
object MusicMoments {
    /** Whether a run in [phase] has its score: from the intro to the results; not before it starts, nor once abandoned. */
    fun on(phase: RunPhase): Boolean = phase !is RunPhase.Idle && phase !is RunPhase.Abandoned
}

/**
 * What the run wants from the music player: the story's [track] (null for none: a story without a score, a run not
 * started or abandoned, or Music off) and whether the run is [paused].
 */
data class MusicState(val track: String? = null, val paused: Boolean = false) {
    companion object {
        fun of(
            phase: RunPhase,
            story: Story,
            paused: Boolean,
            musicOn: Boolean,
        ): MusicState = MusicState(story.music?.takeIf { musicOn && MusicMoments.on(phase) }, paused)
    }
}

sealed interface MusicCommand {
    /** Plays [track] looping; a score that starts while the run is paused waits for RESUME. */
    data class Play(val track: String, val paused: Boolean) : MusicCommand

    data class Stop(val reason: String) : MusicCommand

    data object Pause : MusicCommand

    data object Resume : MusicCommand
}

object MusicControl {
    const val REASON_EXIT = "exit"
    const val REASON_NEXT = "next"
    const val REASON_OFF = "off"
    const val REASON_RUN_ENDED = "run_ended"

    /**
     * What the player does when the run goes from [from] to [to]: a new track stops the old one ([reason]) and plays;
     * the same track keeps playing; a pause or resume follows the run's.
     */
    fun commands(
        from: MusicState,
        to: MusicState,
        reason: String,
    ): List<MusicCommand> =
        when {
            from.track != to.track ->
                listOfNotNull(
                    from.track?.let { MusicCommand.Stop(reason) },
                    to.track?.let { MusicCommand.Play(it, to.paused) },
                )
            to.track == null -> emptyList()
            !from.paused && to.paused -> listOf(MusicCommand.Pause)
            from.paused && !to.paused -> listOf(MusicCommand.Resume)
            else -> emptyList()
        }

    /** Why the score stops after [action]: the player's exit, or the run moving on by itself. */
    fun reasonFor(action: RunAction?): String = if (action is RunAction.Exit) REASON_EXIT else REASON_NEXT
}
