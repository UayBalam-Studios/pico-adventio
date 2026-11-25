package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The ballista mini-game's pieces (2026-11-23), pure. Positions are in the range frame (BallistaConfigCore): origin on
 * the floor under the pivot, x to the player's right, y up, z back toward the player; downrange is −z.
 */

/**
 * Where the groove points: [yawDeg] turns it toward the player's right (+x), [pitchDeg] up. Level and straight is −z. The
 * carriage node turns by −yaw about +y (a turn about +y carries −z toward −x), then the groove tips by pitch about x.
 */
data class Aim(val yawDeg: Float, val pitchDeg: Float) {
    val direction: Vec3 get() = turn(Vec3(0f, 0f, -1f))

    /** [v], given in the carriage's own frame (x right, y up, −z along the groove), in the range frame. */
    fun turn(v: Vec3): Vec3 {
        val p = rad(pitchDeg)
        val w = rad(yawDeg)
        val y1 = v.y * cos(p) - v.z * sin(p)
        val z1 = v.y * sin(p) + v.z * cos(p)
        return Vec3(v.x * cos(w) - z1 * sin(w), y1, v.x * sin(w) + z1 * cos(w))
    }

    fun clamped(): Aim =
        Aim(
            yawDeg.coerceIn(-BallistaConfigCore.YAW_LIMIT_DEG, BallistaConfigCore.YAW_LIMIT_DEG),
            pitchDeg.coerceIn(BallistaConfigCore.PITCH_MIN_DEG, BallistaConfigCore.PITCH_MAX_DEG),
        )

    val withinLimits: Boolean get() = this == clamped()

    companion object {
        val REST = Aim(0f, BallistaConfigCore.PITCH_REST_DEG)
    }
}

/** Swinging the carriage by its handles, like a tiller (the human's pick, 2026-11-23). */
object Tiller {
    /**
     * The aim after a handle moved [dxM] to the player's right and [dyM] up (meters): a lever of HANDLE_BACK_M turns by
     * the hand's travel over its length. Inverted, the muzzle swings against the hand, as a real tiller does.
     */
    fun swing(
        aim: Aim,
        dxM: Float,
        dyM: Float,
        rig: BallistaRig = BallistaRig.DEFAULT,
    ): Aim {
        val sign = if (BallistaConfigCore.TILLER_INVERTED) -1f else 1f
        val gain = BallistaConfigCore.TILLER_GAIN / rig.handleBackM
        return Aim(aim.yawDeg + sign * deg(dxM * gain), aim.pitchDeg + sign * deg(dyM * gain)).clamped()
    }
}

/**
 * The windlass: a one-way ratchet that clicks every 1/CLICKS_PER_TURN of a turn and locks cocked at TURNS_TO_COCK turns.
 * Firing lets it go back to the start.
 */
data class Crank(val turns: Float = 0f) {
    val cocked: Boolean get() = turns >= BallistaConfigCore.TURNS_TO_COCK
    val clicks: Int get() = floor(turns * BallistaConfigCore.CLICKS_PER_TURN + CLICK_EPSILON).toInt()

    /** How far the string is drawn: 0 at rest, 1 cocked (the nock from nock_relaxed to nock_cocked). */
    val draw: Float get() = (turns / BallistaConfigCore.TURNS_TO_COCK).coerceIn(0f, 1f)

    /** Turned on by [byTurns] (only forward: it's a ratchet), up to cocked. */
    fun wind(byTurns: Float): Crank = if (byTurns <= 0f) this else Crank((turns + byTurns).coerceAtMost(BallistaConfigCore.TURNS_TO_COCK))

    private companion object {
        /** Float sums land a hair under a whole click; this keeps 2.0 turns at 24 clicks. */
        const val CLICK_EPSILON = 1e-4f
    }
}

/**
 * The ballista's rig: its hinge's height, the groove's mouth in the groove's own frame (x right, y up, −z along the
 * groove), and the handles' arm. The app reads it from ballista.json ([BallistaInfo.rig]); [DEFAULT] holds the config's
 * copy of the same figures.
 */
data class BallistaRig(val pivotHeightM: Float, val muzzle: Vec3, val handleBackM: Float) {
    val pivot: Vec3 get() = Vec3(0f, pivotHeightM, 0f)

