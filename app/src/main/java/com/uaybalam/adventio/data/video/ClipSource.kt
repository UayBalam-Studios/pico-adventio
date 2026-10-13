package com.uaybalam.adventio.data.video

import java.io.File

/** Where the player reads a clip from (FR-18); chosen by VideoConfig.SOURCE_MODE. */
sealed interface ClipSource {
    /** Not documented for CypressMediaPlayer in SDK 6.1.9; kept so the probe can log it as skipped. */
    data class AssetUri(val uri: String) : ClipSource

    data class AssetFd(val assetPath: String) : ClipSource

    data class CachedFile(val file: File) : ClipSource
}
