package com.uaybalam.adventio.ui.stages.room

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.domain.BallistaGesture
import com.uaybalam.adventio.ecs.minigame.BallistaPart
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AdventioApp
import com.uaybalam.adventio.ui.windows.theater.uiTheme

/**
 * The room Stage (branch room-stage-props, 2026-10-26): no 2D content, only a SpatialView hosting the room's root
 * entity. It hands its [RoomSession] to the process-wide view model when the view is ready, and takes it back when the
 * Stage closes or its Activity is recreated. Its Activity's lifecycle is logged as `lifecycle container=room`, and its
 * ON_START and ON_STOP go to the view model (the ballista mini-game pauses the run on them, 2026-11-23). The ballista's
 * parts take the standard spatial input (gaze + pinch, the hand and controller rays) through the SpatialView's
 * detectors, and its HUD is an attachment panel while a game is on.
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
    RoomLifecycleEffect(viewModel::onRoomLifecycle)
    val hud by viewModel.minigameHud.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    SpatialView(
        modifier = Modifier.size(RoomConfig.SPATIAL_VIEW_DP.dp).then(ballistaGestures(room, viewModel::onBallistaGesture)),
        attachments = {
            hud?.let { ui ->
                AttachmentPanel(MinigameHud.PANEL_ID) {
                    BallistaHud(ui, state.uiTheme(), state.story?.pauseMenu?.exitArmed == true, viewModel::onEvent)
                }
            }
        },
        initial = { content, attachments ->
            room.attachments = attachments
            room.onSpatialViewReady(content)
            viewModel.onRoomReady(room)
        },
    )
}

/**
 * The standard-input detectors on the room's SpatialView, one per pointerInput (spike S1: all three fire on one
 * gesture), aimed at the ballista's parts only: a tap, a press and its release (tracked per pointer, since a drag can
 * end off the part), and a drag, whose delta goes to Stage meters through px → dp → m with y turned up.
 */
@Composable
private fun ballistaGestures(
    room: RoomSession,
    onGesture: (BallistaPart, BallistaGesture) -> Unit,
): Modifier {
    val context = LocalContext.current
    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val gesture by rememberUpdatedState(onGesture)
    val toMeters: (Float) -> Float = { px -> converter.dpToLength(with(density) { px.toDp() }, LengthUnit.Meters) }
    val target = TargetEntity.any { room.ballista?.partOf(it) != null }
    val pressed = remember { mutableMapOf<String, BallistaPart>() }
    return Modifier
        .pointerInput(Unit) {
            detectSpatialTapGesture(context, target) { v -> room.ballista?.partOf(v.targetEntity)?.let { gesture(it, BallistaGesture.Tap) } }
        }
        .pointerInput(Unit) {
            detectSpatialPointerEvent(context, target) { infos ->
                for (i in infos) {
                    val id = i.pointerId.toString()
                    when {
                        i.isDownEvent() ->
                            room.ballista?.partOf(i.targetedEntity)?.let { part ->
                                pressed[id] = part
                                gesture(part, BallistaGesture.Press(true))
                            }
                        i.isUpEvent() -> pressed.remove(id)?.let { part -> gesture(part, BallistaGesture.Press(false)) }
                    }
                }
                false
            }
        }
        .pointerInput(Unit) {
            detectSpatialDragGesture(
                context,
                target,
                onDragStart = { _, _ -> },
                onDragEnd = { _ -> },
                onDragCancel = { _ -> },
            ) { v ->
                room.ballista?.partOf(v.targetEntity)?.let { part ->
                    val d = v.dragAmount
                    gesture(part, BallistaGesture.Drag(Vec3(toMeters(d.x), -toMeters(d.y), toMeters(d.z))))
                }
            }
        }
}

/** The room's lifecycle, logged; its ON_START and ON_STOP go to [onForeground] (a mini-game pauses the run on them). */
@Composable
private fun RoomLifecycleEffect(onForeground: (Boolean) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onForeground)
    DisposableEffect(owner) {
        val observer =
            LifecycleEventObserver { _, event ->
                CyLog.evt("lifecycle", "container" to "room", "event" to event.name)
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

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
