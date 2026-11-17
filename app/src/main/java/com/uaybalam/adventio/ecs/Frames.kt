package com.uaybalam.adventio.ecs

import android.view.Choreographer
import androidx.annotation.MainThread
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Suspends until the next display frame and returns its time in nanoseconds (Choreographer, so on the main thread).
 * Motions stepped this way move once per frame, like Compose's own animations.
 */
@MainThread
suspend fun awaitFrameNanos(): Long =
    suspendCancellableCoroutine { continuation ->
        val choreographer = Choreographer.getInstance()
        val callback = Choreographer.FrameCallback { nanos -> if (continuation.isActive) continuation.resume(nanos) }
        choreographer.postFrameCallback(callback)
        continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
    }

/** Runs [step] once per frame with the eased-or-not fraction of [durationMs] gone, ending with exactly 1. */
@MainThread
suspend fun animateFrames(
    durationMs: Long,
    step: (Float) -> Unit,
) {
    if (durationMs <= 0L) {
        step(1f)
        return
    }
    val start = awaitFrameNanos()
    while (true) {
        val now = awaitFrameNanos()
        val t = ((now - start) / NANOS_PER_MS / durationMs).coerceIn(0f, 1f)
        step(t)
        if (t >= 1f) return
    }
}

private const val NANOS_PER_MS = 1_000_000f
