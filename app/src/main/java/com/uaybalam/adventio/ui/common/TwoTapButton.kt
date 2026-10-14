package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioShapes

/**
 * A destructive action that needs a second tap within CONFIRM_ARM_MS (FR-12, FR-23): Restart story, Exit
 * story, Reset progress. While [armed] it turns error-colored and shows [armedText] (and [armedCaption]).
 * The view model owns the arm, so a debug command and a tap see the same state.
 */
@Composable
fun TwoTapButton(
    text: String,
    armedText: String,
    armed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    armedCaption: String? = null,
    destructiveText: Boolean = false,
    height: Dp = UiConfig.PRIMARY_BUTTON_HEIGHT_DP.dp,
    minWidth: Dp = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp,
) {
    val colors = PicoTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        size = ButtonDefaults.buttonSize(minWidth = minWidth, height = height),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (armed) colors.error else colors.fillTertiary,
                contentColor =
                    when {
                        armed -> colors.labelPrimaryLight
                        destructiveText -> colors.error
                        else -> colors.labelPrimary
                    },
            ),
        shape = AdventioShapes.Pill,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // design-style: inherited-content-color Button
            Text(text = if (armed) armedText else text, style = PicoTheme.typography.titleLarge, maxLines = 1)
            if (armed && armedCaption != null) {
                // design-style: inherited-content-color Button
                Text(text = armedCaption, style = PicoTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}
