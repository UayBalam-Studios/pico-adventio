package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.minigame.BallistaStep
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.domain.BallistaHudUi
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent

/** The HUD's attachment panel in the room's SpatialView (RoomSession.hangHud hangs it on the ballista). */
object MinigameHud {
    const val PANEL_ID = "minigame_hud"
}

/**
 * The ballista's HUD (2026-11-23), beside it in the room, in the story's genre theme: what to do next, his head hits out
 * of three, his fireballs as pips, a warning while he draws breath, and Pause / Resume and Exit story (Exit takes a second
 * tap, as in the pause menu). A burst tints it for a moment, once: no flashing (PRD SP-09).
 */
@Composable
fun BallistaHud(
    ui: BallistaHudUi,
    theme: UiTheme,
    exitArmed: Boolean,
    onEvent: (TheaterEvent) -> Unit,
) {
    AdventioTheme {
        AdventioGenreTheme(theme) {
            val look = LocalGenreTheme.current
            val colors = PicoTheme.colorScheme
            Box(modifier = Modifier.width(BallistaConfig.HUD_WIDTH_DP.dp).then(if (look != null) Modifier.genrePanel(look, paused = ui.paused) else Modifier.background(colors.fillSecondary))) {
                if (ui.flare) Box(Modifier.matchParentSize().background(BallistaConfig.HUD_FLARE))
                Column(
                    modifier = Modifier.padding(BallistaConfig.HUD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(BallistaConfig.HUD_GAP_DP.dp),
                ) {
                    val label = StoryType.label
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label.text(stringResource(R.string.minigame_hud_title)), color = colors.labelPrimary, style = label.style, modifier = Modifier.weight(1f))
                        Text(text = stringResource(R.string.minigame_hud_hits, ui.hits, BallistaConfigCore.HEAD_HITS_TO_WIN), color = colors.labelPrimary, style = StoryType.note)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BallistaConfig.HUD_GAP_DP.dp)) {
                        Text(text = stringResource(R.string.minigame_hud_fire), color = colors.labelSecondary, style = StoryType.note)
                        repeat(BallistaConfigCore.BURNS_TO_LOSE) { i ->
                            Box(Modifier.size(BallistaConfig.HUD_PIP_DP.dp).clip(CircleShape).background(if (i < ui.burns) BallistaConfig.HUD_PIP_BURNT else BallistaConfig.HUD_PIP_LEFT))
                        }
                    }
                    val hint =
                        when {
                            ui.attacking -> R.string.minigame_hud_attack
                            ui.step == BallistaStep.LOAD -> R.string.minigame_hud_load
                            ui.step == BallistaStep.WIND -> R.string.minigame_hud_wind
                            else -> R.string.minigame_hud_aim
                        }
                    Text(text = stringResource(hint), color = colors.labelPrimary, style = StoryType.narration)
                    Row(horizontalArrangement = Arrangement.spacedBy(BallistaConfig.HUD_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                        val half = Modifier.weight(1f)
                        if (ui.paused) {
                            PrimaryActionButton(text = stringResource(R.string.resume), onClick = { onEvent(TheaterEvent.ResumeRun) }, modifier = half)
                        } else {
                            SecondaryActionButton(text = stringResource(R.string.pause), onClick = { onEvent(TheaterEvent.PauseRun) }, modifier = half)
                        }
                        SecondaryActionButton(text = stringResource(if (exitArmed) R.string.tap_again_exit else R.string.exit_story), onClick = { onEvent(TheaterEvent.ExitStory) }, modifier = half)
                    }
                }
            }
        }
    }
}
