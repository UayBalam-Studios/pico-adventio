"""Hold the Gate's breach kit (2026-11-27): the pieces the app hangs on the castle gate, and their facts.

Runs inside Blender 5.2, in the background:
    /Applications/Blender.app/Contents/MacOS/Blender --background --factory-startup --python tools/blender/build_breach_kit.py
It imports the shipped gate, app/src/main/assets/minigame/gate.glb (build_gate.py's: meters, every node at scale 1), with
Blender's glTF importer, stands its top bolt and drawbar barred (gate.json's travel), measures it with ray casts, and
writes, in app/src/main/assets/minigame/:
  breach_kit.glb  the kit, every node at the scene root, one per piece:
                    Crack_<panel>_1, _2, _3     a plank panel's cracks at levels 1 to 3 (2 and 3 with their splinters),
                                                each already in its leaf's frame (its transform is its place on the leaf)
                    Hole_<panel>                the panel's level-3 hole (emissive), its origin at the cracks' centre
                    HingePin_LU, _LL, _RU, _RL  the hinge pins, in the Gate root's frame, on their knuckles' tops
                    Board, Nail, Hammer, AxeHead templates at their own origin
  breach.json     the facts the app reads (BreachInfo): panels, pins and locks with their gesture boxes and strike
                  points, the pieces, the board's nails, the hammer's head, the axe's travel, the knocks, neighbours
and a contact render of the kit hung on the gate to docs/evidence/breach/01_build.jpg. It saves no .blend.

The game comes from the web prototype (Hold the Gate): a ram pounds the barred gate for 60 s, 16 targets get damaged and
the player hammers them back. Its numbers are in model units (the gate 1 unit wide), times GATE_SCALE in meters here.
Every random draw is seeded (SEED), so a rebuild writes the same files.

Frames. After import Blender is Z-up with the gate's lock side toward -Y; glTF's frame is gl(v) = (x, z, -y): +y up,
the lock side (the player's) toward +z, as gate.json. Both leaves stand unrotated, so a leaf's frame is the gate's minus
the leaf's position.

Cracks are opaque ribbons on the planks (no alpha anywhere), a port of the prototype's crackPath and drawPanel: each
vertex is ray-cast onto the plank face from the front and raised CRACK_RAISE_M; a gap between planks (deeper than
BRIDGE_BELOW_M) is bridged, a missing plank or a deep pit (VOID_BELOW_M) cuts the ribbon, and vertices rise where the
planks would come too close to a face between them. Slanted rays then check that no seen ribbon sinks into the wood.
Each Crack_<panel>_<level> is a whole level (a level keeps the cracks below it, longer and wider), so the app shows one
at a time; level 3's stop under the hole, whose plane clears them even scaled for the breach.
"""

import hashlib
import json
import math
import struct
import time
from pathlib import Path

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

T_START = time.time()
REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
ASSETS = REPO / "app" / "src" / "main" / "assets" / "minigame"
GATE_GLB = ASSETS / "gate.glb"
GATE_JSON = ASSETS / "gate.json"
KIT_GLB = ASSETS / "breach_kit.glb"
INFO_JSON = ASSETS / "breach.json"
EVIDENCE = REPO / "docs" / "evidence" / "breach" / "01_build.jpg"

GATE_SCALE = 3.0  # the prototype's gate: its model units times this are meters
SEED = 20261127
MAX_TRIANGLES = 30000
MAX_BYTES = 1_500_000
JPEG_QUALITY = 85
KIT_COLLECTION = "BreachKit"

# ---- the plank panels (the prototype's, model units) ----
PANEL_ROWS = [(0.055, 0.185), (0.225, 0.395), (0.425, 0.575), (0.605, 0.74)]  # y, row 1 (bottom) to 4 (top)
PANEL_X = (0.045, 0.355)  # |x| from the gate's middle, mirrored per leaf
PANEL_X_TOP = (0.06, 0.31)  # the top row, under the arch
PANEL_WEIGHT = [1.2, 2.0, 2.0, 1.0]  # how often the ram picks each row
# The hardware over the planks (x0, x1, y0, y1, gate frame), which a crack's centre keeps clear of, padded (u, v).
HARDWARE = [
    (-0.40, -0.30, 0.255, 0.365), (-0.30, -0.02, 0.255, 0.365), (0.02, 0.28, 0.255, 0.365),  # crank and drawbar housings
    (-0.14, 0.06, 0.655, 0.725),  # top bolt and keeper
    (-0.13, -0.08, 0.0, 0.245), (0.08, 0.13, 0.0, 0.245),  # floor bolts
    (-0.09, 0.05, 0.46, 0.54), (-0.09, 0.05, 0.10, 0.19),  # hasps and padlocks
]
AVOID_PAD = (0.06, 0.08)
PICK_TRIES = 40  # the prototype's pickCenter: u = 0.18 + 0.64 r, v = 0.2 + 0.6 r (v from the top)
GRID_M = 0.01  # the front-ray grid over each panel (and a RING_M margin round it)
RING_M = 0.05
CLEAR_M = 0.06  # a crack's centre sees planks (nothing in front of them) at least this far round it
CHECK_RING_M = 0.04  # and the front rays at it and at 8 points this far round it all hit planks
BOX_GAP_M = 0.002  # a panel's gesture box: a thin box this far in front of the plank face
BOX_DEPTH_M = 0.02

# ---- cracks (the prototype's crackPath and drawPanel; canvas pixels: the panel is CANVAS_PX wide) ----
CANVAS_PX = 256
SLOTS = 12  # one crack direction per slot; a level shows its slots, each level adding to the one below
LEVEL_SLOTS = {1: (0, 4, 8), 2: (0, 4, 8, 2, 6, 10), 3: (0, 4, 8, 2, 6, 10, 1, 5, 9)}  # 3, 6, 9 cracks
WIDTH_PX = {1: 2.2, 2: 3.6, 3: 4.6}
LENGTH_GROW = {1: 1.0, 2: 1.0, 3: 1.3}
BRANCH_CHANCE = 0.28
EDGE_OFFSET_PX = 1.2  # the thin tan edge, offset right and down under the dark line
EDGE_MAX_DEPTH = 0  # on the cracks, not their branches
CRACK_RAISE_M = 0.0015
EDGE_RAISE_M = 0.0008
BRIDGE_BELOW_M = 0.0015  # deeper than this below the face, a ribbon bridges (a gap between planks)
VOID_BELOW_M = 0.012  # and deeper than this (or no planks at all), it stops
SEG_MAX_M = 0.05  # a ribbon's longest segment; shorter where the planks under it or its edges aren't flat
SEG_MIN_M = 0.008
FLAT_TOL_M = 0.0006
LIFT_ABOVE_M = 0.0007  # then vertices rise where the planks would come within this of a face between them
LIFT_PASSES = 2
TIP_WIDTH = 0.25  # a crack ends in a point
HOLE_TRIM = 0.85  # level 3's cracks stop under the hole
SLANTS_DEG = (35.0, 60.0)
SPLINTERS = {1: 0, 2: 3, 3: 5}  # the prototype's addSplinters
SPLINTER_SPREAD = (0.05, 0.04)  # model units round the centre
SPLINTER_TILT = 1.1  # radians, about x and y
SPLINTER_EMBED_M = 0.004
SPLINTER_SHAPES = {"A": (0.040, 0.008), "B": (0.030, 0.006), "C": (0.050, 0.010)}  # length, width (model units)
SPLINTER_THICK = 0.003
SPLINTER_TILE = 0.08

# ---- the level-3 hole (drawPanel's: torchlight from outside through splintered edges) ----
HOLE_RAD = 0.3  # of min(panel width, height)
HOLE_POINTS = 18
HOLE_STRETCH_X = 1.15
HOLE_SPIKE = 1.25  # every other point
HOLE_BREACH = 0.62 / 0.3  # the app scales the hole this much for the final breach
HOLE_RINGS = (1.0, 0.82, 0.64, 0.46, 0.28)  # concentric irregular rings, outermost first
HOLE_RING_JITTER = 0.12
# The torchlight gradient (sRGB, over 1.2 times the radius) and where each band samples it, outermost first.
HOLE_GRADIENT = ((0.0, (255, 214, 140)), (0.45, (240, 130, 40)), (1.0, (70, 24, 6)))
HOLE_BAND_T = (0.71, 0.57, 0.43, 0.29, 0.11)
HOLE_RIM_PX = 4.0
TOOTH_HALF_PX = 4.0
TOOTH_LEN_PX = 10.0
HOLE_ABOVE_M = 0.0025  # the hole's plane above the highest plank under its breach-sized footprint
HOLE_OVER_CRACKS_M = 0.0008  # and at least this above level 3's ribbons there
RIM_RAISE_M = 0.0006
TOOTH_RAISE_M = 0.0012

# ---- colours (sRGB 0-255, or linear for the plain irons) ----
CRACK_RGB = (23, 14, 9)  # rgba(18,10,6,0.92) over the planks
CRACK_EDGE_RGB = (129, 99, 71)  # rgba(240,200,150,0.28) over the planks
RIM_RGB = (16, 8, 4)
TOOTH_RGB = (198, 150, 96)
IRON = ((0.035, 0.033, 0.032), 0.7, 0.5)  # linear base, metallic, roughness
IRON_WORN = ((0.09, 0.085, 0.08), 0.7, 0.4)
STEEL = ((0.30, 0.29, 0.27), 0.75, 0.42)
WOOD_ROUGH = 0.86
# The door's planks, measured on its texture by the prototype session (sRGB 0-255): their mean and luminance spread.
PLANK_MEAN = (85.7, 59.4, 40.2)
PLANK_LUM_PCT = {5: 25.4, 25: 52.0, 50: 64.3, 75: 76.1, 95: 98.5}
WOOD_PX = 512

# ---- hinges, locks, templates (model units unless _M) ----
HINGES = {  # id: (key, mesh, the left knuckle whose heights pick this one out of Hinges_R)
    "hLU": ("LU", "Hinge_L_up", None),
    "hLL": ("LL", "Hinge_L_low", None),
    "hRU": ("RU", "Hinges_R", "hLU"),
    "hRL": ("RL", "Hinges_R", "hLL"),
}
KNUCKLE_PAD = 0.004
BARREL_RAYS_M = (0.02, 0.035, 0.05)  # front rays this far below a knuckle's top, above its strap
PIN = {"length": 0.072, "shaft": 0.0042, "head": 0.0068, "head_z": 0.0016, "squash": 0.55, "collar": 0.0066,
       "collar_h": 0.0024, "collar_z": 0.0004}
PIN_BOX_BELOW_M = 0.01
LOCKS = {  # id: (the part the app poses, the meshes its box wraps, the prototype's strike anchor in the part's frame)
    "topBolt": ("TopBolt_Bar", ("TopBolt_Bar", "TopBolt_Plate"), (-0.027, 0.0, 0.026)),
    "drawbar": ("Drawbar", ("Drawbar", "BarHousing_L", "BarHousing_R", "CrankPivot", "Crank_Gearbox"), (0.1, 0.0, 0.012)),
    "floorL": ("FloorBolt_L", ("FloorBolt_L", "FloorGuides_L"), (0.0, 0.14, 0.024)),
    "floorR": ("FloorBolt_R", ("FloorBolt_R", "FloorGuides_R"), (0.0, 0.14, 0.024)),
}
BOARD = (0.30, 0.010, 0.046)  # length (x), thickness, height
BOARD_BEVEL = 0.0022
NAILS = ((-0.125, 0.012), (-0.125, -0.012), (0.125, 0.012), (0.125, -0.012))
HAMMER_HEAD = (0.027, 0.104, 0.0)  # the striking face's centre from the grip
AXE_BACK = -0.09  # the prototype's axe origin at rest, and its thrust, along +z in the panel's frame
AXE_THRUST = 0.105
AXE_EYE_Y = 0.010  # the haft's axis behind the prototype axe's origin (Blender +y): the new origin
# How far a knock moves a lock and a loose pin rises (the prototype's applyLock and applyHinge).
KNOCK = {"topBolt": 0.06, "drawbar": 0.12, "crankRad": 3.4, "floor": 0.06, "floorDeg": 90.0, "pinRise": (0.0, 0.012, 0.025)}
NEIGHBOUR_M = 0.5

