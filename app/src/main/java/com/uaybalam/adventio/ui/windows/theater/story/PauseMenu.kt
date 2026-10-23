package com.uaybalam.adventio.ui.windows.theater.story

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.TwoTapButton
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.PauseMenuUi
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent

/**
 * The pause menu (UI-11), drawn over the console as in the mockups: Resume, and Restart story and Exit
 * story, which need a second tap within CONFIRM_ARM_MS (FR-12). In a genre theme (2026-10-23) the console draws the
 * theme's pause scrim behind it, and its title, buttons and caption take the theme's type.
 */
@Composable
fun PauseMenu(
    menu: PauseMenuUi,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiConfig.PAUSE_MENU_GAP_DP.dp, Alignment.CenterVertically),
    ) {
        val title = StoryType.paused
        Text(text = title.text(stringResource(R.string.paused)), color = PicoTheme.colorScheme.labelPrimary, style = title.style)
        Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.RESULT_BUTTON_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryActionButton(
                text = stringResource(R.string.resume),
                onClick = { onEvent(TheaterEvent.ResumeRun) },
                icon = painterResource(R.drawable.ic_play),
            )
            TwoTapButton(
                text = stringResource(R.string.restart_story),
                armedText = stringResource(R.string.tap_again_restart),
                armed = menu.restartArmed,
                onClick = { onEvent(TheaterEvent.RestartStory) },
                armedCaption = stringResource(R.string.restart_caption),
            )
            TwoTapButton(
                text = stringResource(R.string.exit_story),
                armedText = stringResource(R.string.tap_again_exit),
                armed = menu.exitArmed,
                onClick = { onEvent(TheaterEvent.ExitStory) },
            )
        }
        Text(
            text = stringResource(R.string.paused_caption),
            color = PicoTheme.colorScheme.labelSecondary,
            style = StoryType.caption,
            textAlign = TextAlign.Center,
        )
    }
}
