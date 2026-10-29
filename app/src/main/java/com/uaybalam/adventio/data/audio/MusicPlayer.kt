package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uaybalam.adventio.config.MusicConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Plays a story's score (2026-10-28), one for the whole app, looping under the run. Each call names its [owner] run; a
 * call from a run that no longer owns the score does nothing. Main thread only.
 */
interface MusicPlayer {
    /**
     * Plays the score [track] of [storyId] looping, fading in from its beginning; [paused] holds it until [resume]. When
     * [track] is already on, playing or fading out (a new run of the same story: Restart, Play again, Try again), it
     * carries on for [owner] instead.
     */
    fun play(
        owner: String,
        storyId: String,
        track: String,
        paused: Boolean,
    )

    /** Fades the score out, then lets it go; a [play] of the same score before the fade ends keeps it. */
    fun stop(
        owner: String,
        reason: String,
    )

    fun pause(owner: String)

    fun resume(owner: String)

    /** `<track>,<preparing|playing|paused|stopping>,<pos_ms>,<volume %>` for `dump_state`, or null when nothing is on. */
    val summary: String?
}

/**
 * Android's MediaPlayer, non-positional, read straight from the APK (`mp3` is in `noCompress`), looping. Main only opens
 * the asset's descriptor; `prepareAsync` reads and decodes off Main. The player is created on first use, on Main, so its
 * callbacks arrive on Main; each load gets an id, and callbacks from an older load are dropped. Volumes fade in steps on
 * [scope] (Main): in when a score starts, out before a pause or a stop, and down to MusicConfig.DUCKED_VOLUME while the
 * narration is [speaking]. Events: `music_play`, `music_started`, `music_kept`, `music_paused`, `music_resumed`,
 * `music_duck`, `music_stopped`, `music_released`, `music_missing` (once per score) and `music_error`.
 */
