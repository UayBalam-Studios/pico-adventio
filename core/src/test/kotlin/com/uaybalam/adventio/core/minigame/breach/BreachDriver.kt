package com.uaybalam.adventio.core.minigame.breach

/** Plays a Hold the Gate round frame by frame in tests, keeping every event. */
class BreachDriver(
    seed: Long = 7L,
    rules: BreachRules = BreachRules.DEFAULT,
    neighbours: Map<BreachTarget, List<BreachTarget>> = emptyMap(),
    private val frameS: Float = FRAME_S,
) {
    var state: BreachState = BreachGame.start(seed, rules, neighbours)
        private set
    val events = mutableListOf<BreachEvent>()

    /** Applies [inputs] in one frame of no time. */
    fun input(vararg inputs: BreachInput): BreachDriver = apply { frame(inputs.toList(), 0f) }

    /** Runs [seconds] in frames of [frameS], with no inputs. */
    fun run(seconds: Float): BreachDriver =
        apply {
            var left = seconds
            while (left > 1e-6f) {
                val h = minOf(frameS, left)
                frame(emptyList(), h)
                left -= h
            }
        }

    /** Runs until [done] or [maxS] more seconds pass. */
    fun runUntil(
        maxS: Float = 120f,
        done: (BreachState) -> Boolean,
    ): BreachDriver =
        apply {
            var left = maxS
            while (left > 0f && !done(state)) {
                frame(emptyList(), frameS)
                left -= frameS
            }
        }

    fun frame(
        inputs: List<BreachInput>,
        dtS: Float,
    ) {
        val next = BreachGame.step(state, inputs, dtS)
        state = next.state
        events += next.events
    }

    inline fun <reified T : BreachEvent> named(): List<T> = events.filterIsInstance<T>()

    companion object {
        const val FRAME_S = 1f / 60f
    }
}
