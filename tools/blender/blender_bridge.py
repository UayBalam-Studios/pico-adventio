# Starts the Blender Lab MCP extension's bridge on a project's own port without touching its saved
# preferences, so several projects' Blender sessions don't collide (CLAUDE.md, "Asset pipeline").
#   blender.exe --python tools/blender/blender_bridge.py -- --port 9877
# Ports on TechnomancerDev's machine: 9876 (the extension's default: Neon Marimba, Roblox), 9877 (Adventio), 9878 (Gaia).
import sys

import bpy

DEFAULT_PORT = 9877


def _port():
    args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    if "--port" in args:
        return int(args[args.index("--port") + 1])
    return DEFAULT_PORT


PORT = _port()


def _start():
    from bl_ext.user_default.mcp import execute_interactive, mcp_to_blender_server as server

    if server.is_running():
        server.stop()  # an autostarted bridge on the preference port
    server.start("localhost", PORT)
    if not bpy.app.timers.is_registered(execute_interactive.run):
        bpy.app.timers.register(execute_interactive.run, first_interval=server.TIMER_INTERVAL_ACTIVE, persistent=True)
    print("Adventio: MCP bridge listening on localhost:{:d}".format(PORT))
    return None


bpy.app.timers.register(_start, first_interval=3.0, persistent=True)
