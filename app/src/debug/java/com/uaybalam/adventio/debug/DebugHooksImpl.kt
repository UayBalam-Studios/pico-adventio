package com.uaybalam.adventio.debug

import android.app.Application
import android.content.Context
import android.os.StrictMode
import androidx.core.content.edit
import com.uaybalam.adventio.platform.DebugHooks

/** Debug builds: StrictMode (TECH-10) and the persisted DBG overrides (TECH-03). */
class DebugHooksImpl : DebugHooks {
    override val enabled: Boolean = true

    override fun install(app: Application) {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build(),
        )
    }

    override fun videoBackend(context: Context): String? =
        DebugSettings.permitDiskReads { DebugSettings.prefs(context).getString(DebugSettings.KEY_VIDEO_BACKEND, null) }

    override fun setVideoBackend(context: Context, value: String) {
        DebugSettings.permitDiskReads { DebugSettings.prefs(context) }.edit { putString(DebugSettings.KEY_VIDEO_BACKEND, value) }
    }

    override fun recordProbeResult(context: Context, answers: String) {
        DebugSettings.permitDiskReads { DebugSettings.prefs(context) }.edit { putString(DebugSettings.KEY_PROBE_RESULT, answers) }
    }

    override fun hiddenClip(context: Context): String? =
        DebugSettings.permitDiskReads { DebugSettings.prefs(context).getString(DebugSettings.KEY_HIDDEN_CLIP, null) }

    override fun setHiddenClip(context: Context, clipId: String?) {
        DebugSettings.permitDiskReads { DebugSettings.prefs(context) }.edit {
            if (clipId == null) remove(DebugSettings.KEY_HIDDEN_CLIP) else putString(DebugSettings.KEY_HIDDEN_CLIP, clipId)
        }
    }
}
