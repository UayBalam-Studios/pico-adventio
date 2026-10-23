package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.uaybalam.adventio.ui.theme.Band
import com.uaybalam.adventio.ui.theme.CardLook
import com.uaybalam.adventio.ui.theme.GenreOrnaments
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.PanelDecoration
import com.uaybalam.adventio.ui.theme.PanelLook
import com.uaybalam.adventio.ui.theme.PanelPattern
import kotlin.math.sqrt

/*
 * Drawing for the genre themes (docs/ui/mockups/Theater.dc.html, 2026-10-23): the console panel's tint, pattern and
 * frame, its decorations, rings around buttons and a card's hover look. CSS blur has no Compose equivalent on PICO,
 * so a blurred glow is drawn as gradients or stacked rings that fade out, starting at half its color like a blur.
 */

/** One color, or a top-to-bottom gradient. */
fun fillBrush(colors: List<Color>): Brush = if (colors.size == 1) SolidColor(colors.first()) else Brush.verticalGradient(colors)

/** The console panel over its glass: the tint, the pattern, the inner glow and the frame; [paused] adds the scrim. */
fun Modifier.genrePanel(
    look: GenreTheme,
    paused: Boolean,
): Modifier =
    drawBehind {
        val panel = look.panel
        val radius = CornerRadius(panel.corner.toPx())
        drawRoundRect(brush = fillBrush(panel.tint), cornerRadius = radius)
        patternBrush(panel)?.let { drawRoundRect(brush = it, cornerRadius = radius) }
        panel.innerGlow?.let { innerGlow(it, panel.innerGlowWidth.toPx()) }
        panel.bands.forEach { insetBand(it, radius.x) }
        if (paused) drawRoundRect(color = look.pauseScrim, cornerRadius = radius)
    }

/**
 * The console's decorations, around and across the panel's edges, on a layer laid out [margin] past the panel on every
 * side ([outset]): lifted in front of the glass, a layer clips to its bounds. The panel's edges are [margin] in.
 */
fun Modifier.genreOrnaments(
    look: GenreTheme,
    margin: Dp,
): Modifier =
    drawBehind {
        val m = margin.toPx()
        val panel = Size(size.width - 2 * m, size.height - 2 * m)
        translate(m, m) {
            when (look.panel.decoration) {
                PanelDecoration.DIAMOND -> diamond(look, panel)
                PanelDecoration.BRACKETS -> brackets(look.accent, panel)
                PanelDecoration.SLASHES -> slashes(look.accent)
            }
        }
    }

/** Lays the node out [margin] bigger than its constraints on every side, centered on where it would have been. */
fun Modifier.outset(margin: Dp): Modifier =
    layout { measurable, constraints ->
        val m = margin.roundToPx()
        val wide =
            constraints.copy(
                minWidth = constraints.minWidth + 2 * m,
                maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * m else constraints.maxWidth,
                minHeight = constraints.minHeight + 2 * m,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + 2 * m else constraints.maxHeight,
            )
        val placeable = measurable.measure(wide)
        layout((placeable.width - 2 * m).coerceAtLeast(0), (placeable.height - 2 * m).coerceAtLeast(0)) { placeable.place(-m, -m) }
    }

/** Rings outside a button's [shape] (CSS spread shadows) and a light line inside its top edge, as [look] has them. */
fun Modifier.buttonRings(
    rings: List<Band>,
    highlight: Color?,
    shape: Shape,
): Modifier =
    if (rings.isEmpty() && highlight == null) {
        this
    } else {
        drawBehind {
            val radius = shape.cornerPx(size, this)
            rings.forEach { outsetBand(it, radius) }
        }.then(
            if (highlight == null) {
                Modifier
            } else {
                Modifier.drawWithClip(shape) { drawRect(color = highlight, size = Size(size.width, GenreOrnaments.LineWidth.toPx())) }
            },
        )
    }

/** A card's hover effects outside its [shape]: fantasy's ring and glow, action's hard shadow. */
fun Modifier.cardOuterHover(card: CardLook): Modifier =
    drawBehind {
        val outline = card.shape.createOutline(size, layoutDirection, this)
        val cardPath = Path().apply { addOutline(outline) }
        clipPath(cardPath, ClipOp.Difference) {
            card.hoverShadow?.let { shadow ->
                val offset = card.hoverShadowOffset.toPx()
                translate(offset, offset) { drawOutline(outline, shadow) }
            }
            val radius = card.shape.cornerPx(size, this)
            card.hoverGlow?.let { outerGlow(it, card.hoverGlowWidth.toPx(), radius) }
            card.hoverRing?.let { outsetBand(it, radius) }
        }
    }

