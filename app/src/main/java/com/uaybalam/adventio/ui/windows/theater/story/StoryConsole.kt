package com.uaybalam.adventio.ui.windows.theater.story

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonChip
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.ChipsDefaults
import com.pico.spatial.ui.design.CircularProgressDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.ui.common.abilityKindName
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.run.RunOutcome
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.MinigameUi
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.run.TimerUi
import com.uaybalam.adventio.ui.common.CompanionAvatar
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.fillBrush
import com.uaybalam.adventio.ui.common.genreButtonSurface
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.DotLook
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.ResultAction
import com.uaybalam.adventio.ui.windows.theater.StoryHeader
import com.uaybalam.adventio.ui.windows.theater.StoryUi
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import com.uaybalam.adventio.ui.common.difficultyName

/**
 * The story console (UI-09, docs/ui/mockups/Theater.dc.html story states): the header row, then either the
 * running story (narration with Continue at its end, the rescue, hint and notice lines, the option cards) or
 * Results (UI-12). A user pause draws the pause menu over it (UI-11); the story underneath keeps its size. Its text,
 * buttons, chips and dots follow the story's genre theme (2026-10-23); [hoverCard] (DBG `hover_card`, 1-based) shows
 * that card hovered.
 */
@Composable
fun ColumnScope.StoryConsole(
    story: StoryUi,
    onEvent: (TheaterEvent) -> Unit,
    hoverCard: Int? = null,
) {
    val run = story.run
    val pausedHeight = if (run.userPaused) Modifier.heightIn(min = UiConfig.PAUSE_MENU_MIN_HEIGHT_DP.dp) else Modifier
    Box(modifier = Modifier.weight(1f, fill = false).then(pausedHeight)) {
        Column(
            modifier = Modifier.graphicsLayer { alpha = if (run.userPaused) 0f else 1f },
            verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp),
        ) {
            HeaderRow(story.header, run, onEvent)
            if (run.outcome == null) StoryBody(run, onEvent, hoverCard) else ResultsPanel(story, onEvent)
        }
        if (run.userPaused) PauseMenu(story.pauseMenu, onEvent, Modifier.matchParentSize())
    }
}

@Composable
private fun HeaderRow(header: StoryHeader, run: RunUi, onEvent: (TheaterEvent) -> Unit) {
    val colors = PicoTheme.colorScheme
    val look = LocalGenreTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.STORY_HEADER_GAP_DP.dp)) {
        if (look == null) {
            CompanionAvatar(header.companionId, UiConfig.CONSOLE_AVATAR_DP.dp, art = header.companionArt, monogramStyle = StoryType.monogram)
        } else {
            CompanionAvatar(
                header.companionId,
                UiConfig.CONSOLE_AVATAR_DP.dp,
                art = header.companionArt,
                monogramStyle = StoryType.monogram,
                shape = look.avatarShape,
                ring = GenreFixed.AvatarRing,
                ringWidth = GenreFixed.AvatarRingWidth,
            )
        }
        Column {
            val name = StoryType.name
            Text(text = name.text(header.companionName), color = colors.labelPrimary, style = name.style, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
                Text(
                    text = abilityLine(header.abilityKind, header.abilityName, run.charges),
                    color = colors.labelSecondary,
                    style = StoryType.abilityLine,
                    maxLines = 1,
                )
                Pips(total = run.maxCharges, filled = run.charges, width = UiConfig.CHARGE_PIP_DP, height = UiConfig.CHARGE_PIP_DP, gap = UiConfig.CHARGE_PIP_GAP_DP)
            }
        }
        if (run.abilityVisible) {
            // GUARD called for the pick (2026-11-28): the button stays, disabled, saying so until the pick's flip is over.
            val ready = if (run.abilityReady) stringResource(R.string.ability_ready, header.abilityName) else null
            if (look == null) {
                val label = ready ?: stringResource(R.string.use_ability, header.abilityName, run.charges)
                ButtonChip(
                    label = {
                        // design-style: inherited-content-color ButtonChip
                        Text(text = label, maxLines = 1)
                    },
                    onClick = { onEvent(TheaterEvent.UseAbility) },
                    leadingIcon = {
                        // design-style: inherited-content-color ButtonChip
                        Icon(painter = painterResource(R.drawable.ic_ability), contentDescription = null, modifier = Modifier.size(UiConfig.CONSOLE_NOTE_ICON_DP.dp))
                    },
                    enabled = run.abilityEnabled,
                    chipSize = ChipsDefaults.chipSize(UiConfig.ABILITY_CHIP_HEIGHT_DP.dp),
                )
            } else {
                AbilityButton(ready ?: stringResource(R.string.use_ability_short, header.abilityName), run.abilityEnabled, look) { onEvent(TheaterEvent.UseAbility) }
            }
        }
        // The progress takes the room between the ability and the countdown, centered in it; when a theme's wider type
        // leaves too little, its label ellipsizes rather than pushing the pause button out.
        SceneProgress(header, run, Modifier.weight(1f))
        run.timer?.let { timer -> RunConfig.decisionMs(header.difficulty)?.let { CountdownChip(timer, it) } }
        if (run.outcome == null) PauseButton(look) { onEvent(TheaterEvent.PauseRun) }
    }
}

