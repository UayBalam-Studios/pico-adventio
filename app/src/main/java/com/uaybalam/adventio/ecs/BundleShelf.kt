package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The Spatial Editor bundles one PropRenderer loads from (`assets/<name>.bundle`): its props' effects (2026-10-26) and
 * displays (2026-11-09). Each bundle loads once, off the main thread, and stays open while the renderer lives. A
 * bundle closes only once nothing is loading from it (the SDK's rule), so every load from one goes through [loading],
 * which runs to its end even when the set is cleared meanwhile; [dispose] then closes the bundles as the last load ends.
 */
internal class BundleShelf(private val assets: AssetManager) {
    private val bundles = mutableMapOf<String, AssetBundle>()
    private var rootFiles: Set<String>? = null
    private var loads = 0
    private var disposed = false

    /**
     * The bundle `<name>.bundle`, loading it the first time; null when there's no such file or it doesn't load.
     * [loaded] and [failed] log the outcome under the caller's event names.
     */
    suspend fun get(
        name: String,
        loaded: (file: String) -> Unit,
        failed: (Throwable) -> Unit,
    ): AssetBundle? {
        // Bundles leave the map as they close, so a cached one is open.
        bundles[name]?.let { return it }
        val file = name + BUNDLE
        val available = rootFiles ?: withContext(Dispatchers.IO) { assets.list("").orEmpty().toSet() }.also { rootFiles = it }
        if (file !in available) return null
        return runCatching { withContext(Dispatchers.IO) { AssetBundle.load("asset://$file") } }
            .onFailure(failed)
            .getOrNull()
            ?.also {
                bundles[name] = it
                loaded(file)
            }
    }

    /** Runs a load from one of the bundles ([block]) to its end, cancelled or not; no bundle closes under it. */
    suspend fun <T> loading(block: suspend () -> T): T {
        loads++
        return try {
            withContext(NonCancellable) { block() }
        } finally {
            loads--
            if (disposed && loads == 0) close()
        }
    }

    fun dispose() {
        disposed = true
        if (loads == 0) close()
    }

    private fun close() {
        bundles.values.forEach { it.close() }
        bundles.clear()
    }

    private companion object {
        const val BUNDLE = ".bundle"
    }
}
