package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.plus
import com.uaybalam.adventio.core.minigame.times
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import kotlin.math.cos
import kotlin.math.sin

/** The facts a game is posed with: the player's eyes (console frame). */
data class StopWordSetup(val eye: Vec3)

/** A point on the screen's face, from its middle: [x] to the player's right and [y] up the face, meters. */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * Where The Last Word's pieces stand (2026-11-29), in the console frame (StopWordConfigCore): the console at the origin,
 * facing the player, as the gate stands in its yard; the lever's pedestal to its right, turned toward them; the scanner's
 * panel over the screen.
 */
object StopWordStaging {
    /** The console on the floor [aheadM] ahead of the player's [head], as the gate is placed (GateStaging.place). */
    fun place(
        window: TheaterPose,
        head: Vec3?,
        aheadM: Float = StopWordConfigCore.AHEAD_M,
    ): RangePlacement = GateStaging.place(window, head, aheadM)

    /** The pedestal's floor point. */
    fun lever(
        xM: Float = StopWordConfigCore.LEVER_X_M,
        zM: Float = StopWordConfigCore.LEVER_Z_M,
    ): Vec3 = Vec3(xM, 0f, zM)

    /** A point of the lever's model ([p], its own frame) in the console frame. */
    fun fromLever(
        p: Vec3,
        at: Vec3 = lever(),
        yawDeg: Float = StopWordConfigCore.LEVER_YAW_DEG,
    ): Vec3 = at + Quat4.yaw(yawDeg).rotate(p)

    /** The lever's handle, [deg] down from upright (it comes toward the player, +z of its model). */
    fun handle(deg: Float): Vec3 {
        val a = Math.toRadians(deg.toDouble())
        val up = StopWordConfigCore.HANDLE_UP_M
        return Vec3(StopWordConfigCore.AXLE_X_M, StopWordConfigCore.AXLE_Y_M + up * cos(a).toFloat(), StopWordConfigCore.AXLE_Z_M + up * sin(a).toFloat())
    }

    /** The screen's outward normal: leaning back, it faces up and toward the player. */
    val screenNormal: Vec3
        get() {
            val lean = Math.toRadians(StopWordConfigCore.SCREEN_LEAN_DEG.toDouble())
            return Vec3(0f, sin(lean).toFloat(), cos(lean).toFloat())
        }

    /** Up along the screen's face. */
    private val screenUp: Vec3
        get() {
            val lean = Math.toRadians(StopWordConfigCore.SCREEN_LEAN_DEG.toDouble())
            return Vec3(0f, cos(lean).toFloat(), -sin(lean).toFloat())
        }

    val screenMiddle: Vec3 get() = Vec3(0f, StopWordConfigCore.SCREEN_Y_M, StopWordConfigCore.SCREEN_Z_M)

    /** The words' panel: in front of the screen's middle, leaning back with it ([SCREEN_PITCH_DEG] about +x). */
    val wordsPanel: Vec3 get() = screenMiddle + screenNormal * StopWordConfigCore.WORDS_PANEL_OUT_M

    const val SCREEN_PITCH_DEG = -StopWordConfigCore.SCREEN_LEAN_DEG

    /** Where a point of the screen's face is in the console frame. */
    fun onScreen(p: ScreenPoint): Vec3 = screenMiddle + Vec3(1f, 0f, 0f) * p.x + screenUp * p.y

    /** Where the line from the [eye] through [point] meets the screen's plane, or null when [point] isn't in front of it. */
    fun seenOnScreen(
        eye: Vec3,
        point: Vec3,
    ): ScreenPoint? {
        val n = screenNormal
        val m = screenMiddle
        val toEye = (eye.x - m.x) * n.x + (eye.y - m.y) * n.y + (eye.z - m.z) * n.z
        val toPoint = (point.x - m.x) * n.x + (point.y - m.y) * n.y + (point.z - m.z) * n.z
        if (toPoint <= 0f || toPoint >= toEye) return null
        val t = toEye / (toEye - toPoint)
        val at = Vec3(eye.x + (point.x - eye.x) * t, eye.y + (point.y - eye.y) * t, eye.z + (point.z - eye.z) * t)
        val up = screenUp
        return ScreenPoint(at.x - m.x, (at.y - m.y) * up.y + (at.z - m.z) * up.z)
    }

    /** Whether a point seen on the screen's face lies over the words. */
    fun overWords(p: ScreenPoint): Boolean =
        p.x > -StopWordConfigCore.WORDS_HALF_W_M && p.x < StopWordConfigCore.WORDS_HALF_W_M && p.y > StopWordConfigCore.WORDS_BOTTOM_M && p.y < StopWordConfigCore.WORDS_TOP_M
}
