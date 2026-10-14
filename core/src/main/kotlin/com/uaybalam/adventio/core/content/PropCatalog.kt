package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/** `props/catalog.json` (§6.6): nominal model height is 1.0 m with the pivot at the bottom center. */
@Serializable
data class PropCatalog(val version: Int = 1, val props: List<PropAsset>) {
    fun asset(id: String): PropAsset? = props.firstOrNull { it.id == id }
}

/** `halfWidthFrac`: the largest horizontal distance from the pivot ÷ the height, at any yaw (FR-24). */
@Serializable
data class PropAsset(
    val id: String,
    val heightDp: Float,
    val halfWidthFrac: Float,
    val file: String,
    val ph: String,
)
