package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hold the Gate's rules (the human's request, 2026-11-27), as the web prototype plays them: a ram on a quickening
 * schedule damages planks, hinge pins and locks; held, a damaged part is hammered back; a mended panel's board takes the
 * next blow; damage drains the gate; 60 s held wins, integrity gone loses.
 */
class BreachGameTest {
    @Test
    fun aNewRound_startsWhole_withTheRamsFirstBlowDue() {
        val state = BreachDriver().state
        assertEquals(BreachConfigCore.INTEGRITY, state.integrity, 0f)
        assertEquals(BreachConfigCore.FIRST_HIT_S, state.nextHitS, 0f)
        assertEquals(BreachConfigCore.AXE_FROM_S + 1f, state.nextAxeS, 0f)
        assertTrue(state.damaged.isEmpty())
        assertEquals(BreachBand.GOOD, state.band)
    }

    @Test
    fun theFirstBlow_damagesOnePart_shakesTheGate_andSchedulesTheNext() {
        val run = BreachDriver().run(BreachConfigCore.FIRST_HIT_S + 0.01f)
        assertEquals(1, run.named<BreachEvent.Blow>().size)
        assertEquals(1, run.named<BreachEvent.Damaged>().size)
        assertEquals(1, run.state.damaged.size)
        assertTrue(run.state.integrity < BreachConfigCore.INTEGRITY - BreachConfigCore.HIT_INTEGRITY + 0.01f)
        assertEquals(BreachConfigCore.JOLT_BLOW, run.state.joltAmp, 0f)
        val gap = BreachConfigCore.RAM_GAP_S.first()
        assertTrue(run.state.nextHitS - BreachConfigCore.FIRST_HIT_S in gap * (1 - BreachConfigCore.RAM_JITTER)..gap * (1 + BreachConfigCore.RAM_JITTER))
    }

    @Test
    fun theRamsGaps_shortenThroughTheRound() {
        assertEquals(3.2f, BreachGame.gapS(0f), 0f)
        assertEquals(2.7f, BreachGame.gapS(15f), 0f)
        assertEquals(2.3f, BreachGame.gapS(44.9f), 0f)
        assertEquals(1.9f, BreachGame.gapS(45f), 0f)
    }

    @Test
    fun holdingADamagedPart_hammersItBack_levelByLevel() {
        val run = BreachDriver().input(BreachInput.Hit(BreachTarget.HINGE_LU), BreachInput.Hit(BreachTarget.HINGE_LU))
        assertEquals(2, run.state.part(BreachTarget.HINGE_LU).level)
        run.input(BreachInput.Press(BreachTarget.HINGE_LU, true))
        assertEquals(BreachTarget.HINGE_LU, run.state.held)
        run.run(BreachConfigCore.REPAIR_HINGE_S + 0.02f)
        assertEquals(1, run.state.part(BreachTarget.HINGE_LU).level)
        run.run(BreachConfigCore.REPAIR_HINGE_S + 0.02f)
        assertEquals(0, run.state.part(BreachTarget.HINGE_LU).level)
        assertEquals(listOf(1, 0), run.named<BreachEvent.Repaired>().filter { it.target == BreachTarget.HINGE_LU }.map { it.level })
        assertNull(run.state.held)
        assertTrue(run.named<BreachEvent.Strike>().isNotEmpty())
    }

    @Test
    fun theHammer_strikesOncePerSwing() {
        val run = BreachDriver().input(BreachInput.Hit(BreachTarget.PANEL_L2), BreachInput.Hit(BreachTarget.PANEL_L2), BreachInput.Hit(BreachTarget.PANEL_L2))
        run.input(BreachInput.Press(BreachTarget.PANEL_L2, true)).run(1.15f)
        val strikes = run.named<BreachEvent.Strike>().size
        assertTrue("$strikes strikes in 1.15 s", strikes in 4..6)
    }

    @Test
    fun aMendedPanel_getsABoard_thatTakesTheNextBlow() {
        val run = BreachDriver().input(BreachInput.Hit(BreachTarget.PANEL_R3), BreachInput.Press(BreachTarget.PANEL_R3, true))
        run.run(BreachConfigCore.REPAIR_PANEL_S + 0.02f)
        val mended = run.state.part(BreachTarget.PANEL_R3)
        assertEquals(0, mended.level)
        assertTrue(mended.boarded)
        assertEquals(1, run.state.boards)
        run.input(BreachInput.Press(BreachTarget.PANEL_R3, false)).run(0.6f)
        assertEquals(1, run.named<BreachEvent.BoardDown>().size)
        assertEquals(listOf(0, 1, 2, 3), run.named<BreachEvent.Nail>().map { it.index })
        run.input(BreachInput.Hit(BreachTarget.PANEL_R3))
        val after = run.state.part(BreachTarget.PANEL_R3)
        assertEquals(0, after.level)
        assertFalse(after.boarded)
        assertEquals(1, run.named<BreachEvent.BoardBroke>().size)
        run.input(BreachInput.Hit(BreachTarget.PANEL_R3))
        assertEquals(1, run.state.part(BreachTarget.PANEL_R3).level)
    }

