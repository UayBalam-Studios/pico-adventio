package com.uaybalam.adventio.core.props

/** A position in SpatialView meters: +x right, +y up, +z toward the viewer (D-22). */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
    }
}
