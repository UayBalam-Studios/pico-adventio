package com.uaybalam.adventio.core.director

/** What the screen should play for a beat (FR-15). */
data class ClipCue(val clipId: String, val loop: Boolean, val fadeToBlackMs: Long = 0L)
