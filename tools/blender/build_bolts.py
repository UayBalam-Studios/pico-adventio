"""The ballista mini-game's bolt and bolt rack (2026-11-23): low-poly models built from nothing.

Runs inside Blender 5.2: `blender --background --factory-startup --python tools/blender/build_bolts.py` (through the
Blender MCP bridge it works only in an empty file: there, loading a file mid-script leaves operators without a context).
It builds in an empty scene and writes, in app/src/main/assets/minigame/:
  bolt.glb       one bolt, centered on its origin, its tip toward glTF's +Z: an octagonal wooden shaft, a socketed iron
                 bodkin head, an iron nock cap, three leather vanes with a swept fletching cut (one straight up, so a
                 loaded bolt's other two lie low either side of the groove) and cord bindings behind the socket and at
                 both ends of the vanes. Its length is ballista.json's boltLengthM (tools/blender/build_ballista.py).
  bolt_rack.glb  a wooden rack with iron bands, its origin on the floor under its middle, its front toward glTF's +Z,
                 holding three bolts tip up (nodes rack_bolt_0..2, left to right; the app hides the one taken while a
                 bolt is loaded).
The wood is a patch of the ballista's own texture (ballista.glb's base colour), so the rack matches the machine and the
shafts are the same wood, lighter; the rest are plain PBR colours. PICO renders colours darker than Blender does (F69),
and an all-metal surface with nothing to reflect goes nearly black, so the iron is only half metallic.
"""

import json
import math
import struct
import tempfile
from pathlib import Path

import bmesh
import bpy
from mathutils import Matrix, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
OUT_DIR = REPO / "app" / "src" / "main" / "assets" / "minigame"
BALLISTA_INFO = OUT_DIR / "ballista.json"
BALLISTA_GLB = OUT_DIR / "ballista.glb"

# The bolt, in meters.
SHAFT_RADIUS = 0.016
SHAFT_SIDES = 8
HEAD_LENGTH = 0.17
HEAD_WIDTH = 0.052
SOCKET_LENGTH = 0.06
SOCKET_RADIUS = 0.021
SOCKET_INTO_HEAD = 0.004  # the socket runs this far into the head, so their ends never share a plane
NOCK_LENGTH = 0.03
NOCK_RADIUS = 0.019
VANES = 3
VANE_LENGTH = 0.24
VANE_HEIGHT = 0.058
VANE_THICKNESS = 0.003
VANE_FROM_TAIL = 0.04
# The vanes' outline, tail to tip, as (share of VANE_LENGTH, share of VANE_HEIGHT): tall at the back, sweeping down to
# the shaft toward the tip. Convex, so each side is one face.
VANE_PROFILE = ((0.0, 0.0), (0.08, 1.0), (0.35, 0.88), (0.68, 0.5), (1.0, 0.0))
# Cord wrapped round the shaft behind the socket and over the vanes' ends.
WRAP_LENGTH = 0.014
WRAP_RADIUS = SHAFT_RADIUS + 0.0035

# The rack: a base plank, two uprights and two crossbars, the bolts standing in a row.
RACK_WIDTH = 0.56
RACK_DEPTH = 0.3
RACK_BASE_HEIGHT = 0.07
RACK_UPRIGHT = 0.06
RACK_UPRIGHT_HEIGHT = 1.0
RACK_BAR_HEIGHTS = (0.45, 0.9)
RACK_BAR = 0.06
RACK_BOLT_GAP = 0.14
RACK_BOLTS = 3
RACK_BAND = 0.012

# The wood: the plank grain at WOOD_PATCH in the ballista's 2048 px base colour (x, y from the top, width, height in
# pixels). Each wooden face shows the whole patch, its grain along the piece; SHAFT_TINT lightens the shafts' copy
# (fresh ash, and easier to follow in flight).
WOOD_PATCH = (898, 1420, 222, 76)
SHAFT_TINT = (1.35, 1.25, 1.1)
JPEG_QUALITY = 88

