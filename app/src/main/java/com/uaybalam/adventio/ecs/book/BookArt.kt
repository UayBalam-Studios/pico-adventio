package com.uaybalam.adventio.ecs.book

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.WorkerThread
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BookConfig
import com.uaybalam.adventio.config.BookUiConfig
import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.ui.theme.AdventioEmblem
import com.uaybalam.adventio.ui.theme.Storybook
import kotlin.random.Random

/**
 * Paints the storybook's textures (2026-11-16), ported from Claude Design's prototype: the navy cloth, the front cover
 * (a double gold-foil frame with corner diamonds, the title, a rule, the emblem and the subtitle) with its metal and
 * roughness maps, and the blank paper under the page panels. Software bitmaps only, so it runs off the main thread.
 */
@WorkerThread
internal class BookArt(private val resources: Resources) {
    private val grain: Bitmap by lazy { grainBitmap() }

    /** The front cover's colour, metal and roughness maps. */
    fun cover(title: String, subtitle: String): CoverMaps {
        val color = createBitmap(BookConfig.COVER_TEX_W, BookConfig.COVER_TEX_H)
        paintCover(Canvas(color), color.width, color.height, title, subtitle, CoverPass.COLOR)
        val metal = createBitmap(BookConfig.MAP_TEX_W, BookConfig.MAP_TEX_H)
        paintCover(Canvas(metal), metal.width, metal.height, title, subtitle, CoverPass.METAL)
        val rough = createBitmap(BookConfig.MAP_TEX_W, BookConfig.MAP_TEX_H)
        paintCover(Canvas(rough), rough.width, rough.height, title, subtitle, CoverPass.ROUGH)
        return CoverMaps(color, metal, rough)
    }

    /** The boards' cloth, without the cover's weave lines (they would shimmer stretched over the thin edges). */
    fun cloth(): Bitmap {
        val bitmap = createBitmap(BookConfig.MAP_TEX_W, BookConfig.MAP_TEX_H)
        paintCloth(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat(), lines = false)
        return bitmap
    }

