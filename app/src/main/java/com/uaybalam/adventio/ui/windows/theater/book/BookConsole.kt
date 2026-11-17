package com.uaybalam.adventio.ui.windows.theater.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BookUiConfig
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.ui.theme.Storybook
import com.uaybalam.adventio.ui.theme.StorybookType
import com.uaybalam.adventio.ui.windows.theater.ContentStatus
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import com.uaybalam.adventio.ui.windows.theater.TheaterUiState

/**
 * The console under the book (2026-11-16, Claude Design's prototype): paper with an inner ring instead of glass. On the
 * cover it offers Play, Resume and Settings with a line on how to choose; on the chapters, Back (closing the book from
 * the first), the chapter, its title and the picks so far, three diamonds and Continue or Begin story; on the settings
 * spread, Done. While the book moves it dims ([busy]); the view model ignores its buttons until the book stands still.
 */
@Composable
fun BookConsole(
    state: TheaterUiState,
    busy: Boolean,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(BookUiConfig.CONSOLE_CORNER_DP.dp)
    Column(
        modifier =
            modifier
                .alpha(if (busy) BookUiConfig.CONSOLE_BUSY_ALPHA else 1f)
                .paperPanel(shape)
                .padding(
                    start = UiConfig.CONSOLE_PADDING_H_DP.dp,
                    top = UiConfig.CONSOLE_PADDING_TOP_DP.dp,
                    end = UiConfig.CONSOLE_PADDING_H_DP.dp,
                    bottom = UiConfig.CONSOLE_PADDING_BOTTOM_DP.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(UiConfig.CONSOLE_GAP_DP.dp),
    ) {
        when (state.nav.current) {
            LobbyRoute.TITLE -> CoverConsole(state, onEvent)
            LobbyRoute.GENRE, LobbyRoute.STORY, LobbyRoute.COMPANION -> ChapterConsole(state, onEvent)
            else -> SettingsConsole(onEvent)
        }
    }
}

/** Play, Resume (while a saved run can be resumed), Settings, and how to choose, with the stories won under it. */
@Composable
private fun CoverConsole(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.TITLE_BUTTON_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        BookActionButton(
            text = stringResource(R.string.play),
            onClick = { onEvent(TheaterEvent.Play) },
            primary = true,
            enabled = state.contentStatus == ContentStatus.READY,
            icon = painterResource(R.drawable.ic_play),
            height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
        )
        state.resume?.let { resume ->
            BookActionButton(
                text = stringResource(R.string.resume),
                subtitle = stringResource(R.string.resume_subtitle, resume.storyTitle, resume.sceneNumber),
                onClick = { onEvent(TheaterEvent.RestoreRun) },
                primary = false,
                height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
            )
        }
        BookActionButton(
            text = stringResource(R.string.settings),
            onClick = { onEvent(TheaterEvent.OpenSettings) },
            primary = false,
            height = UiConfig.TITLE_BUTTON_HEIGHT_DP.dp,
        )
        Column(modifier = Modifier.weight(1f).padding(start = UiConfig.STEP_ROW_GAP_DP.dp)) {
            if (state.contentStatus == ContentStatus.LOADING) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(UiConfig.TIMER_RING_DP.dp))
                    Text(text = stringResource(R.string.content_loading), style = StorybookType.ConsoleHint, color = Storybook.Ink2)
                }
            } else if (state.contentStatus == ContentStatus.FAILED) {
                Text(text = stringResource(R.string.content_failed), style = StorybookType.ConsoleHint, color = Storybook.Red)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp)) {
                    LookIcon()
                    Text(text = hintText(), style = StorybookType.ConsoleHint, color = Storybook.Ink)
                }
                Text(
                    text = stringResource(R.string.stats_line, state.storiesWon, state.catalog.storiesTotal),
                    style = StorybookType.ConsoleSub,
                    color = Storybook.Ink2,
                    modifier = Modifier.padding(start = (BookUiConfig.HINT_ICON_DP + UiConfig.CHIP_GAP_DP).dp),
                )
            }
        }
    }
}

/** "Look at a button, then pinch to choose it.", the two verbs in bold. */
@Composable
private fun hintText() =
    buildAnnotatedString {
        val look = stringResource(R.string.console_hint_look)
        val pinch = stringResource(R.string.console_hint_pinch)
        val line = stringResource(R.string.console_hint, look, pinch)
        var at = 0
        for (word in listOf(look, pinch)) {
            val start = line.indexOf(word, at)
            if (start < 0) continue
            append(line.substring(at, start))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(word) }
            at = start + word.length
        }
        append(line.substring(at))
    }

