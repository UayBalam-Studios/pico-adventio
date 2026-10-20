package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.ui.common.SelectableCard
import com.uaybalam.adventio.ui.theme.AdventioType

/** UI-02: three difficulty cards with their rules (FR-03). */
@Composable
fun DifficultyScreen(
    selected: Difficulty?,
    onSelect: (Difficulty) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(horizontal = UiConfig.DIFFICULTY_PADDING_H_DP.dp, vertical = UiConfig.DIFFICULTY_PADDING_V_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp),
    ) {
        Difficulty.entries.forEach { difficulty ->
            SelectableCard(
                selected = difficulty == selected,
                onClick = { onSelect(difficulty) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                DifficultyCardContent(difficulty)
            }
        }
    }
}

@Composable
private fun DifficultyCardContent(difficulty: Difficulty) {
    val colors = PicoTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize().padding(UiConfig.CARD_PADDING_DP.dp)) {
        DifficultyPips(level = difficulty.ordinal + 1)
        Spacer(Modifier.height(UiConfig.CARD_INNER_GAP_DP.dp))
        Text(text = difficultyName(difficulty), color = colors.labelPrimary, style = PicoTheme.typography.displayLarge)
        Spacer(Modifier.height(UiConfig.CARD_INNER_GAP_DP.dp))
        Text(text = difficultyBlurb(difficulty), color = colors.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = colors.dividerLine)
        Spacer(Modifier.height(UiConfig.CARD_INNER_GAP_DP.dp))
        val charges = RunConfig.charges(difficulty)
        RuleRow(stringResource(R.string.rule_ability_uses), pluralStringResource(R.plurals.rule_uses_value, charges, charges))
        RuleRow(
            stringResource(R.string.rule_hints),
            stringResource(if (RunConfig.hintsShown(difficulty)) R.string.rule_hints_every_scene else R.string.rule_hints_none),
        )
        val seconds = RunConfig.decisionMs(difficulty)?.let { (it / 1000).toInt() }
        RuleRow(
            stringResource(R.string.rule_time),
            if (seconds == null) stringResource(R.string.rule_no_timer) else pluralStringResource(R.plurals.rule_timer, seconds, seconds),
        )
    }
}

@Composable
private fun DifficultyPips(level: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.DIFFICULTY_PIP_GAP_DP.dp)) {
        repeat(Difficulty.entries.size) { index ->
            Box(
                modifier =
                    Modifier
                        .size(UiConfig.DIFFICULTY_PIP_DP.dp)
                        .rotate(45f)
                        .clip(RoundedCornerShape(UiConfig.DIFFICULTY_PIP_CORNER_DP.dp))
                        .background(if (index < level) PicoTheme.colorScheme.labelPrimary else PicoTheme.colorScheme.fillSecondary),
            )
        }
    }
}

@Composable
private fun RuleRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = UiConfig.RULE_ROW_PADDING_DP.dp)) {
        Text(text = label, color = PicoTheme.colorScheme.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodyMedium), modifier = Modifier.weight(1f))
        Text(text = value, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyMedium), fontWeight = FontWeight.Bold)
    }
}

@Composable
fun difficultyName(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.easy
            Difficulty.NORMAL -> R.string.normal
            Difficulty.HARD -> R.string.hard
        },
    )

@Composable
private fun difficultyBlurb(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.difficulty_blurb_easy
            Difficulty.NORMAL -> R.string.difficulty_blurb_normal
            Difficulty.HARD -> R.string.difficulty_blurb_hard
        },
    )
