package com.uaybalam.adventio.core.video

/** Commands for the 2D overlays over the video panel (UI-08). */
sealed interface OverlayCommand {
    data class Thumb(val thumbnailPath: String?, val visible: Boolean, val fadeMs: Long) : OverlayCommand

    data class Black(val alpha: Float, val fadeMs: Long) : OverlayCommand
}
