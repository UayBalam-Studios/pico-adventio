package com.uaybalam.adventio.domain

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

/** Applies ProgressReducer (FR-13) and keeps the result in the store. Main thread only. */
class ProgressRepository(
    private val store: ProgressStore,
    private val epochClock: () -> Long,
) {
    private val _progress = MutableStateFlow(store.load())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    fun recordFinished(setup: RunSetup, won: Boolean) {
        apply(ProgressReducer.finished(_progress.value, setup.storyId, setup.difficulty, won, epochClock()))
    }

    /** DBG `complete_story`: records a win without playing it. */
    fun recordWin(storyId: String, difficulty: Difficulty) {
        apply(ProgressReducer.finished(_progress.value, storyId, difficulty, won = true, nowEpochMs = epochClock()))
    }

    /** FR-23 Reset progress: the won stories and the stats are cleared. */
    fun reset() {
        save(ProgressReducer.reset())
    }

    private fun apply(step: ProgressStep) {
        step.events.forEach(CyLog::evt)
        save(step.progress)
    }

    private fun save(progress: Progress) {
        _progress.value = progress
        store.save(progress)
    }
}
