package com.uaybalam.adventio.ui.windows.theater.book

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.BookUiConfig
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.book.BookPage
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.ui.common.AssetImage
import com.uaybalam.adventio.ui.common.CompanionAvatar
import com.uaybalam.adventio.ui.common.PlaceholderArt
import com.uaybalam.adventio.ui.common.abilityEffect
import com.uaybalam.adventio.ui.common.abilityKindName
import com.uaybalam.adventio.ui.common.abilityKindOrReveal
import com.uaybalam.adventio.ui.common.genreGlyph
import com.uaybalam.adventio.ui.common.monogramOf
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.EmblemInk
import com.uaybalam.adventio.ui.theme.Storybook
import com.uaybalam.adventio.ui.theme.StorybookType
import com.uaybalam.adventio.ui.windows.theater.SettingsUi
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import com.uaybalam.adventio.ui.windows.theater.TheaterUiState

/** One page of the storybook (2026-11-16): the left pages explain, the right ones hold the choices or the settings. */
@Composable
fun BookPageContent(
    page: BookPage,
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (page) {
        BookPage.GUIDE_GENRE -> GuidePage(1, R.string.genre_title, R.string.book_genre_intro, R.string.book_how_to_play, R.array.book_genre_items, FOLIO_GENRE, modifier)
        BookPage.GUIDE_STORY -> GuidePage(2, R.string.story_title, R.string.book_story_intro, R.string.book_good_to_know, R.array.book_story_items, FOLIO_STORY, modifier)
        BookPage.GUIDE_COMPANION ->
            GuidePage(3, R.string.companion_title, R.string.book_companion_intro, R.string.book_good_to_know, R.array.book_companion_items, FOLIO_COMPANION, modifier)
        BookPage.GENRES -> GenresPage(state, onEvent, modifier)
        BookPage.STORIES -> StoriesPage(state, onEvent, modifier)
        BookPage.COMPANIONS -> CompanionsPage(state, onEvent, modifier)
        BookPage.SETTINGS_LEFT -> SettingsLeftPage(state, onEvent, modifier)
        BookPage.SETTINGS_RIGHT -> SettingsRightPage(state, onEvent, modifier)
        BookPage.BLANK -> BookPageFrame(PageSide.LEFT, folio = null, modifier = modifier, scrollable = false) {}
    }
}

/**
 * A left page: the section, its title, the introduction and three notes, at the prototype's sizes and baseline to
 * baseline as it set them (2026-11-17: no drop capital, "Section" for "Chapter"). The introduction and the notes grow
 * with the Text size setting (UI-15), and so do the gaps after them.
 */
@Composable
private fun GuidePage(
    section: Int,
    title: Int,
    intro: Int,
    heading: Int,
    items: Int,
    folio: Int,
    modifier: Modifier,
) {
    val body = StorybookType.reading(StorybookType.Body)
    val item = StorybookType.reading(StorybookType.Item)
    val density = LocalDensity.current
    val bodyLine = with(density) { body.lineHeight.toDp() }
    val itemLine = with(density) { item.lineHeight.toDp() }
    BookPageFrame(PageSide.LEFT, folio, modifier) {
        Kicker(sectionKicker(section), Modifier.endAtLastBaseline())
        PageTitle(stringResource(title), Modifier.firstBaselineAt(BookUiConfig.GUIDE_TITLE_BASELINE_DP.dp).endAtLastBaseline())
        Ornament(Modifier.middleAt(BookUiConfig.GUIDE_ORNAMENT_MIDDLE_DP.dp))
        Text(
            text = stringResource(intro),
            style = body,
            color = Storybook.Ink,
            modifier = Modifier.firstBaselineAt(BookUiConfig.GUIDE_INTRO_BASELINE_DP.dp).endAtLastBaseline(),
        )
        SectionLabel(stringResource(heading), Modifier.firstBaselineAt(bodyLine + BookUiConfig.GUIDE_SECTION_AFTER_DP.dp))
        NumberedItems(
            items = stringArrayResource(items).toList(),
            style = item,
            // The first note's baseline counts from the section's baseline, and the label's slot ends under its rule.
            first = (BookUiConfig.GUIDE_ITEMS_BASELINE_DP - BookUiConfig.SECTION_RULE_GAP_DP - BookUiConfig.SECTION_RULE_H_DP).dp,
            next = itemLine + BookUiConfig.GUIDE_ITEM_AFTER_DP.dp,
        )
    }
}