/** A card's hover fill and sci-fi's inner glow, inside its shape (the caller clips and draws the hover border). */
fun Modifier.cardInnerHover(card: CardLook): Modifier =
    drawBehind {
        drawRect(brush = fillBrush(card.hoverFill))
        card.hoverInnerGlow?.let { innerGlow(it, card.hoverInnerGlowWidth.toPx()) }
    }

private fun Modifier.drawWithClip(
    shape: Shape,
    block: DrawScope.() -> Unit,
): Modifier =
    drawBehind {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        clipPath(path) { block() }
    }

/** A rounded shape's corner radius in px (0 for other shapes). */
private fun Shape.cornerPx(
    size: Size,
    density: androidx.compose.ui.unit.Density,
): Float = (this as? RoundedCornerShape)?.topStart?.toPx(size, density) ?: 0f

private fun DrawScope.patternBrush(panel: PanelLook): Brush? {
    val period = panel.patternPeriod.toPx()
    if (panel.pattern == PanelPattern.NONE || period <= 0f) return null
    val line = panel.patternColor
    val clear = line.copy(alpha = 0f)
    val stripe = (panel.patternStripe.toPx() / period).coerceIn(0f, 1f)
    val stops = arrayOf(0f to line, stripe to line, stripe to clear, 1f to clear)
    return when (panel.pattern) {
        // repeating-linear-gradient(0deg, …): lines across, bottom to top.
        PanelPattern.SCAN_LINES -> Brush.linearGradient(*stops, start = Offset(0f, size.height), end = Offset(0f, size.height - period), tileMode = TileMode.Repeated)
        // repeating-linear-gradient(-45deg, …): stripes leaning right, the gradient running to the top left.
        PanelPattern.HATCHING -> {
            val step = period / sqrt(2f)
            Brush.linearGradient(*stops, start = Offset(size.width, size.height), end = Offset(size.width - step, size.height - step), tileMode = TileMode.Repeated)
        }
        PanelPattern.NONE -> null
    }
}

/** CSS `inset 0 0 Npx color`: four edge gradients from half [color] at the edge to clear [width] in. */
private fun DrawScope.innerGlow(
    color: Color,
    width: Float,
) {
    if (width <= 0f) return
    val edge = color.copy(alpha = color.alpha * GenreOrnaments.GLOW_EDGE_ALPHA)
    val clear = color.copy(alpha = 0f)
    drawRect(Brush.verticalGradient(listOf(edge, clear), startY = 0f, endY = width), size = Size(size.width, width))
    drawRect(
        Brush.verticalGradient(listOf(clear, edge), startY = size.height - width, endY = size.height),
        topLeft = Offset(0f, size.height - width),
        size = Size(size.width, width),
    )
    drawRect(Brush.horizontalGradient(listOf(edge, clear), startX = 0f, endX = width), size = Size(width, size.height))
    drawRect(
        Brush.horizontalGradient(listOf(clear, edge), startX = size.width - width, endX = size.width),
        topLeft = Offset(size.width - width, 0f),
        size = Size(width, size.height),
    )
}

/** CSS `0 0 Npx color` around a rounded rect: rings fading from half [color] at the edge to clear [width] out. */
private fun DrawScope.outerGlow(
    color: Color,
    width: Float,
    radius: Float,
) {
    val rings = GenreOrnaments.GLOW_RINGS
    val ring = width / rings
    for (i in 0 until rings) {
        val fade = 1f - (i + HALF) / rings
        val tint = color.copy(alpha = color.alpha * GenreOrnaments.GLOW_EDGE_ALPHA * fade)
        val d = ring * i + ring / 2
        drawRoundRect(tint, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(radius + d), Stroke(ring))
    }
}

/** A band [Band.from]–[Band.to] inside a rounded rect's edge (CSS `inset 0 0 0 Npx`). */
private fun DrawScope.insetBand(
    band: Band,
    radius: Float,
) {
    val width = band.to.toPx() - band.from.toPx()
    val d = band.from.toPx() + width / 2
    drawRoundRect(band.color, Offset(d, d), Size(size.width - 2 * d, size.height - 2 * d), CornerRadius((radius - d).coerceAtLeast(0f)), Stroke(width))
}

