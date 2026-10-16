package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.progress.ProgressReducer
import com.uaybalam.adventio.core.progress.ProgressStep
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.data.StoreQueue
import com.uaybalam.adventio.data.progress.Loaded
import com.uaybalam.adventio.data.progress.ProgressStore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Applies ProgressReducer (FR-13) and keeps the result in `progress.json` (DATA-03). The file is read on IO as soon
 * as the app starts (`progress_loaded`); every change is applied on the store's queue and saved right away
 * (`progress_saved`). Changes can be asked for from any thread.
 */
class ProgressRepository(
    private val store: ProgressStore,
    scope: CoroutineScope,
    private val clock: () -> Long,
    private val epochClock: () -> Long,
) {
    private val queue = StoreQueue("progress", scope)
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        queue.post(::load)
    }

    fun recordFinished(setup: RunSetup, won: Boolean) {
        change { ProgressReducer.finished(it, setup.storyId, setup.difficulty, won, epochClock()) }
    }

    /** DBG `complete_story`: records a win without playing it. */
    fun recordWin(storyId: String, difficulty: Difficulty) {
        change { ProgressReducer.finished(it, storyId, difficulty, won = true, nowEpochMs = epochClock()) }
    }

    /** FR-02, DATA-03: the lobby picks become the next session's defaults. */
    fun recordPicks(selection: LobbySelection) {
        change { ProgressStep(ProgressReducer.picked(it, selection)) }
    }

    /** FR-23 Reset progress: the won stories, the stats and the last picks are cleared. */
    fun reset() {
        change { ProgressStep(ProgressReducer.reset()) }
    }

    private fun load() {
        val startedAt = clock()
        val loaded =
            try {
                store.load()
            } catch (e: Exception) {
                Loaded(Progress(), corrupt = true, detail = "${e.javaClass.simpleName}: ${e.message}")
            }
        _progress.value = loaded.value
        _loaded.value = true
        val fields =
            listOfNotNull(
                "runs" to loaded.value.runs,
                "wins" to loaded.value.wins,
                "completed" to loaded.value.completed.size,
                "corrupt" to loaded.corrupt,
                "ms" to clock() - startedAt,
                loaded.detail?.let { "detail" to it },
            )
        CyLog.evt("progress_loaded", *fields.toTypedArray())
    }

    private fun change(reduce: (Progress) -> ProgressStep) {
        queue.post {
            val current = _progress.value
            val step = reduce(current)
            step.events.forEach(CyLog::evt)
            if (step.progress != current) {
                _progress.value = step.progress
                val startedAt = clock()
                store.save(step.progress)
                CyLog.evt("progress_saved", "runs" to step.progress.runs, "completed" to step.progress.completed.size, "ms" to clock() - startedAt)
            }
        }
    }
}
