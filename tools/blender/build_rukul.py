"""Rukul, the crimson dragon of Rukul's Wrath (fantasy-castle-defense): model, rig, clips and the room flight path.

Runs inside Blender 5.2: through the Blender MCP bridge, or `blender --background --python tools/blender/build_rukul.py`.
It rebuilds the whole scene from nothing (it clears the open file first), then writes, in
design/source/fantasy-castle-defense/:
  rukul.blend      the editable source, with the room around the window as a reference collection
  rukul.glb        one skinned mesh and its armature, with the clips in CLIPS (roam loops around the room); the app
                   bundles a copy, with rukul.path.json, as app/src/main/assets/creatures/rukul.glb and rukul.json
  rukul.path.json  the roam path sampled for the app, the clips' timing and the build's clearance report

Source. By default (`build(source="tripo")`) Rukul is the human's Tripo Studio model, rukul_tripo.glb in the same folder
(2026-10-29): imported, scaled and pivoted, its bones renamed (TRIPO_BONES), and the clips below retargeted onto its
rig. `build(source="procedural")` builds the earlier procedural dragon instead, described next.

Look. Rukul follows the dragon in the story's clips (s3, s3-a and s3-c): huge four-fingered wings with scalloped,
pointed trailing edges and a hooked thumb, a long angular head under heavy brows with two tall horns sweeping back and a
crown of smaller horns and jaw spikes behind them, wide overlapping tan plates from the chin to the belly, a muscular
chest and haunches, a ridge of small dark spines, and dark crimson-brown scales. The body and head are lofted from
shaped cross-sections; their scales, plates and wing veins are procedural shaders baked into a colour and a normal
texture, since glTF carries only images.

Frames. Blender is Z-up. The app's room frame (RoomConfigCore: x right of the screen's center line, y up from the
floor, z from the screen toward the user) is Blender (x, -y, z), so glTF's +Y-up export lands in it unchanged. The
window's floor point is the origin, its center stands WINDOW_CENTER_H up and the user USER_DISTANCE from the screen.
Rukul faces -Y in his rest pose (toward the user, as a prop at yaw 0 does); his left is +X (Blender's .L side).

Clips. `roam` carries its own path: the `path` bone flies Rukul on a two-lap tour round the room's props (window frame,
absolute; ROAM_WAYPOINTS), swooping low and climbing, gliding and beating, hovering once to face you. The others are
local: `path` stays at the origin, so the app stands the entity where he is (from rukul.path.json) and
faces it where he should look. Every clip keys every bone, so no clip inherits another's pose. Flying, he holds the
streamlined shape of the human's flight pose reference (2026-11-11): wings spread flat (wing_spread), back level, a
long rising neck, the tail carried on in a long line (FLIGHT_SHAPE), front legs tucked to the chest and hind legs
folded under the hips with the paws trailing (2026-11-19). His legs hold a dragon's stances (LEG_STANCES: flight;
ready; clench; strike; lying), and legs_alive keeps them flexing and clawing, so they never hang stiff while the wings
beat. The breath's fire is a particle simulation (fire_sim, FIRE_KINDS) baked onto bones of its own, one puff each,
since glTF can't carry particles; the app can add Spatial Editor particles at his mouth
(assets/creatures/rukul_fire.bundle).
"""

import json
import math
import random
from pathlib import Path

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Quaternion, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
OUT_DIR = REPO / "design" / "source" / "fantasy-castle-defense"
STORY = REPO / "docs" / "content" / "stories" / "fantasy-castle-defense.json"
PROPS_DIR = REPO / "app" / "src" / "main" / "assets" / "props"

FPS = 24
METERS_PER_DP = 0.0008  # RoomConfig.FALLBACK_METERS_PER_DP
ROOM_SCALE = 2.5  # RoomConfig.SCALE: a room prop is heightDp x METERS_PER_DP x ROOM_SCALE tall
WINDOW_CENTER_H = 1.4  # RoomConfigCore.FALLBACK_HEIGHT_M
USER_DISTANCE = 1.75  # RoomConfigCore.FALLBACK_DISTANCE_M
EYE_H = 1.3  # a seated user's eyes: the preview camera and the F45 check
TEXTURE_SIZE = 2048

# Rukul's body axes in his rest pose (and in the path bone's frame).
FWD = Vector((0.0, -1.0, 0.0))
UP = Vector((0.0, 0.0, 1.0))
LEFT = Vector((1.0, 0.0, 0.0))

# His model is drawn around this point (between the wing roots and the hips), then shifted so it sits at the origin:
# the path bone turns him about it.
PIVOT = Vector((0.0, -0.16, 0.08))

CLIPS = ("roam", "hover", "glide", "breath", "fall", "down")

# Colours (linear), from the clips' painted dragon.
SCALE_SIDE = (0.42, 0.06, 0.03)
SCALE_BACK = (0.13, 0.016, 0.01)
MEMBRANE_UNDER = (0.8, 0.12, 0.035)
MEMBRANE_TOP = (0.24, 0.03, 0.014)
PLATE = (0.24, 0.05, 0.025)
HORN = (0.62, 0.28, 0.17)
HORN_DARK = (0.25, 0.07, 0.04)
DARK = (0.06, 0.02, 0.015)
MOUTH_COLOR = (0.13, 0.012, 0.014)


def room(x, h, z):
    """A point in the app's room frame (x right, h up from the floor, z toward the user) in Blender."""
    return Vector((x, -z, h))


def M(v):
    """A design-coordinate point moved so PIVOT is the origin."""
    return Vector(v) - PIVOT


def P(x, y, z):
    return M((x, y, z))


def side_x(v, sx):
    return Vector((v[0] * sx, v[1], v[2]))


# --------------------------------------------------------------------------------------------------------------------
# Scene


def reset_scene():
    if bpy.context.object and bpy.context.object.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    for coll in (bpy.data.meshes, bpy.data.armatures, bpy.data.materials, bpy.data.actions, bpy.data.cameras,
                 bpy.data.lights, bpy.data.images, bpy.data.curves):
        for block in list(coll):
            coll.remove(block)
    for c in list(bpy.data.collections):
        bpy.data.collections.remove(c)
    scene = bpy.context.scene
    scene.render.fps = FPS
    scene.render.fps_base = 1.0
    scene.unit_settings.system = "METRIC"
    scene.unit_settings.scale_length = 1.0


def collection(name):
    c = bpy.data.collections.get(name)
    if c is None:
        c = bpy.data.collections.new(name)
        bpy.context.scene.collection.children.link(c)
    return c


def link(obj, coll):
    coll.objects.link(obj)
    return obj


def mesh_object(name, bm, coll, mat=None):
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    obj = link(bpy.data.objects.new(name, me), coll)
    if mat:
        me.materials.append(mat)
    return obj


def apply_modifiers(obj):
    deps = bpy.context.evaluated_depsgraph_get()
    evaluated = obj.evaluated_get(deps)
    me = bpy.data.meshes.new_from_object(evaluated)
    old = obj.data
    obj.modifiers.clear()
    obj.data = me
    bpy.data.meshes.remove(old)
    me.name = obj.name


def smooth_shade(obj):
    for poly in obj.data.polygons:
        poly.use_smooth = True


def select_only(obj):
    for o in bpy.context.selected_objects:
        o.select_set(False)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj


# --------------------------------------------------------------------------------------------------------------------
# Materials. Shader builds the procedural ones (baked later) and the final textured ones; flat() the rest.


class Shader:
    def __init__(self, name, roughness=0.55, metallic=0.0):
        m = bpy.data.materials.new(name)
        m.use_nodes = True
        m.use_backface_culling = True
        nt = m.node_tree
        for n in list(nt.nodes):
            nt.nodes.remove(n)
        self.mat, self.nodes, self.links = m, nt.nodes, nt.links
        out = self.nodes.new("ShaderNodeOutputMaterial")
        self.bsdf = self.nodes.new("ShaderNodeBsdfPrincipled")
        self.links.new(self.bsdf.outputs["BSDF"], out.inputs["Surface"])
        self.bsdf.inputs["Roughness"].default_value = roughness
        self.bsdf.inputs["Metallic"].default_value = metallic
        self._coord = None

    @property
    def coord(self):
        if self._coord is None:
            self._coord = self.nodes.new("ShaderNodeTexCoord").outputs["Object"]
        return self._coord

    def feed(self, socket, value):
        if isinstance(value, bpy.types.NodeSocket):
            self.links.new(value, socket)
        else:
            socket.default_value = value

    def voronoi(self, scale, feature="F1", randomness=1.0):
        n = self.nodes.new("ShaderNodeTexVoronoi")
        n.voronoi_dimensions = "3D"
        n.feature = feature
        n.inputs["Scale"].default_value = scale
        n.inputs["Randomness"].default_value = randomness
        self.links.new(self.coord, n.inputs["Vector"])
        return n.outputs["Distance"]

    def noise(self, scale, detail=3.0):
        n = self.nodes.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value = scale
        n.inputs["Detail"].default_value = detail
        self.links.new(self.coord, n.inputs["Vector"])
        return n.outputs["Fac"]

    def remap(self, value, a, b, c=0.0, d=1.0):
        n = self.nodes.new("ShaderNodeMapRange")
        n.clamp = True
        self.feed(n.inputs["Value"], value)
        n.inputs["From Min"].default_value = a
        n.inputs["From Max"].default_value = b
        n.inputs["To Min"].default_value = c
        n.inputs["To Max"].default_value = d
        return n.outputs["Result"]

    def normal_z(self):
        g = self.nodes.new("ShaderNodeNewGeometry")
        s = self.nodes.new("ShaderNodeSeparateXYZ")
        self.links.new(g.outputs["Normal"], s.inputs["Vector"])
        return s.outputs["Z"]

    def vec(self, op, a, b=None, scale=None):
        n = self.nodes.new("ShaderNodeVectorMath")
        n.operation = op
        self.feed(n.inputs[0], a)
        if b is not None:
            self.feed(n.inputs[1], b)
        if scale is not None:
            self.feed(n.inputs[3], scale)
        return n.outputs["Vector"]

    def mix(self, a, b, f):
        return self.vec("ADD", a, self.vec("SCALE", self.vec("SUBTRACT", b, a), scale=f))

    def shade(self, color, f):
        return self.vec("SCALE", color, scale=f)

    def finish(self, color, height=None, strength=0.5, distance=0.002):
        self.links.new(color, self.bsdf.inputs["Base Color"])
        if height is not None:
            bump = self.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = strength
            bump.inputs["Distance"].default_value = distance
            self.feed(bump.inputs["Height"], height)
            self.links.new(bump.outputs["Normal"], self.bsdf.inputs["Normal"])
        return self.mat


def scales_shader():
    sh = Shader("Rukul_Scales", roughness=0.55)
    top = sh.remap(sh.voronoi(115, "DISTANCE_TO_EDGE", 0.9), 0.0, 0.12)  # 0 in the grooves between scales
    dorsal = sh.remap(sh.normal_z(), 0.1, 0.85)
    color = sh.mix(SCALE_SIDE, SCALE_BACK, dorsal)
    color = sh.shade(color, sh.remap(sh.noise(6.0, 4.0), 0.3, 0.7, 0.75, 1.2))
    color = sh.shade(color, sh.remap(top, 0.0, 1.0, 0.58, 1.0))
    return sh.finish(color, top, strength=0.55, distance=0.0025)


def membrane_shader():
    sh = Shader("Rukul_Membrane", roughness=0.62)
    vein = sh.remap(sh.voronoi(4.5, "DISTANCE_TO_EDGE", 1.0), 0.0, 0.018, 1.0, 0.0)
    wrinkle = sh.remap(sh.voronoi(140, "DISTANCE_TO_EDGE", 1.0), 0.0, 0.12)
    upper = sh.remap(sh.normal_z(), -0.3, 0.6)
    color = sh.mix(MEMBRANE_UNDER, MEMBRANE_TOP, upper)
    color = sh.shade(color, sh.remap(sh.noise(4.0, 3.0), 0.3, 0.7, 0.8, 1.15))
    color = sh.shade(color, sh.remap(vein, 0.0, 1.0, 1.0, 0.7))
    height = sh.vec("ADD", sh.vec("SCALE", (1, 1, 1), scale=vein), sh.vec("SCALE", (0.15, 0.15, 0.15), scale=wrinkle))
    sep = sh.nodes.new("ShaderNodeSeparateXYZ")
    sh.links.new(height, sep.inputs["Vector"])
    return sh.finish(color, sep.outputs["X"], strength=0.35, distance=0.002)


def plates_shader():
    sh = Shader("Rukul_Plates", roughness=0.42, metallic=0.25)
    color = sh.shade(PLATE, sh.remap(sh.noise(12.0, 5.0), 0.35, 0.65, 0.62, 1.1))
    return sh.finish(color, sh.noise(110.0, 8.0), strength=0.12, distance=0.001)


def horn_shader():
    sh = Shader("Rukul_Horn", roughness=0.48)
    color = sh.mix(HORN_DARK, HORN, sh.remap(sh.noise(9.0, 4.0), 0.3, 0.7))
    cracks = sh.remap(sh.voronoi(30, "DISTANCE_TO_EDGE", 1.0), 0.0, 0.05)
    color = sh.shade(color, sh.remap(cracks, 0.0, 1.0, 0.6, 1.0))
    return sh.finish(color, cracks, strength=0.3, distance=0.001)


def dark_shader():
    sh = Shader("Rukul_Dark", roughness=0.4)
    color = sh.shade(DARK, sh.remap(sh.noise(20.0, 3.0), 0.3, 0.7, 0.7, 1.4))
    return sh.finish(color)


def mouth_shader():
    sh = Shader("Rukul_Mouth", roughness=0.7)
    return sh.finish(sh.shade(MOUTH_COLOR, sh.remap(sh.noise(25.0, 3.0), 0.3, 0.7, 0.7, 1.3)))


def flat(name, color, roughness=0.5, emission=None, alpha=1.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (*color, 1.0)
    bsdf.inputs["Roughness"].default_value = roughness
    if emission:
        # Strength 1: glTF's plain emissiveFactor, with no KHR_materials_emissive_strength to rely on.
        bsdf.inputs["Emission Color"].default_value = (*emission, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 1.0
    bsdf.inputs["Alpha"].default_value = alpha
    # Opaque parts are closed shells, so glTF can cull their backs; see-through ones (the flames) stay double-sided so
    # they still show from inside, when the fire reaches the user.
    m.use_backface_culling = alpha >= 1.0
    if alpha < 1.0:
        m.surface_render_method = "BLENDED"
    m.diffuse_color = (*color, alpha)
    return m


def textured(name, color_img, normal_img, roughness, metallic=0.0):
    sh = Shader(name, roughness, metallic)
    tex = sh.nodes.new("ShaderNodeTexImage")
    tex.image = color_img
    ntex = sh.nodes.new("ShaderNodeTexImage")
    ntex.image = normal_img
    nmap = sh.nodes.new("ShaderNodeNormalMap")
    sh.links.new(tex.outputs["Color"], sh.bsdf.inputs["Base Color"])
    sh.links.new(ntex.outputs["Color"], nmap.inputs["Color"])
    sh.links.new(nmap.outputs["Normal"], sh.bsdf.inputs["Normal"])
    return sh.mat


# --------------------------------------------------------------------------------------------------------------------
# The room around the window (reference only, never exported)


def build_reference():
    ref = collection("Reference")
    glass = flat("Ref_Glass", (0.55, 0.6, 0.68), roughness=0.2, alpha=0.35)
    console = flat("Ref_Console", (0.12, 0.13, 0.16), roughness=0.5, alpha=0.6)
    floor = flat("Ref_Floor", (0.32, 0.3, 0.28), roughness=0.9)
    person = flat("Ref_User", (0.25, 0.45, 0.75), roughness=0.6)

    def panel(name, width, height, center_h, mat):
        bm = bmesh.new()
        hw, hh = width / 2, height / 2
        vs = [bm.verts.new(room(x, center_h + y, 0.0)) for x, y in ((-hw, -hh), (hw, -hh), (hw, hh), (-hw, hh))]
        bm.faces.new(vs)
        return mesh_object(name, bm, ref, mat)

    mpd = METERS_PER_DP
    # The theater window (2640 x 1712 dp): the 1600 x 900 dp screen on top, the console under it (UiConfig).
    panel("Ref_Screen", 1600 * mpd, 900 * mpd, WINDOW_CENTER_H + 0.325, glass)
    panel("Ref_Console", 1600 * mpd, 760 * mpd, WINDOW_CENTER_H - (76 + 380) * mpd, console)
    outline = panel("Ref_WindowBounds", 2640 * mpd, 1712 * mpd, WINDOW_CENTER_H, None)
    outline.display_type = "WIRE"

    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=12, y_segments=12, size=3.5)
    flo = mesh_object("Ref_Floor", bm, ref, floor)
    flo.location = room(0.0, -0.002, 0.0)

    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, segments=16, radius1=0.22, radius2=0.18, depth=EYE_H - 0.15)
    bmesh.ops.translate(bm, verts=bm.verts, vec=Vector((0, 0, (EYE_H - 0.15) / 2)))
    head = bmesh.ops.create_uvsphere(bm, u_segments=12, v_segments=8, radius=0.11)
    bmesh.ops.translate(bm, verts=head["verts"], vec=Vector((0, 0, EYE_H)))
    you = mesh_object("Ref_User", bm, ref, person)
    you.location = room(0.0, 0.0, USER_DISTANCE)

    story = json.loads(STORY.read_text(encoding="utf-8"))
    catalog = json.loads((PROPS_DIR / "catalog.json").read_text(encoding="utf-8"))
    assets = {a["id"]: a for a in (catalog["props"] if isinstance(catalog, dict) else catalog)}
    for ref_prop in story["props"]:
        asset = assets[ref_prop["asset"]]
        spot = ref_prop["room"]
        file = PROPS_DIR / asset["file"]
        if not file.exists():
            file = PROPS_DIR / asset["ph"]
        before = set(bpy.data.objects)
        bpy.ops.import_scene.gltf(filepath=str(file))
        imported = [o for o in bpy.data.objects if o not in before]
        holder = link(bpy.data.objects.new("Ref_{}_{}".format(ref_prop["asset"], ref_prop["slot"]), None), ref)
        holder.empty_display_size = 0.2
        holder.location = room(spot["x"], 0.0, spot["z"])
        holder.rotation_euler = (0.0, 0.0, math.radians(spot["yawDeg"]))
        k = asset["heightDp"] * METERS_PER_DP * ROOM_SCALE
        holder.scale = (k, k, k)
        holder["radius"] = asset["halfWidthFrac"] * k
        holder["height"] = k
        for o in imported:
            for c in list(o.users_collection):
                c.objects.unlink(o)
            ref.objects.link(o)
            if o.parent is None:
                o.parent = holder
    return ref


