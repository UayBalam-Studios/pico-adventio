package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

/**
 * The ballista mini-game in the room (2026-11-23): its model, the procedural parts around it and its HUD. Positions are in
 * the range frame (BallistaConfigCore: x right, y up, z back toward the player; the hinge's floor point at the origin).
 */
object BallistaConfig {
    /**
     * `assets/minigame/ballista.glb` and `ballista.json` (tools/blender/build_ballista.py), its bolt and their rack,
     * `bolt.glb` and `bolt_rack.glb` (tools/blender/build_bolts.py), and its trigger lever, `trigger.glb`
     * (tools/blender/build_trigger.py). The rack's place and size, the targets' sizes and the trigger's pull are
     * BallistaConfigCore's, which BallistaFilesTest checks.
     */
    const val FOLDER = "minigame"
    const val MODEL = "ballista"
    const val BOLT_MODEL = "bolt"
    const val RACK_MODEL = "bolt_rack"
    const val TRIGGER_MODEL = "trigger"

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


    // ---- the aim guide, once it can fire: dots along the flight out to Rukul's range, and a glowing ring there ----

    /** Each dot looks this many degrees across from the player's eyes, near or far, so the far ones stay visible. */
    const val GUIDE_DOT_DEG = 0.45f
    val GUIDE_COLOR = Color4(1f, 0.82f, 0.45f, 1f)
    const val GUIDE_OPACITY = 0.75f

    /**
     * The reticle, the ring of his head's hit zone (AimRing): the web mockup's glowing ring (ReticleArt), on a square
     * that turns to face the player. Its gradient runs from the middle (0) to the square's edge (1) through these stops
     * and colours (0xAARRGGBB, the alpha the glow): clear inside, a bright ring, an orange halo fading out. Painted over
     * black and drawn additively, times RETICLE_TINT (the mockup's #ffe2a0).
     */
    const val RETICLE_TEXTURE_PX = 256
    val RETICLE_STOPS = floatArrayOf(0f, 0.56f, 0.714f, 0.802f, 1f)
    val RETICLE_COLORS = intArrayOf(0x00FFDC8C, 0x00FFDC8C, 0xF2FFDC8C.toInt(), 0x80FFBE5A.toInt(), 0x00FF963C)
    val RETICLE_TINT = Color4(1f, 0.886f, 0.627f, 1f)

    /** The bright ring stands at this share of the square's half-width; it's drawn at the hit zone's radius. */
    const val RETICLE_RING_SHARE = 0.714f

    /**
     * The path's dots stop at the ring: none that look within this many of its radii from its middle, so it stays open to
     * see him through, and coming to it they shrink away over RETICLE_EDGE_FADE of its radius (they flow toward it,
     * BallistaConfigCore.AIM_GUIDE_FLOW_HZ).
     */
    const val RETICLE_CLEAR = 1f
    const val RETICLE_EDGE_FADE = 0.6f

    /** DBG `minigame_spheres`: his hit spheres, drawn see-through where the game has them. */
    val DEBUG_HEAD_COLOR = Color4(1f, 0.35f, 0.2f, 1f)
    val DEBUG_CHEST_COLOR = Color4(0.3f, 0.6f, 1f, 1f)
    const val DEBUG_SPHERE_OPACITY = 0.35f

    // ---- Rukul's fireball as Spatial Editor particles (2026-11-24) ----

    /**
     * `assets/minigame/fireball.bundle` (Git LFS, packed from the Editor project's scenes of these names): FIREBALL_SCENE,
     * the ball and its world-space trail, made around its origin moving along +z, and FIREBALL_BURST_SCENE, the bloom
     * where a fireball ends, a cone along +z. FIREBALL_POOL copies of the ball (at most that many fireballs show as
     * particles at once; more fall back to the spheres), each lingering FIREBALL_LINGER_MS after its fireball ends while
     * its trail burns out. The burst emits for BURST_EMIT_MS: a burst made with isEmitting alone.
     */
    const val FIREBALL_BUNDLE = "fireball"
    const val FIREBALL_SCENE = "fireball"
    const val FIREBALL_BURST_SCENE = "fireball_burst"
    const val FIREBALL_POOL = 2
    const val FIREBALL_LINGER_MS = 1200L
    const val BURST_EMIT_MS = 120L

    // ---- without the bundle, Rukul's fireball is an additive core in an additive shell ----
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
