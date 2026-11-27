package com.uaybalam.adventio.platform

import android.app.Application
import android.os.SystemClock
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.data.art.ArtSource
import com.uaybalam.adventio.data.audio.MediaPlayerMusicPlayer
import com.uaybalam.adventio.data.audio.MediaPlayerNarrationPlayer
import com.uaybalam.adventio.data.audio.MusicLibrary
import com.uaybalam.adventio.data.audio.MusicPlayer
import com.uaybalam.adventio.data.audio.NarrationPlayer
import com.uaybalam.adventio.data.audio.VoiceLibrary
import com.uaybalam.adventio.data.art.BitmapCache
import com.uaybalam.adventio.data.art.BundledArtSource
import com.uaybalam.adventio.data.content.AssetContentRepository
import com.uaybalam.adventio.data.content.ContentRepository
import com.uaybalam.adventio.data.progress.FileProgressStore
import com.uaybalam.adventio.data.progress.FileSnapshotStore
import com.uaybalam.adventio.data.settings.PrefsSettingsStore
import com.uaybalam.adventio.data.video.ClipLibrary
import com.uaybalam.adventio.data.video.CypressVideoBackend
import com.uaybalam.adventio.data.video.LastFrames
import com.uaybalam.adventio.data.video.PosterVideoBackend
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.debug.DebugHooksImpl
import com.uaybalam.adventio.domain.ProgressRepository
import com.uaybalam.adventio.domain.SettingsRepository
import com.uaybalam.adventio.domain.SnapshotRepository
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ui.windows.theater.TheaterViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

/** App-wide dependencies, created in [AdventioApp.onCreate] (§5.3). */
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val clock: () -> Long = SystemClock::elapsedRealtime
    val epochClock: () -> Long = System::currentTimeMillis
    val debugHooks: DebugHooks = DebugHooksImpl()
    val debugCommands = MutableSharedFlow<DebugCommand>(extraBufferCapacity = 16)

    /**
     * Progress, the run saved for Resume and the settings load on IO as soon as the app starts (DATA-03–DATA-06);
     * the stores look up `filesDir` and the prefs on IO too. They start first: the perf gate wants
     * `progress_loaded` within 100 ms of `app_started`.
     */
    val progressRepository = ProgressRepository(FileProgressStore({ app.filesDir }, epochClock), appScope, clock, epochClock)
    val snapshotRepository = SnapshotRepository(FileSnapshotStore { app.filesDir }, appScope, clock)
    val settingsRepository = SettingsRepository(PrefsSettingsStore(app), appScope)

    /** Content and clips load on IO as soon as the app starts (FR-16, FR-20). */
    val contentRepository: ContentRepository = AssetContentRepository(app.assets, appScope, clock)
    val clipLibrary = ClipLibrary(app.assets, appScope, clock).apply { hiddenClip = debugHooks.hiddenClip(app) }

    /** The clips' last frames (2026-11-27), decoded on IO for the gray a held clip fades to. */
    val lastFrames = LastFrames(app.assets, clock)

    /** The stories' voice tracks (2026-10-27), indexed on IO at start, and the one player that narrates them. */
    val voiceLibrary = VoiceLibrary(app.assets, appScope)
    val narrationPlayer: NarrationPlayer = MediaPlayerNarrationPlayer(app.assets, voiceLibrary, clock)

    /** The stories' scores (2026-10-28), indexed on IO at start, and the one player that loops them under the voice. */
    val musicLibrary = MusicLibrary(app.assets, appScope)
    val musicPlayer: MusicPlayer = MediaPlayerMusicPlayer(app.assets, musicLibrary, appScope, narrationPlayer.speaking, clock)

    /**
     * The creature's and the props' positional sounds (2026-11-18): one bank of PICO object audio, switched by the Sound
     * effects setting and dipped while the narration speaks.
     */
    val objectSounds = ObjectSounds(app.assets, appScope, clock, narrationPlayer.speaking, settingsRepository.settings.map { it.soundEffects })

    /** Optional bundled art (§6.10), indexed on IO at start, and the decoded images the screens share. */
    val artSource: ArtSource = BundledArtSource(app.assets, appScope, logMissing = debugHooks.enabled)
    val bitmapCache = BitmapCache(app.assets)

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
