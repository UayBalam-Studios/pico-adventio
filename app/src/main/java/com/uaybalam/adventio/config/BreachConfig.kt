package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

/**
 * Hold the Gate in the room (2026-11-27): its models, its beacons, its sounds' places and its HUD. Positions are in the
 * yard frame (as Gatehouse Lockdown's: the gate's floor middle at the origin, x right, y up, z back toward the player);
 * the rules are BreachConfigCore's.
 */
object BreachConfig {
    /**
     * `assets/minigame/breach.json` (tools/blender/build_breach_kit.py), which names the gate it was measured on and the
     * kit; the gate's own facts (its node names and rig) are gate.json's (GateConfig.FACTS).
     */
    const val FOLDER = GateConfig.FOLDER
    const val FACTS = "breach.json"

    /** The gate fades in and out over this long. */
    const val FADE_MS = 600L
    const val FADE_STEP_MS = 30L

    /**
     * The beacons over the damage: the reticle's glowing ring (ReticleArt) on a square facing the player, drawn additively
     * and over everything, tinted by how bad the damage is (the prototype's amber, orange and red).
     */
    val BEACON_TINTS =
        listOf(
            Color4(1f, 0.70f, 0.28f, 1f),
            Color4(1f, 0.48f, 0.16f, 1f),
            Color4(1f, 0.23f, 0.12f, 1f),
        )

    /** A beacon stands this far toward the player from the part it marks, so it's never inside it. */
    const val BEACON_TOWARD_EYE_M = 0.04f

    /** The gate's sounds (cracks, creaks, clunks, the burst) come from its middle. */
    const val GATE_VOICE_X_M = 0f
    const val GATE_VOICE_Y_M = 1.3f
    const val GATE_VOICE_Z_M = 0.1f

    // ---- the HUD: where it stands and its scale are BreachConfigCore's (HUD_X_M…, HUD_SCALE), for DBG breach_tune ----

    /** The HUD's Compose layout. */
    const val HUD_WIDTH_DP = 560
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 10
    const val HUD_BAR_HEIGHT_DP = 12
    const val HUD_METER_HEIGHT_DP = 8

    /** The hammering meter moves in steps of this share, so the HUD isn't redrawn every frame. */
    const val HUD_METER_STEP = 0.05f

    /** The integrity bar's colours by band, its track, the countdown's final seconds, and the meter by severity. */
    val HUD_GOOD = Color(0xFF9CC07D)
    val HUD_WARN = Color(0xFFE9B44C)
    val HUD_BAD = Color(0xFFE0573F)
    val HUD_TRACK = Color(0x33FFFFFF)
    val HUD_FINAL = Color(0xFFE9B44C)
    val HUD_SEVERITY = listOf(Color(0xFFFFB347), Color(0xFFFF7A2A), Color(0xFFFF3B1F))

    /** A status line stays this long on the game's clock (it holds through a pause): shown once, never flashing (PRD SP-09). */
    const val NOTICE_S = 2.4f

    /** The start's line, when it says what a TIME companion bought (2026-11-28), stays this long, the same way. */
    const val BONUS_NOTICE_S = 4f

    /**
     * While the run waits in BREACH behind a passing block (the room still opening, the models still loading), the breach
     * waits this long, then the story goes on without it, as the gate does (GateConfig.READY_WAIT_MS).
     */
    const val READY_WAIT_MS = 60_000L

    /** A press on a part already started the hammer: a tap this soon after it is the same pinch. */
    const val TAP_AFTER_PRESS_MS = 700L
}
