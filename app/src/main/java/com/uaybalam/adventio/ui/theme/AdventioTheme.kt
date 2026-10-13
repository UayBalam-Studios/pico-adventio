package com.uaybalam.adventio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography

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

object AdventioType {
    /** 26 sp (PRD body role) ÷ 16 sp (PICO bodyLarge). */
    const val THEATER_SCALE = 1.625f

    /** The Title screen's wordmark is three times the display role (Setup.dc.html: 136 px on a 630 px screen). */
    const val WORDMARK_SCALE = 3f

    fun wordmark(display: TextStyle): TextStyle = display.scaledBy(WORDMARK_SCALE)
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
    copy(fontSize = fontSize.scaledBy(factor), lineHeight = lineHeight.scaledBy(factor), letterSpacing = letterSpacing.scaledBy(factor))

private fun TextUnit.scaledBy(factor: Float): TextUnit = if (type == TextUnitType.Sp) this * factor else this
