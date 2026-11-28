package com.uaybalam.adventio.core.creature

import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.StoryCreature
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.atBreach
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A story's creature in the room (the human's request, 2026-10-29): Rukul roams around the story's props while it
 * plays, breathes fire at the user on a losing pick in his story's `breatheOn`, falls out of the sky on a safe pick in
 * its `fallOn`, and lies where he fell for the rest of the run. Only in the room: around the window he has no room to
 * fly.
 */
enum class CreatureAct {
    /** Not in the room. */
    NONE,

    /** Flying his loop around the props (the `roam` clip, which carries the path). */
    ROAM,

    /** Flying in beside the user, then breathing fire at their eyes (`glide`, `breath`), then hovering there. */
    BREATH,

    /** Hovering where he is (`hover`): after his fire, through a loss. */
    HOVER,

    /** Falling out of the sky from where he is (`fall`, the app dropping him to the floor), then lying there. */
    FALL,

    /** Lying on the floor (`down`). */
    DOWN,

    /**
     * Moved by a scene's mini-game (2026-11-23): the game says where he flies and what he plays, every frame. Reduce
     * Motion doesn't perch him, since the game isn't played under it.
     */
    DIRECTED,
}

/**
 * What a scene's mini-game did with the creature (2026-11-23; the app's MinigameDirector says): nothing yet, playing
 * him, felled by the player (where he hung), or survived to breathe his fire.
 */
enum class MinigameCreature {
    NONE,
    RUNNING,
    FELLED,
    SURVIVED,
}

object CreatureMoments {
    /**
     * What the creature does in [phase], given the options [chosen] so far in the run: he falls on a safe pick in
     * `fallOn` and stays down for the rest of the run; on a losing pick in `breatheOn` he breathes fire through DANGER
     * and hovers there through LOST. GUARD's catch (2026-11-28) comes at the flip, before any DANGER, so a caught pick
     * leaves him roaming. An abandoned run, or a story without one, has none.
     * The engine records a pick as it enters FLIP, but the pick's moment starts with its outcome, so FLIP still shows
     * what came before it (2026-11-23: a winning pick laid him down at the flip, then replayed his fall).
     *
     * A scene's mini-game ([game], 2026-11-23) moves him while the run waits on it in CHOOSE. Felled, he falls from where
     * the game left him and lies there for the rest of the run, so the win's own fall isn't played again; surviving, he
     * hovers there through the flip, then breathes his fire as a losing pick's creature does.
     *
     * Before the moment he [StoryCreature.arrives] at (2026-11-25), he isn't there: in Rukul's Wrath he arrives in the
     * prelude, so the intro, the gate and a gate loss have none. He stays away from the story's breach (the human's
     * decision, 2026-11-27: from its offer through its loss's results, CreatureConfigCore.AWAY_AT_BREACH),
     * so his flight never crosses the gate, and comes back with the next scene.
     */
    fun act(
        phase: RunPhase,
        chosen: Collection<String>,
        creature: StoryCreature?,
        game: MinigameCreature = MinigameCreature.NONE,
    ): CreatureAct {
        if (creature == null || phase is RunPhase.Abandoned) return CreatureAct.NONE
        if (stage(phase) < arrivalStage(creature.arrives)) return CreatureAct.NONE
        if (CreatureConfigCore.AWAY_AT_BREACH && phase.atBreach) return CreatureAct.NONE
        when (game) {
            MinigameCreature.NONE -> Unit
            MinigameCreature.RUNNING -> if (phase is RunPhase.Choose) return CreatureAct.DIRECTED
            MinigameCreature.FELLED -> return if (phase is RunPhase.Choose) CreatureAct.FALL else CreatureAct.DOWN
            MinigameCreature.SURVIVED -> if (phase is RunPhase.Choose || phase is RunPhase.Flip) return CreatureAct.HOVER
        }
        val before = if (phase is RunPhase.Flip) chosen.filterNot { it == phase.optionId } else chosen
        val idle = if (before.any { it in creature.fallOn }) CreatureAct.DOWN else CreatureAct.ROAM
        return when (phase) {
            is RunPhase.Safe -> if (phase.optionId in creature.fallOn) CreatureAct.FALL else idle
            is RunPhase.Danger -> if (phase.optionId in creature.breatheOn) CreatureAct.BREATH else idle
            is RunPhase.Lost -> if (phase.optionId in creature.breatheOn) CreatureAct.HOVER else idle
            else -> idle
        }
    }

