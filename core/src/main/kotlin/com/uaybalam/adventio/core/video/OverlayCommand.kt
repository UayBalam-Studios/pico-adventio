package com.uaybalam.adventio.core.video

/** Commands for the 2D overlays over the video panel (UI-08). */
sealed interface OverlayCommand {
    data class Thumb(val thumbnailPath: String?, val visible: Boolean, val fadeMs: Long) : OverlayCommand

    data class Black(val alpha: Float, val fadeMs: Long) : OverlayCommand

    /**
     * The held clip's gray (2026-11-27): a grayscale copy of the clip's last frame fades in over the held video. Prepare
     * loads that frame (from the first frame on, so it's ready by the end), Fade fades it in over [GrayFade.fadeMs], and
     * Clear takes it away at once.
     */
    data class GrayPrepare(val videoPath: String) : OverlayCommand

    data class GrayFade(val fadeMs: Long) : OverlayCommand

    data object GrayClear : OverlayCommand
}
