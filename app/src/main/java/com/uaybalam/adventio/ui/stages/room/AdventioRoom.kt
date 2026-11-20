package com.uaybalam.adventio.ui.stages.room

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.ui.foundation.content.SpatialView
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AdventioApp

/**
 * The room Stage (branch room-stage-props, 2026-10-26): no 2D content, only a SpatialView hosting the room's root
 * entity. It hands its [RoomSession] to the process-wide view model when the view is ready, and takes it back when the
 * Stage closes or its Activity is recreated. Its Activity's lifecycle is logged as `lifecycle container=room`.
 */
@Composable
fun AdventioRoom() {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as AdventioApp).container }
    val viewModel = container.theaterViewModel
    val scope = rememberCoroutineScope()
    val room = remember { RoomSession(context.assets, scope, container.clock, container.objectSounds) }
    DisposableEffect(room) {
        onDispose {
            viewModel.onRoomGone(room, recreating = context.findActivity()?.isChangingConfigurations == true)
            room.dispose()
        }
    }
    RoomLifecycleLog()
    SpatialView(
        modifier = Modifier.size(RoomConfig.SPATIAL_VIEW_DP.dp),
        initial = { content, _ ->
            room.onSpatialViewReady(content)
            viewModel.onRoomReady(room)
        },
    )
}

@Composable
private fun RoomLifecycleLog() {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> CyLog.evt("lifecycle", "container" to "room", "event" to event.name) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
