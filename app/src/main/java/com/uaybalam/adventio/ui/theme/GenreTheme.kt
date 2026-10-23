package com.uaybalam.adventio.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.theme.UiTheme

/**
 * The genre UI themes (docs/ui/mockups/Theater.dc.html `THEMES`, 2026-10-23): what a story's console and screen
 * overlays look like in its genre. The lobby has none: its look stays PicoTheme's ([GenreThemes.of] is null), and so
 * does a story whose genre has no theme. Sizes are the mockups' px at the console's × 1.6 or the screen region's
 * × 1.43 (UiConfig); oklch colors are converted to sRGB once, out-of-gamut channels clipped like the browser.
 */
@Immutable
data class GenreTheme(
    val id: UiTheme,
    val type: GenreType,
    val roles: GenreRoles,
    val accentSoft: Color,
    val accentLine: Color,
    val panel: PanelLook,
    /** The screen's border over the video (`screenBorder`); its corner is [UiTheme.screenCornerDp]. */
    val screenBorder: Color,
    val screenBorderWidth: Dp,
    val button: ButtonLook,
    val card: CardLook,
    /** The companion's portrait (`avatarClip`). */
    val avatarShape: Shape,
    val dots: DotLook,
    /** The hint, countdown and danger chips, the charge pips and the title chip (`chipRadius`). */
    val chipShape: Shape,
    /** Over the console while the run is paused (`pauseBg`). */
    val pauseScrim: Color,
) {
    /** Text and muted text (`text`, `muted`), the accent and the panel's border, as the theme's PicoTheme roles. */
    val text: Color get() = roles.labelPrimary
    val muted: Color get() = roles.labelSecondary
    val accent: Color get() = roles.interaction
    val border: Color get() = roles.dividerLine
}

/**
 * The PicoTheme roles a genre theme sets from the design (AdventioGenreTheme copies them over systemColorScheme, whose
 * other roles stay, labelPrimaryLight included: the overlays on the video use it for light text). [labelPrimary] is
 * `text`, [labelSecondary] `muted`, [interaction] `accent`, [dividerLine] `panelBorder`; [error], [alert] and
 * [passable] are the mockups' fixed danger, hurry and safe colors, the same in every theme.
 */
@Immutable
data class GenreRoles(
    val labelPrimary: Color,
    val labelSecondary: Color,
    val interaction: Color,
    val dividerLine: Color,
    val error: Color,
    val alert: Color,
    val passable: Color,
)

/** A band [from]–[to] in from a shape's edge (CSS `inset 0 0 0 Npx`); bands are drawn in list order. */
@Immutable
data class Band(val color: Color, val from: Dp, val to: Dp)

enum class PanelPattern { NONE, SCAN_LINES, HATCHING }

/** What sits on the console's edge: fantasy's diamond and gold lines, sci-fi's corner brackets, action's slashes. */
enum class PanelDecoration { DIAMOND, BRACKETS, SLASHES }

/** The console panel (`panelBg`, `panelBorder`, `panelRadius`, `panelShadow`), drawn over the console's glass. */
@Immutable
data class PanelLook(
    val corner: Dp,
    /** Top to bottom; the border is the theme's dividerLine. */
    val tint: List<Color>,
    val pattern: PanelPattern = PanelPattern.NONE,
    val patternColor: Color = Color.Transparent,
    /** The pattern repeats every [patternPeriod]; each line or stripe is [patternStripe] wide. */
    val patternPeriod: Dp = 0.dp,
    val patternStripe: Dp = 0.dp,
    val bands: List<Band> = emptyList(),
    /** CSS `inset 0 0 Npx`: a glow fading in from the edge over [innerGlowWidth]. */
    val innerGlow: Color? = null,
    val innerGlowWidth: Dp = 0.dp,
    val decoration: PanelDecoration,
    /** Fantasy's diamond: its gradient (top-left to bottom-right) and its dark and gold rings. */
    val diamond: List<Color> = emptyList(),
)

/**
 * Buttons (`btn*`, `btn2*`, `icon*`). [fill] is one color or a top-to-bottom gradient; [rings] are drawn outside the
 * shape, outermost first (CSS spread shadows); [highlight] is a line just inside the top edge.
 */
@Immutable
data class ButtonLook(
    val shape: Shape,
    val fill: List<Color>,
    val content: Color,
    val rings: List<Band> = emptyList(),
    val highlight: Color? = null,
    val secondaryFill: Color,
    val secondaryBorder: Color?,
    val iconShape: Shape,
)

/**
 * The option cards (`card*`): at rest, hovered (`cardHover*`) and dimmed. Hover draws [hoverFill] and [hoverBorder]
 * and one of the theme's effects: an outer [hoverRing] and [hoverGlow] (fantasy), an [hoverInnerGlow] (sci-fi) or a
 * hard [hoverShadow] to the bottom right (action).
 */
