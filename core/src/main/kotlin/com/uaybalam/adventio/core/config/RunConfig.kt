package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.run.Difficulty

/** Difficulty rules (FR-03). Phase 2 adds the run timings (FR-06). */
object RunConfig {
    const val DECISION_MS = 20_000L
    const val GAMBLE_WIN_CHANCE = 0.5

    fun charges(difficulty: Difficulty): Int = if (difficulty == Difficulty.EASY) 2 else 1

    fun hintsShown(difficulty: Difficulty): Boolean = difficulty == Difficulty.EASY

    fun decisionMs(difficulty: Difficulty): Long? = if (difficulty == Difficulty.HARD) DECISION_MS else null
}
