package com.uaybalam.adventio.platform

import android.app.Application
import android.os.SystemClock
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.data.content.AssetContentRepository
import com.uaybalam.adventio.data.content.ContentRepository
import com.uaybalam.adventio.data.progress.InMemoryProgressStore
import com.uaybalam.adventio.data.video.ClipLibrary
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.data.video.PosterVideoBackend
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.debug.DebugHooksImpl
import com.uaybalam.adventio.domain.ProgressRepository
import com.uaybalam.adventio.ui.windows.theater.TheaterViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import java.security.SecureRandom

/** App-wide dependencies, created in [AdventioApp.onCreate] (§5.3). */
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val clock: () -> Long = SystemClock::elapsedRealtime
    val epochClock: () -> Long = System::currentTimeMillis
    val debugHooks: DebugHooks = DebugHooksImpl()
    val debugCommands = MutableSharedFlow<DebugCommand>(extraBufferCapacity = 16)

    /** Content and clips load on IO as soon as the app starts (FR-16, FR-20). */
    val contentRepository: ContentRepository = AssetContentRepository(app.assets, appScope, clock)
    val clipLibrary = ClipLibrary(app.assets, appScope, clock).apply { hiddenClip = debugHooks.hiddenClip(app) }

    /** Phase 2 keeps progress in memory; Phase 3 swaps in the file store (DATA-03). */
    val progressRepository = ProgressRepository(InMemoryProgressStore(), epochClock)

    private val seeds = SecureRandom()

    /** The theater window's state holder; it lives as long as the process. */
    val theaterViewModel: TheaterViewModel by lazy { TheaterViewModel(this) }

    /** FR-04: `SecureRandom().nextInt() and 0x7fffffff`. */
    fun newSeed(): Long = (seeds.nextInt() and 0x7fffffff).toLong()

    fun createVideoBackend(scope: CoroutineScope): VideoBackend =
        if (debugHooks.videoBackend(app) == VideoConfig.BACKEND_POSTER) {
            PosterVideoBackend(scope)
        } else {
            CypressVideoBackend(app, scope, clock)
        }
}
