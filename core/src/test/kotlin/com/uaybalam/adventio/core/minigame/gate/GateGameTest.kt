package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gatehouse Lockdown's rules (the human's decisions, 2026-11-25): six steps in order, pinch and hold to turn, a 90 s
 * countdown that a wrong key cuts by 5 s, both floor bolts to win, and the time running out loses.
 */
class GateGameTest {
    @Test
    fun theSteps_mustBeDoneInOrder() {
        val run = GateDriver().input(GateInput.Pinch(GatePart.TOP_BOLT), GateInput.Pinch(GatePart.FLOOR_LEFT), GateInput.Hold(GatePart.CRANK, true))
        assertEquals(listOf("not_yet", "not_yet", "not_yet"), run.rejections())
        assertEquals(GateStep.WIND, run.state.step)
        assertNull(run.state.holding)
        run.input(GateInput.Hold(GatePart.WINDLASS, true))
        assertEquals(GatePart.WINDLASS, run.state.holding)
    }

    @Test
    fun holdingTheWindlass_windsTheLeavesShut_atItsSpeed() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, true))
        val windS = GateConfigCore.WIND_TURNS / GateConfigCore.WIND_TURNS_PER_S
        run.run(windS - 0.1f)
        assertEquals(GateStep.WIND, run.state.step)
        assertTrue(run.state.progress in 0.9f..0.99f)
        run.run(0.15f)
        assertEquals(1f, run.state.progress, 1e-6f)
        assertEquals(GateMotion.SHUT, run.state.motion?.motion)
        assertEquals(1, run.named<GateEvent.Shut>().size)
        assertEquals((GateConfigCore.WIND_TURNS * GateConfigCore.TICKS_PER_TURN).toInt(), run.named<GateEvent.Tick>().size)
        run.run(GateConfigCore.SHUT_S)
        assertEquals(GateStep.TOP_BOLT, run.state.step)
        assertEquals(listOf(GateStep.WIND), run.named<GateEvent.StepDone>().map { it.step })
    }

    @Test
    fun lettingGo_keepsWhatWasTurned() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, true)).run(1f).input(GateInput.Hold(GatePart.WINDLASS, false))
        val turned = run.state.progress
        assertEquals(GateConfigCore.WIND_TURNS_PER_S / GateConfigCore.WIND_TURNS, turned, 0.01f)
        run.run(2f)
        assertEquals(turned, run.state.progress, 1e-6f)
    }

    @Test
    fun aPinchOnTheWindlass_saysHoldIt() {
        val run = GateDriver().input(GateInput.Pinch(GatePart.WINDLASS))
        assertEquals(listOf("hold"), run.rejections())
    }

    @Test
    fun theTopBolt_slidesHomeOnAPinch() {
        val run = GateDriver().wind().input(GateInput.Pinch(GatePart.TOP_BOLT))
        assertEquals(GateMotion.SLIDE_BOLT, run.state.motion?.motion)
        run.input(GateInput.Pinch(GatePart.TOP_BOLT))
        assertEquals(listOf("busy"), run.rejections())
        run.run(GateConfigCore.BOLT_SLIDE_S + SLACK)
        assertEquals(GateStep.PAD_UPPER, run.state.step)
        assertEquals(listOf(GatePart.TOP_BOLT), run.named<GateEvent.Clunk>().map { it.part })
    }

    @Test
    fun aPadlock_opensTheTray_andItsKeyLocksIt() {
        val run = GateDriver().wind().slideBolt().input(GateInput.Pinch(GatePart.PAD_UPPER))
        run.run(GateMotion.CLOSE_HASP.seconds + SLACK)
        val tray = run.state.tray
        assertEquals(GatePart.PAD_UPPER, tray?.lock)
        assertEquals(KeySymbol.entries.toSet(), tray?.order?.toSet())
        // The keys are still rising: no pick yet.
        run.input(GateInput.PickKey(KeySymbol.MOON))
        assertEquals(listOf("busy"), run.rejections())
        run.run(GateMotion.TRAY_IN.seconds)
        assertNull(run.state.motion)
        run.input(GateInput.PickKey(KeySymbol.MOON)).run(GateMotion.INSERT_KEY.seconds + SLACK)
        assertEquals(GateStep.CRANK, run.state.step)
        assertNull(run.state.tray)
        assertEquals(1, run.named<GateEvent.Latch>().size)
        assertEquals(listOf(KeySymbol.MOON to GatePart.PAD_UPPER), run.named<GateEvent.KeyLocked>().map { it.key to it.lock })
        assertEquals(0, run.state.wrongKeys)
    }

    @Test
    fun aWrongKey_costsFiveSeconds_andShakes() {
        val run = GateDriver().wind().slideBolt().openTray(GatePart.PAD_UPPER)
        val before = run.state.leftS
        run.input(GateInput.PickKey(KeySymbol.SUN))
        assertEquals(before - GateConfigCore.WRONG_KEY_PENALTY_S, run.state.leftS, 1e-4f)
        assertEquals(GateMotion.WRONG_KEY, run.state.motion?.motion)
        assertEquals(listOf(KeySymbol.SUN), run.named<GateEvent.WrongKey>().map { it.key })
        assertEquals(GateStep.PAD_UPPER, run.state.step)
        run.input(GateInput.PickKey(KeySymbol.MOON))
        assertEquals(listOf("busy"), run.rejections())
        run.run(GateConfigCore.WRONG_KEY_S + SLACK).input(GateInput.PickKey(KeySymbol.MOON)).run(GateMotion.INSERT_KEY.seconds + SLACK)
        assertEquals(GateStep.CRANK, run.state.step)
        assertEquals(1, run.state.wrongKeys)
    }

    @Test
    fun theLowerPadlock_takesTheStar() {
        val run = GateDriver().wind().slideBolt().lock(GatePart.PAD_UPPER).crank().openTray(GatePart.PAD_LOWER)
        run.input(GateInput.PickKey(KeySymbol.MOON))
        assertEquals(1, run.state.wrongKeys)
        run.run(GateConfigCore.WRONG_KEY_S + SLACK).input(GateInput.PickKey(KeySymbol.STAR)).run(GateMotion.INSERT_KEY.seconds + SLACK)
        assertEquals(GateStep.FLOOR, run.state.step)
    }

    @Test
    fun bothFloorBolts_areNeeded_toBarTheGate() {
        val run = GateDriver().toFloor().input(GateInput.Pinch(GatePart.FLOOR_RIGHT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        assertEquals(listOf(1), run.named<GateEvent.BoltDropped>().map { it.set })
        assertEquals(GateStep.FLOOR, run.state.step)
        assertNull(run.state.result)
        run.input(GateInput.Pinch(GatePart.FLOOR_RIGHT))
        assertEquals(listOf("done"), run.rejections())
        run.input(GateInput.Pinch(GatePart.FLOOR_LEFT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        assertEquals(MinigameResult.WIN, run.state.result)
        assertNull(run.state.step)
        assertEquals(GateStep.entries, run.named<GateEvent.StepDone>().map { it.step })
        assertEquals(MinigameResult.WIN, run.named<GateEvent.Over>().single().result)
    }

    @Test
    fun aWholeGame_canBeWon_withTimeToSpare() {
        val run = GateDriver().toFloor().input(GateInput.Pinch(GatePart.FLOOR_LEFT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        run.input(GateInput.Pinch(GatePart.FLOOR_RIGHT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        assertEquals(MinigameResult.WIN, run.state.result)
        // Played without a pause between steps, it takes under half the time the goblins give.
        assertTrue("${run.state.leftS} s left", run.state.leftS > GateConfigCore.TIME_S / 2)
    }

    @Test
    fun theTimeRunningOut_letsTheGateFall() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, true)).run(1f).input(GateInput.Hold(GatePart.WINDLASS, false))
        run.run(GateConfigCore.TIME_S - 1f - 0.05f)
        assertNull(run.state.result)
        run.run(0.1f)
        assertEquals(MinigameResult.LOSE, run.state.result)
        assertEquals(0f, run.state.leftS, 0f)
        assertEquals(GateMotion.BREACH, run.state.motion?.motion)
        assertEquals(GateConfigCore.TIME_S, requireNotNull(run.state.endedAtS), 0.01f)
        assertEquals(MinigameResult.LOSE, run.named<GateEvent.Over>().single().result)
    }

    @Test
    fun wrongKeys_canRunTheTimeOut() {
        val run = GateDriver().wind().slideBolt().openTray(GatePart.PAD_UPPER)
        // Wait until less than a penalty is left, then pick wrong.
        run.run(run.state.leftS - GateConfigCore.WRONG_KEY_PENALTY_S + 1f)
        assertNull(run.state.result)
        run.input(GateInput.PickKey(KeySymbol.CROWN))
        assertEquals(MinigameResult.LOSE, run.state.result)
        assertNull(run.state.tray)
    }

    @Test
    fun aMotionThatEndsBeforeTheTime_stillCounts() {
        val run = GateDriver().toFloor().input(GateInput.Pinch(GatePart.FLOOR_LEFT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        // The last bolt's drop ends a hair before the time runs out, inside one long frame.
        run.run(run.state.leftS - GateMotion.DROP_BOLT.seconds - 0.03f)
        run.input(GateInput.Pinch(GatePart.FLOOR_RIGHT)).run(GateMotion.DROP_BOLT.seconds + 0.06f, frame = GateConfigCore.MAX_FRAME_S)
        assertEquals(MinigameResult.WIN, run.state.result)
    }

    @Test
    fun noTime_noChange() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, true))
        val held = run.state
        run.run(0f)
        val frame = GateGame.step(run.state, emptyList(), 0f)
        assertEquals(held.copy(rngState = frame.state.rngState, rngDraws = frame.state.rngDraws), frame.state)
        assertTrue(frame.events.isEmpty())
    }

    @Test
    fun afterTheResult_onlyTheClockMoves() {
        val run = GateDriver().input(GateInput.Hold(GatePart.WINDLASS, false)).run(GateConfigCore.TIME_S + 0.1f)
        val lost = run.state
        val frame = GateGame.step(lost, listOf(GateInput.Hold(GatePart.WINDLASS, true)), 0.05f)
        assertEquals(lost.timeS + 0.05f, frame.state.timeS, 1e-5f)
        assertEquals(lost.copy(timeS = frame.state.timeS), frame.state)
        assertTrue(frame.events.isEmpty())
    }

    @Test
    fun theSameSeed_laysTheSameTrays() {
        fun trays(seed: Long) = GateDriver(seed).wind().slideBolt().openTray(GatePart.PAD_UPPER).state.tray?.order
        assertEquals(trays(41L), trays(41L))
        val orders = (1L..12L).map(::trays).toSet()
        assertTrue("12 seeds laid ${orders.size} orders", orders.size > 1)
    }

    @Test
    fun theTargets_areTheStepsParts_noneWhileBusyOrTheTrayIsOpen() {
        val run = GateDriver()
        assertEquals(listOf(GatePart.WINDLASS), run.state.targets)
        run.wind()
        assertEquals(listOf(GatePart.TOP_BOLT), run.state.targets)
        run.input(GateInput.Pinch(GatePart.TOP_BOLT))
        assertEquals(emptyList<GatePart>(), run.state.targets)
        run.run(GateConfigCore.BOLT_SLIDE_S + SLACK).openTray(GatePart.PAD_UPPER)
        assertEquals(emptyList<GatePart>(), run.state.targets)
        val floor = GateDriver().toFloor().input(GateInput.Pinch(GatePart.FLOOR_LEFT)).run(GateMotion.DROP_BOLT.seconds + SLACK)
        assertEquals(listOf(GatePart.FLOOR_RIGHT), floor.state.targets)
    }

    @Test
    fun theDbgTurn_jumpsASpinStep() {
        val run = GateDriver().input(GateInput.Turn(GatePart.WINDLASS, GateConfigCore.WIND_TURNS))
        assertEquals(GateMotion.SHUT, run.state.motion?.motion)
        run.run(GateConfigCore.SHUT_S + SLACK)
        assertEquals(GateStep.TOP_BOLT, run.state.step)
        assertNotEquals(GateConfigCore.TIME_S, run.state.leftS)
        assertFalse(run.state.busy)
    }

    private companion object {
        const val SLACK = 0.05f
    }
}

/** Drives a game by [rules] frame by frame, keeping every event. */
internal class GateDriver(
    seed: Long = 7L,
    rules: GateRules = GateRules.DEFAULT,
) {
    var state = GateGame.start(seed, rules)
    val events = mutableListOf<GateEvent>()
    private var seen = 0

    fun input(vararg inputs: GateInput): GateDriver {
        step(inputs.toList(), 0f)
        return this
    }

    fun run(
        seconds: Float,
        frame: Float = 1f / 60f,
    ): GateDriver {
        var left = seconds
        while (left > 1e-6f) {
            val h = minOf(frame, left)
            step(emptyList(), h)
            left -= h
        }
        return this
    }

    inline fun <reified T : GateEvent> named(): List<T> = events.filterIsInstance<T>()

    /** The rejections' reasons since the last call. */
    fun rejections(): List<String> {
        val new = events.drop(seen).filterIsInstance<GateEvent.Rejected>().map { it.reason }
        seen = events.size
        return new
    }

    fun wind(): GateDriver = input(GateInput.Hold(GatePart.WINDLASS, true)).run(state.rules.windTurns / state.rules.windTurnsPerS + GateConfigCore.SHUT_S + 0.05f)

    fun slideBolt(): GateDriver = input(GateInput.Pinch(GatePart.TOP_BOLT)).run(GateConfigCore.BOLT_SLIDE_S + 0.05f)

    fun openTray(lock: GatePart): GateDriver = input(GateInput.Pinch(lock)).run(GateMotion.CLOSE_HASP.seconds + GateMotion.TRAY_IN.seconds + 0.05f)

    fun lock(lock: GatePart): GateDriver = openTray(lock).input(GateInput.PickKey(GateKeys.of(lock))).run(GateMotion.INSERT_KEY.seconds + 0.05f)

    fun crank(): GateDriver = input(GateInput.Hold(GatePart.CRANK, true)).run(state.rules.crankTurns / state.rules.crankTurnsPerS + GateConfigCore.BAR_HOME_S + 0.05f)

    fun toFloor(): GateDriver = wind().slideBolt().lock(GatePart.PAD_UPPER).crank().lock(GatePart.PAD_LOWER)

    private fun step(
        inputs: List<GateInput>,
        h: Float,
    ) {
        val frame = GateGame.step(state, inputs, h)
        state = frame.state
        events += frame.events
    }
}
