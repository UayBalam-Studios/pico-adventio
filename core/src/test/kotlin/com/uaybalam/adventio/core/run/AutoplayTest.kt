package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.run.RunDriver.Companion.fieldOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DBG `autoplay` (PRD Phase 4 task 5): the planned moves, and whole runs played by them the way StoryDirector does. */
class AutoplayTest {
    private val companions = listOf("aldric", "rook", "mara")

    @Test
    fun safeAutoplay_winsEveryRun() {
        for (companion in companions) {
            for (difficulty in Difficulty.entries) {
                val run = RunDriver(companion, difficulty).autoplay(AutoplayMode.SAFE)
                val label = "$companion $difficulty"
                assertEquals(label, RunPhase.Won, run.phase)
                assertEquals(label, RunConfig.SCENES, run.eventsNamed("choice_made").size)
                assertTrue(label, run.eventsNamed("choice_made").none { fieldOf(it, "losing") == true })
                assertTrue(label, run.eventsNamed("run_ignored").isEmpty()) // no Continue came early
            }
        }
    }

    @Test
    fun safeAutoplay_picksTheFirstSafeCardInTheShownOrder() {
        val run = RunDriver(seed = 77L).autoplay(AutoplayMode.SAFE)
        for (evt in run.eventsNamed("choice_made")) {
            val scene = fieldOf(evt, "scene") as Int
            val expected = run.state.order[scene].first { !run.state.isLosing(scene, it) }
            assertEquals(expected, fieldOf(evt, "option"))
            assertEquals("user", fieldOf(evt, "by"))
        }
    }

    @Test
    fun losingAutoplay_picksTheLosingCard_untilTheRunIsLost() {
        for (companion in companions) {
            for (difficulty in Difficulty.entries) {
                val run = RunDriver(companion, difficulty).autoplay(AutoplayMode.LOSING)
                val label = "$companion $difficulty"
                assertTrue(label, run.phase is RunPhase.Lost)
                assertTrue(label, run.eventsNamed("choice_made").all { fieldOf(it, "losing") == true })
                assertTrue(label, run.eventsNamed("run_ignored").isEmpty())
            }
        }
    }

    @Test
    fun losingAutoplay_endsWhereTheAbilityRunsOut() {
        // Aldric reveals instead of rescuing, so the first losing pick ends the run.
        assertEquals(0, (RunDriver("aldric").autoplay(AutoplayMode.LOSING).phase as RunPhase.Lost).scene)
        // Rook's one Normal guard saves scene 0, then scene 1 is lost.
        val rook = RunDriver("rook").autoplay(AutoplayMode.LOSING)
        assertEquals(1, rook.eventsNamed("rescue").size)
        assertEquals(1, (rook.phase as RunPhase.Lost).scene)
    }

    @Test
    fun continue_isPlannedForItsUnlock_andTheChoiceAfterTheDelay() {
        val run = RunDriver().at(1_000L).start()
        assertEquals(AutoplayMove.Continue(1_000L + RunConfig.INTRO_MIN_MS), Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))

        run.toFirstChoice()
        val move = Autoplay.next(run.state, AutoplayMode.LOSING, CHOOSE_DELAY_MS) as AutoplayMove.Choose
        assertEquals(run.state.phaseAtMs + CHOOSE_DELAY_MS, move.atMs)
        assertEquals(run.state.script.scenes[0].losingIds.single(), move.optionId)
    }

    /** Two losing cards (2026-10-20): LOSING takes the first one in the shown order, SAFE the only safe one. */
    @Test
    fun theFlexibleStory_autoplaysByTheShownOrder() {
        for (seed in 1L..20L) {
            val losing = RunDriver("rook", seed = seed, story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice()
            val move = Autoplay.next(losing.state, AutoplayMode.LOSING, CHOOSE_DELAY_MS) as AutoplayMove.Choose
            assertEquals(losing.state.order[1].first { it != "s2-a" }, move.optionId)
            assertEquals("s2-a", (Autoplay.next(losing.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS) as AutoplayMove.Choose).optionId)
        }
        for (companion in companions) {
            val won = RunDriver(companion, story = Fixtures.flexible).autoplay(AutoplayMode.SAFE)
            assertEquals(companion, RunPhase.Won, won.phase)
            assertEquals(listOf("s1-c", "s2-a"), won.eventsNamed("choice_made").take(2).map { fieldOf(it, "option") })
            assertTrue(companion, RunDriver(companion, story = Fixtures.flexible).autoplay(AutoplayMode.LOSING).phase is RunPhase.Lost)
        }
    }

    @Test
    fun aPause_holdsAutoplay_andResumeShiftsTheMove() {
        val run = RunDriver().at(0L).start().at(1_000L).pause(PauseReason.USER)
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))

        run.at(6_000L).resume(PauseReason.USER)
        assertEquals(AutoplayMove.Continue(5_000L + RunConfig.INTRO_MIN_MS), Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))
    }

    @Test
    fun timedPhases_idleAndFinishedRuns_haveNoMove() {
        val run = RunDriver()
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS)) // IDLE
        run.start().proceed()
        assertTrue(run.phase is RunPhase.Present)
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))
        run.elapse().choose(run.state.script.scenes[0].losingIds.first())
        assertTrue(run.phase is RunPhase.Flip)
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))
        run.elapse()
        assertTrue(run.phase is RunPhase.Danger)
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))
        run.elapse()
        assertTrue(run.phase is RunPhase.Lost)
        assertNull(Autoplay.next(run.state, AutoplayMode.SAFE, CHOOSE_DELAY_MS))
    }

    @Test
    fun modeNames_parseLikeTheDebugArgument() {
        assertEquals(AutoplayMode.SAFE, AutoplayMode.parse("safe"))
        assertEquals(AutoplayMode.LOSING, AutoplayMode.parse(" LOSING "))
        assertNull(AutoplayMode.parse("off"))
        assertNotNull(AutoplayMode.parse("Safe"))
    }

    /**
     * Plays the run the way StoryDirector does: the engine's tick and autoplay's move are both scheduled, and the
     * earlier one runs (the move first on a tie, which the engine accepts since Continue unlocks at that time).
     */
    private fun RunDriver.autoplay(mode: AutoplayMode): RunDriver = apply {
        if (state.phase == RunPhase.Idle) start()
        repeat(MAX_STEPS) {
            if (state.finished) return@apply
            val move = Autoplay.next(state, mode, CHOOSE_DELAY_MS)
            val tickAt = state.deadlineAtMs
            when {
                move != null && (tickAt == null || move.atMs <= tickAt) -> {
                    at(maxOf(now, move.atMs))
                    when (move) {
                        is AutoplayMove.Choose -> choose(move.optionId, move.by)
                        is AutoplayMove.Continue -> press()
                        is AutoplayMove.Gate -> gate(move.outcome)
                        is AutoplayMove.Breach -> breach(move.outcome)
                    }
                }
                tickAt != null -> at(maxOf(now, tickAt)).tick()
                else -> error("autoplay stuck in ${state.phase}")
            }
        }
        error("the run didn't end in $MAX_STEPS steps")
    }

    private companion object {
        const val CHOOSE_DELAY_MS = RunConfig.AUTOPLAY_CHOOSE_DELAY_MS
        const val MAX_STEPS = 100
    }
}