/** The genres: each card its art, name, tagline and won stories; a genre without a story is "Coming soon". */
@Composable
private fun GenresPage(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier,
) {
    BookPageFrame(PageSide.RIGHT, FOLIO_GENRE + 1, modifier) {
        Kicker(stringResource(R.string.book_genres))
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        Column(verticalArrangement = Arrangement.spacedBy(BookUiConfig.CARD_GAP_DP.dp)) {
            state.catalog.genres.forEach { item ->
                BookCard(
                    selected = item.genre.id == state.selection.genreId,
                    enabled = item.enabled,
                    onClick = { onEvent(TheaterEvent.SelectGenre(item.genre.id)) },
                    modifier = Modifier.fillMaxWidth().height(BookUiConfig.GENRE_CARD_H_DP.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BookUiConfig.CARD_PAD_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                        Plate(Modifier.size(BookUiConfig.GENRE_ART_DP.dp)) {
                            AssetImage(assetPath = item.art, modifier = Modifier.fillMaxSize()) {
                                PlaceholderArt(
                                    monogram = monogramOf(item.genre.name),
                                    gradient = AdventioArt.genre(item.genre.id, item.genre.accent),
                                    modifier = Modifier.fillMaxSize(),
                                    monogramStyle = StorybookType.GenreName,
                                    glyph = genreGlyph(item.genre.id),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                CardText(item.genre.name, StorybookType.GenreName, Storybook.Ink, maxLines = 1)
                                CardText(item.genre.tagline, StorybookType.Tagline, Storybook.Ink2, maxLines = 2, reading = true)
                            }
                            if (item.enabled) {
                                WonDiamonds(item.won, item.total, stringResource(R.string.won_count, item.won, item.total))
                            } else {
                                CardText(stringResource(R.string.coming_soon), StorybookType.Won, Storybook.Ink2, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The chosen genre's stories: the intro still with a stamp when won, the title and the logline. */
@Composable
private fun StoriesPage(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier,
) {
    val genre = state.catalog.genre(state.selection.genreId)
    BookPageFrame(PageSide.RIGHT, FOLIO_STORY + 1, modifier) {
        Kicker(stringResource(R.string.book_stories, genre?.name.orEmpty()))
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        Column(verticalArrangement = Arrangement.spacedBy(BookUiConfig.CARD_GAP_DP.dp)) {
            state.catalog.storiesFor(state.selection.genreId).forEach { card ->
                BookCard(
                    selected = card.story.id == state.selection.storyId,
                    onClick = { onEvent(TheaterEvent.SelectStory(card.story.id)) },
                    modifier = Modifier.fillMaxWidth().height(BookUiConfig.STORY_CARD_H_DP.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp)) {
                        Box(modifier = Modifier.fillMaxWidth().height(BookUiConfig.STORY_ART_H_DP.dp)) {
                            Plate(Modifier.fillMaxSize()) {
                                AssetImage(assetPath = card.thumbnail, modifier = Modifier.fillMaxSize()) {
                                    PlaceholderArt(
                                        monogram = monogramOf(card.story.title),
                                        gradient = AdventioArt.story(card.story.id, card.story.genre, genre?.accent),
                                        modifier = Modifier.fillMaxSize(),
                                        monogramStyle = StorybookType.GenreName,
                                    )
                                }
                            }
                            if (card.won) WonStamp(stringResource(R.string.won_badge), Modifier.padding(BookUiConfig.CARD_PAD_DP.dp))
                        }
                        CardText(card.story.title, StorybookType.StoryTitle, Storybook.Ink, maxLines = 1)
                        CardText(card.story.logline, StorybookType.Blurb, Storybook.Ink, maxLines = 2, reading = true)
                    }
                }
            }
        }
    }
}

/** The companions: a portrait medal, the name, the ability and its type, and what it does in the chosen story. */
@Composable
private fun CompanionsPage(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier,
) {
    val story = state.catalog.story(state.selection.storyId)?.story
    val level = story?.level ?: Difficulty.NORMAL
    BookPageFrame(PageSide.RIGHT, FOLIO_COMPANION + 1, modifier) {
        Kicker(stringResource(R.string.book_companions))
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        Column(verticalArrangement = Arrangement.spacedBy(BookUiConfig.CARD_GAP_DP.dp)) {
            state.catalog.companions.forEach { companion ->
                BookCard(
                    selected = companion.id == state.selection.companionId,
                    onClick = { onEvent(TheaterEvent.SelectCompanion(companion.id)) },
                    modifier = Modifier.fillMaxWidth().height(BookUiConfig.COMPANION_CARD_H_DP.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BookUiConfig.CARD_PAD_DP.dp * 2), verticalAlignment = Alignment.CenterVertically) {
                        CompanionAvatar(
                            companionId = companion.id,
                            size = BookUiConfig.MEDAL_DP.dp,
                            art = state.catalog.companionArt[companion.id],
                            monogramStyle = StorybookType.GenreName,
                            ring = Storybook.CardHi,
                            ringWidth = BookUiConfig.MEDAL_RING_DP.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(UiConfig.CHIP_PADDING_V_DP.dp)) {
                            CardText(companion.name, StorybookType.CompanionName, Storybook.Ink, maxLines = 1)
                            CardText(
                                stringResource(R.string.companion_ability, companion.ability.name, abilityKindName(companion.abilityKindOrReveal)),
                                StorybookType.Ability,
                                Storybook.Navy,
                                maxLines = 1,
                            )
                            val kind = companion.abilityKindOrReveal
                            CardText(
                                abilityEffect(kind, AbilityRules.charges(kind, level), timedGame = story?.hasTimedGame == true),
                                StorybookType.AbilityText,
                                Storybook.Ink,
                                maxLines = 3,
                                reading = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Sound (sound effects, narration, music) and Comfort (text size, Reduce motion). */
@Composable
private fun SettingsLeftPage(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier,
) {
    val settings = state.settings
    BookPageFrame(PageSide.LEFT, FOLIO_SETTINGS, modifier) {
        Text(text = stringResource(R.string.settings), style = StorybookType.SettingsTitle, color = Storybook.Ink)
        Text(text = stringResource(R.string.settings_subtitle), style = StorybookType.SettingsSubtitle, color = Storybook.Ink2)
        Spacer(Modifier.height(UiConfig.CARD_GAP_DP.dp))
        SectionLabel(stringResource(R.string.set_section_sound))
        BookToggleRow(stringResource(R.string.set_sfx), stringResource(R.string.set_sfx_caption), settings.soundEffects) { onEvent(TheaterEvent.SetSoundEffects(it)) }
        BookToggleRow(stringResource(R.string.set_narration), stringResource(R.string.set_narration_caption), settings.narration) { onEvent(TheaterEvent.SetNarration(it)) }
        BookToggleRow(stringResource(R.string.set_music), stringResource(R.string.set_music_caption), settings.music) { onEvent(TheaterEvent.SetMusic(it)) }
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        SectionLabel(stringResource(R.string.set_section_comfort))
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        Text(text = stringResource(R.string.set_text_size), style = StorybookType.reading(StorybookType.SettingLabel), color = Storybook.Ink)
        Spacer(Modifier.height(UiConfig.CHIP_PADDING_V_DP.dp))
        BookSegments(
            options = SettingsConfig.TEXT_SCALES.map { stringResource(R.string.percent, (it * PERCENT).toInt()) to it },
            selected = settings.textScale,
            onSelect = { onEvent(TheaterEvent.SetTextScale(it)) },
        )
        BookToggleRow(stringResource(R.string.set_reduce_motion), stringResource(R.string.set_reduce_motion_caption), settings.reduceMotion) {
            onEvent(TheaterEvent.SetReduceMotion(it))
        }
    }
}

/** Screen size, Language (no effect yet, 2026-10-16; hidden while the app is English only, 2026-11-27), Reset progress and About. */
@Composable
private fun SettingsRightPage(
    state: TheaterUiState,
    onEvent: (TheaterEvent) -> Unit,
    modifier: Modifier,
) {
    val settings = state.settings
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
    BookPageFrame(PageSide.RIGHT, FOLIO_SETTINGS + 1, modifier) {
        SectionLabel(stringResource(R.string.set_screen_size))
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        BookSegments(
            options =
                listOf(
                    stringResource(R.string.screen_small) to ScreenSize.SMALL,
                    stringResource(R.string.screen_medium) to ScreenSize.MEDIUM,
                    stringResource(R.string.screen_large) to ScreenSize.LARGE,
                ),
            selected = settings.screenSize,
            onSelect = { onEvent(TheaterEvent.SetScreenSize(it)) },
        )
        Text(text = stringResource(R.string.set_screen_size_caption), style = StorybookType.reading(StorybookType.SettingCaption), color = Storybook.Ink2)
        Spacer(Modifier.height(UiConfig.CARD_GAP_DP.dp))
        if (SettingsConfig.SHOW_LANGUAGE) {
            SectionLabel(stringResource(R.string.set_language))
            Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
            BookSegments(
                options =
                    listOf(
                        stringResource(R.string.lang_system) to SettingsUi.LANGUAGE_SYSTEM,
                        stringResource(R.string.lang_en) to SettingsUi.LANGUAGE_EN,
                        stringResource(R.string.lang_zh) to SettingsUi.LANGUAGE_ZH,
                    ),
                selected = settings.language,
                onSelect = { onEvent(TheaterEvent.SetLanguage(it)) },
            )
            Text(text = stringResource(R.string.set_language_caption), style = StorybookType.reading(StorybookType.SettingCaption), color = Storybook.Ink2)
            Spacer(Modifier.height(UiConfig.CARD_GAP_DP.dp))
        }
        SectionLabel(stringResource(R.string.book_section_progress))
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = UiConfig.CHIP_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.reset_progress), style = StorybookType.reading(StorybookType.SettingLabel), color = Storybook.Ink)
                Text(text = stringResource(R.string.reset_caption), style = StorybookType.reading(StorybookType.SettingCaption), color = Storybook.Ink2)
            }
            BookResetButton(stringResource(R.string.reset), stringResource(R.string.tap_again_reset), state.resetArmed) { onEvent(TheaterEvent.ResetProgress) }
        }
        Spacer(Modifier.height(UiConfig.CHIP_GAP_DP.dp))
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            EmblemInk(Modifier.size(BookUiConfig.EMBLEM_DP.dp))
            Text(text = stringResource(R.string.tagline), style = StorybookType.AboutTagline, color = Storybook.Navy, textAlign = TextAlign.Center)
            Text(
                text = listOfNotNull(stringResource(R.string.about), version).joinToString(" · "),
                style = StorybookType.SettingCaption,
                color = Storybook.Ink2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A picture on a page: framed in a cream mat with an ink hairline, like a plate in a book. */
@Composable
private fun Plate(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.inkOutline(BookUiConfig.CARD_BORDER_DP.dp, Storybook.InkFaint).padding(BookUiConfig.CARD_BORDER_SELECTED_DP.dp).clipToBounds()) {
        content()
    }
}

// The prototype's folios: the genre spread is pages 2–3, the story spread 4–5, the companion spread 6–7, Settings 12–13.
private const val FOLIO_GENRE = 2
private const val FOLIO_STORY = 4
private const val FOLIO_COMPANION = 6
private const val FOLIO_SETTINGS = 12
private const val PERCENT = 100
