package com.uaybalam.adventio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BookUiConfig

/**
 * The storybook lobby's look (2026-11-16, Claude Design's prototype): a navy cloth-bound book with cream pages and a
 * paper console under it. Colours, fonts and type live here only; the book's 3D parts paint with the same colours
 * (BookArt). Fraunces and Literata are Google Fonts (SIL OFL 1.1, licences in assets/licenses/fonts), variable, so each
 * weight is the same file with its `wght` axis set (GenreFonts explains why that needs Font's variationSettings).
 */
object Storybook {
    val Ink = Color(0xFF342215) // design-style: fixed-figma-color storybook prototype --ink
    val Ink2 = Color(0xFF5F4B3D) // design-style: fixed-figma-color storybook prototype --ink-2
    val Navy = Color(0xFF212F4F) // design-style: fixed-figma-color storybook prototype --navy
    val NavyHover = Color(0xFF2A3B62) // design-style: fixed-figma-color storybook prototype .btn-primary:hover
    val NavyShadow = Color(0xFF141C33) // design-style: fixed-figma-color storybook prototype .btn-primary edge #141c33
    val Cream = Color(0xFFF7EFE0) // design-style: fixed-figma-color storybook prototype --cream
    val Card = Color(0xFFF7F1E2) // design-style: fixed-figma-color storybook prototype CARD
    val CardHi = Color(0xFFFCF9F0) // design-style: fixed-figma-color storybook prototype CARD_HI
    val Red = Color(0xFFAF2B25) // design-style: fixed-figma-color storybook prototype RED
    val Toggle = Color(0xFFE8DCC7) // design-style: fixed-figma-color storybook prototype toggle track

    val PaperLight = Color(0xFFF8F0E0) // design-style: fixed-figma-color storybook prototype paper() stop 0
    val PaperMid = Color(0xFFF1E5CF) // design-style: fixed-figma-color storybook prototype paper() stop .62
    val PaperDark = Color(0xFFE3D2B6) // design-style: fixed-figma-color storybook prototype paper() stop 1
    val ConsoleLight = Color(0xFFF8F1E3) // design-style: fixed-figma-color storybook prototype .console gradient #f8f1e3
    val ConsoleMid = Color(0xFFF0E4CD) // design-style: fixed-figma-color storybook prototype .console gradient #f0e4cd
    val ConsoleDark = Color(0xFFE8D9C0) // design-style: fixed-figma-color storybook prototype .console gradient #e8d9c0
    val ConsoleRing = Color(0xEBF4EBD9) // design-style: fixed-figma-color storybook prototype .console ring rgba(244,235,217,.92)

    val FoilLight = Color(0xFFF7E3A6) // design-style: fixed-figma-color storybook prototype foilGrad stop 0
    val Foil = Color(0xFFD9AE5E) // design-style: fixed-figma-color storybook prototype foilGrad stop .45
    val FoilShine = Color(0xFFF0D48C) // design-style: fixed-figma-color storybook prototype foilGrad stop .7
    val FoilDark = Color(0xFFB8893E) // design-style: fixed-figma-color storybook prototype foilGrad stop 1
    val FoilBlock = Color(0xFFA9813D) // design-style: fixed-figma-color storybook prototype emblem foil block #a9813d
    val FoilLines = Navy.copy(alpha = 0.55f)
    val TextShadow = Color.Black.copy(alpha = 0.4f)
    val Edge = Color(0xFFE9DDC6) // design-style: fixed-figma-color storybook prototype edgeTex rgb(246,234,212)
    val ClothLight = Color(0xFF2D3C63) // design-style: fixed-figma-color storybook prototype cloth() stop 0
    val Cloth = Color(0xFF1F2B48) // design-style: fixed-figma-color storybook prototype cloth() stop .55
    val ClothDark = Color(0xFF17203A) // design-style: fixed-figma-color storybook prototype cloth() stop 1

    /** The genre ribbons, also the emblem's tails. */
    val RibbonFantasy = Color(0xFFD9A441) // design-style: fixed-figma-color storybook prototype RIB.fantasy
    val RibbonScifi = Color(0xFF3B7CC0) // design-style: fixed-figma-color storybook prototype RIB.scifi
    val RibbonAction = Color(0xFFD65A2C) // design-style: fixed-figma-color storybook prototype RIB.action

    val InkLine = Ink.copy(alpha = 0.22f)
    val InkBorder = Ink.copy(alpha = 0.4f)
    val ConsoleEdge = Ink.copy(alpha = 0.3f)
    val CreamRing = Cream.copy(alpha = 0.4f)
    val InkFaint = Ink.copy(alpha = 0.45f)
    val InkHover = Ink.copy(alpha = 0.07f)
    val NavyHoverRing = Navy.copy(alpha = 0.55f)
    val GutterShade = Ink.copy(alpha = 0.16f)
    val GutterSoft = Ink.copy(alpha = 0.05f)

