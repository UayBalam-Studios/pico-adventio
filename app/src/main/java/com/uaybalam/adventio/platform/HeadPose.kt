package com.uaybalam.adventio.platform

import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.delay

/**
 * The headset's position, read once (the ballista mini-game, 2026-11-23): PICO's HMD tracking, which works in the room's
 * Full Space without a permission (F118). Its first samples are an empty pose at the floor's origin, so it waits for a
 * head at least MinigameConfig.HEAD_MIN_Y_M up. Null when none comes; the game then takes the Stage's origin.
 */
object HeadPose {
    suspend fun read(): Vec3? {
        val provider = runCatching { HMDTrackingProvider() }.getOrNull()
        if (provider == null) {
            CyLog.evt("head_pose", "result" to "no_provider")
            return null
        }
        val started = runCatching { provider.start() }
        try {
            repeat(MinigameConfig.HEAD_POLLS) { poll ->
                val position = runCatching { provider.latestData?.hmdPose?.position }.getOrNull()
                if (position != null && position.y >= MinigameConfig.HEAD_MIN_Y_M) {
                    CyLog.evt("head_pose", "result" to "ok", "polls" to poll + 1, "pos" to "%.3f,%.3f,%.3f".format(position.x, position.y, position.z))
                    return Vec3(position.x, position.y, position.z)
                }
                delay(MinigameConfig.HEAD_POLL_MS)
            }
            CyLog.evt("head_pose", "result" to "none", "start" to (started.getOrNull()?.toString() ?: started.exceptionOrNull()?.javaClass?.simpleName))
            return null
        } finally {
            runCatching { provider.stop() }
        }
    }
}
