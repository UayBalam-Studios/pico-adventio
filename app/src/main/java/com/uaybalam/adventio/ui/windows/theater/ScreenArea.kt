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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.nav.LobbyRoute
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.LocalReduceMotion
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.setup.CompanionScreen
import com.uaybalam.adventio.ui.windows.theater.setup.GenreScreen
import com.uaybalam.adventio.ui.windows.theater.setup.SettingsScreen
import com.uaybalam.adventio.ui.windows.theater.setup.StoryScreen
import com.uaybalam.adventio.ui.windows.theater.setup.TitleScreen
import kotlinx.coroutines.delay

/**
 * The screen region (SP-03; 1600×900, 1840×1035 or 2080×1170 dp by the Screen size setting, 2026-11-07). During setup it is system glass (`Material.Regular`, so PicoTheme's
 * adaptive labels stay readable in light and dark surroundings) hosting the current setup screen; in story
 * mode it is transparent over the video panel and draws the UI-08 overlays. In a genre theme (2026-10-23) the story's
 * overlays take the theme's screen corner, which the video panel follows, and draw its border over the clip.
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
        val look = LocalGenreTheme.current
        StoryOverlays(story, overlay, debug, if (look != null) RoundedCornerShape(look.id.screenCornerDp.dp) else shape, modifier)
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
            LobbyRoute.COMPANION ->
                CompanionScreen(
                    companions = catalog.companions,
                    selectedId = selection.companionId,
                    difficulty = catalog.story(selection.storyId)?.story?.level,
                    onSelect = { onEvent(TheaterEvent.SelectCompanion(it)) },
                    art = catalog.companionArt,
                )
            LobbyRoute.GENRE ->
                GenreScreen(genres = catalog.genres, selectedId = selection.genreId, onSelect = { onEvent(TheaterEvent.SelectGenre(it)) })
            LobbyRoute.STORY ->
                StoryScreen(
                    stories = catalog.storiesFor(selection.genreId),
                    accent = catalog.genre(selection.genreId)?.accent,
                    selectedId = selection.storyId,
                    onSelect = { onEvent(TheaterEvent.SelectStory(it)) },
                )
            LobbyRoute.SETTINGS -> SettingsScreen(settings = state.settings, resetArmed = state.resetArmed, onEvent = onEvent)
            LobbyRoute.RUN, LobbyRoute.LICENSE_BLOCKED -> Unit
        }
    }
}

@Composable
private fun StoryOverlays(
    story: StoryUi,
    overlay: ScreenOverlayState,
    debug: Boolean,
    shape: Shape,
    modifier: Modifier,
) {
    // The overlays float just in front of the video panel, so they always draw on top of it (UI-08). The clip goes
    // after the z offset: clipped before it, the lifted layer kept square corners over the rounded panel.
    val look = LocalGenreTheme.current
    val frame = if (look != null) Modifier.border(look.screenBorderWidth, look.screenBorder, shape) else Modifier
    Box(modifier = modifier.fillMaxSize().offset(z = UiConfig.OVERLAY_Z_DP.dp).clip(shape).then(frame)) {
        // D-23: under Reduce motion the thumbnail goes at once; the loss still fades to black (SP-09).
        val thumbAlpha by animateFloatAsState(
            targetValue = if (overlay.thumbVisible) 1f else 0f,
            animationSpec = tween(durationMillis = if (LocalReduceMotion.current) 0 else overlay.thumbFadeMs.toInt()),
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
        TitleChip(story.header, Modifier.align(Alignment.TopStart))
        val missing = overlay.missingClipId
        if (debug && missing != null) {
            MissingClipChip(missing, Modifier.align(Alignment.BottomEnd))
        }
        if (story.run.paused) PausedDim()
    }
}

/** UI-08: 50% dim with "Paused" while the run is paused (the video is paused with it); a genre theme's dim and type. */
@Composable
private fun PausedDim() {
    val genre = LocalGenreTheme.current != null
    val title = StoryType.screenPaused
    Row(
        modifier = Modifier.fillMaxSize().background(if (genre) GenreFixed.ScreenDim else AdventioArt.Black.copy(alpha = UiConfig.PAUSED_DIM_ALPHA)),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_pause),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.PAUSED_ICON_DP.dp),
            tint = PicoTheme.colorScheme.labelPrimaryLight,
        )
        Text(text = title.text(stringResource(R.string.paused)), color = PicoTheme.colorScheme.labelPrimaryLight, style = title.style)
    }
}

/** A cue with neither video nor thumbnail: the genre accent fading to the backdrop, story title centered (UI-08). */
@Composable
private fun GenreBackdrop(story: StoryUi) {
    val art = AdventioArt.genre(story.header.genreId, story.header.genreAccent)
    Box(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(art.light, AdventioArt.Backdrop))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = story.header.storyTitle,
            color = PicoTheme.colorScheme.labelPrimaryLight,
            style = PicoTheme.typography.displayLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The story title in the top-left corner, fading out after [UiConfig.TITLE_CHIP_MS] (UI-08), at once under Reduce
 * motion (D-23); again on a restart.
 */
@Composable
private fun TitleChip(header: StoryHeader, modifier: Modifier) {
    var visible by remember(header.runId) { mutableStateOf(true) }
    LaunchedEffect(header.runId) {
        delay(UiConfig.TITLE_CHIP_MS)
        visible = false
    }
    val fadeMs = if (LocalReduceMotion.current) 0 else UiConfig.TITLE_CHIP_FADE_MS
    val alpha by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = tween(fadeMs), label = "title")
    if (alpha > 0f) {
        val title = StoryType.titleChip
        OverlayChip(modifier = modifier.alpha(alpha)) {
            Text(text = title.text(header.storyTitle), color = PicoTheme.colorScheme.labelPrimaryLight, style = title.style)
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
        Text(text = stringResource(R.string.clip_missing_debug, clipId), color = PicoTheme.colorScheme.labelPrimaryLight, style = PicoTheme.typography.labelLarge)
    }
}

@Composable
private fun OverlayChip(modifier: Modifier, content: @Composable () -> Unit) {
    Row(
        modifier =
            modifier
                .padding(UiConfig.OVERLAY_CHIP_MARGIN_DP.dp)
                .clip(LocalGenreTheme.current?.chipShape ?: AdventioShapes.Pill)
                .background(AdventioArt.Scrim)
                .padding(horizontal = UiConfig.CHIP_PADDING_H_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        content()
    }
}
