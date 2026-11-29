package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.uaybalam.adventio.config.StopWordConfig
import com.uaybalam.adventio.core.minigame.stopword.GlyphPaths
import com.uaybalam.adventio.core.minigame.stopword.GlyphStep
import com.uaybalam.adventio.core.minigame.stopword.NineGlyph
import com.uaybalam.adventio.core.minigame.stopword.NineTongue
import com.uaybalam.adventio.core.minigame.stopword.StopWordInput
import com.uaybalam.adventio.core.minigame.stopword.WordLook
import com.uaybalam.adventio.core.minigame.stopword.WordView
import com.uaybalam.adventio.domain.StopWordScreenUi
import kotlin.math.min
import kotlin.math.sin

/** Nine's screen: the words' attachment panel in the room's SpatialView (RoomSession.hangPanel hangs it on the console). */
object StopWordScreenPanel {
    const val PANEL_ID = "stopword_screen"
}

/** A glyph ready to draw: its strokes and dots, in its box. */
private class GlyphDrawing(glyph: NineGlyph) {
    val strokes: Path =
        Path().also { path ->
            for (step in glyph.paths.flatMap(GlyphPaths::parse)) {
                when (step) {
                    is GlyphStep.Move -> path.moveTo(step.x, step.y)
                    is GlyphStep.Line -> path.lineTo(step.x, step.y)
                    is GlyphStep.Quad -> path.quadraticTo(step.cx, step.cy, step.x, step.y)
                    GlyphStep.Close -> path.close()
                }
            }
        }
    val dots: List<List<Float>> = glyph.dots
}

/** Nine's tongue ready to draw: its glyphs by number, and the mark it asks with. */
private class TongueDrawing(tongue: NineTongue) {
    val glyphs = tongue.glyphs.map(::GlyphDrawing)
    val query = GlyphDrawing(tongue.query)
}

/**
 * Nine's screen (2026-11-29), over the console's own: Nine's eye, the words, and the answer line, all in Nine's tongue (no
 * Latin letter: the scanner has the player's). An open word takes a pinch: the first puts it on the answer line, where a
 * pinch speaks it too. A spoken word keeps its pips, one for each of its glyphs in place; the glyphs the chosen word shares
 * with the spoken ones are lit on both. After the slam it breaks up in bars that change under 3 Hz (PRD SP-09).
 */
