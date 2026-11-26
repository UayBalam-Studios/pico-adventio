"""The castle gate of Rukul's Wrath's first mini-game, Gatehouse Lockdown (2026-11-25): the app's models and their facts.

Runs inside Blender 5.2, in the background (or through the Blender MCP bridge):
    /Applications/Blender.app/Contents/MacOS/Blender --background --factory-startup --python tools/blender/build_gate.py
It reads design/source/fantasy-castle-defense/castle_gate.blend (the human's model, built for animation: every moving
part on its own pivot) and writes, in app/src/main/assets/minigame/:
  gate.glb        the gate: its frame (arch, jambs, hinges, floor sockets) and its two leaves with the lock mechanism
  windlass.glb    the windlass that winds the leaves shut: its frame, and its drum on its own axis
  gate_keys.glb   the four keys (Sun, Moon, Star, Crown), each standing on its blade's tip at the origin
  gate.json       the facts the app reads (GateInfo): the nodes it moves, the travels, the keyholes, the beacons' spots
                  and the gesture targets' boxes
and a contact sheet of the source beside the built models to docs/evidence/gate/01_build.jpg. The source file is
reloaded afterwards, unchanged.

Lighter, with the same structure. The source has 159k triangles and 48 textures (about 175 MB of GPU memory with
mipmaps):
  - the heavy Tripo meshes are decimated (collapse) by DECIMATE's ratios; the code-built lock parts keep every face;
  - each model's Tripo textures (one per part, its UVs in 0..1) go into one ATLAS_PX atlas: each texture shrinks by 2
    (by more where the atlas would overflow) into a power-of-two tile aligned to its size, so mipmapping never mixes two
    tiles until a tile is one texel, and the part's UVs move into its tile. The code-built parts' small tiled textures
    (gate_iron, gate_iron_worn) stay as they are;
  - every node keeps its name, its pivot and its place in the hierarchy.

Frames and scale. Blender is Z-up; the glTF export (+Y up: (x, z, -y)) turns the gate's lock side, which faces Blender's
-Y, toward glTF's +Z: the player's side, the yard frame's +z (GateStaging). The source is in the prototype's model units
(the gate is 1 unit wide), and the build bakes in its scales, so the files are in meters with every node at scale 1:
the gate 3 m wide and 2.76 m tall, the windlass 1.6 m long, a key 0.155 m (in the tray; it grows to the gate's scale in
the lock, KEY_LOCK_SCALE). A turn about glTF's +Y is one about Blender's +Z; about glTF's +Z, one about Blender's -Y.
"""

import json
import math
from pathlib import Path

import bpy
import numpy as np
from mathutils import Matrix, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
SRC = REPO / "design" / "source" / "fantasy-castle-defense" / "castle_gate.blend"
OUT_DIR = REPO / "app" / "src" / "main" / "assets" / "minigame"
EVIDENCE = REPO / "docs" / "evidence" / "gate" / "01_build.jpg"

# The prototype's scales: the gate is 3 m wide, the windlass 1.6 times the model, a key twice its size in the tray.
GATE_SCALE = 3.0
WINDLASS_SCALE = 1.6
KEY_SCALE = 2.0
KEY_LOCK_SCALE = GATE_SCALE / KEY_SCALE

# The prototype's travels (model units, so times GATE_SCALE in meters) and angles (degrees, about glTF's axes).
LEAF_OPEN_DEG = 78.0  # the leaves start swung open toward the player
HASP_OPEN_DEG = -165.0  # the hasps start folded back, about +y
BOLT_TURN_DEG = 90.0  # the floor bolts start turned in their guides, about +y
BOLT_TRAVEL = 0.06  # the top bolt slides along +x into its keeper
BAR_TRAVEL = 0.23  # the drawbar slides along +x across both leaves
FLOOR_RAISE = 0.06  # the floor bolts start raised
LATCH_DROP = 0.008  # the padlocks' bodies start dropped, their shackles open
LOCK_LIFT = (0.0, 0.014, 0.038)  # a padlock lifts up and out (toward the player) while its hasp closes under it
FLOOR_LIFT = 0.008  # a floor bolt lifts this much before it turns and drops
# The key's flight, in meters (the prototype's world units): it stops KEY_FRONT_M in front of the keyhole, goes KEY_IN_M
# in, and pulls KEY_OUT_M back out as it fades.
KEY_FRONT_M = 0.075
KEY_IN_M = 0.012
KEY_OUT_M = 0.1

