package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonColors
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioShapes

/** The console's main action (Play, Continue, Begin story…): PICO's primary Button at the theater's size. */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Painter? = null,
    height: Dp = UiConfig.ACTION_BUTTON_HEIGHT_DP.dp,
) {
    ActionButton(text, onClick, modifier, enabled, icon, ButtonDefaults.buttonColors(), height)
}

/**
 * A secondary action next to the primary one (Settings, End story…). With a [subtitle] the label takes two lines
 * at the same height, like the Title's Resume (docs/ui/mockups Theater.dc.html).
 */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Painter? = null,
    subtitle: String? = null,
    height: Dp = UiConfig.ACTION_BUTTON_HEIGHT_DP.dp,
) {
    val colors =
        ButtonDefaults.buttonColors(
            containerColor = PicoTheme.colorScheme.fillTertiary,
            contentColor = PicoTheme.colorScheme.labelPrimary,
        )
    ActionButton(text, onClick, modifier, enabled, icon, colors, height, subtitle)
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: Painter?,
    colors: ButtonColors,
    height: Dp,
    subtitle: String? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size =
            ButtonDefaults.buttonSize(
                minWidth = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp,
                height = height,
            ),
        colors = colors,
        shape = AdventioShapes.Pill,
    ) {
        if (icon != null) {
            // design-style: inherited-content-color Button
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp))
            Spacer(Modifier.width(UiConfig.ACTION_ICON_GAP_DP.dp))
        }
        if (subtitle == null) {
            // design-style: inherited-content-color Button
            Text(text = text, style = PicoTheme.typography.titleLarge)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // design-style: inherited-content-color Button
                Text(text = text, style = PicoTheme.typography.titleMedium, maxLines = 1)
                Text(text = subtitle, color = PicoTheme.colorScheme.labelSecondary, style = PicoTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}
