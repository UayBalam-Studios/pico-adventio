package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.creature.MinigameCreature
import com.uaybalam.adventio.core.run.PauseReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mini-game's lifecycle (2026-11-23): offer, start, the window's minimize and restore, its lifecycle, every way out. */
class MinigameMachineTest {
    private var now = 0L
    private var state = MinigameLife()
    private val effects = mutableListOf<MinigameEffect>()

    private fun feed(input: MinigameInput): MinigameStep =
        MinigameMachine.reduce(state, input, now).also {
            state = it.state
            effects += it.effects
        }

    private fun context(
        moment: GameMoment,
        paused: Boolean = false,
        blocked: String? = null,
    ) = feed(MinigameInput.Context(MinigameContext(moment, paused, blocked)))

    private fun logs(name: String) = effects.filterIsInstance<MinigameEffect.Log>().map { it.evt }.filter { it.name == name }

    private fun field(
        evt: com.uaybalam.adventio.core.log.Evt,
        key: String,
    ): Any? = evt.fields.firstOrNull { it.first == key }?.second

    private fun actions(step: MinigameStep) = step.effects.filterNot { it is MinigameEffect.Log }

    /** To RUNNING with the window hidden. */
    private fun running() {
        context(GameMoment.PRESENT)
        context(GameMoment.CHOOSE)
        feed(MinigameInput.Start)
        feed(MinigameInput.Minimized(ok = true, hidden = true))
        feed(MinigameInput.Placed)
        assertEquals(MinigamePhase.RUNNING, state.phase)
    }

    @Test
    fun onOffer_inTheGamesScene_whenNothingBlocksIt() {
        context(GameMoment.PRESENT)
        assertEquals(MinigamePhase.OFFERED, state.phase)
        assertEquals(MinigameStatus.OFFERED, state.status)
        assertEquals(true, field(logs("minigame_offer").single(), "offered"))
        context(GameMoment.CHOOSE)
        assertEquals(MinigamePhase.OFFERED, state.phase)
        context(GameMoment.NONE)
        assertEquals(MinigamePhase.IDLE, state.phase)
        assertNull(state.status)
    }

    @Test
    fun aBlock_isLoggedOnce_andLifting_itOffersTheGame() {
        context(GameMoment.PRESENT, blocked = MinigameMachine.BLOCK_NO_ROOM)
        context(GameMoment.CHOOSE, blocked = MinigameMachine.BLOCK_NO_ROOM)
        assertEquals(MinigamePhase.IDLE, state.phase)
        assertEquals(listOf(MinigameMachine.BLOCK_NO_ROOM), logs("minigame_offer").map { field(it, "reason") })
        context(GameMoment.CHOOSE, blocked = MinigameMachine.BLOCK_REDUCE_MOTION)
        assertEquals(MinigameMachine.BLOCK_REDUCE_MOTION, field(logs("minigame_offer").last(), "reason"))
        context(GameMoment.CHOOSE)
        assertEquals(MinigamePhase.OFFERED, state.phase)
        context(GameMoment.CHOOSE, blocked = MinigameMachine.BLOCK_DISABLED)
        assertEquals(MinigamePhase.IDLE, state.phase)
        assertEquals(false, field(logs("minigame_offer").last(), "offered"))
    }

    @Test
    fun start_hidesTheWindow_standsThePieces_thenRuns() {
        context(GameMoment.CHOOSE)
        val start = feed(MinigameInput.Start)
        assertEquals(listOf(MinigameEffect.MinimizeWindow, MinigameEffect.Place), actions(start))
        assertEquals(MinigameStatus.PREPARING, state.status)
        assertEquals(MinigameCreature.RUNNING, state.creature)
        assertTrue("its own ON_STOP is expected while it hides the window", state.ownsWindow)
        assertEquals(emptyList<MinigameEffect>(), actions(feed(MinigameInput.Minimized(ok = true, hidden = true))))
        assertEquals(MinigamePhase.STARTING, state.phase)
        assertEquals(listOf(MinigameEffect.Begin), actions(feed(MinigameInput.Placed)))
        assertEquals(MinigameStatus.RUNNING, state.status)
        assertTrue(state.playing)
    }

    @Test
    fun start_isRefused_beforeTheChoice_orWhilePaused() {
        context(GameMoment.PRESENT)
        feed(MinigameInput.Start)
        assertEquals(MinigamePhase.OFFERED, state.phase)
        context(GameMoment.CHOOSE, paused = true)
        feed(MinigameInput.Start)
        assertEquals(MinigamePhase.OFFERED, state.phase)
        assertEquals(listOf("not_choosing", "paused"), logs("minigame_rejected").map { field(it, "reason") })
    }

