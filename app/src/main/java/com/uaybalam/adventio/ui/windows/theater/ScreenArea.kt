package com.uaybalam.adventio.ui.windows.theater

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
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
import com.uaybalam.adventio.core.book.BookPlan
import com.uaybalam.adventio.domain.ScreenOverlayState
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.LocalReduceMotion
import com.uaybalam.adventio.ui.theme.StoryType
import kotlinx.coroutines.delay

/**
 * The screen region (SP-03; 1600×900, 1840×1035 or 2080×1170 dp by the Screen size setting, 2026-11-07). In the lobby it
 * is empty: the storybook stands there (2026-11-16). In story mode it is transparent over the video panel and draws the
 * UI-08 overlays, fading in with the panel when a story begins. In a genre theme (2026-10-23) the story's overlays take
 * the theme's screen corner, which the video panel follows, and draw its border over the clip.
 */
@Composable
fun ScreenArea(
    state: TheaterUiState,
    overlay: ScreenOverlayState,
    debug: Boolean,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The screen fades in with the video panel as a story begins from the lobby, while the book slides away under it.
    val story = state.story
    val inStory = story != null
    val reduceMotion = LocalReduceMotion.current
    val appear = remember { Animatable(if (inStory) 1f else 0f) }
    LaunchedEffect(inStory) {
        if (inStory) appear.animateTo(1f, tween(BookPlan.screenFadeMs(fadeIn = true, reduceMotion = reduceMotion).toInt())) else appear.snapTo(0f)
    }
    // The storybook lobby (2026-11-16): the book stands where the screen will be, so the screen region shows nothing.
    if (story == null) return
    val look = LocalGenreTheme.current
    val shape = RoundedCornerShape(look?.id?.screenCornerDp?.dp ?: UiConfig.SCREEN_CORNER_DP.dp)
    StoryOverlays(story, overlay, debug, shape, modifier.alpha(appear.value))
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
        // 2026-11-27: a held clip's last frame turns slowly gray: its gray copy (the frame's luma, LastFrames) fades in over
        // the held video, eased. Under Reduce motion it still fades: a slow colour change with nothing moving, like the
        // loss's fade to black.
        val grayFrame = overlay.grayFrame
        val grayAlpha = FastOutSlowInEasing.transform(overlay.grayProgress)
        if (grayFrame != null && grayAlpha > 0f) {
            Image(bitmap = grayFrame, contentDescription = null, modifier = Modifier.fillMaxSize().alpha(grayAlpha), contentScale = ContentScale.Crop)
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