    fun muzzleAt(aim: Aim): Vec3 = pivot + aim.turn(muzzle)

    companion object {
        val DEFAULT =
            BallistaRig(
                BallistaConfigCore.PIVOT_HEIGHT_M,
                Vec3(0f, BallistaConfigCore.MUZZLE_UP_M, -BallistaConfigCore.MUZZLE_FORWARD_M),
                BallistaConfigCore.HANDLE_BACK_M,
            )
    }
}

/**
 * `minigame/ballista.json`, written by tools/blender/build_ballista.py with `minigame/ballista.glb`: in glTF's frame
 * (+y up, the muzzle toward −z, +x to the player's right), meters. [carriage] points are from the hinge (the carriage
 * node's origin) at rest, the groove tilted [restPitchDeg]; [grips] from the windlass's axle; [rearSupport] is where the
 * rear support scales from (on the base beams) and how tall it stands at rest; [footprint] is its floor outline.
 */
@Serializable
data class BallistaInfo(
    val scale: Float,
    val hingeHeightM: Float,
    val restPitchDeg: Float,
    val muzzleGroove: List<Float>,
    val handleBackM: Float,
    val carriage: Map<String, List<Float>>,
    val grips: Map<String, List<Float>>,
    val rearSupport: BallistaRearSupport,
    val boltLengthM: Float,
    val nodes: BallistaNodes,
    val footprint: BallistaFootprint? = null,
) {
    val rig: BallistaRig get() = BallistaRig(hingeHeightM, vec(muzzleGroove), handleBackM)

    /** A carriage point by name (`muzzle`, `nock_relaxed`, `nock_cocked`, `arm_tip_L`, `arm_tip_R`, `trigger`, `rear_rest`, `windlass`, `drum`). */
    fun point(name: String): Vec3? = carriage[name]?.let(::vec)

    fun grip(name: String): Vec3? = grips[name]?.let(::vec)

    private fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
}

@Serializable
data class BallistaRearSupport(val origin: List<Float>, val restHeightM: Float)

/** The glTF node names the app moves: the turntable, the carriage, the windlass and the drum, the rear support, the levers. */
@Serializable
data class BallistaNodes(val yaw: String, val pitch: String, val windlass: String, val drum: String, val rearSupport: String, val levers: List<String>)

/**
 * The ballista's floor outline (2026-11-23): every vertex seen from above, the carriage tipped through [pitchDeg] (from,
 * to) and the levers turned a whole turn, as one convex hull of (x, z) [points] at yaw 0. The turntable swings it about
 * the origin.
 */
@Serializable
data class BallistaFootprint(val pitchDeg: List<Float>, val points: List<List<Float>>)

object BallistaCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): BallistaInfo = json.decodeFromString(BallistaInfo.serializer(), text)
}

/**
 * A bolt in flight: one leg of it, from [start] at [legAtS] with [velocity], under gravity. A chest hit starts a second,
 * [spent] leg (the glance), which hits nothing. [firedAtS] counts its life. [nearestHeadM] is how close it has passed to
 * his head sphere's surface so far (a miss reports it).
 */
data class Bolt(
    val id: Int,
    val start: Vec3,
    val velocity: Vec3,
    val legAtS: Float,
    val firedAtS: Float,
    val spent: Boolean = false,
    val nearestHeadM: Float = Float.POSITIVE_INFINITY,
) {
    fun at(timeS: Float): Vec3 = Flight.at(start, velocity, timeS - legAtS)

    fun velocityAt(timeS: Float): Vec3 = Flight.velocityAt(velocity, timeS - legAtS)
}

/** The trigger lever's swing when the ballista fires (TRIGGER_PULL_*): pulled back quickly, then let go to settle. */
object TriggerPull {
    /** How far back it stands, in degrees, [sinceS] seconds after the shot; 0 at rest (and before it, or long after). */
    fun angleDeg(sinceS: Float): Float {
        val pull = BallistaConfigCore.TRIGGER_PULL_S
        val back = BallistaConfigCore.TRIGGER_RETURN_S
        return when {
            sinceS <= 0f || sinceS >= pull + back -> 0f
            sinceS < pull -> BallistaConfigCore.TRIGGER_PULL_DEG * sinceS / pull
            else -> {
                val u = (sinceS - pull) / back
                BallistaConfigCore.TRIGGER_PULL_DEG * (1f - u * u * (3f - 2f * u))
            }
        }
    }
}