S = GATE_SCALE


# ---- small helpers ----

def gl(v):
    """A Blender (Z-up) vector in glTF's frame (Y-up): (x, z, -y)."""
    return Vector((v[0], v[2], -v[1]))


def bl(v):
    """A glTF vector in Blender's frame: (x, -z, y)."""
    return Vector((v[0], -v[2], v[1]))


def r4(v):
    return [round(float(x), 4) for x in v]


def to_linear(rgb):
    out = []
    for c in rgb:
        c = c / 255.0
        out.append(c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4)
    return tuple(out)


def gradient(t):
    """HOLE_GRADIENT at t (sRGB 0-255)."""
    t = min(1.0, max(0.0, t))
    for (t0, c0), (t1, c1) in zip(HOLE_GRADIENT, HOLE_GRADIENT[1:]):
        if t <= t1:
            k = (t - t0) / (t1 - t0)
            return tuple(a + (b - a) * k for a, b in zip(c0, c1))
    return HOLE_GRADIENT[-1][1]


def rng(seed):
    """The prototype's mulberry32: a function drawing floats in [0, 1)."""
    state = [seed & 0xFFFFFFFF]

    def draw():
        state[0] = (state[0] + 0x6D2B79F5) & 0xFFFFFFFF
        s = state[0]
        t = ((s ^ (s >> 15)) * (1 | s)) & 0xFFFFFFFF
        t = ((t + (((t ^ (t >> 7)) * (61 | t)) & 0xFFFFFFFF)) & 0xFFFFFFFF) ^ t
        return ((t ^ (t >> 14)) & 0xFFFFFFFF) / 4294967296.0

    return draw


def tree(root):
    return [root, *root.children_recursive]


def world_verts(obj):
    n = len(obj.data.vertices)
    co = np.empty(n * 3, dtype=np.float64)
    obj.data.vertices.foreach_get("co", co)
    m = np.array(obj.matrix_world)
    return co.reshape(n, 3) @ m[:3, :3].T + m[:3, 3]


def is_unrotated(obj):
    m = obj.matrix_world.to_3x3()
    return all(abs(m[i][j] - (1.0 if i == j else 0.0)) < 1e-5 for i in range(3) for j in range(3))


def lerp2(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)


def unit2(v):
    n = math.hypot(v[0], v[1])
    return (v[0] / n, v[1] / n) if n > 1e-12 else (1.0, 0.0)


class Hit:
    __slots__ = ("loc", "normal", "owner", "dist")

    def __init__(self, loc, normal, owner, dist):
        self.loc, self.normal, self.owner, self.dist = loc, normal, owner, dist


class Caster:
    """One BVH over some objects' world-space triangles (Blender's frame), remembering each triangle's object."""

    def __init__(self, objs):
        dg = bpy.context.evaluated_depsgraph_get()
        verts, polys, owner = [], [], []
        for obj in objs:
            ev = obj.evaluated_get(dg)
            me = ev.to_mesh()
            me.calc_loop_triangles()
            mw = obj.matrix_world.copy()
            base = len(verts)
            verts.extend(mw @ v.co for v in me.vertices)
            for lt in me.loop_triangles:
                polys.append((base + lt.vertices[0], base + lt.vertices[1], base + lt.vertices[2]))
                owner.append(obj.name)
            ev.to_mesh_clear()
        self.tree = BVHTree.FromPolygons(verts, polys, all_triangles=True)
        self.owner = owner

    def cast(self, origin, direction, dist=20.0):
        loc, nor, idx, d = self.tree.ray_cast(Vector(origin), Vector(direction).normalized(), dist)
        return None if loc is None else Hit(loc, nor, self.owner[idx], d)

    def front(self, x, z):
        """The first surface a ray from the front (the player's side, -Y) meets at world (x, z)."""
        return self.cast((x, -4.0, z), (0.0, 1.0, 0.0))


# ---- geometry helpers (ported from the prototype session's gate_helpers) ----

def new_faces(bm, before):
    return [f for f in bm.faces if f not in before]


def box(bm, size, center, index=0, bevel=0.0, segments=2):
    """A box, its edges bevelled; built in a bmesh of its own and appended (bevel's output order is only steady so)."""
    tmp = bmesh.new()
    verts = bmesh.ops.create_cube(tmp, size=1.0)["verts"]
    for v in verts:
        v.co = Vector((v.co.x * size[0], v.co.y * size[1], v.co.z * size[2])) + Vector(center)
    if bevel > 0:
        bmesh.ops.bevel(tmp, geom=list(tmp.edges) + list(tmp.verts), offset=bevel, segments=segments, affect="EDGES",
                        profile=0.5)
    for f in tmp.faces:
        f.material_index = index
    me = bpy.data.meshes.new("_box")
    tmp.to_mesh(me)
    tmp.free()
    bm.from_mesh(me)
    bpy.data.meshes.remove(me)


def cylinder(bm, r, depth, center, axis="Z", index=0, segments=20, r2=None):
    before = set(bm.faces)
    res = bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=segments, radius1=r,
                                radius2=r if r2 is None else r2, depth=depth)
    rot = {"Z": Matrix.Identity(3), "X": Matrix.Rotation(math.radians(90), 3, "Y"),
           "Y": Matrix.Rotation(math.radians(-90), 3, "X")}[axis]
    for v in res["verts"]:
        v.co = rot @ v.co + Vector(center)
    for f in new_faces(bm, before):
        f.material_index = index


