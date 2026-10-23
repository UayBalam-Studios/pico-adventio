package com.uaybalam.adventio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.data.art.BitmapCache
import com.uaybalam.adventio.ui.common.LocalBitmapCache

/**
 * PicoTheme with its type roles scaled for the theater window. The PRD sets the body role at 26 sp (UI-09)
 * and PICO's bodyLarge is 16 sp, so every role is multiplied by 26/16; the roles and their weights stay
 * PICO's. The PRD-role → PicoTheme-role mapping is recorded in CLAUDE.md:
 * display → displayLarge, headline → displayMedium, title → displaySmall, body → bodyLarge,
 * label → labelLarge, caption → bodySmall.
 *
 * The console has its own sizes ([LocalConsoleTypography], the mockups' console at × 1.6): [ConsoleTheme] swaps
 * them in, so its composables keep using the same roles.
 */
@Composable
fun AdventioTheme(content: @Composable () -> Unit) {
    // PICO's default Typography is only reachable through composition (its factory is internal in 6.1.9).
    PicoTheme {
        val picoTypography = PicoTheme.typography
        val typography = remember(picoTypography) { picoTypography.scaledBy(AdventioType.THEATER_SCALE) }
        val console = remember(picoTypography) { picoTypography.consoleSized() }
        CompositionLocalProvider(LocalConsoleTypography provides console) {
            PicoTheme(typography = typography, content = content)
        }
    }
}

/** The console's type roles (UI-09), sized by [AdventioType.ConsoleSp]. */
val LocalConsoleTypography = staticCompositionLocalOf<Typography?> { null }

/**
 * Gives [content] the console's type sizes; the colors and everything else stay the theater's. The current color
 * scheme is passed on, since PicoTheme's default would put the system's back over a genre theme's (2026-10-23).
 */
@Composable
fun ConsoleTheme(content: @Composable () -> Unit) {
    val console = LocalConsoleTypography.current
    if (console == null) content() else PicoTheme(colorScheme = PicoTheme.colorScheme, typography = console, content = content)
}

/** UI-15 Text size: the factor (1.0, 1.25 or 1.5) for narration, option text and lobby body text. */
val LocalTextScale = compositionLocalOf { SettingsConfig.DEFAULT_TEXT_SCALE }

/** D-23 Reduce motion: option cards crossfade instead of flipping, and the thumbnail and title fades are instant. */
val LocalReduceMotion = compositionLocalOf { false }

/** Provides the two saved reading settings (FR-23) and the shared decoded-image cache (§6.10) to [content]. */
@Composable
fun AdventioReading(
    textScale: Float,
    reduceMotion: Boolean,
    bitmaps: BitmapCache,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTextScale provides textScale,
        LocalReduceMotion provides reduceMotion,
        LocalBitmapCache provides bitmaps,
        content = content,
    )
}

object AdventioType {
    /** 26 sp (PRD body role) ÷ 16 sp (PICO bodyLarge). */
    const val THEATER_SCALE = 1.625f

    /** The Title screen's wordmark is three times the display role (Setup.dc.html: 136 px on a 630 px screen). */
    const val WORDMARK_SCALE = 3f

    fun wordmark(display: TextStyle): TextStyle = display.scaledBy(WORDMARK_SCALE)

    /**
     * The console's roles in sp: the mockups' console text (Theater.dc.html, px in the comments) at × 1.6, one size
     * per role as the console uses it. Roles the console doesn't use follow [OTHER_SCALE].
     */
    object ConsoleSp {
        /** Results headline (46 px). */
        const val DISPLAY_LARGE = 74f

        /** Step title (36 px), "Paused" (40 px). */
        const val DISPLAY_MEDIUM = 58f

        /** A flipped card's "You press on" / "A losing choice" (25–26 px). */
        const val DISPLAY_SMALL = 41f

        /** Buttons (19–23 px), the countdown (20 px), the header avatar's letter. */
        const val TITLE_LARGE = 34f

        /** Resume (20 px). */
        const val TITLE_MEDIUM = 32f

        /** Narration (22 px), option text (21 px), the companion's name (20 px). */
        const val BODY_LARGE = 35f

        /** The ability line (15 px), the step subtitle and losing note (17 px), a flipped card's text (16 px). */
        const val BODY_MEDIUM = 26f
        const val BODY_SMALL = 22f

