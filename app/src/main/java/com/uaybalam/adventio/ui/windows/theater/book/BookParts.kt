package com.uaybalam.adventio.ui.windows.theater.book

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BookUiConfig
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.Storybook
import com.uaybalam.adventio.ui.theme.StorybookType

/** Which page of the spread: the gutter (spine) is on a left page's right edge and a right page's left edge. */
enum class PageSide { LEFT, RIGHT }

/**
 * False on a staged page, composed only so a page turn can capture it (BookPanel): its controls take no input and show
 * no hover, so nothing under the live page reacts to the pointer.
 */
val LocalBookInput = staticCompositionLocalOf { true }

/** A control's hover, click and haptics, or nothing on a staged page. */
@Composable
private fun Modifier.bookInput(
    enabled: Boolean,
    then: @Composable Modifier.() -> Modifier,
): Modifier = if (LocalBookInput.current) spatialHoverEffect(enabled = enabled).then() else this

/**
 * A page of the book (2026-11-16): cream paper with the gutter's shadow toward the spine, the folio at the foot, and
 * [content] padded wider on the gutter side. The content scrolls when the Text size setting makes it taller (UI-15).
 */
@Composable
fun BookPageFrame(
    side: PageSide,
    folio: Int?,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gutterOnRight = side == PageSide.LEFT
    val shadow = with(LocalDensity.current) { BookUiConfig.GUTTER_SHADOW_DP.dp.toPx() }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Storybook.paper(size.width, size.height))
                    drawRect(Storybook.gutter(gutterOnRight, size.width, shadow))
                },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (scrollable && LocalBookInput.current) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(
                        start = (if (gutterOnRight) BookUiConfig.PAGE_PAD_OUTER_DP else BookUiConfig.PAGE_PAD_GUTTER_DP).dp,
                        end = (if (gutterOnRight) BookUiConfig.PAGE_PAD_GUTTER_DP else BookUiConfig.PAGE_PAD_OUTER_DP).dp,
                        top = BookUiConfig.PAGE_PAD_TOP_DP.dp,
                        bottom = BookUiConfig.PAGE_PAD_BOTTOM_DP.dp,
                    ),
            content = content,
        )
        if (folio != null) {
            val shift = BookUiConfig.FOLIO_SHIFT_DP.dp
            Text(
                text = folio.toString(),
                style = StorybookType.Folio,
                color = Storybook.Ink2,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .offset(x = if (gutterOnRight) -shift else shift)
                        .padding(bottom = BookUiConfig.PAGE_PAD_BOTTOM_DP.dp / 2),
            )
        }
    }
}

/**
 * A hairline round [shape], drawn over the content inside its bounds like Modifier.border: the page's printed ink rules
 * (the story's genre themes and the paper console draw their outlines the same way, in the draw phase).
 */
fun Modifier.inkOutline(
    width: Dp,
    color: Color,
    shape: Shape = RectangleShape,
): Modifier =
    drawWithContent {
        drawContent()
        val stroke = width.toPx()
        val inner = Size(size.width - stroke, size.height - stroke)
        if (inner.width > 0f && inner.height > 0f) {
            translate(stroke / 2, stroke / 2) { drawOutline(shape.createOutline(inner, layoutDirection, this), color, style = Stroke(stroke)) }
        }
    }

/** A small capital line over a page's title ("SECTION I OF III", "THE GENRES"). */
@Composable
fun Kicker(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text = text.uppercase(), style = StorybookType.Kicker, color = Storybook.Ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** "Section n of III": the kicker over a setup step, on its guide page and on the console. */
@Composable
fun sectionKicker(section: Int): String =
    stringResource(
        R.string.book_section_of,
        stringResource(
            when (section) {
                1 -> R.string.book_numeral_1
                2 -> R.string.book_numeral_2
                else -> R.string.book_numeral_3
            },
        ),
    )

/**
 * A page's title on one line: a title too wide for the page shrinks until it fits, like the prototype's fit().
 * [modifier] goes on the text itself, so baseline modifiers see its lines.
 */
@Composable
fun PageTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidth = constraints.maxWidth
        val style = remember(text, maxWidth, measurer) { fitOneLine(measurer, text, StorybookType.Title, maxWidth) }
        Text(text = text, style = style, color = Storybook.Ink, maxLines = 1, modifier = modifier)
    }
}

