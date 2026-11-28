package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.minigame.dot
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.minus
import com.uaybalam.adventio.core.minigame.times
import com.uaybalam.adventio.core.props.Vec3
import kotlin.math.sqrt

/**
 * Where Hold the Gate's pieces stand (2026-11-27), in Gatehouse Lockdown's yard frame (GateStaging places the gate the
 * same way): the hammer at the part it strikes, the unseen ram behind the gate, and the HUD clear of the player's view.
 */
object BreachStaging {
    /**
     * The hammer's turn: its face (+x) striking into the gate (−z), its handle (+y) running back from the head to a grip
     * low, right and nearer the player, as the prototype held it.
     */
    val hammerTurn: Quat4 by lazy {
        val d = unit(Vec3(BreachConfigCore.HAMMER_HANDLE_X, BreachConfigCore.HAMMER_HANDLE_Y, BreachConfigCore.HAMMER_HANDLE_Z))
        val into = Vec3(0f, 0f, -1f)
        val f = unit(into - d * into.dot(d))
        val z = unit(cross(f, d))
        fromBasis(f, d, z)
    }

    /** Where the hammer's grip goes so its face, [headM] from the grip, lands HAMMER_OUT_M in front of [strike]. */
    fun hammerAt(
        strike: Vec3,
        headM: Vec3,
        turn: Quat4 = hammerTurn,
    ): Vec3 {
        val head = turn.rotate(headM)
        return Vec3(strike.x - head.x, strike.y - head.y, strike.z - head.z + BreachConfigCore.HAMMER_OUT_M)
    }

    /** The ram's sound, behind the gate. */
    val ram: Vec3 get() = Vec3(0f, BreachConfigCore.RAM_HEIGHT_M, -BreachConfigCore.RAM_BEHIND_M)

    /**
     * How high on the gate's plane (z = 0) the HUD at [hud] hides things from [eye]: the height its bottom edge (half
     * [halfHeightM] below its middle) is seen at, or null when the HUD isn't between the eye and the gate.
     */
    fun hudShadowTopM(
        eye: Vec3,
        hud: Vec3,
        halfHeightM: Float = BreachConfigCore.HUD_HALF_HEIGHT_M,
    ): Float? {
        if (hud.z <= 0f || hud.z >= eye.z) return null
        val t = eye.z / (eye.z - hud.z)
        return eye.y + (hud.y - halfHeightM - eye.y) * t
    }

    private fun cross(
        a: Vec3,
        b: Vec3,
    ): Vec3 = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

    private fun unit(v: Vec3): Vec3 {
        val l = sqrt(v.dot(v)).coerceAtLeast(MIN_LENGTH)
        return Vec3(v.x / l, v.y / l, v.z / l)
    }

    /** The turn whose columns are the unit axes [x], [y] and [z] (a right-handed basis). */
    private fun fromBasis(
        x: Vec3,
        y: Vec3,
        z: Vec3,
    ): Quat4 {
        val trace = x.x + y.y + z.z
        return when {
            trace > 0f -> {
                val s = sqrt(trace + 1f) * 2f
                Quat4((y.z - z.y) / s, (z.x - x.z) / s, (x.y - y.x) / s, s / 4f)
            }
            x.x > y.y && x.x > z.z -> {
                val s = sqrt(1f + x.x - y.y - z.z) * 2f
                Quat4(s / 4f, (y.x + x.y) / s, (z.x + x.z) / s, (y.z - z.y) / s)
            }
            y.y > z.z -> {
                val s = sqrt(1f + y.y - x.x - z.z) * 2f
                Quat4((y.x + x.y) / s, s / 4f, (z.y + y.z) / s, (z.x - x.z) / s)
            }
            else -> {
                val s = sqrt(1f + z.z - x.x - y.y) * 2f
                Quat4((z.x + x.z) / s, (z.y + y.z) / s, s / 4f, (x.y - y.x) / s)
            }
        }
    }

    private const val MIN_LENGTH = 1e-6f
}
