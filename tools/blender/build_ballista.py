"""The ballista of Rukul's Wrath's mini-game (2026-11-23): the app's model and its rig facts.

Runs inside Blender 5.2: through the Blender MCP bridge (with design/source/fantasy-castle-defense/ballista.blend open),
or `blender --background design/source/fantasy-castle-defense/ballista.blend --python tools/blender/build_ballista.py`.
It reads the source file (the human's Tripo model with its arrow removed, its levers on the `windlass` empty and the
`drum` on its own axis), builds in memory and writes, in app/src/main/assets/minigame/:
  ballista.glb   the model in meters, glTF's frame: +Y up, its muzzle toward -Z, +X to the right of a player behind it
  ballista.json  the rig facts the app's :core reads (BallistaInfo): the hinge, the groove, the nock, the grips...,
                 and the floor outline the bolt rack keeps clear of (footprint)
The source file is reloaded afterwards, unchanged.

Rig. The model can't aim as built (one welded mesh on a fixed frame), so the build splits it by face:
  turntable      the yaw node, on the floor under the hinge: the whole machine turns on it
  ballista_stand the base beams, the front posts and their braces
  rear_support   the rear posts, their braces, the crossbar and the under-lever, which the app stretches upward
                 from the base beams each frame so they stay under the stock's end as the carriage tips
  carriage       the pitch node, at the front posts' top (HINGE): the stock, the bow frame and arms, the claw,
                 the `windlass` (its levers turn about its local X when winding) and the `drum` (also about local X)
Marker empties give the app its points: muzzle, nock_relaxed, nock_cocked, arm_tip_L/R, trigger, rear_rest (on the
carriage) and grip_L/R (on the windlass). The `wind` clip isn't exported: PICO plays clips only on skinned meshes, so
the app turns the windlass and the drum itself.

Frames. Blender is Z-up and the source faces -X (its muzzle). The build turns it -90 degrees about Z (muzzle to +Y),
scales it by SCALE and puts the hinge's floor point at the origin, so glTF's +Y-up export (x, z, -y) gives +Y up,
the muzzle toward -Z and +X to the right, the range frame of the app's BallistaStaging.
"""

import json
import math
from pathlib import Path

import bmesh
import bpy
from mathutils import Matrix, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
SRC = REPO / "design" / "source" / "fantasy-castle-defense" / "ballista.blend"
OUT_DIR = REPO / "app" / "src" / "main" / "assets" / "minigame"

# The source's units are about 0.57 tall; SCALE makes it 1.24 m, its stock about 0.9 m up and its arms 2.2 m across.
SCALE = 2.2

# The split, in source units (Blender, before the turn), by face center.
BASE_TOP_Z = 0.035  # below: the base beams (stand)
POSTS_X = (-0.125, -0.065)  # the front posts' depth: below POSTS_TOP_Z they're stand; the bow frame rests on their top
POSTS_TOP_Z = 0.288
BRACES_TOP_Z = 0.25  # elsewhere in front of SUPPORT_MIN_X, below: the braces and the pivot plate (stand)
SUPPORT_MIN_X = 0.07  # behind it, below SUPPORT_TOP_Z: the rear support
SUPPORT_TOP_Z = 0.245  # the stock's underside over the rear posts is at 0.257, its end at 0.248

# The carriage's hinge: the front posts' top, between them.
HINGE = Vector((-0.095, 0.0, 0.288))

# Where the rear support's posts meet the stock (its stretch reaches this carriage point), and where it scales from.
REAR_REST = Vector((0.39, 0.0, 0.257))

# The groove: its floor along the stock's top centerline, fitted over GROOVE_FIT_X (in front, the bow frame stands
# higher; behind, the claw). The bolt lies BOLT_LIFT above it.
GROOVE_FIT_X = (-0.12, 0.30)
GROOVE_HALF_Y = 0.03
BOLT_LIFT = 0.012
MUZZLE_X = -0.30  # the stock's front end: the bolt leaves here
NOCK_RELAXED_X = -0.105  # the string at rest, straight between the arm tips
NOCK_COCKED_X = 0.33  # the claw
BOLT_PAST_MUZZLE = 0.03  # a loaded bolt's tip stands this far past the muzzle

