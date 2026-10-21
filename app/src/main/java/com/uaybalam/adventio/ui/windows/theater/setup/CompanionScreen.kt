package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.common.CompanionAvatar
import com.uaybalam.adventio.ui.common.InfoChip
import com.uaybalam.adventio.ui.common.PlaceholderArt
import com.uaybalam.adventio.ui.common.SelectableCard
import com.uaybalam.adventio.ui.common.monogramOf
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioType

/**
 * UI-03: three companion tiles and the detail pane of the selected one (the first one until a pick). [art] maps
 * a companion id to its bundled portrait (§6.10); the others show placeholder art. [difficulty] is the selected
 * story's, chosen before the companion since 2026-10-20, so the ability's uses are the run's (Normal without one).
 */
@Composable
fun CompanionScreen(
    companions: List<Companion>,
    selectedId: String?,
    difficulty: Difficulty?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    art: Map<String, String> = emptyMap(),
) {
    Row(
        modifier = modifier.fillMaxSize().padding(horizontal = UiConfig.PANEL_SCREEN_PADDING_H_DP.dp, vertical = UiConfig.PANEL_SCREEN_PADDING_V_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp),
    ) {
        Column(
            modifier = Modifier.width(UiConfig.COMPANION_COLUMN_WIDTH_DP.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(UiConfig.COMPANION_TILE_GAP_DP.dp),
        ) {
            companions.forEach { companion ->
                SelectableCard(
                    selected = companion.id == selectedId,
                    onClick = { onSelect(companion.id) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(UiConfig.COMPANION_TILE_CORNER_DP.dp),
                ) {
                    CompanionTile(companion, art[companion.id])
                }
            }
        }
        val shown = companions.firstOrNull { it.id == selectedId } ?: companions.firstOrNull()
        if (shown != null) {
            CompanionDetail(shown, difficulty ?: Difficulty.NORMAL, art[shown.id], Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun CompanionTile(companion: Companion, art: String?) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = UiConfig.TILE_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiConfig.TILE_PADDING_DP.dp),
    ) {
        CompanionAvatar(companion.id, UiConfig.COMPANION_AVATAR_DP.dp, art = art)
        Column {
            Text(
                text = companion.name,
                color = PicoTheme.colorScheme.labelPrimary,
                style = PicoTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.companion_ability, companion.ability.name, abilityKindName(companion.kind)),
                color = PicoTheme.colorScheme.labelSecondary,
                style = AdventioType.reading(PicoTheme.typography.bodyMedium),
            )
        }
    }
}

@Composable
private fun CompanionDetail(
    companion: Companion,
    difficulty: Difficulty,
    art: String?,
    modifier: Modifier = Modifier,
) {
    val colors = PicoTheme.colorScheme
    val panelShape = RoundedCornerShape(UiConfig.COMPANION_PANEL_CORNER_DP.dp)
    Column(
        modifier = modifier.clip(panelShape).background(colors.fillTertiary).padding(UiConfig.CARD_PADDING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(UiConfig.CARD_INNER_GAP_DP.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_PADDING_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            AssetImage(
                assetPath = art,
                modifier =
                    Modifier
                        .size(UiConfig.COMPANION_PORTRAIT_WIDTH_DP.dp, UiConfig.COMPANION_PORTRAIT_HEIGHT_DP.dp)
                        .clip(RoundedCornerShape(UiConfig.PORTRAIT_CORNER_DP.dp)),
            ) {
                PlaceholderArt(monogram = monogramOf(companion.id), gradient = AdventioArt.companion(companion.id), modifier = Modifier.fillMaxSize())
            }
            Column(verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp)) {
                Text(text = companion.name, color = colors.labelPrimary, style = PicoTheme.typography.displayMedium)
                Text(text = companion.title, color = colors.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodyLarge), fontStyle = FontStyle.Italic)
                Spacer(Modifier.size(UiConfig.CHIP_PADDING_V_DP.dp))
                // Stacked: side by side, the longer lines don't fit the detail pane.
                Column(verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp)) {
                    InfoChip(stringResource(R.string.personality_line, companion.personality.tag, companion.personality.line))
                    InfoChip(stringResource(R.string.carries, companion.equipment.name))
                }
            }
        }
        AbilityBlock(companion, difficulty)
        // At larger Text sizes the backstory scrolls inside what the pane has left (UI-15).
        Text(
            text = companion.backstory,
            color = colors.labelSecondary,
            style = AdventioType.reading(PicoTheme.typography.bodyLarge),
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        )
    }
}

@Composable
private fun AbilityBlock(companion: Companion, difficulty: Difficulty) {
    val colors = PicoTheme.colorScheme
    val charges = RunConfig.charges(difficulty)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(UiConfig.BLOCK_CORNER_DP.dp))
                .background(colors.fillSecondary)
                .padding(UiConfig.BLOCK_PADDING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiConfig.CHIP_GAP_DP.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_ability),
                contentDescription = null,
                modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp),
                tint = colors.labelPrimary,
            )
            Text(text = companion.ability.name, color = colors.labelPrimary, style = PicoTheme.typography.titleLarge)
            InfoChip(abilityKindName(companion.kind).uppercase(), style = PicoTheme.typography.labelMedium)
        }
        Text(text = abilityEffect(companion.kind, charges), color = colors.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
    }
}

@Composable
fun abilityKindName(kind: AbilityKind): String =
    stringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.string.ability_kind_reveal
            AbilityKind.GUARD -> R.string.ability_kind_guard
            AbilityKind.GAMBLE -> R.string.ability_kind_gamble
        },
    )

@Composable
private fun abilityEffect(kind: AbilityKind, charges: Int): String =
    pluralStringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.plurals.ability_effect_reveal
            AbilityKind.GUARD -> R.plurals.ability_effect_guard
            AbilityKind.GAMBLE -> R.plurals.ability_effect_gamble
        },
        charges,
        charges,
    )

/** Loaded content is validated (FR-21), so every companion's ability kind parses. */
private val Companion.kind: AbilityKind get() = requireNotNull(ability.abilityKind)