    @Test
    fun aWin_bringsTheWindowBack_thenBecomesThePick() {
        running()
        val end = feed(MinigameInput.Ended(MinigameResult.WIN, "hits"))
        assertEquals(
            listOf(MinigameEffect.Halt, MinigameEffect.Remove, MinigameEffect.RestoreWindow, MinigameEffect.ExpireRestore(state.attempt)),
            actions(end),
        )
        assertEquals(MinigameStatus.ENDING, state.status)
        assertEquals(MinigameCreature.FELLED, state.creature)
        feed(MinigameInput.Restored(ok = true))
        assertEquals("it waits for the window", MinigamePhase.ENDING, state.phase)
        val back = feed(MinigameInput.Window(foreground = true))
        assertTrue(back.handled)
        assertEquals(listOf<MinigameEffect>(MinigameEffect.Pick(MinigameResult.WIN)), actions(back))
        assertEquals(MinigamePhase.DONE, state.phase)
        assertNull(state.status)
        // Felled for the rest of the run, and not offered again.
        context(GameMoment.NONE)
        context(GameMoment.CHOOSE)
        assertEquals(MinigamePhase.DONE, state.phase)
        assertEquals(MinigameCreature.FELLED, state.creature)
    }

    @Test
    fun aLoss_leavesHimSurvived() {
        running()
        feed(MinigameInput.Ended(MinigameResult.LOSE, "burns"))
        feed(MinigameInput.Window(foreground = true))
        assertEquals(MinigameEffect.Pick(MinigameResult.LOSE), effects.last { it is MinigameEffect.Pick })
        assertEquals(MinigameCreature.SURVIVED, state.creature)
    }

    @Test
    fun theWindowsOwnStopAndStart_areTheGames_whileItHidesIt() {
        context(GameMoment.CHOOSE)
        feed(MinigameInput.Start)
        assertTrue(feed(MinigameInput.Window(foreground = false)).handled)
        feed(MinigameInput.Minimized(ok = true, hidden = true))
        feed(MinigameInput.Placed)
        val stop = feed(MinigameInput.Window(foreground = false))
        assertTrue(stop.handled)
        assertEquals(emptyList<MinigameEffect>(), actions(stop))
        // Not the game's: the app's own SYSTEM pause.
        val idle = MinigameMachine.reduce(MinigameLife(), MinigameInput.Window(foreground = false), now)
        assertFalse(idle.handled)
        assertFalse(MinigameMachine.reduce(MinigameLife(), MinigameInput.Window(foreground = true), now).handled)
    }

    @Test
    fun aWindowBroughtBackByHand_pausesTheRun_andResumingHidesItAgain() {
        running()
        val back = feed(MinigameInput.Window(foreground = true))
        assertTrue(back.handled)
        assertEquals(listOf<MinigameEffect>(MinigameEffect.PauseRun(PauseReason.USER)), actions(back))
        assertTrue(state.userPaused)
        assertFalse(state.windowHidden)
        context(GameMoment.CHOOSE, paused = true)
        assertFalse(state.playing)
        // Its ON_STOP is the app's now (the window is the player's).
        assertFalse(feed(MinigameInput.Window(foreground = false)).handled)
        val resumed = context(GameMoment.CHOOSE, paused = false)
        assertEquals(listOf<MinigameEffect>(MinigameEffect.MinimizeWindow), actions(resumed))
        feed(MinigameInput.Minimized(ok = true, hidden = true))
        assertTrue(state.windowHidden)
        assertEquals(MinigamePhase.RUNNING, state.phase)
    }

    @Test
    fun aFailedRehide_endsTheGame_withTheCards() {
        running()
        feed(MinigameInput.Window(foreground = true))
        context(GameMoment.CHOOSE, paused = true)
        context(GameMoment.CHOOSE, paused = false)
        feed(MinigameInput.Minimized(ok = false, hidden = false))
        assertEquals(MinigamePhase.FALLBACK, state.phase)
        assertNull(state.status)
    }

    @Test
    fun theRoomGoingToTheBackground_pausesTheRun() {
        running()
        val away = feed(MinigameInput.Room(foreground = false))
        assertEquals(listOf<MinigameEffect>(MinigameEffect.PauseRun(PauseReason.SYSTEM)), actions(away))
        assertEquals(emptyList<MinigameEffect>(), actions(feed(MinigameInput.Room(foreground = false))))
        assertEquals(listOf<MinigameEffect>(MinigameEffect.ResumeRun(PauseReason.SYSTEM)), actions(feed(MinigameInput.Room(foreground = true))))
        // With the window up, the room's lifecycle isn't the game's.
        assertFalse(MinigameMachine.reduce(MinigameLife(), MinigameInput.Room(foreground = false), now).handled)
    }

    @Test
    fun everyWayOut_bringsTheWindowBackFirst_andPicksNothing() {
        val ways: List<() -> Unit> =
            listOf(
                { feed(MinigameInput.Stop(MinigameMachine.STOP_EXIT)) },
                { context(GameMoment.NONE) },
                { context(GameMoment.CHOOSE, blocked = MinigameMachine.BLOCK_NO_ROOM) },
                { context(GameMoment.CHOOSE, blocked = MinigameMachine.BLOCK_REDUCE_MOTION) },
            )
        for (way in ways) {
            state = MinigameLife()
            effects.clear()
            running()
            way()
            val restore = effects.indexOf(MinigameEffect.RestoreWindow)
            assertTrue("the window comes back", restore >= 0)
            assertTrue("the game stops first", effects.indexOf(MinigameEffect.Halt) in 0 until restore)
            feed(MinigameInput.Window(foreground = true))
            assertTrue(effects.none { it is MinigameEffect.Pick })
            assertEquals(MinigameCreature.NONE, state.creature)
            assertTrue(state.phase == MinigamePhase.IDLE || state.phase == MinigamePhase.OFFERED)
        }
    }

