package com.uaybalam.adventio.ui.windows.theater.story

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.SpatialHoverEffectGroup
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffectGroup
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.run.CardFace
import com.uaybalam.adventio.core.run.CardUi
import com.uaybalam.adventio.ui.common.cardInnerHover
import com.uaybalam.adventio.ui.common.cardOuterHover
import com.uaybalam.adventio.ui.common.fillBrush
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.LocalReduceMotion
import com.uaybalam.adventio.ui.theme.LocalTextScale
import com.uaybalam.adventio.ui.theme.StoryType

/**
 * An option card (UI-10): the option text on the front; hover, click and haptics while choosing; the REVEAL
 * mark (warning icon, "Danger" and an error border, never color alone); a 900 ms rotationY flip to the back
 * face, "You press on" or "A losing choice" (FR-10), or a crossfade under Reduce motion (D-23); 40% opacity for
 * the cards not chosen. It is at least 200 dp tall at 100% Text size; at larger sizes it fits its text (UI-15).
 * In a genre theme (2026-10-23) it takes the theme's shape, fill and type, and its hover look; [forceHover]
 * (DBG `hover_card`) shows that look without a pointer.
 */
@Composable
fun OptionCard(
    card: CardUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    forceHover: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val flipped = card.face != CardFace.FRONT
    val reduceMotion = LocalReduceMotion.current
    val progress by animateFloatAsState(
        targetValue = if (flipped) 1f else 0f,
        animationSpec = tween(durationMillis = RunConfig.FLIP_MS.toInt()),
        label = "flip",
    )
    val rotation = if (reduceMotion) 0f else progress * HALF_TURN
    val showBack = progress > HALF_WAY
    val disabledAlpha = LocalDisableAlpha.current
    val alpha =
        when {
            card.dimmed -> UiConfig.OPTION_DIMMED_ALPHA
            flipped || card.enabled -> 1f
            else -> disabledAlpha
        }
    val look = LocalGenreTheme.current
    val turned =
        Modifier
            // UI-10's 200 dp at 100%; at larger Text sizes the cards hug their text so the narration keeps room.
            .heightIn(min = (UiConfig.OPTION_CARD_HEIGHT_DP / LocalTextScale.current).dp)
            .graphicsLayer {
                this.alpha = alpha
                rotationY = rotation
                cameraDistance = UiConfig.FLIP_CAMERA_DISTANCE * density
            }
    if (look == null) {
        LobbyCard(card, onClick, modifier.then(turned), interactionSource, progress, showBack, reduceMotion)
    } else {
        GenreCard(card, onClick, modifier.then(turned), interactionSource, progress, showBack, reduceMotion, forceHover, look)
    }
}

@Composable
private fun LobbyCard(
    card: CardUi,
    onClick: () -> Unit,
    modifier: Modifier,
    interactionSource: MutableInteractionSource,
    progress: Float,
    showBack: Boolean,
    reduceMotion: Boolean,
) {
    val colors = PicoTheme.colorScheme
    val shape = RoundedCornerShape(UiConfig.OPTION_CARD_CORNER_DP.dp)
    val accent: Color? =
        when {
            showBack && card.face == CardFace.SAFE -> colors.passable
            showBack && card.face == CardFace.LOSING -> colors.error
            !showBack && card.marked -> colors.error
            else -> null
        }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(accent?.copy(alpha = UiConfig.TINT_ALPHA) ?: colors.fillTertiary)
                .border(
                    width = if (accent != null) UiConfig.OPTION_MARK_BORDER_DP.dp else 1.dp,
                    color = accent ?: colors.dividerLine,
                    shape = shape,
                )
                .spatialHoverEffect(enabled = card.enabled)
                .clickable(enabled = card.enabled, interactionSource = interactionSource, indication = LocalIndication.current, onClick = onClick)
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(horizontal = UiConfig.OPTION_CARD_PADDING_H_DP.dp, vertical = UiConfig.OPTION_CARD_PADDING_V_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        CardFaces(card, progress, showBack, reduceMotion)
    }
}