IRON = (0.44, 0.45, 0.48, 1.0)
LEATHER = (0.62, 0.16, 0.1, 1.0)
CORD = (0.16, 0.12, 0.09, 1.0)


def material(name, color, metallic=0.0, roughness=0.7):
    m = bpy.data.materials.new(name)
    if m.node_tree is None:  # Blender 5 gives every new material its node tree (use_nodes is deprecated)
        m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = color
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    return m


def ballista_base_colour():
    """ballista.glb's base colour image (tools/blender/build_ballista.py), loaded into Blender from the GLB's bytes."""
    data = BALLISTA_GLB.read_bytes()
    length = struct.unpack_from("<I", data, 12)[0]
    gltf = json.loads(data[20 : 20 + length])
    texture = gltf["materials"][0]["pbrMetallicRoughness"]["baseColorTexture"]["index"]
    view = gltf["bufferViews"][gltf["images"][gltf["textures"][texture]["source"]]["bufferView"]]
    start = 20 + length + 8 + view.get("byteOffset", 0)
    path = Path(bpy.app.tempdir or tempfile.gettempdir()) / "ballista_basecolor.jpg"
    path.write_bytes(data[start : start + view["byteLength"]])
    return bpy.data.images.load(str(path))


def wood_image(name, source, tint=(1.0, 1.0, 1.0)):
    """WOOD_PATCH cut from [source], its colour times [tint], as a new image [name]."""
    import numpy as np

    x, y, w, h = WOOD_PATCH
    width, height = source.size
    px = np.empty(width * height * 4, dtype=np.float32)
    source.pixels.foreach_get(px)
    patch = px.reshape(height, width, 4)[height - y - h : height - y, x : x + w].copy()  # Blender's rows run up from the bottom
    patch[..., :3] = np.clip(patch[..., :3] * np.array(tint, dtype=np.float32), 0.0, 1.0)
    img = bpy.data.images.new(name, w, h)
    img.pixels.foreach_set(patch.ravel())
    img.file_format = "JPEG"
    return img


def wood_material(name, image):
    m = material(name, (1.0, 1.0, 1.0, 1.0), roughness=0.8)
    tex = m.node_tree.nodes.new("ShaderNodeTexImage")
    tex.image = image
    m.node_tree.links.new(tex.outputs["Color"], m.node_tree.nodes["Principled BSDF"].inputs["Base Color"])
    return m


def cone(bm, segments, r1, r2, depth, z_from, mat_index, turn=0.0, uv=None):
    """A cone (or cylinder) along +Z from z_from, its faces given material [mat_index]. With [uv], the wood patch runs
    along it (u) and once round it (v), and lies flat on its caps."""
    before = set(bm.faces)
    geom = bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=segments, radius1=r1, radius2=r2, depth=depth)
    verts = geom["verts"]
    bmesh.ops.rotate(bm, verts=verts, cent=Vector(), matrix=Matrix.Rotation(turn, 3, "Z"))
    bmesh.ops.translate(bm, verts=verts, vec=Vector((0, 0, z_from + depth / 2)))
    for f in set(bm.faces) - before:
        f.material_index = mat_index
        if uv is None:
            continue
        f.normal_update()
        if abs(f.normal.z) > 0.9:
            r = max(r1, r2)
            for loop in f.loops:
                loop[uv].uv = (loop.vert.co.x / (2 * r) + 0.5, loop.vert.co.y / (2 * r) + 0.5)
            continue
        angles = [math.atan2(loop.vert.co.y, loop.vert.co.x) % (2 * math.pi) for loop in f.loops]
        if max(angles) - min(angles) > math.pi:  # the side face across the seam
            angles = [a + 2 * math.pi if a < math.pi else a for a in angles]
        for loop, a in zip(f.loops, angles):
            loop[uv].uv = ((loop.vert.co.z - z_from) / depth, a / (2 * math.pi))