def sphere(bm, r, center, index=0, squash=1.0, axis="Y", segs=12):
    """A UV sphere (poles on z), squashed along [axis]. Built here: bmesh's create_uvsphere orders its faces' loops
    differently from run to run, which would make the export differ."""
    rings = max(6, segs // 2)
    c = Vector(center)

    def place(x, y, z):
        v = Vector((x, y, z))
        if axis == "Y":
            v.y *= squash
        elif axis == "Z":
            v.z *= squash
        return bm.verts.new(v + c)

    top, bottom = place(0.0, 0.0, r), place(0.0, 0.0, -r)
    ring = []
    for i in range(1, rings):
        t = math.pi * i / rings
        ring.append([place(r * math.sin(t) * math.cos(2 * math.pi * j / segs), r * math.sin(t) * math.sin(2 * math.pi * j / segs),
                           r * math.cos(t)) for j in range(segs)])
    faces = []
    for j in range(segs):
        k = (j + 1) % segs
        faces.append(bm.faces.new((top, ring[0][j], ring[0][k])))
        for i in range(rings - 2):
            faces.append(bm.faces.new((ring[i][k], ring[i][j], ring[i + 1][j], ring[i + 1][k])))
        faces.append(bm.faces.new((ring[-1][k], ring[-1][j], bottom)))
    for f in faces:
        f.normal_update()
        if f.normal.dot(f.calc_center_median() - c) < 0:
            f.normal_flip()
        f.material_index = index


def box_uv(bm, tile, grain=0, faces=None):
    """Box-mapped UVs, [tile] meters per texture repeat, the grain axis (0 x, 1 y, 2 z) along u where it can be."""
    bm.normal_update()
    uvl = bm.loops.layers.uv.verify()
    for f in faces if faces is not None else bm.faces:
        n = f.normal
        ax = max(range(3), key=lambda i: abs(n[i]))
        axes = [i for i in range(3) if i != ax]
        if grain in axes:
            a, b = grain, [i for i in axes if i != grain][0]
        else:
            a, b = axes
        for loop in f.loops:
            p = loop.vert.co
            loop[uvl].uv = (p[a] / tile, p[b] / tile)


def face_front(bm, faces):
    """Turns flat faces to face the player (glTF +z, Blender -Y)."""
    for f in faces:
        f.normal_update()
        if f.normal.y > 0:
            f.normal_flip()


def mesh_object(name, bm, materials, location=(0.0, 0.0, 0.0), sharp_deg=38.0):
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    for m in materials:
        me.materials.append(m)
    me.shade_smooth()
    if sharp_deg is not None:
        me.set_sharp_from_angle(angle=math.radians(sharp_deg))
    obj = bpy.data.objects.new(name, me)
    bpy.data.collections[KIT_COLLECTION].objects.link(obj)
    obj.location = Vector(location)
    return obj


# ---- the gate ----

def load_gate():
    """Imports gate.glb into an empty scene and checks the hierarchy the facts rely on; returns gate.json."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(GATE_GLB))
    gate_info = json.loads(GATE_JSON.read_text(encoding="utf-8"))
    o = bpy.data.objects
    need = ["Gate", "GateFrame", "LeafL", "LeafR", "Hinge_L_up", "Hinge_L_low", "Hinges_R"]
    need += [f"Leaf{s}_planks_{c}" for s in "LR" for c in "abcd"]
    need += [n for _, roots, _ in LOCKS.values() for n in roots]
    missing = [n for n in need if n not in o]
    if missing:
        raise RuntimeError(f"gate.glb lacks {missing}")
    if o["Gate"].parent is not None or any(o[n].parent != o["Gate"] for n in ("GateFrame", "LeafL", "LeafR")):
        raise RuntimeError("gate.glb: expected Gate > GateFrame, LeafL, LeafR")
    if any(o[n].parent != o["GateFrame"] for n in ("Hinge_L_up", "Hinge_L_low", "Hinges_R")):
        raise RuntimeError("gate.glb: expected the hinges under GateFrame")
    hx = gate_info["floor"]["hingesX"]
    for name, x in (("LeafL", hx["left"]), ("LeafR", hx["right"])):
        m = o[name].matrix_world
        if (m.translation - Vector((x, 0.0, 0.0))).length > 1e-4 or not is_unrotated(o[name]):
            raise RuntimeError(f"gate.glb: {name} isn't unrotated at ({x}, 0, 0)")
    for name in ("Gate", "GateFrame"):
        if o[name].matrix_world.translation.length > 1e-6 or not is_unrotated(o[name]):
            raise RuntimeError(f"gate.glb: {name} isn't at the origin")
    for _, (part, _, _) in LOCKS.items():
        leaf = leaf_of(o[part])
        if leaf is None or not is_unrotated(o[part].parent):
            raise RuntimeError(f"gate.glb: {part} isn't on an unrotated leaf")
    return gate_info


def leaf_of(obj):
    while obj is not None and obj.name not in ("LeafL", "LeafR"):
        obj = obj.parent
    return obj


def bar(gate_info):
    """Slides the top bolt and the drawbar home (gate.json's travel, along their leaf's +x); the floor bolts rest down."""
    travel = gate_info["travel"]
    o = bpy.data.objects
    o["TopBolt_Bar"].location.x += travel["topBoltM"]
    o["Drawbar"].location.x += travel["drawbarM"]
    bpy.context.view_layer.update()
    return travel


# ---- measuring the panels ----

def clearance(points, covered):
    """Each point's distance to the nearest covered grid cell."""
    out = np.empty(len(points))
    for k in range(0, len(points), 256):
        d = points[k:k + 256, None, :] - covered[None, :, :]
        out[k:k + 256] = np.sqrt((d * d).sum(-1).min(1))
    return out


def components(mask):
    """4-connected components of a boolean grid: a label grid (0 = none) and the labels' sizes."""
    labels = np.zeros(mask.shape, dtype=np.int32)
    sizes = [0]
    for j, i in zip(*np.nonzero(mask)):
        if labels[j, i]:
            continue
        lab = len(sizes)
        sizes.append(0)
        stack = [(j, i)]
        labels[j, i] = lab
        while stack:
            a, b = stack.pop()
            sizes[lab] += 1
            for c, d in ((a + 1, b), (a - 1, b), (a, b + 1), (a, b - 1)):
                if 0 <= c < mask.shape[0] and 0 <= d < mask.shape[1] and mask[c, d] and not labels[c, d]:
                    labels[c, d] = lab
                    stack.append((c, d))
    return labels, sizes


def measure_panels(everything):
    o = bpy.data.objects
    panels = []
    for side, sign in (("L", -1.0), ("R", 1.0)):
        leaf = o["Leaf" + side]
        lx = leaf.matrix_world.translation.x
        planks = [o[f"Leaf{side}_planks_{c}"] for c in "abcd"]
        plank_names = {p.name for p in planks}
        frame_names = {n for n in (f"Leaf{side}_frame", f"Leaf{side}_edge") if n in o}
        surface = Caster(planks)
        for row, (ry0, ry1) in enumerate(PANEL_ROWS):
            index = len(panels)
            pid = f"p{side}{row + 1}"
            xa, xb = PANEL_X_TOP if row == 3 else PANEL_X
            gx0, gx1 = sorted((sign * xa * S, sign * xb * S))
            y0, y1 = ry0 * S, ry1 * S
            w, h = gx1 - gx0, y1 - y0
            xs = np.arange(gx0 - RING_M + GRID_M / 2, gx1 + RING_M, GRID_M)
            ys = np.arange(y0 - RING_M + GRID_M / 2, y1 + RING_M, GRID_M)
            free = np.zeros((len(ys), len(xs)), dtype=bool)
            inside = np.zeros_like(free)
            face, frame, covers = [], [], {}
            for j, y in enumerate(ys):
                for i, x in enumerate(xs):
                    ins = gx0 <= x <= gx1 and y0 <= y <= y1
                    inside[j, i] = ins
                    hit = everything.front(x, y)
                    if hit is None:
                        continue
                    if hit.owner in plank_names:
                        free[j, i] = True
                        if ins:
                            face.append(-hit.loc.y)
                    elif ins:
                        covers[hit.owner] = covers.get(hit.owner, 0) + 1
                    elif hit.owner in frame_names:
                        frame.append(-hit.loc.y)
            face = np.array(face)
            frame = np.array(frame)
            face_z = float(np.median(face))
            front_z = float(np.median(frame))
            covered = np.column_stack([np.meshgrid(xs, ys)[0][~free], np.meshgrid(xs, ys)[1][~free]])

            # The prototype's pickCenter, seeded, clear of its hardware list and of what the front rays found.
            seed = SEED + 1000 * (index + 1)
            draw = rng(seed)
            wm, hm = xb - xa, ry1 - ry0
            x0m = sign * (xa + xb) / 2 - wm / 2
            avoid = [((a - x0m) / wm - AVOID_PAD[0], (b - x0m) / wm + AVOID_PAD[0], (ry1 - d) / hm - AVOID_PAD[1],
                      (ry1 - c) / hm + AVOID_PAD[1])
                     for a, b, c, d in HARDWARE if b > x0m and a < x0m + wm and d > ry0 and c < ry1]
            pick = None
            for k in range(PICK_TRIES):
                u, v = 0.18 + 0.64 * draw(), 0.2 + 0.6 * draw()
                if any(a0 <= u <= a1 and b0 <= v <= b1 for a0, a1, b0, b1 in avoid):
                    continue
                cx, cy = gx0 + u * w, y1 - v * h
                cl = float(clearance(np.array([[cx, cy]]), covered)[0])
                if cl >= CLEAR_M:
                    pick = {"how": f"pickCenter, try {k + 1}", "u": u, "v": v, "x": cx, "y": cy, "clearanceM": cl}
                    break
            if pick is None:
                # The largest free strip: the biggest connected patch of planks with the clearance, its ridge.
                cells = np.argwhere(free & inside)
                pts = np.column_stack([xs[cells[:, 1]], ys[cells[:, 0]]])
                cl = clearance(pts, covered)
                ok = cl >= CLEAR_M
                if not ok.any():
                    ok = cl >= cl.max() * 0.999
                mask = np.zeros_like(free)
                mask[cells[ok, 0], cells[ok, 1]] = True
                labels, sizes = components(mask)
                big = int(np.argmax(sizes))
                in_big = labels[cells[:, 0], cells[:, 1]] == big
                ridge = in_big & (cl >= 0.9 * cl[in_big].max())
                order = sorted(np.nonzero(ridge)[0], key=lambda n: (pts[n, 0], pts[n, 1]))
                n = order[int(draw() * len(order))]
                strip = pts[in_big]
                pick = {"how": "largest free strip", "x": float(pts[n, 0]), "y": float(pts[n, 1]),
                        "clearanceM": float(cl[n]), "stripY": r4([strip[:, 1].min(), strip[:, 1].max()]),
                        "stripX": r4([strip[:, 0].min(), strip[:, 0].max()]), "stripCells": int(sizes[big])}
            cx, cy = pick["x"], pick["y"]
            ring = [(cx, cy)] + [(cx + CHECK_RING_M * math.cos(a), cy + CHECK_RING_M * math.sin(a))
                                 for a in np.linspace(0, 2 * math.pi, 8, endpoint=False)]
            sees = [everything.front(x, y) for x, y in ring]
            sees_planks = sum(1 for hit in sees if hit is not None and hit.owner in plank_names)
            if sees_planks < len(ring):
                raise RuntimeError(f"{pid}: the crack centre ({cx:.3f}, {cy:.3f}) doesn't see planks all round")
            strike_z = -sees[0].loc.y
            panels.append({
                "id": pid, "side": side, "row": row + 1, "leaf": leaf.name, "lx": lx, "seed": seed,
                "gx0": gx0, "gx1": gx1, "y0": y0, "y1": y1, "w": w, "h": h, "face_z": face_z, "front_z": front_z,
                "cx": cx, "cy": cy, "strike_z": strike_z, "pick": pick, "surface": surface, "plank_names": plank_names,
                "measured": {
                    "faceZ": {"p5": round(float(np.percentile(face, 5)), 4), "p50": round(face_z, 4),
                              "p95": round(float(np.percentile(face, 95)), 4), "rays": int(len(face))},
                    "frontZ": {"p25": round(float(np.percentile(frame, 25)), 4), "p50": round(front_z, 4),
                               "p75": round(float(np.percentile(frame, 75)), 4), "rays": int(len(frame))},
                    "coveredBy": dict(sorted(covers.items())),
                    "centre": {k: (round(v, 4) if isinstance(v, float) else v) for k, v in pick.items()},
                    "centreSeesPlanks": f"{sees_planks}/{len(ring)}",
                },
            })
    return panels


# ---- measuring the hinges and the locks ----

def circle_fit(pts, seed):
    """A circle through 2D points, robust to strays (RANSAC, then least squares on the inliers): (cx, cy, r, inliers)."""
    pts = np.asarray(pts)
    gen = np.random.default_rng(seed)
    best = None
    for _ in range(400):
        a, b, c = pts[gen.choice(len(pts), 3, replace=False)]
        m = np.array([[b[0] - a[0], b[1] - a[1]], [c[0] - a[0], c[1] - a[1]]]) * 2
        if abs(np.linalg.det(m)) < 1e-10:
            continue
        rhs = np.array([b @ b - a @ a, c @ c - a @ a])
        centre = np.linalg.solve(m, rhs)
        r = np.linalg.norm(a - centre)
        if not 0.02 <= r <= 0.07:
            continue
        inl = np.abs(np.linalg.norm(pts - centre, axis=1) - r) < 0.0015
        if best is None or inl.sum() > best[1].sum():
            best = (centre, inl)
    p = pts[best[1]]
    am = np.column_stack([p[:, 0], p[:, 1], np.ones(len(p))])
    sol = np.linalg.lstsq(am, -(p[:, 0] ** 2 + p[:, 1] ** 2), rcond=None)[0]
    cx, cy = -sol[0] / 2, -sol[1] / 2
    r = math.sqrt(cx * cx + cy * cy - sol[2])
    return float(cx), float(cy), float(r), int(best[1].sum())


def measure_hinges():
    """Each knuckle's top: the scratch's knuckle() box, then the barrel's axis from rays at its front and its top
    from rays down onto it (the box mixes in the strap and, on the right, the plate behind the knuckles)."""
    o = bpy.data.objects
    out = {}
    for hid, (key, mesh, ref) in HINGES.items():
        v = world_verts(o[mesh])
        if ref is not None:
            lo, hi = out[ref]["knuckle"]["zlo"] - KNUCKLE_PAD * S, out[ref]["knuckle"]["zhi"] + KNUCKLE_PAD * S
            v = v[(v[:, 2] >= lo) & (v[:, 2] <= hi)]
        lo, hi = v.min(0), v.max(0)
        knuckle = {"x": float((lo[0] + hi[0]) / 2), "y": float((lo[1] + hi[1]) / 2), "zlo": float(lo[2]), "zhi": float(hi[2])}
        cast = Caster([o[mesh]])
        pts = []
        for dz in BARREL_RAYS_M:
            for x in np.arange(lo[0] - 0.005, hi[0] + 0.005, 0.0015):
                hit = cast.front(x, hi[2] - dz)
                if hit is not None:
                    pts.append((hit.loc.x, hit.loc.y))
        cx, cy, r, inliers = circle_fit(pts, SEED + len(out))
        tops = []
        for ax, ay in ((0, 0), (0.5, 0), (-0.5, 0), (0, 0.5), (0, -0.5)):
            hit = cast.cast((cx + ax * r, cy + ay * r, hi[2] + 0.06), (0.0, 0.0, -1.0), 0.2)
            if hit is not None:
                tops.append(hit.loc.z)
        top = float(np.median(tops))
        out[hid] = {"key": key, "knuckle": knuckle, "barrel": (cx, cy, r, inliers, len(pts)), "top": top,
                    "rest": gl((cx, cy, top))}
    return out


def measure_locks(everything):
    o = bpy.data.objects
    out = {}
    for lid, (part, roots, anchor) in LOCKS.items():
        leaf = leaf_of(o[part])
        objs = [m for r in roots for m in tree(o[r]) if m.type == "MESH"]
        pts = np.concatenate([world_verts(m) for m in objs])
        lo, hi = pts.min(0), pts.max(0)
        lo[2] = max(lo[2], 0.0)  # clipped at the floor
        lp = leaf.matrix_world.translation
        c = gl(Vector(((lo + hi) / 2).tolist()) - lp)
        size = [hi[0] - lo[0], hi[2] - lo[2], hi[1] - lo[1]]
        a = o[part].matrix_world @ bl(Vector(anchor) * S)
        hit = Caster(objs).front(a.x, a.z)
        strike_b = Vector((a.x, hit.loc.y, a.z)) if hit is not None else a
        out[lid] = {"node": leaf.name, "part": part, "box": {"center": r4(c), "size": r4(size)},
                    "strike": r4(gl(strike_b - lp)), "anchor": r4(gl(a - lp)), "hit": hit.owner if hit else None}
    return out


# ---- materials and the wood texture ----

def wood_pixels():
    """The prototype session's seamless wood (grain along u), coloured from the door's measured planks."""
    n = WOOD_PX

    def periodic_noise(gx, gy, seed):
        r = np.random.default_rng(seed)
        lat = r.random((gy, gx)).astype(np.float32)
        tx = (np.arange(n, dtype=np.float32) + 0.5) * gx / n
        ty = (np.arange(n, dtype=np.float32) + 0.5) * gy / n
        x0 = np.floor(tx).astype(int) % gx
        x1 = (x0 + 1) % gx
        fx = tx - np.floor(tx)
        y0 = np.floor(ty).astype(int) % gy
        y1 = (y0 + 1) % gy
        fy = ty - np.floor(ty)
        fx = fx * fx * fx * (fx * (fx * 6 - 15) + 10)
        fy = fy * fy * fy * (fy * (fy * 6 - 15) + 10)
        a = lat[np.ix_(y0, x0)]
        b = lat[np.ix_(y0, x1)]
        c = lat[np.ix_(y1, x0)]
        d = lat[np.ix_(y1, x1)]
        fx = fx[None, :]
        fy = fy[:, None]
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy

    def fbm(grids, seed, gain=0.55):
        out = np.zeros((n, n), np.float32)
        amp, tot = 1.0, 0.0
        for k, (gx, gy) in enumerate(grids):
            out += amp * periodic_noise(gx, gy, seed + 17 * k)
            tot += amp
            amp *= gain
        return out / tot

    def norm(a):
        lo, hi = np.percentile(a, 1), np.percentile(a, 99)
        return np.clip((a - lo) / (hi - lo + 1e-6), 0, 1)

    yy = (np.arange(n, dtype=np.float32) + 0.5)[:, None] / n
    warp = fbm([(2, 6), (4, 12), (8, 24)], 3)
    rings = 0.5 + 0.5 * np.sin(2 * math.pi * (yy * 9 + 1.6 * warp))
    fine = 0.5 + 0.5 * np.sin(2 * math.pi * (yy * 46 + 0.8 * fbm([(4, 24), (8, 48)], 9)))
    streak = norm(fbm([(1, 32), (2, 64), (4, 128)], 21))
    mott = norm(fbm([(3, 3), (6, 6)], 33))
    lum = norm(0.38 * rings ** 2.2 + 0.22 * fine + 0.28 * streak + 0.12 * mott)
    xs = [0.0, 0.05, 0.25, 0.5, 0.75, 0.95, 1.0]
    p = PLANK_LUM_PCT
    ys = [p[5] * 0.8, p[5], p[25], p[50], p[75], p[95], p[95] * 1.06]
    wood_lum = np.interp(lum, np.quantile(lum, xs), ys)
    mean = np.array(PLANK_MEAN)
    hue = mean / (mean @ np.array([0.2126, 0.7152, 0.0722]))
    return np.clip(wood_lum[..., None] * hue[None, None, :] / 255.0, 0, 1).astype(np.float32)


def material(name, base=(0.0, 0.0, 0.0), metallic=0.0, rough=0.5, emission=None, image=None):
    m = bpy.data.materials.new(name)
    nt = m.node_tree
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (*base, 1.0)
    b.inputs["Metallic"].default_value = metallic
    b.inputs["Roughness"].default_value = rough
    b.inputs["IOR"].default_value = 1.5
    if emission is not None:
        b.inputs["Emission Color"].default_value = (*emission, 1.0)
        b.inputs["Emission Strength"].default_value = 1.0
    if image is not None:
        tex = nt.nodes.new("ShaderNodeTexImage")
        tex.image = image
        tex.extension = "REPEAT"
        nt.links.new(tex.outputs["Color"], b.inputs["Base Color"])
    m.diffuse_color = (*(emission if emission is not None else base), 1.0)
    return m


def make_materials():
    rgb = wood_pixels()
    img = bpy.data.images.new("breach_wood", WOOD_PX, WOOD_PX, alpha=False)
    img.colorspace_settings.name = "sRGB"
    rgba = np.concatenate([rgb, np.ones((WOOD_PX, WOOD_PX, 1), np.float32)], axis=2)[::-1]
    img.pixels.foreach_set(np.ascontiguousarray(rgba).ravel())
    img.file_format = "JPEG"
    img.pack()
    mats = {
        "wood": material("breach_wood", (0.18, 0.09, 0.05), 0.0, WOOD_ROUGH, image=img),
        "iron": material("breach_iron", *IRON),
        "iron_worn": material("breach_iron_worn", *IRON_WORN),
        "steel": material("breach_steel", *STEEL),
        "crack": material("breach_crack", to_linear(CRACK_RGB), 0.0, 0.95),
        "crack_edge": material("breach_crack_edge", to_linear(CRACK_EDGE_RGB), 0.0, 0.9),
        "rim": material("breach_hole_rim", to_linear(RIM_RGB), 0.0, 0.9),
        "tooth": material("breach_hole_teeth", to_linear(TOOTH_RGB), 0.0, 0.85),
    }
    for k, t in enumerate(HOLE_BAND_T):
        mats[f"glow{k}"] = material(f"breach_hole_glow_{k}", (0.0, 0.0, 0.0), 0.0, 1.0, emission=to_linear(gradient(t)))
    stats = {"woodMean255": r4((rgb.reshape(-1, 3).mean(0) * 255)), "woodPx": WOOD_PX}
    return mats, stats


# ---- the templates and the pins ----

def build_templates(mats):
    out = {}
    # Board: lies flat on the door, its thickness along glTF z (Blender y), its length along x; centred.
    bm = bmesh.new()
    box(bm, (BOARD[0] * S, BOARD[1] * S, BOARD[2] * S), (0, 0, 0), index=0, bevel=BOARD_BEVEL * S, segments=2)
    box_uv(bm, BOARD[0] * S, grain=0)
    out["Board"] = mesh_object("Board", bm, [mats["wood"]])

    # Nail: its head's underside at the origin, the shank into the door (glTF -z, Blender +y).
    bm = bmesh.new()
    cylinder(bm, 0.0042 * S, 0.0016 * S, (0, -0.0008 * S, 0), axis="Y", index=0, segments=14)
    sphere(bm, 0.0040 * S, (0, -0.0016 * S, 0), index=0, squash=0.45, segs=12)
    cylinder(bm, 0.0012 * S, 0.018 * S, (0, 0.009 * S, 0), axis="Y", index=0, segments=8, r2=0.0006 * S)
    out["Nail"] = mesh_object("Nail", bm, [mats["iron_worn"]])

    # Hammer: the grip's end at the origin, the handle up (+z), the head's striking face toward +x.
    bm = bmesh.new()
    cylinder(bm, 0.0046 * S, 0.104 * S, (0, 0, 0.052 * S), axis="Z", index=0, segments=12, r2=0.0040 * S)
    box(bm, (0.034 * S, 0.012 * S, 0.014 * S), (0.004 * S, 0, 0.104 * S), index=1, bevel=0.0016 * S)
    cylinder(bm, 0.0072 * S, 0.006 * S, (0.024 * S, 0, 0.104 * S), axis="X", index=1, segments=14)
    box(bm, (0.012 * S, 0.010 * S, 0.010 * S), (-0.018 * S, 0, 0.104 * S), index=1, bevel=0.0012 * S)
    box_uv(bm, 0.06 * S, grain=2, faces=[f for f in bm.faces if f.material_index == 0])
    out["Hammer"] = mesh_object("Hammer", bm, [mats["wood"], mats["iron"]])

    # Axe head: a bearded blade in the YZ plane, its edge toward the player; the origin on the haft's axis (the eye).
    bm = bmesh.new()
    blade = [(0.004, 0.012), (-0.020, 0.018), (-0.046, 0.030), (-0.054, 0.010), (-0.056, -0.012), (-0.050, -0.034),
             (-0.036, -0.040), (-0.022, -0.020), (-0.008, -0.010), (0.004, -0.010)]
    shift = AXE_EYE_Y
    front = [bm.verts.new((-0.003 * S, (y - shift) * S, z * S)) for y, z in blade]
    back = [bm.verts.new((0.003 * S, (y - shift) * S, z * S)) for y, z in blade]
    edge_y = min(y for y, _ in blade) - shift
    for v in front + back:  # the blade thins toward its edge
        k = (v.co.y / S) / edge_y if v.co.y < 0 else 0.0
        v.co.x *= 1.0 - 0.75 * max(0.0, min(1.0, k)) ** 1.5
    faces = [bm.faces.new(front), bm.faces.new(list(reversed(back)))]
    for i in range(len(blade)):
        j = (i + 1) % len(blade)
        faces.append(bm.faces.new((front[i], front[j], back[j], back[i])))
    bmesh.ops.recalc_face_normals(bm, faces=faces)
    cylinder(bm, 0.0085 * S, 0.024 * S, (0, 0, 0), axis="Z", index=0, segments=16)  # the eye
    cylinder(bm, 0.0062 * S, 0.05 * S, (0, 0, 0), axis="Z", index=1, segments=12)  # the haft's stub through it
    box_uv(bm, 0.06 * S, grain=2, faces=[f for f in bm.faces if f.material_index == 1])
    out["AxeHead"] = mesh_object("AxeHead", bm, [mats["steel"], mats["wood"]])
    return out


def pin_bmesh():
    """A hinge pin: the origin at its head's base (on the knuckle's top), the shaft down into the knuckle."""
    bm = bmesh.new()
    length = PIN["length"] * S
    cylinder(bm, PIN["shaft"] * S, length, (0, 0, -length / 2), axis="Z", index=0, segments=14)
    sphere(bm, PIN["head"] * S, (0, 0, PIN["head_z"] * S), index=0, squash=PIN["squash"], axis="Z", segs=14)
    cylinder(bm, PIN["collar"] * S, PIN["collar_h"] * S, (0, 0, PIN["collar_z"] * S), axis="Z", index=0, segments=16)
    return bm


# ---- cracks, splinters and holes ----

def crack_paths(draw, x, y, direction, length, depth, factor, out, level=0):
    """The prototype's crackPath (canvas pixels, y down): appends (points, width factor, branch depth)."""
    a = direction
    pts = [(x, y)]
    steps = 5 + int(draw() * 5)
    for _ in range(steps):
        a += (draw() - 0.5) * 0.9
        seg = length / steps * (0.7 + draw() * 0.6)
        x += math.cos(a) * seg
        y += math.sin(a) * seg
        pts.append((x, y))
        if depth > 0 and draw() < BRANCH_CHANCE:
            turn = (1 if draw() < 0.5 else -1) * (0.6 + draw() * 0.6)
            crack_paths(draw, x, y, a + turn, length * 0.45, depth - 1, factor * 0.6, out, level + 1)
    out.append((pts, factor, level))


def seg_cross(a, b, p, q):
    rx, ry = b[0] - a[0], b[1] - a[1]
    sx, sy = q[0] - p[0], q[1] - p[1]
    den = rx * sy - ry * sx
    if abs(den) < 1e-14:
        return None
    qx, qy = p[0] - a[0], p[1] - a[1]
    t = (qx * sy - qy * sx) / den
    u = (qx * ry - qy * rx) / den
    return t if 0.0 < t < 1.0 and 0.0 <= u <= 1.0 else None


def in_poly(pt, poly):
    x, y = pt
    inside = False
    for i in range(len(poly)):
        x1, y1 = poly[i]
        x2, y2 = poly[(i + 1) % len(poly)]
        if (y1 > y) != (y2 > y) and x < x1 + (y - y1) * (x2 - x1) / (y2 - y1):
            inside = not inside
    return inside


def clip_runs(pts, ws, rect, hole=None):
    """A polyline (gate x, y) with full widths cut to its parts inside [rect] and outside the polygon [hole]: runs of
    points, widths and the path parameter (0 at its start, 1 at its end)."""
    x0, x1, y0, y1 = rect
    lengths = [0.0]
    for a, b in zip(pts, pts[1:]):
        lengths.append(lengths[-1] + math.dist(a, b))
    total = lengths[-1] or 1.0
    runs, cur = [], None
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        ts = {0.0, 1.0}
        dx, dy = b[0] - a[0], b[1] - a[1]
        for bound, d, start in ((x0, dx, a[0]), (x1, dx, a[0]), (y0, dy, a[1]), (y1, dy, a[1])):
            if abs(d) > 1e-12 and 0.0 < (bound - start) / d < 1.0:
                ts.add((bound - start) / d)
        if hole:
            for k in range(len(hole)):
                t = seg_cross(a, b, hole[k], hole[(k + 1) % len(hole)])
                if t is not None:
                    ts.add(t)
        ts = sorted(ts)
        for ta, tb in zip(ts, ts[1:]):
            if tb - ta < 1e-9:
                continue
            m = lerp2(a, b, (ta + tb) / 2)
            if not (x0 <= m[0] <= x1 and y0 <= m[1] <= y1) or (hole and in_poly(m, hole)):
                if cur:
                    runs.append(cur)
                    cur = None
                continue
            wa, wb = ws[i] + (ws[i + 1] - ws[i]) * ta, ws[i] + (ws[i + 1] - ws[i]) * tb
            sa = (lengths[i] + (lengths[i + 1] - lengths[i]) * ta) / total
            sb = (lengths[i] + (lengths[i + 1] - lengths[i]) * tb) / total
            if cur is None:
                cur = {"p": [lerp2(a, b, ta)], "w": [wa], "s": [sa]}
            cur["p"].append(lerp2(a, b, tb))
            cur["w"].append(wb)
            cur["s"].append(sb)
    if cur:
        runs.append(cur)
    return runs


def refine(run, surf):
    """Splits a run's segments longer than SEG_MAX_M, and where the planks under them aren't flat."""
    cache = {}

    def z(pt):
        key = (round(pt[0], 6), round(pt[1], 6))
        if key not in cache:
            cache[key] = surf(pt[0], pt[1])
        return cache[key]

    out = {"p": [run["p"][0]], "w": [run["w"][0]], "s": [run["s"][0]]}

    def bent(a, wa, b, wb):
        """Whether the planks under the segment's middle, or under its edges' middles, leave the straight line."""
        t = unit2((b[0] - a[0], b[1] - a[1]))
        nx, ny = -t[1], t[0]
        for k in (0.0, 1.0, -1.0):
            pa = (a[0] + nx * wa / 2 * k, a[1] + ny * wa / 2 * k)
            pb = (b[0] + nx * wb / 2 * k, b[1] + ny * wb / 2 * k)
            za, zb, zm = z(pa), z(pb), z(lerp2(pa, pb, 0.5))
            if za is None or zb is None or zm is None:
                if not (za is None and zb is None and zm is None):
                    return True
            elif abs(zm - (za + zb) / 2) > FLAT_TOL_M:
                return True
        return False

    def split(a, wa, sa, b, wb, sb, depth):
        length = math.dist(a, b)
        m = lerp2(a, b, 0.5)
        if depth < 8 and (length > SEG_MAX_M or (length > SEG_MIN_M and bent(a, wa, b, wb))):
            wm, sm = (wa + wb) / 2, (sa + sb) / 2
            split(a, wa, sa, m, wm, sm, depth + 1)
            split(m, wm, sm, b, wb, sb, depth + 1)
        else:
            out["p"].append(b)
            out["w"].append(wb)
            out["s"].append(sb)

    p, w, s = run["p"], run["w"], run["s"]
    for i in range(len(p) - 1):
        split(p[i], w[i], s[i], p[i + 1], w[i + 1], s[i + 1], 0)
    return out


def ribbon(bm, run, surf, raise_m, index, local, tip):
    """A flat strip along a run on the planks, [raise_m] above them; ends in a point at the path's end."""
    pts, ws = [run["p"][0]], [run["w"][0]]
    for q, wq in zip(run["p"][1:], run["w"][1:]):
        if math.dist(q, pts[-1]) > 1e-4:
            pts.append(q)
            ws.append(wq)
        else:
            ws[-1] = wq
    n = len(pts)
    if n < 2:
        return []
    rows = []

    def vert(q):
        z = surf(*q)
        return None if z is None else bm.verts.new(local((q[0], q[1], z + raise_m)))

    for i in range(n):
        if i == 0:
            t, miter = unit2((pts[1][0] - pts[0][0], pts[1][1] - pts[0][1])), 1.0
        elif i == n - 1:
            t, miter = unit2((pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1])), 1.0
        else:
            t1 = unit2((pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]))
            t2 = unit2((pts[i + 1][0] - pts[i][0], pts[i + 1][1] - pts[i][1]))
            t = unit2((t1[0] + t2[0], t1[1] + t2[1]))
            miter = 1.0 / max(0.5, t[0] * t2[0] + t[1] * t2[1])
        nx, ny = -t[1], t[0]
        hw = ws[i] / 2 * miter
        if tip and i == n - 1:
            row = (vert(pts[i]),)
        else:
            row = (vert((pts[i][0] + nx * hw, pts[i][1] + ny * hw)), vert((pts[i][0] - nx * hw, pts[i][1] - ny * hw)))
        if any(v is None for v in row):
            for v in row:
                if v is not None:
                    bm.verts.remove(v)
            row = None
        rows.append(row)
    faces = []
    for a, b in zip(rows, rows[1:]):
        if a is None or b is None or len(a) == 1:
            continue
        f = bm.faces.new((a[0], a[1], b[0]) if len(b) == 1 else (a[0], a[1], b[1], b[0]))
        f.material_index = index
        faces.append(f)
    for row in rows:  # rows left without a face (between two voids)
        for v in row or ():
            if not v.link_faces:
                bm.verts.remove(v)
    face_front(bm, faces)
    return faces


