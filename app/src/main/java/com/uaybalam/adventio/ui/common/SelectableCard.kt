package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.uaybalam.adventio.config.UiConfig

/** A pickable card for the setup screens (UI-02–UI-05): hover, press, click audio and haptics (SP-08). */
@Composable
fun SelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(UiConfig.CARD_CORNER_DP.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable ColumnScope.() -> Unit,
) {
    val alpha by rememberUpdatedState(if (enabled) 1f else LocalDisableAlpha.current)
    val colors = PicoTheme.colorScheme
    Column(
        modifier =
            modifier
                .alpha(alpha)
                .clip(shape)
                .background(if (selected) colors.fillSecondary else colors.fillTertiary)
                .border(width = if (selected) 2.dp else 1.dp, color = if (selected) colors.labelPrimary else colors.dividerLine, shape = shape)
                .spatialHoverEffect(enabled = enabled)
                .clickable(enabled = enabled, interactionSource = interactionSource, indication = LocalIndication.current, onClick = onClick)
                .controllerHapticFeedback(interactionSource = interactionSource),
        content = content,
    )
}
