package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.AchievementConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.Difficulty

/** The six achievements (§6.11), by their PICO API names. */
enum class AchievementId { FIRST_WIN, RESCUED, LUCKY_BREAK, HARD_WIN, FULL_PARTY, EVERY_PATH }

/** A won story (FR-13): the best difficulty it was won on, how often, and when it was first won. */
data class StoryRecord(val best: Difficulty, val wins: Int, val firstAtEpochMs: Long)

/** The player's progress (FR-13, DATA-03); Phase 2 keeps it in memory, Phase 3 persists it. */
data class Progress(
    val runs: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val completed: Map<String, StoryRecord> = emptyMap(),
    val companionWins: Set<String> = emptySet(),
    val rescues: Int = 0,
    val gambleSaves: Int = 0,
    /** Unlock order. */
    val achievements: List<AchievementId> = emptyList(),
    /** Unlocked but not yet reported to PICO platform services (Phase 6). */
    val achievementsPending: List<AchievementId> = emptyList(),
)

/** A reducer step: the new progress and the events it emits. */
data class ProgressStep(val progress: Progress, val events: List<Evt> = emptyList())

/** FR-13, pure. */
object ProgressReducer {
    fun finished(
        progress: Progress,
        storyId: String,
        companionId: String,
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
                companionWins = progress.companionWins + companionId,
            )
        val event = Evt("story_completed", "id" to storyId, "first" to (previous == null), "difficulty" to difficulty.name)
        return ProgressStep(next, listOf(event))
    }

    fun rescued(progress: Progress, kind: AbilityKind, saved: Boolean): ProgressStep {
        if (!saved) return ProgressStep(progress)
        return ProgressStep(
            progress.copy(
                rescues = progress.rescues + 1,
                gambleSaves = progress.gambleSaves + if (kind == AbilityKind.GAMBLE) 1 else 0,
            ),
        )
    }

    /** FR-23 Reset progress: clears stories and stats, keeps achievements (and their pending reports). */
    fun reset(progress: Progress): Progress = Progress(achievements = progress.achievements, achievementsPending = progress.achievementsPending)
}

/** FR-14, pure: evaluated after every progress change; each id unlocks at most once. */
object AchievementPolicy {
    data class Result(val progress: Progress, val unlocked: List<AchievementId>)

    fun evaluate(
        progress: Progress,
        fullParty: List<String> = AchievementConfig.FULL_PARTY,
        everyPath: List<String> = AchievementConfig.EVERY_PATH,
    ): Result {
        val met =
            AchievementId.entries.filter { id ->
                when (id) {
                    AchievementId.FIRST_WIN -> progress.wins >= 1
                    AchievementId.RESCUED -> progress.rescues >= 1
                    AchievementId.LUCKY_BREAK -> progress.gambleSaves >= 1
                    AchievementId.HARD_WIN -> progress.completed.values.any { it.best == Difficulty.HARD }
                    AchievementId.FULL_PARTY -> progress.companionWins.containsAll(fullParty)
                    AchievementId.EVERY_PATH -> progress.completed.keys.containsAll(everyPath)
                }
            }
        val unlocked = met.filterNot { it in progress.achievements }
        if (unlocked.isEmpty()) return Result(progress, emptyList())
        return Result(
            progress.copy(achievements = progress.achievements + unlocked, achievementsPending = progress.achievementsPending + unlocked),
            unlocked,
        )
    }
}
