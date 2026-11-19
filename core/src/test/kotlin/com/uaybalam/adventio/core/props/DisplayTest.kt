package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.DisplayConfigCore
import com.uaybalam.adventio.core.props.DisplayCommand.Power
import com.uaybalam.adventio.core.props.DisplayCommand.ZoomPause
import com.uaybalam.adventio.core.props.DisplayCommand.ZoomResume
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunDriver
import com.uaybalam.adventio.core.run.RunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A prop's display (2026-11-09: Nine's eye on Arcology Nine's tower) over fixture runs, worked out after every action
 * as StoryDirector and TheaterSession work it out: on through the story, shut down from a won run's epilogue, back on
 * for a new run; its zoom frozen by a pause and held by Reduce Motion, which also turns the flicker into a fade.
 */
class DisplayTest {
    /** A run whose display is worked out after every action; [drain] returns the display's commands since the last call. */
    private class Lit(val run: RunDriver, var state: DisplayState = DisplayState()) {
        private val commands = mutableListOf<DisplayCommand>()

        fun act(action: RunAction): Lit = apply {
            run.act(action)
            update(state.reduceMotion)
        }

        fun update(reduceMotion: Boolean): Lit = apply {
            val next = DisplayState(DisplayMoments.on(run.phase), run.state.paused, reduceMotion)
            commands += DisplayControl.commands(state, next)
            state = next
        }

        fun start() = act(RunAction.Start(run.now))

        fun tick() = apply { run.state.deadlineAtMs?.let { run.at(it) } }.act(RunAction.Tick(run.now))

        fun press() = act(RunAction.Continue(run.now))

        fun proceed() = tick().press()

        fun choose(optionId: String) = act(RunAction.Choose(optionId, run.now))

        fun pause(reason: PauseReason) = act(RunAction.Pause(reason, run.now))

        fun resume(reason: PauseReason) = act(RunAction.Resume(reason, run.now))

        /** From the intro to the last scene's safe outcome (the Sunlit Grove's safe path). */
        fun toLastSafe() = apply {
            proceed().tick().choose("s1-a").tick().proceed().tick().choose("s2-a").tick().proceed().tick().choose("s3-b").tick()
        }

        fun drain(): List<DisplayCommand> = commands.toList().also { commands.clear() }
    }

    @Test
    fun theDisplay_isOffOnlyFromAWonRunsEpilogue() {
        val on = listOf(
            RunPhase.Idle, RunPhase.Intro, RunPhase.Present(0), RunPhase.Choose(0), RunPhase.Flip(0, "s1-a"), RunPhase.Safe(0, "s1-a"),
            RunPhase.Danger(0, "s1-b"), RunPhase.Rescue(0), RunPhase.Lost(0, "s1-b", gambleFailed = false), RunPhase.Abandoned("user"),
        )
        on.forEach { assertTrue("$it", DisplayMoments.on(it)) }
        listOf(RunPhase.Epilogue, RunPhase.Won).forEach { assertEquals("$it", false, DisplayMoments.on(it)) }
    }

    @Test
    fun aWin_flickersOffAtTheEpilogue_andStaysOffThroughTheResults() {
        val lit = Lit(RunDriver()).start()
        lit.toLastSafe()
        assertEquals(RunPhase.Safe(2, "s3-b"), lit.run.phase)
        assertEquals(emptyList<DisplayCommand>(), lit.drain())
        lit.proceed()
        assertEquals(RunPhase.Epilogue, lit.run.phase)
        assertEquals(listOf(ZoomPause, Power(PowerCurve.FLICKER_OFF)), lit.drain())
        lit.proceed()
        assertEquals(RunPhase.Won, lit.run.phase)
        assertEquals(emptyList<DisplayCommand>(), lit.drain())
    }

    @Test
    fun aNewRunAfterAWin_powersTheDisplayBackOn() {
        val won = Lit(RunDriver()).start().toLastSafe().proceed().proceed()
        assertEquals(RunPhase.Won, won.run.phase)
        // Play again: a new run, with the display as the last one left it (the session keeps it).
        val again = Lit(RunDriver(), won.state).update(reduceMotion = false)
        assertEquals(listOf(Power(PowerCurve.FADE_IN), ZoomResume), again.drain())
        again.start()
        assertEquals(emptyList<DisplayCommand>(), again.drain())
    }

    @Test
    fun aLoss_leavesTheDisplayOn_throughTryAgain() {
        val lost = Lit(RunDriver(companionId = "aldric")).start().proceed().tick().choose("s1-b").tick().tick()
        assertEquals(RunPhase.Lost(0, "s1-b", gambleFailed = false), lost.run.phase)
        assertEquals(emptyList<DisplayCommand>(), lost.drain())
        val again = Lit(RunDriver(companionId = "aldric"), lost.state).start()
        assertEquals(emptyList<DisplayCommand>(), again.drain())
    }

