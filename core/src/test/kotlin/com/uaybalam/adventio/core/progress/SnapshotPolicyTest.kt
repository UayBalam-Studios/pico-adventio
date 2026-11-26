package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.StoryGate
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** FR-22: which saved runs the Title offers for Resume. */
class SnapshotPolicyTest {
    private val bundle = ContentBundle(Fixtures.genres, Fixtures.companions, listOf(Fixtures.sunlitGrove), Fixtures.catalog)
    private val savedAt = 1_760_000_000_000L
    private val snapshot =
        RunSnapshot(
            runId = "run-1",
            storyId = "fantasy-sunlit-grove",
            companionId = "aldric",
            difficulty = Difficulty.NORMAL,
            seed = 4242L,
            runNumber = 1,
            scene = 1,
            chargesLeft = 0,
            revealedScenes = setOf(0),
            rngDraws = 0,
            savedAtEpochMs = savedAt,
        )

    private fun check(candidate: RunSnapshot, now: Long = savedAt): String? = SnapshotPolicy.check(candidate, now, bundle)

    @Test
    fun aFreshSnapshot_isKept() {
        assertNull(check(snapshot, savedAt + 60_000))
    }

    @Test
    fun aSnapshot_expiresAfter24Hours() {
        assertNull(check(snapshot, savedAt + RunConfig.RESUME_MAX_AGE_MS))
        assertEquals(SnapshotPolicy.EXPIRED, check(snapshot, savedAt + RunConfig.RESUME_MAX_AGE_MS + 1))
        // Saved more than a day "in the future": the clock was changed since, so its age is unknown.
        assertEquals(SnapshotPolicy.EXPIRED, check(snapshot, savedAt - RunConfig.RESUME_MAX_AGE_MS - 1))
    }

    @Test
    fun aDeletedStoryOrCompanion_discardsIt() {
        assertEquals(SnapshotPolicy.STORY_MISSING, check(snapshot.copy(storyId = "fantasy-gone")))
        assertEquals(SnapshotPolicy.COMPANION_MISSING, check(snapshot.copy(companionId = "nobody")))
    }

    /** The difficulty is the story's (2026-10-20): a run saved before its story's difficulty changed can't resume. */
    @Test
    fun aStoryWhoseDifficultyChanged_discardsIt() {
        assertEquals(SnapshotPolicy.DIFFICULTY_CHANGED, check(snapshot.copy(difficulty = Difficulty.HARD)))
        val easy = bundle.copy(stories = listOf(Fixtures.sunlitGrove.copy(difficulty = "EASY")))
        assertEquals(SnapshotPolicy.DIFFICULTY_CHANGED, SnapshotPolicy.check(snapshot, savedAt, easy))
        assertNull(SnapshotPolicy.check(snapshot.copy(difficulty = Difficulty.EASY, chargesLeft = 2), savedAt, easy))
    }

    @Test
    fun valuesThatDontFitTheRules_areInvalid() {
        listOf(
            snapshot.copy(scene = 3),
            snapshot.copy(chargesLeft = 2),
            snapshot.copy(revealedScenes = setOf(1)),
            snapshot.copy(rngDraws = 3),
        ).forEach { assertEquals(it.toString(), SnapshotPolicy.INVALID, check(it)) }
        assertNull(check(snapshot.copy(scene = 2, rngDraws = 4, revealedScenes = setOf(0, 1))))
    }

    /** A story's gate (2026-11-25) may draw one GAMBLE roll before scene 1, so its saved runs may carry one more draw. */
    @Test
    fun aGatesRoll_fitsTheRules() {
        val gated = Fixtures.sunlitGrove.copy(gate = StoryGate("GATE", "Bar it!", "They pour in.", "the gate bursts open"))
        val withGate = ContentBundle(Fixtures.genres, Fixtures.companions, listOf(gated), Fixtures.catalog)
        val atScene1 = snapshot.copy(scene = 0, revealedScenes = emptySet(), rngDraws = 1)
        assertEquals(SnapshotPolicy.INVALID, check(atScene1))
        assertNull(SnapshotPolicy.check(atScene1, savedAt, withGate))
        assertEquals(SnapshotPolicy.INVALID, SnapshotPolicy.check(atScene1.copy(rngDraws = 2), savedAt, withGate))
    }
}
