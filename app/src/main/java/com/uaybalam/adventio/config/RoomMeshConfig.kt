package com.uaybalam.adventio.config

import com.pico.spatial.core.math.Color4
import com.uaybalam.adventio.core.room.RoomMeshLabels
import com.uaybalam.adventio.core.room.RoomMeshMode

/**
 * The room's world mesh (2026-11-18; RoomMeshConfigCore has the rules): PICO's spatial mesh of the user's room, drawn with
 * Spatial Editor's Occlusion Surface so that real furniture and people hide the story's props and creature behind them.
 */
object RoomMeshConfig {
    /**
     * What the mesh does when a room opens, and which surfaces hide content (DBG `room_mesh`, `room_mesh_labels`).
     * Off since 2026-12-02 (the human's decision): on the headset the mesh hid the mini-games' interactable parts and
     * HUDs. With it off, PICO's mesh tracking never starts and nothing hides the room's content; DBG `room_mesh occlude`
     * turns it back on for testing.
     */
    val MODE = RoomMeshMode.OFF
    val LABELS = RoomMeshLabels.FURNITURE

    /**
     * The occluder: the Spatial Editor bundle `assets/<OCCLUDER>.bundle`, whose scene `<OCCLUDER>` holds a hidden plane
     * carrying a shader graph made of the Occlusion Surface alone. Every anchor's mesh wears the one material.
     */
    const val OCCLUDER = "room_occluder"

    fun materialPath(): String = "$OCCLUDER/Root/$OCCLUDER/DefaultMaterial"

    /** DBG `room_mesh wire`: the triangles that hide content, and the others (walls, floor, unlabeled), as lines. */
    val WIRE_KEPT = Color4(1f, 0.62f, 0.1f, 1f)
    val WIRE_REST = Color4(0.25f, 0.8f, 1f, 1f)

    /** DBG `room_mesh_probe`: a cube this big, in a colour nothing else in the room has. */
    const val PROBE_M = 0.3f
    val PROBE_COLOR = Color4(1f, 0.1f, 0.6f, 1f)

    /** A flat anchor (a table top) has no depth; its bounds get at least this half-thickness. */
    const val MIN_HALF_EXTENT_M = 0.001f

    /** While the mesh is tracked, its state is read this often; `room_mesh` logs each change. */
    const val STATE_POLL_MS = 1000L

    /** An anchor's updates are logged at most this often (each anchor's first update, its adds and its removal always are). */
    const val UPDATE_LOG_MS = 10_000L

    const val HOLDER_NAME = "room_mesh"
}
