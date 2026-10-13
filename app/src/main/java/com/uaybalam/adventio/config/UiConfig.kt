package com.uaybalam.adventio.config

/**
 * UI sizes in dp (UI-01–UI-10, SP-08) and interaction timings. The setup screens fill the 1600×900 dp screen
 * region the way docs/ui/mockups lays them out (1120×630 design px → × 1.43); the PRD's lobby-window card
 * sizes (UI-02–UI-05) were for a 1440×900 window and are not used by the one-window design.
 */
object UiConfig {
    const val MIN_TARGET_DP = 56
    const val CONFIRM_ARM_MS = 3_000L

    // Screen region (1600×900) content.
    /** Matches the video panel's corner radius (TheaterConfigCore.VIDEO_CORNER_DP) so setup and story line up. */
    const val SCREEN_CORNER_DP = 24
    const val SCREEN_PADDING_DP = 56
    const val CARD_CORNER_DP = 40
    const val CARD_GAP_DP = 32
    const val CARD_PADDING_DP = 40
    const val CARD_INNER_GAP_DP = 20
    const val PANEL_CORNER_DP = 40
    const val BLOCK_CORNER_DP = 32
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
    const val COMPANION_PORTRAIT_WIDTH_DP = 180
    const val COMPANION_PORTRAIT_HEIGHT_DP = 212

    // UI-04 Genre.
    const val WON_PIP_DP = 18

    // UI-07 Settings.
    const val SETTINGS_PANEL_PADDING_DP = 16
    const val SETTINGS_ROW_PADDING_DP = 32
    const val SETTINGS_ROW_MIN_HEIGHT_DP = 104
    const val SEGMENT_HEIGHT_DP = 72

    // UI-08 Screen overlays.
    const val TITLE_CHIP_MS = 4_000L
    const val TITLE_CHIP_FADE_MS = 400

    // UI-09 Console.
    const val CONSOLE_PADDING_DP = 24
    const val CONSOLE_CORNER_DP = 24
    const val CONSOLE_GAP_DP = 20
    const val CONSOLE_AVATAR_DP = 56
    const val BACK_BUTTON_DP = 72
    const val STEP_DOT_WIDTH_DP = 40
    const val STEP_DOT_HEIGHT_DP = 8
    const val STEP_DOT_GAP_DP = 10

    // UI-10 Option card (Phase 1 shows disabled placeholders).
    const val OPTION_CARD_GAP_DP = 24
    const val OPTION_CARD_CORNER_DP = 16
    const val PROBE_CARD_HEIGHT_DP = 120
}