# The decimation: (exact names, prefixes, ratio), the first match wins. Only Tripo meshes (material tripo_part_*).
DECIMATE = [
    ({"Arch_L", "Arch_R", "Arch_top", "Jamb_L", "Jamb_R"}, (), 0.3),
    # The leaves' frames carry the riveted iron bands: below half, their edges tear into spikes.
    ({"LeafL_frame", "LeafR_frame"}, (), 0.5),
    ({"Drum_part_0", "Drum_part_1", "Drum_part_16"}, (), 0.2),
    (set(), ("Drum_part_", "WindlassFrame_part_"), 0.3),
    (set(), ("LeafL_", "LeafR_", "Hinge"), 0.6),
]

ATLAS_PX = 2048
MIN_TILE_PX = 64
JPEG_QUALITY = 85
TRIPO_PREFIX = "tripo_part_"

# The beacons over the part to use next (the prototype's BEACON): a node, a point in its frame (glTF axes, model units
# of its model), and the ring's size in meters.
BEACONS = {
    "windlass": ("Drum", (0.0, 0.0, -0.42), 0.42, WINDLASS_SCALE),
    "topBolt": ("TopBolt_Bar", (-0.027, 0.0, 0.026), 0.12, GATE_SCALE),
    "padU": ("PadU_Body", (0.0, -0.045, 0.012), 0.2, GATE_SCALE),
    "crank": ("Crank_Arm", (0.036, 0.0, 0.05), 0.14, GATE_SCALE),
    "padL": ("PadL_Body", (0.0, -0.045, 0.012), 0.2, GATE_SCALE),
    "floorL": ("FloorBolt_L", (0.0, 0.14, 0.024), 0.12, GATE_SCALE),
    "floorR": ("FloorBolt_R", (0.0, 0.14, 0.024), 0.12, GATE_SCALE),
}

# The gesture targets: the node that carries each (it moves with it), and the roots whose meshes its box wraps.
TARGETS = {
    "windlass": ("Windlass", ["Windlass"]),
    "topBolt": ("TopBolt_Bar", ["TopBolt_Bar"]),
    "padU": ("PadU_Lock", ["PadU_Lock", "PadU_HaspPivot", "PadU_Staple"]),
    "crank": ("CrankPivot", ["CrankPivot"]),
    "padL": ("PadL_Lock", ["PadL_Lock", "PadL_HaspPivot", "PadL_Staple"]),
    "floorL": ("FloorBolt_L", ["FloorBolt_L"]),
    "floorR": ("FloorBolt_R", ["FloorBolt_R"]),
}
KEY_NAMES = ["Sun", "Moon", "Star", "Crown"]

NODES = {
    "gate": "Gate",
    "leafL": "LeafL",
    "leafR": "LeafR",
    "topBolt": "TopBolt_Bar",
    "drawbar": "Drawbar",
    "crank": "CrankPivot",
    "haspU": "PadU_HaspPivot",
    "haspL": "PadL_HaspPivot",
    "lockU": "PadU_Lock",
    "lockL": "PadL_Lock",
    "bodyU": "PadU_Body",
    "bodyL": "PadL_Body",
    "floorL": "FloorBolt_L",
    "floorR": "FloorBolt_R",
    "windlass": "Windlass",
    "drum": "Drum",
    "keys": "Keys",
}


def gl(v):
    """A Blender (Z-up) vector in glTF's frame (Y-up): (x, z, -y), rounded."""
    return [round(v[0], 4), round(v[2], 4), round(-v[1], 4)]


def tris(obj):
    return sum(len(p.vertices) - 2 for p in obj.data.polygons) if obj.type == "MESH" else 0


def tree(root):
    return [root, *root.children_recursive]