# --------------------------------------------------------------------------------------------------------------------
# Lofted shapes: a centerline of stations (y, z, half width, half height, cross-section), from the tail end toward the
# head, each ring drawn around the centerline in the plane facing along it.

BUMPS = {  # (angle deg, width deg, amount): bulges added to a cross-section
    "chest": [(35, 32, 0.07), (145, 32, 0.07)],  # shoulder and pectoral muscle
    "hips": [(40, 30, 0.09), (140, 30, 0.09)],
    "skull": [(52, 16, 0.12), (128, 16, 0.12), (-15, 22, 0.10), (195, 22, 0.10)],
    "brow": [(46, 13, 0.3), (134, 13, 0.3), (-10, 22, 0.12), (190, 22, 0.12)],
    "snout": [(90, 18, 0.07)],
}


def angle_diff(a, b):
    return (a - b + math.pi) % (2 * math.pi) - math.pi


def profile(shape, theta):
    """A unit cross-section point at angle theta (0 = his left, 90 deg = up)."""
    c, s = math.cos(theta), math.sin(theta)

    def superellipse(n):
        return math.copysign(abs(c) ** (2 / n), c), math.copysign(abs(s) ** (2 / n), s)

    n = {"round": 2.0, "neck": 2.1, "chest": 2.3, "hips": 2.3, "skull": 2.6, "brow": 2.6, "snout": 3.2,
         "jaw": 2.4}[shape]
    x, y = superellipse(n)
    if shape == "chest" and s < 0:
        x *= 1.0 - 0.3 * abs(s)  # the keel the plates run down
    elif shape in ("skull", "brow") and s > 0:
        y *= 0.85
    elif shape == "snout" and s < 0:
        y *= 0.75
    elif shape == "jaw":
        if s > 0:
            y *= 0.45
        else:
            x *= 1.0 - 0.45 * abs(s)
    r = 1.0 + sum(a * math.exp(-(angle_diff(theta, math.radians(tc)) / math.radians(w)) ** 2)
                  for tc, w, a in BUMPS.get(shape, ()))
    return x * r, y * r


def catmull(p0, p1, p2, p3, u):
    return 0.5 * ((2 * p1) + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u +
                  (-p0 + 3 * p1 - 3 * p2 + p3) * u * u * u)


class Loft:
    def __init__(self, stations, sub):
        self.stations = stations
        pts = [Vector((0.0, s[0], s[1])) for s in stations]
        n = len(stations)
        self.samples = []
        for i in range(n - 1):
            for k in range(sub):
                u = k / sub
                c = catmull(pts[max(i - 1, 0)], pts[i], pts[i + 1], pts[min(i + 2, n - 1)], u)
                self.samples.append((c, i, u))
        self.samples.append((pts[-1], n - 2, 1.0))
        self.frames = []
        for idx in range(len(self.samples)):
            a = self.samples[max(idx - 1, 0)][0]
            b = self.samples[min(idx + 1, len(self.samples) - 1)][0]
            fwd = (b - a).normalized()  # toward the head
            self.frames.append((fwd, fwd.cross(LEFT).normalized()))

    def point(self, idx, theta, scale=1.0):
        c, i, u = self.samples[idx]
        _fwd, up = self.frames[idx]
        s0, s1 = self.stations[i], self.stations[i + 1]
        w = s0[2] + (s1[2] - s0[2]) * u
        h = s0[3] + (s1[3] - s0[3]) * u
        x0, y0 = profile(s0[4], theta)
        x1, y1 = profile(s1[4], theta)
        x, y = x0 + (x1 - x0) * u, y0 + (y1 - y0) * u
        return c + LEFT * (x * w * scale) + up * (y * h * scale)

    def index_at(self, y):
        return min(range(len(self.samples)), key=lambda i: abs(self.samples[i][0].y - y))

    def at(self, y, theta_deg, scale=1.0):
        return self.point(self.index_at(y), math.radians(theta_deg), scale)

    def frame_at(self, y):
        return self.frames[self.index_at(y)]

    def mesh(self, name, coll, mat, segs=16, subdiv=1):
        bm = bmesh.new()
        rings = [[bm.verts.new(M(self.point(idx, 2 * math.pi * j / segs))) for j in range(segs)]
                 for idx in range(len(self.samples))]
        for a, b in zip(rings, rings[1:]):
            for j in range(segs):
                bm.faces.new((a[j], a[(j + 1) % segs], b[(j + 1) % segs], b[j]))
        for ring, other in ((rings[0], rings[1]), (rings[-1], rings[-2])):
            c = sum((v.co for v in ring), Vector()) / segs
            d = c - sum((v.co for v in other), Vector()) / segs
            tip = bm.verts.new(c + d.normalized() * min(0.012, d.length * 0.5))
            for j in range(segs):
                bm.faces.new((ring[j], ring[(j + 1) % segs], tip))
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        obj = mesh_object(name, bm, coll, mat)
        if subdiv:
            s = obj.modifiers.new("Subdivision", "SUBSURF")
            s.levels = subdiv
            apply_modifiers(obj)
        smooth_shade(obj)
        return obj


# The head and jaw are drawn at their original length, then stretched from the back of the skull by HEAD_LENGTH.
HEAD_BACK = -0.665
HEAD_LENGTH = 1.18


def hy(y):
    return HEAD_BACK + (y - HEAD_BACK) * HEAD_LENGTH


# Tail tip to the top of the neck.
BODY = [
    (1.335, 0.085, 0.003, 0.004, "round"),
    (1.315, 0.040, 0.007, 0.008, "round"),
    (1.27, 0.000, 0.011, 0.012, "round"),
    (1.18, -0.022, 0.015, 0.017, "round"),
    (1.06, -0.012, 0.020, 0.023, "round"),
    (0.94, 0.000, 0.026, 0.030, "round"),
    (0.82, 0.012, 0.032, 0.037, "round"),
    (0.70, 0.022, 0.040, 0.046, "round"),
    (0.58, 0.032, 0.050, 0.057, "round"),
    (0.46, 0.040, 0.062, 0.070, "round"),
    (0.34, 0.046, 0.076, 0.084, "round"),
    (0.24, 0.050, 0.085, 0.090, "hips"),
    (0.14, 0.052, 0.102, 0.104, "hips"),
    (0.04, 0.052, 0.112, 0.116, "chest"),
    (-0.07, 0.054, 0.137, 0.138, "chest"),
    (-0.18, 0.058, 0.146, 0.151, "chest"),
    (-0.28, 0.072, 0.137, 0.143, "chest"),
    (-0.37, 0.100, 0.125, 0.140, "neck"),
    (-0.46, 0.140, 0.104, 0.117, "neck"),
    (-0.55, 0.180, 0.091, 0.103, "neck"),
    (-0.63, 0.212, 0.083, 0.092, "neck"),
    (-0.70, 0.236, 0.078, 0.086, "neck"),
]
# Back of the skull to the tip of the nose.
HEAD = [(hy(y), z, w, h, shape) for y, z, w, h, shape in [
    (-0.665, 0.250, 0.084, 0.087, "skull"),
    (-0.700, 0.258, 0.104, 0.099, "skull"),
    (-0.745, 0.262, 0.101, 0.090, "brow"),
    (-0.790, 0.256, 0.072, 0.064, "snout"),
    (-0.850, 0.248, 0.062, 0.055, "snout"),
    (-0.910, 0.240, 0.055, 0.048, "snout"),
    (-0.965, 0.233, 0.048, 0.040, "snout"),
    (-1.005, 0.228, 0.036, 0.032, "snout"),
    (-1.028, 0.226, 0.015, 0.016, "round"),
]]
# The hinge to the chin.
JAW = [(hy(y), z, w, h, shape) for y, z, w, h, shape in [
    (-0.680, 0.212, 0.070, 0.041, "jaw"),
    (-0.740, 0.205, 0.063, 0.039, "jaw"),
    (-0.820, 0.198, 0.054, 0.034, "jaw"),
    (-0.900, 0.192, 0.047, 0.028, "jaw"),
    (-0.965, 0.188, 0.037, 0.022, "jaw"),
    (-1.005, 0.187, 0.020, 0.013, "round"),
]]

HIND_LEG = [((0.06, 0.14, 0.05), 0.07), ((0.11, 0.12, 0.0), 0.085), ((0.145, 0.06, -0.10), 0.055),
            ((0.145, 0.20, -0.16), 0.032), ((0.145, 0.29, -0.18), 0.024)]
FRONT_LEG = [((0.05, -0.18, 0.02), 0.05), ((0.09, -0.19, -0.03), 0.06), ((0.115, -0.14, -0.12), 0.04),
             ((0.105, -0.23, -0.17), 0.026), ((0.105, -0.29, -0.18), 0.018)]

# Left wing (design coordinates): shoulder, elbow, wrist, four finger tips, and where the membrane meets the body.
WING = {
    "S": (0.08, -0.26, 0.15),
    "E": (0.40, -0.12, 0.24),
    "W": (0.80, -0.28, 0.26),
    "F1": (1.45, -0.05, 0.22),
    "F2": (1.33, 0.32, 0.18),
    "F3": (1.05, 0.58, 0.14),
    "F4": (0.64, 0.66, 0.10),
    "B": (0.10, 0.32, 0.07),
}
FINGERS = ("f1", "f2", "f3", "f4")

MOUTH = (0.0, hy(-1.03), 0.205)
FIRE_LENGTH = 1.6
FIRE_BONES = 4

# The fire breath as particles (2026-10-30, after "The fire effect looks very unrealistic and bad, can you enhance it
# using better particle simulation and VFX"). glTF can't carry a particle system, so fire_sim simulates them here and
# the clip bakes them: each particle is a bone of its own under the head, its puff skinned to it, flying out of the
# mouth, slowed by the air, tossed by gusts, rising with the heat, swelling and burning out. A bone carries one puff at
# a time and starts the next as the last dies, so each kind streams about count / life puffs a second. Per kind: bones,
# life (s), speed out of the mouth (m/s), cone (deg), radius at birth and at death (m), drag (1/s), rise (m/s², up),
# toss (the gusts, m/s²), the shells' materials (inner first), when it starts after FIRE_START (s), and how far
# along the stream it's born (m). The white core
# dies near the mouth, the yellow-and-orange flames carry the stream, red licks flare at its edges, embers fly past
# you and smoke rolls up after it, so the colour runs white to red along the flame as a particle's colour would.
FIRE_KINDS = {
    "core": dict(count=12, life=(0.18, 0.26), speed=(3.8, 4.4), cone=4.0, size=(0.035, 0.08), drag=0.6, rise=0.5,
                 toss=1.5, shells=("fire_white", "fire_yellow"), start=0.0, at=(0.0, 0.05)),
    "flame": dict(count=28, life=(0.38, 0.48), speed=(3.7, 4.3), cone=6.0, size=(0.05, 0.2), drag=0.45, rise=1.2,
                  toss=3.0, shells=("fire_yellow", "fire_orange"), start=0.02, at=(0.0, 0.1)),
    "lick": dict(count=10, life=(0.40, 0.50), speed=(3.0, 3.6), cone=11.0, size=(0.06, 0.22), drag=0.55, rise=1.8,
                 toss=4.5, shells=("fire_orange", "fire_red"), start=0.06, at=(0.1, 0.3)),
    "ember": dict(count=14, life=(0.55, 0.80), speed=(3.5, 4.6), cone=14.0, size=(0.014, 0.008), drag=0.4,
                  rise=-1.0, toss=6.0, shells=("fire_ember",), start=0.05, at=(0.0, 0.2)),
    "smoke": dict(count=6, life=(0.7, 0.9), speed=(1.4, 1.8), cone=10.0, size=(0.08, 0.28), drag=1.0, rise=1.4,
                  toss=1.5, shells=("fire_smoke",), start=0.3, at=(0.6, 0.9)),
}
# Colour (linear) and alpha per material; all but the smoke glow (emissive).
FIRE_MATERIALS = {
    "fire_white": ((1.0, 0.97, 0.82), 0.95), "fire_yellow": ((1.0, 0.8, 0.3), 0.85),
    "fire_orange": ((1.0, 0.36, 0.04), 0.4), "fire_red": ((0.95, 0.2, 0.02), 0.32),
    "fire_ember": ((1.0, 0.7, 0.25), 1.0), "fire_glow": ((1.0, 0.4, 0.06), 0.3),
    "fire_smoke": ((0.16, 0.14, 0.13), 0.2),
}
FIRE_PUFF_REF = 0.005  # a puff's radius at rest (m); its bone scales it up, so at rest it's a speck inside the mouth
FIRE_PARTICLES = ["flame.{:02d}".format(i) for i in range(sum(k["count"] for k in FIRE_KINDS.values()))]

SPINE_BONES = ["body", "spine.01", "spine.02", "neck.01", "neck.02", "neck.03", "head"] + \
    ["tail.0{}".format(i) for i in range(1, 7)]


def wing_bones(side):
    return ["wing_{}.{}".format(b, side) for b in ("upper", "fore") + FINGERS]


def tag(obj, bones, rigid=False):
    obj["bones"] = list(bones)
    obj["rigid"] = rigid
    return obj


def skin_tube(name, coll, chains, mat, subdiv=1):
    """A Skin-modifier tube through `chains` of (design point, radius), joined where a chain starts at a point another
    chain already has."""
    verts, edges, radii, index = [], [], [], {}
    for chain in chains:
        prev = None
        for p, r in chain:
            key = tuple(round(c, 5) for c in p)
            if key not in index:
                index[key] = len(verts)
                verts.append(M(p))
                radii.append((r, r))
            i = index[key]
            if prev is not None:
                edges.append((prev, i))
            prev = i
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, edges, [])
    obj = link(bpy.data.objects.new(name, me), coll)
    obj.modifiers.new("Skin", "SKIN")
    for i, sv in enumerate(me.skin_vertices[0].data):
        sv.radius = radii[i]
        sv.use_root = i == 0
    if subdiv:
        s = obj.modifiers.new("Subdivision", "SUBSURF")
        s.levels = subdiv
    apply_modifiers(obj)
    obj.data.materials.append(mat)
    smooth_shade(obj)
    return obj


def horn_chain(base, offsets, radii, sx):
    pts = [Vector(base)] + [Vector(base) + side_x(o, sx) for o in offsets]
    return [(tuple(p), r) for p, r in zip(pts, radii)]


def cone(bm, base, tip, radius, segments=6):
    axis = tip - base
    made = bmesh.ops.create_cone(bm, cap_ends=True, segments=segments, radius1=radius, radius2=0.0, depth=axis.length)
    rot = axis.to_track_quat("Z", "Y").to_matrix().to_4x4()
    bmesh.ops.transform(bm, verts=made["verts"], matrix=Matrix.Translation((base + tip) / 2) @ rot)


