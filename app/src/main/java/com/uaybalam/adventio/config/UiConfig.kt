package com.uaybalam.adventio.config

/**
 * UI sizes in dp (UI-01–UI-10, SP-08) and interaction timings, taken from docs/ui/mockups at each region's scale
 * and rounded to whole dp: × 1.43 on the screen region (1120×630 design px → 1600×900 dp) and × 1.6 on the console
 * (1000 px → 1600 dp). The comments give the mockups' px. The PRD's lobby-window card sizes (UI-02–UI-05) were for
 * a 1440×900 window and are not used by the one-window design; the console follows the mockups' sizes rather than
 * UI-09's (the human's decision, 2026-10-19).
 */
object UiConfig {
    const val MIN_TARGET_DP = 56
    const val CONFIRM_ARM_MS = 3_000L

    // Screen region (1600×900) content, × 1.43.
    /** The mockups' 30 px screen; matches the video panel's corner radius (TheaterConfigCore.VIDEO_CORNER_DP) so setup and story line up. */
    const val SCREEN_CORNER_DP = 43

    /** Genre and Story screens (40 px). */
    const val SCREEN_PADDING_DP = 57

    /** Companion and Settings screens (34 px 36 px). */
    const val PANEL_SCREEN_PADDING_V_DP = 49
    const val PANEL_SCREEN_PADDING_H_DP = 51

    /** Genre cards (32 px). */
    const val CARD_CORNER_DP = 46

    /** Story cards (30 px). */
    const val STORY_CARD_CORNER_DP = 43

    /** Between cards and panels (24 px); the Story screen's two cards (26 px). */
    const val CARD_GAP_DP = 34
    const val STORY_CARD_GAP_DP = 37
    const val CARD_PADDING_DP = 40

    /** Inside cards and panels (16 px). */
    const val CARD_INNER_GAP_DP = 23

    /** Settings panels (28 px). */
    const val PANEL_CORNER_DP = 40

    /** The companion's ability block (22 px); the Settings rows' hover shape uses it too. */
    const val BLOCK_CORNER_DP = 31
    const val BLOCK_PADDING_DP = 28
    const val CHIP_PADDING_H_DP = 20
    const val CHIP_PADDING_V_DP = 8
    const val CHIP_GAP_DP = 12
    const val OVERLAY_CHIP_MARGIN_DP = 28

    // UI-01 Title (on the screen region).
    const val LOGO_DP = 156
    const val LOGO_DIAMOND_INSET_DP = 24
    const val LOGO_CORNER_DP = 28
    const val TITLE_GAP_DP = 36

    // UI-05 Story cards: the story's difficulty pips (the removed UI-02 Difficulty screen's, 2026-10-20).
    const val DIFFICULTY_PIP_DP = 22
    const val DIFFICULTY_PIP_GAP_DP = 12
    const val DIFFICULTY_PIP_CORNER_DP = 6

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

    /** Rows (24 px sides, 78 px tall). */
    const val SETTINGS_ROW_PADDING_DP = 34
    const val SETTINGS_ROW_MIN_HEIGHT_DP = 111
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

    // UI-09 Console, × 1.6.
    /** The mockups' 28 px 36 px 30 px padding and 40 px corners. */
    const val CONSOLE_PADDING_TOP_DP = 45
    const val CONSOLE_PADDING_H_DP = 58
    const val CONSOLE_PADDING_BOTTOM_DP = 48
    const val CONSOLE_CORNER_DP = 64

    /** The genre themes' console corners (Theater.dc.html panelRadius 26, 6 and 6 px), named `<UiTheme>_CONSOLE_CORNER_DP`. */
    const val FANTASY_CONSOLE_CORNER_DP = 42
    const val SCIFI_CONSOLE_CORNER_DP = 10
    const val ACTION_CONSOLE_CORNER_DP = 10

    /** Between the console's rows (18 px). */
    const val CONSOLE_GAP_DP = 29

    /**
     * A genre theme's console decorations float this far in front of the console (2026-10-23): the console's glass
     * is drawn in front of anything level with it, which hid the part of a decoration over the panel.
     */
    const val ORNAMENT_Z_DP = 2

    /** How far past the console its decorations' layer reaches; the fantasy diamond rises the furthest (24 dp). */
    const val ORNAMENT_MARGIN_DP = 32

