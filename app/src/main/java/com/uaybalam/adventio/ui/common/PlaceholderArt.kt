package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.ui.theme.ArtGradient

/** Gradient with a centered monogram, used wherever final art is missing (UI-13). */
@Composable
fun PlaceholderArt(
    monogram: String,
    gradient: ArtGradient,
    modifier: Modifier = Modifier,
    monogramStyle: TextStyle = PicoTheme.typography.displayLarge,
) {
    Box(
        modifier = modifier.background(Brush.verticalGradient(listOf(gradient.light, gradient.dark))),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = monogram, color = PicoTheme.colorScheme.labelPrimary, style = monogramStyle)
    }
}