ARM_TIP = Vector((-0.104, 0.499, 0.400))  # the left tip is this with y negated
GRIP = Vector((0.450, 0.205, 0.393))  # the right lever's knob; the left one's y is negated
TRIGGER = Vector((0.340, 0.078, 0.360))  # on the stock's right side, ahead of the windlass

TEXTURE_PX = 2048
JPEG_QUALITY = 85

# The floor outline (2026-11-23): every vertex seen from above, with the carriage tipped through FOOTPRINT_PITCH_DEG
# (the app's aim limits, absolute; BallistaFilesTest checks they cover BallistaConfigCore's) and the levers turned a
# whole turn, as one convex hull in glTF's (x, z). The app's tests turn it through the aim's yaw to keep the bolt rack
# clear of the swinging machine.
FOOTPRINT_PITCH_DEG = (0.0, 20.0)
FOOTPRINT_PITCH_STEPS = 5
FOOTPRINT_TURN_STEPS = 12


def classify(c):
    """Which part a face belongs to, by its center in source units."""
    if c.z < BASE_TOP_Z:
        return "stand"
    if c.x >= SUPPORT_MIN_X:
        return "rear_support" if c.z < SUPPORT_TOP_Z else "carriage"
    if POSTS_X[0] <= c.x <= POSTS_X[1]:
        return "stand" if c.z < POSTS_TOP_Z else "carriage"
    return "stand" if c.z < BRACES_TOP_Z else "carriage"


def groove_line(obj):
    """The groove floor's line z = a + b x, fitted to the stock's top along its centerline."""
    tops = {}
    for v in obj.data.vertices:
        p = obj.matrix_world @ v.co
        if abs(p.y) < GROOVE_HALF_Y and GROOVE_FIT_X[0] <= p.x <= GROOVE_FIT_X[1]:
            key = round(p.x, 2)
            tops[key] = max(tops.get(key, -1.0), p.z)
    xs = list(tops)
    zs = [tops[x] for x in xs]
    n = len(xs)
    mx, mz = sum(xs) / n, sum(zs) / n
    b = sum((x - mx) * (z - mz) for x, z in zip(xs, zs)) / sum((x - mx) ** 2 for x in xs)
    return mz - b * mx, b, n


def separate(obj, group):
    """Moves the faces of [group] out of [obj] into a new object, named [group]."""
    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bm = bmesh.from_edit_mesh(obj.data)
    bm.select_mode = {"FACE"}
    for v in bm.verts:
        v.select_set(False)
    for e in bm.edges:
        e.select_set(False)
    count = 0
    for f in bm.faces:
        pick = classify(obj.matrix_world @ f.calc_center_median()) == group
        f.select_set(pick)
        count += pick
    bm.select_flush_mode()
    bmesh.update_edit_mesh(obj.data)
    bpy.ops.mesh.separate(type="SELECTED")
    bpy.ops.object.mode_set(mode="OBJECT")
    part = next(o for o in bpy.context.selected_objects if o is not obj)
    part.name = group
    part.data.name = group
    return part, count


def unparent(obj):
    mw = obj.matrix_world.copy()
    obj.parent = None
    obj.matrix_world = mw


def bake(obj, w):
    """Applies [w] after the object's own transform to its mesh, leaving the object at the world origin."""
    unparent(obj)
    if obj.type == "MESH":
        obj.data.transform(w @ obj.matrix_world)
    obj.matrix_world = Matrix.Identity(4)


def empty(name, parent, local):
    e = bpy.data.objects.new(name, None)
    e.empty_display_size = 0.05
    bpy.context.scene.collection.objects.link(e)
    if parent is not None:
        e.parent = parent
        e.matrix_parent_inverse = Matrix.Identity(4)
    e.location = local
    return e


def attach(obj, parent, origin, at):
    """Gives [obj] (baked at the world origin) its origin at [origin] (world), and puts it at [at] in [parent]."""
    obj.data.transform(Matrix.Translation(-origin))
    obj.parent = parent
    obj.matrix_parent_inverse = Matrix.Identity(4)
    obj.location = at


def gl(v):
    """A Blender (Z-up) vector in glTF's frame (Y-up): (x, z, -y), rounded."""
    return [round(v.x, 4), round(v.z, 4), round(-v.y, 4)]


def tris(obj):
    return sum(len(p.vertices) - 2 for p in obj.data.polygons)


