package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunPhase

/**
 * When a story's swinging props move (2026-10-22): the story lists moments (`intro`, `prelude`, scene ids, `epilogue`) and each
 * run phase belongs to one of them. The results (Won, Lost) and anything outside a run belong to none, so the props
 * come to rest as a run ends, a loss's fade to black included. The gate (2026-11-25) belongs to the intro, whose alarm
 * its bells keep ringing; a gate loss's DANGER belongs to none. GUARD's catch (RESCUE, 2026-11-28) and the cards dealt
 * again after it belong to their scene.
 */
object SwingMoments {
    fun of(phase: RunPhase, story: Story): String? =
        when (phase) {
            RunPhase.Intro, RunPhase.Gate -> ClipIds.INTRO
            RunPhase.Prelude -> ClipIds.PRELUDE
            RunPhase.Epilogue -> ClipIds.EPILOGUE
            is RunPhase.Lost -> null
            else -> phase.scene?.let { story.scenes.getOrNull(it)?.id }
        }

    /** Whether the props swing in [phase]; [during] is the story's list unless DBG `swing_during` replaces it. */
    fun on(phase: RunPhase, story: Story, during: List<String> = story.swingDuring): Boolean = of(phase, story)?.let { it in during } ?: false
}

/** The props' swing (2026-10-22): [wanted] by the story's moment, kept still by Reduce Motion, frozen by a pause. */
data class SwingState(val wanted: Boolean = false, val reduceMotion: Boolean = false, val paused: Boolean = false) {
    val moving: Boolean get() = wanted && !reduceMotion
}

/** START eases the swinging parts into their swing and SETTLE back to rest; PAUSE and RESUME freeze and continue one. */
enum class SwingCommand { START, SETTLE, PAUSE, RESUME }

object SwingControl {
    /** What the swinging parts do when the state goes from [from] to [to]; a swing that starts while paused starts frozen. */
    fun commands(from: SwingState, to: SwingState): List<SwingCommand> =
        when {
            !from.moving && to.moving -> if (to.paused) listOf(SwingCommand.START, SwingCommand.PAUSE) else listOf(SwingCommand.START)
            from.moving && !to.moving -> listOf(SwingCommand.SETTLE)
            to.moving && !from.paused && to.paused -> listOf(SwingCommand.PAUSE)
            to.moving && from.paused && !to.paused -> listOf(SwingCommand.RESUME)
            else -> emptyList()
        }

    /** A swinging part's pivot: the top centre of its bounds ([min], [max]), in its parent's frame. */
    fun pivot(min: Vec3, max: Vec3): Vec3 = Vec3((min.x + max.x) / 2f, max.y, (min.z + max.z) / 2f)

    /**
     * How far into its first sweep (half of [periodS]) the [index]th swinging part starts, in seconds: each one [step]
     * of a sweep after the one before, so two bells don't swing in step.
     */
    fun offsetS(index: Int, periodS: Float, step: Float): Float = (index * step % 1f) * periodS / 2f
}