/** The ability in a genre theme (2026-10-23): ButtonChip takes no shape, so it's a Button in the theme's secondary look. */
@Composable
private fun AbilityButton(
    label: String,
    enabled: Boolean,
    look: GenreTheme,
    onClick: () -> Unit,
) {
    val button = look.button
    val style = StoryType.ability
    Button(
        onClick = onClick,
        modifier =
            Modifier.genreButtonSurface(
                fillBrush(listOf(button.secondaryFill)),
                button.shape,
                button.secondaryBorder,
                GenreFixed.Hairline,
                if (enabled) 1f else LocalDisableAlpha.current,
            ),
        enabled = enabled,
        size = ButtonDefaults.buttonSize(minWidth = UiConfig.ABILITY_CHIP_HEIGHT_DP.dp, height = UiConfig.ABILITY_CHIP_HEIGHT_DP.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = look.text),
        contentPadding = PaddingValues(horizontal = GenreFixed.AbilityPadding),
        shape = button.shape,
    ) {
        // design-style: inherited-content-color Button
        Icon(painter = painterResource(R.drawable.ic_ability), contentDescription = null, modifier = Modifier.size(UiConfig.CONSOLE_NOTE_ICON_DP.dp))
        Spacer(Modifier.width(UiConfig.HINT_ICON_GAP_DP.dp))
        // design-style: inherited-content-color Button
        Text(text = style.text(label), style = style.style, maxLines = 1)
    }
}

@Composable
private fun PauseButton(
    look: GenreTheme?,
    onClick: () -> Unit,
) {
    val size = IconButtonDefaults.iconButtonSize(UiConfig.PAUSE_BUTTON_DP.dp)
    val icon: @Composable () -> Unit = {
        // design-style: inherited-content-color IconButton
        Icon(
            painter = painterResource(R.drawable.ic_pause),
            contentDescription = stringResource(R.string.pause),
            modifier = Modifier.size(UiConfig.PAUSE_ICON_DP.dp),
        )
    }
    if (look == null) {
        IconButton(onClick = onClick, size = size, content = icon)
    } else {
        val button = look.button
        IconButton(
            onClick = onClick,
            modifier = Modifier.genreButtonSurface(fillBrush(listOf(button.secondaryFill)), button.iconShape, button.secondaryBorder, GenreFixed.Hairline, 1f),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = look.text),
            size = size,
            shape = button.iconShape,
            content = icon,
        )
    }
}

/** "Introduction · Normal", "Scene 2 of 3 · Normal" or "Epilogue · Normal", over three progress pips. */
@Composable
private fun SceneProgress(
    header: StoryHeader,
    run: RunUi,
    modifier: Modifier = Modifier,
) {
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
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(UiConfig.STEP_DOT_GAP_DP.dp)) {
        val label = StoryType.label
        Text(
            text = label.text(stringResource(R.string.story_progress, stage, difficultyName(header.difficulty))),
            color = PicoTheme.colorScheme.labelSecondary,
            style = label.style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val dots = LocalGenreTheme.current?.dots
        if (dots == null) {
            Pips(total = RunConfig.SCENES, filled = filled, width = UiConfig.SCENE_DOT_WIDTH_DP, height = UiConfig.STEP_DOT_HEIGHT_DP, gap = UiConfig.SCENE_DOT_GAP_DP)
        } else {
            SceneDots(total = RunConfig.SCENES, filled = filled, dots = dots)
        }
    }
}

/** A genre theme's scene dots: fantasy's diamonds, sci-fi's bars, action's leaning bars. */
@Composable
private fun SceneDots(
    total: Int,
    filled: Int,
    dots: DotLook,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(dots.gap), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { index ->
            Box(
                modifier =
                    Modifier
                        .size(dots.width, dots.height)
                        .graphicsLayer { rotationZ = dots.rotation }
                        .background(if (index < filled) dots.on else dots.off, dots.shape),
            )
        }
    }
}