@Composable
fun StopWordScreen(
    ui: StopWordScreenUi,
    onInput: (StopWordInput) -> Unit,
) {
    val tongue = remember(ui.tongue) { TongueDrawing(ui.tongue) }
    val shape = CutCornerShape(StopWordConfig.SCREEN_CUT_DP.dp)
    Box(
        modifier =
            Modifier
                .size(StopWordConfig.SCREEN_W_DP.dp, StopWordConfig.SCREEN_H_DP.dp)
                .clip(shape)
                .background(StopWordConfig.SCREEN_DARK)
                .background(Brush.radialGradient(listOf(StopWordConfig.SCREEN_DEEP, StopWordConfig.SCREEN_DARK)))
                .border(StopWordConfig.EDGE_DP.dp, StopWordConfig.SCREEN_LINE, shape),
    ) {
        val breakup = ui.breakup
        if (breakup != null) {
            Canvas(Modifier.fillMaxSize().alpha(ui.power)) { bars(breakup) }
            return@Box
        }
        Box(Modifier.fillMaxSize().alpha(ui.power)) {
            Canvas(Modifier.fillMaxSize()) { eye(ui.eye) }
            Column(
                modifier =
                    Modifier
                        .offset(y = StopWordConfig.WORDS_TOP_DP.dp)
                        .fillMaxWidth()
                        .height(StopWordConfig.WORDS_H_DP.dp)
                        .padding(horizontal = StopWordConfig.WORDS_SIDE_DP.dp),
                verticalArrangement = Arrangement.spacedBy(StopWordConfig.CELL_GAP_DP.dp),
            ) {
                ui.view.words.chunked(StopWordConfig.COLUMNS).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(StopWordConfig.CELL_GAP_DP.dp)) {
                        row.forEach { word ->
                            WordCell(
                                word = word,
                                tongue = tongue,
                                enabled = ui.view.open && !ui.paused && (word.look == WordLook.OPEN || word.look == WordLook.CHOSEN),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onPinch = { onInput(StopWordInput.Word(word.index)) },
                            )
                        }
                        repeat(StopWordConfig.COLUMNS - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
            AnswerLine(ui, tongue, Modifier.align(Alignment.BottomCenter).padding(bottom = StopWordConfig.ANSWER_BOTTOM_DP.dp)) { onInput(StopWordInput.Speak) }
        }
    }
}

/** A word: its glyphs, its pips once spoken, a scratch once ruled out. */
@Composable
private fun WordCell(
    word: WordView,
    tongue: TongueDrawing,
    enabled: Boolean,
    modifier: Modifier,
    onPinch: () -> Unit,
) {
    val shape = CutCornerShape(StopWordConfig.CELL_CUT_DP.dp)
    val interactions = remember { MutableInteractionSource() }
    val (fill, edge) =
        when (word.look) {
            WordLook.CHOSEN -> StopWordConfig.CELL_CHOSEN to StopWordConfig.CELL_EDGE_CHOSEN
            WordLook.SPOKEN -> StopWordConfig.CELL_WRONG to StopWordConfig.CELL_EDGE_WRONG
            WordLook.STOP -> StopWordConfig.CELL_CHOSEN to StopWordConfig.GLYPH_STOP
            WordLook.STRUCK -> Color.Transparent to StopWordConfig.SCREEN_LINE
            WordLook.OPEN -> StopWordConfig.CELL to StopWordConfig.CELL_EDGE
        }
    val ink =
        when (word.look) {
            WordLook.SPOKEN -> StopWordConfig.GLYPH_DIM
            WordLook.STRUCK -> StopWordConfig.GLYPH_STRUCK
            WordLook.STOP -> StopWordConfig.GLYPH_STOP
            else -> StopWordConfig.GLYPH
        }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(fill)
                .border((if (word.look == WordLook.CHOSEN) StopWordConfig.EDGE_CHOSEN_DP else StopWordConfig.EDGE_DP).dp, edge, shape)
                .then(if (enabled) Modifier.spatialHoverEffect(enabled = true) else Modifier)
                .clickable(enabled = enabled, interactionSource = interactions, indication = LocalIndication.current, onClick = onPinch)
                .padding(horizontal = StopWordConfig.CELL_PAD_H_DP.dp, vertical = StopWordConfig.CELL_PAD_V_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pips = word.pips
            val column = if (pips != null) StopWordConfig.PIP_COLUMN_DP.dp.toPx() else 0f
            word(word, tongue, ink, Size(size.width - column, size.height))
            if (pips != null) pips(pips, word.glyphs.size)
            if (word.look == WordLook.STRUCK) {
                val from = Offset(0f, size.height * StopWordConfig.SCRATCH_FROM)
                val to = Offset(size.width, size.height * StopWordConfig.SCRATCH_TO)
                drawLine(StopWordConfig.GLYPH_DIM, from, to, strokeWidth = StopWordConfig.SCRATCH_DP.dp.toPx())
            }
        }
    }
}

/** The answer line: the chosen word (a pinch on it speaks it), the stop word once spoken, or Nine asking. */
@Composable
private fun AnswerLine(
    ui: StopWordScreenUi,
    tongue: TongueDrawing,
    modifier: Modifier,
    onSpeak: () -> Unit,
) {
    val answer = ui.view.answer
    val enabled = answer != null && ui.view.open && !ui.paused
    val shape = CutCornerShape(StopWordConfig.CELL_CUT_DP.dp)
    val interactions = remember { MutableInteractionSource() }
    val ink = if (ui.view.stopped) StopWordConfig.GLYPH_STOP else StopWordConfig.GLYPH
    Box(
        modifier =
            modifier
                .size((StopWordConfig.SCREEN_W_DP / StopWordConfig.COLUMNS).dp, StopWordConfig.ANSWER_H_DP.dp)
                .clip(shape)
                .background(if (answer != null) StopWordConfig.CELL_CHOSEN else Color.Transparent)
                .border(StopWordConfig.EDGE_DP.dp, if (answer != null) StopWordConfig.CELL_EDGE_CHOSEN else StopWordConfig.SCREEN_LINE, shape)
                .then(if (enabled) Modifier.spatialHoverEffect(enabled = true) else Modifier)
                .clickable(enabled = enabled, interactionSource = interactions, indication = LocalIndication.current, onClick = onSpeak)
                .padding(vertical = StopWordConfig.CELL_PAD_V_DP.dp, horizontal = StopWordConfig.CELL_PAD_H_DP.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (answer != null) {
                row(answer.map { tongue.glyphs[it] }, size) { ink }
            } else {
                row(listOf(tongue.query), size) { StopWordConfig.GLYPH_DIM }
            }
        }
    }
}

// ---- drawing ----

private fun DrawScope.word(
    word: WordView,
    tongue: TongueDrawing,
    ink: Color,
    area: Size,
) = row(word.glyphs.map { tongue.glyphs[it] }, area) { place ->
    when (place) {
        in word.places -> StopWordConfig.GLYPH_STOP
        in word.shared -> StopWordConfig.GLYPH_LIT
        else -> ink
    }
}

/** A row of glyphs centered in [area], as big as fits. */
private fun DrawScope.row(
    glyphs: List<GlyphDrawing>,
    area: Size,
    ink: (Int) -> Color,
) {
    val gap = StopWordConfig.GLYPH_GAP_DP.dp.toPx()
    val fit = (area.width - gap * (glyphs.size - 1)) / glyphs.size / NineTongue.BOX_W
    val scale = min(min(fit, area.height / NineTongue.BOX_H), StopWordConfig.GLYPH_MAX_H_DP.dp.toPx() / NineTongue.BOX_H)
    val w = NineTongue.BOX_W * scale
    val left = (area.width - (w * glyphs.size + gap * (glyphs.size - 1))) / 2f
    val top = (area.height - NineTongue.BOX_H * scale) / 2f
    glyphs.forEachIndexed { i, glyph -> glyph(glyph, Offset(left + i * (w + gap), top), scale, ink(i)) }
}

private fun DrawScope.glyph(
    glyph: GlyphDrawing,
    at: Offset,
    scale: Float,
    ink: Color,
) = withTransform({
    translate(at.x, at.y)
    scale(scale, scale, Offset.Zero)
}) {
    drawPath(glyph.strokes, ink, style = Stroke(width = NineTongue.BOX_W * StopWordConfig.STROKE_SHARE, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (dot in glyph.dots) drawCircle(ink, dot[2], Offset(dot[0], dot[1]))
}

/** A spoken word's pips, up its right side: lit for each glyph in place. */
private fun DrawScope.pips(
    lit: Int,
    of: Int,
) {
    val r = StopWordConfig.PIP_DP.dp.toPx() / 2f
    val pitch = r * 2f + StopWordConfig.PIP_GAP_DP.dp.toPx()
    val x = size.width - r
    val bottom = size.height / 2f + pitch * (of - 1) / 2f
    for (i in 0 until of) {
        val c = Offset(x, bottom - i * pitch)
        if (i < lit) drawCircle(StopWordConfig.GLYPH_LIT, r, c) else drawCircle(StopWordConfig.GLYPH_DIM, r, c, style = Stroke(StopWordConfig.EDGE_DP.dp.toPx()))
    }
}

/** Nine's eye, [open] of the way: its lids, its rings, its pupil, and its glow. */
private fun DrawScope.eye(open: Float) {
    val c = Offset(size.width / 2f, StopWordConfig.EYE_Y_DP.dp.toPx())
    val hw = StopWordConfig.EYE_HALF_W_DP.dp.toPx()
    val hh = StopWordConfig.EYE_HALF_H_DP.dp.toPx() * open.coerceIn(0f, 1f)
    val glow = hw * (StopWordConfig.EYE_GLOW_SHUT + StopWordConfig.EYE_GLOW_OPEN * open)
    drawCircle(Brush.radialGradient(listOf(StopWordConfig.EYE_GLOW, Color.Transparent), c, glow), glow, c)
    val lids =
        Path().apply {
            moveTo(c.x - hw, c.y)
            quadraticTo(c.x, c.y - hh * 2f, c.x + hw, c.y)
            quadraticTo(c.x, c.y + hh * 2f, c.x - hw, c.y)
            close()
        }
    drawPath(lids, StopWordConfig.EYE, style = Stroke(StopWordConfig.EYE_LID_DP.dp.toPx(), join = StrokeJoin.Round))
    val iris = hh * StopWordConfig.EYE_IRIS
    for (i in 1..StopWordConfig.EYE_RINGS) {
        val r = iris * i / StopWordConfig.EYE_RINGS
        drawArc(
            StopWordConfig.EYE.copy(alpha = StopWordConfig.EYE_RING_ALPHA + StopWordConfig.EYE_RING_ALPHA_MORE * i),
            startAngle = StopWordConfig.EYE_RING_TURN_DEG * i,
            sweepAngle = StopWordConfig.EYE_RING_SWEEP_DEG - StopWordConfig.EYE_RING_SWEEP_LESS_DEG * i,
            useCenter = false,
            topLeft = Offset(c.x - r, c.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(StopWordConfig.EYE_RING_DP.dp.toPx(), cap = StrokeCap.Round),
        )
    }
    drawCircle(StopWordConfig.EYE, (iris * StopWordConfig.EYE_PUPIL).coerceAtLeast(StopWordConfig.EYE_PUPIL_MIN_DP.dp.toPx()), c)
    // The fine lines from its corners, as on the console's front.
    for (s in listOf(-1f, 1f)) {
        val from = Offset(c.x + s * hw * StopWordConfig.EYE_LINE_FROM, c.y)
        val to = Offset(c.x + s * hw * StopWordConfig.EYE_LINE_TO, c.y + StopWordConfig.EYE_LINE_FALL_DP.dp.toPx())
        drawLine(StopWordConfig.SCREEN_LINE, from, to, StopWordConfig.EYE_LINE_DP.dp.toPx())
    }
}

/** The screen breaking up: bars in a fixed pattern by [step], which changes under 3 Hz. */
private fun DrawScope.bars(step: Int) {
    val h = size.height / StopWordConfig.BARS
    for (i in 0 until StopWordConfig.BARS) {
        // A pattern with no repeat the eye can find: each bar's width, place and shade are waves out of step.
        val a = i * 1.7f + step * 2.3f
        val width = size.width * (StopWordConfig.BAR_MIN_W + (1f - StopWordConfig.BAR_MIN_W) * wave(a))
        val x = (size.width - width) * wave(a * 1.9f + 1.6f)
        val shade = StopWordConfig.BAR_MIN_ALPHA + StopWordConfig.BAR_MORE_ALPHA * wave(a * 2.7f)
        val top = i * h + h * (1f - StopWordConfig.BAR_SHARE) / 2f
        drawRect(StopWordConfig.BAR.copy(alpha = shade), Offset(x, top), Size(width, h * StopWordConfig.BAR_SHARE))
    }
}

/** A sine from 0 to 1. */
private fun wave(a: Float): Float = 0.5f + 0.5f * sin(a)
