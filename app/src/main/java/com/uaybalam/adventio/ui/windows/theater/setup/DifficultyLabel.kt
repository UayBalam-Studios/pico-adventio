package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.run.Difficulty

/**
 * A story's difficulty on its card (UI-05, FR-03): one to three diamond pips and the name. The stories set their own
 * difficulty since 2026-10-20, so the pips moved here from the Difficulty screen (UI-02), which is gone.
 */
@Composable
fun DifficultyLabel(difficulty: Difficulty, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp),
    ) {
        DifficultyPips(level = difficulty.ordinal + 1)
        Text(text = difficultyName(difficulty), color = PicoTheme.colorScheme.labelSecondary, style = PicoTheme.typography.labelLarge)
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
fun difficultyName(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.easy
            Difficulty.NORMAL -> R.string.normal
            Difficulty.HARD -> R.string.hard
        },
    )
