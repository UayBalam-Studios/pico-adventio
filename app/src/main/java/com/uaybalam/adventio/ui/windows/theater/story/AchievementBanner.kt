package com.uaybalam.adventio.ui.windows.theater.story

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.progress.AchievementId

/** UI-16: the achievements earned in this run, side by side as in the mockups; past three, "+n more". */
@Composable
fun AchievementBanners(earned: List<AchievementId>, modifier: Modifier = Modifier) {
    if (earned.isEmpty()) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.STORY_ROW_GAP_DP.dp),
    ) {
        earned.take(UiConfig.BANNER_MAX).forEach { AchievementBanner(it, Modifier.weight(1f)) }
        val more = earned.size - UiConfig.BANNER_MAX
        if (more > 0) {
            Text(
                text = stringResource(R.string.more_achievements, more),
                color = PicoTheme.colorScheme.labelSecondary,
                style = PicoTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun AchievementBanner(id: AchievementId, modifier: Modifier) {
    val colors = PicoTheme.colorScheme
    val shape = RoundedCornerShape(UiConfig.BLOCK_CORNER_DP.dp)
    Row(
        modifier =
            modifier
                .height(UiConfig.BANNER_HEIGHT_DP.dp)
                .clip(shape)
                .background(colors.alert.copy(alpha = UiConfig.TINT_ALPHA))
                .border(1.dp, colors.alert, shape)
                .padding(horizontal = UiConfig.CHIP_PADDING_H_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_trophy),
            contentDescription = null,
            modifier = Modifier.size(UiConfig.BANNER_ICON_DP.dp),
            tint = colors.alert,
        )
        Column {
            Text(
                text = stringResource(R.string.achievement_unlocked, achievementTitle(id)),
                color = colors.labelPrimary,
                style = PicoTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = achievementDescription(id),
                color = colors.labelSecondary,
                style = PicoTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun achievementTitle(id: AchievementId): String =
    stringResource(
        when (id) {
            AchievementId.FIRST_WIN -> R.string.ach_first_win_title
            AchievementId.RESCUED -> R.string.ach_rescued_title
            AchievementId.LUCKY_BREAK -> R.string.ach_lucky_break_title
            AchievementId.HARD_WIN -> R.string.ach_hard_win_title
            AchievementId.FULL_PARTY -> R.string.ach_full_party_title
            AchievementId.EVERY_PATH -> R.string.ach_every_path_title
        },
    )

@Composable
private fun achievementDescription(id: AchievementId): String =
    stringResource(
        when (id) {
            AchievementId.FIRST_WIN -> R.string.ach_first_win_desc
            AchievementId.RESCUED -> R.string.ach_rescued_desc
            AchievementId.LUCKY_BREAK -> R.string.ach_lucky_break_desc
            AchievementId.HARD_WIN -> R.string.ach_hard_win_desc
            AchievementId.FULL_PARTY -> R.string.ach_full_party_desc
            AchievementId.EVERY_PATH -> R.string.ach_every_path_desc
        },
    )
