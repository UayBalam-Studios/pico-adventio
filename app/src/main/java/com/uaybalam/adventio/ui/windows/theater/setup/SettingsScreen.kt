package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.HorizontalDivider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.ui.common.TwoTapButton
import com.uaybalam.adventio.ui.theme.AdventioType
import com.uaybalam.adventio.ui.windows.theater.SettingsUi
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import kotlin.math.roundToInt

/**
 * UI-07. Changes log `settings_changed`. Sound effects, Narration, Music, Text size and Reduce motion are saved on
 * this headset; Narration (2026-10-27), Music (2026-10-28), Text size (UI-15) and Reduce motion (D-23) apply at once,
 * Sound effects play from Phase 5, and Language is applied and saved in Phase 4. Clip audio is never played, so there
 * is no Video volume (docs/PROGRESS.md, Phase 2).
 */
@Composable
fun SettingsScreen(
    settings: SettingsUi,
    resetArmed: Boolean,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(horizontal = UiConfig.PANEL_SCREEN_PADDING_H_DP.dp, vertical = UiConfig.PANEL_SCREEN_PADDING_V_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp),
    ) {
        SettingsPanel(Modifier.weight(1f).fillMaxHeight()) {
            SectionHeader(stringResource(R.string.set_section_sound))
            ToggleRow(
                title = stringResource(R.string.set_sfx),
                caption = stringResource(R.string.set_sfx_caption),
                checked = settings.soundEffects,
                onCheckedChange = { onEvent(TheaterEvent.SetSoundEffects(it)) },
            )
            RowDivider()
            ToggleRow(
                title = stringResource(R.string.set_narration),
                caption = stringResource(R.string.set_narration_caption),
                checked = settings.narration,
                onCheckedChange = { onEvent(TheaterEvent.SetNarration(it)) },
            )
            RowDivider()
            ToggleRow(
                title = stringResource(R.string.set_music),
                caption = stringResource(R.string.set_music_caption),
                checked = settings.music,
                onCheckedChange = { onEvent(TheaterEvent.SetMusic(it)) },
            )
            RowDivider()
            SectionHeader(stringResource(R.string.set_section_comfort))
            SettingLabel(stringResource(R.string.set_text_size))
            Choices(
                options = SettingsConfig.TEXT_SCALES.map { stringResource(R.string.percent, (it * 100).roundToInt()) to it },
                selected = settings.textScale,
                onSelect = { onEvent(TheaterEvent.SetTextScale(it)) },
            )
            RowDivider()
            ToggleRow(
                title = stringResource(R.string.set_reduce_motion),
                caption = stringResource(R.string.set_reduce_motion_caption),
                checked = settings.reduceMotion,
                onCheckedChange = { onEvent(TheaterEvent.SetReduceMotion(it)) },
            )
        }
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(UiConfig.CARD_GAP_DP.dp)) {
            SettingsPanel(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.set_screen_size))
                Choices(
                    options =
                        listOf(
                            stringResource(R.string.screen_small) to ScreenSize.SMALL,
                            stringResource(R.string.screen_medium) to ScreenSize.MEDIUM,
                            stringResource(R.string.screen_large) to ScreenSize.LARGE,
                        ),
                    selected = settings.screenSize,
                    onSelect = { onEvent(TheaterEvent.SetScreenSize(it)) },
                )
                Caption(stringResource(R.string.set_screen_size_caption))
            }
            SettingsPanel(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.set_language))
                Choices(
                    options =
                        listOf(
                            stringResource(R.string.lang_system) to SettingsUi.LANGUAGE_SYSTEM,
                            stringResource(R.string.lang_en) to SettingsUi.LANGUAGE_EN,
                            stringResource(R.string.lang_zh) to SettingsUi.LANGUAGE_ZH,
                        ),
                    selected = settings.language,
                    onSelect = { onEvent(TheaterEvent.SetLanguage(it)) },
                )
                Caption(stringResource(R.string.set_language_caption))
            }
            SettingsPanel(Modifier.fillMaxWidth()) {
                ResetRow(armed = resetArmed, onReset = { onEvent(TheaterEvent.ResetProgress) })
            }
            SettingsPanel(Modifier.fillMaxWidth()) {
                AboutRow()
            }
        }
    }
}

@Composable
private fun SettingsPanel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(UiConfig.PANEL_CORNER_DP.dp))
                .background(PicoTheme.colorScheme.fillTertiary)
                .padding(vertical = UiConfig.SETTINGS_PANEL_PADDING_DP.dp),
        content = content,
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        color = PicoTheme.colorScheme.labelTertiary,
        style = PicoTheme.typography.labelMedium,
        modifier = Modifier.padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
    )
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        color = PicoTheme.colorScheme.labelPrimary,
        style = AdventioType.reading(PicoTheme.typography.bodyLarge),
        modifier = Modifier.padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
    )
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        color = PicoTheme.colorScheme.labelSecondary,
        style = AdventioType.reading(PicoTheme.typography.bodySmall),
        modifier = Modifier.padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp, vertical = UiConfig.CHIP_PADDING_V_DP.dp),
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = UiConfig.CHIP_PADDING_V_DP.dp),
        color = PicoTheme.colorScheme.dividerLine,
    )
}

/** A whole-row switch target (SP-08: at least 56 dp); the Switch inside works on its own too. */
@Composable
private fun ToggleRow(
    title: String,
    caption: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(UiConfig.BLOCK_CORNER_DP.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = UiConfig.SETTINGS_ROW_MIN_HEIGHT_DP.dp)
                .clip(shape)
                .spatialHoverEffect()
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
            Text(text = caption, color = PicoTheme.colorScheme.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodySmall))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> Choices(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    SegmentControl(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp),
        cornerRadius = UiConfig.SEGMENT_CORNER_DP.dp,
    ) {
        options.forEach { (label, value) ->
            SegmentItem(
                selected = value == selected,
                onClick = { onSelect(value) },
                modifier = Modifier.weight(1f).height(UiConfig.SEGMENT_HEIGHT_DP.dp),
                textStyle = PicoTheme.typography.bodyLarge,
                title = {
                    // design-style: inherited-content-color SegmentItem
                    Text(text = label)
                },
            )
        }
    }
}

@Composable
private fun ResetRow(armed: Boolean, onReset: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = UiConfig.SETTINGS_ROW_MIN_HEIGHT_DP.dp).padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.reset_progress), color = PicoTheme.colorScheme.labelPrimary, style = AdventioType.reading(PicoTheme.typography.bodyLarge))
            Text(text = stringResource(R.string.reset_caption), color = PicoTheme.colorScheme.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodySmall))
        }
        TwoTapButton(
            text = stringResource(R.string.reset),
            armedText = stringResource(R.string.tap_again_reset),
            armed = armed,
            onClick = onReset,
            destructiveText = true,
            height = UiConfig.MIN_TARGET_DP.dp,
        )
    }
}

@Composable
private fun AboutRow() {
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = UiConfig.MIN_TARGET_DP.dp).padding(horizontal = UiConfig.SETTINGS_ROW_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.about),
            color = PicoTheme.colorScheme.labelPrimary,
            style = AdventioType.reading(PicoTheme.typography.bodyLarge),
            modifier = Modifier.weight(1f),
        )
        Text(text = version.orEmpty(), color = PicoTheme.colorScheme.labelSecondary, style = AdventioType.reading(PicoTheme.typography.bodyMedium))
    }
}