def box(bm, size, center, mat_index, uv=None):
    """A box of [size] at [center]. With [uv], each face shows the whole wood patch, its grain along the longer side."""
    before = set(bm.faces)
    geom = bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, verts=geom["verts"], vec=Vector(size))
    bmesh.ops.translate(bm, verts=geom["verts"], vec=Vector(center))
    for f in set(bm.faces) - before:
        f.material_index = mat_index
        if uv is None:
            continue
        f.normal_update()
        across = max(range(3), key=lambda i: abs(f.normal[i]))
        a, b = [i for i in range(3) if i != across]
        u, v = (a, b) if size[a] >= size[b] else (b, a)
        for loop in f.loops:
            p = loop.vert.co
            loop[uv].uv = ((p[u] - center[u]) / size[u] + 0.5, (p[v] - center[v]) / size[v] + 0.5)


def vane(bm, angle, z_tail, mat_index):
    """A leather vane: VANE_PROFILE in the plane through the axis at [angle], VANE_THICKNESS thick."""
    r = SHAFT_RADIUS * 0.9
    outline = [(r + VANE_HEIGHT * h, z_tail + VANE_LENGTH * s) for s, h in VANE_PROFILE]
    radial = Vector((math.cos(angle), math.sin(angle), 0))
    across = Vector((-math.sin(angle), math.cos(angle), 0)) * (VANE_THICKNESS / 2)
    front = [bm.verts.new(radial * d + Vector((0, 0, z)) + across) for d, z in outline]
    back = [bm.verts.new(radial * d + Vector((0, 0, z)) - across) for d, z in outline]
    n = len(outline)
    faces = [bm.faces.new(front), bm.faces.new(list(reversed(back)))]
    for i in range(n):
        j = (i + 1) % n
        faces.append(bm.faces.new([front[i], back[i], back[j], front[j]]))
    for f in faces:
        f.material_index = mat_index


def build_bolt(length, mats):
    """The bolt along +Z (tip up), centered on the origin, then turned so its tip points along -Y (glTF's +Z)."""
    me = bpy.data.meshes.new("bolt")
    for m in mats:
        me.materials.append(m)
    bm = bmesh.new()
    uv = bm.loops.layers.uv.verify()
    turn = math.pi / SHAFT_SIDES
    tail = -length / 2
    head_from = length / 2 - HEAD_LENGTH
    socket_from = head_from - SOCKET_LENGTH + SOCKET_INTO_HEAD
    shaft_from = tail + NOCK_LENGTH * 0.5
    shaft_to = socket_from + SOCKET_LENGTH * 0.4
    cone(bm, SHAFT_SIDES, SHAFT_RADIUS, SHAFT_RADIUS, shaft_to - shaft_from, shaft_from, 0, turn, uv)
    cone(bm, SHAFT_SIDES, NOCK_RADIUS, NOCK_RADIUS * 0.85, NOCK_LENGTH, tail, 1, turn)
    cone(bm, SHAFT_SIDES, SOCKET_RADIUS * 0.85, SOCKET_RADIUS, SOCKET_LENGTH, socket_from, 1, turn)
    # A bodkin: four-sided, its faces up, down and to the sides.
    cone(bm, 4, HEAD_WIDTH / 2 * math.sqrt(2), 0.0, HEAD_LENGTH, head_from, 1, math.pi / 4)
    vane_from = tail + VANE_FROM_TAIL
    for k in range(VANES):
        vane(bm, math.pi / 2 + k * 2 * math.pi / VANES, vane_from, 2)
    for z in (socket_from - WRAP_LENGTH, vane_from - WRAP_LENGTH * 0.3, vane_from + VANE_LENGTH - WRAP_LENGTH * 0.7):
        cone(bm, SHAFT_SIDES, WRAP_RADIUS, WRAP_RADIUS, WRAP_LENGTH, z, 3, turn)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = p.material_index in (0, 3)
    obj = bpy.data.objects.new("bolt", me)
    bpy.context.scene.collection.objects.link(obj)
    # Its local +Z (the tip) to Blender's -Y, which glTF's export turns to +Z; local +Y (the top vane) to Blender's +Z.
    me.transform(Matrix.Rotation(math.radians(90), 4, "X"))
    return obj