        /** The scene label and "Danger" (15 px), the stats line (17 px), the "Hint" pill (14 px). */
        const val LABEL_LARGE = 25f

        /** Resume's subtitle (14 px). */
        const val LABEL_MEDIUM = 22f

        /** PICO's bodyLarge (16 sp) → [BODY_LARGE]. */
        const val OTHER_SCALE = BODY_LARGE / 16f
    }

    /**
     * UI-15: [style] at the Text size setting. Only reading text uses it: narration (with the hint and the rescue
     * or fail line), option text and lobby body text. Titles, labels, buttons and the console's header don't grow.
     */
    @Composable
    @ReadOnlyComposable
    fun reading(style: TextStyle): TextStyle = style.scaledBy(LocalTextScale.current)
}

private fun Typography.consoleSized(): Typography =
    Typography(
        bodyLarge = bodyLarge.sizedTo(AdventioType.ConsoleSp.BODY_LARGE),
        bodyLargeMultiline = bodyLargeMultiline.sizedTo(AdventioType.ConsoleSp.BODY_LARGE),
        bodyMedium = bodyMedium.sizedTo(AdventioType.ConsoleSp.BODY_MEDIUM),
        bodyMediumMultiline = bodyMediumMultiline.sizedTo(AdventioType.ConsoleSp.BODY_MEDIUM),
        bodySmall = bodySmall.sizedTo(AdventioType.ConsoleSp.BODY_SMALL),
        bodyTiny = bodyTiny.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        displayLarge = displayLarge.sizedTo(AdventioType.ConsoleSp.DISPLAY_LARGE),
        displayMedium = displayMedium.sizedTo(AdventioType.ConsoleSp.DISPLAY_MEDIUM),
        displaySmall = displaySmall.sizedTo(AdventioType.ConsoleSp.DISPLAY_SMALL),
        headlineLarge = headlineLarge.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        headlineMedium = headlineMedium.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        headlineSmall = headlineSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        labelLarge = labelLarge.sizedTo(AdventioType.ConsoleSp.LABEL_LARGE),
        labelMedium = labelMedium.sizedTo(AdventioType.ConsoleSp.LABEL_MEDIUM),
        labelSmall = labelSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        titleLarge = titleLarge.sizedTo(AdventioType.ConsoleSp.TITLE_LARGE),
        titleMedium = titleMedium.sizedTo(AdventioType.ConsoleSp.TITLE_MEDIUM),
        titleSmall = titleSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
    )

/** [this] at [sp], its line height and letter spacing in proportion. */
private fun TextStyle.sizedTo(sp: Float): TextStyle = if (fontSize.type == TextUnitType.Sp) scaledBy(sp / fontSize.value) else this

private fun Typography.scaledBy(factor: Float): Typography =
    Typography(
        bodyLarge = bodyLarge.scaledBy(factor),
        bodyLargeMultiline = bodyLargeMultiline.scaledBy(factor),
        bodyMedium = bodyMedium.scaledBy(factor),
        bodyMediumMultiline = bodyMediumMultiline.scaledBy(factor),
        bodySmall = bodySmall.scaledBy(factor),
        bodyTiny = bodyTiny.scaledBy(factor),
        displayLarge = displayLarge.scaledBy(factor),
        displayMedium = displayMedium.scaledBy(factor),
        displaySmall = displaySmall.scaledBy(factor),
        headlineLarge = headlineLarge.scaledBy(factor),
        headlineMedium = headlineMedium.scaledBy(factor),
        headlineSmall = headlineSmall.scaledBy(factor),
        labelLarge = labelLarge.scaledBy(factor),
        labelMedium = labelMedium.scaledBy(factor),
        labelSmall = labelSmall.scaledBy(factor),
        titleLarge = titleLarge.scaledBy(factor),
        titleMedium = titleMedium.scaledBy(factor),
        titleSmall = titleSmall.scaledBy(factor),
    )

private fun TextStyle.scaledBy(factor: Float): TextStyle =
    if (factor == 1f) this else copy(fontSize = fontSize.scaledBy(factor), lineHeight = lineHeight.scaledBy(factor), letterSpacing = letterSpacing.scaledBy(factor))

private fun TextUnit.scaledBy(factor: Float): TextUnit = if (type == TextUnitType.Sp) this * factor else this
