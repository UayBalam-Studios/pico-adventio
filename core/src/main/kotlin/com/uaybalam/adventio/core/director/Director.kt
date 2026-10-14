package com.uaybalam.adventio.core.director

import com.uaybalam.adventio.core.config.PlaybackConfig
import com.uaybalam.adventio.core.content.ClipIds

/** The story beats that cue a clip (FR-06, FR-15). */
enum class BeatKind { SETTING, COMPANION, SCENARIO, SAFE, DANGER, RESCUE, LOSS, EPILOGUE }

/** A beat of the run; [scene] is 0-based, [optionId] is set for SAFE, DANGER and LOSS. */
data class Beat(val kind: BeatKind, val scene: Int? = null, val optionId: String? = null)

/**
 * Turns beats into clip cues (FR-15), pure. LOSS cues the danger clip that's already showing with a fade to
 * black; ClipPlayback doesn't reload a clip that's already playing, so only the fade is applied.
 */
object Director {
    fun cue(beat: Beat, storyId: String, companionId: String): ClipCue =
        when (beat.kind) {
            BeatKind.SETTING -> ClipCue(ClipIds.storyClip(storyId, ClipIds.INTRO), loop = true)
            BeatKind.COMPANION -> ClipCue(ClipIds.companionClip(companionId, ClipIds.PRESENTATION), loop = true)
            BeatKind.SCENARIO -> ClipCue(ClipIds.storyClip(storyId, "s${requireNotNull(beat.scene) + 1}"), loop = true)
            BeatKind.SAFE -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = true)
            BeatKind.DANGER -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false)
            BeatKind.RESCUE -> ClipCue(ClipIds.companionClip(companionId, ClipIds.RESCUE), loop = false)
            BeatKind.LOSS -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false, fadeToBlackMs = PlaybackConfig.LOSS_FADE_MS)
            BeatKind.EPILOGUE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.EPILOGUE), loop = true)
        }
}
