package com.uaybalam.adventio.platform

import android.app.Application
import android.content.Context

/** A debug command from `am broadcast … --es cmd <cmd> --es arg <arg>` (§5.7, "DBG <cmd> [arg]"). */
data class DebugCommand(val cmd: String, val arg: String?)

/**
 * Debug-only behavior (TECH-03). `app/src/debug` implements it as `debug.DebugHooksImpl`;
 * `app/src/release` provides a no-op with the same name.
 */
interface DebugHooks {
    val enabled: Boolean

    /** StrictMode and other debug setup (TECH-10). */
    fun install(app: Application)

    /** The persisted DBG `video_backend` override, or null. */
    fun videoBackend(context: Context): String?

    fun setVideoBackend(context: Context, value: String)

    /** Stores the human's probe answers ("front=1,behind=1,lit=1,hold=1"). */
    fun recordProbeResult(context: Context, answers: String)

    /** The clip DBG `hide_clip` hides from the ClipLibrary (persisted), or null. */
    fun hiddenClip(context: Context): String?

    fun setHiddenClip(context: Context, clipId: String?)
}