def ellipsoid(bm, center, radii, segments=10):
    made = bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=max(6, segments - 3), radius=1.0)
    bmesh.ops.transform(bm, verts=made["verts"], matrix=Matrix.Translation(center) @ Matrix.Diagonal((*radii, 1.0)))


def scallop(a, b, toward, depth, s):
    """A point on the trailing edge between a and b, curving in toward `toward`."""
    mid = (a + b) / 2
    return a.lerp(b, s) + (toward - mid).normalized() * depth * math.sin(math.pi * s)


def wing_membrane(side, coll, mat):
    sx = 1 if side == "L" else -1
    S, E, W, F1, F2, F3, F4, B = (M(side_x(WING[k], sx)) for k in ("S", "E", "W", "F1", "F2", "F3", "F4", "B"))
    bm = bmesh.new()

    tears = random.Random(5 if sx > 0 else 6)

    def fan(tip_a, tip_b, rings=8, across=10, depth=0.24):
        center = bm.verts.new(W)
        # A few notches torn into the edge: the outer rows pulled toward the wrist.
        torn = [0.0] + [tears.uniform(0.04, 0.1) if tears.random() < 0.35 else 0.0 for _ in range(across - 1)] + [0.0]
        grid = []
        for i in range(1, rings + 1):
            row = []
            for j in range(across + 1):
                reach = i / rings * (1.0 - torn[j] * max(0.0, (i / rings - 0.7) / 0.3))
                p = W.lerp(scallop(tip_a, tip_b, W, depth, j / across), reach)
                p.z -= 0.02 * math.sin(math.pi * j / across) * (i / rings)  # a little sag
                row.append(bm.verts.new(p))
            grid.append(row)
        for j in range(across):
            bm.faces.new((center, grid[0][j], grid[0][j + 1]))
        for i in range(rings - 1):
            for j in range(across):
                bm.faces.new((grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]))

    fan(F1, F2)
    fan(F2, F3)
    fan(F3, F4, depth=0.2)

    # Inner panel: a Coons patch between the arm (S-E-W), the last finger (W-F4), the trailing edge (F4-B) and the
    # body line (B-S).
    def arm(u):
        return S.lerp(E, u / 0.45) if u < 0.45 else E.lerp(W, (u - 0.45) / 0.55)

    def trailing(u):
        return scallop(B, F4, E, 0.17, u)

    nu, nv = 9, 8
    rows = []
    for j in range(nv + 1):
        v = j / nv
        row = []
        for i in range(nu + 1):
            u = i / nu
            p = (1 - v) * arm(u) + v * trailing(u) + (1 - u) * S.lerp(B, v) + u * W.lerp(F4, v) - (
                (1 - u) * (1 - v) * S + u * (1 - v) * W + (1 - u) * v * B + u * v * F4)
            p.z -= 0.02 * math.sin(math.pi * u) * math.sin(math.pi * v)
            row.append(bm.verts.new(p))
        rows.append(row)
    for j in range(nv):
        for i in range(nu):
            bm.faces.new((rows[j][i], rows[j][i + 1], rows[j + 1][i + 1], rows[j + 1][i]))

    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=0.0005)
    obj = mesh_object("Rukul_Membrane_" + side, bm, coll, mat)
    sol = obj.modifiers.new("Solidify", "SOLIDIFY")
    sol.thickness = 0.006
    sol.offset = 0.0
    apply_modifiers(obj)
    smooth_shade(obj)
    return tag(obj, wing_bones(side) + ["spine.02", "spine.01", "body", "tail.01"])


def plates(name, coll, mat, loft, y_from, y_to, step, arc, half=0.0165, front=1.03, back=1.06):
    """Overlapping armour plates down the underside, each tucked under the one ahead of it (its back edge stands out
    further), from y_from to y_to; arc(y) gives the plate's angular span in degrees."""
    bm = bmesh.new()
    y = y_from
    while y <= y_to + 1e-6:
        a, b = arc(y)
        n = 8
        fr = [bm.verts.new(M(loft.at(y - half, a + (b - a) * k / n, front))) for k in range(n + 1)]
        bk = [bm.verts.new(M(loft.at(y + half, a + (b - a) * k / n, back))) for k in range(n + 1)]
        for k in range(n):
            bm.faces.new((fr[k], fr[k + 1], bk[k + 1], bk[k]))
        y += step
    obj = mesh_object(name, bm, coll, mat)
    sol = obj.modifiers.new("Solidify", "SOLIDIFY")
    sol.thickness = 0.004
    apply_modifiers(obj)
    return obj


def fire_materials():
    mats = {}
    for name, (color, alpha) in FIRE_MATERIALS.items():
        smoke = name == "fire_smoke"
        mats[name] = flat("Rukul_" + name, color, roughness=1.0 if smoke else 0.5, emission=None if smoke else color,
                          alpha=alpha)
    return mats


def fire_kinds():
    """Each particle bone's kind, in FIRE_PARTICLES order."""
    return [kind for kind, k in FIRE_KINDS.items() for _ in range(k["count"])]


def fire_parts(coll, mouth=None, direction=None):
    """The fire breath's meshes, from the mouth (model coordinates) along `direction` (default -Y). On fire.01: a
    white-hot jet out of the mouth inside a yellow sheath, and a soft glow round the mouth. On each particle bone
    (FIRE_PARTICLES): its puff, one or two lumpy shells (FIRE_KINDS) drawn FIRE_PUFF_REF round and a little long along
    `direction`, which fire_sim's bone scales swell and stretch."""
    rng = random.Random(11)
    mouth = M(MOUTH) if mouth is None else mouth
    toward = Vector((0, -1, 0)) if direction is None else direction.normalized()
    aim = Vector((0, -1, 0)).rotation_difference(toward).to_matrix().to_4x4()
    mats = fire_materials()
    objs = []

    def blob(name, mat, center, radii, segments, lumps, bone):
        bm = bmesh.new()
        made = bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=max(4, segments * 2 // 3), radius=1.0)
        phase = [rng.uniform(0, 2 * math.pi) for _ in range(3)]
        for v in made["verts"]:
            c = v.co
            v.co = c * (1.0 + lumps * math.sin(3.1 * c.x + phase[0]) * math.sin(2.7 * c.y + phase[1]) *
                        math.sin(3.4 * c.z + phase[2]))
        bmesh.ops.transform(bm, verts=bm.verts, matrix=Matrix.Translation(mouth) @ aim @
                            Matrix.Translation(Vector((0, -center, 0))) @ Matrix.Diagonal((*radii, 1.0)))
        obj = mesh_object(name, bm, coll, mats[mat])
        smooth_shade(obj)
        objs.append(tag(obj, [bone], rigid=True))

    blob("Rukul_Fire_Jet", "fire_white", 0.28, (0.035, 0.3, 0.035), 12, 0.0, "fire.01")
    blob("Rukul_Fire_Sheath", "fire_yellow", 0.32, (0.065, 0.36, 0.065), 12, 0.08, "fire.01")
    blob("Rukul_Fire_Glow", "fire_glow", 0.08, (0.12, 0.14, 0.12), 12, 0.0, "fire.01")
    for bone, kind in zip(FIRE_PARTICLES, fire_kinds()):
        shells = FIRE_KINDS[kind]["shells"]
        segments = 6 if kind == "ember" else 10
        for i, mat in enumerate(shells):
            r = FIRE_PUFF_REF * (0.68 if i == 0 and len(shells) > 1 else 1.0)
            blob("Rukul_" + bone, mat, 0.0, (r, r * 1.25, r), segments, 0.0 if kind == "ember" else 0.14, bone)
    return objs


def build_mesh_parts(coll):
    """Returns (baked parts, unbaked parts): the eyes and the fire keep flat materials and stay out of the atlas."""
    mats = {"scales": scales_shader(), "membrane": membrane_shader(), "plates": plates_shader(),
            "horn": horn_shader(), "dark": dark_shader(), "mouth": mouth_shader()}
    flats = {
        "eye": flat("Rukul_Eye", (1.0, 0.5, 0.02), roughness=0.3, emission=(1.0, 0.45, 0.0)),
        "pupil": flat("Rukul_Pupil", (0.01, 0.01, 0.01), roughness=0.2),
    }
    baked, unbaked = [], []
    body_loft, head_loft, jaw_loft = Loft(BODY, 16), Loft(HEAD, 16), Loft(JAW, 16)

    body = Loft(BODY, 3).mesh("Rukul_Body", coll, mats["scales"])
    baked.append(tag(body, SPINE_BONES))

    head = Loft(HEAD, 3).mesh("Rukul_Head", coll, mats["scales"])
    head.data.materials.append(mats["mouth"])
    for poly in head.data.polygons:
        c = poly.center + PIVOT
        if poly.normal.z < -0.6 and c.y < hy(-0.77) and abs(c.x) < 0.035:
            poly.material_index = 1  # the roof of the mouth, seen when the jaw opens
    baked.append(tag(head, ["head", "neck.03"]))

    jaw = Loft(JAW, 3).mesh("Rukul_Jaw", coll, mats["scales"])
    jaw.data.materials.append(mats["mouth"])
    for poly in jaw.data.polygons:
        if poly.normal.z > 0.6 and abs(poly.center.x) < 0.035:
            poly.material_index = 1
    baked.append(tag(jaw, ["jaw", "head"]))

    def body_arc(y):
        if y < -0.32:
            return -155, -25
        if y < 0.0:
            return -160, -20
        if y < 0.25:
            return -150, -30
        return -140, -40

    baked.append(tag(plates("Rukul_Plates", coll, mats["plates"], body_loft, -0.68, 0.42, 0.042, body_arc),
                     SPINE_BONES))
    baked.append(tag(plates("Rukul_JawPlates", coll, mats["plates"], jaw_loft, hy(-0.95), hy(-0.71), 0.047,
                            lambda y: (-150, -30), half=0.017, front=1.04, back=1.075), ["jaw"]))

    # Limbs, muscular at the top.
    for side, sx in (("L", 1), ("R", -1)):
        hind = [(tuple(side_x(p, sx)), r) for p, r in HIND_LEG]
        front = [(tuple(side_x(p, sx)), r) for p, r in FRONT_LEG]
        baked.append(tag(skin_tube("Rukul_HindLeg_" + side, coll, [hind], mats["scales"]),
                         ["thigh." + side, "shin." + side, "foot." + side, "body", "tail.01"]))
        baked.append(tag(skin_tube("Rukul_FrontLeg_" + side, coll, [front], mats["scales"]),
                         ["arm." + side, "forearm." + side, "hand." + side, "spine.01", "spine.02"]))

    # Wings: the arm and fingers, the membrane, and the hooked thumb claw at the wrist.
    for side, sx in (("L", 1), ("R", -1)):
        def w(key):
            return tuple(side_x(WING[key], sx))

        chains = [[(w("S"), 0.056), (w("E"), 0.041), (w("W"), 0.033)]]
        for f, r in (("F1", 0.022), ("F2", 0.019), ("F3", 0.017), ("F4", 0.015)):
            a, b = Vector(w("W")), Vector(w(f))
            chains.append([(w("W"), 0.03), (tuple(a.lerp(b, 0.5)), r), (tuple(b), 0.004)])
        baked.append(tag(skin_tube("Rukul_WingArm_" + side, coll, chains, mats["scales"]), wing_bones(side)))
        baked.append(wing_membrane(side, coll, mats["membrane"]))
        wrist = Vector(w("W"))
        hook = [(tuple(wrist), 0.022), (tuple(wrist + side_x((0.012, -0.05, 0.06), sx)), 0.012),
                (tuple(wrist + side_x((0.0, -0.1, 0.07), sx)), 0.002)]
        baked.append(tag(skin_tube("Rukul_Thumb_" + side, coll, [hook], mats["dark"]), ["wing_fore." + side],
                         rigid=True))

    # Horns: two crescents rising from the back of the skull and curling up and forward, a mane of spikes fanned back
    # around the back of the head, and a small horn on the nose.
    chains = []
    for side, sx in (("L", 1), ("R", -1)):
        def th(deg):
            return deg if sx > 0 else 180 - deg

        chains.append(horn_chain(head_loft.at(hy(-0.70), th(62), 0.85),
                                 [(0.03, 0.045, 0.04), (0.06, 0.09, 0.10), (0.07, 0.10, 0.16), (0.06, 0.075, 0.21),
                                  (0.04, 0.03, 0.235)], [0.032, 0.027, 0.021, 0.015, 0.008, 0.002], sx))
        for theta, length in ((-45, 0.09), (-20, 0.11), (5, 0.12), (30, 0.11), (85, 0.1)):
            r = math.radians(theta)
            mid = (0.35 * length * math.cos(r), 0.45 * length, 0.35 * length * math.sin(r))
            tip = (0.55 * length * math.cos(r), 0.85 * length, 0.6 * length * math.sin(r))
            chains.append(horn_chain(head_loft.at(hy(-0.675), th(theta), 0.9), [mid, tip], [0.017, 0.009, 0.002], sx))
    chains.append(horn_chain(head_loft.at(hy(-0.965), 90, 0.95), [(0.0, 0.006, 0.022)], [0.008, 0.002], 1))
    for i, chain in enumerate(chains):
        baked.append(tag(skin_tube("Rukul_Horn_{}".format(i), coll, [chain], mats["horn"]), ["head"], rigid=True))

    # A sail of tall blades down the neck, back and tail, starting on top of the head.
    bm = bmesh.new()

    def blade(base, fwd, up, height, length, thick=0.013):
        side = LEFT * (thick / 2)
        front, back = base + fwd * (length / 2), base - fwd * (length / 2)
        tip = base + up * height - fwd * height * 0.55
        vs = [bm.verts.new(M(v)) for v in (front + side, back + side, back - side, front - side, tip)]
        for face in ((0, 1, 4), (2, 3, 4), (3, 0, 4), (1, 2, 4), (0, 3, 2, 1)):
            bm.faces.new([vs[k] for k in face])

    for y, height in ((-0.70, 0.05), (-0.735, 0.07)):
        fwd, up = head_loft.frame_at(hy(y))
        blade(head_loft.at(hy(y), 90, 0.85), fwd, up, height, 0.05)
    y = -0.63
    while y < 1.22:
        if y < -0.3:
            height = 0.05 + 0.04 * (y + 0.63) / 0.33
        elif y < 0.2:
            height = 0.095
        else:
            height = 0.095 - 0.07 * (y - 0.2) / 1.02
        fwd, up = body_loft.frame_at(y)
        blade(body_loft.at(y, 90, 0.85), fwd, up, height, 0.045 + 0.2 * height)
        y += 0.055
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    baked.append(tag(mesh_object("Rukul_Spines", bm, coll, mats["scales"]), SPINE_BONES, rigid=True))

    # Teeth, nostrils and claws.
    bm = bmesh.new()
    for sx in (1, -1):
        def th(deg):
            return deg if sx > 0 else 180 - deg

        y = -0.80
        while y > -1.0:
            fang = -0.99 < y < -0.955
            base = M(head_loft.at(hy(y), th(-38), 0.98))
            cone(bm, base, base + Vector((0, -0.004, -(0.036 if fang else 0.022))), 0.007 if fang else 0.005, 4)
            y -= 0.03
        y = -0.78
        while y > -0.99:
            base = M(jaw_loft.at(hy(y), th(38), 0.98))
            cone(bm, base, base + Vector((0, -0.004, 0.019)), 0.005, 4)
            y -= 0.035
    teeth = mesh_object("Rukul_Teeth", bm, coll, mats["horn"])
    baked.append(tag(teeth, ["head", "jaw"], rigid=True))

    bm = bmesh.new()
    for sx in (1, -1):
        ellipsoid(bm, M(head_loft.at(hy(-1.0), 65 if sx > 0 else 115, 0.95)), (0.006, 0.01, 0.004), 8)
    baked.append(tag(mesh_object("Rukul_Nostrils", bm, coll, mats["dark"]), ["head"], rigid=True))

    bm = bmesh.new()
    for sx in (1, -1):
        for (p, _), toward in ((HIND_LEG[-1], Vector((0, 0.055, -0.025))), (FRONT_LEG[-1], Vector((0, -0.045, -0.02)))):
            tip = M(side_x(p, sx))
            for k in (-1, 0, 1):
                base = tip + Vector((0.018 * k, 0, 0))
                cone(bm, base, base + toward * 1.4, 0.011, segments=5)
    baked.append(tag(mesh_object("Rukul_Claws", bm, coll, mats["dark"]),
                     ["foot.L", "foot.R", "hand.L", "hand.R"], rigid=True))

    # Eyes: small amber ellipsoids sunk under the brow, with slit pupils.
    bm = bmesh.new()
    pupils = bmesh.new()
    for sx in (1, -1):
        theta = 24 if sx > 0 else 156
        center = M(head_loft.at(hy(-0.758), theta, 0.92))
        ellipsoid(bm, center, (0.0105, 0.02, 0.0088))
        out = Vector((sx * math.cos(math.radians(24)), 0.0, math.sin(math.radians(24))))
        ellipsoid(pupils, center + out * 0.0085, (0.003, 0.005, 0.0085), 8)
    unbaked.append(tag(mesh_object("Rukul_Eyes", bm, coll, flats["eye"]), ["head"], rigid=True))
    unbaked.append(tag(mesh_object("Rukul_Pupils", pupils, coll, flats["pupil"]), ["head"], rigid=True))

    unbaked.extend(fire_parts(coll))
    return baked, unbaked


# --------------------------------------------------------------------------------------------------------------------
# Skeleton


def bone_table():
    """(name, head, tail, parent, connected, deform), in model coordinates (PIVOT at the origin)."""
    z = Vector((0, 0, 0))
    t = [
        ("root", z, Vector((0, 0, 0.15)), None, False, False),
        ("path", z, Vector((0, -0.15, 0)), "root", False, False),
        ("body", P(0, 0.18, 0.052), P(0, 0.04, 0.052), "path", False, True),
        ("spine.01", P(0, 0.04, 0.052), P(0, -0.16, 0.058), "body", True, True),
        ("spine.02", P(0, -0.16, 0.058), P(0, -0.30, 0.08), "spine.01", True, True),
        ("neck.01", P(0, -0.30, 0.08), P(0, -0.42, 0.125), "spine.02", True, True),
        ("neck.02", P(0, -0.42, 0.125), P(0, -0.55, 0.18), "neck.01", True, True),
        ("neck.03", P(0, -0.55, 0.18), P(0, -0.67, 0.232), "neck.02", True, True),
        ("head", P(0, -0.67, 0.232), P(0, hy(-1.02), 0.228), "neck.03", True, True),
        ("jaw", P(0, hy(-0.69), 0.21), P(0, hy(-1.0), 0.188), "head", False, True),
    ]
    tail = [P(0, y, z) for y, z in ((0.18, 0.052), (0.34, 0.046), (0.50, 0.037), (0.68, 0.024), (0.86, 0.008),
                                    (1.06, -0.012), (1.30, -0.035))]
    for i in range(6):
        t.append(("tail.0{}".format(i + 1), tail[i], tail[i + 1], "body" if i == 0 else "tail.0{}".format(i),
                  i > 0, True))
    for side, sx in (("L", 1), ("R", -1)):
        hl = [M(side_x(p, sx)) for p, _ in HIND_LEG[1:]]
        fl = [M(side_x(p, sx)) for p, _ in FRONT_LEG[1:]]
        t += [
            ("thigh." + side, hl[0], hl[1], "body", False, True),
            ("shin." + side, hl[1], hl[2], "thigh." + side, True, True),
            ("foot." + side, hl[2], hl[3], "shin." + side, True, True),
            ("arm." + side, fl[0], fl[1], "spine.01", False, True),
            ("forearm." + side, fl[1], fl[2], "arm." + side, True, True),
            ("hand." + side, fl[2], fl[3], "forearm." + side, True, True),
            ("wing_upper." + side, M(side_x(WING["S"], sx)), M(side_x(WING["E"], sx)), "spine.02", False, True),
            ("wing_fore." + side, M(side_x(WING["E"], sx)), M(side_x(WING["W"], sx)), "wing_upper." + side, True,
             True),
        ]
        for f in FINGERS:
            t.append(("wing_{}.{}".format(f, side), M(side_x(WING["W"], sx)), M(side_x(WING[f.upper()], sx)),
                      "wing_fore." + side, False, True))
    mouth = M(MOUTH)
    step = FIRE_LENGTH / FIRE_BONES
    for i in range(FIRE_BONES):
        t.append(("fire.0{}".format(i + 1), mouth + Vector((0, -step * i, 0)), mouth + Vector((0, -step * (i + 1), 0)),
                  "head" if i == 0 else "fire.0{}".format(i), i > 0, True))
    for name in FIRE_PARTICLES:
        t.append((name, mouth, mouth + Vector((0, -0.05, 0)), "head", False, True))
    return t


def build_armature(coll):
    data = bpy.data.armatures.new("Rukul_Rig")
    arm = link(bpy.data.objects.new("Rukul_Rig", data), coll)
    data.display_type = "STICK"
    arm.show_in_front = True
    select_only(arm)
    bpy.ops.object.mode_set(mode="EDIT")
    for name, head, tail, parent, connected, deform in bone_table():
        eb = data.edit_bones.new(name)
        eb.head, eb.tail = head, tail
        eb.roll = 0.0
        eb.use_deform = deform
        if parent:
            eb.parent = data.edit_bones[parent]
            eb.use_connect = connected
    bpy.ops.object.mode_set(mode="OBJECT")
    for pb in arm.pose.bones:
        pb.rotation_mode = "QUATERNION"
    return arm


def segment_distance(p, a, b):
    ab = b - a
    t = max(0.0, min(1.0, (p - a).dot(ab) / max(ab.length_squared, 1e-9)))
    return (a + ab * t - p).length


def weight_part(obj, arm):
    bones = {b.name: (b.head_local.copy(), b.tail_local.copy()) for b in arm.data.bones}
    allowed = list(obj["bones"])
    rigid = bool(obj["rigid"])
    groups = {name: obj.vertex_groups.new(name=name) for name in allowed}
    for v in obj.data.vertices:
        d = sorted((segment_distance(v.co, *bones[name]), name) for name in allowed)
        picked = d[:1] if rigid else d[:3]
        ws = [(1.0 / (dist + 0.012) ** 4, name) for dist, name in picked]
        total = sum(w for w, _ in ws)
        for w, name in ws:
            if w / total > 0.02:
                groups[name].add([v.index], w / total, "REPLACE")
    del obj["bones"], obj["rigid"]


def join(parts, name=None):
    main = parts[0]
    if len(parts) > 1:
        with bpy.context.temp_override(active_object=main, selected_editable_objects=parts, selected_objects=parts):
            bpy.ops.object.join()
    if name:
        main.name = name
        main.data.name = name
    return main


# --------------------------------------------------------------------------------------------------------------------
# Texture bake: the procedural scales, plates, veins and horn into one colour and one normal atlas.


def bake_textures(obj):
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 4
    color = bpy.data.images.new("Rukul_Color", TEXTURE_SIZE, TEXTURE_SIZE, alpha=False)
    normal = bpy.data.images.new("Rukul_Normal", TEXTURE_SIZE, TEXTURE_SIZE, alpha=False)
    normal.colorspace_settings.name = "Non-Color"

    select_only(obj)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.002)
    bpy.ops.object.mode_set(mode="OBJECT")

    targets = []
    for mat in obj.data.materials:
        node = mat.node_tree.nodes.new("ShaderNodeTexImage")
        mat.node_tree.nodes.active = node
        targets.append((mat, node))
    for node in (n for _, n in targets):
        node.image = color
    bpy.ops.object.bake(type="DIFFUSE", pass_filter={"COLOR"}, margin=6, use_clear=True)
    for node in (n for _, n in targets):
        node.image = normal
    bpy.ops.object.bake(type="NORMAL", normal_space="TANGENT", margin=6, use_clear=True)
    for mat, node in targets:
        mat.node_tree.nodes.remove(node)
    color.pack()
    normal.pack()

    # Three textured materials replace the procedural ones: skin (scales, membrane, spines, claws), plates and horn,
    # each reading the same atlas. The inside of the mouth glows with the fire in him (the intro clip and the Tripo
    # model both show it), so it keeps a flat emissive material instead.
    skin = textured("Rukul_Skin", color, normal, roughness=0.58)
    plate = textured("Rukul_PlateArmor", color, normal, roughness=0.4, metallic=0.25)
    horn = textured("Rukul_HornBone", color, normal, roughness=0.48)
    glow = flat("Rukul_MouthGlow", (1.0, 0.36, 0.05), roughness=0.6, emission=(1.0, 0.33, 0.04))
    final = {"Rukul_Plates": plate, "Rukul_Horn": horn, "Rukul_Mouth": glow}
    old = [m.name for m in obj.data.materials]
    order = [skin, plate, horn, glow]
    index = {m.name: i for i, m in enumerate(order)}
    remap = [index[final.get(name, skin).name] for name in old]
    # Read each face's slot first: clearing the material list resets every face to slot 0.
    slots = [remap[poly.material_index] for poly in obj.data.polygons]
    mats = obj.data.materials
    mats.clear()
    for m in order:
        mats.append(m)
    for poly, slot in zip(obj.data.polygons, slots):
        poly.material_index = slot
    for name in old:
        bpy.data.materials.remove(bpy.data.materials[name])
    scene.render.engine = "BLENDER_EEVEE"
    return color, normal


