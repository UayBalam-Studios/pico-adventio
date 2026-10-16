package com.uaybalam.adventio.config

/** Optional bundled art (§6.10, D-21): its folders under `assets/`, and how many decoded images stay in memory. */
object ArtConfig {
    const val ROOT = "art"
    const val COMPANIONS = "companions"
    const val GENRES = "genres"
    const val EXTENSION = ".png"

    /** Decoded bitmaps (art and clip thumbnails) kept in memory (PRD Phase 4 task 3). */
    const val CACHE_ENTRIES = 24
}
