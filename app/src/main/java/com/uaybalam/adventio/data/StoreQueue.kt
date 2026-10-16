package com.uaybalam.adventio.data

import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Runs one store's file work on IO (DATA-06), one block at a time and in the order it was posted. The store's load
 * is posted first, so a change posted before the load ends (a cold-start debug command) waits for it. A block that
 * fails is logged as `store_failed` and the queue goes on.
 */
class StoreQueue(private val store: String, scope: CoroutineScope) {
    private val blocks = Channel<() -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (block in blocks) {
                try {
                    block()
                } catch (e: Exception) {
                    CyLog.evt("store_failed", "store" to store, "reason" to "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    fun post(block: () -> Unit) {
        blocks.trySend(block)
    }
}
