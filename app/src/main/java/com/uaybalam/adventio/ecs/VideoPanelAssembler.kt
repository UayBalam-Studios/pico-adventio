package com.uaybalam.adventio.ecs

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The one video panel entity of the theater (SP-04). It takes no input and lives as long as the window. Its corner
 * follows the UI theme's screen (2026-10-23), and its size and height the Screen size setting (2026-11-07).
 */
class VideoPanel(
    val entity: Entity,
    geometry: PanelGeometry,
    private val player: VideoPlayerComponent,
) {
    var geometry = geometry
        private set

    private var cornerM = geometry.cornerRadiusM
    private var fadeJob: Job? = null

    @MainThread
    fun show(visible: Boolean) {
        fadeJob?.cancel()
        entity.components.get<OpacityControllerComponent>()?.opacity = 1f
        entity.enabled = visible
    }

    /**
     * Fades the panel in or out over [ms] (the storybook, 2026-11-16: in as the book slides away, out before it comes
     * back), through its OpacityControllerComponent, which reaches the video (F88). Faded out, it hides.
     */
    @MainThread
    fun fade(
        scope: CoroutineScope,
        visible: Boolean,
        ms: Long,
    ) {
        fadeJob?.cancel()
        val hidden = !entity.enabled
        val opacity = entity.components.get<OpacityControllerComponent>() ?: OpacityControllerComponent(if (hidden) 0f else 1f).also { entity.components.set(it) }
        CyLog.evt("video_fade", "dir" to if (visible) "in" else "out", "ms" to ms)
        fadeJob =
            scope.launch {
                if (visible && hidden) {
                    // The opacity takes hold a frame after it's set: shown at once, the panel flashed black (F94).
                    opacity.opacity = 0f
                    awaitFrameNanos()
                    entity.enabled = true
                }
                val from = opacity.opacity
                val to = if (visible) 1f else 0f
                animateFrames(ms) { t -> opacity.opacity = from + (to - from) * t }
                if (!visible) entity.enabled = false
            }
    }

    /**
     * Rounds the panel's corners to [cornerM]; false if the SDK can't make that mesh (the panel keeps its corners).
     * setMesh releases the mesh it replaces, so every change builds a new one; a replaced mesh is never set again.
     */
    @MainThread
    fun setCorner(cornerM: Float): Boolean {
        if (cornerM == this.cornerM) return true
        val mesh =
            runCatching { MeshResource.createVideoPanel(geometry.widthM, geometry.heightM, cornerM) }
                .onFailure { CyLog.evt("video_panel_corner_failed", "reason" to it.javaClass.simpleName) }
                .getOrNull()
                ?.takeIf { it.valid }
                ?: return false
        val set = runCatching { player.setMesh(mesh) }.onFailure { CyLog.evt("video_panel_corner_failed", "reason" to it.javaClass.simpleName) }.isSuccess
        if (set) this.cornerM = cornerM else mesh.close()
        return set
    }

    /**
     * Gives the panel [next]'s size and center, keeping its current corner; false if the SDK can't make that mesh (the
     * panel stays as it was). Like [setCorner], it builds a new mesh, since setMesh releases the one it replaces.
     */
    @MainThread
    fun setGeometry(next: PanelGeometry): Boolean {
        if (next.widthM == geometry.widthM && next.heightM == geometry.heightM && next.center == geometry.center) return true
        val mesh =
            runCatching { MeshResource.createVideoPanel(next.widthM, next.heightM, cornerM) }
                .onFailure { CyLog.evt("video_panel_resize_failed", "reason" to it.javaClass.simpleName) }
                .getOrNull()
                ?.takeIf { it.valid }
                ?: return false
        val set = runCatching { player.setMesh(mesh) }.onFailure { CyLog.evt("video_panel_resize_failed", "reason" to it.javaClass.simpleName) }.isSuccess
        if (!set) {
            mesh.close()
            return false
        }
        entity.components.get<TransformComponent>()?.position = Vector3(next.center.x, next.center.y, next.center.z)
        geometry = next.copy(cornerRadiusM = cornerM)
        return true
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
        val video = VideoPlayerComponent(player, mesh, material)
        entity.components.set(video)
        // Sorted with the 2D UI and behind it, so the screen region's overlays (UI-08) always draw on top.
        entity.components.set(SortAsUIElementComponent(TheaterConfig.VIDEO_SORT_BIAS_M))
        CyLog.evt("video_panel_created", "w_m" to geometry.widthM, "h_m" to geometry.heightM, "y_m" to center.y, "z_m" to center.z)
        return VideoPanel(entity, geometry, video)
    }
}
