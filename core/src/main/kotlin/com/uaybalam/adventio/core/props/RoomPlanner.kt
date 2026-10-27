package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomAnchor
import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.config.RoomLayout
import com.uaybalam.adventio.core.config.RoomOffset
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Where the theater window stands in the room, in Stage meters: its [center], and its [right] axis and [facing] (toward
 * the user), both flat on the floor and of unit length. [source] is `window` when measured, `fallback` (with its
 * [reason]) when the measurement couldn't be right.
 */
data class TheaterPose(
    val center: Vec3,
    val right: Vec3,
    val facing: Vec3,
    val source: String,
    val reason: String? = null,
)

/**
 * Room placement (branch room-stage-props, 2026-10-26), pure: a story's props on the real floor around the user, in
 * Stage meters (+y up from the floor, the user at the origin when the Stage opened, facing −Z). Each window slot keeps
 * its role through a [RoomLayout]. A prop is sized by its height alone (heightDp × heightScaleM; nothing bounds it in
 * the room), turns to face the user and then by its own yawDeg, and is pushed out to keep
 * [RoomConfigCore.USER_CLEARANCE_M] from the user. The placements' positions are in Stage meters.
 */
object RoomPlanner {
    const val SOURCE_WINDOW = "window"
    const val SOURCE_FALLBACK = "fallback"

    /**
     * The window's pose from its center and the points 1 m along its +x and +z axes, all in Stage meters. A pose that
     * can't be right falls back to [fallbackPose], with the reason: `nan`, `scale` (the axes don't come back 1 m long),
     * `tilt` (the window is rolled on its side), `mirrored`, `distance`, `height` or `facing` (it faces away from [user]).
     */
    fun theaterPose(
        center: Vec3,
        plusX: Vec3,
        plusZ: Vec3,
        user: Vec3 = Vec3.ZERO,
    ): TheaterPose {
        if (!center.isFinite() || !plusX.isFinite() || !plusZ.isFinite()) return fallbackPose("nan")
        val rightRaw = plusX - center
        val forwardRaw = plusZ - center
        val axis = RoomConfigCore.POSE_AXIS_MIN_M..RoomConfigCore.POSE_AXIS_MAX_M
        if (rightRaw.length() !in axis || forwardRaw.length() !in axis) return fallbackPose("scale")
        val flat = Vec3(rightRaw.x, 0f, rightRaw.z)
        if (flat.length() < RoomConfigCore.POSE_MIN_LEVEL * rightRaw.length()) return fallbackPose("tilt")
        val right = flat.normalized()
        // right × up: a window that tilts back still faces the same way on the floor.
        val facing = Vec3(-right.z, 0f, right.x)
        if (facing.dot(forwardRaw) <= 0f) return fallbackPose("mirrored")
        val toUser = Vec3(user.x - center.x, 0f, user.z - center.z)
        val distance = toUser.length()
        if (distance !in RoomConfigCore.POSE_MIN_DISTANCE_M..RoomConfigCore.POSE_MAX_DISTANCE_M) return fallbackPose("distance")
        if (center.y !in RoomConfigCore.POSE_MIN_HEIGHT_M..RoomConfigCore.POSE_MAX_HEIGHT_M) return fallbackPose("height")
        if (facing.dot(toUser) / distance < RoomConfigCore.POSE_MIN_FACING_COS) return fallbackPose("facing")
        return TheaterPose(center, right, facing, SOURCE_WINDOW)
    }

