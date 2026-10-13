package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.data.content.PreviewStory
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.common.PlaceholderArt
import com.uaybalam.adventio.ui.common.SelectableCard
import com.uaybalam.adventio.ui.common.monogramOf
import com.uaybalam.adventio.ui.theme.AdventioArt

/** UI-05: the selected genre's stories, each with its intro thumbnail or placeholder art. */
@Composable
fun StoryScreen(
    stories: List<PreviewStory>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(UiConfig.SCREEN_PADDING_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp),
    ) {
        stories.forEach { story ->
            SelectableCard(
                selected = story.id == selectedId,
                onClick = { onSelect(story.id) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                val art = Modifier.fillMaxWidth().weight(1f)
                AssetImage(assetPath = story.thumbnailAsset, modifier = art) {
                    PlaceholderArt(monogram = monogramOf(story.title), gradient = AdventioArt.story(story.id, story.genreId), modifier = art)
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(UiConfig.CARD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
                ) {
                    Text(text = story.title, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.displaySmall)
                    Text(
                        text = story.logline,
                        color = PicoTheme.colorScheme.labelSecondary,
                        style = PicoTheme.typography.bodyLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
