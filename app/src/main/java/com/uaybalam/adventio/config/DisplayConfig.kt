package com.uaybalam.adventio.config

/**
 * Prop displays in the app (2026-11-09: Nine's eye on Arcology Nine's tower; the timing is DisplayConfigCore's). The
 * parameter names and the material's path must match the Spatial Editor scene the bundle was packed from
 * (editor-asset/src/main/res3d/SpatialPackContent/Sources/Scenes/<display>.usda): a plane whose material carries the
 * shader graph, with the inputs uv_scale, power, glow and lift. Since 2026-11-10 the whole screen is emission: a black,
 * fully metallic surface (no light falls on it, nothing reflects in it) showing the picture times [GLOW], its dark parts
 * glowing a dim blue ([LIFT]); at power 0 only the dark "off" remains. PICO tone-maps it all the same (docs/PROGRESS.md,
 * F84: the material's applyToneMapping = 0 has no effect), so the picture needs a [GLOW] well above 1 to stand out.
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
    const val PARAM_LIFT = "lift"
    val PARAMS = listOf(PARAM_UV_SCALE, PARAM_POWER, PARAM_GLOW, PARAM_LIFT)

    /**
     * The picture's brightness at full power (the shader's tint pushes it a little toward blue). Through PICO's tone
     * curve, 3 makes the screens brighter than the tower round them, their bright parts burning toward white like a lit
     * screen. It was 0.85 on a lit surface, where the eye looked printed rather than lit (the human, 2026-11-10).
     */
    const val GLOW = 3.0f

    /** The dim blue glow of the picture's dark parts at full power (times the shader's lift colour), so no part is black. */
    const val LIFT = 1.5f

    /**
     * The screens' halos (2026-11-10): the model's material `<display>_glow`, blended additively round each screen, its
     * light HALO times the GLB's emissive (GLOW_COLOR in tools/blender/build_a9_tower.py). The power moves its alpha, so
     * it dims and flickers with the screens.
     */
    const val GLOW_SUFFIX = "_glow"
    const val HALO = 1.0f

    /**
     * The halo's shader graph (2026-11-18), which takes the place of the model's halo material: the bundle's material
     * `<display>_glow`, on a hidden plane of its own in the display's scene. Its vertex stage moves every vertex
     * [HALO_BIAS] toward the eye in the model's space (the camera's position less the vertex's, normalized), so each eye
     * still sees every point where it was, only nearer. That lets the halo keep the depth test: it passes over the
     * ledges, pilasters and ribs that stand 1-1.5 cm out in front of it round each screen (F82), nearer than [HALO_BIAS]
     * along every ray but grazing ones, while furniture, people and anything else further in front hide it (F112). Its
     * light is the [GLOW_PARAM_COLOR] input, its falloff runs along the ring's v as the GLB's alpha texture does
     * (glow_profile in the build), and [PARAM_POWER] is its alpha.
     */
    const val GLOW_PARAM_COLOR = "color"
    const val GLOW_PARAM_BIAS = "bias"
    val GLOW_PARAMS = listOf(GLOW_PARAM_COLOR, GLOW_PARAM_BIAS, PARAM_POWER)

    /** In model units (1.0 is the prop's height): 10.8 cm on the room's 3.6 m tower, 4.3 cm around the window. */
    const val HALO_BIAS = 0.03f

    /** The shader-graph material in `<display>.bundle`: scene `<display>`, the plane `<display>`, its material. */
    fun materialPath(display: String): String = "$display/Root/$display/DefaultMaterial"

    /** The halo's shader graph in the same bundle: scene `<display>`, the plane `<display>_glow`, its material. */
    fun glowMaterialPath(display: String): String = "$display/Root/$display$GLOW_SUFFIX/DefaultMaterial"
}