def splinter_shapes():
    """The prototype session's three splinters (seeded as there): outlines in (Blender y, z), the root at y = 0 and
    the tip toward the viewer (-y), in meters."""
    rnd = np.random.default_rng(4)
    shapes = {}
    for tag, (length, width) in SPLINTER_SHAPES.items():
        length, width = length * S, width * S
        pts = []
        for i in range(6):
            t = i / 5
            w = width * (1 - t) ** 0.7 * (0.7 + 0.6 * rnd.random())
            pts.append((-t * length, w / 2 + rnd.normal(0, width * 0.08)))
        shapes[tag] = pts + [(y, -w * (0.6 + 0.5 * rnd.random())) for (y, w) in reversed(pts[:-1])]
    return shapes


def add_splinter(bm, outline, turn, root, local, index):
    """One splinter: glTF-local (x across its thickness, y its width, z its length toward the player), turned by
    [turn] and stood at [root] (gate frame, glTF)."""
    half = SPLINTER_THICK * S / 2
    uvl = bm.loops.layers.uv.verify()
    rings = []
    for side in (-half, half):
        ring = []
        for yb, zb in outline:
            p = Vector((side, zb, -yb))
            q = turn @ p + Vector(root)
            ring.append((bm.verts.new(local(q)), (p.z / (SPLINTER_TILE * S), p.y / (SPLINTER_TILE * S))))
        rings.append(ring)
    faces = [bm.faces.new([v for v, _ in rings[0]]), bm.faces.new([v for v, _ in reversed(rings[1])])]
    n = len(outline)
    for i in range(n):
        j = (i + 1) % n
        faces.append(bm.faces.new((rings[0][i][0], rings[0][j][0], rings[1][j][0], rings[1][i][0])))
    bmesh.ops.recalc_face_normals(bm, faces=faces)
    uv_of = {v: uv for ring in rings for v, uv in ring}
    for f in faces:
        f.material_index = index
        for loop in f.loops:
            loop[uvl].uv = uv_of[loop.vert]
    return faces