# --------------------------------------------------------------------------------------------------------------------
# Poses and clips. A pose names, per bone, a rotation about axes in Rukul's body frame (FWD, UP, LEFT), a body-frame
# offset and a scale; Keyer turns them into the bones' own local channels.


def rot(axis, degrees):
    return Quaternion(axis, math.radians(degrees))


def pitch_up(degrees):
    return rot(LEFT, -degrees)


def yaw_left(degrees):
    return rot(UP, degrees)


def roll_right(degrees):
    return rot(FWD, degrees)


def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def env(t, keys):
    """A value eased between (time, value) keys."""
    if t <= keys[0][0]:
        return keys[0][1]
    for (ta, va), (tb, vb) in zip(keys, keys[1:]):
        if t <= tb:
            return va + (vb - va) * smooth((t - ta) / (tb - ta))
    return keys[-1][1]


class Pose(dict):
    """bone -> [Quaternion (body frame), Vector offset (body frame), scale]. Three hints for a rig that needs its own
    adjustment (tripo_retarget): `ground` is 1 while he lies on the floor (0 in flight, between while he lands); `fold`
    is how far his wings are folded (wings() sets it); `flight` is how fully he holds his streamlined flying shape (1
    cruising or gliding, 0 hovering, rearing, falling or lying)."""

    ground = 0.0
    fold = 0.0
    flight = 0.0

    def bone(self, name):
        if name not in self:
            self[name] = [Quaternion(), Vector((0, 0, 0)), 1.0]
        return self[name]

    def turn(self, name, q):
        b = self.bone(name)
        b[0] = q @ b[0]

    def move(self, name, v):
        b = self.bone(name)
        b[1] = b[1] + v

    def scale(self, name, s):
        self.bone(name)[2] = s


class Keyer:
    """Keys poses onto `arm`; `adapt` turns a pose written for the code-built rig into one for another rig (the
    Tripo model's retarget)."""

    def __init__(self, arm, adapt=None):
        self.arm = arm
        self.adapt = adapt
        self.rest = {b.name: b.matrix_local.to_3x3() for b in arm.data.bones}
        self.prev = {}

    def start(self, name):
        act = bpy.data.actions.new(name)
        act.use_fake_user = True
        self.arm.animation_data_create()
        self.arm.animation_data.action = act
        self.prev = {}
        return act

    def key(self, frame, pose):
        if self.adapt:
            pose = self.adapt(pose)
        for pb in self.arm.pose.bones:
            R = self.rest[pb.name]
            q, offset, s = pose.get(pb.name, (Quaternion(), Vector((0, 0, 0)), 1.0))
            local = (R.inverted() @ q.to_matrix() @ R).to_quaternion()
            last = self.prev.get(pb.name)
            if last is not None and last.dot(local) < 0:
                local.negate()
            self.prev[pb.name] = local
            pb.rotation_quaternion = local
            pb.location = R.inverted() @ offset
            pb.scale = (s, s, s) if isinstance(s, float) else s
            pb.keyframe_insert("rotation_quaternion", frame=frame, group=pb.name)
            pb.keyframe_insert("location", frame=frame, group=pb.name)
            pb.keyframe_insert("scale", frame=frame, group=pb.name)

    def finish(self, act, frames):
        ad = self.arm.animation_data
        ad.action = None
        track = ad.nla_tracks.new()
        track.name = act.name
        strip = track.strips.new(act.name, 0, act)
        strip.frame_end = frames
        track.mute = True


FIRE_OFF = 0.001
FIRE_AXIS = [Vector((0.0, -1.0, 0.0))]  # the way the fire leaves his mouth at rest (body frame); the build sets it


def base_pose(fire=FIRE_OFF):
    pose = Pose()
    pose.scale("fire.01", fire)
    for name in FIRE_PARTICLES:
        pose.scale(name, FIRE_OFF)
    return pose


# Per finger: spread (deg, opens with the downstroke) and how far it tucks back when the wing folds.
FINGER_SPREAD = {"f1": (-4, 25), "f2": (0, 45), "f3": (4, 65), "f4": (8, 85)}


def wings(pose, phase, amp, offset, fold=0.0, sweep=4.0, droop=0.0):
    """Flap: phase 90 deg is the top of the stroke. fold 1 tucks the wings along the back."""
    pose.fold = fold
    for side, s in (("L", 1), ("R", -1)):
        up = offset + amp * math.sin(phase) - droop
        pose.turn("wing_upper." + side, rot(FWD, s * (up + 28 * fold)))
        pose.turn("wing_upper." + side, rot(UP, s * (sweep * math.cos(phase) + 62 * fold)))
        pose.turn("wing_fore." + side, rot(FWD, s * (0.55 * amp * math.sin(phase - 0.7) - 18 * fold)))
        pose.turn("wing_fore." + side, rot(UP, s * (-100 * fold)))
        flex = -9 * max(0.0, math.cos(phase)) * (amp / 40.0)
        for f, (spread, tuck) in FINGER_SPREAD.items():
            pose.turn("wing_{}.{}".format(f, side), rot(FWD, s * flex))
            pose.turn("wing_{}.{}".format(f, side), rot(UP, s * (spread * math.sin(phase) + tuck * fold)))


def cycles(seconds, hz):
    """A frequency near `hz` that fits a whole number of cycles into a loop of `seconds`."""
    return max(1, round(hz * seconds)) / seconds


def tail(pose, t, amp=6.0, sway_hz=0.45, bob_hz=0.3, curl=0.0, lift=0.0, beat_phase=None, beat=0.0):
    """beat ripples each wingbeat down the tail, a little later at each bone."""
    for i in range(1, 7):
        side = amp * math.sin(2 * math.pi * sway_hz * t - i * 0.6)
        bob = 2.5 * math.sin(2 * math.pi * bob_hz * t - i * 0.5)
        if beat_phase is not None:
            bob += 1.8 * beat * math.sin(beat_phase - 1.0 - 0.5 * i)
        pose.turn("tail.0{}".format(i), yaw_left(side + curl))
        pose.turn("tail.0{}".format(i), pitch_up(lift + bob))


# His legs as a dragon holds them (2026-10-29). The Tripo model stands on them straight (its rest pose), so its base
# pose (tripo_flight_base) tucks them: knees drawn up under the belly, shins folded back, talons curled, and the front
# legs folded under the chest. Each clip leans from that tuck toward these stances, in degrees per bone (a pitch_up
# turns a hind foot or a front claw forward; splay turns the thighs and upper arms out). Flying he sweeps his hind legs
# back along the tail. They're drawn for the Tripo rig; the procedural dragon takes them as they are.
LEG_STANCES = {
    # Flying, as in the human's flight pose references (2026-11-11 and 2026-11-19): the hind legs folded, the thigh
    # down under the hip, the knee bent hard, the shin and the extended foot swept back in one line under the tail and
    # the paw trailing behind, its talons a little below that line (from his side, measured from straight down toward
    # the tail: thigh about 15 degrees, shin 85, foot 80, paw 70). Tripo's toes bone points down past the paw, which
    # lies along the ground about 53 degrees ahead of it, so the bone aims about 123 to trail the paw. The front legs
    # are tucked up and in against the chest, elbows bent back, claws relaxed and curled. The splay draws all four in
    # toward the body. Until 2026-11-19 the hind legs stretched straight back along the tail (thigh 63, shin 100) with
    # their paws flicking up above it like fins.
    "flight": {"thigh": -69, "shin": 122, "foot": -127, "toes": -3, "scapula": -10, "arm": -15, "forearm": 15,
               "hand": -25, "toes_front": -15, "splay": -8},
    # Lowered and reaching forward, talons open: hovering, ready to grab.
    "ready": {"thigh": -20, "shin": 45, "foot": -15, "toes": 50, "scapula": 10, "arm": 70, "forearm": -70, "hand": 50,
              "toes_front": 50, "splay": 4},
    # Drawn up tight, talons clenched: rearing back before the fire.
    "clench": {"thigh": 15, "shin": -20, "foot": 10, "toes": -15, "arm": -10, "forearm": 10, "hand": -15,
               "toes_front": -15, "splay": 2},
    # Thrown forward, talons spread: the lunge as the fire pours out, like a raptor striking.
    "strike": {"thigh": 30, "shin": 70, "foot": -20, "toes": 70, "scapula": 10, "arm": 100, "forearm": -95, "hand": 65,
               "toes_front": 65, "splay": 6},
    # Folded and splayed beside the belly on the floor, like a resting lizard.
    "lying": {"thigh": 20, "shin": -5, "foot": 15, "toes": 60, "scapula": 10, "arm": 35, "forearm": -55, "hand": 55,
              "toes_front": 55, "splay": 29},
}


