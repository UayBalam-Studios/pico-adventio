package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-13. */
class ProgressReducerTest {
    private val grove = "fantasy-sunlit-grove"

    private fun firstFlag(step: ProgressStep): Any? = step.events.single().fields.first { it.first == "first" }.second

    @Test
    fun runsWinsAndLosses() {
        var p = ProgressReducer.finished(Progress(), grove, Difficulty.NORMAL, won = true, nowEpochMs = 10).progress
        p = ProgressReducer.finished(p, grove, Difficulty.NORMAL, won = false, nowEpochMs = 20).progress
        assertEquals(2, p.runs)
        assertEquals(1, p.wins)
        assertEquals(1, p.losses)
        assertEquals(StoryRecord(Difficulty.NORMAL, wins = 1, firstAtEpochMs = 10), p.completed[grove])
    }

    @Test
    fun bestDifficulty_keepsHardOverNormal() {
        var p = ProgressReducer.finished(Progress(), grove, Difficulty.HARD, won = true, nowEpochMs = 10).progress
        p = ProgressReducer.finished(p, grove, Difficulty.NORMAL, won = true, nowEpochMs = 20).progress
        assertEquals(StoryRecord(Difficulty.HARD, wins = 2, firstAtEpochMs = 10), p.completed[grove])
    }

    @Test
    fun storyCompleted_isFirstOnlyOnce() {
        val first = ProgressReducer.finished(Progress(), grove, Difficulty.EASY, won = true, nowEpochMs = 1)
        val second = ProgressReducer.finished(first.progress, grove, Difficulty.EASY, won = true, nowEpochMs = 2)
        assertEquals(listOf(true, false), listOf(first, second).map(::firstFlag))
    }

    @Test
    fun reset_makesTheNextWinFirstAgain() {
        val won = ProgressReducer.finished(Progress(), grove, Difficulty.NORMAL, won = true, nowEpochMs = 1).progress
        assertEquals(1, won.completed.size)
        val afterReset = ProgressReducer.finished(ProgressReducer.reset(), grove, Difficulty.NORMAL, won = true, nowEpochMs = 2)
        assertEquals(true, firstFlag(afterReset))
        assertEquals(1, afterReset.progress.runs)
    }
}
