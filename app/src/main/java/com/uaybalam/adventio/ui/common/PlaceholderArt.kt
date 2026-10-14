package com.uaybalam.adventio.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.ArtGradient

/**
 * Gradient with a centered monogram, used wherever final art is missing (UI-13). Genre art also shows the
 * genre's glyph behind the monogram at 25% opacity.
 */
@Composable
fun PlaceholderArt(
    monogram: String,
    gradient: ArtGradient,
    modifier: Modifier = Modifier,
    monogramStyle: TextStyle = PicoTheme.typography.displayLarge,
    @DrawableRes glyph: Int? = null,
) {
    Box(
        modifier = modifier.background(Brush.verticalGradient(listOf(gradient.light, gradient.dark))),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph != null) {
            Icon(
                painter = painterResource(glyph),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(UiConfig.GLYPH_FRACTION).alpha(UiConfig.GLYPH_ALPHA),
                tint = PicoTheme.colorScheme.labelPrimary,
            )
        }
        Text(text = monogram, color = PicoTheme.colorScheme.labelPrimary, style = monogramStyle)
    }
}

/** The UI-13 glyph of a genre: crown, planet or bolt; null for an unknown genre. */
@DrawableRes
fun genreGlyph(genreId: String?): Int? =
    when (genreId) {
        GENRE_FANTASY -> R.drawable.ic_genre_fantasy
        GENRE_SCIFI -> R.drawable.ic_genre_scifi
        GENRE_ACTION -> R.drawable.ic_genre_action
        else -> null
    }

private const val GENRE_FANTASY = "FANTASY"
private const val GENRE_SCIFI = "SCIFI"
private const val GENRE_ACTION = "ACTION"
