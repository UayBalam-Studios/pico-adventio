package com.uaybalam.adventio.core.room

import com.uaybalam.adventio.core.log.Evt

/** The room Stage's state (branch room-stage-props, 2026-10-26). */
enum class RoomPhase { OFF, OPENING, OPEN, REFUSED, ERROR, CLOSING, CLOSED }

/**
 * Where the running story's props stand: around the window (as before the room), held out of sight while the room
 * opens (so they appear once instead of jumping), or in the room.
 */
enum class StoryPropsSpace { WINDOW, HOLD, ROOM }

/** What PICO answered when the room was asked to open. */
sealed interface RoomOpenResult {
    data object Allowed : RoomOpenResult

    data object NotAllowed : RoomOpenResult

    data class Error(val code: Int, val reason: String) : RoomOpenResult
}

sealed interface RoomInput {
    /** A story wants the room (Begin story, Resume) or is done with it (it left). */
    data class Want(val on: Boolean, val reason: String) : RoomInput

    /** PICO's answer to open attempt [attempt]. */
    data class Opened(val attempt: Int, val result: RoomOpenResult) : RoomInput

    /** The room's view is ready to take props. */
    data object Ready : RoomInput

    /** The room's composition went away: the Stage closed, or (when [recreating]) its Activity is being recreated. */
    data class Gone(val recreating: Boolean) : RoomInput

    /** A close the app asked for has finished. */
    data object Closed : RoomInput

    /** The hold of open attempt [attempt] ran out. */
    data class HoldExpired(val attempt: Int) : RoomInput
}

sealed interface RoomEffect {
    data class Open(val attempt: Int) : RoomEffect

    data object Close : RoomEffect

    /** Start the hold timer of [attempt]: when it runs out, [RoomInput.HoldExpired] comes back. */
    data class ExpireHold(val attempt: Int) : RoomEffect

    data class Log(val evt: Evt) : RoomEffect
}

/**
 * [wanted]: a story wants the room. [ready]: the room's view is there. [held]: the story's props wait out of sight.
 * [reopen]: a story wanted the room again while it was closing. [attempt] numbers the open attempts, so a late answer
 * to an old one is ignored. [requestedAtMs]: when the current attempt was asked for.
 */
data class RoomStage(
    val phase: RoomPhase = RoomPhase.OFF,
    val wanted: Boolean = false,
    val ready: Boolean = false,
    val held: Boolean = false,
    val reopen: Boolean = false,
    val attempt: Int = 0,
    val requestedAtMs: Long = 0L,
) {
    val space: StoryPropsSpace
        get() =
            when {
                phase == RoomPhase.OPEN && ready -> StoryPropsSpace.ROOM
                held -> StoryPropsSpace.HOLD
                else -> StoryPropsSpace.WINDOW
            }
}

data class RoomStep(val state: RoomStage, val effects: List<RoomEffect>)

/**
 * The room Stage's lifecycle, a pure reducer like the run engine: `reduce(state, input, nowMs) -> (state, effects)`.
 * A story opens the room and leaving it closes the room; PICO's answers, the room's view coming and going, and the
 * close finishing move it on. A refusal, an error or the system closing the room leave the story's props around the
 * window. A room that appears while no story wants it (after process recreation) is closed.
 */
object RoomStageMachine {
    fun reduce(
        state: RoomStage,
        input: RoomInput,
        nowMs: Long,
    ): RoomStep =
        when (input) {
            is RoomInput.Want -> if (input.on) want(state, input.reason, nowMs) else release(state, input.reason)
            is RoomInput.Opened -> opened(state, input)
            RoomInput.Ready -> ready(state, nowMs)
            is RoomInput.Gone -> gone(state, input.recreating)
            RoomInput.Closed -> closed(state, nowMs)
            is RoomInput.HoldExpired ->
                if (input.attempt == state.attempt && state.held) {
                    RoomStep(state.copy(held = false), listOf(log("room_hold", "state" to "expired", "attempt" to state.attempt)))
                } else {
                    RoomStep(state, emptyList())
                }
        }

    private fun want(
        state: RoomStage,
        reason: String,
        nowMs: Long,
    ): RoomStep =
        when (state.phase) {
            RoomPhase.OFF, RoomPhase.CLOSED, RoomPhase.REFUSED, RoomPhase.ERROR -> {
                val attempt = state.attempt + 1
                RoomStep(
                    RoomStage(phase = RoomPhase.OPENING, wanted = true, held = true, attempt = attempt, requestedAtMs = nowMs),
                    listOf(RoomEffect.Open(attempt), RoomEffect.ExpireHold(attempt), stage("opening", attempt, "reason" to reason)),
                )
            }
            RoomPhase.CLOSING -> {
                val attempt = state.attempt + 1
                RoomStep(
                    state.copy(wanted = true, held = true, reopen = true, attempt = attempt, requestedAtMs = nowMs),
                    listOf(RoomEffect.ExpireHold(attempt), stage("reopen_queued", attempt, "reason" to reason)),
                )
            }
            // A Restart, Play again or Try again: the room stays.
            RoomPhase.OPENING, RoomPhase.OPEN -> RoomStep(state.copy(wanted = true), emptyList())
        }