/** The Hard countdown (FR-09): a draining ring and m:ss; at ≤ 5 s the warning style and "Hurry". */
@Composable
private fun CountdownChip(timer: TimerUi, totalMs: Long) {
    val colors = PicoTheme.colorScheme
    val look = LocalGenreTheme.current
    val shape = look?.chipShape ?: AdventioShapes.Pill
    val seconds = ((timer.remainingMs + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
    val fill: Color
    val edge: Color?
    when {
        look == null && timer.warning -> {
            fill = colors.alert.copy(alpha = UiConfig.TINT_ALPHA)
            edge = colors.alert
        }
        look == null -> {
            fill = colors.fillTertiary
            edge = colors.dividerLine
        }
        timer.warning -> {
            fill = GenreFixed.HurryFill
            edge = colors.alert
        }
        else -> {
            fill = look.button.secondaryFill
            edge = look.button.secondaryBorder
        }
    }
    Row(
        modifier =
            Modifier
                .height(UiConfig.ABILITY_CHIP_HEIGHT_DP.dp)
                .clip(shape)
                .background(fill)
                .then(if (edge != null) Modifier.border(if (look == null) 1.dp else GenreFixed.Hairline, edge, shape) else Modifier)
                .padding(horizontal = UiConfig.COUNTDOWN_PADDING_H_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp),
    ) {
        val progress = { (timer.remainingMs.toFloat() / totalMs).coerceIn(0f, 1f) }
        if (look == null) {
            CircularProgressIndicator(progress = progress, modifier = Modifier.size(UiConfig.TIMER_RING_DP.dp))
        } else {
            CircularProgressIndicator(
                progress = progress,
                modifier = Modifier.size(UiConfig.TIMER_RING_DP.dp),
                colors = CircularProgressDefaults.circleProgressColors(indicatorColor = GenreFixed.OnDanger, backgroundColor = GenreFixed.RingTrack),
            )
        }
        Text(
            text = stringResource(R.string.countdown, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE),
            color = colors.labelPrimary,
            style = StoryType.countdown,
        )
        if (timer.warning) {
            val hurry = StoryType.hurry
            Text(text = hurry.text(stringResource(R.string.hurry)), color = colors.labelPrimary, style = hurry.style)
        }
    }
}

@Composable
private fun StoryBody(
    run: RunUi,
    onEvent: (TheaterEvent) -> Unit,
    hoverCard: Int?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp)) {
        // The narration row takes what the hint and the cards leave, so they always show; its block scrolls (UI-15).
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
        ) {
            // RESCUE (GUARD's catch, 2026-11-28): the lead-in (rescue_line) is the narration; the companion's own line follows, bold.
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
        run.minigame?.let { MinigameRow(it, onEvent) }
        if (run.cards.isNotEmpty()) {
            // The cards grow with their text (UI-15) and stay as tall as the tallest one.
            Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(UiConfig.OPTION_CARD_GAP_DP.dp)) {
                run.cards.forEachIndexed { index, card ->
                    OptionCard(
                        card = card,
                        onClick = { onEvent(TheaterEvent.ChooseOption(card.optionId)) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        forceHover = hoverCard == index + 1,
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
        val headline = StoryType.headline
        Text(
            text = headline.text(if (won) stringResource(R.string.you_won, story.header.storyTitle) else stringResource(R.string.story_ends)),
            color = PicoTheme.colorScheme.labelPrimary,
            style = headline.style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NarrationBlock(run.narration, notice = null, modifier = Modifier.weight(1f, fill = false))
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
 * The narration (UI-09) and the companion's rescue line that ends it (FR-06). Both follow the Text size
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
    Text(text = text, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(StoryType.narration))
}

/** Easy's hint (FR-07): a "Hint" pill and the hint in italics. */
@Composable
private fun HintRow(hint: String) {
    val colors = PicoTheme.colorScheme
    val look = LocalGenreTheme.current
    val shape = look?.chipShape ?: AdventioShapes.Pill
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
        Row(
            modifier =
                Modifier
                    .clip(shape)
                    .background(look?.accentSoft ?: colors.alert.copy(alpha = UiConfig.TINT_ALPHA))
                    .border(if (look == null) 1.dp else GenreFixed.Hairline, look?.accentLine ?: colors.alert, shape)
                    .padding(horizontal = UiConfig.HINT_CHIP_PADDING_H_DP.dp, vertical = UiConfig.HINT_CHIP_PADDING_V_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UiConfig.HINT_ICON_GAP_DP.dp),
        ) {
            val label = StoryType.hintLabel
            Icon(painter = painterResource(R.drawable.ic_hint), contentDescription = null, modifier = Modifier.size(UiConfig.HINT_ICON_DP.dp), tint = colors.labelPrimary)
            Text(text = label.text(stringResource(R.string.hint)), color = colors.labelPrimary, style = label.style)
        }
        // Part of the scene's narration (FR-06), so it follows the Text size.
        Text(text = hint, color = colors.labelPrimary, style = AdventioType.reading(StoryType.hint))
    }
}

/**
 * A mini-game's row: a scene's in place of its cards (2026-11-23), the story's gate while the run waits on it
 * (2026-11-25), or its breach between two scenes (2026-11-27). What it asks of the player with its button while it's on
 * offer (live when the run waits on it), or where it stands while it's being readied, started, played and ended. The
 * words are the game's own.
 */
@Composable
private fun MinigameRow(
    game: MinigameUi,
    onEvent: (TheaterEvent) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp)) {
        val words = rowWords(game)
        val note =
            when (game.status) {
                MinigameStatus.OFFERED -> words.offer
                MinigameStatus.PREPARING -> words.preparing
                MinigameStatus.RUNNING -> words.running
                MinigameStatus.ENDING -> words.ending
            }
        Text(
            text = stringResource(note),
            color = PicoTheme.colorScheme.labelSecondary,
            style = AdventioType.reading(StoryType.note),
            modifier = Modifier.weight(1f),
        )
        if (game.status == MinigameStatus.OFFERED || game.status == MinigameStatus.PREPARING) {
            PrimaryActionButton(
                text = stringResource(words.start),
                onClick = { onEvent(TheaterEvent.StartMinigame) },
                enabled = game.enabled,
            )
        }
    }
}

/** A game row's words: its button, and its note while on offer, readied, played and ending. */
private class RowWords(val start: Int, val offer: Int, val preparing: Int, val running: Int, val ending: Int)

private fun rowWords(game: MinigameUi): RowWords =
    when (game.kind) {
        MinigameKind.BALLISTA ->
            RowWords(R.string.minigame_ballista_start, R.string.minigame_ballista_offer, R.string.minigame_preparing, R.string.minigame_running, R.string.minigame_ending)
        MinigameKind.GATE ->
            RowWords(R.string.minigame_gate_start, R.string.minigame_gate_offer, R.string.minigame_gate_preparing, R.string.minigame_gate_running, R.string.minigame_gate_ending)
        MinigameKind.BREACH ->
            RowWords(R.string.minigame_breach_start, R.string.minigame_breach_offer, R.string.minigame_gate_preparing, R.string.minigame_breach_running, R.string.minigame_breach_ending)
        MinigameKind.STOPWORD ->
            if (game.lever) {
                RowWords(R.string.minigame_lever_start, R.string.minigame_lever_offer, R.string.minigame_stopword_preparing, R.string.minigame_stopword_running, R.string.minigame_lever_ending)
            } else {
                RowWords(R.string.minigame_stopword_start, R.string.minigame_stopword_offer, R.string.minigame_stopword_preparing, R.string.minigame_stopword_running, R.string.minigame_stopword_ending)
            }
    }

/** The companion's rescue line: body role, bold (UI-09), at the Text size like the narration it ends. */
@Composable
private fun Notice(text: String) {
    Text(text = text, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(StoryType.notice))
}

@Composable
private fun LosingNote(optionText: String) {
    val look = LocalGenreTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_INLINE_GAP_DP.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.CONSOLE_NOTE_ICON_DP.dp),
            tint = if (look != null) GenreFixed.NoteIcon else PicoTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.losing_choice_note, optionText),
            color = PicoTheme.colorScheme.labelSecondary,
            style = AdventioType.reading(StoryType.note),
        )
    }
}

