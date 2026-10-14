package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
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
) {
    ActionButton(text, onClick, modifier, enabled, icon, ButtonDefaults.buttonColors())
}

/** A secondary action next to the primary one (Settings, End story…). */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Painter? = null,
) {
    val colors =
        ButtonDefaults.buttonColors(
            containerColor = PicoTheme.colorScheme.fillTertiary,
            contentColor = PicoTheme.colorScheme.labelPrimary,
        )
    ActionButton(text, onClick, modifier, enabled, icon, colors)
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: Painter?,
    colors: ButtonColors,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size =
            ButtonDefaults.buttonSize(
                minWidth = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp,
                height = UiConfig.PRIMARY_BUTTON_HEIGHT_DP.dp,
            ),
        colors = colors,
        shape = AdventioShapes.Pill,
    ) {
        if (icon != null) {
            // design-style: inherited-content-color Button
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp))
            Spacer(Modifier.width(UiConfig.ACTION_ICON_GAP_DP.dp))
        }
        // design-style: inherited-content-color Button
        Text(text = text, style = PicoTheme.typography.titleLarge)
    }
}