/** The prototype's gaze mark: a ring round a dot, in navy. */
@Composable
private fun LookIcon() {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(BookUiConfig.HINT_ICON_DP.dp)) {
        val r = size.minDimension / 2
        drawCircle(Storybook.Navy, radius = r * LOOK_RING, style = Stroke(width = r * LOOK_STROKE))
        drawCircle(Storybook.Navy, radius = r * LOOK_DOT)
    }
}

/** A chapter of the setup: Back, "Chapter n of III", its title and the picks so far, the diamonds, and the step's action. */
@Composable
private fun ChapterConsole(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
) {
    val selection = state.selection
    val catalog = state.catalog
    val genre = catalog.genre(selection.genreId)
    val story = catalog.story(selection.storyId)?.story
    val companion = catalog.companion(selection.companionId)
    val route = state.nav.current
    val chapter =
        when (route) {
            LobbyRoute.GENRE -> 1
            LobbyRoute.STORY -> 2
            else -> CHAPTERS
        }
    val title =
        stringResource(
            when (route) {
                LobbyRoute.GENRE -> R.string.genre_title
                LobbyRoute.STORY -> R.string.story_title
                else -> R.string.companion_title
            },
        )
    val subtitle =
        when (route) {
            LobbyRoute.GENRE -> {
                val item = catalog.genres.firstOrNull { it.genre.id == selection.genreId }
                if (item != null) {
                    stringResource(R.string.console_genre_sub, item.genre.name, item.won, item.total)
                } else {
                    stringResource(R.string.stories_won, state.storiesWon, catalog.storiesTotal)
                }
            }
            LobbyRoute.STORY -> pair(genre?.name, story?.title)
            else -> pair(story?.title, companion?.name)
        }
    val ready =
        when (route) {
            LobbyRoute.GENRE -> selection.genreId != null
            LobbyRoute.STORY -> selection.storyId != null
            else -> state.contentStatus == ContentStatus.READY && selection.beginEnabled()
        }
    val numeral =
        stringResource(
            when (chapter) {
                1 -> R.string.book_chapter_1
                2 -> R.string.book_chapter_2
                else -> R.string.book_chapter_3
            },
        )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.STEP_ROW_GAP_DP.dp)) {
        BookRoundButton(
            onClick = { onEvent(TheaterEvent.Back) },
            description = stringResource(if (route == LobbyRoute.GENRE) R.string.close_book else R.string.previous_page),
        )
        ConsoleTitle(kicker = stringResource(R.string.book_chapter, numeral), head = title, sub = subtitle, modifier = Modifier.weight(1f))
        ChapterDiamonds(chapter)
        BookActionButton(
            text = stringResource(if (route == LobbyRoute.COMPANION) R.string.begin_story else R.string.continue_action),
            onClick = { onEvent(TheaterEvent.PrimaryAction) },
            primary = true,
            enabled = ready,
            height = UiConfig.STEP_BUTTON_HEIGHT_DP.dp,
        )
    }
}

/** Two picks so far ("Fantasy · The Sunlit Grove"), or the one there is. */
@Composable
private fun pair(
    first: String?,
    second: String?,
): String =
    when {
        first != null && second != null -> stringResource(R.string.console_pair, first, second)
        else -> first ?: second.orEmpty()
    }

/** Settings: its title, what it holds, and Done. */
@Composable
private fun SettingsConsole(onEvent: (TheaterEvent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.STEP_ROW_GAP_DP.dp)) {
        ConsoleTitle(
            kicker = stringResource(R.string.settings),
            head = stringResource(R.string.console_settings_head),
            sub = stringResource(R.string.settings_subtitle),
            modifier = Modifier.weight(1f),
        )
        BookActionButton(
            text = stringResource(R.string.done),
            onClick = { onEvent(TheaterEvent.PrimaryAction) },
            primary = true,
            height = UiConfig.STEP_BUTTON_HEIGHT_DP.dp,
        )
    }
}