/**
 * A genre theme's card. Its rest look and its hover look are separate layers in one hover group: hovering fades the
 * rest out and the hover look (and the theme's outer effects) in, and lifts the card unless motion is reduced.
 */
@Composable
private fun GenreCard(
    card: CardUi,
    onClick: () -> Unit,
    modifier: Modifier,
    interactionSource: MutableInteractionSource,
    progress: Float,
    showBack: Boolean,
    reduceMotion: Boolean,
    forceHover: Boolean,
    look: GenreTheme,
) {
    val cardLook = look.card
    val shape = cardLook.shape
    val state =
        when {
            showBack && card.face == CardFace.SAFE -> CardState.SAFE
            showBack && card.face == CardFace.LOSING -> CardState.LOSING
            !showBack && card.marked -> CardState.DANGER
            card.dimmed -> CardState.DIMMED
            else -> CardState.REST
        }
    val restFill: Brush =
        when (state) {
            CardState.SAFE -> SolidColor(GenreFixed.SafeFill)
            CardState.LOSING -> SolidColor(GenreFixed.LosingFill)
            CardState.DANGER -> SolidColor(GenreFixed.DangerFill)
            CardState.DIMMED -> SolidColor(cardLook.dimFill)
            CardState.REST -> fillBrush(cardLook.fill)
        }
    val (edge, edgeWidth) =
        when (state) {
            CardState.SAFE -> PicoTheme.colorScheme.passable to GenreFixed.StateBorderWidth
            CardState.LOSING, CardState.DANGER -> PicoTheme.colorScheme.error to GenreFixed.StateBorderWidth
            else -> cardLook.border to GenreFixed.Hairline
        }
    // The theme's hover is for the plain cards; a REVEAL-marked card keeps PICO's own highlight over its danger look.
    val hover = card.enabled && state == CardState.REST
    val forced = forceHover && hover
    val pointer = hover && !forced
    val group = remember { SpatialHoverEffectGroup.obtain() }
    val lift: Dp = if (reduceMotion) 0.dp else -GenreFixed.HoverLift
    val scale = if (reduceMotion) 1f else cardLook.hoverScale
    val cardHover =
        when {
            forced ->
                Modifier.graphicsLayer {
                    translationY = lift.toPx()
                    scaleX = scale
                    scaleY = scale
                }
            pointer ->
                Modifier.spatialHoverEffectGroup(group).spatialHoverEffect {
                    offset(0.dp, if (it.isActive) lift else 0.dp)
                    scale(if (it.isActive) scale else 1f)
                }
            card.enabled -> Modifier.spatialHoverEffect(enabled = true)
            else -> Modifier
        }
    Box(
        modifier =
            modifier
                .then(cardHover)
                .clickable(enabled = card.enabled, interactionSource = interactionSource, indication = LocalIndication.current, onClick = onClick)
                .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        val hoverLayers = forced || pointer
        if (hoverLayers) Box(Modifier.matchParentSize().hoverFade(group, shown = true, forced, pointer).cardOuterHover(cardLook))
        Box(
            Modifier
                .matchParentSize()
                .hoverFade(group, shown = false, forced, pointer)
                .clip(shape)
                .background(restFill)
                .border(edgeWidth, edge, shape),
        )
        if (hoverLayers) {
            Box(
                Modifier
                    .matchParentSize()
                    .hoverFade(group, shown = true, forced, pointer)
                    .clip(shape)
                    .cardInnerHover(cardLook)
                    .border(cardLook.hoverBorderWidth, cardLook.hoverBorder, shape),
            )
        }
        Box(
            modifier = Modifier.padding(horizontal = UiConfig.OPTION_CARD_PADDING_H_DP.dp, vertical = UiConfig.OPTION_CARD_PADDING_V_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            CardFaces(card, progress, showBack, reduceMotion)
        }
    }
}

private enum class CardState { REST, DIMMED, DANGER, SAFE, LOSING }

/**
 * A hover layer of a genre card: [shown] layers (the hover look) appear while the card is hovered, the rest look
 * disappears. [forced] shows the hovered state outright (DBG `hover_card`); a card that can't be hovered shows only
 * its rest look.
 */
private fun Modifier.hoverFade(
    group: SpatialHoverEffectGroup,
    shown: Boolean,
    forced: Boolean,
    pointer: Boolean,
): Modifier =
    when {
        forced -> graphicsLayer { alpha = if (shown) 1f else 0f }
        pointer -> spatialHoverEffectGroup(group).spatialHoverEffect { alpha(if (it.isActive == shown) 1f else 0f) }
        shown -> graphicsLayer { alpha = 0f }
        else -> this
    }

@Composable
private fun CardFaces(
    card: CardUi,
    progress: Float,
    showBack: Boolean,
    reduceMotion: Boolean,
) {
    when {
        // D-23: the faces crossfade in place, nothing turns.
        reduceMotion -> {
            if (progress < 1f) FrontFace(card, Modifier.graphicsLayer { this.alpha = 1f - progress })
            if (progress > 0f) BackFace(card, Modifier.graphicsLayer { this.alpha = progress })
        }
        // The back face is drawn mirrored once more so it reads left to right after the half turn.
        showBack -> BackFace(card, Modifier.graphicsLayer { rotationY = HALF_TURN })
        else -> FrontFace(card)
    }
}

@Composable
private fun FrontFace(card: CardUi, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiConfig.FACE_GAP_DP.dp),
    ) {
        // Option text is never cut (FR-21 keeps it short); at larger Text sizes the card grows instead.
        Text(
            text = card.text,
            color = PicoTheme.colorScheme.labelPrimary,
            style = AdventioType.reading(StoryType.option),
            textAlign = TextAlign.Center,
        )
        if (card.marked) DangerMark()
    }
}

