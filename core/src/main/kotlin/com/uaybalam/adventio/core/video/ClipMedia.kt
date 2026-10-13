package com.uaybalam.adventio.core.video

/** The resolved files for a cue: asset paths, null when missing (FR-16). */
data class ClipMedia(val videoPath: String?, val thumbnailPath: String?)
