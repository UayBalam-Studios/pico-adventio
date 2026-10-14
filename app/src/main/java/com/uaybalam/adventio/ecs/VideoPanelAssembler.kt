package com.uaybalam.adventio.ecs

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.VideoPlayerComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.VideoMaterial
import com.pico.spatial.core.ecs.video.CypressMediaPlayer
import com.pico.spatial.core.ecs.video.VideoDimensionMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.PanelGeometry
import com.uaybalam.adventio.log.CyLog

/** The one video panel entity of the theater (SP-04). It takes no input and lives as long as the window. */
class VideoPanel(val entity: Entity, val geometry: PanelGeometry) {
    @MainThread
    fun show(visible: Boolean) {
        entity.enabled = visible
    }
}

object VideoPanelAssembler {
    /** Builds the panel just behind the screen region; null if the SDK can't create the mesh or material. */
    @MainThread
    fun create(player: CypressMediaPlayer, geometry: PanelGeometry): VideoPanel? {
        val mesh =
            runCatching { MeshResource.createVideoPanel(geometry.widthM, geometry.heightM, geometry.cornerRadiusM) }
                .onFailure { CyLog.evt("video_panel_failed", "reason" to it.javaClass.simpleName) }
                .getOrNull() ?: return null
        val material = VideoMaterial(BlendingMode.OPAQUE, VideoDimensionMode.MONO, MaterialCullingMode.BACK, Color4(0f, 0f, 0f, 1f))
        if (!mesh.valid || !material.valid || !player.valid) {
            CyLog.evt("video_panel_failed", "reason" to "invalid_resource")
            return null
        }
        val center = geometry.center
        val entity = Entity()
        entity.setName("video_panel")
        val transform = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }
        transform.position = Vector3(center.x, center.y, center.z)
        entity.components.set(VideoPlayerComponent(player, mesh, material))
        // Sorted with the 2D UI and behind it, so the screen region's overlays (UI-08) always draw on top.
        entity.components.set(SortAsUIElementComponent(TheaterConfig.VIDEO_SORT_BIAS_M))
        CyLog.evt("video_panel_created", "w_m" to geometry.widthM, "h_m" to geometry.heightM, "y_m" to center.y, "z_m" to center.z)
        return VideoPanel(entity, geometry)
    }
}
