package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.Progress

/** Where progress lives (TECH-05). Phase 2 keeps it in memory; Phase 3 adds `FileProgressStore` (DATA-03). */
interface ProgressStore {
    fun load(): Progress

    fun save(progress: Progress)
}

class InMemoryProgressStore : ProgressStore {
    private var progress = Progress()

    override fun load(): Progress = progress

    override fun save(progress: Progress) {
        this.progress = progress
    }
}