object Flight {
    /** Where a bolt leaving [start] with [velocity] is [t] seconds later. */
    fun at(
        start: Vec3,
        velocity: Vec3,
        t: Float,
    ): Vec3 = Vec3(start.x + velocity.x * t, start.y + velocity.y * t - 0.5f * BallistaConfigCore.GRAVITY_MPS2 * t * t, start.z + velocity.z * t)

    /** Which way a bolt leaving with [velocity] flies [t] seconds later. */
    fun velocityAt(
        velocity: Vec3,
        t: Float,
    ): Vec3 = Vec3(velocity.x, velocity.y - BallistaConfigCore.GRAVITY_MPS2 * t, velocity.z)

    /** When a bolt leaving [start] (above the floor) with [velocity] comes down to the floor. */
    fun landS(
        start: Vec3,
        velocity: Vec3,
    ): Float {
        val g = BallistaConfigCore.GRAVITY_MPS2
        return (velocity.y + sqrt(velocity.y * velocity.y + 2f * g * start.y.coerceAtLeast(0f))) / g
    }

    /**
     * The low launch angle (degrees up) that carries a bolt of [speed] over [across] meters of floor and [up] meters of
     * height, or null when it can't reach.
     */
    fun pitchFor(
        across: Float,
        up: Float,
        speed: Float = BallistaConfigCore.BOLT_SPEED_MPS,
    ): Float? {
        val g = BallistaConfigCore.GRAVITY_MPS2
        val v2 = speed * speed
        val disc = v2 * v2 - g * (g * across * across + 2f * up * v2)
        if (disc < 0f || across <= 0f) return null
        return deg(atan((v2 - sqrt(disc)) / (g * across)))
    }

    /**
     * The turn (x, y, z, w) that points a bolt's +z along [dir] with its +y (its top vane) kept upright: a yaw, then a
     * pitch, and no roll. A loaded bolt's top vane then stands up out of the groove, and one in flight never spins as
     * its course bends. (CreatureStaging.fireTurn, the shortest turn from +z, rolls anything aimed back along −z upside
     * down.)
     */
    fun upright(dir: Vec3): List<Float> {
        val length = sqrt(dir.dot(dir))
        if (length < 1e-6f) return listOf(0f, 0f, 0f, 1f)
        val d = dir * (1f / length)
        val yaw = atan2(d.x, d.z)
        // A turn about +x tips +z down, so the pitch up is a negative one.
        val pitch = -asin(d.y.coerceIn(-1f, 1f))
        val cy = cos(yaw / 2f)
        val sy = sin(yaw / 2f)
        val cp = cos(pitch / 2f)
        val sp = sin(pitch / 2f)
        // The yaw's turn (0, sy, 0, cy) times the pitch's (sp, 0, 0, cp): the pitch applies first.
        return listOf(cy * sp, sy * cp, -sy * sp, cy * cp)
    }

    /** Where a segment from [a] to [b] passes closest to [center]. */
    fun closest(
        a: Vec3,
        b: Vec3,
        center: Vec3,
    ): Vec3 {
        val ab = b - a
        val len2 = ab.dot(ab)
        val u = if (len2 < 1e-12f) 0f else ((center - a).dot(ab) / len2).coerceIn(0f, 1f)
        return a + ab * u
    }
}

/**
 * Where the game stands in the room: the range frame in Stage meters ([origin] on the floor under the pivot, its [right]
 * and [back] axes) and the player's [eye] in the range frame. [head] says whether the eye is the headset's ("hmd") or the
 * fallback's ("origin").
 */
data class RangePlacement(val origin: Vec3, val right: Vec3, val back: Vec3, val eye: Vec3, val head: String) {
    fun toStage(p: Vec3): Vec3 = Vec3(origin.x + right.x * p.x + back.x * p.z, origin.y + p.y, origin.z + right.z * p.x + back.z * p.z)

    /** A range-frame yaw (0 faces +z, the player) as a Stage yaw. */
    fun yawToStage(yawDeg: Float): Float = CreatureStaging.normalizedYaw(yawDeg + CreatureStaging.yawOf(back))
}

object BallistaStaging {
    const val HEAD_HMD = "hmd"
    const val HEAD_ORIGIN = "origin"