private fun fitOneLine(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidth: Int,
): TextStyle {
    var size = style.fontSize.value
    while (size > BookUiConfig.TITLE_MIN_SP && measurer.measure(text, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1).size.width > maxWidth) {
        size -= BookUiConfig.TITLE_STEP_SP
    }
    return style.copy(fontSize = size.sp)
}

/** Two rules and an ink diamond under a guide's title (the prototype's ornament()). */
@Composable
fun Ornament(modifier: Modifier = Modifier) {
    val rule = Modifier.width(BookUiConfig.ORNAMENT_RULE_DP.dp).height(BookUiConfig.ORNAMENT_RULE_H_DP.dp).background(Storybook.InkFaint)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(rule)
        Diamond(BookUiConfig.ORNAMENT_DIAMOND_DP.dp, Storybook.Ink, Modifier.padding(horizontal = BookUiConfig.ORNAMENT_DIAMOND_PAD_DP.dp))
        Box(rule)
    }
}

/**
 * Places its content so its first baseline sits [gap] under the top of its slot: the prototype set its guide pages
 * from baseline to baseline (2026-11-17). Content without a baseline keeps its top.
 */
fun Modifier.firstBaselineAt(gap: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val baseline = placeable[FirstBaseline]
        val top = if (baseline == AlignmentLine.Unspecified) 0 else gap.roundToPx() - baseline
        layout(placeable.width, (placeable.height + top).coerceAtLeast(0)) { placeable.place(0, top) }
    }

/** Ends its content's slot at its last baseline, so the next gap counts from that line and not from under its descent. */
fun Modifier.endAtLastBaseline(): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val baseline = placeable[LastBaseline]
        layout(placeable.width, if (baseline == AlignmentLine.Unspecified) placeable.height else baseline) { placeable.place(0, 0) }
    }

/** Places its content so its middle sits [gap] under the top of its slot, and ends the slot there. */
fun Modifier.middleAt(gap: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val middle = gap.roundToPx()
        layout(placeable.width, middle) { placeable.place(0, middle - placeable.height / 2) }
    }

/** A square turned 45°, filled with [fill] or, with [outline], drawn as a ring. */
@Composable
fun Diamond(
    size: Dp,
    fill: Color?,
    modifier: Modifier = Modifier,
    outline: Color? = null,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .rotate(DIAMOND_TURN_DEG)
                .then(if (fill != null) Modifier.background(fill) else Modifier)
                .then(if (outline != null) Modifier.inkOutline(BookUiConfig.RULE_DP.dp, outline) else Modifier),
    )
}

/** A section's small-capital label with a hairline rule under its baseline ("HOW TO PLAY", "SOUND"): the prototype's section(). */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = text.uppercase(), style = StorybookType.Section, color = Storybook.Ink2, modifier = Modifier.endAtLastBaseline())
        Spacer(Modifier.height(BookUiConfig.SECTION_RULE_GAP_DP.dp))
        Box(Modifier.fillMaxWidth().height(BookUiConfig.SECTION_RULE_H_DP.dp).background(Storybook.InkLine))
    }
}

/**
 * I, II, III items in [style] (the prototype's "How to play" list), each numeral on its item's first line: the first
 * item's baseline [first] under the list's top, each next one [next] under the last line before it.
 */
@Composable
fun NumberedItems(
    items: List<String>,
    style: TextStyle,
    first: Dp,
    next: Dp,
) {
    Column {
        items.forEachIndexed { index, item ->
            Row(modifier = Modifier.firstBaselineAt(if (index == 0) first else next).endAtLastBaseline()) {
                Text(
                    text = ROMAN[index],
                    style = StorybookType.Numeral,
                    color = Storybook.Navy,
                    modifier = Modifier.width(BookUiConfig.ITEM_NUMERAL_W_DP.dp).alignByBaseline(),
                )
                Text(text = item, style = style, color = Storybook.Ink, modifier = Modifier.weight(1f).alignByBaseline())
            }
        }
    }
}

