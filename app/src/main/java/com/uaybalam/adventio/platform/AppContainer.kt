package com.uaybalam.adventio.platform

import android.app.Application
import android.os.SystemClock
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.data.content.PreviewContent
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.data.video.PosterVideoBackend
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.debug.DebugHooksImpl
import com.uaybalam.adventio.ui.windows.theater.TheaterViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow

/** App-wide dependencies, created in [AdventioApp.onCreate] (§5.3). */
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val clock: () -> Long = SystemClock::elapsedRealtime
    val debugHooks: DebugHooks = DebugHooksImpl()
    val debugCommands = MutableSharedFlow<DebugCommand>(extraBufferCapacity = 16)
    val previewContent = PreviewContent()

    /** The one theater window's state holder; it lives as long as the process. */
    val theaterViewModel: TheaterViewModel by lazy { TheaterViewModel(this) }

    fun createVideoBackend(scope: CoroutineScope): VideoBackend =
        if (debugHooks.videoBackend(app) == VideoConfig.BACKEND_POSTER) {
            PosterVideoBackend(scope)
        } else {
            CypressVideoBackend(app, scope, clock)
        }
}