def leg_stance(pose, **weights):
    """Leans his legs from the flight tuck toward LEG_STANCES by the given weights (0 to 1; the rest stays tucked)."""
    total = {}
    for name, w in weights.items():
        for bone, deg in LEG_STANCES[name].items():
            total[bone] = total.get(bone, 0.0) + w * deg
    splay = total.pop("splay", 0.0)
    for side, s in (("L", 1), ("R", -1)):
        for bone, deg in total.items():
            q = pitch_up(deg)
            if bone in ("thigh", "arm"):
                q = rot(FWD, s * splay) @ q
            pose.turn("{}.{}".format(bone, side), q)


def legs_alive(pose, t, loop_s, beat_phase=None, beat=0.0, drift=1.0, grasp=0.0, flex=0.0, swim=0.0, paddle=0.0,
               paddle_hz=0.8, lean=0.0, flail=0.0, tremble=0.0):
    """His legs move on top of their stance (2026-10-29), so they never hang still:
    - beat: each downstroke (at beat_phase) pumps his knees up and folds his shins, his elbows pull back, and the
      ripple reaches the feet and claws a little later, so they follow through;
    - flex: with each wingbeat his folded hind legs pump, the thigh swinging forward and back while the knee folds and
      opens, the foot and paw following a little so they keep trailing, the right leg a little behind the left;
    - swim: his front legs ease forward and back in turn, slowly, the elbow and wrist bending a little (a bigger,
      faster stroke read as frantic);
    - drift: each leg shifts on its own slow cycles, the two sides offset, so they never mirror;
    - grasp: now and then his talons and claws clench and open again, each foot in its own time;
    - paddle: the hind legs kick in turn and the front claws grab at the air, as he treads air while hovering;
    - lean tips both legs the same way (against a bank), flail thrashes all four, tremble shakes the claws.
    Every frequency fits a whole number of cycles into loop_s, so a looping clip stays seamless."""
    slow, slower = cycles(loop_s, 0.37), cycles(loop_s, 0.23)
    paddle_f, flail_hind, flail_front = cycles(loop_s, paddle_hz), cycles(loop_s, 2.6), cycles(loop_s, 3.1)
    grasp_f, swim_f = cycles(loop_s, 0.3), cycles(loop_s, 0.4)
    for side, s, lag in (("L", 1, 0.0), ("R", -1, 1.9)):
        w1 = 2 * math.pi * slower * t + lag
        w2 = 2 * math.pi * slow * t + 1.3 * lag
        thigh = drift * (4.0 * math.sin(w1) + 2.0 * math.sin(w2 + 0.7))
        shin = drift * 5.0 * math.sin(w1 - 0.9)
        foot = drift * 3.0 * math.sin(w2 - 0.4)
        toes = drift * 6.0 * math.sin(w2 + 0.4)
        roll = drift * 3.0 * math.sin(w1 + 1.6)
        arm = drift * 2.5 * math.sin(w2 + 2.2)
        forearm = drift * 3.5 * math.sin(w1 + 0.3)
        hand = drift * 4.5 * math.sin(w2 - 1.1)
        if beat_phase is not None and beat:
            pump = math.sin(beat_phase - 1.2)
            thigh += beat * 7.0 * pump
            shin -= beat * 10.0 * math.sin(beat_phase - 1.5)
            foot += beat * 7.0 * math.sin(beat_phase - 2.1)
            toes += beat * 12.0 * math.sin(beat_phase - 2.6)
            arm -= beat * 4.0 * math.sin(beat_phase - 0.9)
            forearm += beat * 7.0 * math.sin(beat_phase - 1.4)
            hand += beat * 10.0 * math.sin(beat_phase - 2.0)
        if flex:
            # The knee pumps; the foot and paw follow only a little, so the folded leg keeps its line and the paw
            # trails instead of flicking (their 13 and 26 degrees summed to a 33 degree swing of the paw, 2026-11-19).
            stroke = (beat_phase if beat_phase is not None else 2 * math.pi * slow * t) - 0.18 * lag
            thigh += flex * 17.0 * math.sin(stroke - 1.0)
            shin -= flex * 15.0 * math.sin(stroke - 1.4)
            foot += flex * 8.0 * math.sin(stroke - 1.9)
            toes += flex * 8.0 * math.sin(stroke - 2.5)
        if swim:
            reach = 2 * math.pi * swim_f * t + (0.0 if side == "L" else math.pi)
            arm += swim * 9.0 * math.sin(reach)
            forearm += swim * 12.0 * math.sin(reach - 0.9)
            hand += swim * 11.0 * math.sin(reach - 1.7)
        if grasp:
            squeeze = max(0.0, math.sin(2 * math.pi * grasp_f * t + 2.1 * lag)) ** 4
            toes -= grasp * 30.0 * squeeze
            foot -= grasp * 8.0 * squeeze
            hand -= grasp * 14.0 * max(0.0, math.sin(2 * math.pi * grasp_f * t + 2.1 * lag + 2.0)) ** 4
        if paddle:
            kick = 2 * math.pi * paddle_f * t + (0.0 if side == "L" else math.pi)
            thigh += paddle * 16.0 * math.sin(kick)
            shin += paddle * 20.0 * math.sin(kick - 0.9)
            foot += paddle * 14.0 * math.sin(kick - 1.6)
            toes += paddle * 18.0 * math.sin(kick - 2.2)
            claw = kick + math.pi / 2
            arm += paddle * 9.0 * math.sin(claw)
            forearm += paddle * 12.0 * math.sin(claw - 0.8)
            hand += paddle * 14.0 * math.sin(claw - 1.5)
        if flail:
            thrash = 2 * math.pi * flail_hind * t + (0.0 if side == "L" else 2.4)
            thigh += flail * 22.0 * math.sin(thrash)
            shin += flail * 28.0 * math.sin(thrash - 1.0)
            foot += flail * 18.0 * math.sin(thrash - 1.7)
            roll += flail * 10.0 * math.sin(thrash + 0.8)
            swipe = 2 * math.pi * flail_front * t + (1.1 if side == "L" else 3.9)
            arm += flail * 20.0 * math.sin(swipe)
            forearm += flail * 24.0 * math.sin(swipe - 0.9)
            hand += flail * 20.0 * math.sin(swipe - 1.7)
        if tremble:
            hand += tremble * 4.0 * math.sin(2 * math.pi * 5.5 * t + lag)
        pose.turn("thigh." + side, rot(FWD, s * roll + lean) @ pitch_up(thigh))
        pose.turn("shin." + side, pitch_up(shin))
        pose.turn("foot." + side, pitch_up(foot))
        pose.turn("toes." + side, pitch_up(toes))
        pose.turn("arm." + side, rot(FWD, s * 0.6 * roll + lean) @ pitch_up(arm))
        pose.turn("forearm." + side, pitch_up(forearm))
        pose.turn("hand." + side, pitch_up(hand))
        pose.turn("toes_front." + side, pitch_up(0.8 * hand))  # Tripo's rig has only the left one


HOVER_S = 2.5  # 60 frames, three wingbeats
GLIDE_S = 1.5
# How far his wings rise above level as he glides (degrees, on top of the rig's own rest): a V, as in the human's
# flight pose reference (2026-11-11). Spread flat, a wing seen from the side or from below beside him (where you see him
# from) shows only its edge; raised in a V it shows its fingers fanned. Beating, the stroke centres lower (roam_clip).
WING_V = 18.0


def hover_pose(t, period=HOVER_S / 3, amp=52.0):
    phase = 2 * math.pi * t / period + math.pi / 2
    pose = base_pose()
    pose.turn("path", pitch_up(28))
    pose.move("path", Vector((0, 0, -0.045 * math.sin(phase - 0.5))))
    wings(pose, phase, amp, 8)
    pose.turn("neck.01", pitch_up(6))
    pose.turn("neck.02", pitch_up(-4))
    pose.turn("neck.03", pitch_up(-14))
    pose.turn("head", pitch_up(-12 + 3 * math.sin(phase - 1.2)))
    pose.turn("head", yaw_left(6 * math.sin(2 * math.pi * t / HOVER_S)))
    pose.turn("jaw", pitch_up(-14))
    tail(pose, t, amp=8, sway_hz=cycles(HOVER_S, 0.45), bob_hz=cycles(HOVER_S, 0.3), lift=-7, beat_phase=phase, beat=0.8)
    leg_stance(pose, ready=1.0)
    legs_alive(pose, t, HOVER_S, beat_phase=phase, beat=0.6, drift=0.5, grasp=0.6, paddle=1.0)
    return pose


def bake_clip(keyer, name, seconds, pose_at, loop):
    """Keys every frame from 0 to the clip's end; a loop's last frame repeats its first, so it closes seamlessly."""
    frames = max(1, round(seconds * FPS))
    act = keyer.start(name)
    for f in range(frames + 1):
        t = 0.0 if loop and f == frames else f / FPS
        keyer.key(f, pose_at(t))
    keyer.finish(act, frames)
    return frames


# ---- roam: the path around the room ----

# His tour of the room (2026-10-29: the human's colleague said "it need more movement", and the human asked for "more
# natural flows" and a path "more complex and dynamic"): two different laps that make one loop, instead of one oval
# circled at one height. It stays close
# around the screen, since the bell towers stand 2.4 m tall at the back corners (about 2.5 m behind the screen and to
# each side), where his 2.9 m span can't pass. Wherever he crosses in front of the window he flies high, about 2.3 m
# up: his hips hang some 45 cm below his pivot, and lower, the window would draw over him (F45). So he dives and climbs
# beside you and behind the screen, not across it.
# - Lap 1 crosses in front beating, glides down into a fast swoop low at your right, pulls up hard round the
#   back-right corner, beats across behind the screen, swings round the back-left corner toward you, and slows to
#   hover at your front-left, facing you (ROAM_HOVER).
# - Lap 2 beats out of the hover across the front, dips beside your right and climbs hard into a steep banked turn,
#   dives out of it behind the screen, and banks down round the back-left corner into a swoop low at your left,
#   pulling up into lap 1.
# Each waypoint is (x, height, z toward the user, effort): effort is how hard he flaps there (0 glides with the wings
# held, 1 beats them fully), eased between waypoints, raised where he climbs and lowered where he dives; it also caps
# his bank.
ROAM_WAYPOINTS = [
    (0.00, 2.32, 0.85, 0.55),  # lap 1
    (1.00, 2.25, 0.85, 0.3),
    (1.85, 1.85, 1.00, 0.0),
    (2.60, 1.55, 0.80, 0.0),
    (3.10, 1.70, 0.25, 0.9),
    (2.90, 1.95, -0.10, 0.8),
    (2.40, 2.12, 0.10, 0.6),
    (1.60, 2.12, -0.08, 0.5),
    (0.80, 2.05, -0.70, 0.55),
    (0.00, 2.00, -0.90, 0.6),
    (-0.80, 2.05, -0.70, 0.6),
    (-1.60, 2.12, -0.10, 0.5),
    (-2.45, 2.14, 0.13, 0.4),
    (-3.05, 2.00, 0.35, 0.3),
    (-2.55, 1.95, 0.90, 0.5),
    (-1.40, 2.20, 0.55, 0.5),  # the hover, about 49 degrees to your left and 2 m away
    (-0.80, 2.25, 0.85, 0.9),  # lap 2
    (0.20, 2.30, 0.85, 0.8),
    (1.20, 2.15, 0.80, 0.3),
    (2.00, 1.90, 0.75, 0.2),
    (2.75, 2.10, 0.45, 1.0),
    (2.95, 2.25, 0.05, 0.8),
    (2.45, 2.15, 0.10, 0.3),
    (1.60, 2.12, -0.08, 0.4),
    (0.00, 1.95, -0.85, 0.4),
    (-1.60, 2.05, -0.12, 0.4),
    (-2.40, 2.05, 0.12, 0.2),
    (-3.00, 1.80, 0.55, 0.0),
    (-2.60, 1.55, 1.00, 0.0),
    (-1.75, 1.85, 1.05, 0.9),
    (-0.95, 2.25, 0.85, 0.7),
]
ROAM_HOVER = (15, 1.6)  # he hovers at this waypoint, facing you, for this long (s)
ROAM_SPEED = 1.35  # m/s level at CRUISE_H (roam_speed)
CRUISE_H = 2.0
ROAM_DENSE = 200  # path samples per waypoint
HOVER_APPROACH_M = 0.9  # he slows over this much of the path either side of the hover
HOVER_SLOW = 0.15  # to this share of his speed
HOVER_EASE_M = 0.6  # and rears up into the hover over this much
GLIDE_PERIOD, POWER_PERIOD = 0.95, 0.66  # a wingbeat's length (s) at effort 0 and at 1
BURST_EVERY_S = 3.2  # where he'd glide on the level, he flap-glides: a burst of beats this often, then wings held
LOOK_SHARE = 0.8  # how far his head turns toward you as he passes (1 meets your eyes; hovering, he does)
# Ceilings (F60): his wings' roots ride about SHOULDER above his pivot and their tips reach about TIP_REACH from there,
# so high up his upstroke and bank are trimmed to keep the tips under TIP_MAX, about where the earlier loop's reached.
# Measured on the flat-spread wing (2026-11-11): on a full upstroke its tip rises about 2 m above the shoulder, the
# forearm's follow-through included (the half-raised wing before rose about 1.6 m), and the shoulder sits 0.18 m up.
# Kept at 3.65 m, that longer reach would halve his strokes up high (an average flap of 14 degrees each way instead of
# 26), so the ceiling rose to 4.0 m with it: his strokes stay about as big as before (24 degrees on average).
TIP_MAX, TIP_REACH, SHOULDER = 4.0, 2.0, 0.18


def catmull_rom(points, t):
    n = len(points)
    i = int(math.floor(t)) % n
    u = t - math.floor(t)
    return catmull(*(points[(i + k) % n] for k in (-1, 0, 1, 2)), u)


def roam_effort(t):
    """How hard he flaps at spline parameter t (waypoint i at t = i), eased between waypoints."""
    n = len(ROAM_WAYPOINTS)
    i = int(math.floor(t)) % n
    a, b = ROAM_WAYPOINTS[i][3], ROAM_WAYPOINTS[(i + 1) % n][3]
    return a + (b - a) * smooth(t - math.floor(t))


def roam_speed(h, slope):
    """His speed (m/s) at height h on a path rising `slope` per metre flown: like a glider he trades height for speed,
    so he's fastest low in a dive and slowest high in a climb."""
    s = max(-0.6, min(0.6, slope))
    return ROAM_SPEED * max(0.6, min(1.6, 1.0 + 0.8 * (CRUISE_H - h) - 0.4 * s))


def cyclic_mean(values, half):
    """Each value averaged with its `half` neighbours either side, round the loop."""
    n = len(values)
    return [sum(values[(i + j) % n] for j in range(-half, half + 1)) / (2 * half + 1) for i in range(n)]


