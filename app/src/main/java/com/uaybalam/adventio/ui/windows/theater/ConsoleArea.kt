package com.uaybalam.adventio.ui.windows.theater

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.common.genreOrnaments
import com.uaybalam.adventio.ui.common.genreOrnamentsOnPanel
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.theme.ConsoleTheme
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.windows.theater.book.BookConsole
import com.uaybalam.adventio.ui.windows.theater.story.StoryConsole

/**
 * The console under the screen (SP-03, UI-09), sized like the mockups' console (UiConfig, AdventioType.ConsoleSp). It
 * always holds the navigation and the main action. In the lobby it is the storybook's paper console (BookConsole,
 * 2026-11-16); in story mode it is `Material.Thin` glass holding the story console. In a genre theme (2026-10-23) the
 * glass takes the theme's tint, pattern, frame and corner, the pause scrim while the run is paused, and the
 * decorations around its edges.
 */
@Composable
fun ConsoleArea(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val story = state.story
    if (story == null) {
        // The storybook lobby (2026-11-16): paper under the book instead of glass.
        BookConsole(state, busy = state.bookMoving, onEvent = onEvent, modifier = modifier)
        return
    }
    val look = LocalGenreTheme.current
    val shape = RoundedCornerShape(look?.panel?.corner ?: UiConfig.CONSOLE_CORNER_DP.dp)
    val paused = story.run.userPaused
    Box(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .backgroundMaterial(enable = true, style = Material.Thin)
                    .then(if (look != null) Modifier.genrePanel(look, paused).genreOrnamentsOnPanel(look) else Modifier)
                    .border(if (look != null) GenreFixed.Hairline else 1.dp, look?.border ?: PicoTheme.colorScheme.dividerLine, shape)
                    .padding(
                        start = UiConfig.CONSOLE_PADDING_H_DP.dp,
                        top = UiConfig.CONSOLE_PADDING_TOP_DP.dp,
                        end = UiConfig.CONSOLE_PADDING_H_DP.dp,
                        bottom = UiConfig.CONSOLE_PADDING_BOTTOM_DP.dp,
                    ),
            verticalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
        ) {
            ConsoleTheme { StoryConsole(story, onEvent, hoverCard = state.hoverCard) }
        }
        // The decorations around the panel's edges, level with it; the panel draws their part over its glass.
        if (look != null) Box(modifier = Modifier.matchParentSize().genreOrnaments(look))
    }
}
