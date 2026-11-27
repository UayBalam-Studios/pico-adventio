package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/**
 * A genre (§6.2). `style` is the shot-brief prefix; `accent` (#RRGGBB) colors placeholder art only.
 *
 * A [hidden] genre (the human's request, 2026-11-27) stays in the files and passes validation, but the app leaves it out
 * with all its stories ([ContentBundle.shown]), so the lobby never offers it. The content editor's Lobby tab sets it.
 */
@Serializable
data class Genre(
    val id: String,
    val name: String,
    val tagline: String,
    val style: String,
    val accent: String,
    val order: Int,
    val hidden: Boolean = false,
)

@Serializable
data class GenresFile(val version: Int = 1, val genres: List<Genre>)
