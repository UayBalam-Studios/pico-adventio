package com.uaybalam.adventio.config

/**
 * The storybook lobby's 2D sizes (2026-11-16, Claude Design's prototype). A page is a Compose panel the size of the
 * book's page (BookConfigCore: 525 × 722 dp); the prototype drew its pages on a 1200 × 1650 canvas, [PROTO_DP] dp per
 * canvas pixel. The guide pages' type, rules and gaps are the prototype's exactly (2026-11-17, after the human found
 * them too big); the choice and settings pages' sizes were set near it by eye. The paper console under the book keeps
 * the console's own sizes (UiConfig, AdventioType.ConsoleSp).
 */
object BookUiConfig {
    /** dp per pixel of the prototype's page canvas: a 525 dp page drawn 1200 px wide. */
    const val PROTO_DP = 0.4375f

    /** The prototype's text boxes: 120 px from a page's outer edge, 160 px from the gutter. */
    const val PAGE_PAD_OUTER_DP = 120 * PROTO_DP
    const val PAGE_PAD_GUTTER_DP = 160 * PROTO_DP
    const val PAGE_PAD_TOP_DP = 50f
    const val PAGE_PAD_BOTTOM_DP = 40f
    const val GUTTER_SHADOW_DP = 74f
    const val PAPER_GRADIENT_RADIUS = 0.78f

    /** The console's kicker tracking (the prototype's `.c-kicker`, .16em); the pages space theirs 6 px apart. */
    const val KICKER_TRACKING_EM = 0.16f
    const val KICKER_SP = 30 * PROTO_DP
    const val PAGE_KICKER_TRACKING_EM = 6 / 30f
    const val TITLE_SP = 104 * PROTO_DP

    /** The prototype's fit(): a title too wide for the page shrinks, 2 px at a time, down to 20 px. */
    const val TITLE_MIN_SP = 20 * PROTO_DP
    const val TITLE_STEP_SP = 2 * PROTO_DP
    const val BODY_SP = 44 * PROTO_DP
    const val BODY_LINE_SP = 66 * PROTO_DP
    const val SECTION_SP = 28 * PROTO_DP
    const val SECTION_TRACKING_EM = 6 / 28f
    const val ITEM_SP = 40 * PROTO_DP
    const val ITEM_LINE_SP = 56 * PROTO_DP
    const val ITEM_NUMERAL_SP = 44 * PROTO_DP
    const val ITEM_NUMERAL_W_DP = 100 * PROTO_DP
    const val FOLIO_SP = 34 * PROTO_DP

    /** The folio sits under the page's middle, nudged toward its outer edge. */
    const val FOLIO_SHIFT_DP = 14 * PROTO_DP

    /** Under a guide's title: two rules and a diamond, the rules ending 26 px from the diamond's centre. */
    const val ORNAMENT_RULE_DP = 150 * PROTO_DP
    const val ORNAMENT_RULE_H_DP = 3 * PROTO_DP
    const val ORNAMENT_DIAMOND_DP = 16 * PROTO_DP
    const val ORNAMENT_DIAMOND_PAD_DP = 26 * PROTO_DP - ORNAMENT_DIAMOND_DP / 2

    /** A section label's rule: 24 px under its baseline, 2 px thick. */
    const val SECTION_RULE_GAP_DP = 24 * PROTO_DP
    const val SECTION_RULE_H_DP = 2 * PROTO_DP

    /**
     * A guide page's gaps, baseline to baseline as the prototype set them (kicker at 196 px, title at 312, ornament's
     * middle at 367.5, the introduction's first line at 474). After a paragraph, the gap is one of its lines plus the
     * `_AFTER_` gap, so it grows with the Text size setting.
     */
    const val GUIDE_TITLE_BASELINE_DP = 116 * PROTO_DP
    const val GUIDE_ORNAMENT_MIDDLE_DP = 55.5f * PROTO_DP
    const val GUIDE_INTRO_BASELINE_DP = 106.5f * PROTO_DP
    const val GUIDE_SECTION_AFTER_DP = 56 * PROTO_DP
    const val GUIDE_ITEMS_BASELINE_DP = 112 * PROTO_DP
    const val GUIDE_ITEM_AFTER_DP = 48 * PROTO_DP

    const val RULE_DP = 1f

    const val CARD_GAP_DP = 14f
    const val CARD_CORNER_DP = 10f
    const val CARD_PAD_DP = 12f
    const val CARD_BORDER_DP = 1.5f
    const val CARD_BORDER_SELECTED_DP = 2.5f
    const val CARD_LIFT_DP = 4f
    const val RIBBON_W_DP = 19f
    const val RIBBON_H_DP = 42f
    const val RIBBON_INSET_DP = 22f

    const val GENRE_CARD_H_DP = 190f
    const val GENRE_ART_DP = 160f
    const val GENRE_NAME_SP = 33f
    const val GENRE_TAG_SP = 18f
    const val WON_DIAMOND_DP = 10f
    const val WON_SP = 14f

    const val STORY_CARD_H_DP = 292f
    const val STORY_ART_H_DP = 150f
    const val STORY_TITLE_SP = 27f
    const val STORY_BLURB_SP = 17f
    const val STAMP_SP = 13f
    const val STAMP_PAD_H_DP = 10f
    const val STAMP_PAD_V_DP = 4f

    const val COMPANION_CARD_H_DP = 190f
    const val MEDAL_DP = 104f
    const val MEDAL_RING_DP = 6f
    const val COMPANION_NAME_SP = 26f
    const val COMPANION_ABILITY_SP = 17f
    const val COMPANION_DESC_SP = 16f

    const val SETTINGS_TITLE_SP = 42f
    const val SETTING_LABEL_SP = 21f
    const val SETTING_CAPTION_SP = 14f
    const val SETTING_ROW_DP = 64f
    const val TOGGLE_W_DP = 56f
    const val TOGGLE_H_DP = 32f
    const val TOGGLE_KNOB_DP = 24f
    const val SEGMENT_H_DP = 50f
    const val SEGMENT_SP = 18f
    const val SEGMENT_CORNER_DP = 8f
    const val RESET_W_DP = 140f
    const val RESET_H_DP = 46f
    const val EMBLEM_DP = 128f
    const val ABOUT_TAGLINE_SP = 20f

    /** The paper console (the console's frame in the lobby): its corner, its inner ring, and the round Back button. */
    const val CONSOLE_CORNER_DP = 26f
    const val CONSOLE_RING_DP = 6f
    const val BACK_ROUND_DP = 102f
    const val STEP_DIAMOND_DP = 18f
    const val STEP_DIAMOND_GAP_DP = 18f
    const val BUTTON_CORNER_DP = 18f
    const val BUTTON_RING_DP = 6f
    const val BUTTON_SHADOW_DP = 6f
    const val HINT_ICON_DP = 38f

    /** While the book moves, the console dims (the prototype's `.busy`) and ignores clicks. */
    const val CONSOLE_BUSY_ALPHA = 0.8f
}
