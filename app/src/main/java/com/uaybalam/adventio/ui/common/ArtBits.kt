package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioArt

/** The monogram of a title: its first letter, skipping a leading "The " ("The Sunlit Grove" → S). */
fun monogramOf(text: String): String = text.removePrefix("The ").trim().take(1).uppercase()

/** A companion's round placeholder portrait (UI-13); the monogram comes from the id (aldric → A). */
@Composable
fun CompanionAvatar(
    companionId: String,
    size: Dp,
    modifier: Modifier = Modifier,
    monogramStyle: TextStyle = PicoTheme.typography.headlineLarge,
) {
    PlaceholderArt(
        monogram = monogramOf(companionId),
        gradient = AdventioArt.companion(companionId),
        modifier = modifier.size(size).clip(CircleShape).border(2.dp, PicoTheme.colorScheme.dividerLine, CircleShape),
        monogramStyle = monogramStyle,
    )
}

/** A non-interactive pill with a short label (personality, equipment, ability kind). */
@Composable
fun InfoChip(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PicoTheme.typography.labelLarge,
) {
    val shape = RoundedCornerShape(percent = 50)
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
