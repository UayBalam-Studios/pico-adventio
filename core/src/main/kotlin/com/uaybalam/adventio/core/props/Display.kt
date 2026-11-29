package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.DisplayConfigCore
import com.uaybalam.adventio.core.run.RunPhase

/**
 * When a prop's display is on (2026-11-09: Arcology Nine's tower shows Nine's eye): always, except from a won run's
 * epilogue through its results, when Nine has been shut down, or from its console game's win (2026-11-29; the lever's slam
 * itself turns it off a moment sooner, StoryDirector.darken). A loss never reaches the epilogue, so it leaves the
 * display on, and a new run (Restart, Play again, Try again) turns it back on.
 */
object DisplayMoments {
    fun on(phase: RunPhase): Boolean = phase != RunPhase.Epilogue && phase != RunPhase.Won && phase !is RunPhase.ConsoleWon
}

/** A display: [on] by the run's moment; its zoom frozen by the run's pause and held still by Reduce Motion (D-23). */
data class DisplayState(val on: Boolean = true, val paused: Boolean = false, val reduceMotion: Boolean = false) {
    val zooming: Boolean get() = on && !paused && !reduceMotion
}

/** How a display's power changes: a fade up, the flicker that shuts it down, or (Reduce Motion) a plain fade down. */
enum class PowerCurve(val target: Float) { FADE_IN(1f), FLICKER_OFF(0f), FADE_OFF(0f) }

sealed interface DisplayCommand {
    /** Change the power along [curve], from wherever it is now. */
    data class Power(val curve: PowerCurve) : DisplayCommand

    data object ZoomPause : DisplayCommand

    data object ZoomResume : DisplayCommand
}

object DisplayControl {
    /**
     * What a display does when its state goes from [from] to [to]. A shutdown freezes the picture, then dims it; a
     * power-on brings it up, then lets it zoom again. Reduce Motion switched on while it's off (perhaps mid-flicker)
     * turns the rest into a plain fade. A pause freezes only the zoom: a power change, about a second, runs to its end.
     */
    fun commands(from: DisplayState, to: DisplayState): List<DisplayCommand> =
        buildList {
            if (from.zooming && !to.zooming) add(DisplayCommand.ZoomPause)
            when {
                from.on != to.on -> add(DisplayCommand.Power(curve(to)))
                !to.on && to.reduceMotion && !from.reduceMotion -> add(DisplayCommand.Power(PowerCurve.FADE_OFF))
            }
            if (!from.zooming && to.zooming) add(DisplayCommand.ZoomResume)
        }

    /** The curve that brings a display to [to]'s power: no flicker under Reduce Motion. */
    fun curve(to: DisplayState): PowerCurve =
        when {
            to.on -> PowerCurve.FADE_IN
            to.reduceMotion -> PowerCurve.FADE_OFF
            else -> PowerCurve.FLICKER_OFF
        }

    fun durationMs(curve: PowerCurve): Long =
        when (curve) {
            PowerCurve.FADE_IN -> DisplayConfigCore.POWER_ON_MS
            PowerCurve.FADE_OFF -> DisplayConfigCore.FADE_OFF_MS
            PowerCurve.FLICKER_OFF -> DisplayConfigCore.FLICKER_OFF.last().first
        }

    /**
     * The power [elapsedMs] into [curve], begun at power [from]: the curve's shape runs from 1 (where it began) to 0
     * (its target), so a change begun half-way through another, or at its own target, never jumps.
     */
    fun power(curve: PowerCurve, from: Float, elapsedMs: Long): Float = curve.target + (from - curve.target) * shape(curve, elapsedMs)

    /**
     * The zoom [elapsedS] into the zoom's loop, when the app drives it itself (DisplayConfig.ZOOM_TWEEN off): eased
     * from ZOOM_MIN to ZOOM_MAX over a sweep and back over the next.
     */
    fun zoom(elapsedS: Float): Float {
        val sweeps = (elapsedS / DisplayConfigCore.ZOOM_SWEEP_S) % 2f
        val t = if (sweeps <= 1f) sweeps else 2f - sweeps
        return DisplayConfigCore.ZOOM_MIN + (DisplayConfigCore.ZOOM_MAX - DisplayConfigCore.ZOOM_MIN) * eased(t)
    }

    /** The shader graph's UV scale for a zoom: the screen's crop shrinks about its middle as the picture grows. */
    fun uvScale(zoom: Float): Float = 1f / zoom

    /** 1 where the curve begins, 0 where it ends. */
    private fun shape(curve: PowerCurve, elapsedMs: Long): Float {
        val duration = durationMs(curve)
        return when {
            elapsedMs <= 0L -> 1f
            elapsedMs >= duration -> 0f
            curve == PowerCurve.FLICKER_OFF -> keyframes(DisplayConfigCore.FLICKER_OFF, elapsedMs)
            else -> 1f - eased(elapsedMs.toFloat() / duration)
        }
    }

    /** Straight lines between ([ms], level) keys. */
    private fun keyframes(keys: List<Pair<Long, Float>>, ms: Long): Float {
        val next = keys.indexOfFirst { it.first >= ms }
        if (next <= 0) return if (next == 0) keys[0].second else keys.last().second
        val (t0, l0) = keys[next - 1]
        val (t1, l1) = keys[next]
        return l0 + (l1 - l0) * (ms - t0).toFloat() / (t1 - t0)
    }

    /** Smoothstep: slow at both ends. */
    private fun eased(t: Float): Float = t * t * (3f - 2f * t)
}
