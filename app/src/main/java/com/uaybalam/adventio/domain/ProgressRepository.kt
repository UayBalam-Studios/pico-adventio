package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.progress.AchievementId
import com.uaybalam.adventio.core.progress.AchievementPolicy
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.progress.ProgressReducer
import com.uaybalam.adventio.core.progress.ProgressStep
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.data.progress.ProgressStore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Applies ProgressReducer and AchievementPolicy (FR-13, FR-14) and keeps the result in the store. Every
 * change returns the achievements it unlocked, so the run can show them on Results (UI-16). Main thread only.
 */
class ProgressRepository(
    private val store: ProgressStore,
    private val epochClock: () -> Long,
) {
    private val _progress = MutableStateFlow(store.load())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    fun recordRescue(runId: String, kind: AbilityKind, saved: Boolean): List<AchievementId> =
        apply(runId, ProgressReducer.rescued(_progress.value, kind, saved))

    fun recordFinished(setup: RunSetup, won: Boolean): List<AchievementId> =
        apply(setup.runId, ProgressReducer.finished(_progress.value, setup.storyId, setup.companionId, setup.difficulty, won, epochClock()))

    /** DBG `complete_story`: records a win without playing it. */
    fun recordWin(storyId: String, companionId: String, difficulty: Difficulty): List<AchievementId> =
        apply(null, ProgressReducer.finished(_progress.value, storyId, companionId, difficulty, won = true, nowEpochMs = epochClock()))

    /** FR-23 Reset progress: stories and stats are cleared, achievements stay. */
    fun reset() {
        save(ProgressReducer.reset(_progress.value))
    }

    private fun apply(runId: String?, step: ProgressStep): List<AchievementId> {
        step.events.forEach(CyLog::evt)
        val result = AchievementPolicy.evaluate(step.progress)
        result.unlocked.forEach { CyLog.evt("achievement_unlocked", "id" to it.name, "run" to runId) }
        save(result.progress)
        return result.unlocked
    }

    private fun save(progress: Progress) {
        _progress.value = progress
        store.save(progress)
    }
}
