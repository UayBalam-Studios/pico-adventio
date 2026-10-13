package com.uaybalam.adventio.ecs

import android.os.SystemClock
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterGeometry
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog

/**
 * Phase 1 prop probe (debug use): pines in front of and behind the window plane, an unlit pine, and a
 * 5 cm crate at the SpatialView origin, so the human can answer front/behind/lit and check D-22.
 */
object PropProbe {
    private data class ProbeProp(val asset: String, val position: Vec3, val heightM: Float)

    @MainThread
    suspend fun place(content: SpatialViewContent, metersPerDp: Float, scale: Float): Int {
        val startedAt = SystemClock.elapsedRealtime()
        val pineHeightM = PINE_HEIGHT_DP * metersPerDp * scale
        val props =
            listOf(
                ProbeProp(PINE, TheaterGeometry.slotPosition(TheaterSlot.LEFT_FRONT, metersPerDp, scale), pineHeightM),
                ProbeProp(PINE, TheaterGeometry.slotPosition(TheaterSlot.RIGHT_OUTER, metersPerDp, scale), pineHeightM),
                ProbeProp(PINE_UNLIT, TheaterGeometry.slotPosition(TheaterSlot.RIGHT_FLANK, metersPerDp, scale), pineHeightM),
                ProbeProp(CRATE, Vec3.ZERO, TheaterConfig.PROBE_MARKER_HEIGHT_M),
            )
        var placed = 0
        for (prop in props) {
            val entity = load(prop.asset) ?: continue
            val s = prop.heightM / TheaterConfig.PROP_NOMINAL_HEIGHT_M
            entity.components.set(
                TransformComponent(Vector3(prop.position.x, prop.position.y, prop.position.z), EulerAngles(0f, 0f, 0f), Vector3(s, s, s)),
            )
            content.addEntity(entity)
            placed++
        }
        CyLog.evt(
            "props_placed",
            "run" to null,
            "count" to placed,
            "front_allowed" to TheaterConfig.FRONT_ALLOWED,
            "ms" to SystemClock.elapsedRealtime() - startedAt,
        )
        return placed
    }

    private suspend fun load(asset: String): Entity? =
        runCatching { Entity.loadSuspend("asset://$asset") }
            .onFailure { CyLog.evt("prop_load_failed", "asset" to asset, "reason" to it.javaClass.simpleName) }
            .getOrNull()

    private const val PINE = "props/PH_pine_tree.glb"
    private const val PINE_UNLIT = "props/PH_pine_tree_unlit.glb"
    private const val CRATE = "props/PH_cargo_crate.glb"
    private const val PINE_HEIGHT_DP = 760f
}