    fun ribbon(genreId: String?): Color =
        when (genreId) {
            "FANTASY" -> RibbonFantasy
            "SCIFI" -> RibbonScifi
            "ACTION" -> RibbonAction
            else -> Navy
        }

    /** The page's paper: a soft radial light from the middle to warm edges. */
    fun paper(width: Float, height: Float): Brush =
        Brush.radialGradient(
            0f to PaperLight,
            0.62f to PaperMid,
            1f to PaperDark,
            center = Offset(width / 2, height * 0.45f),
            radius = height * BookUiConfig.PAPER_GRADIENT_RADIUS,
        )

    /** The console's paper, lit from its top. */
    fun consolePaper(width: Float, height: Float): Brush =
        Brush.radialGradient(
            0f to ConsoleLight,
            0.65f to ConsoleMid,
            1f to ConsoleDark,
            center = Offset(width / 2, 0f),
            radius = maxOf(width, height),
        )

    /** The gutter's shadow on a page, darkest at the spine ([spineOnRight] for a left page). */
    fun gutter(spineOnRight: Boolean, width: Float, shadow: Float): Brush {
        val stops = arrayOf(0f to GutterShade, 0.45f to GutterSoft, 1f to Color.Transparent)
        return if (spineOnRight) {
            Brush.horizontalGradient(*stops, startX = width, endX = width - shadow)
        } else {
            Brush.horizontalGradient(*stops, startX = 0f, endX = shadow)
        }
    }

    /** Gold foil, top to bottom. */
    fun foil(height: Float): Brush =
        Brush.verticalGradient(0f to FoilLight, 0.45f to Foil, 0.7f to FoilShine, 1f to FoilDark, startY = 0f, endY = height)
}

object StorybookFonts {
    val Fraunces =
        FontFamily(
            variable(R.font.fraunces_variable, FontWeight.SemiBold),
            variable(R.font.fraunces_variable, FontWeight.Bold),
            variable(R.font.fraunces_italic_variable, FontWeight.Medium, FontStyle.Italic),
            variable(R.font.fraunces_italic_variable, FontWeight.SemiBold, FontStyle.Italic),
        )

    val Literata =
        FontFamily(
            variable(R.font.literata_variable, FontWeight.Normal),
            variable(R.font.literata_variable, FontWeight.Medium),
            variable(R.font.literata_variable, FontWeight.SemiBold),
            variable(R.font.literata_variable, FontWeight.Bold),
            variable(R.font.literata_italic_variable, FontWeight.Medium, FontStyle.Italic),
            variable(R.font.literata_italic_variable, FontWeight.SemiBold, FontStyle.Italic),
        )

    /**
     * One page style's face (2026-11-17): Fraunces ([display]) or Literata at the optical size the prototype's browser
     * drew it at. CSS sets a variable font's `opsz` axis to the type's size in px (font-optical-sizing: auto), and the
     * prototype drew its pages 1200 px wide, so a page style of s sp was drawn at s / PROTO_DP px. Left at their
     * defaults (opsz 9 and 12, the small-text cuts), both faces set wider and heavier than the design; the font clamps a
     * size past its axis (Fraunces 9–144, Literata 7–72). The cover's painted type sets its own (BookArt).
     */
    fun page(
        display: Boolean,
        weight: FontWeight,
        italic: Boolean,
        sizeSp: Float,
    ): FontFamily {
        val res =
            when {
                display && italic -> R.font.fraunces_italic_variable
                display -> R.font.fraunces_variable
                italic -> R.font.literata_italic_variable
                else -> R.font.literata_variable
            }
        return FontFamily(variable(res, weight, if (italic) FontStyle.Italic else FontStyle.Normal, sizeSp / BookUiConfig.PROTO_DP))
    }

    @OptIn(ExperimentalTextApi::class)
    private fun variable(
        resId: Int,
        weight: FontWeight,
        style: FontStyle = FontStyle.Normal,
        opticalSize: Float? = null,
    ): Font {
        val axes = listOfNotNull(FontVariation.weight(weight.weight), opticalSize?.let { FontVariation.Setting(OPSZ, it) })
        return Font(resId, weight, style, variationSettings = FontVariation.Settings(*axes.toTypedArray()))
    }

    private const val OPSZ = "opsz"
}