def lift_ribbons(bm, origin_b, panel):
    """Lifts ribbon vertices wherever the planks rise into a face between them (sampled at the face's centre and its
    edges' middles) to keep LIFT_ABOVE_M over them; gaps between planks stay bridged. Returns (vertices, most lift)."""
    surface = panel["surface"]
    lifts = {}
    for f in bm.faces:
        if f.material_index not in (0, 1):
            continue
        vs = list(f.verts)
        for group in [vs] + [(vs[i], vs[(i + 1) % len(vs)]) for i in range(len(vs))]:
            p = sum((v.co for v in group), Vector()) / len(group) + origin_b
            hit = surface.front(p.x, p.z)
            if hit is None or -hit.loc.y < panel["face_z"] - BRIDGE_BELOW_M:
                continue
            need = -hit.loc.y + LIFT_ABOVE_M - (-p.y)
            if need > 0:
                for v in group:
                    lifts[v] = max(lifts.get(v, 0.0), need)
    for v, d in lifts.items():
        v.co.y -= d
    return len(lifts), max(lifts.values(), default=0.0)


def check_ribbons(bm, origin_b, panel, everything):
    """Samples the ribbons' faces that the player can see (nothing of the gate in front of them): their height above
    the real planks, and slanted rays (SLANTS_DEG off the face's normal) that would meet the planks before them."""
    surface = panel["surface"]
    slants = []
    for deg in SLANTS_DEG:
        s, c = math.sin(math.radians(deg)), math.cos(math.radians(deg))
        slants += [bl((s, 0, c)), bl((-s, 0, c)), bl((0, s, c)), bl((0, -s, c))]
    res = {"faces": 0, "seen": 0, "slantRays": 0, "sunk": 0, "minAboveM": 1.0, "maxDevM": 0.0, "bridged": 0,
           "maxBridgeM": 0.0} | {f"sunk{int(deg)}": 0 for deg in SLANTS_DEG}
    for f in bm.faces:
        if f.material_index not in (0, 1):
            continue
        res["faces"] += 1
        raise_m = CRACK_RAISE_M if f.material_index == 0 else EDGE_RAISE_M
        c = f.calc_center_median() + origin_b
        if everything.cast(c, (0.0, -1.0, 0.0), 5.0) is not None:
            continue
        res["seen"] += 1
        cz = -c.y
        hit = surface.cast(c + Vector((0.0, -0.05, 0.0)), (0.0, 1.0, 0.0), 0.3)
        if hit is None or -hit.loc.y < panel["face_z"] - BRIDGE_BELOW_M:
            res["bridged"] += 1
            if hit is not None:
                res["maxBridgeM"] = max(res["maxBridgeM"], cz - (-hit.loc.y))
        else:
            above = cz - (-hit.loc.y)
            res["minAboveM"] = min(res["minAboveM"], above)
            res["maxDevM"] = max(res["maxDevM"], abs(above - raise_m))
        for k, d in enumerate(slants):
            res["slantRays"] += 1
            if surface.cast(c + d * 0.3, -d, 0.3 - 1e-4) is not None:
                res["sunk"] += 1
                res[f"sunk{int(SLANTS_DEG[k // 4])}"] += 1
    return res


