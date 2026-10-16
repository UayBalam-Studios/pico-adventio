package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.nav.LobbySelection
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-13, FR-23 Reset progress, and the last picks (FR-02, DATA-03). */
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

    @Test
    fun reset_clearsEveryFr23Field() {
        val reset = ProgressReducer.reset()
        assertEquals(listOf(0, 0, 0), listOf(reset.runs, reset.wins, reset.losses))
        assertEquals(emptyMap<String, StoryRecord>(), reset.completed)
        assertEquals(LastPicks(), reset.last)
    }

    @Test
    fun picks_becomeTheLastPicks() {
        val selection = LobbySelection().withDifficulty(Difficulty.HARD).withCompanion("mara").withStory("scifi-red-dust", "SCIFI")
        val picked = ProgressReducer.picked(Progress(runs = 4), selection)
        assertEquals(LastPicks(Difficulty.HARD, "mara", "SCIFI"), picked.last)
        assertEquals(4, picked.runs)
    }

    @Test
    fun wonCount_ignoresStoriesThatNoLongerExist() {
        var p = ProgressReducer.finished(Progress(), "fantasy-deleted", Difficulty.NORMAL, won = true, nowEpochMs = 1).progress
        p = ProgressReducer.finished(p, grove, Difficulty.NORMAL, won = true, nowEpochMs = 2).progress
        assertEquals(1, p.wonCount(setOf(grove, "scifi-red-dust")))
        assertEquals(2, p.completed.size)
    }

    @Test
    fun lastPicks_dropAMissingCompanionAndAnUnplayableGenre() {
        val last = LastPicks(Difficulty.HARD, "mara", "ACTION")
        assertEquals(LobbySelection(Difficulty.HARD, "mara", "ACTION"), last.toSelection(setOf("aldric", "mara"), setOf("FANTASY", "ACTION")))
        assertEquals(LobbySelection(Difficulty.HARD), last.toSelection(setOf("aldric"), setOf("FANTASY")))
        assertEquals(LobbySelection(), LastPicks().toSelection(setOf("aldric"), setOf("FANTASY")))
    }
}
