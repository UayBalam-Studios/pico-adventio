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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.StopWordConfig
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.stopword.StopWordInput
import com.uaybalam.adventio.core.minigame.stopword.StopWordPhase
import com.uaybalam.adventio.core.theme.UiTheme
import com.uaybalam.adventio.domain.StopWordHudUi
import com.uaybalam.adventio.domain.StopWordNotice
import com.uaybalam.adventio.domain.StopWordNoticeKind
import com.uaybalam.adventio.ui.common.PrimaryActionButton
import com.uaybalam.adventio.ui.common.SecondaryActionButton
import com.uaybalam.adventio.ui.common.genrePanel
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent

/** The scanner's attachment panel in the room's SpatialView (RoomSession.hangHud hangs it over the console's screen). */
object StopWordHudPanel {
    const val PANEL_ID = "stopword_hud"
}

/**
 * The scanner (2026-11-29), over Nine's screen, in the story's genre theme: how fluent the player is and the tries left,
 * Nine's patience when there's a clock, the line (what the last word told, what to do next), Scan while it's left (and the
 * truth-teller's help when the rules give it), and Pause / Resume and Exit story (Exit takes a second tap, as in the pause
 * menu). Nothing flashes (PRD SP-09).
 */
@Composable
fun StopWordHud(
    ui: StopWordHudUi,
    theme: UiTheme,
    exitArmed: Boolean,
    onInput: (StopWordInput) -> Unit,
    onEvent: (TheaterEvent) -> Unit,
) {
    AdventioTheme {
        AdventioGenreTheme(theme) {
            val look = LocalGenreTheme.current
            val colors = PicoTheme.colorScheme
            Box(modifier = Modifier.width(StopWordConfig.HUD_WIDTH_DP.dp).then(if (look != null) Modifier.genrePanel(look, paused = ui.paused) else Modifier.background(colors.fillSecondary))) {
                Column(
                    modifier = Modifier.padding(StopWordConfig.HUD_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(StopWordConfig.HUD_GAP_DP.dp),
                ) {
                    val label = StoryType.label
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label.text(stringResource(R.string.stopword_hud_title)), color = colors.labelPrimary, style = label.style, modifier = Modifier.weight(1f))
                        val left = ui.leftS
                        if (left != null && ui.phase == StopWordPhase.SPEAK) {
                            Text(
                                text = stringResource(R.string.gate_hud_time, left / SECONDS_PER_MINUTE, left % SECONDS_PER_MINUTE),
                                color = if (ui.hurry) StopWordConfig.HUD_HURRY else colors.labelPrimary,
                                style = StoryType.countdown,
                            )
                        }
                    }
                    if (ui.phase == StopWordPhase.SPEAK || ui.result == MinigameResult.LOSE) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = stringResource(R.string.stopword_hud_fluency), color = colors.labelSecondary, style = StoryType.note, modifier = Modifier.weight(1f))
                            Text(text = pluralStringResource(R.plurals.stopword_hud_tries, ui.triesLeft, ui.triesLeft), color = colors.labelPrimary, style = StoryType.note)
                        }
                        HudMeter(ui.fluency, StopWordConfig.HUD_FLUENCY[ui.wrong.coerceAtMost(StopWordConfig.HUD_FLUENCY.lastIndex)], StopWordConfig.HUD_METER_TRACK, StopWordConfig.HUD_METER_HEIGHT_DP)
                    }
                    statusText(ui)?.let { Text(text = it, color = colors.labelPrimary, style = AdventioType.reading(StoryType.note)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(StopWordConfig.HUD_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                        val share = Modifier.weight(1f)
                        if (ui.phase == StopWordPhase.SPEAK && ui.result == null) {
                            SecondaryActionButton(
                                text = stringResource(if (ui.scanUsed) R.string.stopword_scan_used else R.string.stopword_scan),
                                onClick = { onInput(StopWordInput.Scan) },
                                modifier = share,
                                enabled = ui.canScan && !ui.paused,
                            )
                            if (ui.truths) {
                                SecondaryActionButton(text = stringResource(R.string.stopword_truth), onClick = { onInput(StopWordInput.Truth) }, modifier = share, enabled = ui.canTruth && !ui.paused)
                            }
                        }
                        if (ui.paused) {
                            PrimaryActionButton(text = stringResource(R.string.resume), onClick = { onEvent(TheaterEvent.ResumeRun) }, modifier = share)
                        } else {
                            SecondaryActionButton(text = stringResource(R.string.pause), onClick = { onEvent(TheaterEvent.PauseRun) }, modifier = share)
                        }
                        SecondaryActionButton(text = stringResource(if (exitArmed) R.string.tap_again_exit else R.string.exit_story), onClick = { onEvent(TheaterEvent.ExitStory) }, modifier = share)
                    }
                }
            }
        }
    }
}

/** The end's word, else the line. */
@Composable
private fun statusText(ui: StopWordHudUi): String? =
    when (ui.result) {
        MinigameResult.WIN -> stringResource(R.string.stopword_result_win)
        MinigameResult.LOSE -> stringResource(R.string.stopword_result_lose)
        null -> ui.notice?.let { noticeText(it) }
    }

@Composable
private fun noticeText(notice: StopWordNotice): String =
    when (notice.kind) {
        StopWordNoticeKind.START -> stringResource(R.string.stopword_notice_start)
        StopWordNoticeKind.WRONG -> {
            val nine = stringResource(NINE_LINES[(notice.wrong - 1).coerceIn(0, NINE_LINES.lastIndex)])
            pluralStringResource(R.plurals.stopword_notice_wrong, notice.inPlace, nine, notice.inPlace, notice.length)
        }
        StopWordNoticeKind.SCANNED -> stringResource(R.string.stopword_notice_scanned)
        StopWordNoticeKind.TRUTH -> stringResource(R.string.stopword_notice_truth)
        StopWordNoticeKind.STOPPED -> stringResource(R.string.stopword_notice_stopped)
        StopWordNoticeKind.LEVER -> stringResource(R.string.stopword_notice_lever)
        StopWordNoticeKind.LET_GO -> stringResource(R.string.stopword_notice_let_go)
        StopWordNoticeKind.LIVE -> stringResource(R.string.stopword_notice_live)
        StopWordNoticeKind.NOTHING_LEFT -> stringResource(R.string.stopword_notice_nothing_left)
    }

/** What Nine says after each wrong word, as the scanner reads it. */
private val NINE_LINES = listOf(R.string.stopword_nine_1, R.string.stopword_nine_2, R.string.stopword_nine_3, R.string.stopword_nine_4)

private const val SECONDS_PER_MINUTE = 60
