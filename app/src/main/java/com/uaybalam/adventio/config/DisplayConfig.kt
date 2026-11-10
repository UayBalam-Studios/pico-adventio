package com.uaybalam.adventio.config

/**
 * Prop displays in the app (2026-11-09: Nine's eye on Arcology Nine's tower; the timing is DisplayConfigCore's). The
 * parameter names and the material's path must match the Spatial Editor scene the bundle was packed from
 * (editor-asset/src/main/res3d/SpatialPackContent/Sources/Scenes/<display>.usda): a plane whose material carries the
 * shader graph, with the inputs uv_scale, power and glow.
 */
object DisplayConfig {
    /** The power's fade and flicker, and the zoom's ticker when it runs, step every FRAME_MS. */
    const val FRAME_MS = 16L

    /**
     * True: the zoom is a looping PICO tween of the material's uv_scale (bindMaterial), paused and resumed with the
     * run. False, or when a tween won't play: the app sets uv_scale itself every FRAME_MS (DisplayControl.zoom).
     */
    const val ZOOM_TWEEN = true

    const val PARAM_UV_SCALE = "uv_scale"
    const val PARAM_POWER = "power"
    const val PARAM_GLOW = "glow"
    val PARAMS = listOf(PARAM_UV_SCALE, PARAM_POWER, PARAM_GLOW)

    /** The eye's glow: its emission's strength at full power (the shader's tint pushes it a little toward blue). */
    const val GLOW = 0.85f

    /**
     * The screens' halos (2026-11-10): the model's material `<display>_glow`, blended additively round each screen (and
     * in the room drawn over the ledges and pilasters that stand out in front of it), its light HALO times the GLB's
     * emissive (GLOW_COLOR in tools/blender/build_a9_tower.py). The power moves its alpha, so it dims and flickers with
     * the screens.
     */
    const val GLOW_SUFFIX = "_glow"
    const val HALO = 1.0f

    /** The shader-graph material in `<display>.bundle`: scene `<display>`, the plane `<display>`, its material. */
    fun materialPath(display: String): String = "$display/Root/$display/DefaultMaterial"
}