@Immutable
data class CardLook(
    val shape: Shape,
    val fill: List<Color>,
    val border: Color,
    val dimFill: Color,
    val hoverFill: List<Color>,
    val hoverBorder: Color,
    val hoverBorderWidth: Dp,
    val hoverScale: Float,
    val hoverRing: Band? = null,
    val hoverGlow: Color? = null,
    val hoverGlowWidth: Dp = 0.dp,
    val hoverInnerGlow: Color? = null,
    val hoverInnerGlowWidth: Dp = 0.dp,
    val hoverShadow: Color? = null,
    val hoverShadowOffset: Dp = 0.dp,
)

/** The scene dots (`dot*`): [rotation] turns fantasy's squares into diamonds; action's [shape] leans. */
@Immutable
data class DotLook(
    val width: Dp,
    val height: Dp,
    val shape: Shape,
    val gap: Dp,
    val rotation: Float,
    val on: Color,
    val off: Color,
)

/** A style and whether the theme sets it in capitals (CSS `text-transform: uppercase`). */
@Immutable
data class ThemedStyle(val style: TextStyle, val upper: Boolean = false) {
    fun text(value: String): String = if (upper) value.uppercase() else value
}

/** A theme's fonts (`fDisplay`, `fBody`, `fLabel`, `fBtn`, `fCard` with their weights, spacing, case and sizes in px). */
@Immutable
data class GenreFontSpec(
    val display: FontFamily,
    val displayWeight: FontWeight,
    val displaySpacing: Float,
    val displayUpper: Boolean,
    val body: FontFamily,
    val bodyWeight: FontWeight,
    val label: FontFamily,
    val labelWeight: FontWeight,
    val labelSpacing: Float,
    val labelUpper: Boolean,
    val button: FontFamily,
    val buttonWeight: FontWeight,
    val button2Weight: FontWeight,
    val buttonSpacing: Float,
    val buttonUpper: Boolean,
    val cardWeight: FontWeight,
    val namePx: Float,
    val headPx: Float,
    val narrPx: Float,
    val cardPx: Float,
    val buttonPx: Float,
)

/**
 * The story UI's text in a genre theme, at the sizes Theater.dc.html gives each element (px in the comments). Text the
 * mockups leave at the default weight is Medium, the lightest weight they load. Reading text keeps going through
 * AdventioType.reading (UI-15).
 */
@Immutable
class GenreType(spec: GenreFontSpec) {
    /** Narration (narrSize, line-height 1.45) and the companion's rescue or fail line, bold. */
    val narration = TextStyle(fontFamily = spec.body, fontWeight = spec.bodyWeight, fontSize = consoleSp(spec.narrPx), lineHeight = consoleSp(spec.narrPx * NARRATION_LINE))
    val notice = narration.copy(fontWeight = FontWeight.Bold)

