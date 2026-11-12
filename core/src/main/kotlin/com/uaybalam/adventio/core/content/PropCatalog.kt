package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/** `props/catalog.json` (§6.6): nominal model height is 1.0 m with the pivot at the bottom center. */
@Serializable
data class PropCatalog(val version: Int = 1, val props: List<PropAsset>) {
    fun asset(id: String): PropAsset? = props.firstOrNull { it.id == id }
}

/**
 * `halfWidthFrac`: the largest horizontal distance from the pivot ÷ the height, at any yaw (FR-24). [ph] is the
 * placeholder model; a prop added in the content editor has none, only its final [file], which another prop may share.
 * [swing] is a part of the model that swings during the story moments a story picks (2026-10-22). [effect] is a
 * particle effect made in Spatial Editor that plays around the prop (2026-10-26): `assets/<effect>.bundle`, scene
 * `<effect>`, authored around a 1.0-unit-tall prop standing at the origin. [display] names the prop's screens
 * (2026-11-09, Arcology Nine's tower): per placed copy, the model's material named `<display>` is replaced by the
 * shader-graph material of the same name in `assets/<display>.bundle` (Spatial Editor, scene `<display>`), whose
 * picture zooms and whose power the run switches (DisplayMoments). Without the bundle, the model's own material stays.
 */
@Serializable
data class PropAsset(
    val id: String,
    val heightDp: Float,
    val halfWidthFrac: Float,
    val file: String,
    val ph: String? = null,
    val swing: PropSwing? = null,
    val effect: String? = null,
    val display: String? = null,
)

/**
 * A part of a prop's model that swings like a bell (2026-10-22): [part] is its node name in the model. It pivots on
 * the top centre of its own bounds and turns about the model's x axis, toward and away from the viewer at yaw 0,
 * [degrees] each way; one swing there and back takes [periodS] seconds.
 */
@Serializable
data class PropSwing(val part: String, val degrees: Float, val periodS: Float)
