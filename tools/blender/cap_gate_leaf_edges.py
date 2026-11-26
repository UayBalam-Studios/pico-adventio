"""Caps the open edges of the castle gate's two leaves in design/source/fantasy-castle-defense/castle_gate.blend with one
clean iron piece each (2026-11-25, the human's report from the headset: with the gate open, you can see the inside of
the door).

Each leaf's frame (LeafL_frame, LeafR_frame) is a Tripo mesh: an iron front wall and back wall about 0.04 model units
(12 cm in the app) apart, the planks between them. Each wall is a thin shell whose edge rounds over into a lip that
stands out furthest at its inner rim. Tripo left the frame open between the two rims along the leaf's free edge and its
arched top, and on the right leaf down its hinge edge too. Shut, those edges meet the other leaf or the jamb, but the
game starts with the leaves swung 78 degrees open toward the player, so each free edge faces them, and the materials
are double-sided, so the walls' insides showed through a slot the leaf's full height.

This adds one piece per leaf, LeafL_edge and LeafR_edge: a ribbon across the gap from rim to rim, along the whole
opening (up the free edge, over the arched top, and on the right leaf down the hinge edge).
  - Its two long sides run through every vertex of the two rims, tucked TUCK straight in behind them, so the walls' lips
    overlap it and no line of sight gets past the join however the rims wobble (a flat plate left a wedge open along each
    side, and a ribbon standing just outside the rims a hairline slit: the human's next note, "move those faces closer").
  - A row at every rim vertex, walking both rims together, each straight across the gap to the nearest point of the
    other rim (where one rim runs ahead, its rows share the other's last point, as triangles); shaded smooth, crisp only
    where it turns more than SMOOTH_DEG (the corner where the free edge meets the top).
  - The gate's own iron, gate_iron, at the lock parts' texel density, laid along the ribbon.
  - It hangs on the leaf the way the frame does, so it swings with it. It isn't a Tripo part, so build_gate.py exports
    it as it is (no decimation, no atlas). The frame stays as Tripo made it.
The rims are the frame's open loop that runs most of the leaf's height once Tripo's UV-seam duplicates are welded (only
to search), split into the front wall's rim and the back wall's by y. Running it again rebuilds the pieces.

Runs inside Blender 5.2, either through the Blender MCP bridge with castle_gate.blend open (exec this file with REPO set,
then call run(save=True)), or in the background, which opens the file, caps the leaves and saves it:
    /Applications/Blender.app/Contents/MacOS/Blender --background --factory-startup --python tools/blender/cap_gate_leaf_edges.py
Then rebuild the app's models with tools/blender/build_gate.py.
"""

import bisect
import json
import math
from collections import defaultdict
from pathlib import Path

import bmesh
import bpy
from mathutils import Vector
from mathutils.kdtree import KDTree

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
SRC = REPO / "design" / "source" / "fantasy-castle-defense" / "castle_gate.blend"

LEAVES = (("LeafL_frame", "LeafL_edge"), ("LeafR_frame", "LeafR_edge"))
MATERIAL = "gate_iron"  # the lock parts' iron; its colour is close to the frame's own iron
TEXELS_PER_UNIT = 12.2  # UV units per model unit, as gate_iron and gate_iron_worn tile on the lock parts
WELD = 1e-4  # model units: Tripo's UV-seam duplicates sit on top of each other
SPAN = 0.5  # the opening runs at least this share of the leaf's height
LOOK_AHEAD = 8  # rim segments searched past the last match for each row's nearest point
TUCK = 0.0006  # the ribbon's sides sit this far straight in behind the rims (1.8 mm in the app; the build's decimation moves the rims a little)
SMOOTH_DEG = 30.0  # the ribbon is shaded smooth across its rows where it turns less than this


