package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.Fixtures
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

    @Test
    fun valuesThatDontFitTheRules_areInvalid() {
        listOf(
            snapshot.copy(scene = 3),
            snapshot.copy(chargesLeft = 2),
            snapshot.copy(revealedScenes = setOf(1)),
            snapshot.copy(rngDraws = 3),
        ).forEach { assertEquals(it.toString(), SnapshotPolicy.INVALID, check(it)) }
        assertNull(check(snapshot.copy(difficulty = Difficulty.EASY, chargesLeft = 2)))
        assertNull(check(snapshot.copy(scene = 2, rngDraws = 4, revealedScenes = setOf(0, 1))))
    }
}
