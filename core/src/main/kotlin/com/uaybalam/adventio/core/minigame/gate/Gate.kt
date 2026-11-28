package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Gatehouse Lockdown's pieces (2026-11-25), pure. Positions are in the yard frame (GateConfigCore): origin on the floor at
 * the gate's middle, x to the player's right, y up, z back toward the player. The gate's own frame is the yard's (it
 * stands at the origin, unturned).
 */

/** The parts the player uses; [key] names each in gate.json's targets and beacons. */
enum class GatePart(val key: String, val label: String) {
    WINDLASS("windlass", "windlass"),
    TOP_BOLT("topBolt", "top_bolt"),
    PAD_UPPER("padU", "pad_upper"),
    CRANK("crank", "crank"),
    PAD_LOWER("padL", "pad_lower"),
    FLOOR_LEFT("floorL", "floor_left"),
    FLOOR_RIGHT("floorR", "floor_right"),
}

/** The six steps, in the order they must be done, and the parts each is done with. A [spin] step is turned by holding. */
enum class GateStep(val label: String, val parts: List<GatePart>, val spin: Boolean = false) {
    WIND("wind", listOf(GatePart.WINDLASS), spin = true),
    TOP_BOLT("top_bolt", listOf(GatePart.TOP_BOLT)),
    PAD_UPPER("pad_upper", listOf(GatePart.PAD_UPPER)),
    CRANK("crank", listOf(GatePart.CRANK), spin = true),
    PAD_LOWER("pad_lower", listOf(GatePart.PAD_LOWER)),
    FLOOR("floor", listOf(GatePart.FLOOR_LEFT, GatePart.FLOOR_RIGHT)),
    ;

    companion object {
        /** The step a part belongs to. */
        fun of(part: GatePart): GateStep = entries.first { part in it.parts }
    }
}

/** The four keys; [node] is the suffix of their glTF nodes (`Key_<node>`). */
enum class KeySymbol(val node: String) {
    SUN("Sun"),
    MOON("Moon"),
    STAR("Star"),
    CROWN("Crown"),
    ;

    val label: String get() = name.lowercase()

    companion object {
        fun parse(text: String): KeySymbol? = entries.firstOrNull { it.label == text.trim().lowercase() }
    }
}

/** Which key opens which padlock: the symbol painted on the lock (the model's art), the Moon above and the Star below. */
object GateKeys {
    val FOR_LOCK = mapOf(GatePart.PAD_UPPER to KeySymbol.MOON, GatePart.PAD_LOWER to KeySymbol.STAR)

    fun of(lock: GatePart): KeySymbol = requireNotNull(FOR_LOCK[lock]) { "$lock has no key" }
}

/**
 * The gate's rig: how far its parts move and where the keyholes are (gate frame, the bodies at rest). The app reads it
 * from gate.json ([GateInfo.rig]); [DEFAULT] holds the config's copy of the same figures.
 */
data class GateRig(
    val leafOpenDeg: Float,
    val haspOpenDeg: Float,
    val boltTurnDeg: Float,
    val topBoltM: Float,
    val drawbarM: Float,
    val floorRaiseM: Float,
    val latchDropM: Float,
    val lockLift: Vec3,
    val floorLiftM: Float,
    val keyFrontM: Float,
    val keyInM: Float,
    val keyOutM: Float,
    val keyLockScale: Float,
    val upperKeyhole: Vec3,
    val lowerKeyhole: Vec3,
    val keyHeightM: Float = GateConfigCore.KEY_HEIGHT_M,
) {
    fun keyhole(lock: GatePart): Vec3 = if (lock == GatePart.PAD_UPPER) upperKeyhole else lowerKeyhole

    companion object {
        val DEFAULT =
            GateRig(
                leafOpenDeg = GateConfigCore.LEAF_OPEN_DEG,
                haspOpenDeg = GateConfigCore.HASP_OPEN_DEG,
                boltTurnDeg = GateConfigCore.BOLT_TURN_DEG,
                topBoltM = GateConfigCore.TOP_BOLT_M,
                drawbarM = GateConfigCore.DRAWBAR_M,
                floorRaiseM = GateConfigCore.FLOOR_RAISE_M,
                latchDropM = GateConfigCore.LATCH_DROP_M,
                lockLift = Vec3(0f, GateConfigCore.LOCK_LIFT_Y_M, GateConfigCore.LOCK_LIFT_Z_M),
                floorLiftM = GateConfigCore.FLOOR_LIFT_M,
                keyFrontM = GateConfigCore.KEY_FRONT_M,
                keyInM = GateConfigCore.KEY_IN_M,
                keyOutM = GateConfigCore.KEY_OUT_M,
                keyLockScale = GateConfigCore.KEY_LOCK_SCALE,
                upperKeyhole = Vec3(GateConfigCore.UPPER_KEYHOLE_X_M, GateConfigCore.UPPER_KEYHOLE_Y_M, GateConfigCore.UPPER_KEYHOLE_Z_M),
                lowerKeyhole = Vec3(GateConfigCore.LOWER_KEYHOLE_X_M, GateConfigCore.LOWER_KEYHOLE_Y_M, GateConfigCore.LOWER_KEYHOLE_Z_M),
            )
    }
}

