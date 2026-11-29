package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.max

/**
 * `assets/minigame/stopword.json`, written by tools/blender/build_nine_console.py with the console's, the lever's and the
 * cable's models: glTF's frame and meters, +y up, the player toward +z; each model's pivot on the floor under its middle.
 * [lights] are the console's materials the slam dims, and [shards] the pane's pieces, in the order they fly.
 */
@Serializable
data class StopWordInfo(
    val files: ConsoleFiles,
    val nodes: ConsoleNodes,
    val lights: List<String>,
    val shards: List<String>,
    val targets: ConsoleTargets,
    val screen: ConsoleScreen,
    val pads: ConsolePads,
    val lever: ConsoleLever,
    val cable: ConsoleCable,
)

/** The models, and the glyphs (NineTongue), in the facts' own folder. */
@Serializable
data class ConsoleFiles(val console: String, val lever: String, val cable: String, val glyphs: String) {
    val models: List<String> get() = listOf(console, lever, cable)
}

/** The nodes the app moves, lights or copies, by the models' names. */
@Serializable
data class ConsoleNodes(
    val screen: String,
    val padL: String,
    val padR: String,
    val lever: String,
    val lamp: String,
    val beacon: String,
    val pane: String,
    val link: String,
    val linkLit: String,
    val head: String,
) {
    val consoleNodes: List<String> get() = listOf(screen, padL, padR)
    val leverNodes: List<String> get() = listOf(lever, lamp, beacon, pane)
    val cableNodes: List<String> get() = listOf(link, linkLit, head)
}

/** The gesture boxes: the pads' in the console's frame, the pane's in the lever model's, the handle's in its own node's. */
@Serializable
data class ConsoleTargets(val padL: ModelBox, val padR: ModelBox, val pane: ModelBox, val lever: ModelBox)

/** A box round a part, in the frame its target says. */
@Serializable
data class ModelBox(val center: List<Float>, val size: List<Float>) {
    /** The box's size for a gesture target: [grow] times as big, and never thinner than [minM]. */
    fun grown(
        grow: Float,
        minM: Float,
    ): Vec3 = Vec3(max(size[0] * grow, minM), max(size[1] * grow, minM), max(size[2] * grow, minM))
}

/** The screen's face: its middle, its [size] (width, height), how far it leans back, and its cut corners. */
@Serializable
data class ConsoleScreen(val center: List<Float>, val size: List<Float>, val leanDeg: Float, val cut: Float)

/** The pads' middles and their [size]: the left is the scanner's, the right the truth-teller's. */
@Serializable
data class ConsolePads(val size: List<Float>, val left: List<Float>, val right: List<Float>)

/** The lever (its model's frame): its [axle], its turn at rest and slammed home, its [handle] upright, and where a fist breaks the pane. */
@Serializable
data class ConsoleLever(val axle: List<Float>, val restDeg: Float, val throwDeg: Float, val handle: List<Float>, val strike: List<Float>)

/** A cable's link [pitch] and its head's length, along +y. */
@Serializable
data class ConsoleCable(val pitch: Float, val headLength: Float)

/**
 * `nine_glyphs.json`: Nine's tongue, traced from the story's own clip. Each glyph is strokes ([NineGlyph.paths], SVG path
 * data using M, L, H, V, Q and Z) and dots (x, y, radius) in a [BOX_W] x [BOX_H] box, y down, drawn [stroke] wide. The
 * model's engraved glyphs come from the same file.
 */
@Serializable
data class NineTongue(val stroke: Float, val glyphs: List<NineGlyph>, val query: NineGlyph) {
    companion object {
        const val BOX_W = 100f
        const val BOX_H = 120f
    }
}

@Serializable
data class NineGlyph(val id: String, val name: String, val paths: List<String>, val dots: List<List<Float>> = emptyList())

object StopWordCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): StopWordInfo = json.decodeFromString(StopWordInfo.serializer(), text)

    fun tongue(text: String): NineTongue = json.decodeFromString(NineTongue.serializer(), text)

    fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
}