    /** Where [phase] stands in the story: the intro, the gate and a gate loss first, then the prelude, then each scene, then the end. */
    private fun stage(phase: RunPhase): Int =
        when (phase) {
            is RunPhase.Prelude -> PRELUDE_STAGE
            is RunPhase.Epilogue, is RunPhase.Won -> Int.MAX_VALUE
            else -> phase.scene?.let { FIRST_SCENE_STAGE + it } ?: INTRO_STAGE
        }

    /** The stage a creature arriving at moment [arrives] first shows in: `intro`, `prelude`, or scene `s<n>`. */
    fun arrivalStage(arrives: String): Int =
        when (arrives) {
            ClipIds.INTRO -> INTRO_STAGE
            ClipIds.PRELUDE -> PRELUDE_STAGE
            else -> arrives.removePrefix(SCENE_PREFIX).toIntOrNull()?.let { FIRST_SCENE_STAGE + it - 1 } ?: INTRO_STAGE
        }

    private const val INTRO_STAGE = 0
    private const val PRELUDE_STAGE = 1
    private const val FIRST_SCENE_STAGE = 2
    private const val SCENE_PREFIX = "s"
}

/**
 * The creature's state: the [act] the run wants, frozen while the run is [paused], and kept still by [reduceMotion]
 * (D-23): perched instead of flying and breathing fire, lying down instead of falling.
 */
data class CreatureState(val act: CreatureAct = CreatureAct.NONE, val paused: Boolean = false, val reduceMotion: Boolean = false) {
    val shown: CreatureAct
        get() =
            when {
                !reduceMotion || act == CreatureAct.NONE || act == CreatureAct.DIRECTED -> act
                act == CreatureAct.FALL || act == CreatureAct.DOWN -> CreatureAct.DOWN
                else -> CreatureAct.HOVER
            }

    val frozen: Boolean get() = paused || reduceMotion
}

sealed interface CreatureCommand {
    /** Shows [act] from [from]; [still] when Reduce Motion asked for it (perched or lying, never flying). */
    data class Show(val act: CreatureAct, val from: CreatureAct, val still: Boolean) : CreatureCommand

    /** Holds every clip and move where it is; [Unfreeze] goes on. A new act shows frozen when the state is. */
    data object Freeze : CreatureCommand

    data object Unfreeze : CreatureCommand
}

object CreatureControl {
    fun commands(
        from: CreatureState,
        to: CreatureState,
    ): List<CreatureCommand> =
        buildList {
            if (from.shown != to.shown) add(CreatureCommand.Show(to.shown, from.shown, to.reduceMotion))
            if (!from.frozen && to.frozen) add(CreatureCommand.Freeze)
            if (from.frozen && !to.frozen) add(CreatureCommand.Unfreeze)
        }
}

/**
 * `creatures/<model>.json`: the clips' timing and the roam path, as tools/blender/build_rukul.py wrote them. Positions
 * are in the room frame (x right of the screen's center line, y up from the floor, z toward the user); a yaw of 0 faces
 * the user, as the screen does.
 */
@Serializable
data class CreatureInfo(
    val fps: Int,
    val clips: List<CreatureClip>,
    val roam: RoamTrack,
    val fall: CreatureFall,
    val breath: CreatureBreath,
) {
    fun clip(name: String): CreatureClip? = clips.firstOrNull { it.name == name }
}

@Serializable
data class CreatureClip(val name: String, val frames: Int, val seconds: Float, val loop: Boolean)

/** The fall: the clip tumbles him in place; the app drops him to the floor from [dropStartS] to [impactS], where he lies [restingHeightM] up. */
@Serializable
data class CreatureFall(val dropStartS: Float, val impactS: Float, val restingHeightM: Float)

/** The fire breath: when the flame shows, and where his mouth is and which way the flame goes at full fire, in his own frame. */
@Serializable
data class CreatureBreath(
    val fireStartS: Float,
    val fireFullS: Float,
    val fireFadeS: Float,
    val fireGoneS: Float,
    val fireLengthM: Float,
    val mouthAtFireM: List<Float>,
    val aim: List<Float>,
)

/**
 * When a breath's fire burns (2026-11-24). [STREAM], the story's: from fireStartS to fireFadeS, a flame reaching the
 * user's eyes. [FLARE], the mini-game's spit (the human's pick): from fireStartS to FLARE_TAIL_S after fireFullS, when the
 * fireball leaves his mouth, never past the stream's own end.
 */
enum class FireWindow {
    STREAM,
    FLARE,
    ;

