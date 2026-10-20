package com.uaybalam.adventio.config

/**
 * UI sizes in dp (UI-01–UI-10, SP-08) and interaction timings. The setup screens fill the 1600×900 dp screen
 * region the way docs/ui/mockups lays them out (1120×630 design px → × 1.43); the PRD's lobby-window card
 * sizes (UI-02–UI-05) were for a 1440×900 window and are not used by the one-window design.
 *
 * Corner radii are the mockups' at the same scales: × 1.43 on the screen region (1120 → 1600) and × 1.6 on the
 * console (1000 → 1600), rounded to whole dp.
 */
object UiConfig {
    const val MIN_TARGET_DP = 56
    const val CONFIRM_ARM_MS = 3_000L

    // Screen region (1600×900) content.
    /** The mockups' 30 px screen; matches the video panel's corner radius (TheaterConfigCore.VIDEO_CORNER_DP) so setup and story line up. */
    const val SCREEN_CORNER_DP = 43
    const val SCREEN_PADDING_DP = 56
    /** Difficulty and genre cards (32 px). */
    const val CARD_CORNER_DP = 46

    /** Story cards (30 px). */
    const val STORY_CARD_CORNER_DP = 43
    const val CARD_GAP_DP = 32
    const val CARD_PADDING_DP = 40
    const val CARD_INNER_GAP_DP = 20
    /** Settings panels (28 px). */
    const val PANEL_CORNER_DP = 40

    /** The companion's ability block (22 px); the Settings rows' hover shape uses it too. */
    const val BLOCK_CORNER_DP = 31
    const val BLOCK_PADDING_DP = 28
    const val CHIP_PADDING_H_DP = 20
    const val CHIP_PADDING_V_DP = 8
    const val CHIP_GAP_DP = 12
    const val OVERLAY_CHIP_MARGIN_DP = 28

    // UI-01 Title.
    const val LOGO_DP = 156
    const val LOGO_DIAMOND_INSET_DP = 24
    const val LOGO_CORNER_DP = 28
    const val TITLE_GAP_DP = 36

    // Action buttons (UI-01 Play is 360×72 dp; every console action uses the same height).
    const val PRIMARY_BUTTON_HEIGHT_DP = 72
    const val ACTION_BUTTON_MIN_WIDTH_DP = 200
    const val ACTION_ICON_DP = 28
    const val ACTION_ICON_GAP_DP = 12

    // UI-02 Difficulty.
    const val DIFFICULTY_PIP_DP = 22
    const val DIFFICULTY_PIP_GAP_DP = 12
    const val DIFFICULTY_PIP_CORNER_DP = 6
    const val RULE_ROW_PADDING_DP = 6

    // UI-03 Companion.
    const val COMPANION_COLUMN_WIDTH_DP = 470
    const val COMPANION_TILE_GAP_DP = 20
    const val TILE_PADDING_DP = 28
    const val COMPANION_AVATAR_DP = 104

    /** Companion tiles (26 px), the detail panel (32 px) and the portrait (24 px). */
    const val COMPANION_TILE_CORNER_DP = 37
    const val COMPANION_PANEL_CORNER_DP = 46
    const val PORTRAIT_CORNER_DP = 34
    const val COMPANION_PORTRAIT_WIDTH_DP = 180
    const val COMPANION_PORTRAIT_HEIGHT_DP = 212

    // UI-04 Genre.
    const val WON_PIP_DP = 18

    // UI-07 Settings.
    const val SETTINGS_PANEL_PADDING_DP = 16
    const val SETTINGS_ROW_PADDING_DP = 32
    const val SETTINGS_ROW_MIN_HEIGHT_DP = 104
    const val SEGMENT_HEIGHT_DP = 72

    /** A pill, as in the mockups: (72 dp items + 2 × 4 dp container padding) ÷ 2. */
    const val SEGMENT_CORNER_DP = 40

    // UI-08 Screen overlays.
    const val TITLE_CHIP_MS = 4_000L
    const val TITLE_CHIP_FADE_MS = 400
    const val PAUSED_DIM_ALPHA = 0.5f

    /** The story overlays float this far in front of the window plane, above the video panel (6.4 mm at 0.0008 m/dp). */
    const val OVERLAY_Z_DP = 8
    const val PAUSED_ICON_DP = 40

    // UI-09 Console.
    const val CONSOLE_PADDING_DP = 24
    /** The mockups' 40 px console. */
    const val CONSOLE_CORNER_DP = 64

    /** The entrance row "{name} is with you…" (22 px). */
    const val ENTRANCE_CORNER_DP = 35
    const val CONSOLE_GAP_DP = 20
    const val CONSOLE_AVATAR_DP = 56
    const val BACK_BUTTON_DP = 72
    const val STEP_DOT_WIDTH_DP = 40
    const val STEP_DOT_HEIGHT_DP = 8
    const val STEP_DOT_GAP_DP = 10
    const val STORY_ROW_GAP_DP = 16
    const val CHARGE_PIP_DP = 12
    const val CHARGE_PIP_GAP_DP = 6
    const val ABILITY_CHIP_HEIGHT_DP = 56
    const val TIMER_RING_DP = 36
    const val ENTRANCE_AVATAR_DP = 44
    /** How tall the fade at the foot of the narration block is while more text follows (UI-15). */
    const val NARRATION_FADE_DP = 40
    const val NOTE_ICON_DP = 24
    const val TINT_ALPHA = 0.25f

    // UI-10 Option card.
    const val OPTION_CARD_GAP_DP = 24
    /** The mockups' 28 px cards at the console's mockup-to-dp scale (× 1.6); UI-10 says 16 dp. */
    const val OPTION_CARD_CORNER_DP = 44
    /** UI-10's height, now the minimum at 100% Text size; divided by the Text size, so larger text hugs the cards (UI-15). */
    const val OPTION_CARD_HEIGHT_DP = 200
    const val OPTION_CARD_PADDING_DP = 24
    const val OPTION_DIMMED_ALPHA = 0.4f
    const val OPTION_MARK_BORDER_DP = 3
    const val FLIP_CAMERA_DISTANCE = 16f

    // UI-11 Pause menu (over the console, as in the mockups).
    const val PAUSE_MENU_GAP_DP = 28
    const val PAUSE_MENU_MIN_HEIGHT_DP = 280

    // UI-13 Placeholder art: the genre glyph behind the monogram.
    const val GLYPH_ALPHA = 0.25f
    const val GLYPH_FRACTION = 0.6f
}