    /** The hint (20 px italic 500). */
    val hint = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, fontSize = consoleSp(HINT_PX))

    /** The ability line (15 px). */
    val abilityLine = body(spec, ABILITY_LINE_PX)

    /** The losing note (17 px). */
    val note = body(spec, NOTE_PX)

    /** The pause menu's caption (15 px) and the armed Restart's subtitle (13 px). */
    val caption = body(spec, CAPTION_PX)
    val armedCaption = body(spec, ARMED_CAPTION_PX)

    /** Option text (cardSize, line-height 1.3) and a flipped card's text (17 px 600). */
    val option = TextStyle(fontFamily = spec.body, fontWeight = spec.cardWeight, fontSize = consoleSp(spec.cardPx), lineHeight = consoleSp(spec.cardPx * OPTION_LINE))
    val faceText = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.SemiBold, fontSize = consoleSp(FACE_TEXT_PX))

    /** The countdown's time (500 20px JetBrains Mono in every theme). */
    val countdown = TextStyle(fontFamily = GenreFonts.JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = consoleSp(COUNTDOWN_PX))

    val name = display(spec, spec.namePx)
    val headline = display(spec, spec.headPx).let { it.copy(style = it.style.copy(lineHeight = consoleSp(spec.headPx * HEADLINE_LINE))) }
    val paused = display(spec, PAUSED_PX)

    /** "You press on" (25 px) and "A losing choice" (24 px): no letter spacing. */
    val faceSafe = display(spec, FACE_SAFE_PX, spacing = 0f)
    val faceLosing = display(spec, FACE_LOSING_PX, spacing = 0f)

    /** The avatar's letter when there's no portrait (26 px). */
    val monogram = display(spec, MONOGRAM_PX, spacing = 0f).style

    /** The scene label (15 px) and the "Hint" pill (14 px). */
    val label = label(spec, LABEL_PX)
    val hintLabel = label(spec, HINT_LABEL_PX)

    /** Buttons: primary (btnWeight), secondary (btn2Weight), the ability button (17 px), the armed Restart (18 px). */
    val button = button(spec, spec.buttonPx, spec.buttonWeight)
    val button2 = button(spec, spec.buttonPx, spec.button2Weight)
    val ability = button(spec, ABILITY_PX, spec.button2Weight)
    val armed = button(spec, ARMED_PX, spec.buttonWeight)

    /** The "Danger" chip (15 px) and "Hurry" (16 px): the button font, no letter spacing. */
    val danger = button(spec, DANGER_PX, spec.buttonWeight, spacing = 0f)
    val hurry = button(spec, HURRY_PX, spec.buttonWeight, spacing = 0f)

    /** On the screen region: "Paused" over the video (28 px) and the story's title chip. */
    val screenPaused = ThemedStyle(TextStyle(fontFamily = spec.display, fontWeight = spec.displayWeight, fontSize = screenSp(SCREEN_PAUSED_PX)), spec.displayUpper)
    val titleChip =
        ThemedStyle(
            TextStyle(fontFamily = spec.label, fontWeight = spec.labelWeight, fontSize = screenSp(TITLE_CHIP_PX), letterSpacing = spec.labelSpacing.em),
            spec.labelUpper,
        )

    private fun body(
        spec: GenreFontSpec,
        px: Float,
    ) = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.Medium, fontSize = consoleSp(px))

    private fun display(
        spec: GenreFontSpec,
        px: Float,
        spacing: Float = spec.displaySpacing,
    ) = ThemedStyle(TextStyle(fontFamily = spec.display, fontWeight = spec.displayWeight, fontSize = consoleSp(px), letterSpacing = spacing.em), spec.displayUpper)

    private fun label(
        spec: GenreFontSpec,
        px: Float,
    ) = ThemedStyle(TextStyle(fontFamily = spec.label, fontWeight = spec.labelWeight, fontSize = consoleSp(px), letterSpacing = spec.labelSpacing.em), spec.labelUpper)

    private fun button(
        spec: GenreFontSpec,
        px: Float,
        weight: FontWeight,
        spacing: Float = spec.buttonSpacing,
    ) = ThemedStyle(TextStyle(fontFamily = spec.button, fontWeight = weight, fontSize = consoleSp(px), letterSpacing = spacing.em), spec.buttonUpper)

    private companion object {
        const val NARRATION_LINE = 1.45f
        const val OPTION_LINE = 1.3f
        const val HEADLINE_LINE = 1.05f
        const val HINT_PX = 20f
        const val ABILITY_LINE_PX = 15f
        const val NOTE_PX = 17f
        const val CAPTION_PX = 15f
        const val ARMED_CAPTION_PX = 13f
        const val FACE_TEXT_PX = 17f
        const val COUNTDOWN_PX = 20f
        const val PAUSED_PX = 42f
        const val FACE_SAFE_PX = 25f
        const val FACE_LOSING_PX = 24f
        const val MONOGRAM_PX = 26f
        const val LABEL_PX = 15f
        const val HINT_LABEL_PX = 14f
        const val ABILITY_PX = 17f
        const val ARMED_PX = 18f
        const val DANGER_PX = 15f
        const val HURRY_PX = 16f
        const val SCREEN_PAUSED_PX = 28f
        const val TITLE_CHIP_PX = 16f
    }
}

/**
 * Colors every genre theme draws the same (Theater.dc.html's fixed story states): red is danger, green is safe. The
 * danger and losing border, the safe border and the hurry border are the roles error, passable and alert (GenreRoles).
 */
object GenreFixed {
    val DangerFill = Color(0x52742E2B) // design-style: fixed-figma-color Theater.dc.html danger card oklch(0.40 0.10 25 / .32)
    val DangerChip = Color(0xFFD33A3C) // design-style: fixed-figma-color Theater.dc.html "Danger" chip oklch(0.58 0.19 25)
    val SafeFill = Color(0x99185B37) // design-style: fixed-figma-color Theater.dc.html safe face oklch(0.42 0.09 155 / .6)
    val LosingFill = Color(0xB26F191A) // design-style: fixed-figma-color Theater.dc.html losing face oklch(0.36 0.12 25 / .7)
    val HurryFill = Color(0x8CB45000) // design-style: fixed-figma-color Theater.dc.html Hard chip oklch(0.55 0.15 50 / .55), clipped
    val NoteIcon = Color(0xFFFF6F69) // design-style: fixed-figma-color Theater.dc.html losing note icon oklch(0.72 0.18 25), clipped
    val ArmedFill = Color(0xBFB02A2D) // design-style: fixed-figma-color Theater.dc.html armed Restart oklch(0.50 0.17 25 / .75)
    val ArmedBorder = Color(0xFFFD736D) // design-style: fixed-figma-color Theater.dc.html armed Restart border oklch(0.72 0.17 25)
    val ArmedCaption = Color(0xE0FFFFFF) // design-style: fixed-figma-color Theater.dc.html armed Restart subtitle rgba(255,255,255,.88)
    val AvatarRing = Color(0x59FFFFFF) // design-style: fixed-figma-color Theater.dc.html avatar ring rgba(255,255,255,.35)
    val ScreenDim = Color(0x8C080A0C) // design-style: fixed-figma-color Theater.dc.html paused screen rgba(8,10,12,.55)
    val RingTrack = Color(0x40FFFFFF) // design-style: fixed-figma-color Theater.dc.html countdown ring track rgba(255,255,255,.25)
    val OnDanger = Color(0xFFFFFFFF) // design-style: fixed-figma-color Theater.dc.html icons and ring #fff

