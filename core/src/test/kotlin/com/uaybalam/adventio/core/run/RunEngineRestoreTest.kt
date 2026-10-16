package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.RunDriver.Companion.fieldOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-22 Resume. A run saved at PRESENT(k) and restored from its scene start meets the same cards, Hard-timeout
 * picks and GAMBLE rolls as the uninterrupted run with the same seed and choices. The PRD's single test (one
 * REVEAL, then a later GAMBLE roll) needs two companions, so it is split. Options are chosen by id.
 */
class RunEngineRestoreTest {
    /** The effects after [mark], without the `ms` fields: a restored run counts its time from the restore. */
    private fun RunDriver.effectsSince(mark: Int): List<RunEffect> =
        effects.drop(mark).map { effect ->
            if (effect is RunEffect.Log) RunEffect.Log(Evt(effect.evt.name, effect.evt.fields.filter { it.first != "ms" })) else effect
        }

    /** Plays [moves] on both runs from where they stand and checks they produce the same effects. */
    private fun assertSamePlay(full: RunDriver, restored: RunDriver, moves: RunDriver.() -> Unit) {
        val fullMark = full.effects.size
        val restoredMark = restored.effects.size
        full.moves()
        restored.moves()
        assertEquals(full.effectsSince(fullMark), restored.effectsSince(restoredMark))
        assertEquals(full.phase, restored.phase)
    }

    @Test
    fun reveal_restoredAtScene2_playsLikeTheUninterruptedRun() {
        val full = RunDriver("aldric").toFirstChoice().ability().pick("s1-a").proceed()
        assertEquals(RunPhase.Present(1), full.phase)
        val start = full.saved.last()
        assertEquals(SceneStart(scene = 1, charges = 0, revealed = setOf(0), rngDraws = 0), start)

        val restored = RunDriver("aldric").at(full.now).restore(start)
        assertEquals(RunPhase.Present(1), restored.phase)
        assertEquals(full.state.order, restored.state.order)
        assertEquals(full.state.rngState, restored.state.rngState)
        assertEquals(0, restored.state.charges)
        assertEquals(setOf(0), restored.state.revealed)
        assertEquals(listOf(1), restored.eventsNamed("snapshot_restored").map { fieldOf(it, "scene") })
        assertEquals(fieldOf(full.eventsNamed("options_shown").last(), "order"), fieldOf(restored.eventsNamed("options_shown").single(), "order"))
        assertEquals(listOf(start), restored.saved)

        assertSamePlay(full, restored) { elapse().pick("s2-a").toNextChoice().pick("s3-b").proceed().proceed() }
        assertEquals(RunPhase.Won, restored.phase)
    }

    @Test
    fun gamble_restoredAtScene2_rollsLikeTheUninterruptedRun() {
        val seeds = GambleSeeds.seeds
        val outcomes =
            listOf(seeds.win, seeds.loss).map { seed ->
                val full = RunDriver("mara", seed = seed).toFirstChoice().pick("s1-a").proceed()
                val start = full.saved.last()
                assertEquals(SceneStart(scene = 1, charges = 1, revealed = emptySet(), rngDraws = 0), start)
                val restored = RunDriver("mara", seed = seed).at(full.now).restore(start)
                assertSamePlay(full, restored) { elapse().pick("s2-c") }
                restored.phase
            }
        // A safe scene 1 leaves the roll at the same draw as GambleSeeds' scene-1 roll, so both outcomes are covered.
        assertEquals(listOf(RunPhase.Rescue(1), RunPhase.Lost(1, "s2-c", gambleFailed = true)), outcomes)
    }

