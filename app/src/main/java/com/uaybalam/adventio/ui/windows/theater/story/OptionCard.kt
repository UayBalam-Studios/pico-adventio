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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.run.CardFace
import com.uaybalam.adventio.core.run.CardUi
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.LocalReduceMotion
import com.uaybalam.adventio.ui.theme.LocalTextScale

/**
 * An option card (UI-10): the option text on the front; hover, click and haptics while choosing; the REVEAL
 * mark (warning icon, "Danger" and an error border, never color alone); a 900 ms rotationY flip to the back
 * face, "You press on" or "A losing choice" (FR-10), or a crossfade under Reduce motion (D-23); 40% opacity for
 * the cards not chosen. It is at least 200 dp tall at 100% Text size; at larger sizes it fits its text (UI-15).
 */
@Composable
fun OptionCard(
    card: CardUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val colors = PicoTheme.colorScheme
    val shape = RoundedCornerShape(UiConfig.OPTION_CARD_CORNER_DP.dp)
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
                // UI-10's 200 dp at 100%; at larger Text sizes the cards hug their text so the narration keeps room.
                .heightIn(min = (UiConfig.OPTION_CARD_HEIGHT_DP / LocalTextScale.current).dp)
                .graphicsLayer {
                    this.alpha = alpha
                    rotationY = rotation
                    cameraDistance = UiConfig.FLIP_CAMERA_DISTANCE * density
                }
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
            style = AdventioType.reading(PicoTheme.typography.bodyLarge),
            textAlign = TextAlign.Center,
        )
        if (card.marked) DangerMark()
    }
}

/** REVEAL's mark: warning icon + "Danger" on an error pill (UI-10). */
@Composable
private fun DangerMark() {
    Row(
        modifier =
            Modifier
                .clip(AdventioShapes.Pill)
                .background(PicoTheme.colorScheme.error)
                .padding(horizontal = UiConfig.DANGER_PADDING_H_DP.dp, vertical = UiConfig.DANGER_PADDING_V_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.DANGER_GAP_DP.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.DANGER_ICON_DP.dp),
            tint = PicoTheme.colorScheme.labelPrimaryLight,
        )
        Text(
            text = stringResource(R.string.danger),
            color = PicoTheme.colorScheme.labelPrimaryLight,
            style = PicoTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun BackFace(card: CardUi, modifier: Modifier) {
    val safe = card.face == CardFace.SAFE
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiConfig.FACE_GAP_DP.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.FACE_GAP_DP.dp)) {
            FaceIcon(painterResource(if (safe) R.drawable.ic_check else R.drawable.ic_warning))
            Text(
                text = stringResource(if (safe) R.string.you_press_on else R.string.losing_choice),
                color = PicoTheme.colorScheme.labelPrimary,
                style = PicoTheme.typography.displaySmall,
                maxLines = 1,
            )
        }
        Text(
            text = card.text,
            color = PicoTheme.colorScheme.labelSecondary,
            style = AdventioType.reading(PicoTheme.typography.bodyMedium),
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