    /** A blank page: the panels' paper (Storybook.paper) with the gutter's shadow toward the spine. */
    fun paper(spineOnRight: Boolean): Bitmap {
        val w = BookConfig.PAPER_TEX_W
        val h = BookConfig.PAPER_TEX_H
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader =
            RadialGradient(
                w / 2f,
                h * PAPER_CENTER_Y,
                h * BookUiConfig.PAPER_GRADIENT_RADIUS,
                intArrayOf(Storybook.PaperLight.toArgb(), Storybook.PaperMid.toArgb(), Storybook.PaperDark.toArgb()),
                floatArrayOf(0f, PAPER_MID_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        val shadow = w * BookUiConfig.GUTTER_SHADOW_DP / BookConfigCore.PAGE_W_DP
        val start = if (spineOnRight) w.toFloat() else 0f
        val end = if (spineOnRight) w - shadow else shadow
        paint.shader =
            LinearGradient(
                start,
                0f,
                end,
                0f,
                intArrayOf(Storybook.GutterShade.toArgb(), Storybook.GutterSoft.toArgb(), Color.Transparent.toArgb()),
                floatArrayOf(0f, GUTTER_MID_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        return bitmap
    }

    private enum class CoverPass { COLOR, METAL, ROUGH }

    /** The prototype's `paintCover`, in its design space scaled to [w] × [h]. The maps paint each part's level in grey. */
    private fun paintCover(
        canvas: Canvas,
        w: Int,
        h: Int,
        title: String,
        subtitle: String,
        pass: CoverPass,
    ) {
        val cw = BookConfig.COVER_DESIGN_W
        val ch = BookConfig.COVER_DESIGN_H
        canvas.scale(w / cw, h / ch)
        val color = pass == CoverPass.COLOR
        when (pass) {
            CoverPass.COLOR -> paintCloth(canvas, cw, ch, lines = true)
            CoverPass.METAL -> canvas.drawColor(grey(0f))
            CoverPass.ROUGH -> canvas.drawColor(grey(BookConfig.CLOTH_ROUGHNESS))
        }
        val foil =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                when (pass) {
                    CoverPass.COLOR -> shader = foilGradient(0f, ch)
                    CoverPass.METAL -> this.color = grey(BookConfig.FOIL_METALLIC)
                    CoverPass.ROUGH -> this.color = grey(BookConfig.FOIL_ROUGHNESS)
                }
            }
        foil.style = Paint.Style.STROKE
        foil.strokeWidth = FRAME_OUTER_W
        canvas.drawRect(FRAME_OUTER, FRAME_OUTER, cw - FRAME_OUTER, ch - FRAME_OUTER, foil)
        foil.strokeWidth = FRAME_INNER_W
        canvas.drawRect(FRAME_INNER, FRAME_INNER, cw - FRAME_INNER, ch - FRAME_INNER, foil)
        foil.style = Paint.Style.FILL
        for ((x, y) in listOf(FRAME_INNER to FRAME_INNER, cw - FRAME_INNER to FRAME_INNER, FRAME_INNER to ch - FRAME_INNER, cw - FRAME_INNER to ch - FRAME_INNER)) {
            diamond(canvas, x, y, CORNER_DIAMOND, foil)
        }
        val maxText = cw - 2 * TEXT_MARGIN
        val titlePaint = textPaint(R.font.fraunces_variable, TITLE_WEIGHT, TITLE_OPSZ, TITLE_SIZE, maxText, title)
        drawFoilText(canvas, title, cw / 2, TITLE_Y, titlePaint, foil, color, TITLE_SHADOW_DY)
        canvas.drawRect(cw / 2 - RULE_HALF, RULE_Y, cw / 2 - RULE_HALF + RULE_W, RULE_Y + RULE_H, foil)
        diamond(canvas, cw / 2, RULE_Y + RULE_H / 2, RULE_DIAMOND, foil)
        canvas.drawRect(cw / 2 + RULE_HALF - RULE_W, RULE_Y, cw / 2 + RULE_HALF, RULE_Y + RULE_H, foil)
        emblem(canvas, cw / 2, EMBLEM_Y, EMBLEM_W, pass)
        val subPaint = textPaint(R.font.fraunces_italic_variable, SUBTITLE_WEIGHT, SUBTITLE_OPSZ, SUBTITLE_SIZE, maxText, subtitle)
        drawFoilText(canvas, subtitle, cw / 2, SUBTITLE_Y, subPaint, foil, color, SUBTITLE_SHADOW_DY)
    }

    /** Text in foil, with the prototype's soft drop shadow under it on the colour pass. */
    private fun drawFoilText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        foil: Paint,
        shadow: Boolean,
        shadowDy: Float,
    ) {
        if (shadow) {
            paint.shader = null
            paint.color = Storybook.TextShadow.toArgb()
            canvas.drawText(text, x, y + shadowDy, paint)
        }
        paint.shader = foil.shader
        paint.color = foil.color
        canvas.drawText(text, x, y, paint)
    }

    /** A variable font at [weight] and optical size [opsz], shrunk from [size] until [text] fits [maxWidth] (the prototype's `fit`). */
    private fun textPaint(
        font: Int,
        weight: Int,
        opsz: Int,
        size: Float,
        maxWidth: Float,
        text: String,
    ): Paint {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = runCatching { resources.getFont(font) }.getOrDefault(Typeface.SERIF)
        paint.fontVariationSettings = "'wght' $weight, 'opsz' $opsz"
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        while (paint.measureText(text) > maxWidth && paint.textSize > MIN_TEXT) paint.textSize -= TEXT_STEP
        return paint
    }

    /** The emblem in foil (the prototype's `emblem(…, 'foil')`), or its metal and roughness on the maps. */
    private fun emblem(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        width: Float,
        pass: CoverPass,
    ) {
        val s = width / AdventioEmblem.WIDTH
        canvas.withTranslation(cx - AdventioEmblem.CENTER_X * s, cy - AdventioEmblem.CENTER_Y * s) {
            scale(s, s)
            drawEmblem(this, pass)
        }
    }

    private fun drawEmblem(
        canvas: Canvas,
        pass: CoverPass,
    ) {
        val outline =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                when (pass) {
                    CoverPass.COLOR -> shader = foilGradient(EMBLEM_FOIL_TOP, EMBLEM_FOIL_BOTTOM)
                    CoverPass.METAL -> color = grey(BookConfig.FOIL_METALLIC)
                    CoverPass.ROUGH -> color = grey(BookConfig.FOIL_ROUGHNESS)
                }
            }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((d, genre) in AdventioEmblem.TAILS) {
            val path = path(d)
            fill.shader = null
            fill.color =
                when (pass) {
                    CoverPass.COLOR -> Storybook.ribbon(genre).toArgb()
                    CoverPass.METAL -> grey(0f)
                    CoverPass.ROUGH -> grey(BookConfig.SATIN_ROUGHNESS)
                }
            canvas.drawPath(path, fill)
            outline.strokeWidth = AdventioEmblem.TAIL_OUTLINE
            canvas.drawPath(path, outline)
        }
        outline.strokeWidth = AdventioEmblem.OUTLINE
        for (d in AdventioEmblem.BLOCKS) {
            val path = path(d)
            fill.shader = null
            fill.color = if (pass == CoverPass.COLOR) Storybook.FoilBlock.toArgb() else outline.color
            canvas.drawPath(path, fill)
            canvas.drawPath(path, outline)
        }
        for (d in AdventioEmblem.PAGES) {
            val path = path(d)
            if (pass == CoverPass.COLOR) fill.shader = foilGradient(EMBLEM_FOIL_TOP, EMBLEM_PAGES_BOTTOM) else fill.color = outline.color
            canvas.drawPath(path, fill)
            canvas.drawPath(path, outline)
        }
        val lines =
            Paint(outline).apply {
                shader = null
                color =
                    when (pass) {
                        CoverPass.COLOR -> Storybook.FoilLines.toArgb()
                        CoverPass.METAL -> grey(0f)
                        CoverPass.ROUGH -> grey(BookConfig.CLOTH_ROUGHNESS)
                    }
            }
        canvas.drawPath(path(AdventioEmblem.LINES), lines)
    }

    /** The prototype's `cloth`: a navy gradient, a fine weave, grain and a vignette. */
    private fun paintCloth(
        canvas: Canvas,
        w: Float,
        h: Float,
        lines: Boolean,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader =
            LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(Storybook.ClothLight.toArgb(), Storybook.Cloth.toArgb(), Storybook.ClothDark.toArgb()),
                floatArrayOf(0f, CLOTH_MID_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        if (lines) {
            val step = BookConfig.CLOTH_LINE_STEP
            paint.color = Color.White.copy(alpha = BookConfig.CLOTH_LINE_LIGHT).toArgb()
            var y = 0f
            while (y < h) {
                canvas.drawRect(0f, y, w, y + 1, paint)
                y += step
            }
            paint.color = Color.Black.copy(alpha = BookConfig.CLOTH_LINE_DARK).toArgb()
            var x = 0f
            while (x < w) {
                canvas.drawRect(x, 0f, x + 1, h, paint)
                x += step
            }
        }
        val grainPaint =
            Paint().apply {
                shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                alpha = (BookConfig.CLOTH_GRAIN * FULL).toInt()
                blendMode = BlendMode.OVERLAY
            }
        canvas.drawRect(0f, 0f, w, h, grainPaint)
        val inner = minOf(w, h) * VIGNETTE_INNER
        val outer = maxOf(w, h) * VIGNETTE_OUTER
        paint.shader =
            RadialGradient(
                w / 2,
                h / 2,
                outer,
                intArrayOf(Color.Transparent.toArgb(), Color.Transparent.toArgb(), Color.Black.copy(alpha = BookConfig.CLOTH_VIGNETTE).toArgb()),
                floatArrayOf(0f, inner / outer, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    /** The prototype's grain: warm noise, the same on every launch. */
    private fun grainBitmap(): Bitmap {
        val size = BookConfig.GRAIN_SIZE
        val random = Random(BookConfig.GRAIN_SEED)
        val pixels =
            IntArray(size * size) {
                val v = GRAIN_LOW + random.nextFloat() * GRAIN_RANGE
                android.graphics.Color.rgb(v.toInt(), (v * GRAIN_G).toInt(), (v * GRAIN_B).toInt())
            }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** A square of side [s] turned 45° with slightly rounded corners, centred on ([cx], [cy]). */
    private fun diamond(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        paint: Paint,
    ) {
        canvas.withTranslation(cx, cy) {
            rotate(DIAMOND_TURN_DEG)
            drawRoundRect(RectF(-s / 2, -s / 2, s / 2, s / 2), s * DIAMOND_ROUND, s * DIAMOND_ROUND, paint)
        }
    }

    private fun foilGradient(
        y0: Float,
        y1: Float,
    ): Shader =
        LinearGradient(
            0f,
            y0,
            0f,
            y1,
            intArrayOf(Storybook.FoilLight.toArgb(), Storybook.Foil.toArgb(), Storybook.FoilShine.toArgb(), Storybook.FoilDark.toArgb()),
            floatArrayOf(0f, FOIL_STOP_1, FOIL_STOP_2, 1f),
            Shader.TileMode.CLAMP,
        )

    private fun path(d: String): Path = PathParser.createPathFromPathData(d)

    /** A map's level (0–1) as an opaque grey, so it reads the same whatever channel the material samples. */
    private fun grey(level: Float): Int {
        val v = (level.coerceIn(0f, 1f) * FULL).toInt()
        return android.graphics.Color.rgb(v, v, v)
    }

    companion object {
        /** The leaf's texture: [front] on its left half, [back] on its right, each scaled to the paper's size. */
        fun atlas(
            front: Bitmap,
            back: Bitmap,
        ): Bitmap {
            val w = BookConfig.PAPER_TEX_W
            val h = BookConfig.PAPER_TEX_H
            val atlas = createBitmap(w * 2, h)
            val canvas = Canvas(atlas)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(front, null, Rect(0, 0, w, h), paint)
            canvas.drawBitmap(back, null, Rect(w, 0, w * 2, h), paint)
            return atlas
        }

        // The prototype's cover layout, in its 1200 × 1668 design space.
        private const val FRAME_OUTER = 70f
        private const val FRAME_OUTER_W = 7f
        private const val FRAME_INNER = 92f
        private const val FRAME_INNER_W = 2.5f
        private const val CORNER_DIAMOND = 28f
        private const val TEXT_MARGIN = 110f
        private const val TITLE_SIZE = 206f
        private const val TITLE_WEIGHT = 700
        private const val TITLE_OPSZ = 144
        private const val TITLE_Y = 524f
        private const val TITLE_SHADOW_DY = 5f
        private const val RULE_Y = 596f
        private const val RULE_H = 3f
        private const val RULE_W = 180f
        private const val RULE_HALF = 232f
        private const val RULE_DIAMOND = 20f
        private const val EMBLEM_Y = 936f
        private const val EMBLEM_W = 440f
        private const val EMBLEM_FOIL_TOP = 100f
        private const val EMBLEM_FOIL_BOTTOM = 420f
        private const val EMBLEM_PAGES_BOTTOM = 290f
        private const val SUBTITLE_SIZE = 66f
        private const val SUBTITLE_WEIGHT = 600
        private const val SUBTITLE_OPSZ = 72
        private const val SUBTITLE_Y = 1344f
        private const val SUBTITLE_SHADOW_DY = 4f
        private const val MIN_TEXT = 20f
        private const val TEXT_STEP = 2f
        private const val DIAMOND_TURN_DEG = 45f
        private const val DIAMOND_ROUND = 0.14f
        private const val FOIL_STOP_1 = 0.45f
        private const val FOIL_STOP_2 = 0.7f
        private const val CLOTH_MID_STOP = 0.55f
        private const val VIGNETTE_INNER = 0.3f
        private const val VIGNETTE_OUTER = 0.78f
        private const val PAPER_CENTER_Y = 0.45f
        private const val PAPER_MID_STOP = 0.62f
        private const val GUTTER_MID_STOP = 0.45f
        private const val GRAIN_LOW = 120f
        private const val GRAIN_RANGE = 90f
        private const val GRAIN_G = 0.93f
        private const val GRAIN_B = 0.82f
        private const val FULL = 255f
    }
}

/** The front cover's maps: colour at full size, metal and roughness at half. */
internal class CoverMaps(val color: Bitmap, val metal: Bitmap, val rough: Bitmap)
