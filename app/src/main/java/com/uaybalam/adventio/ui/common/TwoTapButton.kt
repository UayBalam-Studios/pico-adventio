package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType

/**
 * A destructive action that needs a second tap within CONFIRM_ARM_MS (FR-12, FR-23): Restart story, Exit
 * story, Reset progress. While [armed] it turns error-colored and shows [armedText] (and [armedCaption]).
 * The view model owns the arm, so a debug command and a tap see the same state. In a genre theme (2026-10-23) it is
 * the theme's secondary button, and armed the mockups' fixed red.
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
    height: Dp = UiConfig.ACTION_BUTTON_HEIGHT_DP.dp,
    minWidth: Dp = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp,
) {
    LocalGenreTheme.current?.let { look ->
        GenreTwoTapButton(text, armedText, armed, onClick, modifier, armedCaption, height, minWidth, look)
        return
    }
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

@Composable
private fun GenreTwoTapButton(
    text: String,
    armedText: String,
    armed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    armedCaption: String?,
    height: Dp,
    minWidth: Dp,
    look: GenreTheme,
) {
    val button = look.button
    val surface =
        if (armed) {
            Modifier.genreButtonSurface(fillBrush(listOf(GenreFixed.ArmedFill)), button.shape, GenreFixed.ArmedBorder, GenreFixed.StateBorderWidth, 1f)
        } else {
            Modifier.genreButtonSurface(fillBrush(listOf(button.secondaryFill)), button.shape, button.secondaryBorder, GenreFixed.Hairline, 1f)
        }
    val label = if (armed) StoryType.armed else StoryType.button2
    Button(
        onClick = onClick,
        modifier = modifier.then(surface),
        size = ButtonDefaults.buttonSize(minWidth = minWidth, height = height),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = look.text),
        shape = button.shape,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // design-style: inherited-content-color Button
            Text(text = label.text(if (armed) armedText else text), style = label.style, maxLines = 1)
            if (armed && armedCaption != null) {
                Text(text = armedCaption, color = GenreFixed.ArmedCaption, style = StoryType.armedCaption, maxLines = 1)
            }
        }
    }
}
