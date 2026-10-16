package com.uaybalam.adventio.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt

/** Two-stop gradient for placeholder art. */
data class ArtGradient(val light: Color, val dark: Color)

/**
 * Decorative art colors for placeholder art and backdrops (UI-13). They are not theme roles: the UI itself
 * uses PicoTheme tokens. Values follow docs/ui/mockups (Setup.dc.html, Theater.dc.html, OKLCH → sRGB) and
 * the PRD's fixed colors (#101018 backdrop, #7A6FB0 companion fallback).
 */
object AdventioArt {
    val Backdrop = Color(0xFF101018) // design-style: fixed-figma-color PRD UI-08/UI-13 backdrop

    /** FR-17's loss fade goes to black. */
    val Black = Color(0xFF000000) // design-style: fixed-figma-color PRD FR-17 loss fade

    /** A fade-out mask, opaque to clear. It is drawn with DstIn, so only its alpha counts (UI-15 narration fade). */
    val FadeMask =
        listOf(
            Color(0xFF000000), // design-style: fixed-figma-color alpha mask, never visible
            Color(0x00000000), // design-style: fixed-figma-color alpha mask, never visible
        )

    /** Chips over the video (Setup.dc.html "Won" badge, rgba(15,15,20,.65)). */
    val Scrim = Color(0xA60F0F14) // design-style: fixed-figma-color docs/ui/mockups/Setup.dc.html chip scrim

    /** The logo diamond's ink (Setup.dc.html #18171b). */
    val LogoInk = Color(0xFF18171B) // design-style: fixed-figma-color docs/ui/mockups/Setup.dc.html logo letter

    val LogoStops =
        listOf(
            Color(0xFFEBBD57), // design-style: fixed-figma-color docs/ui/mockups/Setup.dc.html logo gradient
            Color(0xFF4FA6E9), // design-style: fixed-figma-color docs/ui/mockups/Setup.dc.html logo gradient
            Color(0xFFEE8545), // design-style: fixed-figma-color docs/ui/mockups/Setup.dc.html logo gradient
        )

    private val Neutral = ArtGradient(Color(0xFF55504B), Backdrop) // design-style: fixed-figma-color docs/ui/mockups card background
    private val CompanionFallback = ArtGradient(Color(0xFF7A6FB0), Backdrop) // design-style: fixed-figma-color PRD UI-13 companion placeholder

    private val genres =
        mapOf(
            "FANTASY" to ArtGradient(Color(0xFFE4B750), Color(0xFF502F08)), // design-style: fixed-figma-color Setup.dc.html genre art
            "SCIFI" to ArtGradient(Color(0xFF6BB9F8), Color(0xFF132E50)), // design-style: fixed-figma-color Setup.dc.html genre art
            "ACTION" to ArtGradient(Color(0xFFFF9858), Color(0xFF592715)), // design-style: fixed-figma-color Setup.dc.html genre art
        )

    private val companions =
        mapOf(
            "aldric" to ArtGradient(Color(0xFFE8BE62), Color(0xFF794819)), // design-style: fixed-figma-color Setup.dc.html avatar
            "rook" to ArtGradient(Color(0xFFFFA167), Color(0xFF833E2D)), // design-style: fixed-figma-color Setup.dc.html avatar
            "mara" to ArtGradient(Color(0xFF86C5FA), Color(0xFF285077)), // design-style: fixed-figma-color Setup.dc.html avatar
        )

    private val stories =
        mapOf(
            "fantasy-sunlit-grove" to ArtGradient(Color(0xFFDECC60), Color(0xFF244D26)), // design-style: fixed-figma-color Setup.dc.html still
            "fantasy-glass-wyrm" to ArtGradient(Color(0xFF87D1E8), Color(0xFF1E3A56)), // design-style: fixed-figma-color Setup.dc.html still
        )

    /**
     * A genre's gradient (UI-13): the content's accent (`genres.json`, #RRGGBB) on top when it parses; the
     * bottom stop is the mockup's dark tint for the three known genres, else the backdrop.
     */
    fun genre(id: String?, accent: String? = null): ArtGradient {
        val known = genres[id]
        val light = accent?.let(::parseAccent) ?: return known ?: Neutral
        return ArtGradient(light, known?.dark ?: Backdrop)
    }

    fun companion(id: String?): ArtGradient = companions[id] ?: CompanionFallback

    fun story(id: String?, genreId: String?, accent: String? = null): ArtGradient = stories[id] ?: genre(genreId, accent)

    private fun parseAccent(value: String): Color? = runCatching { Color(value.toColorInt()) }.getOrNull()
}