    /** 1 px borders; danger, losing and armed borders (2 px); the avatar's ring (2 px); the hovered card's lift (translateY(-10px)). */
    val Hairline = consoleDp(1f)
    val StateBorderWidth = consoleDp(2f)
    val AvatarRingWidth = consoleDp(2f)
    val HoverLift = consoleDp(10f)

    /** The ability button's sides (24 px) and the countdown chip's (20 px right, 12 px left). */
    val AbilityPadding = consoleDp(24f)
}

/** The three genre themes; [of] gives null for the lobby (and any theme without a look), which keeps PicoTheme's. */
object GenreThemes {
    fun of(theme: UiTheme): GenreTheme? =
        when (theme) {
            UiTheme.LOBBY -> null
            UiTheme.FANTASY -> Fantasy
            UiTheme.SCIFI -> Scifi
            UiTheme.ACTION -> Action
        }

    val Fantasy =
        GenreTheme(
            id = UiTheme.FANTASY,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.Cinzel,
                        displayWeight = FontWeight.Bold,
                        displaySpacing = 0.02f,
                        displayUpper = false,
                        body = GenreFonts.AlegreyaSans,
                        bodyWeight = FontWeight.Medium,
                        label = GenreFonts.Cinzel,
                        labelWeight = FontWeight.Bold,
                        labelSpacing = 0.06f,
                        labelUpper = false,
                        button = GenreFonts.Cinzel,
                        buttonWeight = FontWeight.Bold,
                        button2Weight = FontWeight.Bold,
                        buttonSpacing = 0.04f,
                        buttonUpper = false,
                        cardWeight = FontWeight.Bold,
                        namePx = 20f,
                        headPx = 42f,
                        narrPx = 24f,
                        cardPx = 23f,
                        buttonPx = 20f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFF8EEDB), // design-style: fixed-figma-color Theater.dc.html fantasy text #f8eedb
                    labelSecondary = Color(0xCCF8EEDB), // design-style: fixed-figma-color Theater.dc.html fantasy muted rgba(248,238,219,.8)
                    interaction = Color(0xFFF2CC7A), // design-style: fixed-figma-color Theater.dc.html fantasy accent oklch(0.86 0.11 85)
                    dividerLine = Color(0x99E6BD77), // design-style: fixed-figma-color Theater.dc.html fantasy panelBorder oklch(0.82 0.10 80 / .6)
                    error = Color(0xFFFA6863), // design-style: fixed-figma-color Theater.dc.html danger and losing border oklch(0.70 0.18 25)
                    alert = Color(0xB2FFA659), // design-style: fixed-figma-color Theater.dc.html Hard chip border oklch(0.80 0.14 60 / .7)
                    passable = Color(0xFF63D18F), // design-style: fixed-figma-color Theater.dc.html safe face border oklch(0.78 0.14 155)
                ),
            accentSoft = Color(0x38C69449), // design-style: fixed-figma-color Theater.dc.html fantasy accentSoft oklch(0.70 0.11 75 / .22)
            accentLine = Color(0x99EBC573), // design-style: fixed-figma-color Theater.dc.html fantasy accentLine oklch(0.84 0.11 85 / .6)
            panel =
                PanelLook(
                    corner = UiConfig.FANTASY_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xB83E2A16), // design-style: fixed-figma-color Theater.dc.html fantasy panelBg rgba(62,42,22,.72)
                            Color(0xCC22160C), // design-style: fixed-figma-color Theater.dc.html fantasy panelBg rgba(34,22,12,.80)
                        ),
                    bands =
                        listOf(
                            Band(Color(0x40E6BD77), 0.dp, consoleDp(8f)), // design-style: fixed-figma-color Theater.dc.html fantasy panelShadow oklch(0.82 0.10 80 / .25)
                            Band(Color(0x59180F06), 0.dp, consoleDp(7f)), // design-style: fixed-figma-color Theater.dc.html fantasy panelShadow rgba(24,15,6,.35)
                        ),
                    decoration = PanelDecoration.DIAMOND,
                    diamond =
                        listOf(
                            Color(0xFFFCE39F), // design-style: fixed-figma-color Theater.dc.html fantasy diamond oklch(0.92 0.09 90)
                            Color(0xFFBD853F), // design-style: fixed-figma-color Theater.dc.html fantasy diamond oklch(0.66 0.11 70)
                            Color(0xEB22160C), // design-style: fixed-figma-color Theater.dc.html fantasy diamond ring rgba(34,22,12,.92)
                            Color(0xA6E6BD77), // design-style: fixed-figma-color Theater.dc.html fantasy diamond ring oklch(0.82 0.10 80 / .65)
                        ),
                ),
            screenBorder = Color(0x99E6BD77), // design-style: fixed-figma-color Theater.dc.html fantasy screenBorder oklch(0.82 0.10 80 / .6)
            screenBorderWidth = screenDp(2f),
            button =
                ButtonLook(
                    shape = RoundedCornerShape(consoleDp(14f)),
                    fill =
                        listOf(
                            Color(0xFFFADB90), // design-style: fixed-figma-color Theater.dc.html fantasy btnBg oklch(0.90 0.10 88)
                            Color(0xFFD39747), // design-style: fixed-figma-color Theater.dc.html fantasy btnBg oklch(0.72 0.12 72)
                        ),
                    content = Color(0xFF2A1907), // design-style: fixed-figma-color Theater.dc.html fantasy btnText #2a1907
                    rings =
                        listOf(
                            Band(Color(0x8CEBC573), 0.dp, consoleDp(3f)), // design-style: fixed-figma-color Theater.dc.html fantasy btnShadow oklch(0.84 0.11 85 / .55)
                            Band(Color(0xB2221406), 0.dp, consoleDp(2f)), // design-style: fixed-figma-color Theater.dc.html fantasy btnShadow rgba(34,20,6,.7)
                        ),
                    highlight = Color(0x8CFFFFFF), // design-style: fixed-figma-color Theater.dc.html fantasy btnShadow inset rgba(255,255,255,.55)
                    secondaryFill = Color(0x14FFE2AA), // design-style: fixed-figma-color Theater.dc.html fantasy btn2Bg rgba(255,226,170,.08)
                    secondaryBorder = Color(0x8CE6BD77), // design-style: fixed-figma-color Theater.dc.html fantasy btn2Border oklch(0.82 0.10 80 / .55)
                    iconShape = CircleShape,
                ),
            card =
                CardLook(
                    shape = RoundedCornerShape(consoleDp(18f)),
                    fill =
                        listOf(
                            Color(0x1AFFE8BE), // design-style: fixed-figma-color Theater.dc.html fantasy cardBg rgba(255,232,190,.10)
                            Color(0x0AFFE8BE), // design-style: fixed-figma-color Theater.dc.html fantasy cardBg rgba(255,232,190,.04)
                        ),
                    border = Color(0x61E6BD77), // design-style: fixed-figma-color Theater.dc.html fantasy cardBorder oklch(0.82 0.10 80 / .38)
                    dimFill = Color(0x08FFE8BE), // design-style: fixed-figma-color Theater.dc.html fantasy cardDimBg rgba(255,232,190,.03)
                    hoverFill =
                        listOf(
                            Color(0x42FFD282), // design-style: fixed-figma-color Theater.dc.html fantasy cardHoverBg rgba(255,210,130,.26)
                            Color(0x1AFFD282), // design-style: fixed-figma-color Theater.dc.html fantasy cardHoverBg rgba(255,210,130,.10)
                        ),
                    hoverBorder = Color(0xFFF5CB70), // design-style: fixed-figma-color Theater.dc.html fantasy cardHoverBorder oklch(0.86 0.12 85)
                    hoverBorderWidth = consoleDp(2f),
                    hoverScale = HOVER_SCALE,
                    hoverRing = Band(Color(0x24E8BE62), 0.dp, consoleDp(6f)), // design-style: fixed-figma-color Theater.dc.html fantasy cardHoverShadow oklch(0.82 0.12 85 / .14)
                    hoverGlow = Color(0x59E9B452), // design-style: fixed-figma-color Theater.dc.html fantasy cardHoverShadow oklch(0.80 0.13 80 / .35)
                    hoverGlowWidth = consoleDp(34f),
                ),
            avatarShape = CircleShape,
            dots =
                DotLook(
                    width = consoleDp(13f),
                    height = consoleDp(13f),
                    shape = RoundedCornerShape(consoleDp(3f)),
                    gap = consoleDp(12f),
                    rotation = DIAMOND_TURN,
                    on = Color(0xFFF2CC7A), // design-style: fixed-figma-color Theater.dc.html fantasy dotOn oklch(0.86 0.11 85)
                    off = Color(0x38F8EEDB), // design-style: fixed-figma-color Theater.dc.html fantasy dotOff rgba(248,238,219,.22)
                ),
            chipShape = RoundedCornerShape(consoleDp(10f)),
            pauseScrim = Color(0xD61E1309), // design-style: fixed-figma-color Theater.dc.html fantasy pauseBg rgba(30,19,9,.84)
        )

    val Scifi =
        GenreTheme(
            id = UiTheme.SCIFI,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.ChakraPetch,
                        displayWeight = FontWeight.Bold,
                        displaySpacing = 0.04f,
                        displayUpper = true,
                        body = GenreFonts.IbmPlexSans,
                        bodyWeight = FontWeight.Medium,
                        label = GenreFonts.JetBrainsMono,
                        labelWeight = FontWeight.Medium,
                        labelSpacing = 0.12f,
                        labelUpper = true,
                        button = GenreFonts.ChakraPetch,
                        buttonWeight = FontWeight.Bold,
                        button2Weight = FontWeight.SemiBold,
                        buttonSpacing = 0.1f,
                        buttonUpper = true,
                        cardWeight = FontWeight.SemiBold,
                        namePx = 19f,
                        headPx = 40f,
                        narrPx = 22f,
                        cardPx = 21f,
                        buttonPx = 19f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFE8F7FF), // design-style: fixed-figma-color Theater.dc.html scifi text #e8f7ff
                    labelSecondary = Color(0xCCCCEAFF), // design-style: fixed-figma-color Theater.dc.html scifi muted rgba(204,234,255,.8)
                    interaction = Color(0xFF5FE6FC), // design-style: fixed-figma-color Theater.dc.html scifi accent oklch(0.86 0.12 210)
                    dividerLine = Color(0x806ADDF7), // design-style: fixed-figma-color Theater.dc.html scifi panelBorder oklch(0.84 0.11 215 / .5)
                    error = Color(0xFFFA6863), // design-style: fixed-figma-color Theater.dc.html danger and losing border oklch(0.70 0.18 25)
                    alert = Color(0xB2FFA659), // design-style: fixed-figma-color Theater.dc.html Hard chip border oklch(0.80 0.14 60 / .7)
                    passable = Color(0xFF63D18F), // design-style: fixed-figma-color Theater.dc.html safe face border oklch(0.78 0.14 155)
                ),
            accentSoft = Color(0x3325AFD2), // design-style: fixed-figma-color Theater.dc.html scifi accentSoft oklch(0.70 0.12 220 / .2)
            accentLine = Color(0x9958E0F6), // design-style: fixed-figma-color Theater.dc.html scifi accentLine oklch(0.84 0.12 210 / .6)
            panel =
                PanelLook(
                    corner = UiConfig.SCIFI_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xB8081E32), // design-style: fixed-figma-color Theater.dc.html scifi panelBg rgba(8,30,50,.72)
                            Color(0xD104101C), // design-style: fixed-figma-color Theater.dc.html scifi panelBg rgba(4,16,28,.82)
                        ),
                    pattern = PanelPattern.SCAN_LINES,
                    patternColor = Color(0x0978DCFF), // design-style: fixed-figma-color Theater.dc.html scifi scan lines rgba(120,220,255,.035)
                    patternPeriod = consoleDp(4f),
                    patternStripe = consoleDp(1f),
                    innerGlow = Color(0x1A3CB4FF), // design-style: fixed-figma-color Theater.dc.html scifi panelShadow rgba(60,180,255,.10)
                    innerGlowWidth = consoleDp(40f),
                    decoration = PanelDecoration.BRACKETS,
                ),
            screenBorder = Color(0x996ADDF7), // design-style: fixed-figma-color Theater.dc.html scifi screenBorder oklch(0.84 0.11 215 / .6)
            screenBorderWidth = screenDp(1f),
            button =
                ButtonLook(
                    shape = ChamferShape(consoleDp(14f)),
                    fill = listOf(Color(0xFF5FE6FC)), // design-style: fixed-figma-color Theater.dc.html scifi btnBg oklch(0.86 0.12 210)
                    content = Color(0xFF03141F), // design-style: fixed-figma-color Theater.dc.html scifi btnText #03141f
                    secondaryFill = Color(0x1A78DCFF), // design-style: fixed-figma-color Theater.dc.html scifi btn2Bg rgba(120,220,255,.10)
                    secondaryBorder = Color(0xA66ADDF7), // design-style: fixed-figma-color Theater.dc.html scifi btn2Border oklch(0.84 0.11 215 / .65)
                    iconShape = ChamferShape(consoleDp(12f)),
                ),
            card =
                CardLook(
                    shape = ChamferShape(consoleDp(20f)),
                    fill = listOf(Color(0x0F78D2FF)), // design-style: fixed-figma-color Theater.dc.html scifi cardBg rgba(120,210,255,.06)
                    border = Color(0x596ADDF7), // design-style: fixed-figma-color Theater.dc.html scifi cardBorder oklch(0.84 0.11 215 / .35)
                    dimFill = Color(0x0878D2FF), // design-style: fixed-figma-color Theater.dc.html scifi cardDimBg rgba(120,210,255,.03)
                    hoverFill =
                        listOf(
                            Color(0x3D78DCFF), // design-style: fixed-figma-color Theater.dc.html scifi cardHoverBg rgba(120,220,255,.24)
                            Color(0x1A78DCFF), // design-style: fixed-figma-color Theater.dc.html scifi cardHoverBg rgba(120,220,255,.10)
                        ),
                    hoverBorder = Color(0xFF65EEFD), // design-style: fixed-figma-color Theater.dc.html scifi cardHoverBorder oklch(0.88 0.12 205)
                    hoverBorderWidth = consoleDp(2f),
                    hoverScale = 1f,
                    hoverInnerGlow = Color(0x595AD2FF), // design-style: fixed-figma-color Theater.dc.html scifi cardHoverShadow rgba(90,210,255,.35)
                    hoverInnerGlowWidth = consoleDp(28f),
                ),
            avatarShape = GenreShapes.Hexagon,
            dots =
                DotLook(
                    width = consoleDp(30f),
                    height = consoleDp(6f),
                    shape = RectangleShape,
                    gap = consoleDp(4f),
                    rotation = 0f,
                    on = Color(0xFF5FE6FC), // design-style: fixed-figma-color Theater.dc.html scifi dotOn oklch(0.86 0.12 210)
                    off = Color(0x38A0DCFF), // design-style: fixed-figma-color Theater.dc.html scifi dotOff rgba(160,220,255,.22)
                ),
            chipShape = RectangleShape,
            pauseScrim = Color(0xE0040E18), // design-style: fixed-figma-color Theater.dc.html scifi pauseBg rgba(4,14,24,.88)
        )

    val Action =
        GenreTheme(
            id = UiTheme.ACTION,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.Anton,
                        displayWeight = FontWeight.Normal,
                        displaySpacing = 0.03f,
                        displayUpper = true,
                        body = GenreFonts.BarlowSemiCondensed,
                        bodyWeight = FontWeight.SemiBold,
                        label = GenreFonts.BarlowSemiCondensed,
                        labelWeight = FontWeight.Bold,
                        labelSpacing = 0.12f,
                        labelUpper = true,
                        button = GenreFonts.Anton,
                        buttonWeight = FontWeight.Normal,
                        button2Weight = FontWeight.Normal,
                        buttonSpacing = 0.06f,
                        buttonUpper = true,
                        cardWeight = FontWeight.Bold,
                        namePx = 22f,
                        headPx = 56f,
                        narrPx = 25f,
                        cardPx = 23f,
                        buttonPx = 22f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFFFFFFF), // design-style: fixed-figma-color Theater.dc.html action text #fff
                    labelSecondary = Color(0xC7FFFFFF), // design-style: fixed-figma-color Theater.dc.html action muted rgba(255,255,255,.78)
                    interaction = Color(0xFFFF8A2B), // design-style: fixed-figma-color Theater.dc.html action accent oklch(0.76 0.18 52), clipped
                    dividerLine = Color(0x24FFFFFF), // design-style: fixed-figma-color Theater.dc.html action panelBorder rgba(255,255,255,.14)
                    error = Color(0xFFFA6863), // design-style: fixed-figma-color Theater.dc.html danger and losing border oklch(0.70 0.18 25)
                    alert = Color(0xB2FFA659), // design-style: fixed-figma-color Theater.dc.html Hard chip border oklch(0.80 0.14 60 / .7)
                    passable = Color(0xFF63D18F), // design-style: fixed-figma-color Theater.dc.html safe face border oklch(0.78 0.14 155)
                ),
            accentSoft = Color(0x38EF7926), // design-style: fixed-figma-color Theater.dc.html action accentSoft oklch(0.70 0.17 50 / .22)
            accentLine = Color(0xB2FF8A2B), // design-style: fixed-figma-color Theater.dc.html action accentLine oklch(0.76 0.18 52 / .7), clipped
            panel =
                PanelLook(
                    corner = UiConfig.ACTION_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xD11C1814), // design-style: fixed-figma-color Theater.dc.html action panelBg rgba(28,24,20,.82)
                            Color(0xE00C0A08), // design-style: fixed-figma-color Theater.dc.html action panelBg rgba(12,10,8,.88)
                        ),
                    pattern = PanelPattern.HATCHING,
                    patternColor = Color(0x06FFFFFF), // design-style: fixed-figma-color Theater.dc.html action hatching rgba(255,255,255,.025)
                    patternPeriod = consoleDp(28f),
                    patternStripe = consoleDp(14f),
                    decoration = PanelDecoration.SLASHES,
                ),
            screenBorder = Color(0x33FFFFFF), // design-style: fixed-figma-color Theater.dc.html action screenBorder rgba(255,255,255,.2)
            screenBorderWidth = screenDp(1f),
            button =
                ButtonLook(
                    shape = ParallelogramShape(consoleDp(16f)),
                    fill = listOf(Color(0xFFFF8A2B)), // design-style: fixed-figma-color Theater.dc.html action btnBg oklch(0.76 0.18 52), clipped
                    content = Color(0xFF140C04), // design-style: fixed-figma-color Theater.dc.html action btnText #140c04
                    secondaryFill = Color(0x29FFFFFF), // design-style: fixed-figma-color Theater.dc.html action btn2Bg rgba(255,255,255,.16)
                    secondaryBorder = null,
                    iconShape = RoundedCornerShape(consoleDp(4f)),
                ),
            card =
                CardLook(
                    shape = RoundedCornerShape(consoleDp(4f)),
                    fill = listOf(Color(0x0FFFFFFF)), // design-style: fixed-figma-color Theater.dc.html action cardBg rgba(255,255,255,.06)
                    border = Color(0x24FFFFFF), // design-style: fixed-figma-color Theater.dc.html action cardBorder rgba(255,255,255,.14)
                    dimFill = Color(0x08FFFFFF), // design-style: fixed-figma-color Theater.dc.html action cardDimBg rgba(255,255,255,.03)
                    hoverFill = listOf(Color(0x29FF8C28)), // design-style: fixed-figma-color Theater.dc.html action cardHoverBg rgba(255,140,40,.16)
                    hoverBorder = Color(0xFFFF8A2B), // design-style: fixed-figma-color Theater.dc.html action cardHoverBorder oklch(0.76 0.18 52), clipped
                    hoverBorderWidth = consoleDp(3f),
                    hoverScale = HOVER_SCALE,
                    hoverShadow = Color(0x99F0772D), // design-style: fixed-figma-color Theater.dc.html action cardHoverShadow oklch(0.70 0.17 48 / .6)
                    hoverShadowOffset = consoleDp(7f),
                ),
            avatarShape = GenreShapes.Slant,
            dots =
                DotLook(
                    width = consoleDp(34f),
                    height = consoleDp(8f),
                    shape = ParallelogramShape(consoleDp(8f * SKEW_24)),
                    gap = consoleDp(6f),
                    rotation = 0f,
                    on = Color(0xFFFF8A2B), // design-style: fixed-figma-color Theater.dc.html action dotOn oklch(0.76 0.18 52), clipped
                    off = Color(0x38FFFFFF), // design-style: fixed-figma-color Theater.dc.html action dotOff rgba(255,255,255,.22)
                ),
            chipShape = RectangleShape,
            pauseScrim = Color(0xE60C0A08), // design-style: fixed-figma-color Theater.dc.html action pauseBg rgba(12,10,8,.9)
        )
}

