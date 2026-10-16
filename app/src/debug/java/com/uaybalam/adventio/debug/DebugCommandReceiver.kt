package com.uaybalam.adventio.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Process
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.AdventioApp
import com.uaybalam.adventio.platform.DebugCommand

/**
 * Turns `am broadcast … --es cmd <cmd> --es arg <arg>` into a [DebugCommand] (§5.7, "DBG <cmd> [arg]").
 * `kill_now` is handled here: it ends the process at once, the way the system does (SP-07, FR-22).
 */
class DebugCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cmd = intent.getStringExtra(EXTRA_CMD) ?: return
        val arg = intent.getStringExtra(EXTRA_ARG)
        CyLog.evt("debug_cmd", "cmd" to cmd, "arg" to arg)
        if (cmd.trim().equals(CMD_KILL_NOW, ignoreCase = true)) {
            Process.killProcess(Process.myPid())
            return
        }
        val container = (context.applicationContext as? AdventioApp)?.container ?: return
        // Creating the view model subscribes it to the commands before the first one is emitted.
        container.theaterViewModel
        container.debugCommands.tryEmit(DebugCommand(cmd, arg))
    }

    private companion object {
        const val EXTRA_CMD = "cmd"
        const val EXTRA_ARG = "arg"
        const val CMD_KILL_NOW = "kill_now"
    }
}