/** REVEAL's mark: warning icon + "Danger" on an error pill (UI-10); a genre theme's chip shape and red. */
@Composable
private fun DangerMark() {
    val look = LocalGenreTheme.current
    val label = StoryType.danger
    val ink = if (look != null) look.text else PicoTheme.colorScheme.labelPrimaryLight
    Row(
        modifier =
            Modifier
                .clip(look?.chipShape ?: AdventioShapes.Pill)
                .background(if (look != null) GenreFixed.DangerChip else PicoTheme.colorScheme.error)
                .padding(horizontal = UiConfig.DANGER_PADDING_H_DP.dp, vertical = UiConfig.DANGER_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.DANGER_GAP_DP.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.DANGER_ICON_DP.dp),
            tint = if (look != null) GenreFixed.OnDanger else PicoTheme.colorScheme.labelPrimaryLight,
        )
        Text(text = label.text(stringResource(R.string.danger)), color = ink, style = label.style)
    }
}

@Composable
private fun BackFace(card: CardUi, modifier: Modifier) {
    val safe = card.face == CardFace.SAFE
    val genre = LocalGenreTheme.current != null
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiConfig.FACE_GAP_DP.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.FACE_GAP_DP.dp)) {
            FaceIcon(painterResource(if (safe) R.drawable.ic_check else R.drawable.ic_warning))
            val title = StoryType.face(safe)
            Text(
                text = title.text(stringResource(if (safe) R.string.you_press_on else R.string.losing_choice)),
                color = PicoTheme.colorScheme.labelPrimary,
                style = title.style,
                maxLines = 1,
            )
        }
        // The mockups set a flipped card's text in the theme's text color; the lobby's keeps the secondary label.
        Text(
            text = card.text,
            color = if (genre) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.labelSecondary,
            style = AdventioType.reading(StoryType.faceText),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FaceIcon(painter: Painter) {
    Icon(
        painter = painter,
        contentDescription = null,
        modifier = Modifier.size(UiConfig.FACE_ICON_DP.dp),
        tint = PicoTheme.colorScheme.labelPrimary,
    )
}

private const val HALF_TURN = 180f

/** The flip's midpoint: from here the back face shows (a quarter turn, or half the crossfade). */
private const val HALF_WAY = 0.5f