def build_rack(bolt_mesh, mats, length):
    """The rack in Blender's frame (Z up, its front toward -Y: glTF's +Z), its origin on the floor under its middle."""
    root = bpy.data.objects.new("bolt_rack", None)
    bpy.context.scene.collection.objects.link(root)
    me = bpy.data.meshes.new("rack_stand")
    for m in mats:
        me.materials.append(m)
    bm = bmesh.new()
    uv = bm.loops.layers.uv.verify()
    box(bm, (RACK_WIDTH, RACK_DEPTH, RACK_BASE_HEIGHT), (0, 0, RACK_BASE_HEIGHT / 2), 0, uv)
    half = RACK_WIDTH / 2 - RACK_UPRIGHT / 2
    for x in (-half, half):
        box(bm, (RACK_UPRIGHT, RACK_UPRIGHT, RACK_UPRIGHT_HEIGHT), (x, 0, RACK_BASE_HEIGHT + RACK_UPRIGHT_HEIGHT / 2), 0, uv)
    for z in RACK_BAR_HEIGHTS:
        box(bm, (RACK_WIDTH, RACK_BAR, RACK_BAR), (0, 0, z), 0, uv)
        for x in (-half, half):
            box(bm, (RACK_UPRIGHT + 2 * RACK_BAND, RACK_BAR + 2 * RACK_BAND, RACK_BAR * 0.6), (x, 0, z), 1)
    bm.to_mesh(me)
    bm.free()
    stand = bpy.data.objects.new("rack_stand", me)
    bpy.context.scene.collection.objects.link(stand)
    stand.parent = root
    for k in range(RACK_BOLTS):
        b = bpy.data.objects.new(f"rack_bolt_{k}", bolt_mesh)
        bpy.context.scene.collection.objects.link(b)
        b.parent = root
        # The bolt mesh's tip is along -Y: standing it up turns -Y to +Z (-90 degrees about X), its tail on the base,
        # and its top vane to -Y, toward the rack's front.
        b.rotation_euler = (math.radians(-90), 0, 0)
        b.location = ((k - (RACK_BOLTS - 1) / 2) * RACK_BOLT_GAP, 0, RACK_BASE_HEIGHT + length / 2)
    return root


def export(objects, active, path):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objects:
        o.select_set(True)
    bpy.context.view_layer.objects.active = active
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


def build():
    length = json.loads(BALLISTA_INFO.read_text(encoding="utf-8"))["boltLengthM"]
    if bpy.app.background:
        bpy.ops.wm.read_homefile(use_empty=True)
    grain = ballista_base_colour()
    mats = [
        wood_material("bolt_wood", wood_image("bolt_wood", grain, SHAFT_TINT)),
        material("bolt_iron", IRON, metallic=0.5, roughness=0.45),
        material("bolt_vane", LEATHER, roughness=0.85),
        material("bolt_cord", CORD, roughness=0.9),
    ]
    bolt = build_bolt(length, mats)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    export([bolt], bolt, OUT_DIR / "bolt.glb")

    rack_mats = [wood_material("rack_wood", wood_image("rack_wood", grain)), mats[1]]
    root = build_rack(bolt.data, rack_mats, length)
    export([root, *root.children_recursive], root, OUT_DIR / "bolt_rack.glb")

    return {
        "boltLengthM": length,
        "boltTriangles": sum(len(p.vertices) - 2 for p in bolt.data.polygons),
        "rackHeightM": round(RACK_BASE_HEIGHT + length, 4),
        "rackWidthM": RACK_WIDTH,
        "rackDepthM": RACK_DEPTH,
        "boltBytes": (OUT_DIR / "bolt.glb").stat().st_size,
        "rackBytes": (OUT_DIR / "bolt_rack.glb").stat().st_size,
    }


if __name__ == "__main__":
    print("build_bolts", build())
