package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The turning page's curl (2026-11-16), a port of Claude Design's prototype (`integrate` and `updateTurn`). At progress
 * p the surface's angle at a point t of the way from the spine to the free edge is π·ease(p) + bend·t^power, where the
 * bend is CURL_BEND·sin(2πp): early in the turn the free edge leads, late it trails, so the leaf curls over the spine
 * and settles. Integrating the angle along the page keeps every segment the same length: the leaf bends but never
 * stretches. Coordinates are the spine's frame, in the unit of [profile]'s width (dp by default): x to the right, z
 * toward the user; a forward turn runs p from 0 (on the right page) to 1 (on the left page), a backward turn from 1 to 0.
 */
object PageCurl {
    /** The prototype's cubic ease-in-out. */
    fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4 * c * c * c else 1 - (-2 * c + 2).pow(3) / 2
    }

    /**
     * The leaf at progress [p]: [segments] + 1 points from the spine to the free edge, as (x, z, angle) triples in [out]
     * (angle from +x toward +z, the front face's normal being (−sin, 0, cos)).
     */
    fun profile(
        p: Float,
        width: Float = BookConfigCore.PAGE_W_DP,
        segments: Int = BookConfigCore.CURL_SEGMENTS,
        out: FloatArray = FloatArray((segments + 1) * 3),
    ): FloatArray {
        require(out.size >= (segments + 1) * 3) { "out holds ${out.size} floats, needs ${(segments + 1) * 3}" }
        val e = ease(p)
        val bend = BookConfigCore.CURL_BEND * sin(2 * PI.toFloat() * p.coerceIn(0f, 1f))
        val ds = width / segments
        fun angle(t: Float): Float = PI.toFloat() * e + bend * t.pow(BookConfigCore.CURL_BEND_POWER)
        var x = 0f
        var z = 0f
        out[0] = 0f
        out[1] = 0f
        out[2] = angle(0f)
        for (i in 1..segments) {
            val mid = angle((i - 0.5f) / segments)
            x += cos(mid) * ds
            z += sin(mid) * ds
            out[i * 3] = x
            out[i * 3 + 1] = z
            out[i * 3 + 2] = angle(i.toFloat() / segments)
        }
        return out
    }
}