def meshes(roots):
    return [o for r in roots for o in tree(r) if o.type == "MESH"]


def world_verts(obj):
    """[obj]'s vertices in world space (Blender's frame), as an (n, 3) array."""
    n = len(obj.data.vertices)
    co = np.empty(n * 3, dtype=np.float64)
    obj.data.vertices.foreach_get("co", co)
    m = np.array(obj.matrix_world)
    return co.reshape(n, 3) @ m[:3, :3].T + m[:3, 3]


def tripo_material(obj):
    mats = [s.material for s in obj.material_slots if s.material]
    return mats[0] if len(mats) == 1 and mats[0].name.startswith(TRIPO_PREFIX) else None


def image_of(mat):
    for node in mat.node_tree.nodes:
        if node.type == "TEX_IMAGE" and node.image:
            return node, node.image
    return None, None


def ratio_for(name):
    for exact, prefixes, ratio in DECIMATE:
        if name in exact or any(name.startswith(p) for p in prefixes):
            return ratio
    return None


def decimate(objs):
    """Collapses each Tripo mesh to its ratio of faces; returns {name: (before, after)}."""
    report = {}
    depsgraph = bpy.context.evaluated_depsgraph_get()
    for obj in objs:
        ratio = ratio_for(obj.name)
        if ratio is None or tripo_material(obj) is None:
            continue
        before = tris(obj)
        mod = obj.modifiers.new("decimate", "DECIMATE")
        mod.decimate_type = "COLLAPSE"
        mod.ratio = ratio
        mod.use_collapse_triangulate = True
        depsgraph.update()
        mesh = bpy.data.meshes.new_from_object(obj.evaluated_get(depsgraph), preserve_all_data_layers=True, depsgraph=depsgraph)
        obj.modifiers.remove(mod)
        old = obj.data
        obj.data = mesh
        mesh.name = old.name
        bpy.data.meshes.remove(old)
        report[obj.name] = (before, tris(obj))
    return report


def depth(obj):
    """How many parents [obj] has: parents first when setting world matrices."""
    n = 0
    while obj.parent is not None:
        obj = obj.parent
        n += 1
    return n


def scale_tree(root, k):
    """Bakes a uniform scale [k] about the world origin into [root]'s tree: meshes and positions grow, every node stays at scale 1."""
    objs = tree(root)
    worlds = {o.name: o.matrix_world.copy() for o in objs}
    for o in objs:
        if o.type == "MESH":
            o.data.transform(Matrix.Scale(k, 4))
    for o in sorted(objs, key=depth):
        m = worlds[o.name].copy()
        m.translation = m.translation * k
        o.matrix_world = m
    bpy.context.view_layer.update()


def pack_tiles(sizes):
    """Buddy-packs power-of-two squares, largest first, into the atlas; returns {key: (x, y)} or None when they don't fit."""
    free = [(0, 0, ATLAS_PX)]
    out = {}
    for key, s in sorted(sizes.items(), key=lambda kv: -kv[1]):
        fits = [f for f in free if f[2] >= s]
        if not fits:
            return None
        x, y, size = min(fits, key=lambda f: f[2])
        free.remove((x, y, size))
        while size > s:
            size //= 2
            free += [(x + size, y, size), (x, y + size, size), (x + size, y + size, size)]
        out[key] = (x, y)
    return out


