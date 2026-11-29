package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.run.Difficulty

/** Plays a game of The Last Word frame by frame in tests, keeping every event. */
class StopWordDriver(
    seed: Long = 7L,
    rules: StopWordRules = StopWordRules.of(Difficulty.NORMAL),
    private val frameS: Float = FRAME_S,
) {
    var state: StopWordState = StopWordGame.start(seed, rules)
        private set
    val events = mutableListOf<StopWordEvent>()

    /** The false words that are still open, in the screen's order. */
    val falseWords: List<Int> get() = state.open.filter { it != state.board.stop }

    /** Applies [inputs] in one frame of no time. */
    fun input(vararg inputs: StopWordInput): StopWordDriver = apply { frame(inputs.toList(), 0f) }

    /** Runs [seconds] in frames of [frameS], with no inputs. */
    fun run(seconds: Float): StopWordDriver =
        apply {
            var left = seconds
            while (left > 1e-6f) {
                val h = minOf(frameS, left)
                frame(emptyList(), h)
                left -= h
            }
        }

    /** Chooses [word], waits out the confirming pinch's gap and speaks it. */
    fun speak(word: Int): StopWordDriver =
        input(StopWordInput.Word(word)).run(StopWordConfigCore.CONFIRM_MIN_S + FRAME_S).input(StopWordInput.Word(word))

    /** Speaks [count] wrong words. */
    fun wrong(count: Int): StopWordDriver = apply { repeat(count) { speak(falseWords.first()) } }

    /** Speaks the stop word. */
    fun stop(): StopWordDriver = speak(state.board.stop)

    fun frame(
        inputs: List<StopWordInput>,
        dtS: Float,
    ) {
        val next = StopWordGame.step(state, inputs, dtS)
        state = next.state
        events += next.events
    }

    inline fun <reified T : StopWordEvent> named(): List<T> = events.filterIsInstance<T>()

    /** Why the last input didn't apply. */
    val lastReason: String? get() = named<StopWordEvent.Rejected>().lastOrNull()?.reason

    companion object {
        const val FRAME_S = 1f / 60f
    }
}
