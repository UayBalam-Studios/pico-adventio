package com.uaybalam.adventio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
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
 */
@Composable
fun AdventioTheme(content: @Composable () -> Unit) {
    // PICO's default Typography is only reachable through composition (its factory is internal in 6.1.9).
    PicoTheme {
        val picoTypography = PicoTheme.typography
        val typography = remember(picoTypography) { picoTypography.scaledBy(AdventioType.THEATER_SCALE) }
        PicoTheme(typography = typography, content = content)
    }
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
     * UI-15: [style] at the Text size setting. Only reading text uses it: narration (with the hint and the rescue
     * or fail line), option text and lobby body text. Titles, labels, buttons and the console's header don't grow.
     */
    @Composable
    @ReadOnlyComposable
    fun reading(style: TextStyle): TextStyle = style.scaledBy(LocalTextScale.current)
}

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