/**
 * A pickable card on a page (the prototype's cards): paper, an ink hairline, a navy frame and a ribbon tab when
 * selected; hover lifts it a little. Clicks give PICO's indication and haptics (SP-08).
 */
@Composable
fun BookCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(BookUiConfig.CARD_CORNER_DP.dp)
    val lift =
        when {
            selected -> BookUiConfig.CARD_LIFT_DP
            hovered && enabled -> BookUiConfig.CARD_LIFT_DP / 2
            else -> 0f
        }
    Box(modifier = modifier.offset(y = -lift.dp).alpha(if (enabled) 1f else LocalDisableAlpha.current)) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(if (selected) Storybook.CardHi else Storybook.Card)
                    .inkOutline(
                        width = (if (selected) BookUiConfig.CARD_BORDER_SELECTED_DP else BookUiConfig.CARD_BORDER_DP).dp,
                        color =
                            when {
                                selected -> Storybook.Navy
                                hovered && enabled -> Storybook.NavyHoverRing
                                else -> Storybook.InkLine
                            },
                        shape = shape,
                    ).bookInput(enabled) {
                        selectable(
                            selected = selected,
                            enabled = enabled,
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            role = Role.RadioButton,
                            onClick = onClick,
                        ).controllerHapticFeedback(interactionSource = interaction)
                    }.padding(BookUiConfig.CARD_PAD_DP.dp),
        ) { content() }
        if (selected) {
            RibbonTab(Modifier.align(Alignment.TopEnd).padding(end = BookUiConfig.RIBBON_INSET_DP.dp).offset(y = -BookUiConfig.CARD_LIFT_DP.dp))
        }
    }
}

/** The selected card's navy bookmark, hanging from its top edge. */
@Composable
fun RibbonTab(modifier: Modifier = Modifier, color: Color = Storybook.Navy) {
    Canvas(modifier = modifier.size(BookUiConfig.RIBBON_W_DP.dp, BookUiConfig.RIBBON_H_DP.dp)) {
        val notch = size.width * RIBBON_NOTCH
        val path =
            Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(size.width / 2, size.height - notch)
                lineTo(0f, size.height)
                close()
            }
        drawPath(path, color)
    }
}

/** One diamond per story in the genre, the won ones filled navy, and "x of y won". */
@Composable
fun WonDiamonds(won: Int, total: Int, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp * 2)) {
        repeat(total) { index ->
            Diamond(BookUiConfig.WON_DIAMOND_DP.dp, if (index < won) Storybook.Navy else null, outline = if (index < won) null else Storybook.InkFaint)
        }
        Text(text = label, style = StorybookType.Won, color = Storybook.Ink, modifier = Modifier.padding(start = UiConfig.CHIP_PADDING_V_DP.dp))
    }
}

/** A won story's stamp: navy on cream, tipped a little. */
@Composable
fun WonStamp(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = StorybookType.Stamp,
        color = Storybook.Navy,
        modifier =
            modifier
                .rotate(STAMP_TILT_DEG)
                .clip(RoundedCornerShape(UiConfig.CHIP_PADDING_V_DP.dp))
                .background(Storybook.CardHi)
                .inkOutline(BookUiConfig.CARD_BORDER_SELECTED_DP.dp, Storybook.Navy, RoundedCornerShape(UiConfig.CHIP_PADDING_V_DP.dp))
                .padding(horizontal = BookUiConfig.STAMP_PAD_H_DP.dp, vertical = BookUiConfig.STAMP_PAD_V_DP.dp),
    )
}

/** A whole-row switch in the book's look (SP-08: at least 56 dp tall), with its caption. */
@Composable
fun BookToggleRow(
    title: String,
    caption: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = BookUiConfig.SETTING_ROW_DP.dp)
                .clip(RoundedCornerShape(BookUiConfig.CARD_CORNER_DP.dp))
                .background(if (hovered) Storybook.InkHover else Color.Transparent)
                .bookInput(enabled = true) {
                    toggleable(value = checked, interactionSource = interaction, indication = LocalIndication.current, role = Role.Switch, onValueChange = onCheckedChange)
                        .controllerHapticFeedback(interactionSource = interaction)
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StorybookType.reading(StorybookType.SettingLabel), color = Storybook.Ink)
            if (caption != null) Text(text = caption, style = StorybookType.reading(StorybookType.SettingCaption), color = Storybook.Ink2)
        }
        BookSwitch(checked)
    }
}

