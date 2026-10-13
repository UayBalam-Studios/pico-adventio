package com.uaybalam.adventio.core.video

/** Commands for the video backend. */
sealed interface VideoCommand {
    data class Load(val videoPath: String, val loadId: Int) : VideoCommand

    data object Play : VideoCommand

    data object Pause : VideoCommand

    data object Resume : VideoCommand

    data class SeekTo(val positionMs: Long) : VideoCommand

    data object Release : VideoCommand
}
