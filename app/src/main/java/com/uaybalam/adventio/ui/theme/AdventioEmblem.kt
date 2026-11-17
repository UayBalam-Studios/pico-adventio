package com.uaybalam.adventio.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The Adventio mark (2026-11-16, the storybook prototype's emblem): an open book whose three bookmark ribbons hang in
 * the genres' colours. Path data in a 512-unit space centred on ([CENTER_X], [CENTER_Y]), [WIDTH] units wide. The cover
 * paints it in foil (BookArt), the About page in ink ([EmblemInk]).
 */
object AdventioEmblem {
    const val CENTER_X = 256f
    const val CENTER_Y = 262f
    const val WIDTH = 384f
    const val OUTLINE = 8f
    const val TAIL_OUTLINE = 7f

    /** The three ribbons: fantasy, action, sci-fi (as genre ids). */
    val TAILS =
        listOf(
            "M242.5 271.4 L269.5 284.6 L210.7 405 L204.3 384.1 L183.8 391.9 Z" to "FANTASY",
            "M242.5 284.6 L269.5 271.4 L328.2 391.9 L307.7 384.1 L301.3 405 Z" to "ACTION",
            "M241 278 L271 278 L271 416 L256 400 L241 416 Z" to "SCIFI",
        )
    val BLOCKS =
        listOf(
            "M86 254 L86 270 C170 258 240 274 256 296 L256 280 C240 258 170 242 86 254 Z",
            "M426 254 L426 270 C342 258 272 274 256 296 L256 280 C272 258 342 242 426 254 Z",
        )
    val PAGES =
        listOf(
            "M256 148 C240 126 170 106 86 118 L86 254 C170 242 240 258 256 280 Z",
            "M256 148 C272 126 342 106 426 118 L426 254 C342 242 272 258 256 280 Z",
        )
    const val LINES =
        "M116 156 L214 166 M116 180 L214 190 M116 204 L214 214 M116 228 L180 234 M396 156 L298 166 M396 180 L298 190 M396 204 L298 214 M396 228 L332 234"

    val InkBlock = Color(0xFFE3D5BD) // design-style: fixed-figma-color storybook prototype emblem ink block #e3d5bd
    val InkLines = Color(0xFFCDBFA8) // design-style: fixed-figma-color storybook prototype emblem ink lines #cdbfa8
}

/** The mark in ink on paper (the About page). */
@Composable
fun EmblemInk(modifier: Modifier = Modifier) {
    val paths =
        remember {
            Triple(
                AdventioEmblem.TAILS.map { (d, genre) -> PathParser().parsePathString(d).toPath() to genre },
                (AdventioEmblem.BLOCKS + AdventioEmblem.PAGES).map { PathParser().parsePathString(it).toPath() },
                PathParser().parsePathString(AdventioEmblem.LINES).toPath(),
            )
        }
    Canvas(modifier = modifier) {
        val s = size.width / AdventioEmblem.WIDTH
        val ox = size.width / 2 - AdventioEmblem.CENTER_X * s
        val oy = size.height / 2 - AdventioEmblem.CENTER_Y * s
        translate(ox, oy) {
            scale(s, pivot = Offset.Zero) {
                val outline = Stroke(width = AdventioEmblem.OUTLINE, cap = StrokeCap.Round, join = StrokeJoin.Round)
                paths.first.forEach { (path, genre) ->
                    drawPath(path, Storybook.ribbon(genre))
                    drawPath(path, Storybook.Ink, style = Stroke(width = AdventioEmblem.TAIL_OUTLINE, join = StrokeJoin.Round))
                }
                paths.second.forEachIndexed { i, path: Path ->
                    drawPath(path, if (i < AdventioEmblem.BLOCKS.size) AdventioEmblem.InkBlock else Storybook.CardHi)
                    drawPath(path, Storybook.Ink, style = outline)
                }
                drawPath(paths.third, AdventioEmblem.InkLines, style = outline)
            }
        }
    }
}
