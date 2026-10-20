package com.uaybalam.adventio.ui.windows.theater.story

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.ButtonChip
import com.pico.spatial.ui.design.ChipsDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.run.RunOutcome
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.run.TimerUi
import com.uaybalam.adventio.ui.common.CompanionAvatar
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.windows.theater.ResultAction
import com.uaybalam.adventio.ui.windows.theater.StoryHeader
import com.uaybalam.adventio.ui.windows.theater.StoryUi
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import com.uaybalam.adventio.ui.windows.theater.setup.difficultyName

/**
 * The story console (UI-09, docs/ui/mockups/Theater.dc.html story states): the header row, then either the
 * running story (narration with Continue at its end, the rescue, hint and notice lines, the option cards) or
 * Results (UI-12). A user pause draws the pause menu over it (UI-11); the story underneath keeps its size.
 */
@Composable
fun ColumnScope.StoryConsole(story: StoryUi, onEvent: (TheaterEvent) -> Unit) {
    val run = story.run
    val pausedHeight = if (run.userPaused) Modifier.heightIn(min = UiConfig.PAUSE_MENU_MIN_HEIGHT_DP.dp) else Modifier
    Box(modifier = Modifier.weight(1f, fill = false).then(pausedHeight)) {
        Column(
            modifier = Modifier.graphicsLayer { alpha = if (run.userPaused) 0f else 1f },
            verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp),
        ) {
            HeaderRow(story.header, run, onEvent)
            if (run.outcome == null) StoryBody(story.header, run, onEvent) else ResultsPanel(story, onEvent)
        }
        if (run.userPaused) PauseMenu(story.pauseMenu, onEvent, Modifier.matchParentSize())
    }
}