@Composable
private fun ConsoleTitle(
    kicker: String,
    head: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = kicker.uppercase(), style = StorybookType.ConsoleKicker, color = Storybook.Ink2, maxLines = 1)
        Text(text = head, style = StorybookType.ConsoleHead, color = Storybook.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(text = sub, style = StorybookType.ConsoleSub, color = Storybook.Ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One diamond per chapter, the ones reached filled navy (the prototype's dots). */
@Composable
private fun ChapterDiamonds(current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(BookUiConfig.STEP_DIAMOND_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = UiConfig.CHIP_GAP_DP.dp),
    ) {
        repeat(CHAPTERS) { index ->
            val on = index < current
            Diamond(BookUiConfig.STEP_DIAMOND_DP.dp, if (on) Storybook.Navy else null, outline = if (on) null else Storybook.InkFaint)
        }
    }
}

/**
 * A console button in the book's look on PICO's Button (its hover, press and haptics): navy with a cream inner ring and
 * a dark edge under it when [primary], else ink-tinted paper with an ink border. With a [subtitle] the label takes two
 * lines, like the Title's Resume.
 */
@Composable
private fun BookActionButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean,
    height: Dp,
    enabled: Boolean = true,
    icon: Painter? = null,
    subtitle: String? = null,
) {
    val shape = RoundedCornerShape(BookUiConfig.BUTTON_CORNER_DP.dp)
    val alpha = if (enabled) 1f else LocalDisableAlpha.current
    val surface = if (primary) Modifier.primarySurface(shape, alpha) else Modifier.secondarySurface(shape, alpha)
    val content = if (primary) Storybook.Cream else Storybook.Ink
    Button(
        onClick = onClick,
        modifier = surface,
        enabled = enabled,
        size = ButtonDefaults.buttonSize(minWidth = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp, height = height),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = content),
        shape = shape,
    ) {
        if (icon != null) {
            // design-style: inherited-content-color Button
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp))
            Spacer(Modifier.width(UiConfig.ACTION_ICON_GAP_DP.dp))
        }
        if (subtitle == null) {
            // design-style: inherited-content-color Button
            Text(text = text, style = StorybookType.ConsoleButton, maxLines = 1)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // design-style: inherited-content-color Button
                Text(text = text, style = StorybookType.ConsoleButton, maxLines = 1)
                Text(text = subtitle, style = StorybookType.ConsoleButtonSub, color = Storybook.Ink2, maxLines = 1)
            }
        }
    }
}

/** The round Back button: cream paper in an ink ring. */
@Composable
private fun BookRoundButton(
    onClick: () -> Unit,
    description: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.secondarySurface(CircleShape, 1f, fill = Storybook.CardHi),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Storybook.Ink),
        size = IconButtonDefaults.iconButtonSize(BookUiConfig.BACK_ROUND_DP.dp),
        shape = CircleShape,
    ) {
        // design-style: inherited-content-color IconButton
        Icon(painter = painterResource(R.drawable.ic_back), contentDescription = description, modifier = Modifier.size(UiConfig.BACK_ICON_DP.dp))
    }
}

/** The console's paper (lit from the top), its inner ring and its ink edge. */
private fun Modifier.paperPanel(shape: Shape): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, Storybook.consolePaper(size.width, size.height))
        val ring = BookUiConfig.CONSOLE_RING_DP.dp.toPx()
        val corner = BookUiConfig.CONSOLE_CORNER_DP.dp.toPx()
        drawRoundRect(
            color = Storybook.ConsoleRing,
            topLeft = Offset(ring / 2, ring / 2),
            size = Size(size.width - ring, size.height - ring),
            cornerRadius = CornerRadius(corner - ring / 2),
            style = Stroke(width = ring),
        )
        val hair = BookUiConfig.RULE_DP.dp.toPx()
        drawRoundRect(
            color = Storybook.InkLine,
            topLeft = Offset(ring + hair / 2, ring + hair / 2),
            size = Size(size.width - 2 * ring - hair, size.height - 2 * ring - hair),
            cornerRadius = CornerRadius(corner - ring),
            style = Stroke(width = hair),
        )
        drawOutline(outline, Storybook.ConsoleEdge, style = Stroke(width = hair))
    }

/** Navy with a cream ring inside and a dark edge under it (the prototype's `.btn-primary`). */
private fun Modifier.primarySurface(
    shape: Shape,
    alpha: Float,
): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        val drop = BookUiConfig.BUTTON_SHADOW_DP.dp.toPx()
        translate(top = drop) { drawOutline(outline, Storybook.NavyShadow, alpha = alpha) }
        drawOutline(outline, Storybook.Navy, alpha = alpha)
        val inset = BookUiConfig.BUTTON_RING_DP.dp.toPx()
        val hair = BookUiConfig.RULE_DP.dp.toPx()
        drawRoundRect(
            color = Storybook.CreamRing,
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2 * inset, size.height - 2 * inset),
            cornerRadius = CornerRadius(BookUiConfig.BUTTON_CORNER_DP.dp.toPx() - inset),
            style = Stroke(width = hair),
            alpha = alpha,
        )
    }

/** Ink-tinted paper with an ink border (the prototype's `.btn-secondary`, and `.btn-round` with a cream [fill]). */
private fun Modifier.secondarySurface(
    shape: Shape,
    alpha: Float,
    fill: Color = Storybook.InkHover,
): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, fill, alpha = alpha)
        drawOutline(outline, Storybook.InkBorder, alpha = alpha, style = Stroke(width = BookUiConfig.CARD_BORDER_DP.dp.toPx()))
    }

private const val CHAPTERS = 3
private const val LOOK_RING = 0.8f
private const val LOOK_STROKE = 0.17f
private const val LOOK_DOT = 0.28f