def build_panel(panel, mats, shapes, everything):
    """The panel's three crack nodes and its hole node, placed on its leaf; returns their records."""
    pid, lx = panel["id"], panel["lx"]
    gx0, gx1, y0, y1, w, h = (panel[k] for k in ("gx0", "gx1", "y0", "y1", "w", "h"))
    cx, cy, face_z = panel["cx"], panel["cy"], panel["face_z"]
    surface = panel["surface"]

    def surf(x, y):
        """The plank face under (x, y), gaps between planks bridged; None where the planks are missing or fall away."""
        hit = surface.front(x, y)
        if hit is None or -hit.loc.y < face_z - VOID_BELOW_M:
            return None
        return max(-hit.loc.y, face_z - BRIDGE_BELOW_M)

    # The canvas: the panel's rect, CANVAS_PX wide, y down (as drawPanel's).
    sx = w / CANVAS_PX
    ch = round(CANVAS_PX * h / w)
    sy = h / ch
    cxp, cyp = (cx - gx0) / sx, (y1 - cy) / sy
    draw = rng(panel["seed"] + 1)
    base = []
    for slot in range(SLOTS):
        direction = 2 * math.pi * slot / SLOTS + draw() * 0.8
        length = CANVAS_PX * (0.25 + 0.3 * draw())
        paths = []
        crack_paths(draw, cxp, cyp, direction, length, 2, 1.0, paths)
        base.append(paths)

    # The hole's outline (drawPanel's 18-gon), its rings, and its plane above the planks.
    hdraw = rng(panel["seed"] + 3)
    rad = HOLE_RAD * min(w, h)
    outline = []
    for i in range(HOLE_POINTS):
        a = 2 * math.pi * i / HOLE_POINTS
        rr = rad * (0.55 + 0.45 * hdraw()) * (1.0 if i % 2 else HOLE_SPIKE)
        outline.append((math.cos(a) * rr * HOLE_STRETCH_X, -math.sin(a) * rr))
    rings = [outline] + [[(x * s * (1 + (hdraw() - 0.5) * HOLE_RING_JITTER), y * s * (1 + (hdraw() - 0.5) * HOLE_RING_JITTER))
                          for x, y in outline] for s in HOLE_RINGS[1:]]
    reach = max(math.hypot(*p) for p in outline) * HOLE_BREACH + HOLE_RIM_PX * sx * HOLE_BREACH
    zs = [surf(x, y) for x in np.arange(cx - reach, cx + reach, 0.02) for y in np.arange(cy - reach, cy + reach, 0.02)
          if math.hypot(x - cx, y - cy) <= reach]
    zs = [z for z in zs if z is not None]
    plane = max(float(np.percentile(zs, 99.5)), face_z) + HOLE_ABOVE_M  # raised over level 3's cracks below
    trim = [(cx + x * HOLE_TRIM, cy + y * HOLE_TRIM) for x, y in outline]

    records = []
    crack_origin = (cx, cy, panel["strike_z"])
    origin_b = bl(crack_origin)

    def local(g):
        return bl((g[0] - crack_origin[0], g[1] - crack_origin[1], g[2] - crack_origin[2]))

    checks = {}
    over_hole = 0.0
    for level in (1, 2, 3):
        name = f"Crack_{pid}_{level}"
        bm = bmesh.new()
        grow = LENGTH_GROW[level]
        hole = trim if level == 3 else None
        for slot in LEVEL_SLOTS[level]:
            for pts_px, factor, depth in base[slot]:
                n = len(pts_px)
                pts = [(gx0 + (cxp + grow * (px - cxp)) * sx, y1 - (cyp + grow * (py - cyp)) * sy) for px, py in pts_px]
                wpx = [max(0.6, WIDTH_PX[level] * factor * (1 - i / n) + 0.4) for i in range(n)]
                wpx[0] = wpx[1]
                widths = [v * sx for v in wpx]
                variants = [(pts, 0, CRACK_RAISE_M)]
                if depth <= EDGE_MAX_DEPTH:
                    off = (EDGE_OFFSET_PX * sx, -EDGE_OFFSET_PX * sy)
                    variants.append(([(x + off[0], y + off[1]) for x, y in pts], 1, EDGE_RAISE_M))
                for vpts, index, raise_m in variants:
                    for run in clip_runs(vpts, widths, (gx0, gx1, y0, y1), hole):
                        tip = run["s"][-1] > 0.999
                        if tip:
                            run["w"][-1] *= TIP_WIDTH
                        ribbon(bm, refine(run, surf), surf, raise_m, index, local, tip)
        # Splinters: the prototype's addSplinters, from the planks round the centre, sticking out toward the player.
        sdraw = rng(panel["seed"] + 7)
        placed, tries = 0, 0
        while placed < SPLINTERS[level] and tries < SPLINTERS[level] + 12:
            tries += 1
            kind = "ABC"[placed % 3]
            x = cx + (sdraw() - 0.5) * SPLINTER_SPREAD[0] * S
            y = cy + (sdraw() - 0.5) * SPLINTER_SPREAD[1] * S
            rx, ry, rz = (sdraw() - 0.5) * SPLINTER_TILT, (sdraw() - 0.5) * SPLINTER_TILT, sdraw() * 2 * math.pi
            hit = everything.front(x, y)
            if hit is None or hit.owner not in panel["plank_names"]:
                continue
            turn = Matrix.Rotation(rx, 3, "X") @ Matrix.Rotation(ry, 3, "Y") @ Matrix.Rotation(rz, 3, "Z")
            add_splinter(bm, shapes[kind], turn, (x, y, -hit.loc.y - SPLINTER_EMBED_M), local, 2)
            placed += 1
        lifted = [lift_ribbons(bm, origin_b, panel) for _ in range(LIFT_PASSES)]
        checks[level] = check_ribbons(bm, origin_b, panel, everything)
        checks[level]["liftedVerts"] = lifted[0][0]
        checks[level]["mostLiftM"] = max(d for _, d in lifted)
        if level == 3:
            # The hole's plane clears level 3's ribbons under its breach-sized footprint.
            for v in bm.verts:
                g = gl(v.co + origin_b)
                if math.hypot(g.x - cx, g.y - cy) < reach and not any(f.material_index == 2 for f in v.link_faces):
                    over_hole = max(over_hole, g.z + HOLE_OVER_CRACKS_M - plane)
            plane += max(0.0, over_hole)
        mats_list = [mats["crack"], mats["crack_edge"]] + ([mats["wood"]] if SPLINTERS[level] else [])
        obj = mesh_object(name, bm, mats_list, location=bl((cx - lx, cy, panel["strike_z"])))
        records.append({"name": name, "obj": obj, "translation": (cx - lx, cy, panel["strike_z"]), "splinters": placed})

    # The hole: concentric irregular glowing bands, the dark rim, the tan teeth; flat, on its own plane.
    bm = bmesh.new()
    faces = []
    verts = [[bm.verts.new(bl((x, y, 0.0))) for x, y in ring] for ring in rings]
    n = HOLE_POINTS
    for k in range(len(rings) - 1):
        for i in range(n):
            j = (i + 1) % n
            f = bm.faces.new((verts[k][i], verts[k][j], verts[k + 1][j], verts[k + 1][i]))
            f.material_index = k
            faces.append(f)
    centre = bm.verts.new((0.0, 0.0, 0.0))
    for i in range(n):
        f = bm.faces.new((verts[-1][i], verts[-1][(i + 1) % n], centre))
        f.material_index = len(rings) - 1
        faces.append(f)
    hw = HOLE_RIM_PX / 2 * sx
    rim_rows = []
    for i in range(n):
        p, prev, nxt = outline[i], outline[i - 1], outline[(i + 1) % n]
        t = unit2((nxt[0] - prev[0], nxt[1] - prev[1]))
        nrm = (t[1], -t[0])
        if nrm[0] * p[0] + nrm[1] * p[1] < 0:
            nrm = (-nrm[0], -nrm[1])
        rim_rows.append((bm.verts.new(bl((p[0] - nrm[0] * hw, p[1] - nrm[1] * hw, RIM_RAISE_M))),
                         bm.verts.new(bl((p[0] + nrm[0] * hw, p[1] + nrm[1] * hw, RIM_RAISE_M)))))
    for i in range(n):
        a, b = rim_rows[i], rim_rows[(i + 1) % n]
        f = bm.faces.new((a[0], a[1], b[1], b[0]))
        f.material_index = len(rings)
        faces.append(f)
    for i in range(0, n, 2):
        p = outline[i]
        rd = unit2(p)
        tg = (-rd[1], rd[0])
        a = (p[0] + tg[0] * TOOTH_HALF_PX * sx, p[1] + tg[1] * TOOTH_HALF_PX * sx)
        b = (p[0] - tg[0] * TOOTH_HALF_PX * sx, p[1] - tg[1] * TOOTH_HALF_PX * sx)
        tip = (p[0] - rd[0] * TOOTH_LEN_PX * sx, p[1] - rd[1] * TOOTH_LEN_PX * sx)
        f = bm.faces.new([bm.verts.new(bl((q[0], q[1], TOOTH_RAISE_M))) for q in (a, b, tip)])
        f.material_index = len(rings) + 1
        faces.append(f)
    face_front(bm, faces)
    name = f"Hole_{pid}"
    hole_mats = [mats[f"glow{k}"] for k in range(len(rings))] + [mats["rim"], mats["tooth"]]
    obj = mesh_object(name, bm, hole_mats, location=bl((cx - lx, cy, plane)), sharp_deg=None)
    records.append({"name": name, "obj": obj, "translation": (cx - lx, cy, plane)})
    extra = {"holeRadiusM": round(rad, 4), "holeReachM": round(max(math.hypot(*p) for p in outline), 4),
             "holePlaneZ": round(plane, 4), "holePlaneRaisedForCracksM": round(max(0.0, over_hole), 5),
             "cracks": {f"level{k}": {kk: (round(vv, 5) if isinstance(vv, float) else vv) for kk, vv in c.items()}
                        for k, c in checks.items()}}
    return records, extra


# ---- export and checks ----

def export_kit(objs):
    bpy.ops.object.select_all(action="DESELECT")
    for obj in objs:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    common = dict(
        filepath=str(KIT_GLB), export_format="GLB", use_selection=True, export_yup=True, export_apply=False,
        export_animations=False, export_skins=False, export_morph=False, export_lights=False, export_cameras=False,
        export_extras=False, export_image_format="JPEG",
    )
    try:
        bpy.ops.export_scene.gltf(**common, export_image_quality=JPEG_QUALITY)
    except TypeError:
        bpy.ops.export_scene.gltf(**common)
    return KIT_GLB.stat().st_size


def read_glb(path):
    data = path.read_bytes()
    magic, _, length = struct.unpack_from("<III", data, 0)
    if magic != 0x46546C67:
        raise RuntimeError(f"{path.name} isn't a GLB")
    off, chunks = 12, {}
    while off < length:
        clen, ctype = struct.unpack_from("<II", data, off)
        chunks[ctype] = data[off + 8:off + 8 + clen]
        off += 8 + clen
    return json.loads(chunks[0x4E4F534A])


def glb_report(expected):
    """Reads the written GLB back: its nodes and transforms, triangles per node, materials (opaque, emissive), images."""
    js = read_glb(KIT_GLB)
    nodes = js.get("nodes", [])
    roots = set(js["scenes"][js.get("scene", 0)]["nodes"])
    by_name = {}
    problems = []
    for i, nd in enumerate(nodes):
        by_name[nd["name"]] = nd
        if i not in roots or nd.get("children"):
            problems.append(f"{nd['name']}: not a childless root node")
        if any(abs(a - b) > 1e-6 for a, b in zip(nd.get("rotation", [0, 0, 0, 1]), [0, 0, 0, 1])) or any(
                abs(a - 1) > 1e-6 for a in nd.get("scale", [1, 1, 1])):
            problems.append(f"{nd['name']}: turned or scaled")
    for name, t in expected.items():
        nd = by_name.get(name)
        if nd is None:
            problems.append(f"{name}: missing")
            continue
        if any(abs(a - b) > 1e-5 for a, b in zip(nd.get("translation", [0, 0, 0]), t)):
            problems.append(f"{name}: translation {nd.get('translation')} != {r4(t)}")
    extra = sorted(set(by_name) - set(expected))
    if extra:
        problems.append(f"unexpected nodes {extra}")
    tris = {}
    for name, nd in by_name.items():
        mesh = js["meshes"][nd["mesh"]]
        count = 0
        for prim in mesh["primitives"]:
            acc = js["accessors"][prim["indices"]] if "indices" in prim else js["accessors"][prim["attributes"]["POSITION"]]
            count += acc["count"] // 3
        tris[name] = count
    materials = {}
    for m in js.get("materials", []):
        if m.get("alphaMode", "OPAQUE") != "OPAQUE":
            problems.append(f"material {m['name']}: alphaMode {m['alphaMode']}")
        pbr = m.get("pbrMetallicRoughness", {})
        materials[m["name"]] = {
            "texture": "baseColorTexture" in pbr,
            "emissive": r4(m["emissiveFactor"]) if "emissiveFactor" in m else None,
            "base": r4(pbr.get("baseColorFactor", [1, 1, 1, 1])[:3]),
        }
    images = [img.get("mimeType") for img in js.get("images", [])]
    if any(t != "image/jpeg" for t in images):
        problems.append(f"images {images}")
    return {"tris": tris, "materials": materials, "images": images, "extensions": js.get("extensionsUsed", []),
            "problems": problems}


# ---- the contact render ----

SHEET_MAIN = (1600, 1100)
SHEET_SMALL = (400, 300)
SHEET_QUALITY = 88


def look(cam, frm, at, lens):
    cam.location = bl(frm)
    cam.rotation_euler = (bl(at) - bl(frm)).to_track_quat("-Z", "Y").to_euler()
    cam.data.lens = lens


def shoot(cam, frm, at, lens, size, samples):
    sc = bpy.context.scene
    look(cam, frm, at, lens)
    sc.render.resolution_x, sc.render.resolution_y = size
    try:
        sc.eevee.taa_render_samples = samples
    except AttributeError:
        pass
    path = EVIDENCE.parent / "_shot.png"
    sc.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(str(path), check_existing=False)
    w, h = img.size
    a = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(a)
    bpy.data.images.remove(img)
    path.unlink(missing_ok=True)
    return a.reshape(h, w, 4)


def setup_render():
    sc = bpy.context.scene
    try:
        sc.render.engine = "BLENDER_EEVEE"
        engine = "eevee"
    except TypeError:
        sc.render.engine = "BLENDER_WORKBENCH"
        engine = "workbench"
    if engine == "workbench":
        sc.display.shading.light = "STUDIO"
        sc.display.shading.color_type = "TEXTURE"
    sc.view_settings.view_transform = "Standard"
    sc.render.image_settings.file_format = "PNG"
    world = bpy.data.worlds.new("breach_world")
    sc.world = world
    bg = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs["Color"].default_value = (0.11, 0.11, 0.12, 1.0)
    bg.inputs["Strength"].default_value = 1.0
    sun = bpy.data.objects.new("breach_sun", bpy.data.lights.new("breach_sun", "SUN"))
    sun.data.energy = 3.2
    sun.data.angle = math.radians(8)
    sc.collection.objects.link(sun)
    sun.rotation_euler = bl((0.35, -0.55, -0.76)).to_track_quat("-Z", "Y").to_euler()
    fill = bpy.data.objects.new("breach_fill", bpy.data.lights.new("breach_fill", "SUN"))
    fill.data.energy = 0.8
    sc.collection.objects.link(fill)
    fill.rotation_euler = bl((-0.5, -0.2, -0.84)).to_track_quat("-Z", "Y").to_euler()
    cam = bpy.data.objects.new("breach_cam", bpy.data.cameras.new("breach_cam"))
    sc.collection.objects.link(cam)
    sc.camera = cam
    return cam, engine


