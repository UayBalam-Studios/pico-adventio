package com.uaybalam.adventio.ui.windows.theater

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.layout.DepthAlignment
import com.pico.spatial.ui.foundation.layout.alignDepth
import com.pico.spatial.ui.foundation.layout.requiredDepth
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.ecs.book.BOOK_PAGE_LEFT
import com.uaybalam.adventio.ecs.book.BOOK_PAGE_RIGHT
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AdventioApp
import com.uaybalam.adventio.ui.common.LocalBitmapCache
import com.uaybalam.adventio.ui.theme.AdventioGenreTheme
import com.uaybalam.adventio.ui.theme.AdventioReading
import com.uaybalam.adventio.ui.windows.theater.book.BookPanel
import com.uaybalam.adventio.ui.windows.theater.book.PageSide
import java.util.Locale

/**
 * The theater window (one-window design): a full-window SpatialView behind (video panel and props), the
 * screen region and the console in front (SP-03). [modifier] carries the window scope's `windowConstraints`,
 * which fixes the window size (`ContentSize`); the wings stay transparent. Text size and Reduce motion
 * apply to everything in it (UI-15, D-23), and the UI theme on screen to the screen region and the console
 * (2026-10-23: the lobby's on the setup screens, the story's genre's in story mode). The Screen size setting places the
 * screen and the console in the window (TheaterLayout, 2026-11-07); the window keeps its size.
 */
@Composable
fun AdventioWindow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as AdventioApp).container }
    val viewModel = container.theaterViewModel
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val session = remember { TheaterSession(container, scope) }
    val overlay by session.overlay.collectAsStateWithLifecycle()

    DisposableEffect(session) {
        viewModel.attach(session)
        onDispose {
            // A configuration change recreates the window and keeps the run; anything else is a close.
            if (context.findActivity()?.isChangingConfigurations != true) viewModel.onWindowClosed(session)
            viewModel.detach(session)
            session.dispose()
        }
    }
    // PICO opens a Stage through a window's navigator, so the window lends its own to the room Stage's door.
    val navigator = LocalSpatialNavigator.current
    DisposableEffect(navigator) {
        viewModel.attachStageDoor(navigator)
        onDispose { viewModel.detachStageDoor(navigator) }
    }
    WindowLifecycleEffect(onForeground = viewModel::onLifecycle)
    LaunchedEffect(Unit) { viewModel.onWindowShown() }
    val storyId = state.story?.header?.storyId
    LaunchedEffect(storyId) { if (storyId != null) viewModel.onStoryShown() }

    val width = theaterDp(TheaterConfigCore.WINDOW_WIDTH_DP)
    val height = theaterDp(TheaterConfigCore.WINDOW_HEIGHT_DP)
    val layout = TheaterLayout.of(state.settings.screenSize)
    Box(modifier = modifier.size(width, height)) {
        TheaterSpatialView(session, Modifier.fillMaxSize()) { side ->
            BookPanel(side, session.bookPanels, session.bookLayers, viewModel.state, container.bitmapCache, viewModel::onEvent)
        }
        AdventioReading(textScale = state.settings.textScale, reduceMotion = state.settings.reduceMotion, bitmaps = container.bitmapCache) {
            AdventioGenreTheme(state.uiTheme()) {
                ScreenArea(
                    state = state,
                    overlay = overlay,
                    debug = container.debugHooks.enabled,
                    onEvent = viewModel::onEvent,
                    modifier =
                        Modifier
                            .offset(x = theaterDp(layout.screenLeftDp), y = theaterDp(layout.screenTopDp))
                            .size(theaterDp(layout.screenWidthDp), theaterDp(layout.screenHeightDp)),
                )
                ConsoleArea(
                    state = state,
                    onEvent = viewModel::onEvent,
                    modifier =
                        Modifier
                            .offset(x = theaterDp(layout.consoleLeftDp), y = theaterDp(layout.consoleTopDp))
                            .width(theaterDp(TheaterConfigCore.CONSOLE_WIDTH_DP))
                            .heightIn(max = theaterDp(layout.consoleHeightDp)),
                )
            }
        }
    }
}

/**
 * Hosts the video panel, the props and the storybook; records METERS_PER_DP for the whole window (D-22). A SpatialView's
 * origin sits at the center of its depth box, half the window depth in front of the 2D content (6.1 knowledge
 * base, "Depth and layout"). Zero depth, aligned to the back, puts the origin on the window plane, where
 * SP-04 and SP-05 measure z from: the panel then lines up with the screen region and sits behind its overlays. The
 * book's two pages are attachment panels ([page]), which BookRenderer hangs on its halves (2026-11-16).
 */
@Composable
private fun TheaterSpatialView(
    session: TheaterSession,
    modifier: Modifier,
    page: @Composable (PageSide) -> Unit,
) {
    val converter = LocalPhysicalLengthConverter.current
    val metersPerDp = remember(converter) { converter.dpToLength(METERS_PER_DP_PROBE.dp, LengthUnit.Meters) / METERS_PER_DP_PROBE }
    Box(modifier = modifier.alignDepth(DepthAlignment.DepthBack)) {
        SpatialView(
            modifier = Modifier.fillMaxSize().requiredDepth(0.dp),
            attachments = {
                AttachmentPanel(BOOK_PAGE_LEFT) { page(PageSide.LEFT) }
                AttachmentPanel(BOOK_PAGE_RIGHT) { page(PageSide.RIGHT) }
            },
            initial = { content, attachments ->
                CyLog.evt("meters_per_dp", "value" to String.format(Locale.US, "%.6f", metersPerDp))
                session.onSpatialViewReady(content, metersPerDp, attachments)
            },
        )
    }
}

/** Window lifecycle (SP-07): foreground/background feed the SYSTEM pause signal. */
@Composable
private fun WindowLifecycleEffect(onForeground: (Boolean) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onForeground)
    DisposableEffect(owner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> callback(true)
                    Lifecycle.Event.ON_STOP -> callback(false)
                    else -> Unit
                }
            }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private fun theaterDp(value: Float): Dp = (value * TheaterConfig.SCALE).dp

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/** dpToLength of a large span keeps the per-dp ratio precise. */
private const val METERS_PER_DP_PROBE = 1000f