/**
 * The book's text styles. The pages' faces sit at the prototype's optical sizes ([StorybookFonts.page]); the console
 * keeps the shared families. Reading text goes through [reading] so the Text size setting grows it (UI-15).
 */
object StorybookType {
    private fun display(
        size: Float,
        weight: FontWeight = FontWeight.Bold,
        italic: Boolean = false,
        family: FontFamily = StorybookFonts.page(display = true, weight, italic, size),
    ) = TextStyle(fontFamily = family, fontWeight = weight, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, fontSize = size.sp)

    private fun body(
        size: Float,
        weight: FontWeight = FontWeight.Normal,
        italic: Boolean = false,
        line: Float? = null,
        family: FontFamily = StorybookFonts.page(display = false, weight, italic, size),
    ) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = line?.sp ?: (size * LINE_RATIO).sp,
    )

    val Kicker = body(BookUiConfig.KICKER_SP, FontWeight.Bold).copy(letterSpacing = BookUiConfig.PAGE_KICKER_TRACKING_EM.em)
    val Title = display(BookUiConfig.TITLE_SP)
    val Body = body(BookUiConfig.BODY_SP, line = BookUiConfig.BODY_LINE_SP)
    val Section = body(BookUiConfig.SECTION_SP, FontWeight.Bold).copy(letterSpacing = BookUiConfig.SECTION_TRACKING_EM.em)
    val Item = body(BookUiConfig.ITEM_SP, FontWeight.Medium, line = BookUiConfig.ITEM_LINE_SP)
    val Numeral = display(BookUiConfig.ITEM_NUMERAL_SP)
    val Folio = display(BookUiConfig.FOLIO_SP, FontWeight.SemiBold)

    val GenreName = display(BookUiConfig.GENRE_NAME_SP)
    val Tagline = body(BookUiConfig.GENRE_TAG_SP, FontWeight.Medium, italic = true)
    val Won = body(BookUiConfig.WON_SP, FontWeight.SemiBold)
    val StoryTitle = display(BookUiConfig.STORY_TITLE_SP)
    val Blurb = body(BookUiConfig.STORY_BLURB_SP)
    val Stamp = body(BookUiConfig.STAMP_SP, FontWeight.Bold).copy(letterSpacing = BookUiConfig.KICKER_TRACKING_EM.em)
    val CompanionName = display(BookUiConfig.COMPANION_NAME_SP)
    val Ability = body(BookUiConfig.COMPANION_ABILITY_SP, FontWeight.SemiBold, italic = true)
    val AbilityText = body(BookUiConfig.COMPANION_DESC_SP)

    val SettingsTitle = display(BookUiConfig.SETTINGS_TITLE_SP)
    val SettingsSubtitle = body(BookUiConfig.GENRE_TAG_SP, FontWeight.Medium, italic = true)
    val SettingLabel = body(BookUiConfig.SETTING_LABEL_SP, FontWeight.SemiBold)
    val SettingCaption = body(BookUiConfig.SETTING_CAPTION_SP)
    val Segment = body(BookUiConfig.SEGMENT_SP, FontWeight.SemiBold)
    val SegmentSelected = body(BookUiConfig.SEGMENT_SP, FontWeight.Bold)
    val AboutTagline = display(BookUiConfig.ABOUT_TAGLINE_SP, FontWeight.SemiBold, italic = true)

    /** The console (AdventioType.ConsoleSp sizes): its kicker, head and sub, the hint, the buttons. */
    val ConsoleKicker =
        body(AdventioType.ConsoleSp.LABEL_MEDIUM, FontWeight.Bold, family = StorybookFonts.Literata).copy(letterSpacing = BookUiConfig.KICKER_TRACKING_EM.em)
    val ConsoleHead = display(AdventioType.ConsoleSp.DISPLAY_MEDIUM, family = StorybookFonts.Fraunces)
    val ConsoleSub = body(AdventioType.ConsoleSp.BODY_MEDIUM, FontWeight.Medium, italic = true, family = StorybookFonts.Literata)
    val ConsoleHint = body(AdventioType.ConsoleSp.BODY_MEDIUM, FontWeight.Medium, family = StorybookFonts.Literata)
    val ConsoleButton = body(AdventioType.ConsoleSp.TITLE_LARGE, FontWeight.Bold, family = StorybookFonts.Literata)
    val ConsoleButtonSub = body(AdventioType.ConsoleSp.LABEL_MEDIUM, FontWeight.Medium, italic = true, family = StorybookFonts.Literata)

    /** UI-15: a page's reading text at the Text size setting. */
    @Composable
    @ReadOnlyComposable
    fun reading(style: TextStyle): TextStyle = AdventioType.reading(style)

    private const val LINE_RATIO = 1.35f
}
