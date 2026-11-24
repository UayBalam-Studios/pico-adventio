package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

/**
 * The ballista mini-game in the room (2026-11-23): its model, the procedural parts around it and its HUD. Positions are in
 * the range frame (BallistaConfigCore: x right, y up, z back toward the player; the hinge's floor point at the origin).
 */
object BallistaConfig {
    /**
     * `assets/minigame/ballista.glb` and `ballista.json` (tools/blender/build_ballista.py), and its bolt and their rack,
     * `bolt.glb` and `bolt_rack.glb` (tools/blender/build_bolts.py). The rack's place and size and the targets' sizes are
     * BallistaConfigCore's, which BallistaFilesTest checks.
     */
    const val FOLDER = "minigame"
    const val MODEL = "ballista"
    const val BOLT_MODEL = "bolt"
    const val RACK_MODEL = "bolt_rack"

    /** The whole ballista fades in and out over this long. */
    const val FADE_MS = 450L
    const val FADE_STEP_MS = 30L

    /** The drum turns this many times per turn of the windlass. */
    const val DRUM_RATIO = 1f

    /** The rear support stretches between these shares of its height (the pitch limits keep it within 0.55 to 1.3). */
    const val SUPPORT_MIN_STRETCH = 0.3f
    const val SUPPORT_MAX_STRETCH = 2f

    // ---- the string, from each arm tip to the nock ----
    const val STRING_THICKNESS_M = 0.012f
    val STRING_COLOR = Color4(0.78f, 0.68f, 0.5f, 1f)

    /** Copies of the bolt drawn in flight: at most this many fly at once (the newest are drawn first). */
    const val BOLTS_IN_FLIGHT = 4

    /** The trigger lever on the stock's right side (its size and target: BallistaConfigCore.TRIGGER_*). */
    val TRIGGER_COLOR = Color4(0.55f, 0.56f, 0.6f, 1f)

    // ---- the aim guide: dots along the first part of the flight, once it can fire ----
    const val GUIDE_DOT_M = 0.022f
    val GUIDE_COLOR = Color4(1f, 0.82f, 0.45f, 1f)
    const val GUIDE_OPACITY = 0.75f

    // ---- Rukul's fireball: an additive core in an additive shell ----
    const val FIREBALL_CORE_M = 0.13f
    const val FIREBALL_SHELL_M = 0.24f
    val FIREBALL_CORE_COLOR = Color4(1f, 0.78f, 0.35f, 1f)
    val FIREBALL_SHELL_COLOR = Color4(1f, 0.32f, 0.06f, 1f)
    const val FIREBALL_SHELL_OPACITY = 0.55f
    const val FIREBALL_PULSE = 0.12f
    const val FIREBALL_PULSE_HZ = 2.5f

    // ---- a hit's flash: it swells and fades ----
    const val SPARK_START_M = 0.06f
    const val SPARK_END_M = 0.42f
    const val SPARK_MS = 350L
    val SPARK_HEAD_COLOR = Color4(1f, 0.92f, 0.6f, 1f)
    val SPARK_CHEST_COLOR = Color4(0.7f, 0.8f, 1f, 1f)
    const val SPARKS = 3

    // ---- the HUD: an attachment panel beside the ballista, turned toward the player ----
    const val HUD_X_M = -0.6f
    const val HUD_Y_M = 1.2f
    const val HUD_Z_M = 0.85f
    const val HUD_YAW_DEG = 34f

    /**
     * The HUD panel entity's scale. In the room a panel comes out about 1 mm a dp (the 400 dp HUD about 0.4 m wide, on the
     * emulator): F122's tiny spike panel was a small Compose layout, not a small scale.
     */
    const val HUD_SCALE = 1f

    /** The HUD's Compose layout. */
    const val HUD_WIDTH_DP = 520
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 12
    const val HUD_PIP_DP = 16

    /** A fireball's burst tints the HUD with this while it flares (MinigameConfig.HUD_FLARE_MS). */
    val HUD_FLARE = Color(0x66FF5A1F)

    /** His fireballs on the HUD: one pip each, burnt or not. */
    val HUD_PIP_BURNT = Color(0xFFFF7A2A)
    val HUD_PIP_LEFT = Color(0x40FFFFFF)

    /** The HUD's panel entity appears once the SpatialView has made it; it's looked for this often, this many times. */
    const val HUD_POLL_MS = 100L
    const val HUD_POLLS = 40
}