    @Test
    fun aBlowOnBrokenPlanks_costsTheGateMore() {
        val run = BreachDriver()
        repeat(3) { run.input(BreachInput.Hit(BreachTarget.PANEL_L1)) }
        assertEquals(3, run.state.part(BreachTarget.PANEL_L1).level)
        val before = run.state.integrity
        run.input(BreachInput.Hit(BreachTarget.PANEL_L1))
        assertEquals(before - BreachConfigCore.OVER_HIT_INTEGRITY, run.state.integrity, 1e-4f)
        assertEquals(1, run.named<BreachEvent.OverHit>().size)
        assertEquals(3, run.state.part(BreachTarget.PANEL_L1).level)
    }

    @Test
    fun damage_drainsTheGate_byKindAndLevel() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, axeFromS = 100f))
        run.input(BreachInput.Hit(BreachTarget.PANEL_L2), BreachInput.Hit(BreachTarget.PANEL_L2), BreachInput.Hit(BreachTarget.HINGE_RL), BreachInput.Hit(BreachTarget.DRAWBAR))
        val perS = BreachConfigCore.DRAIN_PANEL[2] + BreachConfigCore.DRAIN_HINGE[1] + BreachConfigCore.DRAIN_LOCK[1]
        assertEquals(perS, BreachGame.drain(run.state), 1e-5f)
        run.run(10f)
        assertEquals(BreachConfigCore.INTEGRITY - 10f * perS, run.state.integrity, 0.05f)
    }

    @Test
    fun aBlow_spareLocksAlreadyKnocked_andHingesAtTheirWorst() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 1000f, axeFromS = 1000f))
        BreachTarget.entries.filter { it.kind != BreachKind.PANEL }.forEach { target -> repeat(target.max) { run.input(BreachInput.Hit(target)) } }
        repeat(40) { run.input(BreachInput.Ram) }
        val struck = run.named<BreachEvent.Damaged>().filter { it.cause == BreachCause.RAM }.map { it.target } +
            run.named<BreachEvent.OverHit>().map { it.target }
        assertTrue(struck.isNotEmpty())
        assertTrue(struck.all { it.kind == BreachKind.PANEL })
    }

    @Test
    fun hammeringLeftOff_keepsItsProgress_thenLosesIt() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, axeFromS = 100f)).input(BreachInput.Hit(BreachTarget.TOP_BOLT))
        run.input(BreachInput.Press(BreachTarget.TOP_BOLT, true)).run(0.35f).input(BreachInput.Press(BreachTarget.TOP_BOLT, false))
        val kept = run.state.part(BreachTarget.TOP_BOLT).progress
        assertEquals(0.35f / BreachConfigCore.REPAIR_LOCK_S, kept, 0.02f)
        run.run(BreachConfigCore.KEEP_PROGRESS_S - 0.1f)
        assertEquals(kept, run.state.part(BreachTarget.TOP_BOLT).progress, 1e-5f)
        run.run(0.6f)
        assertTrue(run.state.part(BreachTarget.TOP_BOLT).progress < kept)
        run.run(2f)
        assertEquals(0f, run.state.part(BreachTarget.TOP_BOLT).progress, 0f)
    }

    @Test
    fun aPressOnASoundPart_goesToItsMostDamagedNeighbour() {
        val neighbours = mapOf(BreachTarget.DRAWBAR to listOf(BreachTarget.PANEL_L2, BreachTarget.PANEL_R2, BreachTarget.TOP_BOLT))
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f), neighbours = neighbours)
        run.input(BreachInput.Hit(BreachTarget.PANEL_L2), BreachInput.Hit(BreachTarget.PANEL_R2), BreachInput.Hit(BreachTarget.PANEL_R2))
        run.input(BreachInput.Press(BreachTarget.DRAWBAR, true))
        assertEquals(BreachTarget.PANEL_R2, run.state.held)
        assertEquals(BreachEvent.Hold(BreachTarget.PANEL_R2, BreachTarget.DRAWBAR), run.named<BreachEvent.Hold>().single())
    }

    @Test
    fun aPressOnASoundPart_withNoDamageNear_saysItsSound_andWaitsOnIt() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, snap = false))
        run.input(BreachInput.Press(BreachTarget.FLOOR_L, true))
        assertEquals(BreachEvent.Sound(BreachTarget.FLOOR_L), run.named<BreachEvent.Sound>().single())
        assertNull(run.state.held)
        run.input(BreachInput.Hit(BreachTarget.FLOOR_L))
        assertEquals(BreachTarget.FLOOR_L, run.state.held)
    }

    @Test
    fun theCountdown_ticksItsLastFiveSeconds() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, axeFromS = 100f)).run(BreachConfigCore.TIME_S - 0.5f)
        assertEquals(listOf(5, 4, 3, 2, 1), run.named<BreachEvent.Tick>().map { it.leftS })
    }

    @Test
    fun sixtySecondsHeld_winsTheRound_andRatesIt() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, axeFromS = 100f)).run(BreachConfigCore.TIME_S + 0.2f)
        assertEquals(MinigameResult.WIN, run.state.result)
        assertEquals(BreachConfigCore.TIME_S, run.state.endedAtS!!, 0f)
        assertEquals(BreachRating.UNBREAKABLE, run.state.rating)
        val over = run.named<BreachEvent.Over>().single()
        assertEquals(MinigameResult.WIN, over.result)
        assertNull(over.at)
    }

    @Test
    fun integrityGone_breachesTheWorstPanel_andEndsTheRound() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 100f, axeFromS = 100f))
        run.input(BreachInput.Hit(BreachTarget.PANEL_R4), BreachInput.Hit(BreachTarget.PANEL_L3), BreachInput.Hit(BreachTarget.PANEL_L3), BreachInput.Integrity(0.5f))
        run.run(0.5f)
        assertEquals(MinigameResult.LOSE, run.state.result)
        assertEquals(BreachTarget.PANEL_L3, run.state.breachAt)
        assertEquals(BreachConfigCore.JOLT_BREACH, run.state.joltAmp, 0f)
        assertEquals(0f, run.state.integrity, 0f)
        assertEquals(BreachTarget.PANEL_L3, run.named<BreachEvent.Over>().single().at)
        val before = run.events.size
        run.input(BreachInput.Press(BreachTarget.PANEL_L3, true)).run(1f)
        assertEquals("only the clock moves once it's over", before, run.events.size)
    }

    @Test
    fun axes_chopAtThePlanks_fromTheirTime() {
        val run = BreachDriver(rules = BreachRules(firstHitS = 1000f)).run(BreachConfigCore.AXE_FROM_S + 0.5f)
        assertTrue(run.named<BreachEvent.Axe>().isEmpty())
        run.run(1f)
        val axe = run.named<BreachEvent.Axe>().single()
        assertEquals(BreachKind.PANEL, axe.target.kind)
        assertEquals(BreachCause.AXE, run.named<BreachEvent.Damaged>().single().cause)
        val next = run.state.nextAxeS - run.state.timeS
        assertTrue(next in BreachConfigCore.AXE_EVERY_MIN_S - 0.1f..BreachConfigCore.AXE_EVERY_MAX_S)
    }

    @Test
    fun theSameSeed_laysTheSameSiege() {
        val a = BreachDriver(seed = 42L).run(40f)
        val b = BreachDriver(seed = 42L).run(40f)
        val c = BreachDriver(seed = 43L).run(40f)
        assertEquals(a.events, b.events)
        assertEquals(a.state, b.state)
        assertTrue(a.named<BreachEvent.Damaged>() != c.named<BreachEvent.Damaged>())
    }

    @Test
    fun severity_matchesThePrototypesColours() {
        assertEquals(listOf(0, 1, 2, 3), (0..3).map { BreachGame.severity(BreachTarget.PANEL_L1, it) })
        assertEquals(listOf(0, 2, 3), (0..2).map { BreachGame.severity(BreachTarget.HINGE_LL, it) })
        assertEquals(listOf(0, 2), (0..1).map { BreachGame.severity(BreachTarget.FLOOR_R, it) })
    }

    @Test
    fun dbgTime_movesTheClock_andKeepsTheRamOffForAMoment() {
        val run = BreachDriver().input(BreachInput.Time(50f))
        assertEquals(50f, run.state.timeS, 0f)
        assertTrue(run.state.nextHitS >= 50.5f)
        assertTrue(run.state.nextAxeS >= 50.5f)
    }

    @Test
    fun dbgFix_mendsAtOnce_andBoardsAPanel() {
        val run = BreachDriver().input(BreachInput.Hit(BreachTarget.PANEL_L4), BreachInput.Hit(BreachTarget.PANEL_L4), BreachInput.Fix(BreachTarget.PANEL_L4))
        assertEquals(0, run.state.part(BreachTarget.PANEL_L4).level)
        assertTrue(run.state.part(BreachTarget.PANEL_L4).boarded)
        assertEquals(2, run.state.repairs)
    }

    @Test
    fun aLongFrame_countsAsAShortOne() {
        val run = BreachDriver()
        run.frame(emptyList(), 2f)
        assertEquals(BreachConfigCore.MAX_FRAME_S, run.state.timeS, 1e-6f)
    }
}