def roam_track():
    """The tour sampled once per frame, frame 0 == frame N: a dict per frame of
    p                  his pivot (Blender frame)
    yaw, pitch, bank   the path bone's turn (degrees; yaw unwrapped along the loop)
    turn               how fast his path turns (deg/s, + to his left)
    slope, effort      how steeply he climbs (rise per metre) and how hard he flaps (0 to 1)
    hover              0 flying, 1 hovering at ROAM_HOVER, between as he slows into it and speeds out of it
    lift               how far (degrees) a wing may rise above level there (TIP_MAX)
    look               (yaw, pitch), degrees: how far his head turns toward your eyes, already weighted and eased
    period             his wingbeat's length (s)"""
    pts = [room(*w[:3]) for w in ROAM_WAYPOINTS]
    total = len(pts) * ROAM_DENSE
    dense = [catmull_rom(pts, k / ROAM_DENSE) for k in range(total + 1)]
    seg = [(dense[k + 1] - dense[k]).length for k in range(total)]
    arc = [0.0]
    for length in seg:
        arc.append(arc[-1] + length)
    hover_at, hold = ROAM_HOVER
    k_hover = hover_at * ROAM_DENSE

    def from_hover(kf):
        """Path length (m) between dense index kf and the hover, the shorter way round."""
        i = min(int(kf), total - 1)
        d = abs(arc[i] + (kf - i) * seg[i] - arc[k_hover])
        return min(d, arc[-1] - d)

    times = [0.0]
    for k in range(total):
        v = roam_speed(0.5 * (dense[k].z + dense[k + 1].z), (dense[k + 1].z - dense[k].z) / max(seg[k], 1e-6))
        v *= HOVER_SLOW + (1.0 - HOVER_SLOW) * smooth(from_hover(k + 0.5) / HOVER_APPROACH_M)
        times.append(times[-1] + seg[k] / v)
    frames = round((times[-1] + hold) * FPS)
    scale = (frames / FPS) / (times[-1] + hold)
    times = [x * scale for x in times]
    hold *= scale
    stop = times[k_hover]
    eye = room(0.0, EYE_H, USER_DISTANCE)
    burst_hz = cycles(frames / FPS, 1.0 / BURST_EVERY_S)

    rows, k = [], 0
    for f in range(frames):
        t = f / FPS
        if stop <= t <= stop + hold:
            kf, p = float(k_hover), dense[k_hover].copy()
        else:
            tt = t if t < stop else t - hold
            while k < total - 1 and times[k + 1] < tt:
                k += 1
            u = (tt - times[k]) / max(times[k + 1] - times[k], 1e-9)
            kf, p = k + u, dense[k].lerp(dense[k + 1], u)
        i = round(kf)
        d = dense[(i + 10) % total] - dense[(i - 10) % total]
        slope = d.z / max(d.length, 1e-6)
        climb, dive = max(0.0, min(1.0, slope / 0.3)), max(0.0, min(1.0, -slope / 0.3))
        effort = roam_effort(kf / ROAM_DENSE)
        burst = max(0.0, math.sin(2 * math.pi * burst_hz * t)) ** 2 * (1.0 - dive) * max(0.0, 1.0 - effort / 0.35)
        rows.append({"p": p, "yaw": math.degrees(math.atan2(d.x, -d.y)), "slope": slope,
                     "pitch": max(-25.0, min(25.0, 0.7 * math.degrees(math.asin(max(-1.0, min(1.0, slope)))))),
                     "effort": max(0.0, min(1.0, effort + 0.5 * climb - 0.4 * dive + 0.45 * burst)),
                     "hover": 1.0 - smooth(from_hover(kf) / HOVER_EASE_M)})

    # The path's heading, unwrapped, and how fast it turns; he banks into the turns (less when gliding).
    for a, b in zip(rows, rows[1:]):
        b["yaw"] += 360 * round((a["yaw"] - b["yaw"]) / 360)
    end = rows[0]["yaw"] + 360 * round((rows[-1]["yaw"] - rows[0]["yaw"]) / 360)
    wind = end - rows[0]["yaw"]

    def yaw_at(i):
        return rows[i % frames]["yaw"] + wind * (i // frames)

    for i, r in enumerate(rows):
        r["turn"] = (yaw_at(i + 1) - yaw_at(i - 1)) * FPS / 2
    banks = cyclic_mean([-0.42 * r["turn"] for r in rows], 6)
    for r, bank in zip(rows, banks):
        r["lift"] = math.degrees(math.asin(max(-1.0, min(1.0, (TIP_MAX - SHOULDER - r["p"].z) / TIP_REACH))))
        limit = min(12.0 + 23.0 * r["effort"], max(10.0, r["lift"] - 25.0))
        r["bank"] = max(-limit, min(limit, bank)) * (1.0 - r["hover"])

    # Hovering, he rears up and turns to face you; and as he passes, his head turns toward your eyes when you're ahead
    # of him, beside him or just behind his shoulder, and near.
    looks = []
    for r in rows:
        to_you = eye - r["p"]
        face = math.degrees(math.atan2(to_you.x, -to_you.y))
        face += 360 * round((r["yaw"] - face) / 360)
        r["yaw"] += r["hover"] * (face - r["yaw"])
        r["pitch"] += r["hover"] * (28.0 - r["pitch"])
        turn = (rot(UP, r["yaw"]) @ roll_right(r["bank"]) @ pitch_up(r["pitch"])).to_matrix()
        d = turn.transposed() @ (eye - (r["p"] + turn @ (FWD * 0.6)))  # from his neck, in his body's frame
        ahead = d.dot(FWD)
        yaw = math.degrees(math.atan2(d.dot(LEFT), ahead))
        pitch = math.degrees(math.atan2(d.dot(UP), math.hypot(d.dot(LEFT), ahead)))
        seen = (1.0 - smooth((abs(yaw) - 100.0) / 50.0)) * (1.0 - smooth((d.length - 3.0) / 1.5))
        w = max(r["hover"], LOOK_SHARE * seen)
        looks.append((w * max(-85.0, min(85.0, yaw)), w * max(-50.0, min(30.0, pitch))))
        period = GLIDE_PERIOD + (POWER_PERIOD - GLIDE_PERIOD) * r["effort"]
        r["period"] = period + r["hover"] * (HOVER_S / 3 - period)
    eased = zip(cyclic_mean([lk[0] for lk in looks], 8), cyclic_mean([lk[1] for lk in looks], 8))
    for r, look in zip(rows, eased):
        r["look"] = look
    rows.append(dict(rows[0], yaw=rows[0]["yaw"] + wind))
    return rows, frames


def roam_clip(keyer):
    track, frames = roam_track()
    act = keyer.start("roam")
    loop_s = frames / FPS
    # The wingbeat runs at each frame's own period, all scaled a little so the loop holds a whole number of beats.
    cycles_run = sum(1.0 / r["period"] for r in track[:-1]) / FPS
    rate = max(1, round(cycles_run)) / cycles_run
    phase = math.pi / 2
    for f, r in enumerate(track):
        t = f / FPS
        hov, effort, pitch, bank = r["hover"], r["effort"], r["pitch"], r["bank"]
        flying = 1.0 - hov
        climb = max(0.0, min(1.0, r["slope"] * 3))
        # Flying, his wings ride in a V (WING_V), raised highest as he glides, as in the reference's side view.
        offset = flying * (WING_V - 6 * effort) + hov * 8
        amp = (6 + 40 * effort) * (1 + 0.3 * climb)
        amp = flying * min(amp, max(12.0, r["lift"] - offset - abs(bank))) + hov * 52.0
        # Diving, he half-folds his wings back like a stooping bird, and spreads them again to pull out.
        stoop = 0.3 * smooth(-r["slope"] / 0.25) * (1.0 - effort) * flying
        pose = base_pose()
        pose.flight = flying
        pose.turn("path", rot(UP, r["yaw"]) @ roll_right(bank) @ pitch_up(pitch))
        pose.move("path", r["p"] + Vector((0, 0, -0.045 * hov * math.sin(phase - 0.5))))
        pose.move("body", Vector((0, 0, -0.02 * flying * math.sin(phase - 0.4) * (amp / 40))))
        wings(pose, phase, amp, offset, fold=stoop)
        # Each wingbeat heaves through his back, and the neck gives against it so the head stays steadier. His back
        # bends into each turn, his neck leads it, and his tail follows round it a moment later.
        beat = min(1.2, amp / 40)
        bend = max(-4.0, min(4.0, 0.03 * r["turn"])) * flying
        lead = max(-12.0, min(12.0, 0.12 * track[(f + 7) % frames]["turn"])) * flying
        curl = -max(-8.0, min(8.0, 0.07 * track[(f - 5) % frames]["turn"])) * flying
        look_yaw, look_pitch = r["look"]
        pose.turn("spine.01", yaw_left(bend) @ pitch_up(1.5 * beat * math.sin(phase - 0.6)))
        pose.turn("spine.02", yaw_left(bend) @ pitch_up(1.0 * beat * math.sin(phase - 1.0)))
        pose.turn("neck.01", pitch_up(-0.25 * pitch * flying + 6 * hov - 2.0 * beat * math.sin(phase - 0.9)))
        pose.turn("neck.01", yaw_left(0.55 * look_yaw + lead) @ pitch_up(0.55 * look_pitch))
        pose.turn("neck.02", pitch_up(-4 * hov))
        pose.turn("neck.03", pitch_up(-0.25 * pitch * flying))
        pose.turn("head", yaw_left(-0.35 * bank) @ roll_right(-0.4 * bank))
        pose.turn("head", yaw_left(0.45 * look_yaw) @ pitch_up(0.45 * look_pitch))
        pose.turn("jaw", pitch_up(-10 - 4 * hov))
        tail(pose, t, amp=6 + 2 * hov, sway_hz=cycles(loop_s, 0.45), bob_hz=cycles(loop_s, 0.3), curl=curl,
             lift=0.1 * pitch * flying - 7 * hov, beat_phase=phase, beat=beat)
        leg_stance(pose, flight=flying, ready=hov)
        # Flying, the paws trail with no claws of their own to close, so a full clench swung them up past the tail
        # (2026-11-19); hovering, the talons reach forward and clench as before.
        legs_alive(pose, t, loop_s, beat_phase=phase, beat=flying * 0.4 * beat + hov * 0.6, drift=0.6 - 0.1 * hov,
                   grasp=0.3 + 0.3 * hov, flex=flying * (0.7 + 0.3 * min(1.0, beat)), swim=flying, paddle=hov,
                   lean=-0.3 * bank)
        keyer.key(f, pose)
        phase += 2 * math.pi * rate / (r["period"] * FPS)
    keyer.finish(act, frames)
    return track, frames


# ---- the local clips ----

def glide_pose(t):
    phase = 2 * math.pi * t / GLIDE_S + math.pi / 2
    pose = base_pose()
    pose.flight = 1.0
    pose.move("path", Vector((0, 0, 0.012 * math.sin(phase))))
    pose.turn("path", roll_right(3 * math.sin(phase)))
    wings(pose, phase, 7, WING_V)
    pose.turn("jaw", pitch_up(-10))
    tail(pose, t, amp=5, sway_hz=cycles(GLIDE_S, 0.45), bob_hz=cycles(GLIDE_S, 0.3), beat_phase=phase, beat=0.3)
    leg_stance(pose, flight=1.0)
    legs_alive(pose, t, GLIDE_S, beat_phase=phase, beat=0.2, drift=0.5, flex=0.5, swim=0.5)
    return pose


BREATH_S = 3.4
FIRE_START, FIRE_FULL, FIRE_FADE, FIRE_GONE = 1.0, 1.22, 2.55, 2.85
FIRE_SIM = {}


def gust(p, t, phase):
    """The air's push at p (m, from the mouth) at time t: a smooth, swirling field, the same for every puff of a kind."""
    a, b, c = phase
    return Vector((math.sin(2.1 * p.y + 1.7 * p.z + 6.3 * t + a) + 0.5 * math.sin(4.3 * p.z - 3.1 * t + b),
                   math.sin(1.9 * p.z + 2.3 * p.x + 5.7 * t + b) + 0.5 * math.sin(3.7 * p.x + 4.1 * t + c),
                   math.sin(2.5 * p.x + 1.3 * p.y + 6.9 * t + c) + 0.5 * math.sin(4.1 * p.y - 3.9 * t + a)))


def fire_sim(axis):
    """The fire breath's particles over the breath clip: {bone: [(turn, offset, scale) or None per frame]}, None while
    the bone has no puff. Each puff leaves the mouth along `axis` within its kind's cone and flies on, slowed by drag,
    tossed by gust, rising with the heat; it swells from its birth radius to its death radius, flickers, stretches
    along its path while it's fast, turns to face along it, and grows in and burns out (glTF can't fade a part, so it
    shrinks away). Emission runs from FIRE_START (plus the kind's start) to FIRE_FADE, and every puff is gone before
    the clip ends. Seeded, so a rebuild bakes the same fire."""
    key = tuple(round(c, 5) for c in axis)
    if key in FIRE_SIM:
        return FIRE_SIM[key]
    rng = random.Random(29)
    frames = round(BREATH_S * FPS)
    side = axis.orthogonal().normalized()
    sim = {}
    bones = iter(FIRE_PARTICLES)
    for kind, k in FIRE_KINDS.items():
        phase = [rng.uniform(0, 2 * math.pi) for _ in range(3)]
        for _ in range(k["count"]):
            bone = next(bones)
            states = [None] * (frames + 1)
            born = FIRE_START + k["start"] + rng.uniform(0.0, k["life"][1])
            while True:
                life = rng.uniform(*k["life"])
                if born > FIRE_FADE or born + life > BREATH_S - 0.1:
                    break
                tilt = math.radians(k["cone"]) * math.sqrt(rng.random())
                out = Quaternion(Quaternion(axis, rng.uniform(0, 2 * math.pi)) @ side, tilt) @ axis
                v = out * rng.uniform(*k["speed"])
                v0 = v.length
                p = axis * rng.uniform(*k["at"])
                roll, roll_rate = rng.uniform(0, 360), rng.uniform(-220, 220)
                flicker = rng.uniform(0, 2 * math.pi)
                now = born
                for f in range(math.ceil(born * FPS), frames + 1):
                    until = f / FPS
                    if until > born + life:
                        break
                    steps = 4
                    dt = (until - now) / steps
                    for _ in range(steps):
                        age = (now - born) / life
                        push = gust(p, now, phase) * (k["toss"] * (0.35 + age))
                        v = v + (-k["drag"] * v + UP * k["rise"] + push) * dt
                        p = p + v * dt
                        now += dt
                    age = (until - born) / life
                    radius = k["size"][0] + (k["size"][1] - k["size"][0]) * age ** 0.7
                    if kind == "ember":
                        shown = smooth(age / 0.05) * (1.0 - smooth((age - 0.8) / 0.2))
                    else:
                        shown = smooth(age / 0.12) * (1.0 - smooth((age - 0.65) / 0.35))
                    s = radius * shown * (1.0 + 0.12 * math.sin(2 * math.pi * 9.0 * until + flicker)) / FIRE_PUFF_REF
                    stretch = 1.0 + 0.7 * (v.length / v0) * (1.0 - age)
                    turn = axis.rotation_difference(v.normalized()) @ Quaternion(axis, math.radians(roll + roll_rate * age))
                    states[f] = (turn, p.copy(), (max(s, FIRE_OFF), max(s * stretch, FIRE_OFF), max(s, FIRE_OFF)))
                born += life + rng.uniform(0.0, 0.04)
            sim[bone] = states
    FIRE_SIM[key] = sim
    return sim


def breath_pose(t):
    body_pitch = env(t, [(0, 28), (0.8, 46), (1.08, 4), (2.6, 4), (3.4, 28)])
    back = env(t, [(0, 0), (0.8, 0.12), (1.08, -0.16), (2.6, -0.14), (3.4, 0)])
    rise = env(t, [(0, 0), (0.8, 0.08), (1.08, -0.04), (2.6, -0.04), (3.4, 0)])
    # The jet and the glow round his mouth flicker; the stream itself is fire_sim's particles.
    jet = env(t, [(0, FIRE_OFF), (FIRE_START, FIRE_OFF), (FIRE_FULL, 1.0), (FIRE_FADE, 1.0), (FIRE_GONE, FIRE_OFF)])
    pose = base_pose(fire=jet * (1.0 + 0.1 * math.sin(2 * math.pi * 11 * t) + 0.06 * math.sin(2 * math.pi * 17 * t + 1)))
    frame = round(t * FPS)
    for bone, states in fire_sim(FIRE_AXIS[0]).items():
        state = states[min(frame, len(states) - 1)]
        if state:
            pose.turn(bone, state[0])
            pose.move(bone, state[1])
            pose.scale(bone, state[2])
    pose.turn("path", pitch_up(body_pitch))
    pose.move("path", Vector((0, -back, rise)))
    flap_amp = env(t, [(0, 50), (0.8, 18), (1.08, 26), (2.6, 30), (3.4, 50)])
    offset = env(t, [(0, 8), (0.8, 38), (1.08, 12), (2.6, 12), (3.4, 8)])
    wings(pose, 2 * math.pi * t / 0.8 + math.pi / 2, flap_amp, offset, sweep=env(t, [(0, 4), (1.08, 14), (3.4, 4)]))
    pose.turn("neck.01", pitch_up(env(t, [(0, 6), (0.8, 26), (1.08, -10), (2.6, -10), (3.4, 6)])))
    pose.turn("neck.02", pitch_up(env(t, [(0, -4), (0.8, 20), (1.08, -5), (2.6, -5), (3.4, -4)])))
    pose.turn("neck.03", pitch_up(env(t, [(0, -14), (0.8, -30), (1.08, -5), (2.6, -5), (3.4, -14)])))
    pose.turn("head", pitch_up(env(t, [(0, -12), (0.8, -2), (1.08, -4), (2.6, -4), (3.4, -12)])))
    shaking = env(t, [(FIRE_FULL, 0), (FIRE_FULL + 0.1, 1), (FIRE_FADE, 1), (FIRE_GONE, 0)])
    pose.turn("head", yaw_left(3 * shaking * math.sin(2 * math.pi * 2.2 * t)))
    pose.scale("spine.01", env(t, [(0, 1.0), (0.8, 1.1), (1.1, 0.96), (1.6, 1.0)]))
    pose.turn("jaw", pitch_up(-env(t, [(0, 0), (0.85, 5), (1.02, 38), (2.65, 38), (2.95, 0)])))
    for i in range(2, FIRE_BONES + 1):
        name = "fire.0{}".format(i)
        pose.turn(name, yaw_left(3.5 * math.sin(2 * math.pi * 3.1 * t + i)))
        pose.turn(name, pitch_up(2.5 * math.sin(2 * math.pi * 4.3 * t + 1.3 * i)))
        pose.scale(name, 1.0 + 0.1 * math.sin(2 * math.pi * 7 * t + i))
    tail(pose, t, amp=env(t, [(0, 8), (1.0, 16), (3.4, 8)]), sway_hz=0.7, bob_hz=0.5, lift=-7)
    # Rearing back he draws his legs up and clenches his talons; at the lunge he throws them forward, talons spread,
    # like a raptor striking, and they tremble while the fire pours out; then he settles back to hover.
    leg_stance(pose, ready=env(t, [(0, 1), (0.8, 0), (2.6, 0), (3.4, 1)]), clench=env(t, [(0, 0), (0.8, 1), (1.08, 0)]),
               strike=env(t, [(0.8, 0), (1.08, 1), (2.6, 1), (3.4, 0)]))
    legs_alive(pose, t, BREATH_S, beat_phase=2 * math.pi * t / 0.8 + math.pi / 2, beat=flap_amp / 50, drift=0.3,
               tremble=shaking)
    return pose


FALL_S = 3.0
FALL_DROP_START, FALL_IMPACT = 0.9, 2.2


def lying_pose(t):
    """Crashed on the floor, belly down, wings draped, head on one cheek; t drives his breathing."""
    pose = base_pose()
    pose.ground = 1.0
    breath = math.sin(2 * math.pi * t / 3.0)
    pose.scale("spine.01", 1.0 + 0.035 * breath)
    pose.scale("body", 1.0 + 0.02 * breath)
    wings(pose, math.pi / 2, 0, -30, fold=0.8, sweep=0)
    pose.turn("neck.01", pitch_up(-8))
    pose.turn("neck.02", yaw_left(10))
    pose.turn("neck.03", yaw_left(12) @ pitch_up(-6))
    pose.turn("head", roll_right(-22) @ yaw_left(8 + 2.5 * math.sin(2 * math.pi * t / 1.5)))
    pose.turn("jaw", pitch_up(-8))
    for i in range(1, 7):
        pose.turn("tail.0{}".format(i), yaw_left(13 + (4 * math.sin(2 * math.pi * t / 1.5 - i) if i > 4 else 0)))
    leg_stance(pose, lying=1.0)
    for side in "LR":
        pose.turn("thigh." + side, pitch_up(1.5 * breath))
    # Dazed but alive: his left claw scrapes at the floor twice a loop, and his right hind foot twitches once.
    scrape = math.sin(2 * math.pi * t / 1.5)
    pose.turn("hand.L", pitch_up(-10 * max(0.0, scrape)))
    pose.turn("toes_front.L", pitch_up(-12 * max(0.0, scrape)))
    twitch = max(0.0, math.sin(2 * math.pi * t / DOWN_S)) ** 6
    pose.turn("foot.R", pitch_up(14 * twitch))
    pose.turn("toes.R", pitch_up(18 * twitch))
    legs_alive(pose, t, DOWN_S, drift=0.3)
    return pose


def blend_pose(a, b, w):
    out = Pose()
    for name in set(a) | set(b):
        qa, oa, sa = a.get(name, (Quaternion(), Vector((0, 0, 0)), 1.0))
        qb, ob, sb = b.get(name, (Quaternion(), Vector((0, 0, 0)), 1.0))
        s = sa + (sb - sa) * w if isinstance(sa, float) and isinstance(sb, float) else sb
        out[name] = [qa.slerp(qb, w), oa.lerp(ob, w), s]
    out.ground = a.ground + (b.ground - a.ground) * w
    out.fold = a.fold + (b.fold - a.fold) * w
    out.flight = a.flight + (b.flight - a.flight) * w
    return out


def fall_pose(t):
    if t < 0.15:
        return hover_pose(t)
    bonk = env(t, [(0.15, 0), (0.24, 1), (0.6, 0.6), (1.0, 0.2)])
    fold = env(t, [(0.45, 0), (1.15, 1.0)])
    pose = base_pose()
    pitch = env(t, [(0.15, 28), (0.6, 18), (1.0, 5), (1.5, -55), (2.1, -35), (2.25, 0)])
    spin = env(t, [(0.9, 0), (2.15, 360)])
    pose.turn("path", rot(UP, env(t, [(0.9, 0), (2.2, 35)])) @ roll_right(spin) @ pitch_up(pitch))
    pose.move("path", Vector((0, 0.1 * bonk, 0.0)))
    bounce = env(t, [(FALL_IMPACT, 0), (2.33, 0.05), (2.48, 0)])
    pose.move("path", Vector((0, 0, bounce)))
    wings(pose, 2 * math.pi * t / 0.9 + math.pi / 2, 40 * (1 - fold), 8, fold=fold, sweep=0)
    daze = env(t, [(0.25, 0), (0.4, 1), (1.4, 1), (1.8, 0)])
    pose.turn("neck.02", pitch_up(18 * bonk))
    pose.turn("neck.03", pitch_up(14 * bonk - 14 * (1 - bonk)))
    pose.turn("head", pitch_up(26 * bonk) @ yaw_left(22 * daze * math.sin(2 * math.pi * 2.4 * (t - 0.25))))
    pose.turn("head", roll_right(12 * daze * math.cos(2 * math.pi * 2.4 * (t - 0.25))))
    pose.turn("jaw", pitch_up(-24 * env(t, [(0.15, 0), (0.25, 1), (1.6, 0.5)])))
    tail(pose, t, amp=14, sway_hz=0.9, bob_hz=0.6)
    # The bolt jolts his legs out stiff; tumbling, they thrash for a hold, until the floor stops them.
    leg_stance(pose, ready=env(t, [(0.15, 1), (0.6, 0.2), (2.2, 0.4)]), strike=0.6 * bonk)
    legs_alive(pose, t, FALL_S, drift=0.4, flail=env(t, [(0.2, 0), (0.4, 1), (1.9, 1), (2.2, 0.2)]))
    if t >= FALL_IMPACT:
        mixed = blend_pose(pose, lying_pose(0.0), env(t, [(FALL_IMPACT, 0), (2.7, 1)]))
        mixed.move("path", Vector((0, 0, bounce)))
        return mixed
    return pose


DOWN_S = 3.0


def build_clips(arm, adapt=None):
    keyer = Keyer(arm, adapt)
    track, roam_frames = roam_clip(keyer)
    lengths = {"roam": roam_frames}
    lengths["hover"] = bake_clip(keyer, "hover", HOVER_S, hover_pose, loop=True)
    lengths["glide"] = bake_clip(keyer, "glide", GLIDE_S, glide_pose, loop=True)
    lengths["breath"] = bake_clip(keyer, "breath", BREATH_S, breath_pose, loop=False)
    lengths["fall"] = bake_clip(keyer, "fall", FALL_S, fall_pose, loop=False)
    lengths["down"] = bake_clip(keyer, "down", DOWN_S, lying_pose, loop=True)
    return track, lengths


# --------------------------------------------------------------------------------------------------------------------
# Checks and export


def use_clip(arm, name, frame):
    ad = arm.animation_data
    ad.action = bpy.data.actions[name]
    if hasattr(ad, "action_slot") and ad.action.slots:
        ad.action_slot = ad.action.slots[0]
    bpy.context.scene.frame_set(frame)


PROCEDURAL_TIPS = ["wing_{}.{}".format(f, s) for f in FINGERS for s in "LR"] + ["tail.06", "head", "body"]


def roam_report(arm, frames, tips=PROCEDURAL_TIPS, mesh_obj=None):
    """How close the roam loop flies to the room's props, and in how many frames the window would draw over his head
    or body as seen from the user's eyes (F45: the window draws over room content even when it's nearer).
    Clearance is measured on every vertex of his skinned mesh when `mesh_obj` is given (closestPropGapM; 2026-11-11),
    and at `tips`, bones whose ends reach furthest out, as before (closestTipGapM): on Tripo's left wing the membrane
    reaches about 0.4 m past its last bone, so the tips alone read the left wing as shorter than it is."""
    props = [(o.name[4:], Vector((o.location.x, o.location.y)), o["radius"], o["height"])
             for o in bpy.data.objects if o.name.startswith("Ref_") and o.type == "EMPTY" and "radius" in o]
    eye = room(0.0, EYE_H, USER_DISTANCE)
    half_w = 1600 * METERS_PER_DP / 2 + 0.1
    low, high = WINDOW_CENTER_H - (76 + 760) * METERS_PER_DP - 0.1, WINDOW_CENTER_H + 0.325 + 0.36 + 0.1
    closest = (1e9, None, None, None)
    nearest = (1e9, None, None, None)
    blocked = 0
    for f in range(frames):
        use_clip(arm, "roam", f)
        mw = arm.matrix_world
        for name in tips:
            pb = arm.pose.bones[name]
            for p in (mw @ pb.head, mw @ pb.tail):
                for prop, c, r, h in props:
                    if p.z < h + 0.05:
                        gap = (Vector((p.x, p.y)) - c).length - r
                        if gap < closest[0]:
                            closest = (gap, prop, name, f)
        if mesh_obj is not None:
            co = evaluated_coords(mesh_obj)
            for prop, c, r, h in props:
                below = np.nonzero(co[:, 2] < h + 0.05)[0]
                if len(below):
                    gaps = np.hypot(co[below, 0] - c.x, co[below, 1] - c.y) - r
                    i = int(np.argmin(gaps))
                    if gaps[i] < nearest[0]:
                        nearest = (float(gaps[i]), prop, int(below[i]), f)
        hit = False
        for name in ("head", "body"):
            p = mw @ arm.pose.bones[name].head
            if eye.y < p.y < 0.0:
                q = eye + (p - eye) * (eye.y / (eye.y - p.y))
                hit = hit or (abs(q.x) < half_w and low < q.z < high)
        blocked += hit
    report = {"closestTipGapM": round(closest[0], 3), "closestTipProp": closest[1], "closestTipBone": closest[2],
              "closestTipFrame": closest[3], "framesWindowOverHim": blocked, "frames": frames}
    if mesh_obj is not None:
        groups = {g.index: g.name for g in mesh_obj.vertex_groups}
        v = mesh_obj.data.vertices[nearest[2]]
        part = groups[max(v.groups, key=lambda e: e.weight).group] if v.groups else None
        report = {"closestPropGapM": round(nearest[0], 3), "closestProp": nearest[1], "closestPart": part,
                  "closestFrame": nearest[3], **report}
    return report


def evaluated_coords(mesh_obj):
    """The skinned mesh's vertices where the current frame puts them (world frame), as an n x 3 array."""
    deps = bpy.context.evaluated_depsgraph_get()
    ev = mesh_obj.evaluated_get(deps)
    me = ev.to_mesh()
    co = np.empty(len(me.vertices) * 3)
    me.vertices.foreach_get("co", co)
    ev.to_mesh_clear()
    mw = np.array(mesh_obj.matrix_world)
    return co.reshape(-1, 3) @ mw[:3, :3].T + mw[:3, 3]


def lowest_point(mesh_obj):
    """The evaluated mesh's lowest z (the fire is folded into the mouth outside the breath clip)."""
    deps = bpy.context.evaluated_depsgraph_get()
    ev = mesh_obj.evaluated_get(deps)
    me = ev.to_mesh()
    low = min((mesh_obj.matrix_world @ v.co).z for v in me.vertices)
    ev.to_mesh_clear()
    return low


def mouth_at(arm):
    m = arm.matrix_world @ arm.pose.bones["fire.01"].matrix
    return m.translation.copy(), (m.to_3x3() @ Vector((0, 1, 0))).normalized()


def to_room(v):
    """Blender -> the app's room frame (x, y up, z toward the user), rounded for the JSON."""
    return [round(v.x, 4), round(v.z, 4), round(-v.y, 4)]


def write_outputs(arm, mesh_obj, track, lengths, report):
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    use_clip(arm, "down", 0)
    resting = -lowest_point(mesh_obj)
    use_clip(arm, "breath", round(1.6 * FPS))
    mouth, aim = mouth_at(arm)
    use_clip(arm, "hover", 0)
    arm.animation_data.action = None

    step = 3  # 8 samples a second
    samples = [[round(f / FPS, 4)] + to_room(r["p"]) + [round(r["yaw"], 2)] for f, r in enumerate(track)
               if f % step == 0 or f == len(track) - 1]
    info = {
        "about": "Rukul's roam path and clip timing; written by tools/blender/build_rukul.py",
        "frame": "room: x right of the screen's center line, y up from the floor, z toward the user; the window's "
                 "center {} m up, the user {} m away (RoomConfigCore fallbacks)".format(WINDOW_CENTER_H, USER_DISTANCE),
        "fps": FPS,
        "clips": [{"name": n, "frames": lengths[n], "seconds": round(lengths[n] / FPS, 4),
                   "loop": n in ("roam", "hover", "glide", "down")} for n in CLIPS],
        "roam": {"samples": samples, "columns": ["t", "x", "y", "z", "yawDeg"], "check": report},
        "fall": {"dropStartS": FALL_DROP_START, "impactS": FALL_IMPACT, "restingHeightM": round(resting, 4)},
        "breath": {"fireStartS": FIRE_START, "fireFullS": FIRE_FULL, "fireFadeS": FIRE_FADE, "fireGoneS": FIRE_GONE,
                   "fireLengthM": FIRE_LENGTH, "mouthAtFireM": to_room(mouth), "aim": to_room(aim)},
    }
    (OUT_DIR / "rukul.path.json").write_text(json.dumps(info, indent=1) + "\n", encoding="utf-8")

    for o in bpy.context.selected_objects:
        o.select_set(False)
    arm.select_set(True)
    mesh_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm
    # NLA tracks are muted in the file so the scene shows one clip at a time; the exporter takes every track.
    bpy.ops.export_scene.gltf(
        filepath=str(OUT_DIR / "rukul.glb"),
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=False,
        export_animations=True,
        export_animation_mode="NLA_TRACKS",
        export_force_sampling=True,
        export_frame_step=1,
        export_def_bones=False,
        export_skins=True,
        export_morph=False,
        export_lights=False,
        export_cameras=False,
        export_extras=False,
        export_image_format="JPEG",
        export_image_quality=88,
    )
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT_DIR / "rukul.blend"), compress=True)
    return info