    fun endS(breath: CreatureBreath): Float =
        when (this) {
            STREAM -> breath.fireFadeS
            FLARE -> minOf(breath.fireFadeS, breath.fireFullS + CreatureConfigCore.FLARE_TAIL_S)
        }

    /** Whether the fire burns [t] seconds into the breath clip. */
    fun burning(
        breath: CreatureBreath,
        t: Float,
    ): Boolean = burning(breath, t, t)

    /**
     * Whether the fire burned at any time from [from] to [to] seconds into the clip, the last two times it was read: a
     * clip read only now and then (a frame hitch; the emulator in the background draws about a frame a second, F98) can
     * jump right over the flare's half second, which still lights for one reading.
     */
    fun burning(
        breath: CreatureBreath,
        from: Float,
        to: Float,
    ): Boolean = to >= breath.fireStartS && minOf(from, to) < endS(breath)
}

/** One moment of the roam loop: where his pivot is and which way he heads, in the room frame. */
data class RoamSample(val position: Vec3, val yawDeg: Float)

/** The roam loop sampled in time: rows of t, x, y, z and yaw (degrees, unwrapped along the loop). */
@Serializable
data class RoamTrack(val samples: List<List<Float>>) {
    val seconds: Float get() = samples.last()[T]

    /** Where he is [t] seconds into the loop (any t; it wraps), between the two samples around it. */
    fun at(t: Float): RoamSample {
        val loop = seconds
        val time = ((t % loop) + loop) % loop
        val i = samples.indexOfLast { it[T] <= time }.coerceIn(0, samples.size - 2)
        val a = samples[i]
        val b = samples[i + 1]
        val u = ((time - a[T]) / (b[T] - a[T])).coerceIn(0f, 1f)
        fun lerp(k: Int) = a[k] + (b[k] - a[k]) * u
        return RoamSample(Vec3(lerp(X), lerp(Y), lerp(Z)), CreatureStaging.normalizedYaw(lerp(YAW)))
    }

    private companion object {
        const val T = 0
        const val X = 1
        const val Y = 2
        const val Z = 3
        const val YAW = 4
    }
}

object CreatureCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): CreatureInfo = json.decodeFromString(CreatureInfo.serializer(), text)
}

/** Where the creature's holder stands in Stage meters, and its yaw (0 faces +z). */
data class CreaturePlace(val position: Vec3, val yawDeg: Float)

/**
 * Where the creature stands for each act, in Stage meters, from where the theater window stands ([TheaterPose], as
 * RoomSession measured it for the props). The user stands at the Stage's origin, eyes at the window's height (PICO opens
 * a window at eye level).
 */
object CreatureStaging {
    /** How far a window opened above the path's height lifts him (0 to MAX_LIFT_M). */
    fun lift(pose: TheaterPose): Float = (pose.center.y - CreatureConfigCore.PATH_WINDOW_HEIGHT_M).coerceIn(0f, CreatureConfigCore.MAX_LIFT_M)

    /** A room-frame point in Stage meters: the window's floor point, its right and facing axes, and the lift. */
    fun toStage(
        pose: TheaterPose,
        point: Vec3,
        lifted: Boolean = true,
    ): Vec3 {
        val up = point.y + if (lifted) lift(pose) else 0f
        return Vec3(
            pose.center.x + pose.right.x * point.x + pose.facing.x * point.z,
            up,
            pose.center.z + pose.right.z * point.x + pose.facing.z * point.z,
        )
    }

    /** The roam clip carries his path from the window's floor point, so its holder stands there, turned like the window. */
    fun roamHolder(pose: TheaterPose): CreaturePlace = CreaturePlace(toStage(pose, Vec3.ZERO), RoomPlanner.yawDeg(pose))

    /** Where he is at [sample] of the roam, for the clips played where he is. */
    fun onPath(
        pose: TheaterPose,
        sample: RoamSample,
    ): CreaturePlace = CreaturePlace(toStage(pose, sample.position), normalizedYaw(RoomPlanner.yawDeg(pose) + sample.yawDeg))