def clusters(bm):
    """Each vertex's weld cluster: the lowest index among the vertices within WELD of it, transitively."""
    kd = KDTree(len(bm.verts))
    for v in bm.verts:
        kd.insert(v.co, v.index)
    kd.balance()
    parent = list(range(len(bm.verts)))

    def root(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    for v in bm.verts:
        for _co, j, _d in kd.find_range(v.co, WELD):
            a, b = root(v.index), root(j)
            if a != b:
                parent[max(a, b)] = min(a, b)
    return [root(i) for i in range(len(bm.verts))]


def opening(bm, cl):
    """The frame's tall opening as the steps around its loop, [(edge, from_vert, to_vert)], or None when there's none."""

    def key(e):
        a, b = cl[e.verts[0].index], cl[e.verts[1].index]
        return (a, b) if a < b else (b, a)

    count = defaultdict(int)
    for e in bm.edges:
        count[key(e)] += 1
    # An open edge with no twin: a UV seam's boundary edges come in coincident pairs.
    hole = [e for e in bm.edges if e.is_boundary and count[key(e)] == 1 and key(e)[0] != key(e)[1]]
    at = defaultdict(list)
    for e in hole:
        for v in e.verts:
            at[cl[v.index]].append(e)
    seen, loops = set(), []
    for e in hole:
        if e in seen:
            continue
        comp, stack = [], [e]
        seen.add(e)
        while stack:
            x = stack.pop()
            comp.append(x)
            for v in x.verts:
                for y in at[cl[v.index]]:
                    if y not in seen:
                        seen.add(y)
                        stack.append(y)
        loops.append(comp)
    zs = [v.co.z for v in bm.verts]
    height = max(zs) - min(zs)

    def zspan(comp):
        z = [v.co.z for e in comp for v in e.verts]
        return max(z) - min(z)

    tall = [c for c in loops if zspan(c) >= SPAN * height]
    if not tall:
        return None
    if len(tall) > 1:
        raise RuntimeError(f"{len(tall)} tall openings, expected one")
    comp = tall[0]
    members = set(comp)
    degree = defaultdict(int)
    for e in comp:
        for v in e.verts:
            degree[cl[v.index]] += 1
    if any(d != 2 for d in degree.values()):
        raise RuntimeError("the opening isn't a simple loop")
    e = comp[0]
    v = e.verts[0]
    start = cl[v.index]
    steps = []
    while True:
        w = e.other_vert(v)
        steps.append((e, v, w))
        c = cl[w.index]
        if c == start:
            break
        e = next(x for x in at[c] if x in members and x != e)
        v = next(u for u in e.verts if cl[u.index] == c)
    if len(steps) != len(comp):
        raise RuntimeError(f"walked {len(steps)} of the opening's {len(comp)} edges")
    return steps


class Point:
    """A point of a rail: the vertex its previous rail edge ends on and the one its next starts from (they differ at a
    UV seam, where Tripo's mesh has two vertices on one spot)."""

    def __init__(self, inv, outv):
        self.inv, self.outv = inv, outv
        self.co = outv.co.copy()


def rails(steps):
    """The loop split at its two crossings between the walls: the front wall's edge and the back wall's, both running
    from the first crossing to the second, as Points, and the y the walls were told apart by."""
    n = len(steps)
    ys = sorted(s[1].co.y for s in steps)
    mid = (ys[n // 10] + ys[(9 * n) // 10]) / 2
    front = [s[1].co.y < mid for s in steps]
    cross = [i for i in range(n) if front[i] != front[(i + 1) % n]]
    if len(cross) != 2:
        raise RuntimeError(f"the opening crosses between the walls {len(cross)} times, expected 2")
    p = next(i for i in cross if not front[i])  # back -> front
    q = next(i for i in cross if front[i])  # front -> back
    n_front, n_back = (q - p) % n, (p - q) % n
    f = [Point(steps[(p + j) % n][2], steps[(p + 1 + j) % n][1]) for j in range(n_front)]
    b = [Point(steps[(p - j) % n][1], steps[(p - j - 1) % n][2]) for j in range(n_back)]
    return f, b, mid


def along(points):
    """The polyline's running length at each of its points."""
    run = [0.0]
    for a, b in zip(points, points[1:]):
        run.append(run[-1] + (b - a).length)
    return run


def nearest_on(points, run, q, start):
    """The point of polyline [points] (running lengths [run]) nearest [q] in the leaf's plane (x, z), searching
    LOOK_AHEAD segments on from [start] (segment, t) and never back: (segment, t, length along it, the point)."""
    seg0, t0 = start
    best = None
    for j in range(seg0, min(seg0 + LOOK_AHEAD, len(points) - 1)):
        a, b = points[j], points[j + 1]
        ab = Vector((b.x - a.x, b.z - a.z))
        aq = Vector((q.x - a.x, q.z - a.z))
        t = 0.0 if ab.length_squared == 0 else min(1.0, max(0.0, aq.dot(ab) / ab.length_squared))
        if j == seg0:
            t = max(t, t0)
        p = a.lerp(b, t)
        d = math.hypot(p.x - q.x, p.z - q.z)
        if best is None or d < best[0]:
            best = (d, j, t, run[j] + (run[j + 1] - run[j]) * t, p)
    return best[1:]


def point_at(points, run, s):
    """The point [s] along polyline [points] (running lengths [run])."""
    k = max(0, min(bisect.bisect_right(run, s) - 1, len(points) - 2))
    seg = run[k + 1] - run[k]
    return points[k].lerp(points[k + 1], 0.0 if seg == 0 else min(1.0, max(0.0, (s - run[k]) / seg)))


def mapped(mine, other, run_o):
    """For each vertex of rim [mine], how far along rim [other] its nearest point lies, moving forward only; the ends
    map to the ends."""
    out, at = [0.0], (0, 0.0)
    for q in mine[1:-1]:
        j, t, s, _p = nearest_on(other, run_o, q, at)
        at = (j, t)
        out.append(s)
    out.append(run_o[-1])
    return out


def rows_of(front, back):
    """The ribbon's rows, walking both rims together: a row at every vertex of either rim, across to the other rim's
    nearest point, neither side ever running back or passing the other rim's next vertex. [(front point, back point)]"""
    rf, rb = along(front), along(back)
    to_back, to_front = mapped(front, back, rb), mapped(back, front, rf)
    rows = [(front[0].copy(), back[0].copy())]
    i = j = 0
    sf = sb = 0.0
    while i < len(front) - 1 or j < len(back) - 1:
        if j == len(back) - 1 or (i < len(front) - 1 and to_back[i + 1] <= rb[j + 1]):
            i += 1
            sf = rf[i]
            sb = min(max(to_back[i], sb), rb[j + 1] if j < len(back) - 1 else rb[-1])
            rows.append((front[i].copy(), point_at(back, rb, sb)))
        else:
            j += 1
            sb = rb[j]
            sf = min(max(to_front[j], sf), rf[i + 1] if i < len(front) - 1 else rf[-1])
            rows.append((point_at(front, rf, sf), back[j].copy()))
    return rows


def measure(frame):
    """The leaf's two rims along its opening, both running from one end of the opening to the other (the frame's own
    space, model units), and the leaf's middle in its plane."""
    bm = bmesh.new()
    bm.from_mesh(frame.data)
    bm.verts.ensure_lookup_table()
    steps = opening(bm, clusters(bm))
    if steps is None:
        bm.free()
        raise RuntimeError(f"{frame.name} has no tall opening: nothing to cap")
    front, back, mid = rails(steps)
    xs = [v.co.x for v in bm.verts]
    zs = [v.co.z for v in bm.verts]
    spec = {
        "front": [p.co.copy() for p in front],
        "back": [p.co.copy() for p in back],
        "middle": Vector((sum(xs) / len(xs), 0.0, sum(zs) / len(zs))),
        "rims_split_at_y": mid,
    }
    bm.free()
    return spec


def piece(frame, name, spec):
    """Builds the leaf's piece afresh: one ribbon from rim to rim, hung on the leaf the way the frame is."""
    pairs = rows_of(spec["front"], spec["back"])
    middle = spec["middle"]
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("UVMap")
    rows, first = [], {}
    for k, (f, b) in enumerate(pairs):
        # A row that keeps the last row's point on one side shares its vertex there.
        vf = rows[-1][0] if rows and (rows[-1][0].co - f).length < 1e-9 else bm.verts.new(f)
        vb = rows[-1][1] if rows and (rows[-1][1].co - b).length < 1e-9 else bm.verts.new(b)
        rows.append((vf, vb))
        first.setdefault(vf, k)
        first.setdefault(vb, k)
    mids = along([(f + b) / 2 for f, b in pairs])
    widths = [(b - f).length for f, b in pairs]
    skipped = triangles = 0
    for i in range(len(rows) - 1):
        poly = []
        for v in (rows[i][0], rows[i + 1][0], rows[i + 1][1], rows[i][1]):
            if v not in poly:
                poly.append(v)
        centre = sum((v.co for v in poly), Vector()) / len(poly)
        normal = sum(((a.co - centre).cross(b.co - centre) for a, b in zip(poly, poly[1:] + poly[:1])), Vector())
        if len(poly) < 3 or normal.length < 1e-12:
            skipped += 1  # where the rims' ends cross the gap, a row can fold onto the next
            continue
        if normal.dot(Vector((centre.x - middle.x, 0.0, centre.z - middle.z))) < 0:
            poly.reverse()
        face = bm.faces.new(poly)
        face.smooth = True
        triangles += len(poly) == 3
        for loop in face.loops:
            k = first[loop.vert]
            side = 0.0 if loop.vert == rows[k][0] else widths[k]
            loop[uv].uv = (mids[k] * TEXELS_PER_UNIT, side * TEXELS_PER_UNIT)
    bm.normal_update()
    sharp = 0
    for e in bm.edges:
        e.smooth = len(e.link_faces) == 2 and e.calc_face_angle(math.pi) < math.radians(SMOOTH_DEG)
        sharp += len(e.link_faces) == 2 and not e.smooth
    # Tuck the ribbon straight in behind the rims, against its outward normal: the lips then overlap its sides.
    for v in [v for v in bm.verts if v.link_faces]:
        v.co = v.co - v.normal * TUCK
    loose = [v for v in bm.verts if not v.link_faces]
    bmesh.ops.delete(bm, geom=loose, context="VERTS")
    bm.normal_update()

    old = bpy.data.objects.get(name)
    if old is not None:
        mesh = old.data
        bpy.data.objects.remove(old, do_unlink=True)
        if mesh.users == 0:
            bpy.data.meshes.remove(mesh)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    me.materials.append(bpy.data.materials[MATERIAL])
    obj = bpy.data.objects.new(name, me)
    for collection in frame.users_collection:
        collection.objects.link(obj)
    obj.parent = frame.parent
    obj.matrix_parent_inverse = frame.matrix_parent_inverse.copy()
    obj.location = frame.location.copy()
    obj.rotation_mode = frame.rotation_mode
    obj.rotation_euler = frame.rotation_euler.copy()
    obj.scale = frame.scale.copy()
    w = sorted(widths)
    return {
        "faces": len(me.polygons),
        "rows": len(rows),
        "triangles_where_a_rim_runs_ahead": triangles,
        "folded_rows_skipped": skipped,
        "sharp_turns": sharp,
        "length": round(mids[-1], 4),
        "width_min_median_max": [round(w[0], 4), round(w[len(w) // 2], 4), round(w[-1], 4)],
        "parent": obj.parent.name,
    }


def run(save=False, dry_run=False):
    if Path(bpy.data.filepath).resolve() != SRC.resolve():
        raise RuntimeError(f"open {SRC} first (open now: {bpy.data.filepath})")
    active = getattr(bpy.context, "object", None)
    if active and active.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    out = {}
    for frame_name, name in LEAVES:
        frame = bpy.data.objects[frame_name]
        spec = measure(frame)
        report = {
            "front_rim": [len(spec["front"]), round(along(spec["front"])[-1], 4)],
            "back_rim": [len(spec["back"]), round(along(spec["back"])[-1], 4)],
            "rims_split_at_y": round(spec["rims_split_at_y"], 4),
        }
        if not dry_run:
            report["built"] = piece(frame, name, spec)
        out[name] = report
    if save and not dry_run:
        bpy.ops.wm.save_mainfile()
        out["saved"] = bpy.data.filepath
    return out


if __name__ == "__main__":
    bpy.ops.wm.open_mainfile(filepath=str(SRC))
    print(json.dumps(run(save=True), indent=1, default=str))