/**
 * `minigame/gate.json`, written by tools/blender/build_gate.py with `gate.glb`, `windlass.glb` and `gate_keys.glb`: in
 * glTF's frame (+y up, the gate's lock side toward +z, the player's), meters. [keyholes] are in the gate's frame;
 * [beacons] and [targets] in their node's frame, every node at rest (unturned); [floor] is what the models cover on the
 * floor, for the staging's checks.
 */
@Serializable
data class GateInfo(
    val scale: GateScales,
    val files: GateFiles,
    val nodes: GateNodes,
    val travel: GateTravel,
    val keyholes: Map<String, List<Float>>,
    val beacons: Map<String, GateBeacon>,
    val targets: Map<String, GateTarget>,
    val floor: GateFloor,
) {
    val rig: GateRig
        get() =
            GateRig(
                leafOpenDeg = travel.leafOpenDeg,
                haspOpenDeg = travel.haspOpenDeg,
                boltTurnDeg = travel.boltTurnDeg,
                topBoltM = travel.topBoltM,
                drawbarM = travel.drawbarM,
                floorRaiseM = travel.floorRaiseM,
                latchDropM = travel.latchDropM,
                lockLift = vec(travel.lockLiftM),
                floorLiftM = travel.floorLiftM,
                keyFrontM = travel.keyFrontM,
                keyInM = travel.keyInM,
                keyOutM = travel.keyOutM,
                keyLockScale = travel.keyLockScale,
                upperKeyhole = vec(requireNotNull(keyholes[UPPER]) { "no upper keyhole" }),
                lowerKeyhole = vec(requireNotNull(keyholes[LOWER]) { "no lower keyhole" }),
                keyHeightM = keyTarget(KeySymbol.SUN)?.size?.get(1) ?: GateConfigCore.KEY_HEIGHT_M,
            )

    fun beacon(part: GatePart): GateBeacon? = beacons[part.key]

    fun target(part: GatePart): GateTarget? = targets[part.key]

    fun keyTarget(key: KeySymbol): GateTarget? = targets[KEY_TARGET + key.node]

    fun keyNode(key: KeySymbol): String? = nodes.keyNodes[key.node]

    companion object {
        const val UPPER = "upper"
        const val LOWER = "lower"
        const val KEY_TARGET = "key"

        fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
    }
}

@Serializable
data class GateScales(val gate: Float, val windlass: Float, val keys: Float)

@Serializable
data class GateFiles(val gate: String, val windlass: String, val keys: String)

/** The glTF node names the app moves or hangs things on. */
@Serializable
data class GateNodes(
    val gate: String,
    val leafL: String,
    val leafR: String,
    val topBolt: String,
    val drawbar: String,
    val crank: String,
    val haspU: String,
    val haspL: String,
    val lockU: String,
    val lockL: String,
    val bodyU: String,
    val bodyL: String,
    val floorL: String,
    val floorR: String,
    val windlass: String,
    val drum: String,
    val keys: String,
    val keyNodes: Map<String, String>,
) {
    /** Every node the gate's file must have. */
    val gateNodes: List<String> get() = listOf(gate, leafL, leafR, topBolt, drawbar, crank, haspU, haspL, lockU, lockL, bodyU, bodyL, floorL, floorR)
}

