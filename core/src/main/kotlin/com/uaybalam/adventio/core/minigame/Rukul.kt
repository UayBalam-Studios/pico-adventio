package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.creature.CreatureInfo
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.PI
import kotlin.math.sin

/**
 * Rukul in the ballista game (2026-11-23), pure: he hangs at one of three spots, glides only to a neighbouring one, and
 * every so often breathes a fireball at the player from where he is. The game computes where he is every frame, so the
 * bolts hit what the player sees (his rig's joints don't follow his clips, F119).
 */
enum class RukulMove { HOVER, GLIDE, BREATH, FELLED }

/** His clips, as the app's CreatureRenderer names them. */
object RukulClips {
    const val HOVER = "hover"
    const val GLIDE = "glide"
    const val BREATH = "breath"
    const val FALL = "fall"
}

/** His breath's timing and his mouth (rukul.json; [DEFAULT] without it): the fireball leaves at [fireS] into the clip. */
data class RukulTiming(val fireS: Float, val clipS: Float, val mouth: Vec3) {
    companion object {
        val DEFAULT =
            RukulTiming(
                BallistaConfigCore.BREATH_FIRE_S,
                BallistaConfigCore.BREATH_CLIP_S,
                Vec3(BallistaConfigCore.MOUTH_X_M, BallistaConfigCore.MOUTH_Y_M, BallistaConfigCore.MOUTH_Z_M),
            )

        fun of(info: CreatureInfo): RukulTiming =
            RukulTiming(
                fireS = info.breath.fireFullS,
                clipS = info.clip(RukulClips.BREATH)?.seconds ?: BallistaConfigCore.BREATH_CLIP_S,
                mouth = info.breath.mouthAtFireM.let { Vec3(it[0], it[1], it[2]) },
            )
    }
}

enum class HitPart { HEAD, CHEST }

data class HitSphere(val part: HitPart, val center: Vec3, val radius: Float)

/**
 * His hit spheres in his own frame (x right, y up, z the way he faces) from his pivot, for a clip at a time. Phase 3
 * bakes them per clip from his rig; [DEFAULT] holds the config's.
 */
data class HitTrack(val head: Vec3, val headRadius: Float, val chest: Vec3, val chestRadius: Float) {
    /** The spheres where [pose] puts him. The head is tested first: a bolt through both hit his head. */
    fun spheres(pose: RukulPose): List<HitSphere> =
        listOf(
            HitSphere(HitPart.HEAD, pose.position + CreatureStaging.turn(head, pose.yawDeg), headRadius),
            HitSphere(HitPart.CHEST, pose.position + CreatureStaging.turn(chest, pose.yawDeg), chestRadius),
        )

    companion object {
        val DEFAULT =
            HitTrack(
                Vec3(BallistaConfigCore.HEAD_X_M, BallistaConfigCore.HEAD_Y_M, BallistaConfigCore.HEAD_Z_M),
                BallistaConfigCore.HEAD_RADIUS_M,
                Vec3(BallistaConfigCore.CHEST_X_M, BallistaConfigCore.CHEST_Y_M, BallistaConfigCore.CHEST_Z_M),
                BallistaConfigCore.CHEST_RADIUS_M,
            )
    }
}

/** Where he is (range frame, his pivot), which way he faces, and the clip he plays with its time. */
data class RukulPose(val position: Vec3, val yawDeg: Float, val clip: String, val clipS: Float)

/**
 * His state: at [spot] (or gliding there from [from]), doing [move] since [sinceS] (game time). Hovering, he glides on at
 * [moveAtS]; he breathes at [attackAtS], waiting for a glide to end. [fired]: this breath's fireball is out. [felledAt]:
 * where he hung when he was felled. [held] (DBG): he stays and never attacks.
 */
data class Rukul(
    val spot: Int = BallistaStaging.MIDDLE,
    val from: Int = BallistaStaging.MIDDLE,
    val move: RukulMove = RukulMove.HOVER,
    val sinceS: Float = 0f,
    val moveAtS: Float,
    val attackAtS: Float,
    val fired: Boolean = false,
    val felledAt: Vec3? = null,
    val held: Boolean = false,
)

/** A fireball from his mouth to just short of the player's eyes; it always arrives (the human's decision), at [burstAtS]. */
data class Fireball(val id: Int, val from: Vec3, val to: Vec3, val launchedAtS: Float) {
    val burstAtS: Float get() = launchedAtS + BallistaConfigCore.FIREBALL_FLIGHT_S

    fun at(timeS: Float): Vec3 = lerp(from, to, ((timeS - launchedAtS) / BallistaConfigCore.FIREBALL_FLIGHT_S).coerceIn(0f, 1f))
}

object RukulBrain {
    fun start(rng: Rng): Rukul = Rukul(moveAtS = hoverS(rng), attackAtS = attackS(rng))

    /** Where he is at [timeS], facing the player's [eye]: hovering with a bob, gliding along an arc, breathing, or felled. */
    fun pose(
        rukul: Rukul,
        timeS: Float,
        eye: Vec3,
    ): RukulPose {
        val since = (timeS - rukul.sinceS).coerceAtLeast(0f)
        val bob = Vec3(0f, BallistaConfigCore.BOB_M * sin(2f * PI.toFloat() * timeS / BallistaConfigCore.BOB_PERIOD_S), 0f)
        val (position, clip) =
            when (rukul.move) {
                RukulMove.HOVER -> BallistaStaging.spot(rukul.spot) + bob to RukulClips.HOVER
                RukulMove.BREATH -> BallistaStaging.spot(rukul.spot) + bob to RukulClips.BREATH
                RukulMove.GLIDE -> {
                    val u = smoothstep(since / BallistaConfigCore.GLIDE_S)
                    val arc = Vec3(0f, BallistaConfigCore.GLIDE_ARC_M * sin(PI.toFloat() * u), 0f)
                    lerp(BallistaStaging.spot(rukul.from), BallistaStaging.spot(rukul.spot), u) + arc + bob to RukulClips.GLIDE
                }
                RukulMove.FELLED -> (rukul.felledAt ?: BallistaStaging.spot(rukul.spot)) to RukulClips.FALL
            }
        return RukulPose(position, BallistaStaging.facing(position, eye), clip, since)
    }

    /** His mouth at [pose], where a fireball leaves. */
    fun mouth(
        pose: RukulPose,
        timing: RukulTiming,
    ): Vec3 = pose.position + CreatureStaging.turn(timing.mouth, pose.yawDeg)

    fun hoverS(rng: Rng): Float = between(rng, BallistaConfigCore.HOVER_MIN_S, BallistaConfigCore.HOVER_MAX_S)

    fun attackS(rng: Rng): Float = between(rng, BallistaConfigCore.ATTACK_MIN_S, BallistaConfigCore.ATTACK_MAX_S)

    /** A neighbouring spot: from the middle either side, from a side the middle. */
    fun neighbour(
        spot: Int,
        rng: Rng,
    ): Int = if (spot == BallistaStaging.MIDDLE) (if (rng.nextInt(2) == 0) BallistaStaging.LEFT else BallistaStaging.RIGHT) else BallistaStaging.MIDDLE

    private fun between(
        rng: Rng,
        min: Float,
        max: Float,
    ): Float = min + (max - min) * rng.nextDouble().toFloat()

    private fun smoothstep(u: Float): Float {
        val t = u.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