@Composable
private fun HeaderRow(header: StoryHeader, run: RunUi, onEvent: (TheaterEvent) -> Unit) {
    val colors = PicoTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.STORY_HEADER_GAP_DP.dp)) {
        CompanionAvatar(header.companionId, UiConfig.CONSOLE_AVATAR_DP.dp, art = header.companionArt, monogramStyle = PicoTheme.typography.titleLarge)
        Column {
            Text(text = header.companionName, color = colors.labelPrimary, style = PicoTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
                Text(
                    text = pluralStringResource(abilityLeftRes(header.abilityKind), run.charges, header.abilityName, run.charges),
                    color = colors.labelSecondary,
                    style = PicoTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                Pips(total = run.maxCharges, filled = run.charges, width = UiConfig.CHARGE_PIP_DP, height = UiConfig.CHARGE_PIP_DP, gap = UiConfig.CHARGE_PIP_GAP_DP)
            }
        }
        if (run.revealVisible) {
            ButtonChip(
                label = {
                    // design-style: inherited-content-color ButtonChip
                    Text(text = stringResource(R.string.use_ability, header.abilityName, run.charges), maxLines = 1)
                },
                onClick = { onEvent(TheaterEvent.UseAbility) },
                leadingIcon = {
                    // design-style: inherited-content-color ButtonChip
                    Icon(painter = painterResource(R.drawable.ic_ability), contentDescription = null, modifier = Modifier.size(UiConfig.CONSOLE_NOTE_ICON_DP.dp))
                },
                enabled = run.revealEnabled,
                chipSize = ChipsDefaults.chipSize(UiConfig.ABILITY_CHIP_HEIGHT_DP.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        SceneProgress(header, run)
        Spacer(Modifier.weight(1f))
        run.timer?.let { timer -> RunConfig.decisionMs(header.difficulty)?.let { CountdownChip(timer, it) } }
        if (run.outcome == null) {
            IconButton(
                onClick = { onEvent(TheaterEvent.PauseRun) },
                size = IconButtonDefaults.iconButtonSize(UiConfig.PAUSE_BUTTON_DP.dp),
            ) {
                // design-style: inherited-content-color IconButton
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = stringResource(R.string.pause),
                    modifier = Modifier.size(UiConfig.PAUSE_ICON_DP.dp),
                )
            }
        }
    }
}

/** "Introduction · Normal", "Scene 2 of 3 · Normal" or "Epilogue · Normal", over three progress pips. */
@Composable
private fun SceneProgress(header: StoryHeader, run: RunUi) {
    val scene = run.scene
    val epilogue = run.phase == RunPhase.Epilogue.label || run.phase == RunPhase.Won.label
    val stage =
        when {
            scene != null -> stringResource(R.string.scene_n, scene + 1, RunConfig.SCENES)
            epilogue -> stringResource(R.string.epilogue)
            else -> stringResource(R.string.introduction)
        }
    val filled =
        when {
            scene != null -> scene + 1
            epilogue -> RunConfig.SCENES
            else -> 0
        }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(UiConfig.STEP_DOT_GAP_DP.dp)) {
        Text(
            text = stringResource(R.string.story_progress, stage, difficultyName(header.difficulty)),
            color = PicoTheme.colorScheme.labelSecondary,
            style = PicoTheme.typography.labelLarge,
            maxLines = 1,
        )
        Pips(total = RunConfig.SCENES, filled = filled, width = UiConfig.SCENE_DOT_WIDTH_DP, height = UiConfig.STEP_DOT_HEIGHT_DP, gap = UiConfig.SCENE_DOT_GAP_DP)
    }
}

/** The Hard countdown (FR-09): a draining ring and m:ss; at ≤ 5 s the warning style and "Hurry". */
@Composable
private fun CountdownChip(timer: TimerUi, totalMs: Long) {
    val colors = PicoTheme.colorScheme
    val shape = AdventioShapes.Pill
    val seconds = ((timer.remainingMs + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
    Row(
        modifier =
            Modifier
                .height(UiConfig.ABILITY_CHIP_HEIGHT_DP.dp)
                .clip(shape)
                .background(if (timer.warning) colors.alert.copy(alpha = UiConfig.TINT_ALPHA) else colors.fillTertiary)
                .border(1.dp, if (timer.warning) colors.alert else colors.dividerLine, shape)
                .padding(horizontal = UiConfig.COUNTDOWN_PADDING_H_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp),
    ) {
        CircularProgressIndicator(
            progress = { (timer.remainingMs.toFloat() / totalMs).coerceIn(0f, 1f) },
            modifier = Modifier.size(UiConfig.TIMER_RING_DP.dp),
        )
        Text(
            text = stringResource(R.string.countdown, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE),
            color = colors.labelPrimary,
            style = PicoTheme.typography.titleLarge,
        )
        if (timer.warning) {
            Text(text = stringResource(R.string.hurry), color = colors.labelPrimary, style = PicoTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StoryBody(header: StoryHeader, run: RunUi, onEvent: (TheaterEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp)) {
        if (run.entrance) EntranceRow(header)
        // The narration row takes what the hint and the cards leave, so they always show; its block scrolls (UI-15).
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
        ) {
            // RESCUE: the lead-in (§6.9 rescue_line) is the narration; the companion's own line follows, bold.
            val narration = run.rescue?.let { stringResource(R.string.rescue_line, it.companionName, it.abilityName) } ?: run.narration
            val notice = run.narration.takeIf { run.rescue != null && it.isNotEmpty() }
            NarrationBlock(narration, notice, Modifier.weight(1f))
            if (run.continueVisible) {
                PrimaryActionButton(
                    text = stringResource(R.string.continue_action),
                    onClick = { onEvent(TheaterEvent.ContinueRun) },
                    enabled = run.continueEnabled,
                )
            }
        }
        run.hint?.let { HintRow(it) }
        if (run.cards.isNotEmpty()) {
            // The cards grow with their text (UI-15) and stay as tall as the tallest one.
            Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(UiConfig.OPTION_CARD_GAP_DP.dp)) {
                run.cards.forEach { card ->
                    OptionCard(
                        card = card,
                        onClick = { onEvent(TheaterEvent.ChooseOption(card.optionId)) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** Results (UI-12, FR-11): the headline, the closing narration, the losing note and the routes. */
@Composable
private fun ResultsPanel(story: StoryUi, onEvent: (TheaterEvent) -> Unit) {
    val run = story.run
    val won = run.outcome == RunOutcome.WON
    Column(verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp)) {
        Text(
            text = if (won) stringResource(R.string.you_won, story.header.storyTitle) else stringResource(R.string.story_ends),
            color = PicoTheme.colorScheme.labelPrimary,
            style = PicoTheme.typography.displayLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NarrationBlock(run.narration, notice = run.failLine, modifier = Modifier.weight(1f, fill = false))
        run.losingChoice?.let { LosingNote(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.RESULT_BUTTON_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            val actions =
                if (won) {
                    listOf(ResultAction.PLAY_AGAIN, ResultAction.CHANGE_STORY, ResultAction.LOBBY)
                } else {
                    listOf(ResultAction.TRY_AGAIN, ResultAction.CHANGE_COMPANION, ResultAction.CHANGE_STORY, ResultAction.LOBBY)
                }
            actions.forEachIndexed { index, action ->
                val label = stringResource(resultLabel(action))
                val onClick = { onEvent(TheaterEvent.Result(action)) }
                if (index == 0) PrimaryActionButton(text = label, onClick = onClick) else SecondaryActionButton(text = label, onClick = onClick)
            }
        }
    }
}

/**
 * The narration (UI-09) and the companion's rescue or fail line that ends it (FR-06). Both follow the Text size
 * (UI-15) and scroll together in the room the other rows leave; while more text follows below, the block fades out
 * at its foot. Easy's hint keeps its own row, so it always shows.
 */
@Composable
private fun NarrationBlock(
    narration: String,
    notice: String?,
    modifier: Modifier = Modifier,
) {
    val scroll = remember(narration, notice) { ScrollState(0) }
    val fadePx = with(LocalDensity.current) { UiConfig.NARRATION_FADE_DP.dp.toPx() }
    Column(
        modifier =
            modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (scroll.canScrollForward) {
                        drawRect(
                            brush = Brush.verticalGradient(AdventioArt.FadeMask, startY = size.height - fadePx, endY = size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
                .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp),
    ) {
        Narration(narration)
        notice?.let { Notice(it) }
    }
}

/** Body role (UI-09) at the Text size (UI-15). */
@Composable
private fun Narration(text: String) {
    Text(text = text, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
}

/** The COMPANION beat: "{name} is with you…" (mockups). */
@Composable
private fun EntranceRow(header: StoryHeader) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(UiConfig.ENTRANCE_CORNER_DP.dp))
                .background(PicoTheme.colorScheme.fillTertiary)
                .padding(horizontal = UiConfig.ENTRANCE_PADDING_H_DP.dp, vertical = UiConfig.ENTRANCE_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.ENTRANCE_GAP_DP.dp),
    ) {
        CompanionAvatar(header.companionId, UiConfig.ENTRANCE_AVATAR_DP.dp, art = header.companionArt, monogramStyle = PicoTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.companion_entrance, header.companionName),
            color = PicoTheme.colorScheme.labelPrimary,
            style = PicoTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Easy's hint (FR-07): a "Hint" pill and the hint in italics. */
@Composable
private fun HintRow(hint: String) {
    val colors = PicoTheme.colorScheme
    val shape = AdventioShapes.Pill
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
        Row(
            modifier =
                Modifier
                    .clip(shape)
                    .background(colors.alert.copy(alpha = UiConfig.TINT_ALPHA))
                    .border(1.dp, colors.alert, shape)
                    .padding(horizontal = UiConfig.HINT_CHIP_PADDING_H_DP.dp, vertical = UiConfig.HINT_CHIP_PADDING_V_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UiConfig.HINT_ICON_GAP_DP.dp),
        ) {
            Icon(painter = painterResource(R.drawable.ic_hint), contentDescription = null, modifier = Modifier.size(UiConfig.HINT_ICON_DP.dp), tint = colors.labelPrimary)
            Text(text = stringResource(R.string.hint), color = colors.labelPrimary, style = PicoTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        // Part of the scene's narration (FR-06), so it follows the Text size.
        Text(
            text = hint,
            color = colors.labelPrimary,
            style = AdventioType.reading(PicoTheme.typography.bodyLarge),
            fontStyle = FontStyle.Italic,
        )
    }
}

/** The companion's rescue or fail line: body role, bold (UI-09), at the Text size like the narration it ends. */
@Composable
private fun Notice(text: String) {
    Text(text = text, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyLarge), fontWeight = FontWeight.Bold)
}

@Composable
private fun LosingNote(optionText: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.CONSOLE_NOTE_ICON_DP.dp),
            tint = PicoTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.losing_choice_note, optionText),
            color = PicoTheme.colorScheme.labelSecondary,
            style = AdventioType.reading(PicoTheme.typography.bodyMedium),
        )
    }
}

@Composable
private fun Pips(
    total: Int,
    filled: Int,
    width: Int,
    height: Int,
    gap: Int,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
        repeat(total) { index ->
            Box(
                modifier =
                    Modifier
                        .size(width.dp, height.dp)
                        .clip(AdventioShapes.Pill)
                        .background(if (index < filled) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.fillSecondary),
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

private fun resultLabel(action: ResultAction): Int =
    when (action) {
        ResultAction.PLAY_AGAIN -> R.string.play_again
        ResultAction.TRY_AGAIN -> R.string.try_again
        ResultAction.CHANGE_COMPANION -> R.string.change_companion
        ResultAction.CHANGE_STORY -> R.string.another_story
        ResultAction.LOBBY -> R.string.lobby
    }

private const val MS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60
