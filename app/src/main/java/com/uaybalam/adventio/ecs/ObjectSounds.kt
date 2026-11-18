package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioInterpolatorType
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.audio.Directivity
import com.pico.spatial.core.ecs.audio.DistanceAttenuationMode
import com.pico.spatial.core.ecs.resource.AudioResource
import com.uaybalam.adventio.config.SoundConfig
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The app's positional sounds (2026-11-18): one bank for the whole app, owned by AppContainer. Each sound's file loads
 * once (off the main thread) as a PICO `AudioResource` that every emitter shares; an emitter is an entity with an
 * `ObjectAudioComponent` (the prop's holder, the creature's voice), whose loops and one-shots play from where it is.
 * The Sound effects setting switches every sound, and they dip while the narration speaks. PICO gives an app 40
 * controllers, so the bank stops at SoundConfig.MAX_CONTROLLERS (`object_sound_limit`).
 */
class ObjectSounds(
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    speaking: Flow<Boolean>,
    soundEffects: Flow<Boolean>,
) {
    private var files: Set<String>? = null
    private val loads = HashMap<String, Deferred<AudioResource?>>()
    private val missing = HashSet<String>()
    private val emitters = LinkedHashSet<SoundEmitter>()
    internal var controllers = 0

    /** The Sound effects setting (Settings.soundEffects). */
    internal var enabled = true
        private set

    /** Whether the narration is speaking, so every sound plays at DUCKED_SHARE of its volume. */
    internal var ducked = false
        private set

    init {
        scope.launch { soundEffects.distinctUntilChanged().collect(::enable) }
        scope.launch { speaking.distinctUntilChanged().collect(::duck) }
    }

    /** `dump_state`'s sounds: on or off, ducked or not, then each emitter's sounds and what they're doing. */
    val summary: String
        get() {
            val playing = emitters.flatMap { it.states() }.joinToString("|").ifEmpty { "-" }
            return "${if (enabled) "on" else "off"},${if (ducked) "ducked" else "-"},$controllers,$playing"
        }

    /** An emitter on [entity], named [label] in the log. The entity takes an ObjectAudioComponent (it can hold one kind). */
    @MainThread
    fun emitter(
        entity: Entity,
        label: String,
    ): SoundEmitter {
        if (entity.components.get<ObjectAudioComponent>() == null) {
            entity.components.set(
                ObjectAudioComponent(
                    1f,
                    Directivity(SoundConfig.DIRECTIVITY_PATTERN, SoundConfig.DIRECTIVITY_SHARPNESS),
                    DistanceAttenuationMode.INVERSE_SQUARED,
                    SoundConfig.REVERB,
                ),
            )
        }
        return SoundEmitter(this, entity, label).also { emitters += it }
    }

    internal fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    internal fun forget(emitter: SoundEmitter) {
        emitters -= emitter
    }

    /** The sound [name]'s resource, loading it the first time; null (logged once) when it has no file or won't load. */
    internal suspend fun resource(name: String): AudioResource? {
        val load =
            loads.getOrPut(name) {
                scope.async {
                    val start = clock()
                    val listed = files ?: withContext(Dispatchers.IO) { assets.list(SoundConfigCore.FOLDER).orEmpty().toSet() }.also { files = it }
                    val file = SoundConfigCore.fileFor(name, listed)
                    if (file == null) {
                        if (missing.add(name)) CyLog.evt("object_sound_missing", "name" to name, "reason" to "no_file")
                        return@async null
                    }
                    runCatching { withContext(Dispatchers.IO) { AudioResource.load(name, "asset://${SoundConfigCore.FOLDER}/$file", LoadType.FROM_ASSETS) } }
                        .onSuccess { CyLog.evt("object_sound_loaded", "name" to name, "file" to file, "ms" to clock() - start) }
                        .onFailure { if (missing.add(name)) CyLog.evt("object_sound_missing", "name" to name, "reason" to it.javaClass.simpleName) }
                        .getOrNull()
                }
            }
        return load.await()
    }

    private fun enable(on: Boolean) {
        if (on == enabled) return
        enabled = on
        CyLog.evt("object_sound_enabled", "on" to on, "emitters" to emitters.size)
        emitters.toList().forEach { it.apply() }
    }

    private fun duck(on: Boolean) {
        if (on == ducked) return
        ducked = on
        CyLog.evt("object_sound_duck", "on" to on, "emitters" to emitters.size)
        emitters.toList().forEach { it.applyVolume() }
    }

    internal fun volumeOf(name: String): Float = (SoundConfig.VOLUMES[name] ?: SoundConfig.DEFAULT_VOLUME) * if (ducked) SoundConfig.DUCKED_SHARE else 1f

    internal fun log(
        emitter: SoundEmitter,
        name: String,
        state: String,
        ok: Boolean? = null,
    ) = CyLog.evt("object_sound", "name" to name, "emitter" to emitter.label, "state" to state, "ok" to ok)
}

/**
 * One entity's sounds: loops that play while wanted, and one-shots. A loop plays while it's wanted, the emitter isn't
 * paused (the run's pause) and the bank is enabled (Sound effects); a pause holds it where it is, so it resumes from there.
 */
