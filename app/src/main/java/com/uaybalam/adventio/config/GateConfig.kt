package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

/**
 * Gatehouse Lockdown in the room (2026-11-25): its models, the beacons over the part to use next, its sounds' places and
 * its HUD. Positions are in the yard frame (GateConfigCore: the gate's floor middle at the origin, x right, y up, z back
 * toward the player); the rules are GateConfigCore's.
 */
object GateConfig {
    /**
     * `assets/minigame/gate.json` (tools/blender/build_gate.py), which names the models it was built with: `gate.glb`,
     * `windlass.glb` and `gate_keys.glb`.
     */
    const val FOLDER = "minigame"
    const val FACTS = "gate.json"

    /** The gate, the windlass and the keys fade in and out together over this long. */
    const val FADE_MS = 600L
    const val FADE_STEP_MS = 30L

    /**
     * The beacon over the part to use next: the reticle's glowing ring (ReticleArt) on a square facing the player, drawn
     * additively and over everything (no depth test, as in the prototype), tinted ember.
     */
    val BEACON_TINT = Color4(1f, 0.6f, 0.28f, 1f)

    /** The sounds' places: the lock side of the gate (most of its iron), the crank, and the windlass's drum. */
    const val GATE_VOICE_X_M = 0.05f
    const val GATE_VOICE_Y_M = 1.0f
    const val GATE_VOICE_Z_M = 0.15f

    // ---- the HUD: an attachment panel low on the player's right, turned toward them, clear of the floor bolts ----
    const val HUD_X_M = 0.6f
    const val HUD_Y_M = 1.2f
    const val HUD_Z_M = 1.55f

    /** The HUD's panel entity's scale (a room panel comes out about 1 mm a dp, BallistaConfig.HUD_SCALE). */
    const val HUD_SCALE = 1f

    /** The HUD's Compose layout. */
    const val HUD_WIDTH_DP = 500
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 10
    const val HUD_STEP_GAP_DP = 6
    const val HUD_MARK_DP = 26
    const val HUD_METER_HEIGHT_DP = 8

    /** A spin step's meter moves in steps of this share, so the HUD isn't redrawn every frame while it turns. */
    const val HUD_METER_STEP = 0.02f

    /** The HUD's colours: a step done, the step to do, one still to come, the meter, the countdown's warning. */
    val HUD_DONE = Color(0xFF8FD18B)
    val HUD_ACTIVE = Color(0xFFFFC060)
    val HUD_TODO = Color(0x66FFFFFF)
    val HUD_METER_FILL = Color(0xFFFFC060)
    val HUD_METER_TRACK = Color(0x33FFFFFF)
    val HUD_HURRY = Color(0xFFFF6A4D)

    /** A notice (a wrong key, a part not yet) stays this long on the game's clock (it holds through a pause): shown once, never flashing (PRD SP-09). */
    const val NOTICE_S = 1.8f

    /**
     * While the run waits in GATE behind a passing block (the room still opening, the models still loading), the gate waits
     * this long, then the story goes on without it. The emulator in the background loaded the models in 37 s (F143).
     */
    const val READY_WAIT_MS = 60_000L

    /** A press on a part already did what a tap would: a tap this soon after it is the same pinch. */
    const val TAP_AFTER_PRESS_MS = 700L

    /** `gate_tick` logs once per turn, not every click. */
    const val TICK_LOG_EVERY = 12
}