    @Test
    fun aStopWithTheRoomPaused_releasesThatPause() {
        running()
        feed(MinigameInput.Room(foreground = false))
        val stop = feed(MinigameInput.Stop(MinigameMachine.STOP_EXIT))
        assertTrue(MinigameEffect.ResumeRun(PauseReason.SYSTEM) in actions(stop))
    }

    @Test
    fun aStop_putsTheGameBackOnOffer() {
        running()
        feed(MinigameInput.Stop(MinigameMachine.STOP_USER))
        feed(MinigameInput.Window(foreground = true))
        assertEquals(MinigamePhase.OFFERED, state.phase)
    }

    @Test
    fun aFailedMinimize_fallsBackToTheCards_forTheRun() {
        context(GameMoment.CHOOSE)
        feed(MinigameInput.Start)
        val failed = feed(MinigameInput.Minimized(ok = false, hidden = false))
        assertEquals(listOf<MinigameEffect>(MinigameEffect.Remove), actions(failed))
        assertEquals(MinigamePhase.FALLBACK, state.phase)
        assertNull(state.status)
        context(GameMoment.CHOOSE)
        assertEquals(MinigamePhase.FALLBACK, state.phase)
        assertEquals(MinigameMachine.STOP_MINIMIZE_FAILED, field(logs("minigame_fallback").single(), "reason"))
        // Without a window navigator at all, the same.
        val none = MinigameMachine.reduce(MinigameLife(phase = MinigamePhase.STARTING), MinigameInput.Minimized(ok = null, hidden = false), now)
        assertEquals(MinigamePhase.FALLBACK, none.state.phase)
    }

    @Test
    fun thePick_waitsForAPausedRun() {
        running()
        feed(MinigameInput.Ended(MinigameResult.WIN, "hits"))
        context(GameMoment.CHOOSE, paused = true)
        feed(MinigameInput.Window(foreground = true))
        assertTrue(effects.none { it is MinigameEffect.Pick })
        assertEquals(MinigamePhase.ENDING, state.phase)
        context(GameMoment.CHOOSE, paused = false)
        assertEquals(MinigameEffect.Pick(MinigameResult.WIN), effects.last())
    }

    @Test
    fun theWaitForTheWindow_runsOut_orARefusedRestore_goesOn() {
        running()
        feed(MinigameInput.Ended(MinigameResult.WIN, "hits"))
        feed(MinigameInput.RestoreExpired(state.attempt - 1))
        assertEquals("an old start's timer is ignored", MinigamePhase.ENDING, state.phase)
        feed(MinigameInput.RestoreExpired(state.attempt))
        assertEquals(MinigamePhase.DONE, state.phase)

        state = MinigameLife()
        effects.clear()
        running()
        feed(MinigameInput.Ended(MinigameResult.LOSE, "burns"))
        feed(MinigameInput.Restored(ok = false))
        assertEquals(MinigameEffect.Pick(MinigameResult.LOSE), effects.last())
    }

    @Test
    fun aStop_whileTheWindowComesBack_dropsThePick() {
        running()
        feed(MinigameInput.Ended(MinigameResult.WIN, "hits"))
        feed(MinigameInput.Stop(MinigameMachine.STOP_EXIT))
        context(GameMoment.NONE)
        feed(MinigameInput.Window(foreground = true))
        assertTrue(effects.none { it is MinigameEffect.Pick })
        assertEquals(MinigameCreature.NONE, state.creature)
    }

    @Test
    fun withTheWindowLeftUp_aPauseDoesntHideItOnResume() {
        context(GameMoment.CHOOSE)
        feed(MinigameInput.Start)
        feed(MinigameInput.Minimized(ok = true, hidden = false))
        feed(MinigameInput.Placed)
        context(GameMoment.CHOOSE, paused = true)
        assertEquals(emptyList<MinigameEffect>(), actions(context(GameMoment.CHOOSE, paused = false)))
    }

    @Test
    fun withTheWindowLeftUp_theResultPicksAtOnce() {
        context(GameMoment.CHOOSE)
        feed(MinigameInput.Start)
        feed(MinigameInput.Minimized(ok = true, hidden = false))
        feed(MinigameInput.Placed)
        val end = feed(MinigameInput.Ended(MinigameResult.WIN, "dbg"))
        assertEquals(listOf(MinigameEffect.Halt, MinigameEffect.Remove, MinigameEffect.Pick(MinigameResult.WIN)), actions(end))
    }

    @Test
    fun theStates_areLogged() {
        running()
        assertEquals(
            listOf("idle>offered", "offered>starting", "starting>running"),
            logs("minigame_state").map { "${field(it, "from")}>${field(it, "to")}" },
        )
    }
}