@Serializable
data class GateTravel(
    val leafOpenDeg: Float,
    val haspOpenDeg: Float,
    val boltTurnDeg: Float,
    val topBoltM: Float,
    val drawbarM: Float,
    val floorRaiseM: Float,
    val latchDropM: Float,
    val lockLiftM: List<Float>,
    val floorLiftM: Float,
    val keyFrontM: Float,
    val keyInM: Float,
    val keyOutM: Float,
    val keyLockScale: Float,
)

/** A beacon's spot: [at] in [node]'s frame, and the ring's size. */
@Serializable
data class GateBeacon(val node: String, val at: List<Float>, val sizeM: Float)

/** A gesture target: the box ([center], [size]) in [node]'s frame round the meshes it stands for. */
@Serializable
data class GateTarget(val node: String, val center: List<Float>, val size: List<Float>) {
    /** The box grown [grow] times, each side at least [minM]. */
    fun grown(
        grow: Float,
        minM: Float,
    ): Vec3 = Vec3(maxOf(size[0] * grow, minM), maxOf(size[1] * grow, minM), maxOf(size[2] * grow, minM))
}

/** A model's extent on the floor ([xM] and [zM]: from, to) and its height. */
@Serializable
data class GateExtent(val xM: List<Float>, val zM: List<Float>, val heightM: Float)

/** What the models cover: the gate's frame, how far each leaf reaches from its hinge, the hinges, the windlass and its drum. */
@Serializable
data class GateFloor(
    val gate: GateExtent,
    val leafReachM: Map<String, Float>,
    val hingesX: Map<String, Float>,
    val windlass: GateExtent,
    val drum: List<Float>,
)

object GateCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): GateInfo = json.decodeFromString(GateInfo.serializer(), text)
}

/** The facts a game is played with: the player's eyes (yard frame), the gate's rig, and how far in front of the lock the key tray opens. */
data class GateSetup(val eye: Vec3, val rig: GateRig = GateRig.DEFAULT, val trayOutM: Float = GateConfigCore.TRAY_OUT_M)

object GateStaging {
    const val HEAD_HMD = "hmd"
    const val HEAD_ORIGIN = "origin"

    /**
     * The gate on the floor [aheadM] (GATE_AHEAD_M) ahead of the player's [head] (Stage meters; null: the Stage's origin
     * at the window's height), facing them, toward where the [window] stood. Too close to the window, along the window's
     * facing instead. The yard's origin is the gate's floor middle; its back axis points at the player.
     */
    fun place(
        window: TheaterPose,
        head: Vec3?,
        aheadM: Float = GateConfigCore.GATE_AHEAD_M,
    ): RangePlacement {
        val eye = head ?: Vec3(0f, GateConfigCore.FALLBACK_EYE_HEIGHT_M, 0f)
        val toWindow = Vec3(window.center.x - eye.x, 0f, window.center.z - eye.z)
        val distance = sqrt(toWindow.x * toWindow.x + toWindow.z * toWindow.z)
        val ahead =
            if (distance >= GateConfigCore.MIN_WINDOW_DISTANCE_M) {
                Vec3(toWindow.x / distance, 0f, toWindow.z / distance)
            } else {
                val f = Vec3(-window.facing.x, 0f, -window.facing.z)
                val l = sqrt(f.x * f.x + f.z * f.z)
                if (l < MIN_LENGTH) Vec3(0f, 0f, -1f) else Vec3(f.x / l, 0f, f.z / l)
            }
        val back = Vec3(-ahead.x, 0f, -ahead.z)
        val right = Vec3(-ahead.z, 0f, ahead.x)
        val origin = Vec3(eye.x + ahead.x * aheadM, 0f, eye.z + ahead.z * aheadM)
        return RangePlacement(origin, right, back, Vec3(0f, eye.y, aheadM), if (head != null) HEAD_HMD else HEAD_ORIGIN)
    }

    /** The windlass's floor point (WINDLASS_X_M and WINDLASS_Z_M: to the player's left), and its yaw (180: its spokes toward the player). */
    fun windlass(
        xM: Float = GateConfigCore.WINDLASS_X_M,
        zM: Float = GateConfigCore.WINDLASS_Z_M,
    ): Vec3 = Vec3(xM, 0f, zM)

    const val WINDLASS_YAW_DEG = GateConfigCore.WINDLASS_YAW_DEG