/** A band [Band.from]–[Band.to] outside a rounded rect's edge (CSS `0 0 0 Npx`). */
private fun DrawScope.outsetBand(
    band: Band,
    radius: Float,
) {
    val width = band.to.toPx() - band.from.toPx()
    val d = band.from.toPx() + width / 2
    drawRoundRect(band.color, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(radius + d), Stroke(width))
}

/** Fantasy: gold lines along the top edge, and the ringed diamond at its center. */
private fun DrawScope.diamond(
    look: GenreTheme,
    panel: Size,
) {
    val o = GenreOrnaments
    val colors = look.panel.diamond
    val center = panel.width / 2
    val lineGap = o.LineGap.toPx()
    val lineLength = o.LineLength.toPx()
    val lineWidth = o.LineWidth.toPx()
    val clear = look.accent.copy(alpha = 0f)
    val leftStart = center - lineGap - lineLength
    drawRect(Brush.horizontalGradient(listOf(clear, look.accent), startX = leftStart, endX = leftStart + lineLength), Offset(leftStart, -lineWidth), Size(lineLength, lineWidth))
    val rightStart = center + lineGap
    drawRect(Brush.horizontalGradient(listOf(look.accent, clear), startX = rightStart, endX = rightStart + lineLength), Offset(rightStart, -lineWidth), Size(lineLength, lineWidth))
    if (colors.size < DIAMOND_COLORS) return
    val side = o.DiamondSize.toPx()
    val topLeft = Offset(center - side / 2, o.DiamondTop.toPx())
    val dark = o.DiamondDarkRing.toPx()
    val gold = o.DiamondGoldRing.toPx()
    rotate(DIAMOND_TURN, pivot = Offset(center, topLeft.y + side / 2)) {
        drawRect(colors[GOLD_RING], Offset(topLeft.x - gold, topLeft.y - gold), Size(side + 2 * gold, side + 2 * gold))
        drawRect(colors[DARK_RING], Offset(topLeft.x - dark, topLeft.y - dark), Size(side + 2 * dark, side + 2 * dark))
        drawRect(Brush.linearGradient(listOf(colors[0], colors[1]), start = topLeft, end = Offset(topLeft.x + side, topLeft.y + side)), topLeft, Size(side, side))
    }
}

/** Sci-fi: an L-shaped bracket just outside each corner. */
private fun DrawScope.brackets(
    color: Color,
    panel: Size,
) {
    val o = GenreOrnaments
    val arm = o.BracketSize.toPx()
    val width = o.BracketWidth.toPx()
    val out = o.BracketOutset.toPx()
    val left = -out
    val top = -out
    val right = panel.width + out
    val bottom = panel.height + out
    // Each corner: the horizontal arm, then the vertical one.
    drawRect(color, Offset(left, top), Size(arm, width))
    drawRect(color, Offset(left, top), Size(width, arm))
    drawRect(color, Offset(right - arm, top), Size(arm, width))
    drawRect(color, Offset(right - width, top), Size(width, arm))
    drawRect(color, Offset(left, bottom - width), Size(arm, width))
    drawRect(color, Offset(left, bottom - arm), Size(width, arm))
    drawRect(color, Offset(right - arm, bottom - width), Size(arm, width))
    drawRect(color, Offset(right - width, bottom - arm), Size(width, arm))
}

/** Action: two slashes across the top edge (skewX(-30deg) about their centers). */
private fun DrawScope.slashes(color: Color) {
    val o = GenreOrnaments
    val top = o.SlashTop.toPx()
    val height = o.SlashHeight.toPx()
    val shift = height / 2 * GenreOrnaments.SLASH_SKEW
    o.Slashes.forEach { (start, length) ->
        val x = start.toPx()
        val w = length.toPx()
        val path =
            Path().apply {
                moveTo(x + shift, top)
                lineTo(x + w + shift, top)
                lineTo(x + w - shift, top + height)
                lineTo(x - shift, top + height)
                close()
            }
        drawPath(path, color)
    }
}

private const val HALF = 0.5f
private const val DIAMOND_TURN = 45f
private const val DIAMOND_COLORS = 4
private const val DARK_RING = 2
private const val GOLD_RING = 3