# --------------------------------------------------------------------------------------------------------------------
# The Tripo model (design/source/fantasy-castle-defense/rukul_tripo.glb, made in Tripo from the intro's still of
# Rukul): Tripo's mesh, textures and skin weights on its own 51-bone rig. Its rest pose stands on four legs with the
# wings half raised and the mouth sculpted open in a snarl; it has no jaw bone (the bone at the snout tips the whole
# front of the head, so it's named `snout` and the clips leave it alone). The build centres it on the code-built
# model's pivot, scales it to the same 2.9 m span, renames its bones to the roles the clips use, adds root, path and
# the fire bones, and plays the same clips through tripo_retarget().

TRIPO_GLB = OUT_DIR / "rukul_tripo.glb"
TRIPO_SCALE = 2.9
TRIPO_PIVOT = Vector((0.0, -0.09, 0.175))  # between the wing roots and the hips, in Tripo's units
TRIPO_BONES = {
    "tripo::Root": "body", "tripo::Spine_0": "spine.01", "bone_2": "spine.02", "bone_3": "chest",
    "bone_29": "neck.01", "tripo::Head_0": "head", "tripo::Head_1": "snout", "tripo::Head_2": "snout.02",
    "bone_4": "scapula.L", "bone_5": "arm.L", "bone_6": "forearm.L", "bone_7": "hand.L", "bone_8": "toes_front.L",
    "bone_9": "scapula.R", "bone_10": "arm.R", "bone_11": "forearm.R", "bone_12": "hand.R",
    "bone_37": "thigh.L", "bone_38": "shin.L", "bone_39": "foot.L", "bone_40": "toes.L",
    "bone_33": "thigh.R", "bone_34": "shin.R", "bone_35": "foot.R", "bone_36": "toes.R",
    # Tripo's wings: upper arm, forearm and two three-part fingers. Its rig isn't symmetric: on the left the second
    # finger is short and hangs down, on the right it reaches furthest out.
    "bone_13": "wing_upper.L", "bone_14": "wing_fore.L", "bone_15": "wing_a1.L", "bone_16": "wing_a2.L",
    "bone_17": "wing_a3.L", "bone_18": "wing_b1.L", "bone_19": "wing_b2.L", "bone_20": "wing_b3.L",
    "bone_21": "wing_upper.R", "bone_22": "wing_fore.R", "bone_23": "wing_a1.R", "bone_24": "wing_a2.R",
    "bone_25": "wing_a3.R", "bone_26": "wing_b1.R", "bone_27": "wing_b2.R", "bone_28": "wing_b3.R",
    **{"bone_{}".format(41 + i): "tail.{:02d}".format(i + 1) for i in range(10)},
}
TRIPO_TIPS = ["wing_a3.L", "wing_a3.R", "wing_b3.L", "wing_b3.R", "tail.10", "head", "body", "toes.L", "toes.R",
              "hand.L", "hand.R"]
