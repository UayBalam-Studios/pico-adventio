package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.common.PlaceholderArt
import com.uaybalam.adventio.ui.common.SelectableCard
import com.uaybalam.adventio.ui.common.genreGlyph
import com.uaybalam.adventio.ui.common.monogramOf
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.windows.theater.StoryCardUi

/**
 * UI-05: the selected genre's stories, each with its intro thumbnail (or placeholder art), its difficulty (the
 * story's own since 2026-10-20) and "Won".
 */
@Composable
fun StoryScreen(
    stories: List<StoryCardUi>,
    accent: String?,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(UiConfig.SCREEN_PADDING_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.STORY_CARD_GAP_DP.dp),
    ) {
        stories.forEach { card ->
            val story = card.story
            SelectableCard(
                selected = story.id == selectedId,
                onClick = { onSelect(story.id) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(UiConfig.STORY_CARD_CORNER_DP.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AssetImage(assetPath = card.thumbnail, modifier = Modifier.fillMaxSize()) {
                        PlaceholderArt(
                            monogram = monogramOf(story.title),
                            gradient = AdventioArt.story(story.id, story.genre, accent),
                            modifier = Modifier.fillMaxSize(),
                            glyph = genreGlyph(story.genre),
                        )
                    }
                    if (card.won) WonBadge(Modifier.align(Alignment.TopStart))
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(UiConfig.CARD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
                ) {
                    story.level?.let { DifficultyLabel(it) }
                    Text(text = story.title, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.displaySmall)
                    // Never cut (FR-21 keeps it to 110 characters): at larger Text sizes the art above gives way.
                    Text(
                        text = story.logline,
                        color = PicoTheme.colorScheme.labelSecondary,
                        style = AdventioType.reading(PicoTheme.typography.bodyLarge),
                    )
                }
            }
        }
    }
}

/** "Won" with a check icon, on a scrim over the art (UI-05, Setup.dc.html, which says "Won on {difficulty}"). */
@Composable
private fun WonBadge(modifier: Modifier) {
    Row(
        modifier =
            modifier
                .padding(UiConfig.OVERLAY_CHIP_MARGIN_DP.dp)
                .clip(AdventioShapes.Pill)
                .background(AdventioArt.Scrim)
                .padding(horizontal = UiConfig.CHIP_PADDING_H_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.NOTE_ICON_DP.dp),
            tint = PicoTheme.colorScheme.labelPrimaryLight,
        )
        Text(
            text = stringResource(R.string.won_badge),
            color = PicoTheme.colorScheme.labelPrimaryLight,
            style = PicoTheme.typography.labelMedium,
        )
    }
}
