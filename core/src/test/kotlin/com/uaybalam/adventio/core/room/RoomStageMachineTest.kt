package com.uaybalam.adventio.core.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The room Stage's lifecycle (branch room-stage-props, 2026-10-26): every transition of [RoomStageMachine]. */
class RoomStageMachineTest {
    private var now = 1_000L

    private fun step(
        state: RoomStage,
        input: RoomInput,
    ): RoomStep = RoomStageMachine.reduce(state, input, now)

    private fun RoomStep.then(input: RoomInput): RoomStep = step(state, input)

    private fun RoomStep.logged(): List<String> =
        effects.filterIsInstance<RoomEffect.Log>().map { e -> (listOf(e.evt.name) + e.evt.fields.map { "${it.first}=${it.second}" }).joinToString(" ") }

    private fun RoomStep.actions(): List<RoomEffect> = effects.filterNot { it is RoomEffect.Log }

    private val off = RoomStage()

    private fun opening(): RoomStep = step(off, RoomInput.Want(true, "begin"))

    private fun open(): RoomStep = opening().then(RoomInput.Opened(1, RoomOpenResult.Allowed)).then(RoomInput.Ready)

    private fun closing(): RoomStep = open().then(RoomInput.Want(false, "user"))

    @Test
    fun aStory_opensTheRoom_andHoldsItsPropsMeanwhile() {
        val s = opening()
        assertEquals(RoomPhase.OPENING, s.state.phase)
        assertEquals(1, s.state.attempt)
        assertTrue(s.state.wanted)
        assertEquals(StoryPropsSpace.HOLD, s.state.space)
        assertEquals(listOf(RoomEffect.Open(1), RoomEffect.ExpireHold(1)), s.actions())
        assertEquals(listOf("room_stage state=opening attempt=1 reason=begin"), s.logged())
    }

    @Test
    fun allowed_waitsForTheRoomsView_thenThePropsMoveIn() {
        val allowed = opening().then(RoomInput.Opened(1, RoomOpenResult.Allowed))
        assertEquals(RoomPhase.OPENING, allowed.state.phase)
        assertTrue(allowed.effects.isEmpty())
        now += 160
        val ready = allowed.then(RoomInput.Ready)
        assertEquals(RoomPhase.OPEN, ready.state.phase)
        assertEquals(StoryPropsSpace.ROOM, ready.state.space)
        assertEquals(listOf("room_stage state=open attempt=1 ms=160"), ready.logged())
    }

    @Test
    fun aRefusalOrAnError_leavesThePropsAroundTheWindow() {
        val refused = opening().then(RoomInput.Opened(1, RoomOpenResult.NotAllowed))
        assertEquals(RoomPhase.REFUSED, refused.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, refused.state.space)
        assertEquals(listOf("room_stage state=refused attempt=1"), refused.logged())
        val error = opening().then(RoomInput.Opened(1, RoomOpenResult.Error(7, "busy")))
        assertEquals(RoomPhase.ERROR, error.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, error.state.space)
        assertEquals(listOf("room_stage state=error attempt=1 code=7 reason=busy"), error.logged())
    }

    @Test
    fun aLateAnswer_toAnOldAttempt_isIgnored() {
        val s = opening().then(RoomInput.Opened(0, RoomOpenResult.NotAllowed))
        assertEquals(RoomPhase.OPENING, s.state.phase)
        assertTrue(s.effects.isEmpty())
    }

    @Test
    fun aRestart_keepsTheRoomOpen() {
        val s = open().then(RoomInput.Want(true, "restart"))
        assertEquals(RoomPhase.OPEN, s.state.phase)
        assertEquals(StoryPropsSpace.ROOM, s.state.space)
        assertTrue(s.effects.isEmpty())
    }

    @Test
    fun leavingTheStory_closesTheRoom() {
        val s = closing()
        assertEquals(RoomPhase.CLOSING, s.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, s.state.space)
        assertEquals(listOf(RoomEffect.Close), s.actions())
        assertEquals(listOf("room_stage state=closing attempt=1 reason=user"), s.logged())
        val closed = s.then(RoomInput.Closed)
        assertEquals(RoomPhase.CLOSED, closed.state.phase)
        assertEquals(listOf("room_stage state=closed attempt=1 by=app"), closed.logged())
        // The room's view goes after the close finishes; that changes nothing.
        val gone = closed.then(RoomInput.Gone(recreating = false))
        assertEquals(RoomPhase.CLOSED, gone.state.phase)
        assertTrue(gone.effects.isEmpty())
    }

