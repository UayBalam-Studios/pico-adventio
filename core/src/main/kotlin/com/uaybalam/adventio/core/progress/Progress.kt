package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty

/**
 * A won story (FR-13): the best difficulty it was won on, how often, and when it was first won. A story has one
 * difficulty since 2026-10-20, so [best] is that one unless the story's difficulty changed between wins.
 */
data class StoryRecord(val best: Difficulty, val wins: Int, val firstAtEpochMs: Long)

/**
 * The last setup picks (DATA-03 `last`), the lobby's defaults from Phase 3 (FR-02). DATA-03 keeps no story, and no
 * difficulty since the stories set their own (2026-10-20).
 */
data class LastPicks(
    val companionId: String? = null,
    val genreId: String? = null,
) {
    /** The lobby's starting selection: a companion that no longer exists and a genre with no playable story are dropped. */
    fun toSelection(companionIds: Set<String>, playableGenreIds: Set<String>): LobbySelection =
        LobbySelection(
            companionId = companionId?.takeIf { it in companionIds },
            genreId = genreId?.takeIf { it in playableGenreIds },
        )

    companion object {
        fun of(selection: LobbySelection): LastPicks = LastPicks(selection.companionId, selection.genreId)
    }
}

/**
 * The player's progress (FR-13, DATA-03), saved in `progress.json` from Phase 3. Achievements are descoped, and so
 * are the counters that only fed them (companion wins, rescues, gamble saves).
 */
data class Progress(
    val runs: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val completed: Map<String, StoryRecord> = emptyMap(),
    val last: LastPicks = LastPicks(),
) {
    /** The won stories among [storyIds]. A story deleted from the content no longer counts, though its record stays. */
    fun wonCount(storyIds: Set<String>): Int = completed.keys.count { it in storyIds }
}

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

    /** FR-02, DATA-03: the selection's companion and genre become the next session's defaults. */
    fun picked(progress: Progress, selection: LobbySelection): Progress = progress.copy(last = LastPicks.of(selection))

    /** FR-23 Reset progress: clears the won stories, the stats and the last picks. */
    fun reset(): Progress = Progress()
}
