package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `minigame/breach.json`, written by tools/blender/build_breach_kit.py with `breach_kit.glb` (Hold the Gate, 2026-11-27),
 * measured on the shipped `gate.glb` ([gateSha256]). glTF's frame and meters, as gate.json's: +y up, the gate's lock side
 * toward +z (the player), +x to the player's right. Every box, point and kit node is in its [BreachPanelInfo.node]'s (or
 * the pin's or lock's node's) frame, every gate node at rest except the bolts and the drawbar, which stand barred (their
 * gate.json travel applied), as the breach always starts.
 *
 * Kit nodes: [BreachPieces] are templates at their own origin; each panel's cracks and hole and each hinge pin are exported
 * already in the frame of the gate node they hang on, so a clone keeps its local transform when it's hung there.
 */
@Serializable
data class BreachInfo(
    val files: BreachFiles,
    val gateSha256: String,
    val panels: Map<String, BreachPanelInfo>,
    val hinges: Map<String, BreachPinInfo>,
    val locks: Map<String, BreachLockInfo>,
    val pieces: BreachPieces,
    val board: BreachBoardInfo,
    val hammer: BreachHammerInfo,
    val axe: BreachAxeInfo,
    val knock: BreachKnock,
    /** Each target's neighbours by id, nearest first: a press on a sound part goes to its most damaged neighbour. */
    val neighbours: Map<String, List<String>>,
) {
    fun panel(target: BreachTarget): BreachPanelInfo? = panels[target.id]

    fun hinge(target: BreachTarget): BreachPinInfo? = hinges[target.id]

    fun lock(target: BreachTarget): BreachLockInfo? = locks[target.id]

    /** [target]'s gesture box, whatever its kind. */
    fun box(target: BreachTarget): BreachBox? = panel(target)?.box ?: hinge(target)?.box ?: lock(target)?.box

    /** The gate node [target]'s box, strike point and pieces hang on. */
    fun node(target: BreachTarget): String? = panel(target)?.node ?: hinge(target)?.node ?: lock(target)?.node

    /** Where the hammer strikes [target], in its [node]'s frame. */
    fun strike(target: BreachTarget): Vec3? = (panel(target)?.strike ?: hinge(target)?.strike ?: lock(target)?.strike)?.let(::vec)

    /** [target]'s neighbours that the file names, nearest first. */
    fun neighboursOf(target: BreachTarget): List<BreachTarget> = neighbours[target.id].orEmpty().mapNotNull(BreachTarget::of)

    companion object {
        fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
    }
}

@Serializable
data class BreachFiles(val gate: String, val kit: String)

/** A gesture box: its [center] and [size] (x, y, z) in its node's frame. */
@Serializable
data class BreachBox(val center: List<Float>, val size: List<Float>) {
    /** The box grown [grow] times, each side at least [minM] (as GateTarget.grown). */
    fun grown(
        grow: Float,
        minM: Float,
    ): Vec3 = Vec3(maxOf(size[0] * grow, minM), maxOf(size[1] * grow, minM), maxOf(size[2] * grow, minM))
}

/**
 * A plank panel on leaf [node]: [row] 1 (bottom) to 4 (top), its ram [weight], its [rect] (x0, x1, y0, y1) on the plank
 * face ([faceZ]), [frontZ] the frame's front where a nailed board lies, [center] (x, y) the cracks' middle and the hole's
 * pivot, [strike] (x, y, z) the front-most surface there; [cracks] the kit's nodes for levels 1, 2 and 3 (splinters
 * merged in), [hole] the level-3 hole (an emissive piece, scaled up for the breach).
 */
@Serializable
data class BreachPanelInfo(
    val node: String,
    val row: Int,
    val weight: Float,
    val rect: List<Float>,
    val faceZ: Float,
    val frontZ: Float,
    val center: List<Float>,
    val strike: List<Float>,
    val box: BreachBox,
    val cracks: List<String>,
    val hole: String,
)

/** A hinge pin: the kit's [pin] node, hung on gate node [node] at [rest]; its gesture [box] and the hammer's [strike]. */
@Serializable
data class BreachPinInfo(val node: String, val pin: String, val rest: List<Float>, val box: BreachBox, val strike: List<Float>)

/** A lock: the gate's own [part] node (posed when knocked), its gesture [box] and [strike] in [node]'s frame (a leaf). */
@Serializable
data class BreachLockInfo(val node: String, val part: String, val box: BreachBox, val strike: List<Float>)

/** The kit's template nodes, each at its own origin. */
@Serializable
data class BreachPieces(val board: String, val nail: String, val hammer: String, val axe: String)

/** A board: its [size] (x along the planks, y, z: its thickness), and its nails' heads in its own frame. */
@Serializable
data class BreachBoardInfo(val size: List<Float>, val nails: List<List<Float>>)

/** The hammer: its head's striking face from the grip ([headM]), and the axis its face strikes along (+x). */
@Serializable
data class BreachHammerInfo(val headM: List<Float>)

/** The axe through a broken panel: its head's resting depth behind the planks ([backZ], leaf frame) and its thrust. */
@Serializable
data class BreachAxeInfo(val backZ: Float, val thrustM: Float)

/**
 * How far a knocked lock moves from its barred pose (meters, degrees): the top bolt and the drawbar back along -x, the
 * crank turned with the drawbar, the floor bolts raised and turned; a hinge pin rises by level.
 */
@Serializable
data class BreachKnock(
    val topBoltM: Float,
    val drawbarM: Float,
    val crankDeg: Float,
    val floorM: Float,
    val floorDeg: Float,
    val pinRiseM: List<Float>,
)

object BreachCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): BreachInfo = json.decodeFromString(BreachInfo.serializer(), text)
}