    /**
     * Beside the user, BREATH_SIDE_DEG to their left of the screen, facing them, where the flame reaches their eyes
     * BREATH_REACH_M out from his mouth.
     */
    fun breath(
        pose: TheaterPose,
        breath: CreatureBreath,
        user: Vec3 = Vec3.ZERO,
    ): CreaturePlace {
        val eye = Vec3(user.x, pose.center.y, user.z)
        val toScreen = Vec3(-pose.facing.x, 0f, -pose.facing.z)
        val side = turn(toScreen, CreatureConfigCore.BREATH_SIDE_DEG)
        val yaw = yawOf(Vec3(-side.x, 0f, -side.z))
        val mouth = vec(breath.mouthAtFireM)
        val aim = vec(breath.aim)
        val reach = turn(Vec3(mouth.x + aim.x * CreatureConfigCore.BREATH_REACH_M, mouth.y + aim.y * CreatureConfigCore.BREATH_REACH_M, mouth.z + aim.z * CreatureConfigCore.BREATH_REACH_M), yaw)
        return CreaturePlace(Vec3(eye.x - reach.x, eye.y - reach.y, eye.z - reach.z), yaw)
    }

    /**
     * The turn (x, y, z, w) that points +z along [aim]: the fire effect is made in Spatial Editor shooting along +z, and
     * stands at his mouth turned so it follows his flame (2026-10-30).
     */
    fun fireTurn(aim: List<Float>): List<Float> {
        val length = sqrt(aim[0] * aim[0] + aim[1] * aim[1] + aim[2] * aim[2])
        if (length < 1e-6f) return listOf(0f, 0f, 0f, 1f)
        val (x, y, z) = aim.map { it / length }
        // The axis is +z × aim; straight back, any axis across will do.
        val ax = -y
        val ay = x
        val across = sqrt(ax * ax + ay * ay)
        if (across < 1e-6f) return if (z > 0f) listOf(0f, 0f, 0f, 1f) else listOf(0f, 1f, 0f, 0f)
        val half = acos(z.coerceIn(-1f, 1f)) / 2f
        val s = sin(half) / across
        return listOf(ax * s, ay * s, 0f, cos(half))
    }

    /**
     * The aim, in his own frame, from his mouth at full fire toward [target] (Stage meters) while his holder stands at
     * [place]: the mini-game's flare points where its fireball flies (2026-11-24), not along the story's breath aim.
     */
    fun aimToward(
        place: CreaturePlace,
        breath: CreatureBreath,
        target: Vec3,
    ): List<Float> {
        val mouth = turn(vec(breath.mouthAtFireM), place.yawDeg)
        val toTarget = Vec3(target.x - place.position.x - mouth.x, target.y - place.position.y - mouth.y, target.z - place.position.z - mouth.z)
        val local = turn(toTarget, -place.yawDeg)
        return listOf(local.x, local.y, local.z)
    }

    /** Reduce Motion's perch. */
    fun perch(pose: TheaterPose): CreaturePlace =
        CreaturePlace(
            toStage(pose, Vec3(CreatureConfigCore.PERCH_X_M, CreatureConfigCore.PERCH_Y_M, CreatureConfigCore.PERCH_Z_M)),
            normalizedYaw(RoomPlanner.yawDeg(pose) + CreatureConfigCore.PERCH_YAW_DEG),
        )

    /** Lying on the floor at the down spot (a Resume after his fall), his pivot [fall].restingHeightM up. */
    fun down(
        pose: TheaterPose,
        fall: CreatureFall,
    ): CreaturePlace =
        CreaturePlace(
            toStage(pose, Vec3(CreatureConfigCore.DOWN_X_M, fall.restingHeightM, CreatureConfigCore.DOWN_Z_M), lifted = false),
            normalizedYaw(RoomPlanner.yawDeg(pose) + CreatureConfigCore.DOWN_YAW_DEG),
        )

    /** Where the fall lands him: straight below [from], lying [fall].restingHeightM up. */
    fun landing(
        from: CreaturePlace,
        fall: CreatureFall,
    ): CreaturePlace = CreaturePlace(Vec3(from.position.x, fall.restingHeightM, from.position.z), from.yawDeg)

    /** [v] turned [deg] about +y, as a yaw turns: +z turns toward +x, and a direction turns toward its own left. */
    fun turn(
        v: Vec3,
        deg: Float,
    ): Vec3 {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c)
    }

    /** The yaw that turns +z toward [direction] on the floor. */
    fun yawOf(direction: Vec3): Float = Math.toDegrees(atan2(direction.x.toDouble(), direction.z.toDouble())).toFloat()

    fun normalizedYaw(deg: Float): Float {
        val d = deg % 360f
        return when {
            d > 180f -> d - 360f
            d <= -180f -> d + 360f
            else -> d
        }
    }

    private fun vec(values: List<Float>): Vec3 = Vec3(values[0], values[1], values[2])
}
