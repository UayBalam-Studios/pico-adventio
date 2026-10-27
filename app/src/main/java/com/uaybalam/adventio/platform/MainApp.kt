package com.uaybalam.adventio.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.ui.stages.room.AdventioRoom
import com.uaybalam.adventio.ui.theme.AdventioTheme
import com.uaybalam.adventio.ui.windows.theater.AdventioWindow

/**
 * One theater window: setup and story are states of the same window (one-window design, see
 * docs/PROGRESS.md). Its size, form and world scale come from the manifest meta-data; the manifest turns
 * the system glass off (`materialbackground` 0) because the wings must stay transparent (SP-03). The room
 * Stage (branch room-stage-props, 2026-10-26) is declared beside it; declaring doesn't open it.
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            AdventioTheme {
                // ContentSize (manifest resizetype 2) + windowConstraints on the first child fixes the window size.
                AdventioWindow(
                    Modifier.windowConstraints(width = TheaterConfig.windowWidthDp().dp, height = TheaterConfig.windowHeightDp().dp),
                )
            }
        }
        Stage(id = RoomConfig.STAGE_ID) { AdventioRoom() }
    }
