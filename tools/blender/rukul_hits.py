"""Rukul's hit spheres for the ballista mini-game (2026-11-24), baked from his shipped rig.

Runs in Blender 5.2: `blender --background --factory-startup --python tools/blender/rukul_hits.py`.
It imports app/src/main/assets/creatures/rukul.glb (the model the app draws), classes each vertex of his skinned mesh by
its strongest bone (HEAD_BONES, CHEST_BONES), and for each clip the game plays (CLIPS) evaluates the mesh at every frame
and records each part's centroid in his own frame: x, y up, z the way he faces (glTF's axes), from his pivot, the
point the app's holder stands at. Each part gets one radius per clip: the distance from its centroid that holds
HIT_COVER of its vertices, at its widest frame. It also records his lowest point below the pivot, for the floor check.
It writes app/src/main/assets/creatures/rukul.hits.json, which the app's HitTrack reads. The config's guessed spheres
sat about 0.5 m below his head while he hovers (F131).
"""

import json
from pathlib import Path

import bpy
import numpy as np

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
CREATURES = REPO / "app" / "src" / "main" / "assets" / "creatures"
MODEL = CREATURES / "rukul.glb"
INFO = CREATURES / "rukul.json"
OUT = CREATURES / "rukul.hits.json"

# The clips the ballista game plays (core RukulClips), and the bones each part's vertices follow.
CLIPS = ("hover", "glide", "breath")
HEAD_BONES = {"head", "snout", "snout.02"}
CHEST_BONES = {"chest", "spine.02"}

# A part's sphere holds this share of its vertices.
HIT_COVER = 0.85


def gl(points):
    """Blender's (x, y, z) as glTF's (x, z, -y): x, y up, z the way he faces."""
    return np.stack([points[:, 0], points[:, 2], -points[:, 1]], axis=1)


def evaluated(mesh, depsgraph):
    """The skinned mesh's vertices this frame, in world (Blender) space."""
    ev = mesh.evaluated_get(depsgraph)
    me = ev.to_mesh()
    co = np.empty(len(me.vertices) * 3, dtype=np.float64)
    me.vertices.foreach_get("co", co)
    ev.to_mesh_clear()
    m = np.array(mesh.matrix_world)
    return co.reshape(-1, 3) @ m[:3, :3].T + m[:3, 3]


def part_indices(mesh, bones):
    """The vertices whose strongest weight is one of [bones]."""
    groups = {g.index: g.name for g in mesh.vertex_groups}
    picked = []
    for v in mesh.data.vertices:
        best = max(v.groups, key=lambda g: g.weight, default=None)
        if best is not None and groups.get(best.group) in bones:
            picked.append(v.index)
    return np.array(picked, dtype=np.int64)


def r3(p):
    return [round(float(x), 3) for x in p]


def bake():
    info = json.loads(INFO.read_text(encoding="utf-8"))
    fps = info["fps"]
    clips = {c["name"]: c for c in info["clips"]}
    if bpy.app.background:
        bpy.ops.wm.read_homefile(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(MODEL))
    scene = bpy.context.scene
    scene.render.fps = fps
    arm = next(o for o in bpy.data.objects if o.type == "ARMATURE")
    mesh = next(o for o in bpy.data.objects if o.type == "MESH" and any(m.type == "ARMATURE" for m in o.modifiers))
    for track in list(arm.animation_data.nla_tracks):
        arm.animation_data.nla_tracks.remove(track)
    head_idx = part_indices(mesh, HEAD_BONES)
    chest_idx = part_indices(mesh, CHEST_BONES)

    out = {}
    for name in CLIPS:
        action = bpy.data.actions[name]
        arm.animation_data.action = action
        if hasattr(arm.animation_data, "action_slot") and len(action.slots):
            arm.animation_data.action_slot = action.slots[0]
        frames = int(round(clips[name]["seconds"] * fps))
        head, chest = [], []
        head_r = chest_r = 0.0
        lowest = float("inf")
        for f in range(frames + 1):
            scene.frame_set(f)
            pts = gl(evaluated(mesh, bpy.context.evaluated_depsgraph_get()))
            lowest = min(lowest, float(pts[:, 1].min()))
            for idx, centers in ((head_idx, head), (chest_idx, chest)):
                part = pts[idx]
                c = part.mean(axis=0)
                centers.append(r3(c))
                r = float(np.quantile(np.linalg.norm(part - c, axis=1), HIT_COVER))
                if idx is head_idx:
                    head_r = max(head_r, r)
                else:
                    chest_r = max(chest_r, r)
        out[name] = {
            "seconds": clips[name]["seconds"],
            "loop": clips[name]["loop"],
            "headRadiusM": round(head_r, 3),
            "chestRadiusM": round(chest_r, 3),
            "lowestM": round(lowest, 3),
            "head": head,
            "chest": chest,
        }

    data = {
        "about": "Rukul's hit spheres for the ballista mini-game, baked from creatures/rukul.glb by tools/blender/rukul_hits.py.",
        "frame": "his own: x, y up, z the way he faces (glTF's axes), from his pivot, the point the app's holder stands at; meters. "
        "head and chest: each part's centroid at every frame from 0 to seconds; radii hold the cover share of its vertices.",
        "fps": fps,
        "cover": HIT_COVER,
        "headBones": sorted(HEAD_BONES),
        "chestBones": sorted(CHEST_BONES),
        "clips": out,
    }
    OUT.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8")
    return {name: {k: v for k, v in c.items() if k not in ("head", "chest")} | {"frames": len(c["head"])} for name, c in out.items()}


if __name__ == "__main__":
    print("rukul_hits", bake())
