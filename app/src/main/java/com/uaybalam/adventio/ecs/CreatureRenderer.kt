package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlayConfig
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.AnimationTransitionMode
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.CreatureConfig
import com.uaybalam.adventio.config.SoundConfig
import com.uaybalam.adventio.core.audio.ObjectSoundPlan
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureBreath
import com.uaybalam.adventio.core.creature.CreatureCodec
import com.uaybalam.adventio.core.creature.CreatureCommand
import com.uaybalam.adventio.core.creature.CreatureControl
import com.uaybalam.adventio.core.creature.CreatureInfo
import com.uaybalam.adventio.core.creature.CreaturePlace
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.creature.FireWindow
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A story's creature in the room (2026-10-29): Rukul, a skinned model with named clips (`creatures/<model>.glb`, played
 * through PICO's skeletal animation: findSkinnedMeshEntity, getAnimationResources, playAnimation) and their timing and
 * roam path (`creatures/<model>.json`). One holder entity under the room's root carries him: at the window's floor
 * point while `roam` flies him around the props from there, or where he is for the clips played in place, which PICO
 * tweens move and turn from spot to spot. Each act is a short sequence: the fire breath glides him in beside the user,
 * breathes and hovers; the fall tumbles him while a tween drops him to the floor, then lays him down; going back to
 * roaming flies him to where he left his loop. [setState] takes the run's act, pause and Reduce Motion (CreatureControl); a pause
 * holds every clip and move. Each time he appears in the room he fades in, as the room's props do (the holder's
 * OpacityControllerComponent covers the model). His fire breath is particles baked into the model; when his folder also
 * has `<model>_fire.bundle` (Spatial Editor particles, 2026-10-30; textured flipbooks since 2026-11-24), its scene stands
 * at his mouth turned along the flame and emits while the breath clip is in its fire (FireWindow) and not paused, and
 * the baked fire's materials are hidden, so the Editor layer carries the whole breath. In the mini-game his breath only
 * flares, aimed where its fireball flies. He sounds from where he is (2026-11-18, ObjectSounds):
 * his wings while he flies, a roar as he glides in to breathe, his fire at his mouth, a thud as he lands from the fall;
 * on his loop the clip carries him, so his voice follows the roam path's sample at the clip's time. Main thread only.
 */
class CreatureRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    /** The loaded model: its skinned meshes and each clip's resource per mesh, by name. */
    private class Loaded(val model: String, val entity: Entity, val meshes: List<Entity>, val clips: Map<String, List<AnimationResource>>, val info: CreatureInfo)

    private val holder =
        Entity().also {
            it.setName(HOLDER_NAME)
            it.components.set(OpacityControllerComponent(0f))
        }
    private var loaded: Loaded? = null
    private var wanted: String? = null
    private var loadJob: Job? = null
    private var sequence: Job? = null
    private var fade: Job? = null

    /** His fade out of the room (2026-11-27), flying on until he's gone; another act on the way calls it off. */
    private var leaving: Job? = null
    private var pose: TheaterPose? = null
    private var state = CreatureState()
    private var begun = false
    private var shown = CreatureAct.NONE
    private var inRoom = false
    private var onPath = false
    private var roamLeftS = 0f
    private var clip: String? = null

    /** The fire of a breath the mini-game directs (it runs apart from the act's own sequence). */
    private var directFire: Job? = null
    private var clips = listOf<AnimationPlaybackController>()
    private var staleClips = listOf<AnimationPlaybackController>()

    /** The play-once copies of the current and the previous clip, closed with their controllers (as the swing's settle is). */
    private var onceCopies = listOf<AnimationResource>()
    private var staleOnceCopies = listOf<AnimationResource>()
    private var move: AnimationPlaybackController? = null
    private var moveResources = listOf<AnimationResource>()
    private var disposed = false

    /** His voice (2026-11-18): an entity under the root that follows him, and one at his mouth for the fire. */
    private val voiceEntity = Entity().also { it.setName(VOICE_NAME) }
    private var voice: SoundEmitter? = null
    private var fireVoice: SoundEmitter? = null
    private var fireEntity: Entity? = null
    private var follow: Job? = null

    /** The fire's particle effect: its bundle (open while its scene lives), its scene at his mouth, and its particles. */
    private class Fire(val bundle: AssetBundle, val scene: Entity, val particles: List<ParticleComponent>)

    private var fire: Fire? = null
    private var fireOn = false

    /** How the breath under way burns: the story's stream, or the mini-game's flare. */
    private var fireWindow = FireWindow.STREAM

    /**
     * The baked fire (2026-11-24): the model's materials named CreatureConfigCore.FIRE_MATERIAL_PREFIX, hidden while the
     * Editor layer carries the breath, unless DBG `creature_fire_baked on` asks for them ([bakedShown]).
     */
    private class BakedFire(val hidden: List<Hidden>, val swapped: Int)

    /** A baked fire material hidden in place, with what it had to put back. */
    private class Hidden(val pbr: PhysicallyBasedMaterial, val blending: BlendingMode, val base: Color4, val emissive: Color4, val metallic: Float, val opacity: Float)

    private var baked: BakedFire? = null
    private var bakedShown = false

    /** `dump_state`'s creature: what shows, the clip, moving or frozen, and where the holder stands (Stage meters). */
    val summary: String?
        get() {
            val model = wanted ?: return null
            if (loaded?.model != model) return "$model,loading"
            val at = here()?.let { "%.2f,%.2f,%.2f".format(it.position.x, it.position.y, it.position.z) } ?: "-"
            val flame = "fire=${if (fire != null) "layer" else "none"},baked=${if (baked != null) "hidden" else "shown"}"
            return "${shown.name.lowercase()},${clip ?: "-"},${if (state.frozen) "frozen" else "moving"},${if (onPath) "path" else "here"},$at,$flame"
        }

    /** The story's creature model, or null for none: a new one loads, and none leaves the room. */
    @MainThread
    fun show(model: String?) {
        if (model == wanted) return
        wanted = model
        begun = false
        sequence?.cancel()
        leaveRoom()
        if (model == null) return
        if (loaded?.model == model) begin() else load(model)
    }

    /** Where the theater window stands (RoomSession, each time the props stand). On his loop he follows it. */
    @MainThread
    fun setPose(next: TheaterPose) {
        pose = next
        if (!begun) {
            begin()
        } else if (onPath && inRoom) {
            place(CreatureStaging.roamHolder(next))
        }
    }

    /**
     * While his act is DIRECTED (a scene's mini-game, 2026-11-23): stands him at [place] (Stage meters, his pivot) and plays
     * [clip] (`hover`, `glide` or `breath`), switching only when it changes. The breath plays once from its start, its fire
     * with it, flaring (FireWindow.FLARE) toward [target] (Stage meters), where the game's fireball flies; the game times
     * the fireball by the same clip.
     */
    @MainThread
    fun direct(
        place: CreaturePlace,
        clip: String,
        target: Vec3? = null,
    ) {
        val l = loaded ?: return
        if (shown != CreatureAct.DIRECTED || state.reduceMotion) return
        if (sequence?.isActive == true) {
            sequence?.cancel()
            stopMove()
        }
        onPath = false
        if (inRoom) place(place) else stand(place)
        if (clip == this.clip) return
        val breath = clip == BREATH
        play(l, clip, once = breath, fadeS = if (breath) CreatureConfig.BREATH_FADE_S else CreatureConfig.CLIP_FADE_S)
        directFire?.cancel()
        if (breath) aimFire(target?.let { CreatureStaging.aimToward(place, l.info.breath, it) } ?: l.info.breath.aim)
        directFire = if (breath) scope.launch { burn(l.info.breath, FireWindow.FLARE) } else null
        if (breath) voice?.once(sound(l, SoundConfigCore.ROAR))
    }

    @MainThread
    fun setState(next: CreatureState) {
        val commands = CreatureControl.commands(state, next)
        state = next
        if (!begun) {
            begin()
            return
        }
        for (command in commands) {
            when (command) {
                is CreatureCommand.Show -> showAct(command.act, command.still)
                CreatureCommand.Freeze -> freeze(true)
                CreatureCommand.Unfreeze -> freeze(false)
            }
        }
    }

    @MainThread
    fun dispose() {
        disposed = true
        loadJob?.cancel()
        sequence?.cancel()
        leaveRoom()
        loaded?.entity?.destroy()
        loaded = null
        dropFire()
        releaseVoices()
        holder.destroy()
        voiceEntity.destroy()
    }

    /** Once the model, the window's pose and an act are in, he shows the act from nothing. */
    private fun begin() {
        if (begun || pose == null || loaded?.model != wanted || wanted == null) return
        begun = true
        shown = CreatureAct.NONE
        showAct(state.shown, state.reduceMotion)
        if (state.frozen) freeze(true)
    }

    private fun load(model: String) {
        loadJob?.cancel()
        loaded?.entity?.destroy()
        loaded = null
        dropFire()
        releaseVoices()
        loadJob =
            scope.launch {
                val started = clock()
                val info =
                    runCatching { withContext(Dispatchers.IO) { assets.open("${CreatureConfig.FOLDER}/$model.json").bufferedReader().use { CreatureCodec.info(it.readText()) } } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("creature_missing", "model" to model, "file" to "json", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                val entity =
                    runCatching { Entity.loadSuspend("asset://${CreatureConfig.FOLDER}/$model.glb") }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("creature_missing", "model" to model, "file" to "glb", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                if (disposed || model != wanted) {
                    entity.destroy()
                    return@launch
                }
                val meshes = entity.findSkinnedMeshEntity().toList()
                val byName = meshes.map { mesh -> mesh.getAnimationResources().associateBy { it.getName() } }
                val missing = CreatureConfigCore.CLIPS.filter { name -> meshes.isEmpty() || byName.any { name !in it } }
                if (missing.isNotEmpty()) {
                    CyLog.evt("creature_missing", "model" to model, "file" to "glb", "reason" to "clips", "missing" to missing.joinToString(","), "meshes" to meshes.size)
                    entity.destroy()
                    return@launch
                }
                holder.addChild(entity)
                loaded = Loaded(model, entity, meshes, CreatureConfigCore.CLIPS.associateWith { name -> byName.map { it.getValue(name) } }, info)
                makeVoices(model, info)
                CyLog.evt(
                    "creature_loaded",
                    "model" to model,
                    "meshes" to meshes.size,
                    "clips" to byName.first().keys.joinToString(","),
                    "roam_s" to info.roam.seconds,
                    "ms" to clock() - started,
                )
                begin()
                loadFire(model, info)
            }
    }

    /**
     * The fire's particle effect, when his folder has one: the scene `<model>_fire` of `<model>_fire.bundle`, at his
     * mouth (where it is at full fire, from `<model>.json`) and turned so its +z runs along the flame. It starts not
     * emitting. The scene loads to the end even when the model changes meanwhile, so the bundle never closes under a load.
     */
    private suspend fun loadFire(
        model: String,
        info: CreatureInfo,
    ) {
        val name = model + CreatureConfig.FIRE_EFFECT
        val file = name + CreatureConfig.BUNDLE
        val listed = runCatching { withContext(Dispatchers.IO) { assets.list(CreatureConfig.FOLDER).orEmpty().toSet() } }.getOrDefault(emptySet())
        if (file !in listed) {
            CyLog.evt("creature_fire_missing", "model" to model, "reason" to "no_bundle")
            return
        }
        val bundle =
            runCatching { withContext(Dispatchers.IO) { AssetBundle.load("asset://${CreatureConfig.FOLDER}/$file") } }
                .getOrElse {
                    if (it is CancellationException) throw it
                    CyLog.evt("creature_fire_missing", "model" to model, "reason" to it.javaClass.simpleName)
                    return
                }
        val scene = withContext(NonCancellable) { runCatching { Entity.loadSuspend(name, bundle) } }.getOrNull()
        if (scene == null || disposed || model != wanted || loaded?.model != model) {
            scene?.destroy()
            bundle.close()
            if (scene == null) CyLog.evt("creature_fire_missing", "model" to model, "reason" to "no_scene")
            return
        }
        val transform = transformOf(scene)
        val mouth = info.breath.mouthAtFireM
        transform.position = Vector3(mouth[0], mouth[1], mouth[2])
        val (x, y, z, w) = CreatureStaging.fireTurn(info.breath.aim)
        transform.quaternion = Quat(x, y, z, w)
        holder.addChild(scene)
        val particles = MaterialSlots.descendants(scene).mapNotNull { it.components.get<ParticleComponent>() }
        particles.forEach { it.isEmitting = false }
        fire = Fire(bundle, scene, particles)
        fireOn = false
        CyLog.evt("creature_fire", "model" to model, "state" to "loaded", "particles" to particles.size)
        applyBaked()
    }

    private fun dropFire() {
        // The model goes with it (a new model or the renderer's end), and its slots with the model.
        baked = null
        val f = fire ?: return
        fire = null
        fireOn = false
        f.scene.destroy()
        f.bundle.close()
    }

    /** DBG `creature_fire_baked on|off` (2026-11-24): the baked fire drawn again beside the Editor layer, for comparing. */
    @MainThread
    fun setBakedFire(shown: Boolean) {
        bakedShown = shown
        applyBaked()
    }

    /** The baked fire hides while the Editor layer is loaded, unless [bakedShown]; without the layer it burns alone. */
    private fun applyBaked() {
        val l = loaded ?: return
        val hide = fire != null && !bakedShown
        val current = baked
        if (hide && current == null) {
            baked = hideBaked(l)
        } else if (!hide && current != null) {
            restoreBaked(current)
            baked = null
            CyLog.evt("creature_fire", "baked" to "shown", "reason" to if (fire == null) "no_layer" else "dbg", "restored" to current.hidden.size, "left_clear" to current.swapped)
        }
    }

    /**
     * Hides each baked fire material in place, as PropDisplays makes a halo draw nothing (F82): additive, black, fully
     * metallic (so it reflects black) and clear (CreatureConfig.BAKED_FIRE_CLEAR), keeping what it had to put back. A
     * material swapped out of its slot is released, so it could never go back (2026-11-24, the emulator: putting the
     * originals back left the clear one in place). A baked material that isn't PBR, which a rebuilt model shouldn't have,
     * is swapped for a clear unlit one for good.
     */
    private fun hideBaked(l: Loaded): BakedFire? {
        val slots = MaterialSlots.all(l.entity).filter { MaterialSlots.nameOf(it.material).startsWith(CreatureConfigCore.FIRE_MATERIAL_PREFIX) }
        if (slots.isEmpty()) {
            CyLog.evt("creature_fire", "baked" to "kept", "reason" to "no_materials", "materials" to MaterialSlots.names(l.entity))
            return null
        }
        val hidden =
            slots.mapNotNull { it.material as? PhysicallyBasedMaterial }.distinct().mapNotNull { pbr ->
                runCatching {
                    Hidden(pbr, pbr.getBlendingMode(), pbr.getBaseColor(), pbr.getEmissiveColor(), pbr.getMetallic(), pbr.getOpacity()).also {
                        pbr.setBlendingMode(BlendingMode.ADD)
                        pbr.setBaseColor(CreatureConfig.BAKED_FIRE_CLEAR)
                        pbr.setEmissiveColor(CreatureConfig.BAKED_FIRE_CLEAR)
                        pbr.setMetallic(1f)
                        pbr.setOpacity(0f)
                    }
                }.getOrNull()
            }
        val others = slots.filter { it.material !is PhysicallyBasedMaterial }
        val clear = if (others.isEmpty()) null else runCatching { clearMaterial() }.getOrNull()
        val swapped = if (clear == null) 0 else others.count { runCatching { it.put(clear) }.isSuccess }
        CyLog.evt("creature_fire", "baked" to if (hidden.isEmpty() && swapped == 0) "kept" else "hidden", "how" to "in_place", "materials" to hidden.size, "swapped" to swapped, "of" to slots.size)
        return if (hidden.isEmpty() && swapped == 0) null else BakedFire(hidden, swapped)
    }

    /** Puts back what the hidden materials had; a swapped one stays clear (logged with the `shown` event). */
    private fun restoreBaked(b: BakedFire) {
        b.hidden.forEach {
            runCatching {
                it.pbr.setBlendingMode(it.blending)
                it.pbr.setBaseColor(it.base)
                it.pbr.setEmissiveColor(it.emissive)
                it.pbr.setMetallic(it.metallic)
                it.pbr.setOpacity(it.opacity)
            }
        }
    }

    private fun clearMaterial(): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.ADD).also {
            it.setBaseColor(CreatureConfig.BAKED_FIRE_CLEAR)
            it.setOpacity(0f)
            it.setDepthWrite(false)
            it.setApplyToneMapping(false)
        }

    /** Turns the fire layer so its +z runs along [aim] (his own frame), from his mouth at full fire. */
    private fun aimFire(aim: List<Float>) {
        val scene = fire?.scene ?: return
        val (x, y, z, w) = CreatureStaging.fireTurn(aim)
        transformOf(scene).quaternion = Quat(x, y, z, w)
    }

    /** Turns the fire's particles on or off (a running PICO effect can't be frozen, so a pause stops it emitting). */
    private fun setFire(on: Boolean) {
        loaded?.let { fireVoice?.loop(sound(it, SoundConfigCore.FIRE), on) }
        val f = fire ?: return
        if (on == fireOn) return
        fireOn = on
        f.particles.forEach { it.isEmitting = on }
        CyLog.evt("creature_fire", "state" to if (on) "on" else "off", "window" to fireWindow.name.lowercase(), "particles" to f.particles.size)
    }

    /** While the breath clip plays: its particles emit through [window] of the clip's fire, unless paused. */
    private suspend fun burn(
        timing: CreatureBreath,
        window: FireWindow,
    ) {
        fireWindow = window
        var last: Float? = null
        while (true) {
            val t = clips.firstOrNull()?.takeIf { it.valid && clip == BREATH }?.getTime() ?: break
            setFire(!state.frozen && window.burning(timing, last ?: t, t))
            last = t
            delay(CreatureConfig.FIRE_POLL_MS)
        }
        setFire(false)
    }


    /** His sound of [kind] (`<model>_<kind>`, SoundConfigCore). */
    private fun sound(
        l: Loaded,
        kind: String,
    ): String = SoundConfigCore.creatureSound(l.model, kind)

    /** His emitters: the voice that follows him, and one at his mouth (where the fire stands at full fire). */
    private fun makeVoices(
        model: String,
        info: CreatureInfo,
    ) {
        voice = sounds.emitter(voiceEntity, model)
        val mouth = info.breath.mouthAtFireM
        val atMouth = Entity().also { it.setName(VOICE_FIRE_NAME) }
        transformOf(atMouth).position = Vector3(mouth[0], mouth[1], mouth[2])
        holder.addChild(atMouth)
        fireEntity = atMouth
        fireVoice = sounds.emitter(atMouth, "$model/${SoundConfigCore.FIRE}")
        if (state.frozen) {
            voice?.pause(true)
            fireVoice?.pause(true)
        }
    }

    private fun releaseVoices() {
        voice?.release()
        voice = null
        fireVoice?.release()
        fireVoice = null
        fireEntity?.let {
            holder.removeChild(it)
            it.destroy()
        }
        fireEntity = null
    }

    /** While he's in the room, his voice follows him: along his loop's path at the clip's time, or with his holder. */
    private fun startFollow() {
        if (follow?.isActive == true) return
        follow =
            scope.launch {
                while (true) {
                    followNow()
                    delay(SoundConfig.FOLLOW_MS)
                }
            }
    }

    private fun followNow() {
        val l = loaded ?: return
        val pose = pose ?: return
        val at =
            if (onPath) {
                val t = clips.firstOrNull()?.takeIf { it.valid && clip == ROAM }?.getTime() ?: return
                rootPosition(CreatureStaging.onPath(pose, l.info.roam.at(t)).position)
            } else {
                transformOf(holder).position
            }
        transformOf(voiceEntity).position = at
    }

    /** The thud as he lands: once the fall clip reaches its impact. */
    private suspend fun thudAt(
        l: Loaded,
        impactS: Float,
    ) {
        while (true) {
            val t = clips.firstOrNull()?.takeIf { it.valid && clip == FALL }?.getTime() ?: return
            if (t >= impactS) {
                voice?.once(sound(l, SoundConfigCore.THUD))
                return
            }
            delay(SoundConfig.IMPACT_POLL_MS)
        }
    }

    /**
     * Shows [act]: his loop, the fire breath, a hover, the fall or lying down. A fall or a fire breath still under way
     * finishes into the lying down or the hover that follows it; [still] (Reduce Motion) perches him or lays him down.
     */
    private fun showAct(
        act: CreatureAct,
        still: Boolean,
    ) {
        val l = loaded ?: return
        val pose = pose ?: return
        val from = shown
        shown = act
        val running = sequence?.isActive == true
        CyLog.evt("creature_act", "model" to l.model, "from" to from.name.lowercase(), "to" to act.name.lowercase(), "still" to still, "running" to running)
        // Leaving mid-run (the story's breach, 2026-11-27), he fades out as he flies on, as he faded in; an act that
        // comes while he fades brings him back.
        if (act == CreatureAct.NONE && inRoom) {
            leave()
            return
        }
        if (leaving?.isActive == true) {
            leaving?.cancel()
            leaving = null
            fadeIn()
        }
        if (running && ((from == CreatureAct.FALL && act == CreatureAct.DOWN) || (from == CreatureAct.BREATH && act == CreatureAct.HOVER))) return
        sequence?.cancel()
        stopMove()
        when (act) {
            CreatureAct.NONE -> leaveRoom()
            CreatureAct.ROAM ->
                if (inRoom && !onPath && (from == CreatureAct.BREATH || from == CreatureAct.HOVER || from == CreatureAct.DIRECTED)) {
                    returnToPath(l, pose)
                } else {
                    roam(l, pose, if (from == CreatureAct.NONE || from == CreatureAct.DOWN || from == CreatureAct.FALL) 0f else roamLeftS)
                }
            CreatureAct.BREATH -> breathe(l, pose)
            // A mini-game moves him (2026-11-23). Until the game drives him itself, he hovers where it took him.
            CreatureAct.HOVER, CreatureAct.DIRECTED ->
                if (still || !inRoom) {
                    leavePath(l, pose)
                    stand(CreatureStaging.perch(pose))
                    play(l, HOVER, once = false, fadeS = 0f)
                } else if (clip != HOVER) {
                    // Off his loop at once: a crossfade from `roam` would carry him along his path twice.
                    play(l, HOVER, once = false, fadeS = if (leavePath(l, pose)) 0f else CreatureConfig.HOVER_FADE_S)
                }
            CreatureAct.FALL ->
                if (inRoom) {
                    fall(l, pose)
                } else {
                    stand(CreatureStaging.down(pose, l.info.fall))
                    play(l, DOWN, once = false, fadeS = 0f)
                }
            CreatureAct.DOWN ->
                if (from != CreatureAct.FALL || still) {
                    stand(CreatureStaging.down(pose, l.info.fall))
                    play(l, DOWN, once = false, fadeS = 0f)
                } else {
                    // The fall was cut short: he lands where he is.
                    here()?.let { place(CreatureStaging.landing(it, l.info.fall)) }
                    play(l, DOWN, once = false, fadeS = CreatureConfig.DOWN_FADE_S)
                }
        }
    }

    /** His loop from [atS] seconds in: the holder at the window's floor point, `roam` carrying him from there. */
    private fun roam(
        l: Loaded,
        pose: TheaterPose,
        atS: Float,
    ) {
        stand(CreatureStaging.roamHolder(pose))
        onPath = true
        play(l, ROAM, once = false, fadeS = 0f)
        clips.forEach { it.setTime(atS) }
        logPlace("roam")
    }

    /** Back from wherever he is to where he left his loop, gliding, then on along it. */
    private fun returnToPath(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        play(l, GLIDE, once = false, fadeS = CreatureConfig.CLIP_FADE_S)
        await(moveTo(CreatureStaging.onPath(pose, l.info.roam.at(roamLeftS)), CreatureConfig.RETURN_S, EaseType.EASE_INOUT), CreatureConfig.RETURN_S, MOVE_ANIMATION)
        roam(l, pose, roamLeftS)
    }

    /** Glides in beside the user (or appears there, when he wasn't in the room), breathes fire at their eyes, and hovers there. */
    private fun breathe(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        val spot = CreatureStaging.breath(pose, l.info.breath)
        voice?.once(sound(l, SoundConfigCore.ROAR))
        if (inRoom) {
            leavePath(l, pose)
            play(l, GLIDE, once = false, fadeS = 0f)
            await(moveTo(spot, CreatureConfig.APPROACH_S, EaseType.EASE_INOUT), CreatureConfig.APPROACH_S, MOVE_ANIMATION)
        } else {
            stand(spot)
        }
        logPlace("breath")
        play(l, BREATH, once = true, fadeS = CreatureConfig.BREATH_FADE_S)
        aimFire(l.info.breath.aim)
        val flame = scope.launch { burn(l.info.breath, FireWindow.STREAM) }
        try {
            awaitClip(l)
        } finally {
            flame.cancel()
            setFire(false)
        }
        play(l, HOVER, once = false, fadeS = CreatureConfig.HOVER_FADE_S)
    }

    /** Tumbles out of the sky where he is: the clip in place, a tween dropping him to the floor; then he lies there. */
    private fun fall(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        leavePath(l, pose)
        val from = here() ?: return@steps
        val timing = l.info.fall
        play(l, FALL, once = true, fadeS = 0f)
        moveTo(CreatureStaging.landing(from, timing), timing.impactS - timing.dropStartS, EaseType.EASE_IN, delayS = timing.dropStartS)
        val thud = scope.launch { thudAt(l, timing.impactS) }
        try {
            awaitClip(l)
        } finally {
            thud.cancel()
        }
        logPlace("fall")
        play(l, DOWN, once = false, fadeS = CreatureConfig.DOWN_FADE_S)
    }

    /**
     * Leaves his loop where he is: the holder takes his place on the path, for the clips played in place. The next clip
     * starts without a crossfade, since `roam` carries him from the window's floor point. False when he wasn't on it.
     */
    private fun leavePath(
        l: Loaded,
        pose: TheaterPose,
    ): Boolean {
        if (!onPath) return false
        val loop = l.info.roam.seconds
        roamLeftS = clips.firstOrNull()?.takeIf { it.valid }?.getTime()?.let { ((it % loop) + loop) % loop } ?: 0f
        stand(CreatureStaging.onPath(pose, l.info.roam.at(roamLeftS)))
        return true
    }

    /** Runs [body] as the current sequence. */
    private fun steps(body: suspend () -> Unit) {
        sequence = scope.launch { body() }
    }

    /** Plays [name] on every skinned mesh; [once] plays a looping clip one time, holding its last pose. */
    private fun play(
        l: Loaded,
        name: String,
        once: Boolean,
        fadeS: Float,
    ) {
        staleClips.filter { it.valid }.forEach { it.close() }
        staleOnceCopies.forEach { it.close() }
        staleClips = clips
        staleOnceCopies = onceCopies
        val config = AnimationPlayConfig(fadeS, AnimationTransitionMode.CROSSFADE)
        val copies = mutableListOf<AnimationResource>()
        clips =
            l.meshes.zip(l.clips.getValue(name)).map { (mesh, resource) ->
                mesh.playAnimation(if (once) resource.repeat(0).also { copies += it } else resource, config)
            }
        onceCopies = copies
        clip = name
        voice?.loop(sound(l, SoundConfigCore.WINGS), ObjectSoundPlan.wings(name))
        if (state.frozen) clips.forEach { it.pause() }
        CyLog.evt("creature_clip", "clip" to name, "once" to once, "fade_s" to fadeS, "frozen" to state.frozen)
    }

    /** Moves and turns the holder to [to] over [seconds] (after [delayS]), with PICO tweens in the room root's frame. */
    private fun moveTo(
        to: CreaturePlace,
        seconds: Float,
        ease: EaseType,
        delayS: Float = 0f,
    ): AnimationPlaybackController? {
        val transform = transformOf(holder)
        val position =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = MOVE_ANIMATION,
                    bindTarget = AnimationBindTarget.bindPosition(),
                    from = transform.position,
                    to = rootPosition(to.position),
                    duration = seconds,
                    delay = delayS,
                    easeType = ease,
                ),
            )
        val turn =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = TURN_ANIMATION,
                    bindTarget = AnimationBindTarget.bindRotation(),
                    from = transform.quaternion,
                    to = root.convertRotationFrom(EulerAngles(0f, to.yawDeg, 0f).toQuat(), null),
                    duration = seconds,
                    delay = delayS,
                    easeType = ease,
                ),
            )
        val both = AnimationResource.group(listOf(position, turn))
        val controller = holder.playAnimation(both)
        if (state.frozen) controller.pause()
        move = controller
        moveResources = listOf(both, position, turn)
        return controller
    }

    private fun stopMove() {
        move?.takeIf { it.valid }?.let {
            it.stop()
            it.close()
        }
        move = null
        moveResources.forEach { it.close() }
        moveResources = emptyList()
    }

    /** Waits for [controller] to finish; a frozen one waits with it. One that never reports its end stops waiting [limitS] (unfrozen) later. */
    private suspend fun await(
        controller: AnimationPlaybackController?,
        limitS: Float,
        name: String,
    ) {
        var waitedMs = 0L
        val limitMs = (limitS * 1000).toLong() + CreatureConfig.END_GRACE_MS
        while (controller != null && controller.valid && !controller.isComplete()) {
            if (waitedMs >= limitMs) {
                CyLog.evt("creature_wait_timeout", "what" to name, "limit_ms" to limitMs, "time_s" to controller.getTime())
                return
            }
            delay(CreatureConfig.POLL_MS)
            if (!state.frozen) waitedMs += CreatureConfig.POLL_MS
        }
    }

    /** Waits for the clip playing once to end (its length from `<model>.json`). */
    private suspend fun awaitClip(l: Loaded) {
        val name = clip ?: return
        await(clips.firstOrNull(), l.info.clip(name)?.seconds ?: 0f, name)
    }

    private fun freeze(on: Boolean) {
        val all = clips + listOfNotNull(move)
        all.filter { it.valid }.forEach { if (on) it.pause() else it.resume() }
        voice?.pause(on)
        fireVoice?.pause(on)
        CyLog.evt("creature_frozen", "on" to on, "act" to shown.name.lowercase(), "clip" to clip)
    }

    /** Puts the holder in the room (if it isn't) at [place], still and off his loop. Arriving, he fades in. */
    private fun stand(place: CreaturePlace) {
        stopMove()
        onPath = false
        place(place)
        if (!inRoom) {
            setOpacity(0f)
            root.addChild(holder)
            root.addChild(voiceEntity)
            inRoom = true
            fadeIn()
            startFollow()
        }
    }

    /** From where he is to clear over APPEAR_FADE_MS, his flight going on meanwhile; then he leaves the room. */
    private fun leave() {
        fade?.cancel()
        leaving?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 1f
        CyLog.evt("creature_leave", "fade_ms" to CreatureConfig.APPEAR_FADE_MS)
        leaving =
            scope.launch {
                val steps = (CreatureConfig.APPEAR_FADE_MS / CreatureConfig.APPEAR_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(CreatureConfig.APPEAR_STEP_MS)
                    setOpacity(from * (1f - step / steps.toFloat()))
                }
                leaving = null
                leaveRoom()
            }
    }

    /** From clear to solid over APPEAR_FADE_MS, as PropRenderer fades a prop in. */
    private fun fadeIn() {
        fade?.cancel()
        CyLog.evt("creature_appear", "act" to shown.name.lowercase(), "fade_ms" to CreatureConfig.APPEAR_FADE_MS)
        fade =
            scope.launch {
                val steps = (CreatureConfig.APPEAR_FADE_MS / CreatureConfig.APPEAR_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(CreatureConfig.APPEAR_STEP_MS)
                    setOpacity(step / steps.toFloat())
                }
            }
    }

    private fun setOpacity(opacity: Float) {
        holder.components.get<OpacityControllerComponent>()?.opacity = opacity
    }

    private fun place(place: CreaturePlace) {
        val transform = transformOf(holder)
        transform.position = rootPosition(place.position)
        transform.quaternion = root.convertRotationFrom(EulerAngles(0f, place.yawDeg, 0f).toQuat(), null)
    }

    private fun leaveRoom() {
        fade?.cancel()
        fade = null
        leaving?.cancel()
        leaving = null
        setFire(false)
        stopMove()
        (clips + staleClips).filter { it.valid }.forEach { it.close() }
        (onceCopies + staleOnceCopies).forEach { it.close() }
        clips = emptyList()
        staleClips = emptyList()
        onceCopies = emptyList()
        staleOnceCopies = emptyList()
        clip = null
        loaded?.let { voice?.loop(sound(it, SoundConfigCore.WINGS), false) }
        follow?.cancel()
        follow = null
        if (inRoom) {
            root.removeChild(holder)
            root.removeChild(voiceEntity)
        }
        inRoom = false
        onPath = false
        shown = CreatureAct.NONE
    }

    /** Where the holder stands now, in Stage meters (it carries him only off his loop). */
    private fun here(): CreaturePlace? {
        if (!inRoom) return null
        val transform = transformOf(holder)
        val p = root.convertPositionTo(transform.position, null)
        val yaw = root.convertRotationTo(transform.quaternion, null).toEulerAngles().yaw
        return CreaturePlace(Vec3(p.x, p.y, p.z), yaw)
    }

    /** The Stage's meters in the room root's frame: the root sits apart from the Stage's origin (PropHost.Room). */
    private fun rootPosition(p: Vec3): Vector3 = root.convertPositionFrom(Vector3(p.x, p.y, p.z), null)

    private fun logPlace(at: String) {
        val p = here() ?: return
        CyLog.evt("creature_place", "at" to at, "position" to "%.3f,%.3f,%.3f".format(p.position.x, p.position.y, p.position.z), "yaw" to "%.1f".format(p.yawDeg))
    }

    private fun transformOf(entity: Entity): TransformComponent =
        entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private companion object {
        const val HOLDER_NAME = "creature_holder"
        const val VOICE_NAME = "creature_voice"
        const val VOICE_FIRE_NAME = "creature_voice_fire"
        const val MOVE_ANIMATION = "creature_move"
        const val TURN_ANIMATION = "creature_turn"
        const val ROAM = "roam"
        const val HOVER = "hover"
        const val GLIDE = "glide"
        const val BREATH = "breath"
        const val FALL = "fall"
        const val DOWN = "down"
    }
}
