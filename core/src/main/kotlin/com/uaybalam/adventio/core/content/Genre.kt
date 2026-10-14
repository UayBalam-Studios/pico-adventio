package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/** A genre (§6.2). `style` is the shot-brief prefix; `accent` (#RRGGBB) colors placeholder art only. */
@Serializable
data class Genre(
    val id: String,
    val name: String,
    val tagline: String,
    val style: String,
    val accent: String,
    val order: Int,
)

@Serializable
data class GenresFile(val version: Int = 1, val genres: List<Genre>)