def world_verts(obj):
    """[obj]'s vertices in world space (Blender's frame), as an (n, 3) array."""
    import numpy as np

    n = len(obj.data.vertices)
    co = np.empty(n * 3, dtype=np.float64)
    obj.data.vertices.foreach_get("co", co)
    m = np.array(obj.matrix_world)
    return co.reshape(n, 3) @ m[:3, :3].T + m[:3, 3]


def turned_about_x(points, about, angle):
    """[points] turned [angle] radians about the x axis through [about] (+y toward +z: the muzzle up)."""
    c, s = math.cos(angle), math.sin(angle)
    p = points - [about.x, about.y, about.z]
    out = p.copy()
    out[:, 1] = p[:, 1] * c - p[:, 2] * s
    out[:, 2] = p[:, 1] * s + p[:, 2] * c
    return out + [about.x, about.y, about.z]


def convex_hull(points):
    """The convex hull of 2D [points], counter-clockwise from the leftmost, by Andrew's monotone chain."""
    pts = sorted(set(points))
    if len(pts) < 3:
        return pts

    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])

    lower, upper = [], []
    for p in pts:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0:
            lower.pop()
        lower.append(p)
    for p in reversed(pts):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0:
            upper.pop()
        upper.append(p)
    return lower[:-1] + upper[:-1]


def footprint(fixed, carriage_parts, levers, hinge, win, rest_pitch):
    """The machine's floor outline over its aim and winding (FOOTPRINT_*), as [[x, z], ...] in glTF's frame."""
    import numpy as np

    bpy.context.view_layer.update()
    clouds = [world_verts(o) for o in fixed]
    lo, hi = FOOTPRINT_PITCH_DEG
    for k in range(FOOTPRINT_PITCH_STEPS):
        tip = math.radians(lo + (hi - lo) * k / (FOOTPRINT_PITCH_STEPS - 1) - rest_pitch)
        clouds += [turned_about_x(world_verts(o), hinge, tip) for o in carriage_parts]
        for lever in levers:
            v = world_verts(lever)
            for t in range(FOOTPRINT_TURN_STEPS):
                clouds.append(turned_about_x(turned_about_x(v, win, 2 * math.pi * t / FOOTPRINT_TURN_STEPS), hinge, tip))
    every = np.concatenate(clouds)
    floor = np.unique(np.round(np.stack([every[:, 0], -every[:, 1]], axis=1), 3), axis=0)
    return [[round(float(x), 3), round(float(z), 3)] for x, z in convex_hull([tuple(p) for p in floor.tolist()])]


