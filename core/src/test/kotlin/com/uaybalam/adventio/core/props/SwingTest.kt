package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.props.SwingCommand.PAUSE
import com.uaybalam.adventio.core.props.SwingCommand.RESUME
import com.uaybalam.adventio.core.props.SwingCommand.SETTLE
import com.uaybalam.adventio.core.props.SwingCommand.START
import com.uaybalam.adventio.core.run.RunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Swinging props (2026-10-22): which moment each run phase is, what a state change does, and where a part pivots. */
class SwingTest {
    private val story = Fixtures.sunlitGrove.copy(swingDuring = listOf("intro", "s2", "epilogue"))

    @Test
    fun everyPhase_belongsToItsMoment() {
        assertEquals("intro", SwingMoments.of(RunPhase.Intro, story))
        assertEquals("s1", SwingMoments.of(RunPhase.Present(0), story))
        assertEquals("s1", SwingMoments.of(RunPhase.Choose(0), story))
        assertEquals("s2", SwingMoments.of(RunPhase.Flip(1, "s2-a"), story))
        assertEquals("s2", SwingMoments.of(RunPhase.Safe(1, "s2-a"), story))
        assertEquals("s3", SwingMoments.of(RunPhase.Danger(2, "s3-b"), story))
        assertEquals("s3", SwingMoments.of(RunPhase.Rescue(2, "s3-b"), story))
        assertEquals("s3", SwingMoments.of(RunPhase.Choose(2, again = true), story))
        assertEquals("epilogue", SwingMoments.of(RunPhase.Epilogue, story))
    }

    /** The results and anything outside a run are no moment: the props settle as the run ends, a loss's fade included. */
    @Test
    fun resultsAndOutsideARun_areNoMoment() {
        assertNull(SwingMoments.of(RunPhase.Idle, story))
        assertNull(SwingMoments.of(RunPhase.Won, story))
        assertNull(SwingMoments.of(RunPhase.Lost(1, "s2-b"), story))
        assertNull(SwingMoments.of(RunPhase.Abandoned("exit"), story))
    }

    @Test
    fun on_followsTheStoryList_orAnOverride() {
        assertTrue(SwingMoments.on(RunPhase.Intro, story))
        assertFalse(SwingMoments.on(RunPhase.Present(0), story))
        assertTrue(SwingMoments.on(RunPhase.Danger(1, "s2-b"), story))
        assertTrue(SwingMoments.on(RunPhase.Epilogue, story))
        assertFalse(SwingMoments.on(RunPhase.Lost(1, "s2-b"), story))
        assertFalse(SwingMoments.on(RunPhase.Intro, Fixtures.sunlitGrove))
        assertTrue(SwingMoments.on(RunPhase.Choose(0), story, during = listOf("s1")))
        assertFalse(SwingMoments.on(RunPhase.Intro, story, during = emptyList()))
    }

    @Test
    fun wanted_startsAndSettles() {
        val still = SwingState()
        val wanted = SwingState(wanted = true)
        assertEquals(listOf(START), SwingControl.commands(still, wanted))
        assertEquals(listOf(SETTLE), SwingControl.commands(wanted, still))
        assertEquals(emptyList<SwingCommand>(), SwingControl.commands(wanted, wanted))
        assertEquals(emptyList<SwingCommand>(), SwingControl.commands(still, still))
    }

    @Test
    fun reduceMotion_keepsThemStill() {
        val wanted = SwingState(wanted = true)
        val reduced = wanted.copy(reduceMotion = true)
        assertFalse(reduced.moving)
        assertEquals(listOf(SETTLE), SwingControl.commands(wanted, reduced))
        assertEquals(listOf(START), SwingControl.commands(reduced, wanted))
        assertEquals(emptyList<SwingCommand>(), SwingControl.commands(SwingState(reduceMotion = true), reduced))
    }

    @Test
    fun aPause_freezesAMovingSwingOnly() {
        val moving = SwingState(wanted = true)
        val paused = moving.copy(paused = true)
        assertEquals(listOf(PAUSE), SwingControl.commands(moving, paused))
        assertEquals(listOf(RESUME), SwingControl.commands(paused, moving))
        assertEquals(emptyList<SwingCommand>(), SwingControl.commands(SwingState(), SwingState(paused = true)))
        // A swing that starts while paused (a new window during a pause) starts frozen.
        assertEquals(listOf(START, PAUSE), SwingControl.commands(SwingState(), paused))
        // Settling isn't held by a pause.
        assertEquals(listOf(SETTLE), SwingControl.commands(paused, paused.copy(wanted = false)))
    }

    @Test
    fun pivot_isTheTopCentreOfTheBounds() {
        // tripo_part_3 of bell_tower.glb, in its parent's frame.
        val pivot = SwingControl.pivot(Vec3(-0.0765f, 0.572f, 0.013f), Vec3(0.0785f, 0.808f, 0.167f))
        assertEquals(0.001f, pivot.x, 1e-6f)
        assertEquals(0.808f, pivot.y, 1e-6f)
        assertEquals(0.090f, pivot.z, 1e-6f)
    }

    @Test
    fun offsets_staggerTheParts() {
        assertEquals(0f, SwingControl.offsetS(0, 3f, 0.3f), 1e-6f)
        assertEquals(0.45f, SwingControl.offsetS(1, 3f, 0.3f), 1e-6f)
        assertEquals(0.9f, SwingControl.offsetS(2, 3f, 0.3f), 1e-6f)
        // Past a whole sweep it wraps: 4 x 0.3 = 1.2 -> 0.2 of the 1.5 s sweep.
        assertEquals(0.3f, SwingControl.offsetS(4, 3f, 0.3f), 1e-5f)
    }
}
