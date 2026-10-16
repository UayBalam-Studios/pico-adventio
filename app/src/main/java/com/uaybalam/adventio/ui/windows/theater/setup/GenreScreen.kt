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
import androidx.compose.foundation.shape.CircleShape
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
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.windows.theater.GenreUi

/** UI-04: three genre cards; a genre without a valid story is disabled with "Coming soon". */
@Composable
fun GenreScreen(
    genres: List<GenreUi>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(UiConfig.SCREEN_PADDING_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp),
    ) {
        genres.forEach { item ->
            SelectableCard(
                selected = item.genre.id == selectedId,
                onClick = { onSelect(item.genre.id) },
                enabled = item.enabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                // The bundled genre image (§6.10), or placeholder art with the genre's glyph (UI-13).
                AssetImage(assetPath = item.art, modifier = Modifier.fillMaxWidth().weight(1f)) {
                    PlaceholderArt(
                        monogram = monogramOf(item.genre.name),
                        gradient = AdventioArt.genre(item.genre.id, item.genre.accent),
                        modifier = Modifier.fillMaxSize(),
                        glyph = genreGlyph(item.genre.id),
                    )
                }
                GenreCaption(item)
            }
        }
    }
}

@Composable
private fun GenreCaption(item: GenreUi) {
    val colors = PicoTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(UiConfig.CARD_PADDING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        Text(text = item.genre.name, color = colors.labelPrimary, style = PicoTheme.typography.displaySmall)
        Text(text = item.genre.tagline, color = colors.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp)) {
            if (item.enabled) {
                repeat(item.total) { index ->
                    Box(
                        modifier =
                            Modifier
                                .size(UiConfig.WON_PIP_DP.dp)
                                .clip(CircleShape)
                                .background(if (index < item.won) colors.labelPrimary else colors.fillSecondary),
                    )
                }
                Text(text = stringResource(R.string.won_count, item.won, item.total), color = colors.labelSecondary, style = PicoTheme.typography.labelLarge)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    modifier = Modifier.size(UiConfig.WON_PIP_DP.dp),
                    tint = colors.labelSecondary,
                )
                Text(text = stringResource(R.string.coming_soon), color = colors.labelSecondary, style = PicoTheme.typography.labelLarge)
            }
        }
    }
}
