package com.uaybalam.adventio.config

import com.pico.spatial.core.math.Color4

/** A story's creature in the room (2026-10-29): Rukul's moves between his clips. Where he stands is CreatureConfigCore's. */
object CreatureConfig {
    /** `assets/creatures/<model>.glb` and `<model>.json`. */
    const val FOLDER = "creatures"

    /**
     * The fire breath's particle effect (2026-10-30): `<model><FIRE_EFFECT>.bundle` in FOLDER, packed from Spatial
     * Editor, whose scene of the same name shoots its particles along +z from its origin. Optional: without it the
     * flame baked into the model burns alone.
     */
    const val FIRE_EFFECT = "_fire"
    const val BUNDLE = ".bundle"

    /**
     * The flame baked into the model (CreatureConfigCore.FIRE_MATERIAL_PREFIX): while the Editor layer is loaded it
     * carries the whole breath (2026-11-24), and those materials are hidden in place, additive and metallic with base and
     * emission at BAKED_FIRE_CLEAR, so they draw nothing until DBG `creature_fire_baked on` puts their colours back.
     */
    val BAKED_FIRE_CLEAR = Color4(0f, 0f, 0f, 0f)

    /** Gliding in from his loop to breathe fire beside the user (a losing pick's DANGER; nothing rescues it since 2026-11-28). */
    const val APPROACH_S = 1.3f
    const val RETURN_S = 1.5f

    /** The crossfade into the fire breath, from it into the hover, and from the fall into lying down. */
    const val BREATH_FADE_S = 0.25f
    const val HOVER_FADE_S = 0.4f
    const val DOWN_FADE_S = 0.2f

    /** The crossfade between two clips played in place (into the glide, a hover from a perch). */
    const val CLIP_FADE_S = 0.3f

    /** He fades in each time he appears in the room, as the room's props do (TheaterConfig.PROP_FADE_MS), a step a frame. */
    const val APPEAR_FADE_MS = TheaterConfig.PROP_FADE_MS
    const val APPEAR_STEP_MS = 16L

    /** How often a sequence checks whether its clip or move has finished. */
    const val POLL_MS = 100L

    /** How often the fire breath checks its clip's time to turn the fire effect's particles on and off. */
    const val FIRE_POLL_MS = 50L

    /** How long past its length a clip or move may run before its sequence stops waiting for it. */
    const val END_GRACE_MS = 500L
}
