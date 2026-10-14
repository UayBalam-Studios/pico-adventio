package com.uaybalam.adventio.debug

import android.app.Application
import android.content.Context
import com.uaybalam.adventio.platform.DebugHooks

/** Release builds: no StrictMode, no DBG overrides, no probe (TECH-03). */
class DebugHooksImpl : DebugHooks {
    override val enabled: Boolean = false

    override fun install(app: Application) = Unit

    override fun videoBackend(context: Context): String? = null

    override fun setVideoBackend(context: Context, value: String) = Unit

    override fun recordProbeResult(context: Context, answers: String) = Unit

    override fun hiddenClip(context: Context): String? = null

    override fun setHiddenClip(context: Context, clipId: String?) = Unit
}
