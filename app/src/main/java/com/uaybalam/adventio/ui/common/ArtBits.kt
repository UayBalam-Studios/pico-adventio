package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes

/** The monogram of a title: its first letter, skipping a leading "The " ("The Sunlit Grove" → S). */
fun monogramOf(text: String): String = text.removePrefix("The ").trim().take(1).uppercase()

/**
 * A companion's round portrait: the bundled [art] when there is one (§6.10), else placeholder art with the id's
 * monogram (UI-13, aldric → A). A genre theme gives it its own [shape] and ring (2026-10-23).
 */
@Composable
fun CompanionAvatar(
    companionId: String,
    size: Dp,
    modifier: Modifier = Modifier,
    art: String? = null,
    monogramStyle: TextStyle = PicoTheme.typography.headlineLarge,
    shape: Shape = CircleShape,
    ring: Color = PicoTheme.colorScheme.dividerLine,
    ringWidth: Dp = 2.dp,
) {
    AssetImage(
        assetPath = art,
        modifier = modifier.size(size).clip(shape).border(ringWidth, ring, shape),
    ) {
        PlaceholderArt(
            monogram = monogramOf(companionId),
            gradient = AdventioArt.companion(companionId),
            modifier = Modifier.fillMaxSize(),
            monogramStyle = monogramStyle,
        )
    }
}

/** A non-interactive pill with a short label (personality, equipment, ability kind). */
@Composable
fun InfoChip(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PicoTheme.typography.labelLarge,
) {
    val shape = AdventioShapes.Pill
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(PicoTheme.colorScheme.fillSecondary)
                .padding(horizontal = UiConfig.CHIP_PADDING_H_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        Text(text = text, color = PicoTheme.colorScheme.labelPrimary, style = style, maxLines = 1)
    }
}
