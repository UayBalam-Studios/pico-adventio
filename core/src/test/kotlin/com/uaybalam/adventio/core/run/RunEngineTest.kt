package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.run.RunDriver.Companion.fieldOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-06–FR-10 and FR-12. Options are chosen by id, never by position. */
class RunEngineTest {
    @Test
    fun intro_continueBlockedUntil4000() {
        val run = RunDriver().start()
        run.at(3_999).press()
        assertEquals(RunPhase.Intro, run.phase)
        assertEquals("continue", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
        run.at(4_000).press()
        assertEquals(RunPhase.Present(0), run.phase)
    }

    @Test
    fun present_autoAdvancesToChoose_at2500() {
        val run = RunDriver().start().proceed()
        assertEquals(RunPhase.Present(0), run.phase)
        val presentAt = run.state.phaseAtMs
        run.at(presentAt + 2_499).tick()
        assertEquals(RunPhase.Present(0), run.phase)
        run.at(presentAt + 2_500).tick()
        assertEquals(RunPhase.Choose(0), run.phase)
    }

    @Test
    fun choose_inPresent_isIgnored() {
        val run = RunDriver().start().proceed()
        run.choose("s1-a")
        assertEquals(RunPhase.Present(0), run.phase)
        assertTrue(run.eventsNamed("choice_made").isEmpty())
    }

    @Test
    fun safePath_allScenes_reachesWon() {
        val run = RunDriver().toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick("s3-b")
        assertEquals(RunPhase.Safe(2, "s3-b"), run.phase)
        run.proceed()
        assertEquals(RunPhase.Epilogue, run.phase)
        run.proceed()
        assertEquals(RunPhase.Won, run.phase)
        assertEquals(RunEffect.Finished(won = true, scene = null), run.effects.filterIsInstance<RunEffect.Finished>().single())
        val expected =
            listOf(
                BeatKind.SETTING,
                BeatKind.SCENARIO, BeatKind.SAFE,
                BeatKind.SCENARIO, BeatKind.SAFE,
                BeatKind.SCENARIO, BeatKind.SAFE,
                BeatKind.EPILOGUE,
            )
        assertEquals(expected, run.beats)
        assertEquals(1, run.eventsNamed("run_won").size)
    }

    @Test
    fun losingPick_withRevealCompanion_isLost() {
        val run = RunDriver(companionId = "aldric").toFirstChoice().pick("s1-b")
        assertEquals(RunPhase.Lost(0, "s1-b"), run.phase)
        assertEquals(RunEffect.Finished(won = false, scene = 0), run.effects.filterIsInstance<RunEffect.Finished>().single())
        assertEquals(BeatKind.LOSS, run.beats.last())
        assertTrue(run.eventsNamed("rescue").isEmpty())
    }

    /** GUARD (2026-11-28): called before the pick, it catches a losing card at the flip, and the scene deals its cards again. */
    @Test
    fun guard_called_takesTheFallAtTheFlip_andTheSceneDealsAgain() {
        val run = RunDriver(companionId = "rook").toFirstChoice().ability()
        assertEquals(0, run.state.charges)
        assertEquals(0, run.state.guardedScene)
        assertEquals(0, fieldOf(run.eventsNamed("ability_used").single(), "charges_left"))
        run.pick("s1-b")
        assertEquals(RunPhase.Rescue(0, "s1-b"), run.phase)
        assertEquals(null, run.state.guardedScene)
        assertFalse(BeatKind.DANGER in run.beats)
        run.again()
        assertEquals(RunPhase.Choose(0, again = true), run.phase)
        assertEquals(null, run.state.chosen[0])
        assertEquals(mapOf(0 to "s1-b"), run.state.caught)
        run.choose("s1-b")
        assertEquals(RunPhase.Choose(0, again = true), run.phase)
        assertEquals("choose", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
        run.pick("s1-a")
        assertEquals(RunPhase.Safe(0, "s1-a"), run.phase)
        // Its one use is spent: the next losing pick ends the story.
        run.toNextChoice().pick("s2-c")
        assertEquals(RunPhase.Lost(1, "s2-c"), run.phase)
    }

    @Test
    fun guard_notCalled_isLost_andKeepsItsCharge() {
        val run = RunDriver(companionId = "rook").toFirstChoice().pick("s1-b")
        assertEquals(RunPhase.Lost(0, "s1-b"), run.phase)
        assertEquals(1, run.state.charges)
        assertTrue(run.eventsNamed("rescue").isEmpty())
        assertEquals(listOf(BeatKind.SETTING, BeatKind.SCENARIO, BeatKind.DANGER, BeatKind.LOSS), run.beats)
    }

    @Test
    fun guard_calledThenSafe_spendsTheCharge() {
        val run = RunDriver(companionId = "rook").toFirstChoice().ability().pick("s1-a")
        assertEquals(RunPhase.Safe(0, "s1-a"), run.phase)
        assertEquals(0, run.state.charges)
        assertEquals(null, run.state.guardedScene)
        run.toNextChoice().ability()
        assertEquals("ability", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
        run.pick("s2-c")
        assertEquals(RunPhase.Lost(1, "s2-c"), run.phase)
    }

    @Test
    fun guard_easy_twoUses_onePerScene() {
        val run = RunDriver(companionId = "rook", difficulty = Difficulty.EASY).toFirstChoice().ability()
        // Called once for the pick: pressing again changes nothing.
        run.ability()
        assertEquals(1, run.state.charges)
        run.pick("s1-b").again()
        // One catch a scene: the second deal can't call it again.
        run.ability()
        assertEquals(1, run.state.charges)
        run.pick("s1-a").toNextChoice().ability().pick("s2-c")
        assertEquals(RunPhase.Rescue(1, "s2-c"), run.phase)
        assertEquals(0, run.state.charges)
        run.again().pick("s2-a").toNextChoice().pick("s3-a")
        assertEquals(RunPhase.Lost(2, "s3-a"), run.phase)
    }

    @Test
    fun guard_isCalledOnlyInChoose_beforeThePick() {
        val run = RunDriver(companionId = "rook").start().proceed()
        assertEquals(RunPhase.Present(0), run.phase)
        run.ability()
        assertEquals(1, run.state.charges)
        assertEquals(null, run.state.guardedScene)
        run.elapse().choose("s1-b").ability()
        assertTrue(run.phase is RunPhase.Flip)
        assertEquals(1, run.state.charges)
        run.elapse().elapse()
        assertEquals(RunPhase.Lost(0, "s1-b"), run.phase)
    }

    @Test
    fun rescue_logsRescueEvent() {
        val run = RunDriver(companionId = "rook").toFirstChoice().ability().pick("s1-b")
        val rescue = run.eventsNamed("rescue").single()
        assertEquals("GUARD", fieldOf(rescue, "kind"))
        assertEquals("s1-b", fieldOf(rescue, "option"))
        assertEquals(0, fieldOf(rescue, "scene"))
        // The catch cues no clip and comes before the danger: the scene's clip keeps holding.
        assertEquals(RunPhase.Rescue(0, "s1-b"), run.phase)
        assertEquals(BeatKind.SCENARIO, run.beats.last())
    }

    @Test
    fun introContinue_goesStraightToScene1() {
        // The companion's entrance beat was removed (2026-10-20).
        val run = RunDriver().at(0L).start()
        run.proceed()
        assertEquals(RunPhase.Present(0), run.phase)
        assertEquals(listOf(BeatKind.SETTING, BeatKind.SCENARIO), run.beats)
        val phases = run.eventsNamed("run_phase").map { fieldOf(it, "from") to fieldOf(it, "to") }
        assertEquals(listOf("IDLE" to "INTRO", "INTRO" to "PRESENT"), phases)
    }

    /** TIME (2026-11-28) buys time in the timed mini-games only: no charges, no button, and a losing card ends the story. */
    @Test
    fun time_hasNoCharges_andALosingPickEndsTheStory() {
        val run = RunDriver(companionId = "mara").toFirstChoice()
        assertEquals(0, run.state.script.charges)
        run.ability()
        assertEquals("ability", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
        val ui = RunUiProjection.project(run.state, run.story, run.companion, run.now)
        assertFalse(ui.abilityVisible)
        assertEquals(0, ui.maxCharges)
        run.pick("s1-b")
        assertEquals(RunPhase.Lost(0, "s1-b"), run.phase)
        assertTrue(run.eventsNamed("rescue").isEmpty())
        assertEquals(RunOutcome.LOST, RunUiProjection.project(run.state, run.story, run.companion, run.now).outcome)
    }

    @Test
    fun reveal_marksFatal_spendsCharge_oncePerScene() {
        val run = RunDriver(companionId = "aldric", difficulty = Difficulty.EASY).toFirstChoice()
        run.ability()
        assertEquals(1, run.state.charges)
        assertEquals(setOf(0), run.state.revealed)
        val event = run.eventsNamed("ability_used").single()
        assertEquals("REVEAL", fieldOf(event, "kind"))
        assertEquals(1, fieldOf(event, "charges_left"))
        val ui = RunUiProjection.project(run.state, run.story, run.companion, run.now)
        assertEquals(listOf("s1-b"), ui.cards.filter { it.marked }.map { it.optionId })
        run.ability()
        assertEquals(1, run.state.charges)
        assertEquals("ability", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
    }

    @Test
    fun reveal_easy_twoScenes() {
        val run = RunDriver(companionId = "aldric", difficulty = Difficulty.EASY).toFirstChoice().ability().pick("s1-a").toNextChoice().ability()
        assertEquals(0, run.state.charges)
        assertEquals(setOf(0, 1), run.state.revealed)
    }

    @Test
    fun hints_easyEveryScene() {
        val run = RunDriver(difficulty = Difficulty.EASY).toFirstChoice()
        assertEquals(run.story.scenes[0].hint, RunUiProjection.project(run.state, run.story, run.companion, run.now).hint)
        run.pick("s1-a").toNextChoice().pick("s2-a").toNextChoice()
        assertEquals(listOf(0, 1, 2), run.eventsNamed("hint_shown").map { fieldOf(it, "scene") })
    }

    @Test
    fun hints_normalAndHardNever() {
        listOf(Difficulty.NORMAL, Difficulty.HARD).forEach { difficulty ->
            val run = RunDriver(difficulty = difficulty).toFirstChoice()
            assertTrue(run.eventsNamed("hint_shown").isEmpty())
            assertEquals(null, RunUiProjection.project(run.state, run.story, run.companion, run.now).hint)
        }
    }

    @Test
    fun hard_timeoutPicksAnOption_byTimeout() {
        val run = RunDriver(difficulty = Difficulty.HARD).toFirstChoice()
        val chooseAt = run.state.phaseAtMs
        assertEquals(chooseAt + 20_000, run.state.deadlineAtMs)
        run.at(chooseAt + 20_000).tick()
        assertTrue(run.phase is RunPhase.Flip)
        val choice = run.eventsNamed("choice_made").single()
        assertEquals("timeout", fieldOf(choice, "by"))
        assertTrue(fieldOf(choice, "option") in run.state.order[0])
    }

    @Test
    fun pause_shiftsHardDeadline() {
        val run = RunDriver(difficulty = Difficulty.HARD).toFirstChoice()
        val chooseAt = run.state.phaseAtMs
        run.at(chooseAt + 10_000).pause(PauseReason.USER)
        run.at(chooseAt + 15_000).resume(PauseReason.USER)
        assertEquals(chooseAt + 25_000, run.state.deadlineAtMs)
        run.at(chooseAt + 24_999).tick()
        assertEquals(RunPhase.Choose(0), run.phase)
        assertEquals(RunEffect.ScheduleTick(chooseAt + 25_000), run.effects.last())
    }

    @Test
    fun paused_ignoresContinueAndChoose() {
        val run = RunDriver().start().at(5_000).pause(PauseReason.USER).press()
        assertEquals(RunPhase.Intro, run.phase)
        run.resume(PauseReason.USER).proceed().elapse()
        assertEquals(RunPhase.Choose(0), run.phase)
        run.pause(PauseReason.USER).choose("s1-a")
        assertEquals(RunPhase.Choose(0), run.phase)
        assertTrue(run.eventsNamed("choice_made").isEmpty())
    }

    @Test
    fun systemPause_thenUserPause_resumesOnlyWhenBothCleared() {
        val run = RunDriver().start().at(1_000).pause(PauseReason.SYSTEM).pause(PauseReason.USER)
        assertEquals(1, run.effects.count { it is RunEffect.PauseMedia })
        run.at(2_000).resume(PauseReason.SYSTEM)
        assertTrue(run.state.paused)
        assertTrue(run.effects.none { it == RunEffect.ResumeMedia })
        run.at(3_000).resume(PauseReason.USER)
        assertFalse(run.state.paused)
        assertEquals(1, run.effects.count { it == RunEffect.ResumeMedia })
        assertEquals(2_000L, run.state.pausedTotalMs)
        assertEquals(listOf("SYSTEM", "USER"), run.eventsNamed("run_resumed").map { fieldOf(it, "reason") })
    }

    @Test
    fun sameSeedSameChoices_sameEffects() {
        // Hard's timeouts draw from the seed, before and after GUARD's catch (2026-11-28).
        fun play(): List<RunEffect> {
            val run = RunDriver(companionId = "rook", seed = 777L, story = Fixtures.flexible).toFirstChoice().ability()
            run.elapse().elapse() // a timeout pick, then its flip
            if (run.phase is RunPhase.Rescue) run.again().elapse().elapse()
            return run.effects.toList()
        }
        assertEquals(play(), play())
    }

    @Test
    fun optionOrder_isPermutation() {
        (1L..50L).forEach { seed ->
            val run = RunDriver(seed = seed).start()
            run.story.scenes.forEachIndexed { index, scene ->
                assertEquals(scene.options.map { it.id }.sorted(), run.state.order[index].sorted())
            }
        }
    }

    @Test
    fun exit_abandonsTheRun() {
        val run = RunDriver().toFirstChoice()
        run.act(RunAction.Exit("user", run.now))
        assertEquals(RunPhase.Abandoned("user"), run.phase)
        assertEquals("user", fieldOf(run.eventsNamed("run_abandoned").single(), "reason"))
        assertTrue(run.effects.none { it is RunEffect.Finished })
    }

    /** Flexible options (2026-10-20): the frozen variant has a two-choice scene 1 and two losing cards in scene 2. */
    @Test
    fun flexible_eitherLosingCardEndsTheRun_theSafeOneGoesOn() {
        for (losing in listOf("s2-b", "s2-c")) {
            val run = RunDriver(story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice().pick(losing)
            assertEquals(RunPhase.Lost(1, losing), run.phase)
            assertEquals(true, fieldOf(run.eventsNamed("choice_made").last(), "losing"))
        }
        // GUARD catches one of the two losing cards; the other still ends the story in the second deal (one catch a scene).
        val caught = RunDriver("rook", story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice().ability().pick("s2-b")
        assertEquals(RunPhase.Rescue(1, "s2-b"), caught.phase)
        caught.again().pick("s2-c")
        assertEquals(RunPhase.Lost(1, "s2-c"), caught.phase)
        val safe = RunDriver(story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice().pick("s2-a")
        assertEquals(RunPhase.Safe(1, "s2-a"), safe.phase)
    }

    @Test
    fun flexible_aTwoChoiceScene_isShuffledAndPlayed() {
        val orders = (1L..40L).map { seed -> RunDriver(seed = seed, story = Fixtures.flexible).start().state.order[0] }.toSet()
        assertEquals(setOf(listOf("s1-b", "s1-c"), listOf("s1-c", "s1-b")), orders)
        val run = RunDriver(story = Fixtures.flexible).toFirstChoice()
        assertEquals(2, run.state.order[0].size)
        assertEquals(2, RunUiProjection.project(run.state, run.story, run.companion, run.now).cards.size)
        run.pick("s1-b")
        assertEquals(RunPhase.Lost(0, "s1-b"), run.phase)
    }

    @Test
    fun reveal_marksOnlyTheFirstLosingCardInTheShownOrder() {
        val marked =
            (1L..40L).map { seed ->
                val run = RunDriver("aldric", seed = seed, story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice()
                assertEquals(null, run.state.revealedCard(1))
                run.ability()
                val expected = run.state.order[1].first { it != "s2-a" }
                assertEquals(expected, run.state.revealedCard(1))
                val ui = RunUiProjection.project(run.state, run.story, run.companion, run.now)
                assertEquals(listOf(expected), ui.cards.filter { it.marked }.map { it.optionId })
                // Marking costs no draw: the RNG is where the orders left it.
                assertEquals(run.state.orderDraws, run.state.rngDraws)
                expected
            }
        // Random to the player: either losing card can be the marked one.
        assertEquals(setOf("s2-b", "s2-c"), marked.toSet())
    }

    @Test
    fun theStorysDifficulty_setsChargesHintsAndTheTimer() {
        val hard = RunDriver(story = Fixtures.flexible)
        assertEquals(Difficulty.HARD, hard.state.setup.difficulty)
        assertEquals(1, hard.state.script.charges)
        assertFalse(hard.state.script.hints)
        assertEquals(RunConfig.DECISION_MS, hard.state.script.decisionMs)
        assertEquals("HARD", fieldOf(hard.start().eventsNamed("run_started").single(), "difficulty"))
        val easy = RunDriver(story = Fixtures.flexible.copy(difficulty = "EASY")).state.script
        assertEquals(2, easy.charges)
        assertTrue(easy.hints)
        assertEquals(null, easy.decisionMs)
        assertEquals(1, RunDriver().state.script.charges) // the Sunlit Grove fixture has no difficulty: NORMAL
    }

    @Test
    fun hard_timeoutInATwoChoiceScene_picksOneOfTheTwo() {
        (1L..10L).forEach { seed ->
            val run = RunDriver(seed = seed, story = Fixtures.flexible).toFirstChoice()
            run.elapse()
            assertTrue(fieldOf(run.eventsNamed("choice_made").single(), "option") in setOf("s1-b", "s1-c"))
        }
    }

    /** GUARD (2026-11-28) catches a losing card the Hard countdown picked, as one the player picked. */
    @Test
    fun guard_catchesAHardTimeoutPick() {
        val caught =
            (1L..40L).filter { seed ->
                val run = RunDriver("rook", seed = seed, story = Fixtures.flexible).toFirstChoice().ability()
                run.elapse() // the countdown runs out: a random card
                val losing = fieldOf(run.eventsNamed("choice_made").last(), "losing") == true
                run.elapse() // the flip
                assertTrue(if (losing) run.phase is RunPhase.Rescue else run.phase is RunPhase.Safe)
                losing
            }
        assertTrue(caught.isNotEmpty())
    }

    /** The second deal counts down again, and its timeout never picks the caught card (choose() would refuse it). */
    @Test
    fun hard_theSecondDeal_countsDownAgain_andNeverTimesOutOntoTheCaughtCard() {
        val picks =
            (1L..30L).map { seed ->
                val run = RunDriver("rook", seed = seed, story = Fixtures.flexible).toFirstChoice().pick("s1-c").toNextChoice().ability().pick("s2-b").again()
                assertEquals(run.state.phaseAtMs + RunConfig.DECISION_MS, run.state.deadlineAtMs)
                run.elapse()
                val choice = run.eventsNamed("choice_made").last()
                assertEquals("timeout", fieldOf(choice, "by"))
                assertTrue(run.phase is RunPhase.Flip)
                fieldOf(choice, "option")
            }
        assertEquals(setOf("s2-a", "s2-c"), picks.toSet())
    }
}
