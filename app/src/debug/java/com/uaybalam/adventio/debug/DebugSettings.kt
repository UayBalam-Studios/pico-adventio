package com.uaybalam.adventio.debug

import android.content.Context
import android.content.SharedPreferences
import android.os.StrictMode

/** Debug-only preferences (`adventio_debug`): DBG overrides that survive a relaunch. */
internal object DebugSettings {
    private const val PREFS = "adventio_debug"
    const val KEY_VIDEO_BACKEND = "video_backend"
    const val KEY_PROBE_RESULT = "probe_result"
    const val KEY_HIDDEN_CLIP = "hidden_clip"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The overrides are read on Main once per window; StrictMode would flag that small read. */
    inline fun <T> permitDiskReads(block: () -> T): T {
        val previous = StrictMode.allowThreadDiskReads()
        try {
            return block()
        } finally {
            StrictMode.setThreadPolicy(previous)
        }
    }
}