    /** PICO opens a window about 1.75 m ahead of the user, facing them. */
    fun fallbackPose(reason: String): TheaterPose =
        TheaterPose(
            center = Vec3(0f, RoomConfigCore.FALLBACK_HEIGHT_M, -RoomConfigCore.FALLBACK_DISTANCE_M),
            right = Vec3(1f, 0f, 0f),
            facing = Vec3(0f, 0f, 1f),
            source = SOURCE_FALLBACK,
            reason = reason,
        )

    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        pose: TheaterPose,
        layout: RoomLayout,
        heightScaleM: Float,
        user: Vec3 = Vec3.ZERO,
    ): List<PropPlacement> = plan(props, catalog, pose, layout::offset, heightScaleM, user)

    /** As above, with the offsets given per slot; unknown slots and assets are skipped, as in [PropPlanner.plan]. */
    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        pose: TheaterPose,
        offsets: (TheaterSlot) -> RoomOffset,
        heightScaleM: Float,
        user: Vec3 = Vec3.ZERO,
    ): List<PropPlacement> =
        props.mapNotNull { ref ->
            val slot = ref.theaterSlot ?: return@mapNotNull null
            val asset = catalog.asset(ref.asset) ?: return@mapNotNull null
            val offset = offsets(slot)
            val origin =
                when (offset.anchor) {
                    RoomAnchor.THEATER -> floor(pose.center)
                    RoomAnchor.USER -> floor(user)
                }
            val scale = asset.heightDp * heightScaleM / PropPlanner.NOMINAL_HEIGHT_M
            val spot = keepClear(origin + pose.right * offset.rightM + pose.facing * offset.forwardM, asset.halfWidthFrac * scale, user)
            PropPlacement(
                assetId = asset.id,
                slot = slot,
                position = spot,
                yawDeg = normalizedYaw(faceYawDeg(spot, user) + ref.yawDeg),
                scale = scale,
                fit = 1f,
            )
        }

    /** The yaw, in degrees, that turns a prop's front (+z at yaw 0) at [at] toward [target], on the floor. */
    fun faceYawDeg(
        at: Vec3,
        target: Vec3,
    ): Float = Math.toDegrees(atan2((target.x - at.x).toDouble(), (target.z - at.z).toDouble())).toFloat()

    /**
     * Whether the window would draw over part of a placed prop. The window draws over all room content, even nearer
     * content, so a prop mustn't stand between the user and the screen or the console: the window's middle column,
     * [panelHalfWidthM] each side of its center line (treated as reaching the floor). The prop's footprint in front of
     * the window plane is projected from the user onto the plane. Parts behind the plane are hidden by the screen as they
     * should be, and a prop level with or behind the user can't block.
     */
    fun blocksPanels(
        p: PropPlacement,
        asset: PropAsset,
        pose: TheaterPose,
        panelHalfWidthM: Float,
        user: Vec3 = Vec3.ZERO,
    ): Boolean {
        val r = asset.halfWidthFrac * p.scale
        val c = floor(pose.center)
        val lat = (p.position - c).dot(pose.right)
        val depth = (p.position - c).dot(pose.facing)
        val userLat = (floor(user) - c).dot(pose.right)
        val userDepth = (floor(user) - c).dot(pose.facing)
        val near = min(depth + r, userDepth - EPSILON_M)
        val far = max(depth - r, 0f)
        if (near <= far) return false
        val projected = listOf(lat - r, lat + r).flatMap { x -> listOf(far, near).map { d -> userLat + (x - userLat) * userDepth / (userDepth - d) } }
        val limit = panelHalfWidthM + RoomConfigCore.PANEL_MARGIN_M
        return projected.min() < limit && projected.max() > -limit
    }

    /** Moves [spot] straight away from [user] until a prop of footprint radius [r] keeps the user clearance. */
    private fun keepClear(
        spot: Vec3,
        r: Float,
        user: Vec3,
    ): Vec3 {
        val away = spot - floor(user)
        val distance = away.length()
        val needed = RoomConfigCore.USER_CLEARANCE_M + r
        if (distance >= needed) return spot
        val direction = if (distance > EPSILON_M) away * (1f / distance) else Vec3(0f, 0f, -1f)
        return floor(user) + direction * needed
    }

    private fun floor(v: Vec3) = Vec3(v.x, 0f, v.z)

    private fun normalizedYaw(deg: Float): Float {
        val d = deg % FULL_TURN
        return when {
            d > HALF_TURN -> d - FULL_TURN
            d <= -HALF_TURN -> d + FULL_TURN
            else -> d
        }
    }

    private const val EPSILON_M = 0.001f
    private const val HALF_TURN = 180f
    private const val FULL_TURN = 360f
}

private operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

private operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

private operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)

private fun Vec3.dot(o: Vec3) = x * o.x + y * o.y + z * o.z

private fun Vec3.length() = sqrt(dot(this))

private fun Vec3.normalized() = this * (1f / length())

private fun Vec3.isFinite() = x.isFinite() && y.isFinite() && z.isFinite()
