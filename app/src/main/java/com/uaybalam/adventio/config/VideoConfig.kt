package com.uaybalam.adventio.config

/** How the player opens a packaged clip (D-05, FR-28). */
enum class SourceMode { ASSET_URI, ASSET_FD, FILE_COPY }

/** How a once clip keeps its last frame (D-06, R-03). */
enum class HoldMode { LAST_FRAME, PAUSE_BEFORE_END }

object VideoConfig {
    /** Recorded by the Phase 1 probe; ASSET_URI isn't documented for CypressMediaPlayer. */
    val SOURCE_MODE = SourceMode.ASSET_FD
    val HOLD_MODE = HoldMode.LAST_FRAME
    const val POSITION_POLL_MS = 50L
    const val HOLD_GUARD_MS = 100L

    /** A position within END_EPSILON_MS of the duration that stops moving for END_STALL_MS is the clip's end. */
    const val END_EPSILON_MS = 150L
    const val END_STALL_MS = 500L

    /**
     * A held clip's gray (2026-11-27): the clips' last frames kept decoded (LastFrames), and how often the fade steps
     * (it counts real time, so a slow frame doesn't stretch it; PlaybackConfig.GRAY_FADE_MS is its length).
     */
    const val LAST_FRAMES_KEPT = 2
    const val GRAY_STEP_MS = 16L

    /** Decoding a last frame gives up after this long; each wait on the decoder lasts at most LAST_FRAME_DEQUEUE_US. */
    const val LAST_FRAME_TIMEOUT_MS = 10_000L
    const val LAST_FRAME_DEQUEUE_US = 10_000L

    /** Clip audio is never played (the human's decision, 2026-10-13; AUD-01 needs a PRD revision). */
    const val CLIP_AUDIO = false
    const val CLIP_VOLUME = 0f

    const val BACKEND_CYPRESS = "cypress"
    const val BACKEND_POSTER = "poster"

    // Probe (FR-28): the supplied Sunlit Grove clips stand in for PH_probe_loop / PH_probe_once.
    const val PROBE_LOOP_CLIP = "video/fantasy-sunlit-grove/s1-c.mp4"
    const val PROBE_ONCE_CLIP = "video/fantasy-sunlit-grove/s1-b.mp4"
    val PROBE_FORMAT_CLIPS =
        listOf(
            "video/fantasy-sunlit-grove/intro.mp4",
            "video/fantasy-sunlit-grove/s1.mp4",
            "video/fantasy-sunlit-grove/s1-a.mov",
        )
    const val PROBE_STEP_TIMEOUT_MS = 6_000L

    /** The probe seeks close to the end so completion arrives without playing the whole clip. */
    const val PROBE_SEEK_BEFORE_END_MS = 1_500L
    const val PROBE_HOLD_CHECK_MS = 600L
}
