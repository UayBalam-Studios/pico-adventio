"""The ballista's trigger lever (2026-11-24): a low-poly model built from nothing, in place of the app's grey box.

Runs in Blender 5.2: `blender --background --factory-startup --python tools/blender/build_trigger.py`.
It writes app/src/main/assets/minigame/trigger.glb: a lever whose origin is its pivot, which the app stands on
ballista.json's trigger point (the stock's top right edge, beside the claw) and swings about x when the ballista fires.
In glTF's frame (+y up, +x out to the right of the stock, +z back toward the player):
  - an iron pivot boss along x;
  - an iron arm standing up from it, raked back toward the player (hanging down the stock's side, it hid under the
    ballista's right crank handle, out of the player's sight);
  - a wooden handle at its top, sticking out to the right, capped with iron.
The wood is build_bolts.py's patch of the ballista's own plank grain, untinted like its crank handles; the iron is the
ballista's too, its texture's iron averaged (sRGB about 0.40), half metallic. (build_bolts.py's flat IRON, a linear
0.44, shows nearly white beside the ballista's.)
BallistaFilesTest keeps the model inside BallistaConfigCore's trigger target box.
"""

import math
import sys
from pathlib import Path

import bmesh
import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_bolts as parts  # noqa: E402  (its wood, iron, mesh helpers and export)

OUT = parts.OUT_DIR / "trigger.glb"

# The lever, in meters (glTF axes as above; Blender's are x, -z, y).
BOSS_RADIUS = 0.022
BOSS_FROM_X = -0.012
BOSS_LENGTH = 0.032
ARM_LENGTH = 0.17
ARM_WIDTH = 0.018  # across the stock (x)
ARM_DEPTH = 0.026  # fore and aft (z)
ARM_RAKE_DEG = 14  # its top leans back toward the player
COLLAR = 0.03  # the iron collar where the arm meets the handle
HANDLE_RADIUS = 0.019
HANDLE_FROM_X = 0.01
HANDLE_LENGTH = 0.08
CAP_RADIUS = 0.022
CAP_LENGTH = 0.012
SIDES = 10

# The ballista's iron, averaged off its base colour's riveted plates (sRGB 0.38-0.44), as a linear colour.
IRON = (0.14, 0.125, 0.125, 1.0)


def along_x(bm, verts, x_from):
    """Turns verts built along +Z from 0 to lie along +X from [x_from] (Z goes to X)."""
    bmesh.ops.rotate(bm, verts=verts, cent=Vector(), matrix=Matrix.Rotation(math.radians(90), 3, "Y"))
    bmesh.ops.translate(bm, verts=verts, vec=Vector((x_from, 0, 0)))


def new_verts(bm, before):
    return [v for v in bm.verts if v not in before]


def build_lever(mats):
    """The lever in Blender's frame (Z up, -Y toward the player), its pivot at the origin."""
    me = bpy.data.meshes.new("trigger_lever")
    for m in mats:
        me.materials.append(m)
    bm = bmesh.new()
    uv = bm.loops.layers.uv.verify()
    iron, wood = 1, 0

    # The pivot boss, along x.
    before = set(bm.verts)
    parts.cone(bm, SIDES, BOSS_RADIUS, BOSS_RADIUS, BOSS_LENGTH, 0.0, iron)
    along_x(bm, new_verts(bm, before), BOSS_FROM_X)

    # The arm stands up from the pivot; the collar and the handle sit at its top.
    parts.box(bm, (ARM_WIDTH, ARM_DEPTH, ARM_LENGTH), (0.0, 0.0, ARM_LENGTH / 2), iron)
    top = ARM_LENGTH + HANDLE_RADIUS * 0.6
    parts.box(bm, (ARM_WIDTH + 0.008, ARM_DEPTH + 0.008, COLLAR), (0.0, 0.0, top), iron)
    before = set(bm.verts)
    parts.cone(bm, SIDES, HANDLE_RADIUS, HANDLE_RADIUS * 0.92, HANDLE_LENGTH, 0.0, wood, math.pi / SIDES, uv)
    handle = new_verts(bm, before)
    along_x(bm, handle, HANDLE_FROM_X)
    bmesh.ops.translate(bm, verts=handle, vec=Vector((0, 0, top)))
    before = set(bm.verts)
    parts.cone(bm, SIDES, CAP_RADIUS, CAP_RADIUS * 0.8, CAP_LENGTH, 0.0, iron)
    cap = new_verts(bm, before)
    along_x(bm, cap, HANDLE_FROM_X + HANDLE_LENGTH)
    bmesh.ops.translate(bm, verts=cap, vec=Vector((0, 0, top)))
    # Rake: the whole lever turns about the pivot's x axis, its top back toward the player (Blender's -Y); the boss, a
    # cylinder on that axis, only turns about itself.
    bmesh.ops.rotate(bm, verts=list(bm.verts), cent=Vector(), matrix=Matrix.Rotation(math.radians(ARM_RAKE_DEG), 3, "X"))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = p.material_index == wood
    obj = bpy.data.objects.new("trigger_lever", me)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def build():
    if bpy.app.background:
        bpy.ops.wm.read_homefile(use_empty=True)
    grain = parts.ballista_base_colour()
    mats = [
        parts.wood_material("trigger_wood", parts.wood_image("trigger_wood", grain)),
        parts.material("trigger_iron", IRON, metallic=0.5, roughness=0.5),
    ]
    lever = build_lever(mats)
    parts.export([lever], lever, OUT)
    xs = [v.co.x for v in lever.data.vertices]
    ys = [-v.co.y for v in lever.data.vertices]  # glTF z
    zs = [v.co.z for v in lever.data.vertices]  # glTF y
    return {
        "triangles": sum(len(p.vertices) - 2 for p in lever.data.polygons),
        "bytes": OUT.stat().st_size,
        "x": (round(min(xs), 3), round(max(xs), 3)),
        "y": (round(min(zs), 3), round(max(zs), 3)),
        "z": (round(min(ys), 3), round(max(ys), 3)),
    }


if __name__ == "__main__":
    print("build_trigger", build())