# Bones the clips drive by the same name on both rigs.
TRIPO_DIRECT = {"root", "path", "body", "spine.01", "spine.02", "head"} | \
    {"fire.0{}".format(i) for i in range(1, FIRE_BONES + 1)} | set(FIRE_PARTICLES) | \
    {"{}.{}".format(b, s) for s in "LR" for b in ("wing_upper", "wing_fore", "thigh", "shin", "foot", "toes", "arm", "forearm",
                                                  "hand", "toes_front")}


def import_tripo(coll):
    """Imports the Tripo GLB into `coll`, centred and scaled, with its bones renamed; returns (armature, parts)."""
    bpy.context.view_layer.active_layer_collection = bpy.context.view_layer.layer_collection.children[coll.name]
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=str(TRIPO_GLB))
    new = [o for o in bpy.data.objects if o not in before]
    arm = next(o for o in new if o.type == "ARMATURE")
    parts = [o for o in new if o.type == "MESH" and o.name.startswith("tripo_part")]
    world = arm.matrix_world.copy()
    arm.parent = None
    arm.matrix_world = world
    for o in new:
        if o is not arm and o not in parts:  # the importer's wrapper empties and bone-shape sphere
            bpy.data.objects.remove(o, do_unlink=True)
    arm.location = -TRIPO_PIVOT * TRIPO_SCALE
    arm.scale = (TRIPO_SCALE,) * 3
    for o in bpy.context.selected_objects:
        o.select_set(False)
    for o in [arm] + parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    arm.name = arm.data.name = "Rukul_Rig"
    for old, new_name in TRIPO_BONES.items():
        arm.data.bones[old].name = new_name  # renames the parts' vertex groups with it
    return arm, parts


def tripo_mouth(arm, parts):
    """Where his fire starts (model coordinates) and which way it goes: the mouth just behind the snout's tip, along
    the line from the head bone's base to that tip."""
    def snout_weight(o):  # every part carries all of Tripo's vertex groups, so count the vertices the snout moves
        g = o.vertex_groups.get("snout")
        return sum(1 for v in o.data.vertices for e in v.groups if g and e.group == g.index and e.weight > 0.3)

    head = max(parts, key=snout_weight)
    tip = min((head.matrix_world @ v.co for v in head.data.vertices), key=lambda p: p.y)
    base = arm.data.bones["head"].head_local
    direction = (tip - base).normalized()
    return tip - direction * 0.012, direction


def add_tripo_bones(arm, mouth, direction):
    """root and path above Tripo's hips, and the fire chain and the fire's particle bones from the mouth (children of
    the head)."""
    select_only(arm)
    bpy.ops.object.mode_set(mode="EDIT")
    eb = arm.data.edit_bones
    root = eb.new("root")
    root.head, root.tail, root.use_deform = (0, 0, 0), (0, 0, 0.15), False
    path = eb.new("path")
    path.head, path.tail, path.use_deform, path.parent = (0, 0, 0), (0, -0.15, 0), False, root
    eb["body"].parent = path
    eb["body"].use_connect = False
    step = FIRE_LENGTH / FIRE_BONES
    for i in range(FIRE_BONES):
        b = eb.new("fire.0{}".format(i + 1))
        b.head, b.tail = mouth + direction * step * i, mouth + direction * step * (i + 1)
        b.parent = eb["head"] if i == 0 else eb["fire.0{}".format(i)]
        b.use_connect = i > 0
    for name in FIRE_PARTICLES:
        b = eb.new(name)
        b.head, b.tail, b.parent = mouth, mouth + direction * 0.05, eb["head"]
    bpy.ops.object.mode_set(mode="OBJECT")
    for pb in arm.pose.bones:
        pb.rotation_mode = "QUATERNION"


# His shape in flight, as in the human's flight pose reference (2026-11-11: "fix Rukul's animation to implement an
# organic shape like in the image", a side, top and bottom view of a red dragon gliding).
#
# The wings. Tripo modelled them half raised, each membrane standing on edge beside him (its face toward his flank, its
# span running out and back, the wrist on top). The first flight base only rolled the bones about his long axis, so
# in flight the membranes still faced forward like kites: thin lines seen from above or below, full faces seen from
# ahead. Now the whole wing turns at the shoulder so the membrane lies flat (wing_spread): its span straight out to the
# side, swept back WING_SWEEP and raised WING_DIHEDRAL, its leading edge (the wrist and thumb claw) forward, so from
# above and below he shows the broad bat wings of the reference. The membrane's axes are measured on the rest mesh
# (tripo_wing_frames). The clips' wing turns (written for a wing spread flat at rest, as the code-built rig's is) act
# in that spread frame (tripo_retarget). Folding (Pose.fold: the stoop, the fall, lying down), the wing turns back
# toward Tripo's own half-raised wing, swung back along his flank by WING_FOLD_YAW, and the clips' turns fade out.
WING_SWEEP = 14.0  # degrees behind straight out: the span stays near what the tour was fitted to (3.3 m; F59)
WING_DIHEDRAL = 4.0  # degrees up, before the clips' flap and offset
WING_FOLD_YAW = 35.0  # degrees the folded wing swings back from Tripo's rest, to lie along his flank
# His neck. Tripo's is short and thick, so his head sat on his shoulders; the reference's is long. The head and the
# neck's root slide forward along the neck (metres), stretching it about half again, in every clip.
NECK_STRETCH = {"neck.01": 0.04, "head": 0.08}
# His body in flight (Pose.flight), on top of the base: the back flattened from hips to shoulders (Tripo stands with
# his chest high), the neck raised into a rising curve with the head level ahead, and the tail carried
# on from the back in a long line that falls gently toward its tip instead of hanging from the hips into a hook.
# Degrees of pitch_up (on a tail bone, a positive turn lowers it).
FLIGHT_SHAPE = {"spine.01": -5, "spine.02": -6, "chest": -8, "neck.01": 12, "head": 3,
                **{"tail.{:02d}".format(i + 1): d for i, d in enumerate([-3.5, -2.5, -0.5, 1.5, 3.5, 4.5, 6.5, 8.5,
                                                                         14.5, 18.5])}}
WING_PARENT = {"wing_fore": "wing_upper", "wing_a1": "wing_fore", "wing_b1": "wing_fore", "wing_a2": "wing_a1",
               "wing_a3": "wing_a2", "wing_b2": "wing_b1", "wing_b3": "wing_b2"}
TRIPO_REST = {}  # measured on the rest model by tripo_wing_frames: "wing.L"/"wing.R" (span, lead) and "neck" (axis)


def tripo_wing_frames(arm, mesh_obj):
    """The rest wings' membranes (body frame): per side, its span (the main axis, pointing out) and the axis toward its
    leading edge (up at rest, square to the span), from the vertices each wing's bones carry most; and the neck's
    axis."""
    names = {g.index: g.name for g in mesh_obj.vertex_groups}
    for side, s in (("L", 1), ("R", -1)):
        bones = {"{}.{}".format(b, side) for b in ("wing_upper", *WING_PARENT)}
        pts = []
        for v in mesh_obj.data.vertices:
            if v.groups:
                g = max(v.groups, key=lambda e: e.weight)
                if g.weight > 0.4 and names[g.group] in bones:
                    pts.append(mesh_obj.matrix_world @ v.co)
        pts = np.array(pts)
        _, _, axes = np.linalg.svd(pts - pts.mean(0))
        span, lead = Vector(axes[0]), Vector(axes[1])
        if span.x * s < 0:
            span.negate()
        if lead.z < 0:
            lead.negate()
        span.normalize()
        TRIPO_REST["wing." + side] = (span, (lead - span * lead.dot(span)).normalized())
    b = arm.data.bones["neck.01"]
    TRIPO_REST["neck"] = (b.tail_local - b.head_local).normalized()


def wing_spread(side):
    """The turn at the shoulder that lays the rest wing's membrane flat for flight (see WING_SWEEP)."""
    s = 1 if side == "L" else -1
    span, lead = TRIPO_REST["wing." + side]
    sw, dh = math.radians(WING_SWEEP), math.radians(WING_DIHEDRAL)
    to_span = Vector((s * math.cos(sw) * math.cos(dh), math.sin(sw) * math.cos(dh), math.sin(dh)))
    to_lead = Vector((s * math.sin(sw), -math.cos(sw), 0.0))
    to_lead = (to_lead - to_span * to_lead.dot(to_span)).normalized()
    rest = Matrix((span, lead, span.cross(lead))).transposed()
    target = Matrix((to_span, to_lead, to_span.cross(to_lead))).transposed()
    return (target @ rest.transposed()).to_quaternion()


def wing_folded(side):
    """Tripo's half-raised rest wing, swung back along his flank."""
    return yaw_left((1 if side == "L" else -1) * WING_FOLD_YAW)


def wing_base_above(base, bone, side):
    """The base turns (bone -> Quaternion) of a wing bone's parents, root first, composed: the frame its clip turns
    act in."""
    chain = []
    while bone in WING_PARENT:
        bone = WING_PARENT[bone]
        chain.append(bone)
    q = Quaternion()
    for b in reversed(chain):
        q = q @ base.get("{}.{}".format(b, side), Quaternion())
    return q


def tripo_flight_base(fold=0.0):
    """The pose Tripo's standing model takes before any clip: wings spread flat (as the code-built rig's rest), or
    folded by `fold`; legs tucked; tail straight back; head lifted to look ahead; neck stretched."""
    pose = Pose()
    for side, s in (("L", 1), ("R", -1)):
        pose.turn("wing_upper." + side, wing_spread(side).slerp(wing_folded(side), fold))
        # Legs folded for flight (LEG_STANCES): knees drawn up under the belly, shins folded back, talons curled, and
        # the front legs folded under the chest. Tripo's rest stands on them straight.
        pose.turn("thigh." + side, rot(FWD, s * 6) @ pitch_up(40))
        pose.turn("shin." + side, pitch_up(-115))
        pose.turn("foot." + side, pitch_up(45))
        pose.turn("toes." + side, pitch_up(-40))
        pose.turn("scapula." + side, pitch_up(-10))
        pose.turn("arm." + side, rot(FWD, s * 6) @ pitch_up(-65))
        pose.turn("forearm." + side, pitch_up(115))
        pose.turn("hand." + side, pitch_up(-35))
        pose.turn("toes_front." + side, pitch_up(-35))
    # Tripo's standing tail slopes down into a hook; 2.5 degrees up at each of its ten bones carries it level behind
    # him (a bone pointing backward lifts with a nose-down turn).
    for i in range(1, 11):
        pose.turn("tail.{:02d}".format(i), pitch_up(-2.5))
    pose.turn("neck.01", pitch_up(10))
    pose.turn("head", pitch_up(15))
    for bone, metres in NECK_STRETCH.items():
        pose.move(bone, TRIPO_REST["neck"] * metres)
    return pose


def tripo_retarget(p):
    """A pose written for the code-built rig, on Tripo's: its three neck bones onto Tripo's one, its six tail bones
    spread over Tripo's ten, its outer and back fingers onto Tripo's two, and no jaw (the mouth is sculpted open).
    Wing turns act in the spread wing's frame, and fade as the wings fold; FLIGHT_SHAPE follows p.flight."""
    out = tripo_flight_base(p.fold)
    base = {name: b[0].copy() for name, b in out.items()}

    def wing_turn(name, q):
        bone, side = name.rsplit(".", 1)
        frame = wing_base_above(base, bone, side)
        q = frame.inverted() @ q @ frame
        out.turn(name, Quaternion().slerp(q, 1.0 - p.fold))

    for name, (q, offset, s) in p.items():
        if name in TRIPO_DIRECT:
            if name.startswith("wing_"):
                wing_turn(name, q)
            else:
                out.turn(name, q)
            out.move(name, offset)
            if s != 1.0:
                out.scale(name, s)
    neck = Quaternion()
    for name in ("neck.01", "neck.02", "neck.03"):
        if name in p:
            neck = p[name][0] @ neck
    out.turn("neck.01", neck)
    for k in range(1, 11):
        src = p.get("tail.0{}".format(min(6, 1 + (k - 1) * 6 // 10)))
        if src:
            out.turn("tail.{:02d}".format(k), Quaternion().slerp(src[0], 0.6))
        # Lying down, the tail lifts further to lie along the floor instead of hooking through it.
        out.turn("tail.{:02d}".format(k), pitch_up(-3.0 * p.ground))
    for side, sgn in (("L", 1), ("R", -1)):
        for tripo, mine in (("wing_a1", "wing_f1"), ("wing_b1", "wing_f3")):
            src = p.get("{}.{}".format(mine, side))
            if src:
                wing_turn("{}.{}".format(tripo, side), src[0])
        # Lying down, the folded wings tip a little further up over his back.
        out.turn("wing_upper." + side, rot(FWD, sgn * 15 * p.ground))
    if p.flight:
        for bone, deg in FLIGHT_SHAPE.items():
            out.turn(bone, pitch_up(deg * p.flight))
    return out


def build_tripo(coll):
    """Tripo's Rukul with the fire added, as one skinned mesh: returns (armature, mesh)."""
    arm, parts = import_tripo(coll)
    mouth, direction = tripo_mouth(arm, parts)
    add_tripo_bones(arm, mouth, direction)
    FIRE_AXIS[0] = direction.normalized()
    fire = fire_parts(coll, mouth, direction)
    for part in fire:
        weight_part(part, arm)
    mesh_obj = join(parts + fire, "Rukul")
    mesh_obj.parent = arm
    tripo_wing_frames(arm, mesh_obj)
    return arm, mesh_obj


def build(stages=("reference", "model", "bake", "rig", "clips", "export"), source="tripo"):
    """source "tripo" builds from Tripo's model (the look the team picked); "procedural" from the code-built one."""
    reset_scene()
    if "reference" in stages:
        build_reference()
    rukul = collection("Rukul")
    if source == "tripo":
        arm, mesh_obj = build_tripo(rukul)
        adapt, tips = tripo_retarget, TRIPO_TIPS
    else:
        baked, unbaked = build_mesh_parts(rukul)
        arm = build_armature(rukul)
        for part in baked + unbaked:
            weight_part(part, arm)
        mesh_obj = join(baked, "Rukul")
        if "bake" in stages:
            bake_textures(mesh_obj)
        mesh_obj = join([mesh_obj] + unbaked, "Rukul")
        mesh_obj.parent = arm
        mesh_obj.modifiers.new("Armature", "ARMATURE").object = arm
        adapt, tips = None, PROCEDURAL_TIPS
    result = {"source": source, "vertices": len(mesh_obj.data.vertices),
              "triangles": sum(len(p.vertices) - 2 for p in mesh_obj.data.polygons),
              "bones": len(arm.data.bones), "materials": [m.name for m in mesh_obj.data.materials]}
    if "rig" not in stages:
        return result
    if "clips" in stages:
        track, lengths = build_clips(arm, adapt)
        result["clips"] = lengths
        report = roam_report(arm, lengths["roam"], tips, mesh_obj)
        result["roam"] = report
        if "export" in stages:
            info = write_outputs(arm, mesh_obj, track, lengths, report)
            result["restingHeightM"] = info["fall"]["restingHeightM"]
        use_clip(arm, "roam", 0)
    return result


if __name__ == "__main__":
    build()