/** The switch's track and knob: navy and cream on, paper and an ink ring off. */
@Composable
private fun BookSwitch(checked: Boolean) {
    Box(
        modifier =
            Modifier
                .size(BookUiConfig.TOGGLE_W_DP.dp, BookUiConfig.TOGGLE_H_DP.dp)
                .clip(CircleShape)
                .background(if (checked) Storybook.Navy else Storybook.Toggle)
                .then(if (checked) Modifier else Modifier.inkOutline(BookUiConfig.CARD_BORDER_DP.dp, Storybook.InkFaint, CircleShape)),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            modifier =
                Modifier
                    .padding(horizontal = ((BookUiConfig.TOGGLE_H_DP - BookUiConfig.TOGGLE_KNOB_DP) / 2).dp)
                    .size(BookUiConfig.TOGGLE_KNOB_DP.dp)
                    .clip(CircleShape)
                    .background(if (checked) Storybook.Cream else Storybook.CardHi)
                    .then(if (checked) Modifier else Modifier.inkOutline(BookUiConfig.CARD_BORDER_DP.dp, Storybook.InkFaint, CircleShape)),
        )
    }
}

/** A row of choices, the chosen one navy (the prototype's segmented control). */
@Composable
fun <T> BookSegments(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(BookUiConfig.SEGMENT_CORNER_DP.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(BookUiConfig.SEGMENT_H_DP.dp)
                .alpha(if (enabled) 1f else LocalDisableAlpha.current)
                .clip(shape)
                .background(Storybook.Card)
                .inkOutline(BookUiConfig.CARD_BORDER_DP.dp, Storybook.InkLine, shape)
                .padding(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        options.forEach { (label, value) ->
            val on = value == selected
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(shape)
                        .background(
                            when {
                                on -> Storybook.Navy
                                hovered -> Storybook.InkHover
                                else -> Color.Transparent
                            },
                        ).bookInput(enabled) {
                            selectable(selected = on, enabled = enabled, interactionSource = interaction, indication = LocalIndication.current, role = Role.RadioButton) {
                                onSelect(value)
                            }.controllerHapticFeedback(interactionSource = interaction)
                        },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, style = if (on) StorybookType.SegmentSelected else StorybookType.Segment, color = if (on) Storybook.Cream else Storybook.Ink, maxLines = 1)
            }
        }
    }
}

/** Reset progress: a red-outlined button that asks for a second tap (CONFIRM_ARM_MS). */
@Composable
fun BookResetButton(
    text: String,
    armedText: String,
    armed: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(BookUiConfig.SEGMENT_CORNER_DP.dp)
    Box(
        modifier =
            Modifier
                .heightIn(min = BookUiConfig.RESET_H_DP.dp)
                .width(BookUiConfig.RESET_W_DP.dp)
                .clip(shape)
                .background(if (armed || hovered) Storybook.Red.copy(alpha = RESET_TINT) else Color.Transparent)
                .inkOutline(BookUiConfig.CARD_BORDER_SELECTED_DP.dp, Storybook.Red, shape)
                .bookInput(enabled = true) {
                    clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
                        .controllerHapticFeedback(interactionSource = interaction)
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = if (armed) armedText else text, style = StorybookType.SegmentSelected, color = Storybook.Red, maxLines = 1)
    }
}

/** Fills a card's text column: [style] at the Text size setting, clipped to [maxLines]. */
@Composable
fun CardText(text: String, style: TextStyle, color: Color, maxLines: Int, reading: Boolean = false) {
    Text(
        text = text,
        style = if (reading) StorybookType.reading(style) else style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

private const val DIAMOND_TURN_DEG = 45f
private const val STAMP_TILT_DEG = -5f
private const val RIBBON_NOTCH = 0.45f
private const val RESET_TINT = 0.09f
private val ROMAN = listOf("I", "II", "III", "IV", "V")