    @Test
    fun aPause_freezesOnlyTheZoom_untilEveryReasonIsGone() {
        val lit = Lit(RunDriver()).start().proceed()
        assertEquals(listOf(ZoomPause), lit.pause(PauseReason.USER).drain())
        assertEquals(emptyList<DisplayCommand>(), lit.pause(PauseReason.SYSTEM).drain())
        assertEquals(emptyList<DisplayCommand>(), lit.resume(PauseReason.USER).drain())
        assertEquals(listOf(ZoomResume), lit.resume(PauseReason.SYSTEM).drain())
    }

    @Test
    fun reduceMotion_holdsTheZoom_andFadesInsteadOfFlickering() {
        val lit = Lit(RunDriver()).start()
        assertEquals(listOf(ZoomPause), lit.update(reduceMotion = true).drain())
        lit.toLastSafe().proceed()
        assertEquals(RunPhase.Epilogue, lit.run.phase)
        assertEquals(listOf(Power(PowerCurve.FADE_OFF)), lit.drain())
        val again = Lit(RunDriver(), lit.state).update(reduceMotion = true)
        assertEquals(listOf(Power(PowerCurve.FADE_IN)), again.drain())
        assertEquals(listOf(ZoomResume), again.update(reduceMotion = false).drain())
    }

    @Test
    fun reduceMotion_switchedOnMidFlicker_finishesWithAFade() {
        val lit = Lit(RunDriver()).start().toLastSafe().proceed()
        assertEquals(listOf(ZoomPause, Power(PowerCurve.FLICKER_OFF)), lit.drain())
        assertEquals(listOf(Power(PowerCurve.FADE_OFF)), lit.update(reduceMotion = true).drain())
        assertEquals(emptyList<DisplayCommand>(), lit.update(reduceMotion = false).drain())
    }

    @Test
    fun everyCurve_startsWhereThePowerIs_andEndsAtItsTarget() {
        for (curve in PowerCurve.entries) {
            val end = DisplayControl.durationMs(curve)
            for (from in listOf(0f, 0.4f, 1f)) {
                assertEquals("$curve from $from", from, DisplayControl.power(curve, from, 0L), 1e-6f)
                assertEquals("$curve from $from", curve.target, DisplayControl.power(curve, from, end), 1e-6f)
                assertEquals("$curve from $from", curve.target, DisplayControl.power(curve, from, end + 500L), 1e-6f)
            }
        }
    }

    @Test
    fun theFades_neverTurnBack() {
        val down = samples(PowerCurve.FADE_OFF, 1f)
        val up = samples(PowerCurve.FADE_IN, 0f)
        assertTrue(down.zipWithNext().all { (a, b) -> b.second <= a.second + 1e-6f })
        assertTrue(up.zipWithNext().all { (a, b) -> b.second >= a.second - 1e-6f })
    }

    /** PRD SP-09: the flicker's dips stand at least 1 / MAX_FLASH_HZ apart, and it ends within a second or so. */
    @Test
    fun theFlicker_flashesNoFasterThanSp09Allows() {
        val levels = samples(PowerCurve.FLICKER_OFF, 1f)
        val dips = levels.indices.filter { i ->
            i in 1 until levels.size - 1 && levels[i].second < levels[i - 1].second && levels[i].second <= levels[i + 1].second &&
                levels.drop(i).maxOf { it.second } - levels[i].second >= DisplayConfigCore.FLASH_DELTA
        }.map { levels[it].first }
        assertTrue("dips $dips", dips.size >= 2)
        assertTrue("dips $dips", dips.zipWithNext().all { (a, b) -> b - a >= 1000f / DisplayConfigCore.MAX_FLASH_HZ })
        assertTrue(DisplayControl.durationMs(PowerCurve.FLICKER_OFF) <= 1200L)
    }

    @Test
    fun theZoom_easesBetweenItsBounds_sweepBySweep() {
        val sweep = DisplayConfigCore.ZOOM_SWEEP_S
        assertEquals(DisplayConfigCore.ZOOM_MIN, DisplayControl.zoom(0f), 1e-5f)
        assertEquals(DisplayConfigCore.ZOOM_MAX, DisplayControl.zoom(sweep), 1e-5f)
        assertEquals(DisplayConfigCore.ZOOM_MIN, DisplayControl.zoom(2 * sweep), 1e-5f)
        assertTrue((0..400).map { DisplayControl.zoom(it * sweep / 100f) }.all { it in DisplayConfigCore.ZOOM_MIN..DisplayConfigCore.ZOOM_MAX })
        assertEquals(1f / DisplayConfigCore.ZOOM_MAX, DisplayControl.uvScale(DisplayConfigCore.ZOOM_MAX), 1e-6f)
    }

    /** The power every 5 ms along [curve], begun at [from], as (ms, level). */
    private fun samples(curve: PowerCurve, from: Float): List<Pair<Long, Float>> =
        (0L..DisplayControl.durationMs(curve) step 5L).map { it to DisplayControl.power(curve, from, it) }
}