class MediaPlayerMusicPlayer(
    private val assets: AssetManager,
    private val library: MusicLibrary,
    private val scope: CoroutineScope,
    speaking: StateFlow<Boolean>,
    private val clock: () -> Long,
) : MusicPlayer {
    private enum class Phase { PREPARING, PLAYING, PAUSED, STOPPING }

    private var player: MediaPlayer? = null
    private var owner: String? = null
    private var track: String? = null
    private var phase: Phase? = null
    private var held = false

    /** MediaPlayer is started: a pause fades out before it pauses, and a resume within the fade only fades back up. */
    private var running = false
    private var ducked = false
    private var volume = 0f
    private var fadeJob: Job? = null
    private var loadId = 0
    private var requestedAtMs = 0L
    private val missing = mutableSetOf<String>()

    init {
        scope.launch { speaking.collect(::duck) }
    }

    override val summary: String?
        get() = track?.let { "$it,${phase?.name?.lowercase()},${positionMs()},${(volume * PERCENT).roundToInt()}" }

    override fun play(
        owner: String,
        storyId: String,
        track: String,
        paused: Boolean,
    ) {
        if (track == this.track) {
            keep(owner, paused)
            return
        }
        if (this.track != null) release(REASON_REPLACED)
        val path = library.resolve(track)
        if (path == null) {
            if (missing.add(track)) CyLog.evt("music_missing", "story" to storyId, "track" to track)
            return
        }
        val id = ++loadId
        this.owner = owner
        this.track = track
        phase = Phase.PREPARING
        held = paused
        running = false
        requestedAtMs = clock()
        CyLog.evt("music_play", "run" to owner, "story" to storyId, "track" to track, "paused" to paused)
        val mp = player ?: MediaPlayer().also { player = it }
        runCatching {
            mp.reset()
            mp.setAudioAttributes(ATTRIBUTES)
            assets.openFd(path).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.isLooping = true
            setVolume(0f)
            mp.setOnPreparedListener { if (id == loadId) prepared(it) }
            mp.setOnErrorListener { _, what, extra ->
                if (id == loadId) failed("what=$what extra=$extra")
                true
            }
            mp.prepareAsync()
        }.onFailure { failed(it.javaClass.simpleName) }
    }

    override fun stop(
        owner: String,
        reason: String,
    ) {
        if (owner != this.owner || track == null || phase == Phase.STOPPING) return
        CyLog.evt("music_stopped", "track" to track, "reason" to reason, "pos_ms" to positionMs(), "state" to phase?.name?.lowercase())
        if (phase == Phase.PLAYING) {
            phase = Phase.STOPPING
            fadeTo(0f, MusicConfig.FADE_OUT_MS) { release(reason) }
        } else {
            release(reason)
        }
    }

    override fun pause(owner: String) {
        if (owner != this.owner || track == null) return
        held = true
        if (phase == Phase.PLAYING) {
            phase = Phase.PAUSED
            CyLog.evt("music_paused", "track" to track, "pos_ms" to positionMs())
            fadeTo(0f, MusicConfig.PAUSE_FADE_MS) {
                player?.pause()
                running = false
            }
        }
    }

    override fun resume(owner: String) {
        if (owner != this.owner || track == null) return
        held = false
        if (phase == Phase.PAUSED) {
            if (!running) {
                player?.start()
                running = true
            }
            phase = Phase.PLAYING
            CyLog.evt("music_resumed", "track" to track, "pos_ms" to positionMs())
            fadeTo(target(), MusicConfig.RESUME_FADE_MS)
        }
    }

    /** The score that's on, wanted again by a new run of its story: it carries on for [owner], paused if [paused]. */
    private fun keep(
        owner: String,
        paused: Boolean,
    ) {
        val was = phase
        this.owner = owner
        CyLog.evt("music_kept", "run" to owner, "track" to track, "state" to was?.name?.lowercase(), "pos_ms" to positionMs())
        when (was) {
            Phase.PREPARING -> held = paused
            Phase.STOPPING -> {
                phase = Phase.PLAYING
                if (paused) pause(owner) else fadeTo(target(), MusicConfig.RESUME_FADE_MS)
            }
            Phase.PLAYING -> if (paused) pause(owner)
            Phase.PAUSED -> if (!paused) resume(owner)
            null -> Unit
        }
    }

    /** Prepared: plays at once and fades in, or waits as PAUSED while the run is paused (MediaPlayer starts from Prepared too). */
    private fun prepared(mp: MediaPlayer) {
        if (held) {
            phase = Phase.PAUSED
        } else {
            mp.start()
            running = true
            phase = Phase.PLAYING
            fadeTo(target(), MusicConfig.FADE_IN_MS)
        }
        CyLog.evt("music_started", "track" to track, "ms" to clock() - requestedAtMs, "duration_ms" to mp.duration, "paused" to held, "volume" to target())
    }

    /** The narration started or stopped speaking: a playing score dips under the voice, or comes back up. */
    private fun duck(speaking: Boolean) {
        if (speaking == ducked) return
        ducked = speaking
        if (phase == Phase.PLAYING) {
            CyLog.evt("music_duck", "on" to speaking, "track" to track, "volume" to target())
            fadeTo(target(), MusicConfig.DUCK_FADE_MS)
        }
    }

    private fun target(): Float = if (ducked) MusicConfig.DUCKED_VOLUME else MusicConfig.VOLUME

    /** Moves the volume to [to] over [durationMs] in eased steps, then runs [then]; a newer fade cancels it, and [then] with it. */
    private fun fadeTo(
        to: Float,
        durationMs: Long,
        then: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        val from = volume
        val steps = (durationMs / MusicConfig.FADE_STEP_MS).toInt()
        if (steps <= 0 || from == to) {
            setVolume(to)
            then?.invoke()
            return
        }
        fadeJob =
            scope.launch {
                for (step in 1..steps) {
                    delay(MusicConfig.FADE_STEP_MS)
                    setVolume(from + (to - from) * ease(step.toFloat() / steps))
                }
                then?.invoke()
            }
    }

    private fun setVolume(value: Float) {
        volume = value
        runCatching { player?.setVolume(value, value) }
    }

    private fun failed(detail: String) {
        CyLog.evt("music_error", "track" to track, "detail" to detail)
        clear()
    }

    /** Lets the score go: the player resets, which is valid in any state. */
    private fun release(reason: String) {
        CyLog.evt("music_released", "track" to track, "reason" to reason)
        clear()
    }

    private fun clear() {
        fadeJob?.cancel()
        fadeJob = null
        player?.reset()
        loadId++
        owner = null
        track = null
        phase = null
        held = false
        running = false
        volume = 0f
    }

    private fun positionMs(): Int? =
        when (phase) {
            Phase.PLAYING, Phase.PAUSED, Phase.STOPPING -> runCatching { player?.currentPosition }.getOrNull()
            else -> null
        }

    private companion object {
        const val REASON_REPLACED = "replaced"
        const val PERCENT = 100

        /** A cosine ease: a fade starts and ends gently, so an entrance or a dip doesn't jump. */
        fun ease(t: Float): Float = ((1 - cos(PI * t)) / 2).toFloat()

        val ATTRIBUTES: AudioAttributes =
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }
}