    @Test
    fun hard_restoredAfterATimeout_timesOutOnTheSameCard() {
        val full = RunDriver("rook", Difficulty.HARD).toFirstChoice()
        full.elapse() // scene 1's timeout picks a card: one step-2 draw
        full.elapse() // FLIP → SAFE or DANGER
        if (full.phase is RunPhase.Danger) full.elapse() // GUARD saves it
        full.proceed()
        assertEquals(RunPhase.Present(1), full.phase)
        val start = full.saved.last()
        assertEquals(1, start.rngDraws)
        assertEquals(full.state.orderDraws + 1, full.state.rngDraws)

        val restored = RunDriver("rook", Difficulty.HARD).at(full.now).restore(start)
        assertEquals(full.state.rngState, restored.state.rngState)
        assertSamePlay(full, restored) { elapse().elapse() } // PRESENT(1) → CHOOSE(1) → the timeout pick
        assertEquals("timeout", fieldOf(restored.eventsNamed("choice_made").single(), "by"))
    }

    @Test
    fun snapshotsInAScene_keepTheValuesTheSceneStartedWith() {
        // Easy Aldric: a REVEAL in scene 2 spends a charge, but the scene's snapshots keep both charges.
        val reveal = RunDriver("aldric", Difficulty.EASY).toFirstChoice().pick("s1-a").toNextChoice()
        reveal.ability().pick("s2-a")
        assertEquals(RunPhase.Safe(1, "s2-a"), reveal.phase)
        assertEquals(SceneStart(scene = 1, charges = 2, revealed = emptySet(), rngDraws = 0), reveal.saved.last())
        assertEquals(1, reveal.state.charges)

        // Mara: the GAMBLE roll in scene 2 spends a charge and a draw; RESCUE(1)'s snapshot still has the scene start.
        val gamble = RunDriver("mara", seed = GambleSeeds.seeds.win).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-c")
        assertEquals(RunPhase.Rescue(1), gamble.phase)
        assertEquals(SceneStart(scene = 1, charges = 1, revealed = emptySet(), rngDraws = 0), gamble.saved.last())
        assertEquals(0, gamble.state.charges)
        assertEquals(gamble.state.orderDraws + 1, gamble.state.rngDraws)
    }

    @Test
    fun everyPhaseChangeFromScene1_savesTheRun_andTheWinDeletesIt() {
        val run = RunDriver().start().proceed() // INTRO → COMPANION
        assertTrue(run.saved.isEmpty())
        run.proceed() // → PRESENT(0)
        assertEquals(listOf(SceneStart(scene = 0, charges = 1, revealed = emptySet(), rngDraws = 0)), run.saved)
        run.elapse().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick("s3-b").proceed().proceed()
        assertEquals(RunPhase.Won, run.phase)
        // One save per phase change from PRESENT(0) to EPILOGUE, none at WON; the win deletes the saved run.
        val saving = run.eventsNamed("run_phase").map { fieldOf(it, "to") }.dropWhile { it != "PRESENT" }.filter { it != "WON" }
        assertEquals(saving.size, run.saved.size)
        assertEquals(listOf("won"), run.deleted)
    }

    @Test
    fun aLoss_deletesTheSavedRun() {
        val run = RunDriver("aldric").toFirstChoice().pick("s1-b")
        assertTrue(run.phase is RunPhase.Lost)
        assertEquals(listOf("lost"), run.deleted)
    }

    @Test
    fun exitStory_deletesTheSavedRun_aClosedWindowKeepsIt() {
        val exited = RunDriver().toFirstChoice()
        exited.act(RunAction.Exit(RunAction.Exit.USER, exited.now))
        assertEquals(listOf("exit"), exited.deleted)

        val closed = RunDriver().toFirstChoice()
        closed.act(RunAction.Exit(RunAction.Exit.WINDOW_CLOSED, closed.now))
        assertEquals(RunPhase.Abandoned(RunAction.Exit.WINDOW_CLOSED), closed.phase)
        assertTrue(closed.deleted.isEmpty())

        // Before PRESENT(0) this run has saved nothing, so there is nothing to delete.
        val early = RunDriver().start()
        early.act(RunAction.Exit(RunAction.Exit.USER, early.now))
        assertTrue(early.deleted.isEmpty())
    }

    @Test
    fun restore_rejectsASceneOutsideTheStory() {
        assertThrows(IllegalArgumentException::class.java) { RunDriver().restore(SceneStart(scene = 3, charges = 1, revealed = emptySet(), rngDraws = 0)) }
    }
}