    @Test
    fun leavingWhileItOpens_closesIt() {
        val s = opening().then(RoomInput.Want(false, "user"))
        assertEquals(RoomPhase.CLOSING, s.state.phase)
        assertEquals(listOf(RoomEffect.Close), s.actions())
        // Its late view isn't wanted, but the close is under way.
        val ready = s.then(RoomInput.Ready)
        assertEquals(RoomPhase.CLOSING, ready.state.phase)
        assertTrue(ready.effects.isEmpty())
    }

    @Test
    fun aStoryBegunWhileTheRoomCloses_reopensItOnceClosed() {
        val queued = closing().then(RoomInput.Want(true, "begin"))
        assertEquals(RoomPhase.CLOSING, queued.state.phase)
        assertEquals(2, queued.state.attempt)
        assertEquals(StoryPropsSpace.HOLD, queued.state.space)
        assertEquals(listOf(RoomEffect.ExpireHold(2)), queued.actions())
        val reopened = queued.then(RoomInput.Closed)
        assertEquals(RoomPhase.OPENING, reopened.state.phase)
        assertEquals(listOf(RoomEffect.Open(2)), reopened.actions())
        assertEquals(listOf("room_stage state=closed attempt=2 by=app", "room_stage state=opening attempt=2 reason=reopen"), reopened.logged())
    }

    @Test
    fun leavingAgainBeforeTheCloseFinishes_cancelsTheReopen() {
        val s = closing().then(RoomInput.Want(true, "begin")).then(RoomInput.Want(false, "user")).then(RoomInput.Closed)
        assertEquals(RoomPhase.CLOSED, s.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, s.state.space)
        assertTrue(s.actions().isEmpty())
    }

    @Test
    fun theSystemClosingTheRoom_bringsThePropsBackToTheWindow() {
        val s = open().then(RoomInput.Gone(recreating = false))
        assertEquals(RoomPhase.CLOSED, s.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, s.state.space)
        assertEquals(listOf("room_stage state=closed attempt=1 by=system"), s.logged())
        val whileOpening = opening().then(RoomInput.Gone(recreating = false))
        assertEquals(RoomPhase.CLOSED, whileOpening.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, whileOpening.state.space)
    }

    @Test
    fun aRecreatedRoom_holdsThePropsUntilItsViewIsBack() {
        val gone = open().then(RoomInput.Gone(recreating = true))
        assertEquals(RoomPhase.OPEN, gone.state.phase)
        assertEquals(StoryPropsSpace.HOLD, gone.state.space)
        assertEquals(listOf(RoomEffect.ExpireHold(1)), gone.actions())
        val back = gone.then(RoomInput.Ready)
        assertEquals(StoryPropsSpace.ROOM, back.state.space)
        assertTrue(back.effects.isEmpty())
    }

    @Test
    fun aRoomNoStoryWants_isClosed() {
        val s = step(off, RoomInput.Ready)
        assertEquals(RoomPhase.CLOSING, s.state.phase)
        assertEquals(listOf(RoomEffect.Close), s.actions())
        assertEquals(listOf("room_stage state=stray attempt=0"), s.logged())
        assertEquals(RoomPhase.CLOSED, s.then(RoomInput.Closed).state.phase)
    }

    @Test
    fun theHold_runsOutForItsOwnAttemptOnly() {
        val stale = opening().then(RoomInput.HoldExpired(0))
        assertEquals(StoryPropsSpace.HOLD, stale.state.space)
        val expired = opening().then(RoomInput.HoldExpired(1))
        assertFalse(expired.state.held)
        assertEquals(RoomPhase.OPENING, expired.state.phase)
        assertEquals(StoryPropsSpace.WINDOW, expired.state.space)
        assertEquals(listOf("room_hold state=expired attempt=1"), expired.logged())
        // The room still opens after a slow start, and the props move in then.
        assertEquals(StoryPropsSpace.ROOM, expired.then(RoomInput.Ready).state.space)
    }

    @Test
    fun afterARefusal_theNextStoryTriesAgain_andLeavingResets() {
        val refused = opening().then(RoomInput.Opened(1, RoomOpenResult.NotAllowed))
        val again = refused.then(RoomInput.Want(true, "begin"))
        assertEquals(RoomPhase.OPENING, again.state.phase)
        assertEquals(2, again.state.attempt)
        assertEquals(listOf(RoomEffect.Open(2), RoomEffect.ExpireHold(2)), again.actions())
        val left = refused.then(RoomInput.Want(false, "user"))
        assertEquals(RoomPhase.OFF, left.state.phase)
        assertTrue(left.effects.isEmpty())
    }
}
