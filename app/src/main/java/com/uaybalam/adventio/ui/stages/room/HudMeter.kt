package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * A room HUD's meter: a rounded track filled to [progress] (0 to 1) in [fill]. Gatehouse Lockdown's turning steps use it,
 * and Hold the Gate's integrity bar and hammering meter (2026-11-27).
 */
@Composable
fun HudMeter(
    progress: Float,
    fill: Color,
    track: Color,
    heightDp: Int,
) {
    Box(modifier = Modifier.fillMaxWidth().height(heightDp.dp).clip(CircleShape).background(track)) {
        Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(heightDp.dp).background(fill))
    }
}
