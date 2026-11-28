package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.props.Vec3

/**
 * Sight lines on the floor (x, z) for the gate games' HUD tests (2026-11-27): whether something the player can't see
 * through stands between their eyes and a corner of the HUD.
 */
internal object HudSight {
    /** Whether the floor segment [a]–[b] crosses the floor segment [c]–[d]. */
    fun crosses(
        a: Vec3,
        b: Vec3,
        c: Vec3,
        d: Vec3,
    ): Boolean = side(c, d, a) * side(c, d, b) < 0f && side(a, b, c) * side(a, b, d) < 0f

    /** Whether the floor segment [a]–[b] passes within [marginM] of the floor rectangle [x0]..[x1] by [z0]..[z1]. */
    fun passesNear(
        a: Vec3,
        b: Vec3,
        x0: Float,
        x1: Float,
        z0: Float,
        z1: Float,
        marginM: Float,
    ): Boolean =
        (0..STEPS).any { i ->
            val t = i / STEPS.toFloat()
            val x = a.x + (b.x - a.x) * t
            val z = a.z + (b.z - a.z) * t
            x > x0 - marginM && x < x1 + marginM && z > z0 - marginM && z < z1 + marginM
        }

    private fun side(
        p: Vec3,
        q: Vec3,
        r: Vec3,
    ): Float = (q.x - p.x) * (r.z - p.z) - (q.z - p.z) * (r.x - p.x)

    private const val STEPS = 400
}
