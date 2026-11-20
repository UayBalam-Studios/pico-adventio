package com.uaybalam.adventio.core.audio

import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.SwingState

/** The sounds a placed prop makes (2026-11-18), from what already moves on it; null where it has none. */
data class PropSounds(val swing: String?, val effect: String?, val display: String?, val displayOff: String?) {
    val any: Boolean get() = swing != null || effect != null || display != null || displayOff != null
}

/**
 * When the room's sounds play (2026-11-18). A loop plays while what makes it moves, and holds (paused, not stopped)
 * while the run is paused; the Sound effects setting and the narration's duck apply on top (ObjectSounds).
 */
object ObjectSoundPlan {
    fun of(asset: PropAsset): PropSounds =
        PropSounds(
            swing = asset.swing?.let { SoundConfigCore.SWING_BELL },
            effect = asset.effect?.let { SoundConfigCore.EFFECT_SOUNDS[it] },
            display = asset.display?.let { SoundConfigCore.DISPLAY_SOUNDS[it] },
            displayOff = asset.display?.let { SoundConfigCore.DISPLAY_OFF_SOUNDS[it] },
        )

    /** The bell rings while its swing moves (the story's moment, not under Reduce Motion). */
    fun bell(state: SwingState): Boolean = state.moving

    /** An effect sounds while its particles emit: unless the run is paused or Reduce Motion is on (PropRenderer.effectsOn). */
    fun effect(state: SwingState): Boolean = !state.paused && !state.reduceMotion

    /** A display hums while it's on. */
    fun hum(state: DisplayState): Boolean = state.on

    /** A display sounds its shutdown when it goes from on to off. */
    fun shutdown(
        from: DisplayState,
        to: DisplayState,
    ): Boolean = from.on && !to.on

    /** A creature's wings sound while it plays one of its flying clips. */
    fun wings(clip: String?): Boolean = clip in SoundConfigCore.FLYING_CLIPS
}
