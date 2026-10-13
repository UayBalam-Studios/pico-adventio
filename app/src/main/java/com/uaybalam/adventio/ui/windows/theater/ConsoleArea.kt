package com.uaybalam.adventio.ui.windows.theater

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.ui.common.CompanionAvatar
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.windows.theater.setup.difficultyName

/**
 * The console under the screen (SP-03, UI-09): `Material.Thin` glass, 24 dp corners. It always holds the
 * navigation and the main action: Play and Settings on the Title, a step bar on the setup routes, and the
 * story console in story mode (Phase 1: the probe console).
 */
@Composable
fun ConsoleArea(
    state: TheaterUiState,
    showProbe: Boolean,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(UiConfig.CONSOLE_CORNER_DP.dp)
    Column(
        modifier =
            modifier
                .clip(shape)
                .backgroundMaterial(enable = true, style = Material.Thin)
                .border(1.dp, PicoTheme.colorScheme.dividerLine, shape)
                .padding(UiConfig.CONSOLE_PADDING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
    ) {
        val story = state.story
        when {
            story != null -> StoryConsole(state.catalog, story, showProbe, onEvent)
            state.nav.current == LobbyRoute.TITLE -> TitleConsole(state, onEvent)
            else -> StepConsole(state, onEvent)
        }
    }
}

@Composable
private fun TitleConsole(state: TheaterUiState, onEvent: (TheaterEvent) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        PrimaryActionButton(
            text = stringResource(R.string.play),
            onClick = { onEvent(TheaterEvent.Play) },
            icon = painterResource(R.drawable.ic_play),
        )
        SecondaryActionButton(text = stringResource(R.string.settings), onClick = { onEvent(TheaterEvent.OpenSettings) })
    }
    HorizontalDivider(color = PicoTheme.colorScheme.dividerLine)
    Text(
        text = stringResource(R.string.stats_line, state.storiesWon, state.catalog.storiesTotal, state.achievementsEarned, state.catalog.achievementsTotal),
        color = PicoTheme.colorScheme.labelSecondary,
        style = PicoTheme.typography.labelLarge,
    )
}

/** Back, title and subtitle, step dots and the step's main action (Setup.dc.html console bar). */
@Composable
private fun StepConsole(state: TheaterUiState, onEvent: (TheaterEvent) -> Unit) {
    val step = stepFor(state)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp)) {
        IconButton(
            onClick = { onEvent(TheaterEvent.Back) },
            size = IconButtonDefaults.iconButtonSize(UiConfig.BACK_BUTTON_DP.dp),
        ) {
            // design-style: inherited-content-color IconButton
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back),
                modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp),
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
        PrimaryActionButton(text = step.cta, onClick = { onEvent(TheaterEvent.PrimaryAction) }, enabled = step.ctaEnabled)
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
    return when (state.nav.current) {
        LobbyRoute.DIFFICULTY ->
            StepUi(1, stringResource(R.string.difficulty_title), stringResource(R.string.difficulty_subtitle), continueLabel, selection.difficulty != null)
        LobbyRoute.COMPANION -> {
            val companion = catalog.companion(selection.companionId)
            StepUi(
                2,
                stringResource(R.string.companion_title),
                stringResource(R.string.companion_subtitle),
                companion?.let { stringResource(R.string.choose_companion, it.name) } ?: continueLabel,
                companion != null,
            )
        }
        LobbyRoute.GENRE ->
            StepUi(
                3,
                stringResource(R.string.genre_title),
                stringResource(R.string.stories_won, state.storiesWon, catalog.storiesTotal),
                continueLabel,
                selection.genreId != null,
            )
        LobbyRoute.STORY -> {
            val parts = listOfNotNull(selection.difficulty?.let { difficultyName(it) }, catalog.companion(selection.companionId)?.name, catalog.genre(selection.genreId)?.name)
            val subtitle = if (parts.size == 3) stringResource(R.string.story_subtitle, parts[0], parts[1], parts[2]) else parts.joinToString(" · ")
            StepUi(4, stringResource(R.string.story_title), subtitle, stringResource(R.string.begin_story), selection.beginEnabled())
        }
        else -> StepUi(0, stringResource(R.string.settings), stringResource(R.string.settings_subtitle), stringResource(R.string.done), true)
    }
}

@Composable
private fun StepDots(current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(UiConfig.STEP_DOT_GAP_DP.dp),
        modifier = Modifier.padding(horizontal = UiConfig.CONSOLE_GAP_DP.dp),
    ) {
        repeat(STEP_COUNT) { index ->
            Box(
                modifier =
                    Modifier
                        .size(UiConfig.STEP_DOT_WIDTH_DP.dp, UiConfig.STEP_DOT_HEIGHT_DP.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (index < current) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.fillSecondary),
            )
        }
    }
}

/** Phase 1 story console: companion header, the probe narration, placeholder option cards and the actions. */
@Composable
private fun StoryConsole(
    catalog: SetupCatalog,
    story: StoryUi,
    showProbe: Boolean,
    onEvent: (TheaterEvent) -> Unit,
) {
    val colors = PicoTheme.colorScheme
    val companion = catalog.companion(story.companionId)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp)) {
        CompanionAvatar(story.companionId, UiConfig.CONSOLE_AVATAR_DP.dp, monogramStyle = PicoTheme.typography.titleLarge)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = companion?.name.orEmpty(), color = colors.labelPrimary, style = PicoTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            if (companion != null) {
                val charges = RunConfig.charges(story.difficulty)
                Text(
                    text = pluralStringResource(abilityLeftRes(companion.abilityKind), charges, companion.abilityName, charges),
                    color = colors.labelSecondary,
                    style = PicoTheme.typography.bodyMedium,
                )
            }
        }
        Text(
            text = stringResource(R.string.scene_intro, difficultyName(story.difficulty)),
            color = colors.labelSecondary,
            style = PicoTheme.typography.bodyMedium,
        )
    }
    Text(text = stringResource(R.string.probe_narration), color = colors.labelPrimary, style = PicoTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.OPTION_CARD_GAP_DP.dp)) {
        repeat(OPTION_COUNT) { index ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(UiConfig.PROBE_CARD_HEIGHT_DP.dp)
                        .alpha(LocalDisableAlpha.current)
                        .clip(RoundedCornerShape(UiConfig.OPTION_CARD_CORNER_DP.dp))
                        .background(colors.fillTertiary)
                        .border(1.dp, colors.dividerLine, RoundedCornerShape(UiConfig.OPTION_CARD_CORNER_DP.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = stringResource(R.string.option_placeholder, index + 1), color = colors.labelPrimary, style = PicoTheme.typography.bodyLarge)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp)) {
        if (showProbe) {
            PrimaryActionButton(
                text = stringResource(if (story.probeRunning) R.string.probe_running else R.string.run_probe),
                onClick = { onEvent(TheaterEvent.RunProbe) },
                enabled = !story.probeRunning,
            )
        }
        SecondaryActionButton(text = stringResource(R.string.end_story), onClick = { onEvent(TheaterEvent.EndStory) })
        Spacer(Modifier.weight(1f))
        story.probeStatus?.let {
            Text(
                text = it,
                color = colors.labelSecondary,
                style = PicoTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

private fun abilityLeftRes(kind: AbilityKind): Int =
    when (kind) {
        AbilityKind.REVEAL -> R.plurals.ability_left_reveal
        AbilityKind.GUARD -> R.plurals.ability_left_guard
        AbilityKind.GAMBLE -> R.plurals.ability_left_gamble
    }

private const val STEP_COUNT = 4
private const val OPTION_COUNT = 3