    private fun release(
        state: RoomStage,
        reason: String,
    ): RoomStep =
        when (state.phase) {
            RoomPhase.OPENING, RoomPhase.OPEN ->
                RoomStep(state.copy(phase = RoomPhase.CLOSING, wanted = false, held = false, reopen = false), listOf(RoomEffect.Close, stage("closing", state.attempt, "reason" to reason)))
            RoomPhase.CLOSING -> RoomStep(state.copy(wanted = false, held = false, reopen = false), emptyList())
            RoomPhase.REFUSED, RoomPhase.ERROR, RoomPhase.CLOSED -> RoomStep(state.copy(phase = RoomPhase.OFF, wanted = false, held = false), emptyList())
            RoomPhase.OFF -> RoomStep(state.copy(wanted = false, held = false), emptyList())
        }

    private fun opened(
        state: RoomStage,
        input: RoomInput.Opened,
    ): RoomStep {
        if (input.attempt != state.attempt || state.phase != RoomPhase.OPENING) return RoomStep(state, emptyList())
        return when (val result = input.result) {
            RoomOpenResult.Allowed -> RoomStep(state, emptyList())
            RoomOpenResult.NotAllowed -> RoomStep(state.copy(phase = RoomPhase.REFUSED, held = false), listOf(stage("refused", state.attempt)))
            is RoomOpenResult.Error ->
                RoomStep(state.copy(phase = RoomPhase.ERROR, held = false), listOf(stage("error", state.attempt, "code" to result.code, "reason" to result.reason)))
        }
    }

    private fun ready(
        state: RoomStage,
        nowMs: Long,
    ): RoomStep =
        when {
            state.phase == RoomPhase.OPENING && state.wanted ->
                RoomStep(state.copy(phase = RoomPhase.OPEN, ready = true, held = false), listOf(stage("open", state.attempt, "ms" to nowMs - state.requestedAtMs)))
            // The room's view came back (its Activity was recreated).
            state.phase == RoomPhase.OPEN -> RoomStep(state.copy(ready = true, held = false), emptyList())
            state.phase == RoomPhase.CLOSING -> RoomStep(state, emptyList())
            else -> RoomStep(state.copy(phase = RoomPhase.CLOSING, ready = false, held = false, reopen = false), listOf(RoomEffect.Close, stage("stray", state.attempt)))
        }

    private fun gone(
        state: RoomStage,
        recreating: Boolean,
    ): RoomStep =
        when (state.phase) {
            RoomPhase.OPEN ->
                if (recreating) {
                    RoomStep(state.copy(ready = false, held = state.wanted), if (state.wanted) listOf(RoomEffect.ExpireHold(state.attempt)) else emptyList())
                } else {
                    RoomStep(state.copy(phase = RoomPhase.CLOSED, ready = false, held = false), listOf(stage("closed", state.attempt, "by" to "system")))
                }
            RoomPhase.OPENING ->
                RoomStep(state.copy(phase = RoomPhase.CLOSED, ready = false, held = false), listOf(stage("closed", state.attempt, "by" to "system")))
            else -> RoomStep(state.copy(ready = false), emptyList())
        }

    private fun closed(
        state: RoomStage,
        nowMs: Long,
    ): RoomStep {
        if (state.phase != RoomPhase.CLOSING) return RoomStep(state, emptyList())
        val closed = stage("closed", state.attempt, "by" to "app")
        if (!state.reopen) return RoomStep(state.copy(phase = RoomPhase.CLOSED, ready = false), listOf(closed))
        return RoomStep(
            state.copy(phase = RoomPhase.OPENING, ready = false, reopen = false, requestedAtMs = nowMs),
            listOf(closed, RoomEffect.Open(state.attempt), stage("opening", state.attempt, "reason" to "reopen")),
        )
    }

    private fun stage(
        state: String,
        attempt: Int,
        vararg fields: Pair<String, Any?>,
    ): RoomEffect = log("room_stage", "state" to state, "attempt" to attempt, *fields)

    private fun log(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): RoomEffect = RoomEffect.Log(Evt(name, *fields))
}