def hang(obj, parent):
    """Hangs a kit node on a gate node keeping its local transform, as the app's clones are."""
    obj.parent = parent
    obj.matrix_parent_inverse = Matrix.Identity(4)


def hammer_turn():
    """The prototype's hammer.place: the face (+x) strikes into the gate, the handle back to a grip low, right, nearer."""
    d = Vector((-0.42, 0.72, -0.55)).normalized()
    f = Vector((0.0, 0.0, -1.0))
    f = (f - d * f.dot(d)).normalized()
    z = f.cross(d).normalized()
    m = Matrix((f, d, z)).transposed()  # glTF basis columns
    c = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))  # glTF -> Blender
    return (c @ m @ c.transposed()).to_4x4()


def render_evidence(info, expected):
    """Reloads the shipped files (gate.glb and breach_kit.glb), checks every kit node's name and transform and every
    name the facts give, hangs the kit on the gate as the app does, and renders the contact sheet."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(GATE_GLB))
    gate_names = set(bpy.data.objects.keys())
    bpy.ops.import_scene.gltf(filepath=str(KIT_GLB))
    o = bpy.data.objects
    kit = {ob.name: ob for ob in o if ob.name not in gate_names}
    travel = json.loads(GATE_JSON.read_text(encoding="utf-8"))["travel"]
    o["TopBolt_Bar"].location.x += travel["topBoltM"]
    o["Drawbar"].location.x += travel["drawbarM"]

    # Every name the facts give exists, at the place the facts say (local transforms round-trip).
    problems = []
    named = [n for p in info["panels"].values() for n in p["cracks"] + [p["hole"]]]
    named += [h["pin"] for h in info["hinges"].values()] + list(info["pieces"].values())
    named += [h["node"] for h in info["hinges"].values()] + [p["node"] for p in info["panels"].values()]
    named += [lk[k] for lk in info["locks"].values() for k in ("node", "part")]
    for n in named:
        if n not in o:
            problems.append(f"{n} missing after re-import")
    if sorted(kit) != sorted(expected):
        problems.append(f"kit nodes {sorted(set(kit) ^ set(expected))} differ")
    worst = 0.0
    for name, t in expected.items():
        ob = kit.get(name)
        if ob is None:
            continue
        worst = max(worst, (gl(ob.matrix_world.translation) - Vector(t)).length)
        if ob.parent is not None or ob.matrix_world.to_3x3() != Matrix.Identity(3):
            problems.append(f"{name}: parented, turned or scaled")
    if worst > 1e-5:
        problems.append(f"a kit node moved {worst:.6f} m on the round trip")
    for hid, h in info["hinges"].items():
        t = gl(kit[h["pin"]].matrix_world.translation)
        if (t - Vector(h["rest"])).length > 2e-4:
            problems.append(f"{h['pin']} at {r4(t)}, not {h['rest']}")
    for pid, p in info["panels"].items():
        leaf = o[p["node"]]
        for n in p["cracks"] + [p["hole"]]:
            hang(kit[n], leaf)
    for h in info["hinges"].values():
        hang(kit[h["pin"]], o[h["node"]])
    bpy.context.view_layer.update()
    for pid, p in info["panels"].items():
        leaf_t = gl(o[p["node"]].matrix_world.translation)
        world = gl(kit[p["cracks"][0]].matrix_world.translation)
        want = leaf_t + Vector((p["center"][0], p["center"][1], p["strike"][2]))
        if (world - want).length > 2e-4:
            problems.append(f"{p['cracks'][0]} hangs at {r4(world)}, not {r4(want)}")
    if problems:
        raise RuntimeError("re-import: " + "; ".join(problems))
    reimport = {"nodes": len(kit), "worstMoveM": worst}

    cam, engine = setup_render()
    rise = info["knock"]["pinRiseM"]

    def show(level, panels=None):
        for pid, p in info["panels"].items():
            on = panels is None or pid in panels
            for k, n in enumerate(p["cracks"], start=1):
                kit[n].hide_render = not (on and k == level)
            kit[p["hole"]].hide_render = not (on and level == 3)

    def pins(level):
        for h in info["hinges"].values():
            kit[h["pin"]].location = bl(Vector(h["rest"]) + Vector((0.0, rise[level], 0.0)))

    # The board, nailed over pR3; the axe through pL3's hole at full thrust; the hammer at the top bolt.
    board_panel = info["panels"]["pR3"]
    board = kit["Board"].copy()
    bpy.context.scene.collection.objects.link(board)
    hang(board, o[board_panel["node"]])
    board.location = bl((board_panel["center"][0], board_panel["center"][1], board_panel["frontZ"] + info["board"]["size"][2] / 2))
    board.rotation_mode = "XYZ"  # the importer leaves quaternions
    board.rotation_euler = (0.0, math.radians(5.0), 0.0)  # about glTF z: Blender -y
    for nail in info["board"]["nails"]:
        n = kit["Nail"].copy()
        bpy.context.scene.collection.objects.link(n)
        hang(n, board)
        n.location = bl(nail)
    axe_panel = info["panels"]["pL3"]
    axe = kit["AxeHead"].copy()
    bpy.context.scene.collection.objects.link(axe)
    hang(axe, o[axe_panel["node"]])
    axe.location = bl((axe_panel["center"][0], axe_panel["center"][1], info["axe"]["backZ"] + info["axe"]["thrustM"]))
    axe.rotation_mode = "XYZ"
    axe.rotation_euler = (0.0, 0.0, math.radians(38.0))  # the prototype's turn about +y
    hammer = kit["Hammer"].copy()
    bpy.context.scene.collection.objects.link(hammer)
    lock = info["locks"]["topBolt"]
    strike = gl(o[lock["node"]].matrix_world.translation) + Vector(lock["strike"])
    turn = hammer_turn()
    head = turn.to_3x3() @ bl(info["hammer"]["headM"])
    hammer.matrix_world = Matrix.Translation(bl(strike) - head + bl((0.0, 0.0, 0.012))) @ turn
    for n in ("Board", "Nail", "Hammer", "AxeHead"):
        kit[n].hide_render = True

    shots = []
    show(3)
    pins(2)
    shots.append(shoot(cam, (0.2, 1.38, 4.4), (0.0, 1.3, 0.0), 35, SHEET_MAIN, 48))

    # One panel's three levels, the pins, a slanted look at the cracks, the board, the axe, the templates.
    board.hide_render = True
    for nail in board.children:
        nail.hide_render = True
    axe.hide_render = hammer.hide_render = True
    p = info["panels"]["pR1"]
    pc = gl(o[p["node"]].matrix_world.translation) + Vector((p["center"][0], p["center"][1], p["faceZ"]))
    for level in (1, 2, 3):
        show(level, {"pR1"})
        shots.append(shoot(cam, pc + Vector((0.12, 0.08, 1.3)), pc, 40, SHEET_SMALL, 24))
    show(3)
    # The four pins risen to level 2, the arch hidden (it hangs just over the upper knuckles).
    for name in ("Arch_L", "Arch_R", "Arch_top"):
        o[name].hide_render = True
    quads = []
    half = (SHEET_SMALL[0] // 2, SHEET_SMALL[1] // 2)
    for hid in ("hLU", "hRU", "hLL", "hRL"):
        rest = Vector(info["hinges"][hid]["rest"])
        side = -1.0 if hid[1] == "L" else 1.0
        at = rest + Vector((0.0, rise[2] / 2, 0.0))
        quads.append(shoot(cam, at + Vector((-side * 0.13, 0.03, 0.27)), at, 50, half, 24))
    cell = np.zeros((SHEET_SMALL[1], SHEET_SMALL[0], 4), dtype=np.float32)
    cell[half[1]:, :half[0]], cell[half[1]:, half[0]:] = quads[0], quads[1]
    cell[:half[1], :half[0]], cell[:half[1], half[0]:] = quads[2], quads[3]
    shots.append(cell)
    for name in ("Arch_L", "Arch_R", "Arch_top"):
        o[name].hide_render = False
    pins(0)
    # pR3's cracks seen slanting from the left: the ribbons on the planks, the splinters standing out.
    q = info["panels"]["pR3"]
    qc = gl(o[q["node"]].matrix_world.translation) + Vector((q["center"][0], q["center"][1], q["faceZ"]))
    shots.append(shoot(cam, qc + Vector((-0.75, 0.25, 0.55)), qc + Vector((0.05, 0.0, 0.0)), 40, SHEET_SMALL, 24))
    board.hide_render = False
    for nail in board.children:
        nail.hide_render = False
    show(3, set(info["panels"]) - {"pR3"})
    bc = gl(board.matrix_world.translation)
    shots.append(shoot(cam, bc + Vector((-0.25, 0.15, 1.2)), bc, 40, SHEET_SMALL, 24))
    show(3)
    board.hide_render = True
    for nail in board.children:
        nail.hide_render = True
    axe.hide_render = False
    ac = gl(o[axe_panel["node"]].matrix_world.translation) + Vector((axe_panel["center"][0], axe_panel["center"][1], 0.0))
    shots.append(shoot(cam, ac + Vector((0.75, 0.2, 0.75)), ac + Vector((0.0, 0.0, 0.05)), 40, SHEET_SMALL, 24))
    axe.hide_render = True
    # The templates, side by side away from the gate.
    spot = Vector((7.0, 1.2, 0.0))
    for name, off, turn in (("Board", (0.0, 0.2, 0.0), (0.0, 0.0, 0.0)), ("Nail", (-0.33, -0.1, 0.0), (-90.0, 0.0, 0.0)),
                            ("Hammer", (-0.12, -0.26, 0.0), (0.0, 0.0, 0.0)), ("AxeHead", (0.25, -0.12, 0.0), (0.0, 0.0, 90.0))):
        c = kit[name].copy()
        bpy.context.scene.collection.objects.link(c)
        c.hide_render = False
        c.location = bl(spot + Vector(off))
        c.rotation_mode = "XYZ"
        c.rotation_euler = [math.radians(a) for a in turn]
    shots.append(shoot(cam, spot + Vector((0.0, 0.0, 1.25)), spot + Vector((0.0, -0.04, 0.0)), 40, SHEET_SMALL, 24))

    # The sheet: the main shot on top, then two rows of four.
    w = SHEET_MAIN[0]
    small = shots[1:]
    rows = [small[:4], small[4:8]]
    sw, shh = SHEET_SMALL
    height = SHEET_MAIN[1] + shh * len(rows)
    sheet = np.zeros((height, w, 4), dtype=np.float32)
    sheet[..., 3] = 1.0
    sheet[height - SHEET_MAIN[1]:, :] = shots[0]
    for r, row in enumerate(rows):
        y = height - SHEET_MAIN[1] - (r + 1) * shh
        for c, shot in enumerate(row):
            sheet[y:y + shh, c * sw:(c + 1) * sw] = shot
    img = bpy.data.images.new("breach_sheet", w, height, alpha=True)
    img.pixels.foreach_set(sheet.ravel())
    img.filepath_raw = str(EVIDENCE)
    img.file_format = "JPEG"
    try:
        img.save(quality=SHEET_QUALITY)
    except TypeError:
        img.save()
    return engine, reimport


# ---- the build ----

def build():
    stage = {}

    def lap(name):
        stage[name] = round(time.time() - T_START, 1)

    EVIDENCE.parent.mkdir(parents=True, exist_ok=True)
    gate_info = load_gate()
    gate_sha = hashlib.sha256(GATE_GLB.read_bytes()).hexdigest()
    bar(gate_info)
    o = bpy.data.objects
    everything = Caster([m for m in tree(o["Gate"]) if m.type == "MESH"])
    panels = measure_panels(everything)
    hinges = measure_hinges()
    locks = measure_locks(everything)
    lap("measured")

    bpy.context.scene.collection.children.link(bpy.data.collections.new(KIT_COLLECTION))
    mats, wood_stats = make_materials()
    expected = {}
    templates = build_templates(mats)
    for name in templates:
        expected[name] = (0.0, 0.0, 0.0)
    pins = {}
    for hid, hg in hinges.items():
        name = f"HingePin_{hg['key']}"
        pins[hid] = mesh_object(name, pin_bmesh(), [mats["iron_worn"]], location=bl(hg["rest"]))
        expected[name] = tuple(hg["rest"])
    shapes = splinter_shapes()
    panel_extra = {}
    for p in panels:
        records, extra = build_panel(p, mats, shapes, everything)
        for rec in records:
            expected[rec["name"]] = rec["translation"]
        panel_extra[p["id"]] = extra
    lap("built")

    kit_objs = list(bpy.data.collections[KIT_COLLECTION].objects)
    glb_bytes = export_kit(sorted(kit_objs, key=lambda ob: ob.name))
    report = glb_report(expected)
    if report["problems"]:
        raise RuntimeError("breach_kit.glb: " + "; ".join(report["problems"]))
    lap("exported")

    # Facts, glTF frame, meters.
    pin_geo = {"headTop": (PIN["head_z"] + PIN["head"] * PIN["squash"]) * S, "headR": PIN["head"] * S,
               "headY": PIN["head_z"] * S}
    rise = [round(v * S, 4) for v in KNOCK["pinRise"]]
    info_panels = {}
    for p in panels:
        lx = p["lx"]
        box_c = ((p["gx0"] + p["gx1"]) / 2 - lx, (p["y0"] + p["y1"]) / 2, p["face_z"] + BOX_GAP_M + BOX_DEPTH_M / 2)
        info_panels[p["id"]] = {
            "node": p["leaf"],
            "row": p["row"],
            "weight": PANEL_WEIGHT[p["row"] - 1],
            "rect": r4([p["gx0"] - lx, p["gx1"] - lx, p["y0"], p["y1"]]),
            "faceZ": round(p["face_z"], 4),
            "frontZ": round(p["front_z"], 4),
            "center": r4([p["cx"] - lx, p["cy"]]),
            "strike": r4([p["cx"] - lx, p["cy"], p["strike_z"]]),
            "box": {"center": r4(box_c), "size": r4([p["w"], p["h"], BOX_DEPTH_M])},
            "cracks": [f"Crack_{p['id']}_{k}" for k in (1, 2, 3)],
            "hole": f"Hole_{p['id']}",
        }
    info_hinges = {}
    for hid, hg in hinges.items():
        rest = Vector(hg["rest"])
        top = pin_geo["headTop"] + rise[-1]
        lo = -PIN_BOX_BELOW_M
        info_hinges[hid] = {
            "node": "Gate",
            "pin": f"HingePin_{hg['key']}",
            "rest": r4(rest),
            "box": {"center": r4(rest + Vector((0.0, (lo + top) / 2, 0.0))),
                    "size": r4([2 * pin_geo["headR"], top - lo, 2 * pin_geo["headR"]])},
            "strike": r4(rest + Vector((0.0, pin_geo["headY"], pin_geo["headR"]))),
        }
    info_locks = {lid: {k: lk[k] for k in ("node", "part", "box", "strike")} for lid, lk in locks.items()}

    # Neighbours: strike points within NEIGHBOUR_M of each other in the gate plane, nearest first.
    strikes = {}
    for pid, p in info_panels.items():
        strikes[pid] = Vector(p["strike"]) + gl(o[p["node"]].matrix_world.translation)
    for hid, hg in info_hinges.items():
        strikes[hid] = Vector(hg["strike"])
    for lid, lk in info_locks.items():
        strikes[lid] = Vector(lk["strike"]) + gl(o[lk["node"]].matrix_world.translation)
    # ...and parts whose boxes overlap in the gate plane: a press lands on whichever box is in front, and the drawbar's
    # (1.95 m wide) covers both leaves' lower planks, so a press there must reach a damaged panel too.
    boxes = {}
    for pid, p in info_panels.items():
        boxes[pid] = (Vector(p["box"]["center"]) + gl(o[p["node"]].matrix_world.translation), p["box"]["size"])
    for hid, hg in info_hinges.items():
        boxes[hid] = (Vector(hg["box"]["center"]), hg["box"]["size"])
    for lid, lk in info_locks.items():
        boxes[lid] = (Vector(lk["box"]["center"]) + gl(o[lk["node"]].matrix_world.translation), lk["box"]["size"])

    def overlap(a, b):
        (ca, sa), (cb, sb) = boxes[a], boxes[b]
        return abs(ca.x - cb.x) * 2 < sa[0] + sb[0] and abs(ca.y - cb.y) * 2 < sa[1] + sb[1]

    order = list(info_panels) + list(info_hinges) + list(info_locks)
    neighbours = {}
    for a in order:
        near = []
        for b in order:
            if a != b:
                d = math.hypot(strikes[a].x - strikes[b].x, strikes[a].y - strikes[b].y)
                if d <= NEIGHBOUR_M or overlap(a, b):
                    near.append((round(d, 6), order.index(b), b))
        neighbours[a] = [b for _, _, b in sorted(near)]

    board_t = templates["Board"]
    bverts = np.array([gl(v.co) for v in board_t.data.vertices])
    board_size = (bverts.max(0) - bverts.min(0)).tolist()
    nails = [[x * S, y * S, board_size[2] / 2] for x, y in NAILS]
    hverts = [gl(v.co) for v in templates["Hammer"].data.vertices]
    head_x = max(v.x for v in hverts)
    axe_verts = [gl(v.co) for v in templates["AxeHead"].data.vertices]
    edge_z = max(v.z for v in axe_verts)
    back_z = AXE_BACK * S - AXE_EYE_Y * S
    thrust = AXE_THRUST * S
    face_min = min(p["face_z"] for p in panels)
    if back_z + edge_z > face_min - 0.02:
        raise RuntimeError("the axe's edge doesn't rest behind the planks")

    groups = {"cracks1": 0, "cracks2": 0, "cracks3": 0, "holes": 0, "pins": 0, "templates": 0}
    for name, n in report["tris"].items():
        key = (f"cracks{name[-1]}" if name.startswith("Crack_") else "holes" if name.startswith("Hole_")
               else "pins" if name.startswith("HingePin_") else "templates")
        groups[key] += n
    total = sum(report["tris"].values())
    if total > MAX_TRIANGLES or glb_bytes > MAX_BYTES:
        raise RuntimeError(f"breach_kit.glb: {total} triangles, {glb_bytes} bytes")

    checks = {"faces": 0, "seen": 0, "slantRays": 0, "sunk": 0, "minAboveM": 1.0, "maxDevM": 0.0, "bridged": 0,
              "maxBridgeM": 0.0, "liftedVerts": 0, "mostLiftM": 0.0} | {f"sunk{int(deg)}": 0 for deg in SLANTS_DEG}
    for extra in panel_extra.values():
        for c in extra["cracks"].values():
            for k in ("faces", "seen", "slantRays", "sunk", "bridged", "liftedVerts") + tuple(f"sunk{int(d)}" for d in SLANTS_DEG):
                checks[k] += c[k]
            checks["minAboveM"] = min(checks["minAboveM"], c["minAboveM"])
            for k in ("maxDevM", "maxBridgeM", "mostLiftM"):
                checks[k] = max(checks[k], c[k])
    checks = {k: (round(v, 5) if isinstance(v, float) else v) for k, v in checks.items()}

    info = {
        "about": "Hold the Gate's breach kit (the ram mini-game at the castle gate): facts for the app, written by "
                 "tools/blender/build_breach_kit.py, measured on gate.glb (gateSha256).",
        "frame": "glTF's: +y up, the gate's lock side toward +z (the player), +x to the player's right; meters. The gate "
                 "shut, the top bolt and the drawbar slid barred (gate.json travel), the floor bolts down. Panels and locks: "
                 "in their leaf's frame (the gate's minus the leaf's position; the leaves unrotated); rect = x0, x1, y0, y1 "
                 "on the plank face; locks' boxes clipped at the floor. Hinges: in the Gate root's frame, the pin at rest; "
                 "a hinge's strike is its head's front at rest (add knock.pinRiseM[level] in y). Kit nodes: Crack_* (origin "
                 "at the cracks' centre on the planks) and Hole_* (origin at the same centre, on the hole's plane) carry their "
                 "place on their leaf, HingePin_* its rest in the Gate frame; Board, Nail, Hammer and AxeHead stand at the "
                 "origin. Board: thickness along z, nails' heads on its front (+z). Hammer: grip at the origin, handle +y, "
                 "face +x. AxeHead: origin at the eye, edge +z; axe.backZ is its origin's rest in the leaf frame, "
                 "thrustM its travel along +z.",
        "files": {"gate": "gate.glb", "kit": "breach_kit.glb"},
        "gateSha256": gate_sha,
        "panels": info_panels,
        "hinges": info_hinges,
        "locks": info_locks,
        "pieces": {"board": "Board", "nail": "Nail", "hammer": "Hammer", "axe": "AxeHead"},
        "board": {"size": r4(board_size), "nails": [r4(n) for n in nails]},
        "hammer": {"headM": r4([head_x, HAMMER_HEAD[1] * S, 0.0])},
        "axe": {"backZ": round(back_z, 4), "thrustM": round(thrust, 4)},
        "knock": {
            "topBoltM": round(KNOCK["topBolt"] * S, 4),
            "drawbarM": round(KNOCK["drawbar"] * S, 4),
            "crankDeg": round(math.degrees(KNOCK["crankRad"]), 1),
            "floorM": round(KNOCK["floor"] * S, 4),
            "floorDeg": KNOCK["floorDeg"],
            "pinRiseM": rise,
        },
        "neighbours": neighbours,
        "measured": {
            "panels": {p["id"]: p["measured"] | panel_extra[p["id"]] for p in panels},
            "hinges": {hid: {"knuckleBox": {k: round(v, 4) for k, v in hg["knuckle"].items()},
                             "barrel": {"x": round(hg["barrel"][0], 4), "y": round(hg["barrel"][1], 4),
                                        "r": round(hg["barrel"][2], 4), "inliers": f"{hg['barrel'][3]}/{hg['barrel'][4]}"},
                             "topZ": round(hg["top"], 4)} for hid, hg in hinges.items()},
            "locks": {lid: {"anchor": lk["anchor"], "strikeOn": lk["hit"]} for lid, lk in locks.items()},
            "axe": {"edgeFromEyeM": round(edge_z, 4), "edgeRestZ": round(back_z + edge_z, 4),
                    "edgeThrustZ": round(back_z + edge_z + thrust, 4)},
            "crackChecks": checks,
            "wood": wood_stats,
        },
        "seed": SEED,
        "triangles": {"total": total, "groups": groups, "nodes": dict(sorted(report["tris"].items()))},
        "glbBytes": glb_bytes,
        "materials": report["materials"],
    }
    INFO_JSON.write_text(json.dumps(info, indent=1) + "\n", encoding="utf-8")
    lap("facts")

    engine, reimport = render_evidence(info, expected)
    lap("rendered")
    print("BREACH_SUMMARY " + json.dumps({
        "triangles": total, "groups": groups, "glbBytes": glb_bytes, "extensions": report["extensions"],
        "images": report["images"], "crackChecks": checks, "render": engine, "reimport": reimport, "seconds": stage,
        "panels": {pid: {k: p[k] for k in ("faceZ", "frontZ", "center", "strike")} for pid, p in info_panels.items()},
        "picks": {p["id"]: p["measured"]["centre"]["how"] for p in panels},
        "hinges": {hid: hg["rest"] for hid, hg in info_hinges.items()},
        "axe": info["axe"], "board": info["board"], "hammer": info["hammer"],
    }))
    return info


if __name__ == "__main__":
    build()
