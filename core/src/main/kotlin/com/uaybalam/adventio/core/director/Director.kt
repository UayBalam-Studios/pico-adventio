package com.uaybalam.adventio.core.director

import com.uaybalam.adventio.core.config.PlaybackConfig
import com.uaybalam.adventio.core.content.ClipIds

/**
 * The story beats that cue a clip (FR-06, FR-15). GUARD's catch (RESCUE, 2026-11-28) cues none: it comes at the
 * flip, before any danger, so the scene's clip keeps holding. There's no companion entrance beat any more (2026-10-20). PRELUDE is a
 * story's prelude, between its intro and scene 1 (2026-11-25). GATE is the run waiting at a story's gate: its offer's
 * clip plays like a scene's (2026-11-25); the gate's loss is a DANGER beat with the option id `gate`. BREACH is the run
 * waiting at a story's breach between two scenes (2026-11-27), as at the gate; its loss is a DANGER beat with the option
 * id `breach`.
 */
enum class BeatKind { SETTING, GATE, PRELUDE, SCENARIO, SAFE, DANGER, LOSS, EPILOGUE, BREACH }

/** A beat of the run; [scene] is 0-based, [optionId] is set for SAFE, DANGER and LOSS. */
data class Beat(val kind: BeatKind, val scene: Int? = null, val optionId: String? = null)

/**
 * Turns beats into clip cues (FR-15), pure. LOSS cues the danger clip that's already showing with a fade to
 * black; ClipPlayback doesn't reload a clip that's already playing, so only the fade is applied.
 *
 * No beat loops (the human's request, 2026-11-27): each clip plays once, stops on its last frame and turns slowly gray,
 * the danger clips too. The win's epilogue holds in colour under the results ([ClipCue.grayAtEnd]).
 */
object Director {
    fun cue(beat: Beat, storyId: String): ClipCue =
        when (beat.kind) {
            BeatKind.SETTING -> ClipCue(ClipIds.storyClip(storyId, ClipIds.INTRO), loop = false)
            BeatKind.GATE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.GATE_OFFER), loop = false)
            BeatKind.BREACH -> ClipCue(ClipIds.storyClip(storyId, ClipIds.BREACH_OFFER), loop = false)
            BeatKind.PRELUDE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.PRELUDE), loop = false)
            BeatKind.SCENARIO -> ClipCue(ClipIds.storyClip(storyId, "s${requireNotNull(beat.scene) + 1}"), loop = false)
            BeatKind.SAFE -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false)
            BeatKind.DANGER -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false)
            BeatKind.LOSS -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false, fadeToBlackMs = PlaybackConfig.LOSS_FADE_MS)
            BeatKind.EPILOGUE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.EPILOGUE), loop = false, grayAtEnd = false)
        }
}
