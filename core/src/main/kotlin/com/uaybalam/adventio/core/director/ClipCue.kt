package com.uaybalam.adventio.core.director

/**
 * What the screen should play for a beat (FR-15). Since 2026-11-27 no beat loops: a clip plays once and stops on its last
 * frame, which turns slowly gray when [grayAtEnd] (ClipPlayback); the win's epilogue holds in colour.
 */
data class ClipCue(val clipId: String, val loop: Boolean, val fadeToBlackMs: Long = 0L, val grayAtEnd: Boolean = true)
