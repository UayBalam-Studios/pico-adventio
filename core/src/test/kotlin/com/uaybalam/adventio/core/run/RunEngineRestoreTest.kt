package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.RunDriver.Companion.fieldOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-22 Resume. A run saved at PRESENT(k) and restored from its scene start meets the same cards and Hard-timeout
 * picks as the uninterrupted run with the same seed and choices; a GUARD call or catch made in the scene is undone
 * with it (2026-11-28). Options are chosen by id.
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

    /** GUARD (2026-11-28): a run interrupted after Rook's catch resumes at the scene's start, its charge back and nothing caught. */
    @Test
    fun guard_interruptedAfterTheCatch_replaysTheSceneWithTheChargeBack() {
        val full = RunDriver("rook").toFirstChoice().pick("s1-a").toNextChoice().ability().pick("s2-c").again()
        assertEquals(RunPhase.Choose(1, again = true), full.phase)
        val start = full.saved.last()
        assertEquals(SceneStart(scene = 1, charges = 1, revealed = emptySet(), rngDraws = 0), start)
        val restored = RunDriver("rook").at(full.now).restore(start)
        assertEquals(RunPhase.Present(1), restored.phase)
        assertEquals(1, restored.state.charges)
        assertEquals(emptyMap<Int, String>(), restored.state.caught)
        assertEquals(null, restored.state.guardedScene)
        // The same call and catch play again from there.
        restored.elapse().ability().pick("s2-c")
        assertEquals(RunPhase.Rescue(1, "s2-c"), restored.phase)
    }

    /** Hard (the flexible story): a timeout before Rook's catch and one after it are two draws, replayed by the next scene's snapshot. */
    @Test
    fun hard_restoredAfterTwoTimeouts_timesOutOnTheSameCard() {
        val seed =
            (1L..60L).first { candidate ->
                val probe = RunDriver("rook", seed = candidate, story = Fixtures.flexible).toFirstChoice().ability()
                probe.elapse()
                fieldOf(probe.eventsNamed("choice_made").last(), "losing") == true
            }
        val full = RunDriver("rook", seed = seed, story = Fixtures.flexible).toFirstChoice().ability()
        full.elapse().elapse() // scene 1's timeout picks the losing card, and Rook catches it: one draw
        assertTrue(full.phase is RunPhase.Rescue)
        full.again().elapse().elapse() // the second deal's timeout: the safe card, a second draw
        assertTrue(full.phase is RunPhase.Safe)
        full.proceed()
        assertEquals(RunPhase.Present(1), full.phase)
        val start = full.saved.last()
        assertEquals(2, start.rngDraws)
        assertEquals(full.state.orderDraws + 2, full.state.rngDraws)

        val restored = RunDriver("rook", seed = seed, story = Fixtures.flexible).at(full.now).restore(start)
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

        // Rook: calling GUARD in scene 2 spends his charge; RESCUE(1)'s snapshot still has the scene start.
        val guard = RunDriver("rook").toFirstChoice().pick("s1-a").toNextChoice().ability().pick("s2-c")
        assertEquals(RunPhase.Rescue(1, "s2-c"), guard.phase)
        assertEquals(SceneStart(scene = 1, charges = 1, revealed = emptySet(), rngDraws = 0), guard.saved.last())
        assertEquals(0, guard.state.charges)
        assertEquals(guard.state.orderDraws, guard.state.rngDraws)
    }

    @Test
    fun everyPhaseChangeFromScene1_savesTheRun_andTheWinDeletesIt() {
        val run = RunDriver().start() // INTRO
        assertTrue(run.saved.isEmpty())
        run.proceed() // INTRO → PRESENT(0)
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
