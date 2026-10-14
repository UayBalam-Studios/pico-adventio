package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.AchievementConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-13 (ProgressReducerTest) and FR-14 (AchievementPolicyTest). */
class ProgressReducerTest {
    private val grove = "fantasy-sunlit-grove"

    @Test
    fun runsWinsAndLosses() {
        var p = ProgressReducer.finished(Progress(), grove, "aldric", Difficulty.NORMAL, won = true, nowEpochMs = 10).progress
        p = ProgressReducer.finished(p, grove, "rook", Difficulty.NORMAL, won = false, nowEpochMs = 20).progress
        assertEquals(2, p.runs)
        assertEquals(1, p.wins)
        assertEquals(1, p.losses)
        assertEquals(StoryRecord(Difficulty.NORMAL, wins = 1, firstAtEpochMs = 10), p.completed[grove])
    }

    @Test
    fun bestDifficulty_keepsHardOverNormal() {
        var p = ProgressReducer.finished(Progress(), grove, "aldric", Difficulty.HARD, won = true, nowEpochMs = 10).progress
        p = ProgressReducer.finished(p, grove, "aldric", Difficulty.NORMAL, won = true, nowEpochMs = 20).progress
        assertEquals(StoryRecord(Difficulty.HARD, wins = 2, firstAtEpochMs = 10), p.completed[grove])
    }

    @Test
    fun storyCompleted_isFirstOnlyOnce() {
        val first = ProgressReducer.finished(Progress(), grove, "aldric", Difficulty.EASY, won = true, nowEpochMs = 1)
        val second = ProgressReducer.finished(first.progress, grove, "aldric", Difficulty.EASY, won = true, nowEpochMs = 2)
        assertEquals(listOf(true, false), listOf(first, second).map { step -> step.events.single().fields.first { it.first == "first" }.second })
    }

    @Test
    fun gambleRescue_incrementsRescuesAndGambleSaves() {
        var p = ProgressReducer.rescued(Progress(), AbilityKind.GAMBLE, saved = true).progress
        p = ProgressReducer.rescued(p, AbilityKind.GUARD, saved = true).progress
        p = ProgressReducer.rescued(p, AbilityKind.GAMBLE, saved = false).progress
        assertEquals(2, p.rescues)
        assertEquals(1, p.gambleSaves)
    }

    @Test
    fun companionWins_collectDistinctIds() {
        var p = Progress()
        listOf("rook", "rook", "mara").forEach { p = ProgressReducer.finished(p, grove, it, Difficulty.NORMAL, won = true, nowEpochMs = 0).progress }
        assertEquals(setOf("rook", "mara"), p.companionWins)
    }

    @Test
    fun reset_keepsAchievements() {
        val p = Progress(runs = 3, wins = 2, rescues = 1, achievements = listOf(AchievementId.FIRST_WIN), achievementsPending = listOf(AchievementId.FIRST_WIN))
        assertEquals(Progress(achievements = listOf(AchievementId.FIRST_WIN), achievementsPending = listOf(AchievementId.FIRST_WIN)), ProgressReducer.reset(p))
    }
}

class AchievementPolicyTest {
    private fun unlocked(p: Progress) = AchievementPolicy.evaluate(p).unlocked

    private fun won(vararg ids: String, best: Difficulty = Difficulty.NORMAL) = ids.associateWith { StoryRecord(best, 1, 0) }

    @Test
    fun eachRow_unlocksFromMinimalProgress() {
        assertEquals(listOf(AchievementId.FIRST_WIN), unlocked(Progress(wins = 1)))
        assertEquals(listOf(AchievementId.RESCUED), unlocked(Progress(rescues = 1)))
        assertEquals(listOf(AchievementId.LUCKY_BREAK), unlocked(Progress(gambleSaves = 1)))
        assertEquals(listOf(AchievementId.HARD_WIN), unlocked(Progress(completed = won("fantasy-sunlit-grove", best = Difficulty.HARD))))
        assertEquals(listOf(AchievementId.FULL_PARTY), unlocked(Progress(companionWins = AchievementConfig.FULL_PARTY.toSet())))
        assertEquals(listOf(AchievementId.EVERY_PATH), unlocked(Progress(completed = won(*AchievementConfig.EVERY_PATH.toTypedArray()))))
    }

    @Test
    fun nothingUnlocksTwice() {
        val first = AchievementPolicy.evaluate(Progress(wins = 1))
        assertEquals(listOf(AchievementId.FIRST_WIN), first.unlocked)
        assertEquals(emptyList<AchievementId>(), AchievementPolicy.evaluate(first.progress).unlocked)
    }

    @Test
    fun fullParty_needsAllThree() {
        assertTrue(AchievementId.FULL_PARTY !in unlocked(Progress(companionWins = setOf("aldric", "rook"))))
    }

    @Test
    fun everyPath_needsAllSixConfiguredIds() {
        val fivePlusUnknown = won(*AchievementConfig.EVERY_PATH.take(5).toTypedArray(), "fantasy-drowned-library")
        assertTrue(AchievementId.EVERY_PATH !in unlocked(Progress(completed = fivePlusUnknown)))
    }

    @Test
    fun newlyUnlocked_landInPending() {
        val result = AchievementPolicy.evaluate(Progress(wins = 1, rescues = 1))
        assertEquals(listOf(AchievementId.FIRST_WIN, AchievementId.RESCUED), result.progress.achievementsPending)
        assertEquals(result.progress.achievements, result.progress.achievementsPending)
    }
}