/** Where Theater.dc.html puts the console's decorations, relative to its edges (px at × 1.6). */
object GenreOrnaments {
    /** Fantasy: a 20 px diamond whose top is 11 px above the edge, ringed 3 px dark and 1 px gold beyond. */
    val DiamondSize = consoleDp(20f)
    val DiamondTop = consoleDp(-11f)
    val DiamondDarkRing = consoleDp(3f)
    val DiamondGoldRing = consoleDp(4f)

    /** Fantasy: 1 px gold lines on the top edge, 160 px long, from 30 px either side of the center outward. */
    val LineGap = consoleDp(30f)
    val LineLength = consoleDp(160f)
    val LineWidth = consoleDp(1f)

    /** Sci-fi: 36 px corner brackets, 3 px thick, 7 px outside each corner. */
    val BracketSize = consoleDp(36f)
    val BracketWidth = consoleDp(3f)
    val BracketOutset = consoleDp(7f)

    /** Action: two 8 px slashes 4 px above the top edge (start and length), skewed -30°. */
    val SlashTop = consoleDp(-4f)
    val SlashHeight = consoleDp(8f)
    val Slashes = listOf(consoleDp(44f) to consoleDp(150f), consoleDp(204f) to consoleDp(26f))

    /** tan(30°). */
    const val SLASH_SKEW = 0.5774f

    /** Blurred glows (CSS `0 0 Npx`) are drawn as this many rings, half the color at the edge fading to none. */
    const val GLOW_RINGS = 12
    const val GLOW_EDGE_ALPHA = 0.5f
}

/** The mockups' console px at × 1.6, and the screen region's at × 1.43 (UiConfig). */
fun consoleDp(px: Float): Dp = (px * CONSOLE_SCALE).dp

fun consoleSp(px: Float): TextUnit = (px * CONSOLE_SCALE).sp

fun screenDp(px: Float): Dp = (px * SCREEN_SCALE).dp

fun screenSp(px: Float): TextUnit = (px * SCREEN_SCALE).sp

private const val CONSOLE_SCALE = 1.6f
private const val SCREEN_SCALE = 1600f / 1120f

/** cardHoverTransform's scale(1.03); sci-fi's hover only lifts. */
private const val HOVER_SCALE = 1.03f

/** Fantasy's dots: rotate(45deg). */
private const val DIAMOND_TURN = 45f

/** tan(24°): action's dots lean by skewX(-24deg), so the slant is the height × this. */
private const val SKEW_24 = 0.4452f
