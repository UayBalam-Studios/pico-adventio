package com.uaybalam.adventio.platform

import android.content.Context
import com.pico.spatial.core.container.SpaceState
import com.pico.spatial.core.container.getSelfSpaceState
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.closeStage
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Opens and closes the room Stage (branch room-stage-props, 2026-10-26). PICO opens a Stage through a window's
 * SpatialNavigator, so the theater window lends its own while it's composed. Closing needs no navigator (the
 * top-level `closeStage`), so the Stage still closes once the window is gone.
 */
class RoomStageDoor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private var navigator: SpatialNavigator? = null

    fun attach(navigator: SpatialNavigator) {
        this.navigator = navigator
    }

    fun detach(navigator: SpatialNavigator) {
        if (this.navigator === navigator) this.navigator = null
    }

    /** Opens the room in the Mixed style; [onResult] gets `allowed`, `not_allowed`, `error:<code>:<reason>` or `no_window`. */
    fun open(onResult: (String) -> Unit) {
        val navigator = navigator
        if (navigator == null) {
            CyLog.evt("room_open_result", "result" to NO_WINDOW)
            onResult(NO_WINDOW)
            return
        }
        val start = clock()
        scope.launch {
            val result =
                runCatching { describe(navigator.openStage(RoomConfig.STAGE_ID, StageStyle.Mixed)) }
                    .getOrElse { "exception:${it.javaClass.simpleName}" }
            CyLog.evt("room_open_result", "result" to result, "ms" to clock() - start, "space" to spaceState())
            onResult(result)
        }
    }

    fun close(onClosed: () -> Unit = {}) {
        val start = clock()
        scope.launch {
            val failure = runCatching { closeStage() }.exceptionOrNull()
            CyLog.evt("room_close_result", "ok" to (failure == null), "error" to failure?.javaClass?.simpleName, "ms" to clock() - start, "space" to spaceState())
            onClosed()
        }
    }

    /** The app's space (Shared or Full), or `unknown:<error>` if PICO can't say. */
    fun spaceState(): String = runCatching { context.getSelfSpaceState().name.lowercase() }.getOrElse { "unknown:${it.javaClass.simpleName}" }

    /** Whether the app is in Full Space, which only its room Stage puts it in. */
    fun isOpen(): Boolean = runCatching { context.getSelfSpaceState() == SpaceState.FULL_SPACE }.getOrDefault(false)

    private fun describe(result: OpenStageResult): String =
        when (result) {
            OpenStageResult.Allowed -> "allowed"
            OpenStageResult.NotAllowed -> "not_allowed"
            is OpenStageResult.Error -> "error:${result.code}:${result.reason}"
        }

    private companion object {
        const val NO_WINDOW = "no_window"
    }
}
