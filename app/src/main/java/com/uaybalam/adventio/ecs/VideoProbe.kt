package com.uaybalam.adventio.ecs

import android.content.Context
import com.uaybalam.adventio.config.SourceMode
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.data.video.ClipSource
import com.uaybalam.adventio.data.video.VideoBackend
import com.uaybalam.adventio.data.video.VideoBackendEvent
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** One source mode's answer (FR-28). */
data class ProbeResult(val mode: SourceMode, val ok: Boolean)

/**
 * Playback probe (FR-28, debug use). For each documented source mode it times prepare and first frame on
 * the LOOP clip, loops it twice and measures the gap, then lets the ONCE clip end and records how the end
 * arrived and whether the position holds. It seeks close to the end of each clip, which is quick when the
 * clip has keyframes near its end (§6.5 asks for one every 48 frames) and a full play-through otherwise.
 * The supplied Sunlit Grove clips stand in for PH_probe_*; a format sweep checks the other clip containers.
 */
class VideoProbe(
    private val context: Context,
    private val backend: VideoBackend,
    private val clock: () -> Long,
) {
    private var nextLoadId = LOAD_ID_BASE

    suspend fun run(onStatus: (String) -> Unit): List<ProbeResult> {
        CyLog.evt("probe_mode_skipped", "mode" to SourceMode.ASSET_URI.name, "reason" to "not_documented")
        val results =
            listOf(SourceMode.ASSET_FD, SourceMode.FILE_COPY).map { mode ->
                onStatus(mode.name)
                probeMode(mode)
            }
        for (path in VideoConfig.PROBE_FORMAT_CLIPS) {
            onStatus(path.substringAfterLast('/'))
            probeFormat(path)
        }
        backend.pause()
        return results
    }

    private suspend fun probeMode(mode: SourceMode): ProbeResult {
        val loopSource = source(mode, VideoConfig.PROBE_LOOP_CLIP)
        val onceSource = source(mode, VideoConfig.PROBE_ONCE_CLIP)
        if (loopSource == null || onceSource == null) {
            log(mode, ok = false, preparedMs = null, firstFrameMs = null, loopGapMs = null, completedVia = "no_source", endPositionMs = null)
            return ProbeResult(mode, ok = false)
        }
        // How each loop iteration ended (completed | error | timeout) and from which seek target.
        val loopEnds = mutableListOf<String>()

        // LOOP clip: prepare, first frame, two loop restarts.
        val loopId = nextLoadId++
        val loadedAt = clock()
        val prepared = await(loopId, { backend.load(loopSource, loopId) }) { it is VideoBackendEvent.Prepared } as VideoBackendEvent.Prepared?
        val preparedMs = prepared?.let { clock() - loadedAt }
        val firstFrame = prepared?.let { await(loopId, { backend.play() }) { it is VideoBackendEvent.FirstFrame } }
        val firstFrameMs = firstFrame?.let { clock() - loadedAt }
        val gaps = mutableListOf<Long>()
        if (prepared != null && firstFrame != null) {
            repeat(2) {
                val target = (prepared.durationMs - VideoConfig.PROBE_SEEK_BEFORE_END_MS).coerceAtLeast(0L)
                backend.seekTo(target)
                val ended =
                    await(loopId, {}, endTimeoutMs(prepared.durationMs)) {
                        it is VideoBackendEvent.Completed || it is VideoBackendEvent.Error
                    }
                loopEnds += "${endName(ended)}@$target/pos=${backend.positionMs()}"
                if (ended == null) return@repeat
                if (ended is VideoBackendEvent.Error) {
                    // D-07: some hosts end the stream with an error; reload before looping.
                    val reloaded = await(loopId, { backend.load(loopSource, loopId) }) { it is VideoBackendEvent.Prepared }
                    if (reloaded == null) return@repeat
                }
                val gap =
                    await(loopId, { backend.seekTo(0L); backend.play() }) {
                        it is VideoBackendEvent.LoopGap || it is VideoBackendEvent.FirstFrame
                    }
                when (gap) {
                    is VideoBackendEvent.LoopGap -> gaps += gap.gapMs
                    is VideoBackendEvent.FirstFrame -> gaps += -1L
                    else -> Unit
                }
            }
        }

        // ONCE clip: let it end, record how, and check that the position holds at the end.
        val onceId = nextLoadId++
        val oncePrepared = await(onceId, { backend.load(onceSource, onceId) }) { it is VideoBackendEvent.Prepared } as VideoBackendEvent.Prepared?
        var completedVia = "none"
        var endPositionMs: Long? = null
        if (oncePrepared != null && await(onceId, { backend.play() }) { it is VideoBackendEvent.FirstFrame } != null) {
            backend.seekTo((oncePrepared.durationMs - VideoConfig.PROBE_SEEK_BEFORE_END_MS).coerceAtLeast(0L))
            val end =
                await(onceId, {}, endTimeoutMs(oncePrepared.durationMs)) {
                    it is VideoBackendEvent.Completed || it is VideoBackendEvent.Error
                }
            completedVia = endName(end)
            delay(VideoConfig.PROBE_HOLD_CHECK_MS)
            endPositionMs = backend.positionMs()
        }

        val ok = prepared != null && firstFrame != null
        log(mode, ok, preparedMs, firstFrameMs, gaps.maxOrNull(), completedVia, endPositionMs)
        CyLog.evt(
            "probe_loop_detail",
            "mode" to mode.name,
            "loop_duration_ms" to prepared?.durationMs,
            "once_duration_ms" to oncePrepared?.durationMs,
            "loop_ends" to loopEnds.joinToString(",").ifEmpty { null },
            "gaps_ms" to gaps.joinToString(",").ifEmpty { null },
        )
        return ProbeResult(mode, ok)
    }

    /**
     * A near-end seek lands on the keyframe before it, which can be the clip's first frame when keyframes are
     * sparse (the supplied clips have one or two), so the wait covers a full play-through.
     */
    private fun endTimeoutMs(durationMs: Long): Long = durationMs.coerceAtLeast(0L) + VideoConfig.PROBE_STEP_TIMEOUT_MS

    private fun endName(event: VideoBackendEvent?): String =
        when (event) {
            is VideoBackendEvent.Completed -> if (event.viaStall) "stall" else "callback"
            is VideoBackendEvent.Error -> "error"
            else -> "timeout"
        }

    private suspend fun probeFormat(assetPath: String) {
        val id = nextLoadId++
        val loadedAt = clock()
        val prepared = await(id, { backend.load(ClipSource.AssetFd(assetPath), id) }) { it is VideoBackendEvent.Prepared || it is VideoBackendEvent.Error }
        val preparedMs = (prepared as? VideoBackendEvent.Prepared)?.let { clock() - loadedAt }
        val firstFrame = preparedMs?.let { await(id, { backend.play() }) { it is VideoBackendEvent.FirstFrame || it is VideoBackendEvent.Error } }
        val firstFrameMs = (firstFrame as? VideoBackendEvent.FirstFrame)?.let { clock() - loadedAt }
        backend.pause()
        CyLog.evt(
            "probe_format",
            "clip" to assetPath.removePrefix("video/"),
            "ok" to (firstFrameMs != null),
            "prepared_ms" to preparedMs,
            "first_frame_ms" to firstFrameMs,
            "duration_ms" to (prepared as? VideoBackendEvent.Prepared)?.durationMs,
            "error" to ((prepared ?: firstFrame) as? VideoBackendEvent.Error)?.code,
        )
    }

    /** Waits for the first event of [loadId] that matches, subscribing before [trigger] runs. */
    private suspend fun await(
        loadId: Int,
        trigger: () -> Unit,
        timeoutMs: Long = VideoConfig.PROBE_STEP_TIMEOUT_MS,
        predicate: (VideoBackendEvent) -> Boolean,
    ): VideoBackendEvent? =
        coroutineScope {
            val waiter =
                async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeoutOrNull(timeoutMs) { backend.events.first { it.loadId == loadId && predicate(it) } }
                }
            trigger()
            waiter.await()
        }

    private suspend fun source(mode: SourceMode, assetPath: String): ClipSource? =
        when (mode) {
            SourceMode.ASSET_URI -> null
            SourceMode.ASSET_FD -> ClipSource.AssetFd(assetPath)
            SourceMode.FILE_COPY -> copyToFiles(assetPath)?.let { ClipSource.CachedFile(it) }
        }

    private suspend fun copyToFiles(assetPath: String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = File(context.filesDir, "video/probe/${assetPath.substringAfterLast('/')}")
                target.parentFile?.mkdirs()
                context.assets.open(assetPath).use { input -> target.outputStream().use { input.copyTo(it) } }
                target
            }.getOrNull()
        }

    private fun log(
        mode: SourceMode,
        ok: Boolean,
        preparedMs: Long?,
        firstFrameMs: Long?,
        loopGapMs: Long?,
        completedVia: String,
        endPositionMs: Long?,
    ) {
        CyLog.evt(
            "probe_video",
            "mode" to mode.name,
            "ok" to ok,
            "prepared_ms" to preparedMs,
            "first_frame_ms" to firstFrameMs,
            "loop_gap_ms" to loopGapMs,
            "completed_via" to completedVia,
            "end_position_ms" to endPositionMs,
        )
    }

    private companion object {
        /** Probe loads use their own ids so the ClipController ignores their events. */
        const val LOAD_ID_BASE = 1_000_000
    }
}
