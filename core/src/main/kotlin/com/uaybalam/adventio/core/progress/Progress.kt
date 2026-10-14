package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.Difficulty

/** A won story (FR-13): the best difficulty it was won on, how often, and when it was first won. */
data class StoryRecord(val best: Difficulty, val wins: Int, val firstAtEpochMs: Long)

/**
 * The player's progress (FR-13, DATA-03); Phase 2 keeps it in memory, Phase 3 persists it. Achievements are
 * descoped, and so are the counters that only fed them (companion wins, rescues, gamble saves).
 */
data class Progress(
    val runs: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val completed: Map<String, StoryRecord> = emptyMap(),
)

/** A reducer step: the new progress and the events it emits. */
data class ProgressStep(val progress: Progress, val events: List<Evt> = emptyList())

/** FR-13, pure. */
object ProgressReducer {
    fun finished(
        progress: Progress,
        storyId: String,
        difficulty: Difficulty,
        won: Boolean,
        nowEpochMs: Long,
    ): ProgressStep {
        if (!won) return ProgressStep(progress.copy(runs = progress.runs + 1, losses = progress.losses + 1))
        val previous = progress.completed[storyId]
        val record =
            StoryRecord(
                best = if (previous == null || difficulty > previous.best) difficulty else previous.best,
                wins = (previous?.wins ?: 0) + 1,
                firstAtEpochMs = previous?.firstAtEpochMs ?: nowEpochMs,
            )
        val next =
            progress.copy(
                runs = progress.runs + 1,
                wins = progress.wins + 1,
                completed = progress.completed + (storyId to record),
            )
        val event = Evt("story_completed", "id" to storyId, "first" to (previous == null), "difficulty" to difficulty.name)
        return ProgressStep(next, listOf(event))
    }

    /** FR-23 Reset progress: clears the won stories and the stats. */
    fun reset(): Progress = Progress()
}
