package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ContentBundle
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.core.run.SceneStart
import kotlin.math.abs

/**
 * A run saved for Resume (FR-22, DATA-04): its setup and the run as it stood when scene [scene] began, so it is
 * restored at PRESENT([scene]). [rngDraws] counts only FR-05 step-2 draws (GAMBLE rolls and Hard-timeout picks);
 * the option orders are drawn again from [seed]. Achievements are descoped, so there is no `earned` list.
 */
data class RunSnapshot(
    val runId: String,
    val storyId: String,
    val companionId: String,
    val difficulty: Difficulty,
    val seed: Long,
    val runNumber: Int,
    val scene: Int,
    val chargesLeft: Int,
    val revealedScenes: Set<Int>,
    val rngDraws: Int,
    val savedAtEpochMs: Long,
) {
    val setup: RunSetup get() = RunSetup(runId, storyId, companionId, difficulty, seed, runNumber)

    val sceneStart: SceneStart get() = SceneStart(scene, chargesLeft, revealedScenes, rngDraws)

    companion object {
        fun of(setup: RunSetup, start: SceneStart, savedAtEpochMs: Long): RunSnapshot =
            RunSnapshot(
                runId = setup.runId,
                storyId = setup.storyId,
                companionId = setup.companionId,
                difficulty = setup.difficulty,
                seed = setup.seed,
                runNumber = setup.runNumber,
                scene = start.scene,
                chargesLeft = start.charges,
                revealedScenes = start.revealed,
                rngDraws = start.rngDraws,
                savedAtEpochMs = savedAtEpochMs,
            )
    }
}

/** FR-22: whether a saved run can be resumed with the content that is loaded now. */
object SnapshotPolicy {
    const val EXPIRED = "expired"
    const val STORY_MISSING = "story_missing"

    /** The story's difficulty was changed in the content since the run was saved (2026-10-20). */
    const val DIFFICULTY_CHANGED = "difficulty_changed"
    const val COMPANION_MISSING = "companion_missing"
    const val INVALID = "invalid"

    /** A scene draws at most one Hard-timeout pick and one GAMBLE roll (FR-05 step 2). */
    private const val MAX_DRAWS_PER_SCENE = 2

    /** A story's gate (2026-11-25) draws at most one GAMBLE roll, when its loss is rescued, before scene 1. */
    private const val MAX_GATE_DRAWS = 1

    /** A story's breach (2026-11-27) draws at most one GAMBLE roll too, before the scene after it. */
    private const val MAX_BREACH_DRAWS = 1

    /**
     * Null when [snapshot] can be resumed; otherwise the `snapshot_cleared` reason. A snapshot is too old more
     * than RESUME_MAX_AGE_MS after it was saved, or more than that before (the clock was changed since). Its
     * values must fit the story and difficulty: an earlier scene's draws can't be more than the rules allow, so a
     * damaged file can't make the restore replay billions of draws.
     */
    fun check(snapshot: RunSnapshot, nowEpochMs: Long, bundle: ContentBundle): String? {
        if (abs(nowEpochMs - snapshot.savedAtEpochMs) > RunConfig.RESUME_MAX_AGE_MS) return EXPIRED
        val story = bundle.story(snapshot.storyId) ?: return STORY_MISSING
        if (story.level != snapshot.difficulty) return DIFFICULTY_CHANGED
        val companion = bundle.companion(snapshot.companionId) ?: return COMPANION_MISSING
        val fits =
            snapshot.scene in story.scenes.indices &&
                snapshot.chargesLeft in 0..AbilityRules.charges(snapshot.difficulty) &&
                snapshot.revealedScenes.all { it in 0 until snapshot.scene } &&
                snapshot.rngDraws in 0..MAX_DRAWS_PER_SCENE * snapshot.scene + (if (story.gate != null) MAX_GATE_DRAWS else 0) + breachDraws(story, snapshot.scene) &&
                companion.ability.abilityKind != null
        return if (fits) null else INVALID
    }

    /** The breach's roll counts for the scenes after it (2026-11-27). */
    private fun breachDraws(
        story: Story,
        scene: Int,
    ): Int = if ((story.breachScene ?: Int.MAX_VALUE) < scene) MAX_BREACH_DRAWS else 0
}
