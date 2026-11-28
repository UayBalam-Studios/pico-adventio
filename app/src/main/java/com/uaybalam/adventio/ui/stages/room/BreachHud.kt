package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BreachConfig
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.breach.BreachBand
import com.uaybalam.adventio.core.minigame.breach.BreachKind
import com.uaybalam.adventio.core.minigame.breach.BreachRating
import com.uaybalam.adventio.core.minigame.breach.BreachTarget
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.domain.BreachHudUi
import com.uaybalam.adventio.domain.BreachNotice
import com.uaybalam.adventio.domain.BreachNoticeKind
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent

/** The breach's HUD attachment panel in the room's SpatialView (RoomSession.hangHud hangs it on the gate). */
object BreachHudPanel {
    const val PANEL_ID = "breach_hud"
}

/**
 * Hold the Gate's HUD (2026-11-27), above the player's line to the gate, in the story's genre theme: the countdown (in
 * the warning colour for its last BreachConfigCore.FINAL_S), the gate's integrity as a bar in its band's colour, the
 * status line (what the ram broke, what was mended, the end's word and the held gate's rating), the part being hammered
 * with its meter, and Pause / Resume and Exit story (Exit takes a second tap, as in the pause menu). Nothing flashes (PRD
 * SP-09).
 */
@Composable
fun BreachHud(
    ui: BreachHudUi,
    theme: UiTheme,
    exitArmed: Boolean,
    onEvent: (TheaterEvent) -> Unit,
) {
    AdventioTheme {
        AdventioGenreTheme(theme) {
            val look = LocalGenreTheme.current
            val colors = PicoTheme.colorScheme
            Box(modifier = Modifier.width(BreachConfig.HUD_WIDTH_DP.dp).then(if (look != null) Modifier.genrePanel(look, paused = ui.paused) else Modifier.background(colors.fillSecondary))) {
                Column(
                    modifier = Modifier.padding(BreachConfig.HUD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(BreachConfig.HUD_GAP_DP.dp),
                ) {
                    val label = StoryType.label
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label.text(stringResource(R.string.breach_hud_title)), color = colors.labelPrimary, style = label.style, modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.gate_hud_time, ui.leftS / SECONDS_PER_MINUTE, ui.leftS % SECONDS_PER_MINUTE),
                            color = if (ui.final) BreachConfig.HUD_FINAL else colors.labelPrimary,
                            style = StoryType.countdown,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = stringResource(R.string.breach_hud_integrity), color = colors.labelSecondary, style = StoryType.note, modifier = Modifier.weight(1f))
                        Text(text = stringResource(R.string.breach_hud_percent, ui.integrity), color = colors.labelPrimary, style = StoryType.note)
                    }
                    HudMeter(ui.integrity / FULL, bandColor(ui.band), BreachConfig.HUD_TRACK, BreachConfig.HUD_BAR_HEIGHT_DP)
                    val line = statusText(ui)
                    if (line != null) Text(text = line, color = colors.labelPrimary, style = AdventioType.reading(StoryType.notice))
                    val held = ui.held
                    if (held != null && ui.result == null) {
                        Text(text = stringResource(R.string.breach_hud_hammering, partName(held)), color = colors.labelSecondary, style = AdventioType.reading(StoryType.note))
                        HudMeter(ui.progress, severityColor(ui.severity), BreachConfig.HUD_TRACK, BreachConfig.HUD_METER_HEIGHT_DP)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(BreachConfig.HUD_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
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

private fun bandColor(band: BreachBand) =
    when (band) {
        BreachBand.GOOD -> BreachConfig.HUD_GOOD
        BreachBand.WARN -> BreachConfig.HUD_WARN
        BreachBand.BAD -> BreachConfig.HUD_BAD
    }

private fun severityColor(severity: Int) = BreachConfig.HUD_SEVERITY[(severity - 1).coerceIn(0, BreachConfig.HUD_SEVERITY.lastIndex)]

/** The end's word (with the held gate's rating), else the status line, else nothing. */
@Composable
private fun statusText(ui: BreachHudUi): String? =
    when (ui.result) {
        MinigameResult.WIN -> stringResource(R.string.breach_result_win, ui.rating?.let { stringResource(ratingName(it)) }.orEmpty())
        MinigameResult.LOSE -> stringResource(R.string.breach_result_lose)
        null -> ui.notice?.let { noticeText(it) }
    }

@Composable
private fun noticeText(notice: BreachNotice): String {
    val target = notice.target
    val part = target?.let { partName(it) }.orEmpty()
    val cause = stringResource(if (notice.axe) R.string.breach_cause_axe else R.string.breach_cause_ram)
    return when (notice.kind) {
        BreachNoticeKind.START ->
            if (notice.bonusS > 0) stringResource(R.string.breach_notice_start_bonus, notice.bonusBy, notice.bonusS) else stringResource(R.string.breach_notice_start)
        BreachNoticeKind.HOLD -> stringResource(R.string.breach_notice_hold)
        BreachNoticeKind.DAMAGED ->
            when (target?.kind) {
                BreachKind.PANEL ->
                    when (notice.level) {
                        1 -> stringResource(R.string.breach_notice_panel_1, cause, part)
                        2 -> stringResource(R.string.breach_notice_panel_2, cause, part)
                        else -> stringResource(R.string.breach_notice_panel_3, part)
                    }
                BreachKind.HINGE -> stringResource(R.string.breach_notice_hinge, cause, part)
                else -> stringResource(R.string.breach_notice_lock, cause, part)
            }
        BreachNoticeKind.BOARD_BROKE -> stringResource(R.string.breach_notice_board_broke, part)
        BreachNoticeKind.OVER_HIT -> stringResource(R.string.breach_notice_over_hit, part)
        BreachNoticeKind.REPAIRED ->
            when (target?.kind) {
                BreachKind.PANEL -> stringResource(R.string.breach_notice_repaired_panel, part)
                BreachKind.HINGE -> stringResource(R.string.breach_notice_repaired_hinge, part)
                else -> stringResource(R.string.breach_notice_repaired_lock, part)
            }
        BreachNoticeKind.SOUND ->
            when (target?.kind) {
                BreachKind.PANEL -> stringResource(R.string.breach_notice_sound_panel, part)
                BreachKind.HINGE -> stringResource(R.string.breach_notice_sound_hinge, part)
                else -> stringResource(R.string.breach_notice_sound_lock, part)
            }
    }
}

private fun ratingName(rating: BreachRating): Int =
    when (rating) {
        BreachRating.UNBREAKABLE -> R.string.breach_rating_unbreakable
        BreachRating.WELL_HELD -> R.string.breach_rating_well_held
        BreachRating.BARELY_HELD -> R.string.breach_rating_barely_held
    }

@Composable
private fun partName(target: BreachTarget): String =
    stringResource(
        when (target) {
            BreachTarget.PANEL_L1 -> R.string.breach_part_pl1
            BreachTarget.PANEL_L2 -> R.string.breach_part_pl2
            BreachTarget.PANEL_L3 -> R.string.breach_part_pl3
            BreachTarget.PANEL_L4 -> R.string.breach_part_pl4
            BreachTarget.PANEL_R1 -> R.string.breach_part_pr1
            BreachTarget.PANEL_R2 -> R.string.breach_part_pr2
            BreachTarget.PANEL_R3 -> R.string.breach_part_pr3
            BreachTarget.PANEL_R4 -> R.string.breach_part_pr4
            BreachTarget.HINGE_LU -> R.string.breach_part_hlu
            BreachTarget.HINGE_LL -> R.string.breach_part_hll
            BreachTarget.HINGE_RU -> R.string.breach_part_hru
            BreachTarget.HINGE_RL -> R.string.breach_part_hrl
            BreachTarget.TOP_BOLT -> R.string.breach_part_top_bolt
            BreachTarget.DRAWBAR -> R.string.breach_part_drawbar
            BreachTarget.FLOOR_L -> R.string.breach_part_floor_l
            BreachTarget.FLOOR_R -> R.string.breach_part_floor_r
        },
    )

private const val SECONDS_PER_MINUTE = 60
private const val FULL = 100f
