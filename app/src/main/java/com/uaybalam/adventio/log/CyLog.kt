package com.uaybalam.adventio.log

import android.util.Log
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.log.EvtFormat

/** Logs acceptance events to logcat as `Adventio: EVT <name> key=value ...`. */
object CyLog {
    const val TAG = "Adventio"

    fun evt(name: String, vararg kv: Pair<String, Any?>) {
        Log.i(TAG, EvtFormat.format(name, *kv))
    }

    fun evt(event: Evt) {
        Log.i(TAG, event.format())
    }
}