    /**
     * The key tray's middle for a padlock whose keyhole is at [keyhole]: [outM] (TRAY_OUT_M) in front of it along the
     * line to the [eye], but never nearer the eyes than TRAY_NEAREST_EYES_M, lowered by half a key's height
     * ([keyHeightM]) so the keys, standing on their tips, straddle that line.
     */
    fun trayCenter(
        eye: Vec3,
        keyhole: Vec3,
        keyHeightM: Float = GateConfigCore.KEY_HEIGHT_M,
        outM: Float = GateConfigCore.TRAY_OUT_M,
    ): Vec3 {
        val d = Vec3(eye.x - keyhole.x, eye.y - keyhole.y, eye.z - keyhole.z)
        val l = sqrt(d.x * d.x + d.y * d.y + d.z * d.z).coerceAtLeast(MIN_LENGTH)
        val k = outM.coerceAtMost(l - GateConfigCore.TRAY_NEAREST_EYES_M).coerceAtLeast(0f) / l
        return Vec3(keyhole.x + d.x * k, keyhole.y + d.y * k - keyHeightM / 2f, keyhole.z + d.z * k)
    }

    /**
     * Slot [slot]'s place in the tray (0 is the player's leftmost): half the keys to the left of the line to the keyhole,
     * half to the right, TRAY_SPACING_M apart with TRAY_GAP_M more between the middle two.
     */
    fun traySlot(
        eye: Vec3,
        keyhole: Vec3,
        slot: Int,
        keyHeightM: Float = GateConfigCore.KEY_HEIGHT_M,
        outM: Float = GateConfigCore.TRAY_OUT_M,
    ): Vec3 {
        val c = trayCenter(eye, keyhole, keyHeightM, outM)
        val half = KeySymbol.entries.size / 2
        val side = if (slot < half) -1f else 1f
        val rank = if (slot < half) half - 1 - slot else slot - half
        return Vec3(c.x + side * (GateConfigCore.TRAY_GAP_M / 2f + (rank + 0.5f) * GateConfigCore.TRAY_SPACING_M), c.y, c.z)
    }

    /** The goblins' drums behind the gate, from [farM] (DRUMS_FAR_M) away to [nearM] (DRUMS_NEAR_M) as [closing] runs from 0 to 1. */
    fun drums(
        closing: Float,
        farM: Float = GateConfigCore.DRUMS_FAR_M,
        nearM: Float = GateConfigCore.DRUMS_NEAR_M,
    ): Vec3 {
        val u = closing.coerceIn(0f, 1f)
        return Vec3(0f, GateConfigCore.DRUMS_HEIGHT_M, -(farM + (nearM - farM) * u))
    }

    /** A HUD's yaw at [at] (both games' HUDs, yard frame): its face (+z) turned toward the [eye]. */
    fun hudYawDeg(
        eye: Vec3,
        at: Vec3,
    ): Float = Math.toDegrees(atan2((eye.x - at.x).toDouble(), (eye.z - at.z).toDouble())).toFloat()

    /**
     * The corners (yard frame) of a HUD panel hung at [at] and turned toward the [eye] ([hudYawDeg]), [halfWidthM] by
     * [halfHeightM] at scale 1, times [scale]: left bottom, right bottom, right top and left top, as the player sees it.
     */
    fun hudCorners(
        eye: Vec3,
        at: Vec3,
        halfWidthM: Float,
        halfHeightM: Float,
        scale: Float,
    ): List<Vec3> {
        val yaw = Math.toRadians(hudYawDeg(eye, at).toDouble())
        // The panel's +x (its right, as the player faces it) after the turn about +y.
        val rightX = cos(yaw).toFloat()
        val rightZ = -sin(yaw).toFloat()
        val w = halfWidthM * scale
        val h = halfHeightM * scale
        return listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (sx, sy) ->
            Vec3(at.x + sx * w * rightX, at.y + sy * h, at.z + sx * w * rightZ)
        }
    }

    /** Where the line from the [eye] through [point] meets the gate's plane (z = 0), or null when [point] isn't between them. */
    fun onGatePlane(
        eye: Vec3,
        point: Vec3,
    ): Vec3? {
        if (point.z <= 0f || point.z >= eye.z) return null
        val t = eye.z / (eye.z - point.z)
        return Vec3(eye.x + (point.x - eye.x) * t, eye.y + (point.y - eye.y) * t, 0f)
    }

    private const val MIN_LENGTH = 1e-6f
}
