package com.uaybalam.adventio.ui.windows.theater

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.windows.theater.setup.CompanionScreen
import com.uaybalam.adventio.ui.windows.theater.setup.DifficultyScreen
import com.uaybalam.adventio.ui.windows.theater.setup.GenreScreen
import com.uaybalam.adventio.ui.windows.theater.setup.SettingsScreen
import com.uaybalam.adventio.ui.windows.theater.setup.StoryScreen
import com.uaybalam.adventio.ui.windows.theater.setup.TitleScreen
import kotlinx.coroutines.delay

/**
 * The screen region (SP-03, 1600×900 dp). During setup it is system glass (`Material.Regular`, so PicoTheme's
 * adaptive labels stay readable in light and dark surroundings) hosting the current setup screen; in story
 * mode it is transparent over the video panel and draws the UI-08 overlays.
 */
@Composable
fun ScreenArea(
    state: TheaterUiState,
    overlay: ScreenOverlayState,
    debug: Boolean,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(UiConfig.SCREEN_CORNER_DP.dp)
    val story = state.story
    if (story != null) {
        StoryOverlays(story, overlay, debug, modifier.clip(shape))
        return
    }
    Box(
        modifier =
            modifier
                .clip(shape)
                .backgroundMaterial(enable = true, style = Material.Regular)
                .border(1.dp, PicoTheme.colorScheme.dividerLine, shape),
    ) {
        val selection = state.selection
        val catalog = state.catalog
        when (state.nav.current) {
            LobbyRoute.TITLE -> TitleScreen()
            LobbyRoute.DIFFICULTY ->
                DifficultyScreen(selected = selection.difficulty, onSelect = { onEvent(TheaterEvent.SelectDifficulty(it)) })
            LobbyRoute.COMPANION ->
                CompanionScreen(
                    companions = catalog.companions,
                    selectedId = selection.companionId,
                    difficulty = selection.difficulty,
                    onSelect = { onEvent(TheaterEvent.SelectCompanion(it)) },
                )
            LobbyRoute.GENRE ->
                GenreScreen(genres = catalog.genres, selectedId = selection.genreId, onSelect = { onEvent(TheaterEvent.SelectGenre(it)) })
            LobbyRoute.STORY ->
                StoryScreen(
                    stories = catalog.storiesFor(selection.genreId),
                    selectedId = selection.storyId,
                    onSelect = { onEvent(TheaterEvent.SelectStory(it)) },
                )
            LobbyRoute.SETTINGS -> SettingsScreen(settings = state.settings, onEvent = onEvent)
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
        }
    }
}

@Composable
private fun StoryOverlays(
    story: StoryUi,
    overlay: ScreenOverlayState,
    debug: Boolean,
    modifier: Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        val thumbAlpha by animateFloatAsState(
            targetValue = if (overlay.thumbVisible) 1f else 0f,
            animationSpec = tween(durationMillis = overlay.thumbFadeMs.toInt()),
            label = "thumb",
        )
        val thumbnail = overlay.thumbnailPath
        if (thumbnail != null && thumbAlpha > 0f) {
            AssetImage(assetPath = thumbnail, modifier = Modifier.fillMaxSize().alpha(thumbAlpha))
        }
        if (overlay.missingClipId != null && thumbnail == null) {
            GenreBackdrop(story)
        }
        val blackAlpha by animateFloatAsState(
            targetValue = overlay.blackAlpha,
            animationSpec = tween(durationMillis = overlay.blackFadeMs.toInt()),
            label = "black",
        )
        if (blackAlpha > 0f) {
            Box(modifier = Modifier.fillMaxSize().alpha(blackAlpha).background(AdventioArt.Black))
        }
        TitleChip(story, Modifier.align(Alignment.TopStart))
        val missing = overlay.missingClipId
        if (debug && missing != null) {
            MissingClipChip(missing, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** A cue with neither video nor thumbnail: the genre accent fading to the backdrop, story title centered (UI-08). */
@Composable
private fun GenreBackdrop(story: StoryUi) {
    val art = AdventioArt.genre(story.genreId)
    Box(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(art.light, AdventioArt.Backdrop))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = story.storyTitle,
            color = PicoTheme.colorScheme.labelPrimary,
            style = PicoTheme.typography.displayLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** The story title in the top-left corner, fading out after [UiConfig.TITLE_CHIP_MS] (UI-08). */
@Composable
private fun TitleChip(story: StoryUi, modifier: Modifier) {
    var visible by remember(story.storyId) { mutableStateOf(true) }
    LaunchedEffect(story.storyId) {
        delay(UiConfig.TITLE_CHIP_MS)
        visible = false
    }
    val alpha by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = tween(UiConfig.TITLE_CHIP_FADE_MS), label = "title")
    if (alpha > 0f) {
        OverlayChip(modifier = modifier.alpha(alpha)) {
            Text(text = story.storyTitle, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MissingClipChip(clipId: String, modifier: Modifier) {
    OverlayChip(modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp),
            tint = PicoTheme.colorScheme.alert,
        )
        Text(text = stringResource(R.string.clip_missing_debug, clipId), color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.labelLarge)
    }
}

@Composable
private fun OverlayChip(modifier: Modifier, content: @Composable () -> Unit) {
    Row(
        modifier =
            modifier
                .padding(UiConfig.OVERLAY_CHIP_MARGIN_DP.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(AdventioArt.Scrim)
                .padding(horizontal = UiConfig.CHIP_PADDING_H_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        content()
    }
}
