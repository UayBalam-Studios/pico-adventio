package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.gate.GateStep
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.domain.GateHudUi
import com.uaybalam.adventio.domain.GateNotice
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent

/** The gate's HUD attachment panel in the room's SpatialView (RoomSession.hangHud hangs it on the gate). */
object GateHudPanel {
    const val PANEL_ID = "gate_hud"
}

/**
 * Gatehouse Lockdown's HUD (2026-11-25), to the player's right in the room, in the story's genre theme: the countdown
 * (in the warning colour for its last GateConfigCore.HURRY_S), the six steps as a ledger with the one to do glowing and its
 * hint (a meter for the windlass and the crank, the bolts set for the floor), a passing notice (a wrong key's cost, a part
 * not yet), the end's word, and Pause / Resume and Exit story (Exit takes a second tap, as in the pause menu). Nothing
 * flashes (PRD SP-09).
 */
@Composable
fun GateHud(
    ui: GateHudUi,
    theme: UiTheme,
    exitArmed: Boolean,
    onEvent: (TheaterEvent) -> Unit,
) {
    AdventioTheme {
        AdventioGenreTheme(theme) {
            val look = LocalGenreTheme.current
            val colors = PicoTheme.colorScheme
            Box(modifier = Modifier.width(GateConfig.HUD_WIDTH_DP.dp).then(if (look != null) Modifier.genrePanel(look, paused = ui.paused) else Modifier.background(colors.fillSecondary))) {
                Column(
                    modifier = Modifier.padding(GateConfig.HUD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(GateConfig.HUD_GAP_DP.dp),
                ) {
                    val label = StoryType.label
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label.text(stringResource(R.string.gate_hud_title)), color = colors.labelPrimary, style = label.style, modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.gate_hud_time, ui.leftS / SECONDS_PER_MINUTE, ui.leftS % SECONDS_PER_MINUTE),
                            color = if (ui.hurry) GateConfig.HUD_HURRY else colors.labelPrimary,
                            style = StoryType.countdown,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(GateConfig.HUD_STEP_GAP_DP.dp)) {
                        GateStep.entries.forEachIndexed { i, step -> StepRow(i, step, ui) }
                    }
                    val notice = noticeText(ui)
                    if (notice != null) Text(text = notice, color = colors.labelPrimary, style = AdventioType.reading(StoryType.notice))
                    Row(horizontalArrangement = Arrangement.spacedBy(GateConfig.HUD_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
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

/** One step of the ledger: its mark (a tick once done, else its number), its name, and while it's the one to do, its hint. */
@Composable
private fun StepRow(
    index: Int,
    step: GateStep,
    ui: GateHudUi,
) {
    val colors = PicoTheme.colorScheme
    val done = index < ui.step
    val active = index == ui.step && ui.result == null
    val accent =
        when {
            done -> GateConfig.HUD_DONE
            active -> GateConfig.HUD_ACTIVE
            else -> GateConfig.HUD_TODO
        }
    Row(horizontalArrangement = Arrangement.spacedBy(GateConfig.HUD_GAP_DP.dp)) {
        Box(modifier = Modifier.size(GateConfig.HUD_MARK_DP.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            Text(text = if (done) stringResource(R.string.gate_step_done_mark) else (index + 1).toString(), color = colors.labelPrimary, style = StoryType.note)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GateConfig.HUD_STEP_GAP_DP.dp)) {
            Text(text = stringResource(stepName(step)), color = if (done || active) colors.labelPrimary else colors.labelSecondary, style = StoryType.note)
            if (active) {
                val hint = if (ui.trayOpen) stringResource(R.string.gate_hint_tray) else hintText(step, ui)
                Text(text = hint, color = colors.labelSecondary, style = AdventioType.reading(StoryType.note))
                if (step.spin) Meter(ui.progress)
            }
        }
    }
}

@Composable
private fun Meter(progress: Float) {
    Box(modifier = Modifier.fillMaxWidth().height(GateConfig.HUD_METER_HEIGHT_DP.dp).clip(CircleShape).background(GateConfig.HUD_METER_TRACK)) {
        Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(GateConfig.HUD_METER_HEIGHT_DP.dp).background(GateConfig.HUD_METER_FILL))
    }
}

private fun stepName(step: GateStep): Int =
    when (step) {
        GateStep.WIND -> R.string.gate_step_wind
        GateStep.TOP_BOLT -> R.string.gate_step_top_bolt
        GateStep.PAD_UPPER -> R.string.gate_step_pad_upper
        GateStep.CRANK -> R.string.gate_step_crank
        GateStep.PAD_LOWER -> R.string.gate_step_pad_lower
        GateStep.FLOOR -> R.string.gate_step_floor
    }

@Composable
private fun hintText(
    step: GateStep,
    ui: GateHudUi,
): String =
    when (step) {
        GateStep.WIND -> stringResource(R.string.gate_hint_wind)
        GateStep.TOP_BOLT -> stringResource(R.string.gate_hint_top_bolt)
        GateStep.PAD_UPPER -> stringResource(R.string.gate_hint_pad_upper)
        GateStep.CRANK -> stringResource(R.string.gate_hint_crank)
        GateStep.PAD_LOWER -> stringResource(R.string.gate_hint_pad_lower)
        GateStep.FLOOR -> stringResource(R.string.gate_hint_floor, ui.boltsSet, GateStep.FLOOR.parts.size)
    }

/** The end's word, else the passing notice, else nothing. */
@Composable
private fun noticeText(ui: GateHudUi): String? =
    when {
        ui.result == MinigameResult.WIN -> stringResource(R.string.gate_result_win)
        ui.result == MinigameResult.LOSE -> stringResource(R.string.gate_result_lose)
        ui.notice == GateNotice.WRONG_KEY -> GateConfigCore.WRONG_KEY_PENALTY_S.toInt().let { pluralStringResource(R.plurals.gate_notice_wrong_key, it, it) }
        ui.notice == GateNotice.NOT_YET -> stringResource(R.string.gate_notice_not_yet)
        ui.notice == GateNotice.DONE -> stringResource(R.string.gate_notice_done)
        ui.notice == GateNotice.HOLD -> stringResource(R.string.gate_notice_hold)
        else -> null
    }

private const val SECONDS_PER_MINUTE = 60
