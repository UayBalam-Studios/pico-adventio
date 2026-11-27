package com.uaybalam.adventio.core.music

import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

/**
 * A story's score (the human's request, 2026-10-28; a deviation from PRD D-02, D-27 and AUD-03): the story's `music`
 * names `music/<name>.mp3`, which loops under the whole run, from the intro through the results. It stops when the
 * story ends (an exit, the results' routes back to setup, a closed window), and the run's pause pauses it. Restart,
 * Play again and Try again begin a new run of the same story, and the player carries the score on through them.
 *
 * A story's `openingMusic` (the human's request, 2026-11-26) plays instead through its opening ([opening]): the intro,
 * the gate, and a gate loss (through its results, if no one comes to the rescue, since the story never started). The
 * score takes over at the prelude, or scene 1, with a crossfade; a new run goes back to the opening music the same way.
 */
object MusicMoments {
    /** Whether a run in [phase] has its score: from the intro to the results; not before it starts, nor once abandoned. */
    fun on(phase: RunPhase): Boolean = phase !is RunPhase.Idle && phase !is RunPhase.Abandoned

    /** Whether [phase] is the story's opening, before its prelude or first scene: the intro, the gate and a gate loss. */
    fun opening(phase: RunPhase): Boolean =
        when (phase) {
            RunPhase.Intro, RunPhase.Gate -> true
            is RunPhase.Danger, is RunPhase.Rescue, is RunPhase.Lost -> phase.scene == null
            else -> false
        }
}

/**
 * What the run wants from the music player: the [track] (the story's opening music through its opening, its score
 * otherwise; null for none: a story without a score, a run not started or abandoned, or Music off) and whether the run
 * is [paused].
 */
data class MusicState(val track: String? = null, val paused: Boolean = false) {
    companion object {
        fun of(
            phase: RunPhase,
            story: Story,
            paused: Boolean,
            musicOn: Boolean,
        ): MusicState {
            if (!musicOn || !MusicMoments.on(phase)) return MusicState(null, paused)
            return MusicState(story.openingMusic?.takeIf { MusicMoments.opening(phase) } ?: story.music, paused)
        }
    }
}

sealed interface MusicCommand {
    /**
     * Plays [track] looping: the track the player already holds carries on, and another one takes over with a crossfade
     * (2026-11-26); a score that starts while the run is paused waits for RESUME.
     */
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
     * What the player does when the run goes from [from] to [to]: one track giving way to another is a single Play, which
     * the player crossfades (the opening music into the score, 2026-11-26); otherwise a track starting plays, one ending
     * stops ([reason]), the same track keeps playing, and a pause or resume follows the run's.
     */
    fun commands(
        from: MusicState,
        to: MusicState,
        reason: String,
    ): List<MusicCommand> =
        when {
            from.track != null && to.track != null && from.track != to.track -> listOf(MusicCommand.Play(to.track, to.paused))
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