    /** The Title's buttons: 76 px tall, 16 px apart; the play icon 18 px, 10 px from its label. */
    const val TITLE_BUTTON_HEIGHT_DP = 122
    const val TITLE_BUTTON_GAP_DP = 26
    const val ACTION_ICON_DP = 29
    const val ACTION_ICON_GAP_DP = 16

    /** The setup step bar: 20 px gaps, a 64 px back button with a 22 px icon, the 72 px main action. */
    const val STEP_ROW_GAP_DP = 32
    const val BACK_BUTTON_DP = 102
    const val BACK_ICON_DP = 35
    const val STEP_BUTTON_HEIGHT_DP = 115

    /** Step dots 30×6 px, 8 px apart; the story's scene dots 34×6 px, 6 px apart. */
    const val STEP_DOT_WIDTH_DP = 48
    const val STEP_DOT_HEIGHT_DP = 10
    const val STEP_DOT_GAP_DP = 13
    const val SCENE_DOT_WIDTH_DP = 54
    const val SCENE_DOT_GAP_DP = 10

    /** Continue, the results' routes and the pause menu (64 px); the narrowest one, so short labels keep a pill. */
    const val ACTION_BUTTON_HEIGHT_DP = 102
    const val ACTION_BUTTON_MIN_WIDTH_DP = 240

    /** The results' routes are 14 px apart. */
    const val RESULT_BUTTON_GAP_DP = 22

    /** Story header: 16 px gaps; a 56 px avatar, ability chip and Hard chip; a 60 px pause button with a 20 px icon. */
    const val STORY_HEADER_GAP_DP = 26
    const val CONSOLE_AVATAR_DP = 90
    const val ABILITY_CHIP_HEIGHT_DP = 90
    const val PAUSE_BUTTON_DP = 96
    const val PAUSE_ICON_DP = 32

    /** The Hard countdown ring (34 px) and its chip's sides (20 px). */
    const val TIMER_RING_DP = 54
    const val COUNTDOWN_PADDING_H_DP = 32
    const val CHARGE_PIP_DP = 19
    const val CHARGE_PIP_GAP_DP = 10

    /** Between the story's rows (18 px). */
    const val STORY_ROW_GAP_DP = 29

    /** Gaps inside a row: the hint, the losing note, the countdown, the ability line (10–12 px). */
    const val CONSOLE_INLINE_GAP_DP = 19

    /** The "Hint" pill: 6 px 12 px padding, a 14 px icon 6 px from its label. */
    const val HINT_CHIP_PADDING_V_DP = 10
    const val HINT_CHIP_PADDING_H_DP = 19
    const val HINT_ICON_DP = 22
    const val HINT_ICON_GAP_DP = 10

    /** The losing note's warning icon (18 px). */
    const val CONSOLE_NOTE_ICON_DP = 29

    /** How tall the fade at the foot of the narration block is while more text follows (UI-15). */
    const val NARRATION_FADE_DP = 64
    const val NOTE_ICON_DP = 24
    const val TINT_ALPHA = 0.25f

    // UI-10 Option card, × 1.6.
    /** 140 px tall, 20 px apart, 22 px 24 px padding, 28 px corners. */
    const val OPTION_CARD_GAP_DP = 32
    const val OPTION_CARD_CORNER_DP = 45

    /** The minimum at 100% Text size; divided by the Text size, so larger text hugs the cards (UI-15). */
    const val OPTION_CARD_HEIGHT_DP = 224
    const val OPTION_CARD_PADDING_V_DP = 35
    const val OPTION_CARD_PADDING_H_DP = 38

    /** REVEAL's "Danger" pill: 6 px 14 px padding, a 16 px icon 8 px from its label. */
    const val DANGER_PADDING_V_DP = 10
    const val DANGER_PADDING_H_DP = 22
    const val DANGER_ICON_DP = 26
    const val DANGER_GAP_DP = 13

    /** The back face's 26 px icon, 10 px from its title. */
    const val FACE_ICON_DP = 42
    const val FACE_GAP_DP = 16
    const val OPTION_DIMMED_ALPHA = 0.4f
    const val OPTION_MARK_BORDER_DP = 3
    const val FLIP_CAMERA_DISTANCE = 16f

    // UI-11 Pause menu (over the console, as in the mockups; 26 px gaps).
    const val PAUSE_MENU_GAP_DP = 42
    const val PAUSE_MENU_MIN_HEIGHT_DP = 448

    // UI-13 Placeholder art: the genre glyph behind the monogram.
    const val GLYPH_ALPHA = 0.25f
    const val GLYPH_FRACTION = 0.6f
}