def build():
    if Path(bpy.data.filepath).resolve() != SRC.resolve():
        bpy.ops.wm.open_mainfile(filepath=str(SRC))
    if bpy.context.object and bpy.context.object.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    src = bpy.data.objects["ballista"]
    windlass = bpy.data.objects["windlass"]
    drum = bpy.data.objects["drum"]
    levers = [bpy.data.objects["lever_L"], bpy.data.objects["lever_R"]]

    # The groove, before anything moves.
    a, b, samples = groove_line(src)
    rest_pitch = math.degrees(math.atan(-b))  # the muzzle is toward -x, where the groove is higher

    def groove(x):
        return Vector((x, 0.0, a + b * x + BOLT_LIFT))

    muzzle, nock_relaxed, nock_cocked = groove(MUZZLE_X), groove(NOCK_RELAXED_X), groove(NOCK_COCKED_X)
    windlass_at = windlass.matrix_world.translation.copy()
    drum_at = drum.matrix_world.translation.copy()

    # The split.
    src.name = "carriage_mesh"
    src.data.name = "carriage_mesh"
    support, n_support = separate(src, "rear_support")
    stand, n_stand = separate(src, "stand")
    stand.name = stand.data.name = "ballista_stand"

    # Turn (muzzle to +Y), scale, and put the hinge's floor point at the origin.
    w = Matrix.Rotation(math.radians(-90.0), 4, "Z") @ Matrix.Scale(SCALE, 4) @ Matrix.Translation(-Vector((HINGE.x, HINGE.y, 0.0)))
    for obj in [src, support, stand, drum, *levers]:
        bake(obj, w)
    hinge, rear_origin = w @ HINGE, w @ Vector((REAR_REST.x, 0.0, BASE_TOP_Z))
    win, dru = w @ windlass_at, w @ drum_at

    # The hierarchy.
    root = empty("turntable", None, Vector())
    attach(stand, root, Vector(), Vector())
    attach(support, root, rear_origin, rear_origin)
    carriage = empty("carriage", root, hinge)
    attach(src, carriage, hinge, Vector())
    bpy.data.objects.remove(windlass, do_unlink=True)
    wl = empty("windlass", carriage, win - hinge)
    for lever in levers:
        attach(lever, wl, win, Vector())
    attach(drum, carriage, dru, dru - hinge)
    marks = {
        "muzzle": muzzle,
        "nock_relaxed": nock_relaxed,
        "nock_cocked": nock_cocked,
        "arm_tip_L": Vector((ARM_TIP.x, -ARM_TIP.y, ARM_TIP.z)),
        "arm_tip_R": ARM_TIP,
        "trigger": TRIGGER,
        "rear_rest": REAR_REST,
    }
    for name, p in marks.items():
        empty(name, carriage, w @ p - hinge)
    grips = {"grip_L": Vector((GRIP.x, -GRIP.y, GRIP.z)), "grip_R": GRIP}
    for name, p in grips.items():
        empty(name, wl, w @ p - win)

    # No clip (the app turns the windlass and the drum), and smaller textures.
    for obj in bpy.data.objects:
        obj.animation_data_clear()
    for action in list(bpy.data.actions):
        bpy.data.actions.remove(action)
    for img in bpy.data.images:
        if img.size[0] > TEXTURE_PX:
            img.scale(TEXTURE_PX, TEXTURE_PX)

    # The facts, in glTF's frame: the root (hinge's floor point), the carriage (from the hinge, at rest) and the windlass.
    def on_carriage(p):
        return gl(w @ p - hinge)

    r = math.radians(rest_pitch)

    def groove_frame(p):
        # A carriage point in the groove's own frame (-z along the groove): turned back by the rest pitch about x.
        x, y, z = on_carriage(p)
        return [round(x, 4), round(y * math.cos(r) + z * math.sin(r), 4), round(-y * math.sin(r) + z * math.cos(r), 4)]

    parts = [stand, support, src, drum, *levers]
    info = {
        "about": "The ballista of Rukul's Wrath's mini-game: rig facts for the app, written by tools/blender/build_ballista.py.",
        "frame": "glTF's: +y up, the muzzle toward -z, +x to the right of a player behind it; meters. root: the hinge's floor "
        "point; carriage: from the hinge (the carriage node's origin), at rest; windlass: from its axle.",
        "scale": SCALE,
        "hingeHeightM": round(hinge.z, 4),
        "restPitchDeg": round(rest_pitch, 3),
        "muzzleGroove": groove_frame(muzzle),
        "handleBackM": round(math.hypot((win - hinge).x, (win - hinge).y), 4),
        "carriage": {name: on_carriage(p) for name, p in marks.items()} | {"windlass": gl(win - hinge), "drum": gl(dru - hinge)},
        "grips": {name: gl(w @ p - win) for name, p in grips.items()},
        "rearSupport": {"origin": gl(rear_origin), "restHeightM": round((REAR_REST.z - BASE_TOP_Z) * SCALE, 4)},
        "boltLengthM": round(((nock_cocked - muzzle).length + BOLT_PAST_MUZZLE) * SCALE, 4),
        "nodes": {"yaw": "turntable", "pitch": "carriage", "windlass": "windlass", "drum": "drum", "rearSupport": "rear_support", "levers": ["lever_L", "lever_R"]},
        "triangles": {o.name: tris(o) for o in parts},
        "groove": {"samples": samples, "slope": round(b, 5)},
        "split": {"rear_support": n_support, "stand": n_stand},
        "footprint": {
            "pitchDeg": list(FOOTPRINT_PITCH_DEG),
            "points": footprint([stand, support], [src, drum], levers, hinge, win, rest_pitch),
        },
    }

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    bpy.ops.object.select_all(action="DESELECT")
    export = [root, *root.children_recursive]
    for obj in export:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = root
    common = dict(
        filepath=str(OUT_DIR / "ballista.glb"),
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
    info["glbBytes"] = (OUT_DIR / "ballista.glb").stat().st_size
    (OUT_DIR / "ballista.json").write_text(json.dumps(info, indent=1) + "\n", encoding="utf-8")

    # Back to the source as it was saved.
    bpy.ops.wm.open_mainfile(filepath=str(SRC))
    return info


if __name__ == "__main__":
    build()