def tile_sizes(images):
    """Each texture at half its size, then the smallest halved again (no smaller than MIN_TILE_PX) until they all fit."""
    sizes = {name: max(MIN_TILE_PX, img.size[0] // 2) for name, img in images.items()}
    while sum(s * s for s in sizes.values()) > ATLAS_PX * ATLAS_PX:
        shrinkable = [n for n, s in sizes.items() if s > MIN_TILE_PX]
        smallest = min(shrinkable, key=lambda n: (sizes[n], n))
        sizes[smallest] //= 2
    return sizes


def atlas(name, objs):
    """Packs the Tripo textures of [objs] into one atlas material named [name]; returns its report."""
    parts = [(o, tripo_material(o)) for o in objs if tripo_material(o) is not None]
    images = {}
    for _, mat in parts:
        _, img = image_of(mat)
        if img is None or img.size[0] != img.size[1] or img.size[0] & (img.size[0] - 1):
            raise RuntimeError(f"{mat.name}: its texture isn't a power-of-two square")
        images[img.name] = img
    sizes = tile_sizes(images)
    places = pack_tiles(sizes)
    if places is None:
        raise RuntimeError(f"{name}: the tiles don't fit")
    pixels = np.zeros((ATLAS_PX, ATLAS_PX, 4), dtype=np.float32)
    pixels[..., 3] = 1.0
    for key, img in images.items():
        w = img.size[0]
        src = np.empty(w * w * 4, dtype=np.float32)
        img.pixels.foreach_get(src)
        src = src.reshape(w, w, 4)
        s = sizes[key]
        f = w // s
        small = src.reshape(s, f, s, f, 4).mean(axis=(1, 3)) if f > 1 else src
        x, y = places[key]
        pixels[y : y + s, x : x + s] = small
    out = bpy.data.images.new(name, ATLAS_PX, ATLAS_PX, alpha=False)
    out.pixels.foreach_set(pixels.ravel())
    out.file_format = "JPEG"
    out.pack()

    # One material for every Tripo part, like theirs (Principled BSDF, the texture as its base color).
    first = parts[0][1]
    material = first.copy()
    material.name = name
    node, _ = image_of(material)
    node.image = out
    for obj, mat in parts:
        _, img = image_of(mat)
        s = sizes[img.name]
        x, y = places[img.name]
        uv = obj.data.uv_layers.active.data
        co = np.empty(len(uv) * 2, dtype=np.float64)
        uv.foreach_get("uv", co)
        co = co.reshape(-1, 2)
        co[:, 0] = (x + co[:, 0] * s) / ATLAS_PX
        co[:, 1] = (y + co[:, 1] * s) / ATLAS_PX
        uv.foreach_set("uv", co.ravel())
        obj.data.materials.clear()
        obj.data.materials.append(material)
    used = sum(s * s for s in sizes.values()) / (ATLAS_PX * ATLAS_PX)
    principled = next((n for n in material.node_tree.nodes if n.type == "BSDF_PRINCIPLED"), None)
    pbr = {}
    if principled is not None:
        pbr = {k: round(float(principled.inputs[k].default_value), 3) for k in ("Metallic", "Roughness") if k in principled.inputs}
    return {"textures": len(images), "used": round(used, 3), "tiles": dict(sorted(sizes.items())), "pbr": pbr}


def box_in(node, objs):
    """The box round [objs]' vertices (rest pose), in [node]'s frame (no rotation at rest), as glTF center and size."""
    pts = np.concatenate([world_verts(o) for o in objs])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    origin = np.array(node.matrix_world.translation)
    c = (lo + hi) / 2 - origin
    size = hi - lo
    return {"center": gl(c), "size": [round(size[0], 4), round(size[2], 4), round(size[1], 4)]}


def sweep_box(node, objs):
    """The box round [objs] turned any way about [node]'s glTF z (Blender -y): square across the gate, as deep as they are."""
    pts = np.concatenate([world_verts(o) for o in objs]) - np.array(node.matrix_world.translation)
    r = float(np.sqrt(pts[:, 0] ** 2 + pts[:, 2] ** 2).max())
    lo, hi = pts[:, 1].min(), pts[:, 1].max()
    return {"center": [0.0, 0.0, round(-(lo + hi) / 2, 4)], "size": [round(2 * r, 4), round(2 * r, 4), round(hi - lo, 4)]}


def export(path, roots):
    bpy.ops.object.select_all(action="DESELECT")
    objs = [o for r in roots for o in tree(r)]
    for obj in objs:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = roots[0]
    common = dict(
        filepath=str(path),
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=False,
        export_animations=False,
        export_skins=False,
        export_morph=False,
        export_lights=False,
        export_cameras=False,
        export_extras=False,
        export_image_format="JPEG",
    )
    try:
        bpy.ops.export_scene.gltf(**common, export_image_quality=JPEG_QUALITY)
    except TypeError:
        bpy.ops.export_scene.gltf(**common)
    return path.stat().st_size


# ---- the contact sheet ----

SHEET_PX = (900, 700)
SHEET_QUALITY = 88


def shoot(cam, target, frm, lens=50):
    sc = bpy.context.scene
    cam.location = target + frm
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()
    cam.data.lens = lens
    sc.render.filepath = str(EVIDENCE.parent / "_shot.png")
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(sc.render.filepath, check_existing=False)
    w, h = img.size
    a = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(a)
    bpy.data.images.remove(img)
    return a.reshape(h, w, 4)


def setup_render():
    sc = bpy.context.scene
    sc.render.engine = "BLENDER_WORKBENCH"
    sc.display.shading.light = "STUDIO"
    sc.display.shading.color_type = "TEXTURE"
    sc.render.resolution_x, sc.render.resolution_y = SHEET_PX
    sc.render.image_settings.file_format = "PNG"
    cam = bpy.data.objects.get("Camera")
    if cam is None:
        cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
        sc.collection.objects.link(cam)
    sc.camera = cam
    return cam


def source_shots():
    """The source as the human made it, model units: the gate's front, the lock close-up, the windlass."""
    cam = setup_render()
    for name in ("Cube", "Light"):
        if name in bpy.data.objects:
            bpy.data.objects.remove(bpy.data.objects[name], do_unlink=True)
    bpy.data.objects["Windlass"].location = (-1.6, 0, 0)
    bpy.data.objects["Keys"].location = (5, 0, 0)
    return [
        shoot(cam, Vector((0, 0, 0.45)), Vector((0.0, -2.6, 0.4))),
        shoot(cam, Vector((0, 0, 0.35)), Vector((0.25, -0.9, 0.1))),
        shoot(cam, Vector((-1.6, 0, 0.3)), Vector((1.6, -1.4, 0.8))),
    ]


def start_pose(on):
    """The game's start, the prototype's START: leaves open, hasps folded back, bodies dropped, floor bolts raised and turned."""
    k = 1.0 if on else 0.0
    o = bpy.data.objects
    o["LeafL"].rotation_euler.z = math.radians(-LEAF_OPEN_DEG) * k
    o["LeafR"].rotation_euler.z = math.radians(LEAF_OPEN_DEG) * k
    for tag in ("PadU", "PadL"):
        o[f"{tag}_HaspPivot"].rotation_euler.z = math.radians(HASP_OPEN_DEG) * k
    for name, sign in (("FloorBolt_L", -1.0), ("FloorBolt_R", 1.0)):
        o[name].rotation_euler.z = math.radians(sign * BOLT_TURN_DEG) * k
    bpy.context.view_layer.update()


def built_shots(rest_z):
    """The built models in meters: the same views at the gate's scale, then the start pose and the keys."""
    cam = setup_render()
    o = bpy.data.objects
    o["Windlass"].location = (-1.6 * GATE_SCALE, 0, 0)
    o["Keys"].location = (5 * GATE_SCALE, 0, 0)
    bpy.context.view_layer.update()
    s = GATE_SCALE
    shots = [
        shoot(cam, Vector((0, 0, 0.45 * s)), Vector((0.0, -2.6 * s, 0.4 * s))),
        shoot(cam, Vector((0, 0, 0.35 * s)), Vector((0.25 * s, -0.9 * s, 0.1 * s))),
        shoot(cam, Vector((-1.6 * s, 0, 0.3 * WINDLASS_SCALE)), Vector((1.6, -1.4, 0.8)) * WINDLASS_SCALE),
    ]
    start_pose(True)
    for tag in ("PadU", "PadL"):
        o[f"{tag}_Body"].location.z = rest_z[tag] - LATCH_DROP * GATE_SCALE
    for name in ("FloorBolt_L", "FloorBolt_R"):
        o[name].location.z = rest_z[name] + FLOOR_RAISE * GATE_SCALE
    bpy.context.view_layer.update()
    shots.append(shoot(cam, Vector((0, 0, 1.2)), Vector((3.2, -6.5, 2.4))))
    shots.append(shoot(cam, Vector((0, -0.7, 0.4)), Vector((0.0, -3.4, 4.6)), lens=35))
    keys = o["Keys"]
    keys.location = (0, 0, 0)
    for i, name in enumerate(KEY_NAMES):
        o[f"Key_{name}"].location = ((i - 1.5) * 0.105, 0, 0)
    bpy.context.view_layer.update()
    shots.append(shoot(cam, Vector((0, 0, 0.08)), Vector((0.0, -0.55, 0.05))))
    return shots


def save_sheet(rows):
    """[rows] of shots (h, w, 4 floats) into one PNG, the first row on top."""
    h, w = rows[0][0].shape[:2]
    cols = max(len(r) for r in rows)
    sheet = np.zeros((h * len(rows), w * cols, 4), dtype=np.float32)
    sheet[..., 3] = 1.0
    for r, row in enumerate(rows):
        for c, shot in enumerate(row):
            y = (len(rows) - 1 - r) * h
            sheet[y : y + h, c * w : (c + 1) * w] = shot
    img = bpy.data.images.new("gate_sheet", w * cols, h * len(rows), alpha=True)
    img.pixels.foreach_set(sheet.ravel())
    img.filepath_raw = str(EVIDENCE)
    img.file_format = "JPEG"
    try:
        img.save(quality=SHEET_QUALITY)
    except TypeError:
        img.save()
    (EVIDENCE.parent / "_shot.png").unlink(missing_ok=True)


# ---- the build ----


def build():
    EVIDENCE.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.open_mainfile(filepath=str(SRC))
    before_tris = sum(tris(o) for o in bpy.data.objects)
    before_images = len([i for i in bpy.data.images if i.size[0] > 0])
    source = source_shots()
    bpy.ops.wm.open_mainfile(filepath=str(SRC))
    if bpy.context.object and bpy.context.object.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    for name in ("Camera", "Cube", "Light"):
        if name in bpy.data.objects:
            bpy.data.objects.remove(bpy.data.objects[name], do_unlink=True)
    o = bpy.data.objects
    gate, windlass, keys = o["Gate"], o["Windlass"], o["Keys"]
    for obj in bpy.data.objects:
        obj.animation_data_clear()

    # The keys stand on their tips at the origin, one beside the other along x only for the pictures.
    for name in KEY_NAMES:
        o[f"Key_{name}"].location = (0.0, 0.0, 0.0)
    bpy.context.view_layer.update()

    decimated = decimate(meshes([gate, windlass]))
    scale_tree(gate, GATE_SCALE)
    scale_tree(windlass, WINDLASS_SCALE)
    scale_tree(keys, KEY_SCALE)
    gate_atlas = atlas("gate_atlas", meshes([gate]))
    windlass_atlas = atlas("windlass_atlas", meshes([windlass]))

    # The facts, in glTF's frame, meters.
    def at(name):
        return o[name].matrix_world.translation

    keyholes = {"upper": gl(at("PadU_Keyhole")), "lower": gl(at("PadL_Keyhole"))}
    beacons = {}
    for part, (node, p, size, scale) in BEACONS.items():
        beacons[part] = {"node": node, "at": [round(v * scale, 4) for v in p], "sizeM": size}
    targets = {}
    for part, (node, roots) in TARGETS.items():
        objs = meshes([o[r] for r in roots])
        targets[part] = {"node": node} | (sweep_box(o[node], objs) if part == "crank" else box_in(o[node], objs))
    for name in KEY_NAMES:
        key = o[f"Key_{name}"]
        targets[f"key{name}"] = {"node": key.name} | box_in(key, [key])
    leaf_l = meshes([o["LeafL"]])
    leaf_r = meshes([o["LeafR"]])
    # How far each leaf reaches from its hinge across the floor: the open leaves sweep that far toward the player.
    reach_l = float(np.abs(np.concatenate([world_verts(m) for m in leaf_l])[:, 0] - at("LeafL").x).max())
    reach_r = float(np.abs(np.concatenate([world_verts(m) for m in leaf_r])[:, 0] - at("LeafR").x).max())
    frame_pts = np.concatenate([world_verts(m) for m in meshes([gate])])
    windlass_pts = np.concatenate([world_verts(m) for m in meshes([windlass])])
    drum = o["Drum"].matrix_world.translation
    rest_z = {tag: o[f"{tag}_Body"].location.z for tag in ("PadU", "PadL")} | {n: o[n].location.z for n in ("FloorBolt_L", "FloorBolt_R")}

    info = {
        "about": "The castle gate of Rukul's Wrath's first mini-game (Gatehouse Lockdown): facts for the app, written by tools/blender/build_gate.py.",
        "frame": "glTF's: +y up, the gate's lock side toward +z (the player), +x to the player's right; meters. keyholes: in the "
        "gate's frame, the bodies at rest; beacons and targets: in their node's frame, every node at rest (no turn).",
        "scale": {"gate": GATE_SCALE, "windlass": WINDLASS_SCALE, "keys": KEY_SCALE},
        "files": {"gate": "gate.glb", "windlass": "windlass.glb", "keys": "gate_keys.glb"},
        "nodes": NODES | {"keyNodes": {name: f"Key_{name}" for name in KEY_NAMES}},
        "travel": {
            "leafOpenDeg": LEAF_OPEN_DEG,
            "haspOpenDeg": HASP_OPEN_DEG,
            "boltTurnDeg": BOLT_TURN_DEG,
            "topBoltM": round(BOLT_TRAVEL * GATE_SCALE, 4),
            "drawbarM": round(BAR_TRAVEL * GATE_SCALE, 4),
            "floorRaiseM": round(FLOOR_RAISE * GATE_SCALE, 4),
            "latchDropM": round(LATCH_DROP * GATE_SCALE, 4),
            "lockLiftM": [round(v * GATE_SCALE, 4) for v in LOCK_LIFT],
            "floorLiftM": round(FLOOR_LIFT * GATE_SCALE, 4),
            "keyFrontM": KEY_FRONT_M,
            "keyInM": KEY_IN_M,
            "keyOutM": KEY_OUT_M,
            "keyLockScale": KEY_LOCK_SCALE,
        },
        "keyholes": keyholes,
        "beacons": beacons,
        "targets": targets,
        "floor": {
            "gate": {"xM": [round(float(frame_pts[:, 0].min()), 4), round(float(frame_pts[:, 0].max()), 4)], "zM": [round(float(-frame_pts[:, 1].max()), 4), round(float(-frame_pts[:, 1].min()), 4)], "heightM": round(float(frame_pts[:, 2].max()), 4)},
            "leafReachM": {"left": round(reach_l, 4), "right": round(reach_r, 4)},
            "hingesX": {"left": round(at("LeafL").x, 4), "right": round(at("LeafR").x, 4)},
            "windlass": {"xM": [round(float(windlass_pts[:, 0].min()), 4), round(float(windlass_pts[:, 0].max()), 4)], "zM": [round(float(-windlass_pts[:, 1].max()), 4), round(float(-windlass_pts[:, 1].min()), 4)], "heightM": round(float(windlass_pts[:, 2].max()), 4)},
            "drum": gl(drum),
        },
        "triangles": {
            "source": before_tris,
            "gate": sum(tris(m) for m in meshes([gate])),
            "windlass": sum(tris(m) for m in meshes([windlass])),
            "keys": sum(tris(m) for m in meshes([keys])),
            "decimated": {k: list(v) for k, v in sorted(decimated.items())},
        },
        "textures": {"source": before_images, "gateAtlas": gate_atlas, "windlassAtlas": windlass_atlas},
    }

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    info["glbBytes"] = {
        "gate": export(OUT_DIR / "gate.glb", [gate]),
        "windlass": export(OUT_DIR / "windlass.glb", [windlass]),
        "keys": export(OUT_DIR / "gate_keys.glb", [keys]),
    }
    (OUT_DIR / "gate.json").write_text(json.dumps(info, indent=1) + "\n", encoding="utf-8")

    built = built_shots(rest_z)
    save_sheet([source, built[:3], built[3:]])
    bpy.ops.wm.open_mainfile(filepath=str(SRC))
    return info


if __name__ == "__main__":
    build()
