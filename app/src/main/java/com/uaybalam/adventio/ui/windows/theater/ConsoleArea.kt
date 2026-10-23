package com.uaybalam.adventio.ui.windows.theater

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.genreOrnaments
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.common.outset
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.ConsoleTheme
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.windows.theater.setup.difficultyName
import com.uaybalam.adventio.ui.windows.theater.story.StoryConsole

/**
 * The console under the screen (SP-03, UI-09): `Material.Thin` glass, sized like the mockups' console (UiConfig,
 * AdventioType.ConsoleSp). It always holds the
 * navigation and the main action: Play and Settings on the Title, a step bar on the setup routes, and the
 * story console in story mode. In a genre theme (2026-10-23) the glass takes the theme's tint, pattern, frame and
 * corner, the pause scrim while the run is paused, and the decorations around its edges.
 */
@Composable
fun ConsoleArea(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalGenreTheme.current
    val shape = RoundedCornerShape(look?.panel?.corner ?: UiConfig.CONSOLE_CORNER_DP.dp)
    val paused = state.story?.run?.userPaused == true
    Box(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .backgroundMaterial(enable = true, style = Material.Thin)
                    .then(if (look != null) Modifier.genrePanel(look, paused) else Modifier)
                    .border(if (look != null) GenreFixed.Hairline else 1.dp, look?.border ?: PicoTheme.colorScheme.dividerLine, shape)
                    .padding(
                        start = UiConfig.CONSOLE_PADDING_H_DP.dp,
                        top = UiConfig.CONSOLE_PADDING_TOP_DP.dp,
                        end = UiConfig.CONSOLE_PADDING_H_DP.dp,
                        bottom = UiConfig.CONSOLE_PADDING_BOTTOM_DP.dp,
                    ),
            verticalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
        ) {
            ConsoleTheme {
                val story = state.story
                when {
                    story != null -> StoryConsole(story, onEvent, hoverCard = state.hoverCard)
                    state.nav.current == LobbyRoute.TITLE -> TitleConsole(state, onEvent)
                    else -> StepConsole(state, onEvent)
                }
            }
        }
        // The decorations sit across the panel's edges, just in front of its glass.
        if (look != null) {
            val margin = UiConfig.ORNAMENT_MARGIN_DP.dp
            Box(modifier = Modifier.matchParentSize().outset(margin).offset(z = UiConfig.ORNAMENT_Z_DP.dp).genreOrnaments(look, margin))
        }
    }
}

/**
 * Play waits for the content and the saved progress (FR-20): a spinner while they load, the failure line if the
 * content can't be read. Resume sits between Play and Settings while a saved run can be resumed (UI-01, FR-22).
 */
@Composable
private fun TitleConsole(state: TheaterUiState, onEvent: (TheaterEvent) -> Unit) {
    val colors = PicoTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.TITLE_BUTTON_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        PrimaryActionButton(
            text = stringResource(R.string.play),
            onClick = { onEvent(TheaterEvent.Play) },
            icon = painterResource(R.drawable.ic_play),
            enabled = state.contentStatus == ContentStatus.READY,
            height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
        )
        state.resume?.let { resume ->
            SecondaryActionButton(
                text = stringResource(R.string.resume),
                subtitle = stringResource(R.string.resume_subtitle, resume.storyTitle, resume.sceneNumber),
                onClick = { onEvent(TheaterEvent.RestoreRun) },
                height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
            )
        }
        SecondaryActionButton(
            text = stringResource(R.string.settings),
            onClick = { onEvent(TheaterEvent.OpenSettings) },
            height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
        )
        if (state.contentStatus == ContentStatus.LOADING) {
            CircularProgressIndicator(modifier = Modifier.size(UiConfig.TIMER_RING_DP.dp))
            Text(text = stringResource(R.string.content_loading), color = colors.labelSecondary, style = PicoTheme.typography.labelLarge)
        }
    }
    HorizontalDivider(color = colors.dividerLine)
    if (state.contentStatus == ContentStatus.FAILED) {
        Text(text = stringResource(R.string.content_failed), color = colors.error, style = PicoTheme.typography.labelLarge)
    } else {
        Text(
            text = stringResource(R.string.stats_line, state.storiesWon, state.catalog.storiesTotal),
            color = colors.labelSecondary,
            style = PicoTheme.typography.labelLarge,
        )
    }
}

/** Back, title and subtitle, step dots and the step's main action (Setup.dc.html console bar). */
@Composable
private fun StepConsole(state: TheaterUiState, onEvent: (TheaterEvent) -> Unit) {
    val step = stepFor(state)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.STEP_ROW_GAP_DP.dp)) {
        IconButton(
            onClick = { onEvent(TheaterEvent.Back) },
            size = IconButtonDefaults.iconButtonSize(UiConfig.BACK_BUTTON_DP.dp),
        ) {
            // design-style: inherited-content-color IconButton
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back),
                modifier = Modifier.size(UiConfig.BACK_ICON_DP.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = step.title, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.displayMedium, maxLines = 1)
            Text(
                text = step.subtitle,
                color = PicoTheme.colorScheme.labelSecondary,
                style = PicoTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (step.index > 0) StepDots(step.index)
        PrimaryActionButton(
            text = step.cta,
            onClick = { onEvent(TheaterEvent.PrimaryAction) },
            enabled = step.ctaEnabled,
            height = UiConfig.STEP_BUTTON_HEIGHT_DP.dp,
        )
    }
}

private data class StepUi(
    val index: Int,
    val title: String,
    val subtitle: String,
    val cta: String,
    val ctaEnabled: Boolean,
)

@Composable
private fun stepFor(state: TheaterUiState): StepUi {
    val selection = state.selection
    val catalog = state.catalog
    val continueLabel = stringResource(R.string.continue_action)
    // Genre → Story → Companion (2026-10-20): the story sets the difficulty, so the companion screen can show its
    // ability's uses, and the companion step begins the story.
    return when (state.nav.current) {
        LobbyRoute.GENRE ->
            StepUi(
                1,
                stringResource(R.string.genre_title),
                stringResource(R.string.stories_won, state.storiesWon, catalog.storiesTotal),
                continueLabel,
                selection.genreId != null,
            )
        LobbyRoute.STORY ->
            StepUi(2, stringResource(R.string.story_title), catalog.genre(selection.genreId)?.name.orEmpty(), continueLabel, selection.storyId != null)
        LobbyRoute.COMPANION -> {
            val story = catalog.story(selection.storyId)?.story
            val level = story?.level
            val subtitle = if (story != null && level != null) stringResource(R.string.companion_subtitle, story.title, difficultyName(level)) else ""
            val ready = state.contentStatus == ContentStatus.READY
            StepUi(3, stringResource(R.string.companion_title), subtitle, stringResource(R.string.begin_story), ready && selection.beginEnabled())
        }
        else -> StepUi(0, stringResource(R.string.settings), stringResource(R.string.settings_subtitle), stringResource(R.string.done), true)
    }
}

@Composable
private fun StepDots(current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(UiConfig.STEP_DOT_GAP_DP.dp),
        modifier = Modifier.padding(horizontal = UiConfig.STEP_ROW_GAP_DP.dp),
    ) {
        repeat(STEP_COUNT) { index ->
            Box(
                modifier =
                    Modifier
                        .size(UiConfig.STEP_DOT_WIDTH_DP.dp, UiConfig.STEP_DOT_HEIGHT_DP.dp)
                        .clip(AdventioShapes.Pill)
                        .background(if (index < current) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.fillSecondary),
            )
        }
    }
}

private const val STEP_COUNT = 3