    /** Rukul's spots, left to right. */
    const val LEFT = 0
    const val MIDDLE = 1
    const val RIGHT = 2
    const val SPOTS = 3

    /**
     * The ballista on the floor AHEAD_M ahead of the player's [head] (Stage meters; null: the Stage's origin at the window's
     * height), its range pointing at where the [window] stood. Too close to the window, along the window's facing instead.
     */
    fun place(
        window: TheaterPose,
        head: Vec3?,
    ): RangePlacement {
        val eye = head ?: Vec3(0f, BallistaConfigCore.FALLBACK_EYE_HEIGHT_M, 0f)
        val toWindow = Vec3(window.center.x - eye.x, 0f, window.center.z - eye.z)
        val distance = toWindow.length()
        val downrange =
            if (distance >= BallistaConfigCore.MIN_WINDOW_DISTANCE_M) toWindow * (1f / distance) else Vec3(-window.facing.x, 0f, -window.facing.z).normalizedOr(Vec3(0f, 0f, -1f))
        val back = downrange * -1f
        val right = Vec3(-downrange.z, 0f, downrange.x)
        val origin = Vec3(eye.x + downrange.x * BallistaConfigCore.AHEAD_M, 0f, eye.z + downrange.z * BallistaConfigCore.AHEAD_M)
        return RangePlacement(origin, right, back, Vec3(0f, eye.y, BallistaConfigCore.AHEAD_M), if (head != null) HEAD_HMD else HEAD_ORIGIN)
    }

    /** Spot [index]'s place for Rukul's pivot, in the range frame: SPOT_DISTANCE_M from the pivot, the middle one higher. */
    fun spot(index: Int): Vec3 {
        val azimuth = rad((index - MIDDLE) * BallistaConfigCore.SPOT_AZIMUTH_DEG)
        val height = BallistaConfigCore.SPOT_HEIGHT_M + if (index == MIDDLE) BallistaConfigCore.MIDDLE_LIFT_M else 0f
        return Vec3(BallistaConfigCore.SPOT_DISTANCE_M * sin(azimuth), height, -BallistaConfigCore.SPOT_DISTANCE_M * cos(azimuth))
    }

    /** The yaw that turns [from] to face [eye] across the floor. */
    fun facing(
        from: Vec3,
        eye: Vec3,
    ): Float = CreatureStaging.yawOf(Vec3(eye.x - from.x, 0f, eye.z - from.z))

    /** The bolt rack's middle on the floor (RACK_X_M, RACK_Z_M), clear of the ballista's swing. */
    val rack: Vec3 = Vec3(BallistaConfigCore.RACK_X_M, 0f, BallistaConfigCore.RACK_Z_M)

    /** The rack's yaw, its front (+z) toward the player's [eye]. */
    fun rackYawDeg(eye: Vec3): Float = facing(rack, eye)

    /**
     * The turn (x, y, z, w) of a fireball's burst at [at] (2026-11-24): its scene blooms in a cone along +z, which points
     * from the player's [eye] through [at], so the flames spread out around their view and away from it, never into it.
     */
    fun burstTurn(
        eye: Vec3,
        at: Vec3,
    ): List<Float> = Flight.upright(at - eye)

    fun spotName(index: Int): String =
        when (index) {
            LEFT -> "left"
            MIDDLE -> "middle"
            RIGHT -> "right"
            else -> "spot$index"
        }
}

// ---- vector arithmetic for the range frame ----

internal operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

internal operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

internal operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)

internal fun Vec3.dot(o: Vec3) = x * o.x + y * o.y + z * o.z

internal fun Vec3.length() = sqrt(dot(this))

internal fun Vec3.normalizedOr(fallback: Vec3): Vec3 = length().let { if (it < 1e-6f) fallback else this * (1f / it) }

internal fun lerp(
    a: Vec3,
    b: Vec3,
    u: Float,
): Vec3 = a + (b - a) * u

internal fun rad(deg: Float): Float = Math.toRadians(deg.toDouble()).toFloat()

internal fun deg(rad: Float): Float = Math.toDegrees(rad.toDouble()).toFloat()

/** Yaw from −z toward +x, as [Aim] counts it. */
internal fun aimYawOf(d: Vec3): Float = deg(atan2(d.x, -d.z))
