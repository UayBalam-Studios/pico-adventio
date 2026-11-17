package com.uaybalam.adventio.ui.windows.theater.book

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.data.art.BitmapCache
import com.uaybalam.adventio.ecs.book.BookPageLayers
import com.uaybalam.adventio.ecs.book.BookPanels
import com.uaybalam.adventio.ui.theme.AdventioReading
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.windows.theater.TheaterEvent
import com.uaybalam.adventio.ui.windows.theater.TheaterUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * One of the book's page panels (2026-11-16), attached to its half of the 3D book (BookRenderer). It shows its side's
 * live page, recording it into [layers] as it draws so a page turn can capture it. While a turn prepares it also
 * composes the incoming page, recorded but never drawn, and without input (LocalBookInput). Under Reduce motion the
 * pages crossfade (D-23). Nothing shows while the book is closed, lying or away.
 */
@Composable
fun BookPanel(
    side: PageSide,
    panels: StateFlow<BookPanels>,
    layers: BookPageLayers,
    theater: StateFlow<TheaterUiState>,
    bitmaps: BitmapCache,
    onEvent: (TheaterEvent) -> Unit,
) {
    val current by panels.collectAsStateWithLifecycle()
    val state by theater.collectAsStateWithLifecycle()
    val graphics = LocalGraphicsContext.current
    val live = remember(graphics) { graphics.createGraphicsLayer() }
    val staged = remember(graphics) { graphics.createGraphicsLayer() }
    DisposableEffect(layers, side, live, staged) {
        layers.register(side, live, staged)
        onDispose {
            layers.unregister(side)
            graphics.releaseGraphicsLayer(live)
            graphics.releaseGraphicsLayer(staged)
        }
    }
    val livePage = current.page(side)
    val stagedPage = current.staged(side)
    SideEffect { if (livePage == null) layers.onLiveDrawn(side, null) }
    val crossfadeMs = BookConfigCore.CROSSFADE_MS.toInt()
    AdventioTheme {
        AdventioReading(textScale = state.settings.textScale, reduceMotion = state.settings.reduceMotion, bitmaps = bitmaps) {
            Box(modifier = Modifier.size((BookConfigCore.PAGE_W_DP * TheaterConfig.SCALE).dp, (BookConfigCore.PAGE_H_DP * TheaterConfig.SCALE).dp)) {
                if (stagedPage != null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    staged.record { this@drawWithContent.drawContent() }
                                    layers.onStagedDrawn(side, stagedPage)
                                },
                    ) {
                        CompositionLocalProvider(LocalBookInput provides false) { BookPageContent(stagedPage, state, onEvent) }
                    }
                }
                if (livePage != null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    live.record { this@drawWithContent.drawContent() }
                                    drawLayer(live)
                                    layers.onLiveDrawn(side, livePage)
                                },
                    ) {
                        Crossfade(targetState = livePage, animationSpec = if (current.fade) tween(crossfadeMs) else snap(), label = "book_page") { page ->
                            BookPageContent(page, state, onEvent)
                        }
                    }
                }
            }
        }
    }
}