class SoundEmitter internal constructor(
    private val bank: ObjectSounds,
    val entity: Entity,
    val label: String,
) {
    private class Voice(val controller: AudioPlayerController, val loop: Boolean) {
        /** Whether it has ever played: until then a loop starts with play(), afterwards with resume(). */
        var played = false

        /** Whether a loop is on (wanted and started), even while held by a pause. */
        var running = false
    }

    private val voices = HashMap<String, Voice>()
    private val wanted = HashMap<String, Boolean>()
    private val preparing = HashSet<String>()
    private var paused = false
    private var released = false

    /** Plays [name] in a loop while [on]. */
    @MainThread
    fun loop(
        name: String?,
        on: Boolean,
    ) {
        if (name == null || released || wanted[name] == on) return
        wanted[name] = on
        val voice = voices[name]
        if (voice != null) update(name, voice) else if (on) prepare(name, loop = true)
    }

    /** Plays [name] once from its start (unless paused or switched off: a one-shot isn't held for later). */
    @MainThread
    fun once(name: String?) {
        if (name == null || released || paused || !bank.enabled) return
        val voice = voices[name]
        if (voice != null) {
            playOnce(name, voice)
        } else {
            prepare(name, loop = false)
        }
    }

    /** Holds every sound (the run's pause), or lets them go on from where they were. */
    @MainThread
    fun pause(on: Boolean) {
        if (on == paused || released) return
        paused = on
        apply()
    }

    /** Stops and lets go of every sound; the entity stays (its owner destroys it). */
    @MainThread
    fun release() {
        if (released) return
        released = true
        voices.values.forEach {
            runCatching { it.controller.stop() }
            runCatching { it.controller.close() }
        }
        bank.controllers -= voices.size
        voices.clear()
        wanted.clear()
        bank.forget(this)
    }

    internal fun apply() {
        voices.forEach { (name, voice) -> update(name, voice) }
    }

    internal fun applyVolume() {
        voices.forEach { (name, voice) -> runCatching { voice.controller.setVolume(bank.volumeOf(name)) } }
    }

    internal fun states(): List<String> =
        voices.mapNotNull { (name, voice) ->
            val state =
                when {
                    voice.controller.isPlaying() -> "playing"
                    voice.loop && wanted[name] == true -> if (paused) "paused" else "held"
                    else -> null
                }
            state?.let { "$name@$label:$it" }
        }

    private fun prepare(
        name: String,
        loop: Boolean,
    ) {
        if (!preparing.add(name)) return
        bank.launch {
            val resource = bank.resource(name)
            preparing -= name
            if (resource == null || released || voices.containsKey(name)) return@launch
            if (bank.controllers >= SoundConfig.MAX_CONTROLLERS) {
                CyLog.evt("object_sound_limit", "name" to name, "emitter" to label, "controllers" to bank.controllers)
                return@launch
            }
            val controller = runCatching { entity.prepareAudio(resource) }.getOrNull()
            if (controller == null) {
                CyLog.evt("object_sound_missing", "name" to name, "emitter" to label, "reason" to "prepare_failed")
                return@launch
            }
            bank.controllers++
            runCatching {
                controller.setLoop(loop)
                controller.setVolume(bank.volumeOf(name))
            }
            val voice = Voice(controller, loop)
            voices[name] = voice
            if (loop) update(name, voice) else playOnce(name, voice)
        }
    }

    private fun update(
        name: String,
        voice: Voice,
    ) {
        if (!voice.loop) {
            if (!bank.enabled || paused) {
                if (voice.controller.isPlaying()) runCatching { voice.controller.stop() }
            }
            return
        }
        val want = wanted[name] == true
        val c = voice.controller
        when {
            !want -> {
                if (voice.running) {
                    // A loop is never stopped: played again after stop(), PICO plays it once (F104). It fades out,
                    // then waits paused at its start for the next time it's wanted.
                    voice.running = false
                    runCatching { c.fade(0f, SoundConfig.STOP_FADE_MS, AudioInterpolatorType.LINEAR) }
                    bank.launch {
                        delay(SoundConfig.STOP_FADE_MS)
                        if (wanted[name] != true && !released) {
                            runCatching {
                                c.pause()
                                c.seekTo(0L)
                                c.setVolume(bank.volumeOf(name))
                            }
                        }
                    }
                    bank.log(this, name, "stop")
                }
            }
            paused || !bank.enabled -> {
                if (c.isPlaying()) {
                    runCatching { c.pause() }
                    bank.log(this, name, "pause")
                }
            }
            !voice.played -> {
                voice.played = true
                voice.running = true
                val ok =
                    runCatching {
                        c.setVolume(bank.volumeOf(name))
                        c.play()
                    }.getOrDefault(false)
                bank.log(this, name, "play", ok)
            }
            !c.isPlaying() -> {
                val restart = !voice.running
                voice.running = true
                val ok =
                    runCatching {
                        c.setVolume(bank.volumeOf(name))
                        c.resume()
                    }.getOrDefault(false)
                bank.log(this, name, if (restart) "play" else "resume", ok)
            }
            else -> voice.running = true
        }
    }

    private fun playOnce(
        name: String,
        voice: Voice,
    ) {
        if (paused || !bank.enabled) return
        val ok =
            runCatching {
                voice.controller.stop()
                voice.controller.setLoop(false)
                voice.controller.setVolume(bank.volumeOf(name))
                voice.controller.play()
            }.getOrDefault(false)
        bank.log(this, name, "once", ok)
    }
}