/** The ability's charges: pills on the lobby's theme; the theme's chip shape and dot colors in a genre's. */
@Composable
private fun Pips(
    total: Int,
    filled: Int,
    width: Int,
    height: Int,
    gap: Int,
) {
    val look = LocalGenreTheme.current
    val shape = look?.chipShape ?: AdventioShapes.Pill
    Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
        repeat(total) { index ->
            val on = index < filled
            Box(
                modifier =
                    Modifier
                        .size(width.dp, height.dp)
                        .clip(shape)
                        .background(
                            when {
                                look != null && on -> look.dots.on
                                look != null -> look.dots.off
                                on -> PicoTheme.colorScheme.labelPrimary
                                else -> PicoTheme.colorScheme.fillSecondary
                            },
                        ),
            )
        }
    }
}

/** The header's ability line: REVEAL's and GUARD's uses left, or TIME's name and type (2026-11-28: it has no uses, it's always on). */
@Composable
private fun abilityLine(
    kind: AbilityKind,
    name: String,
    charges: Int,
): String =
    when (kind) {
        AbilityKind.REVEAL -> pluralStringResource(R.plurals.ability_left_reveal, charges, name, charges)
        AbilityKind.GUARD -> pluralStringResource(R.plurals.ability_left_guard, charges, name, charges)
        AbilityKind.TIME -> stringResource(R.string.companion_ability, name, abilityKindName(kind))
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
