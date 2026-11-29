"""Nine's console, the lever under glass and Nine's cables: The Last Word's models (scifi-arcology-nine, scene 3).

Runs inside Blender 5.2: through the Blender MCP bridge (exec it with REPO set, then build()), or
`blender --background --factory-startup --python tools/blender/build_nine_console.py`.
It rebuilds the scene from nothing (it clears the open file first), then writes the editable source,
design/source/scifi-arcology-nine/nine_console.blend (the procedural parts kept on hidden *Source objects), and in
app/src/main/assets/minigame/:
  nine_console.glb     the console: NineConsole (two baked atlases), Screen, PadL, PadR, Tray, GlowCyan, GlowAmber
  nine_lever.glb       the lever under glass: LeverBase, Lever (pivot on its axle), BeaconDome, BeaconCore, Lamp, CaseLight,
                       Glass, the front Pane and its Shard_00.. (each on its own pivot)
  nine_cable.glb       a link of Nine's cables (CableLink, and CableLinkLit with a band of light) and their head
                       (CableHead); the app strings them along a curve
  stopword.json        what the app reads (StopWordInfo): the files, the nodes it moves, the screen's frame, the pads', the
                       lever's axle and throw, and the gesture boxes
  nine_glyphs.json     a copy of design/source's

Modelled after the story's own clip (scifi-arcology-nine/s3.mp4, 0.0 s to 10.0 s): the wide screen in its chamfered
frame between two fins of glyphs, the desk with its arms, round pads and glyph plates, the eye on the front, the hoses,
the warm light bars, and to the right the pedestal with its red lever, beacon and high-voltage sign under a glass case.
The glyphs come from design/source/scifi-arcology-nine/nine_glyphs.json, traced from the same clip.

Surfaces follow build_a9_tower.py's: every hard edge is bevelled under weighted normals, the detail is procedural Cycles
materials baked into atlases of at most 2048 px (colour darkened by ambient occlusion, roughness and metal packed as glTF
reads them, a tangent-space normal map), and the atlases are filled between their islands. Glowing parts carry flat
emissive materials of their own names, so the app can dim them (nine_glow_cyan, nine_glow_amber,
nine_glow_red on the beacon, nine_glow_lamp on the pedestal's lamp).

Frames: meters, Z up, the player stands at -Y, which glTF's +Y-up export turns into +Z. Each model's pivot is on the floor
under its middle.
"""

import json
import math
import random
from pathlib import Path

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
OUT_DIR = Path(globals().get("OUT_DIR") or REPO / "design" / "source" / "scifi-arcology-nine")
GLYPHS = Path(globals().get("GLYPHS") or OUT_DIR / "nine_glyphs.json")
ASSETS = Path(globals().get("ASSETS") or REPO / "app" / "src" / "main" / "assets" / "minigame")

ATLAS, AUX = 2048, 1024
JPEG_QUALITY = 90
AO_DISTANCE, AO_SAMPLES, AO_FLOOR = 0.10, 64, 0.62
COLOR_SAMPLES = 48

# The screen: its middle, its lean back from upright, and its face.
SCREEN_AT = Vector((0.0, 0.565, 1.165))
SCREEN_LEAN = math.radians(28)
SCREEN_W, SCREEN_H = 1.18, 0.52
SCREEN_CUT = 0.055  # its chamfered corners
DESK_Z0, DESK_RISE = 0.775, 0.20  # the desk's top: z = DESK_Z0 + DESK_RISE * y
SKIRT_Z = 0.605

# The lever: its axle and throw (degrees from its rest toward the player).
AXLE = Vector((0.035, 0.0, 0.742))
LEVER_REST, LEVER_THROW = 8.0, 92.0

rng = random.Random(9)


# --------------------------------------------------------------------------------------------------------------------
# Frames and small geometry


def frame(origin, normal, up=(0.0, 0.0, 1.0)):
    """A face's frame: x right, y up the face, z out of it."""
    z = Vector(normal).normalized()
    y = Vector(up)
    y = (y - z * y.dot(z)).normalized()
    x = y.cross(z)
    m = Matrix((x, y, z)).transposed().to_4x4()
    m.translation = Vector(origin)
    return m


def desk_z(y):
    return DESK_Z0 + DESK_RISE * y


def desk_frame(x, y, lift=0.0):
    n = Vector((0.0, -DESK_RISE, 1.0)).normalized()
    return frame(Vector((x, y, desk_z(y))) + n * lift, n, (0.0, 1.0, 0.0))


def screen_frame(x=0.0, y=0.0, z=0.0):
    n = Vector((0.0, -math.cos(SCREEN_LEAN), math.sin(SCREEN_LEAN)))
    u = Vector((0.0, math.sin(SCREEN_LEAN), math.cos(SCREEN_LEAN)))
    return frame(SCREEN_AT + Vector((1, 0, 0)) * x + u * y + n * z, n, u)


def shift(x=0.0, y=0.0, z=0.0):
    return Matrix.Translation((x, y, z))


def rot(axis, deg):
    return Matrix.Rotation(math.radians(deg), 4, axis)


def octagon(w, h, cut, cuts=(1, 1, 1, 1)):
    """A w x h rectangle with cut corners (bottom left, bottom right, top right, top left)."""
    x, y = w / 2, h / 2
    bl, br, tr, tl = (cut * c for c in cuts)
    return [(-x + bl, -y), (x - br, -y), (x, -y + br), (x, y - tr), (x - tr, y), (-x + tl, y), (-x, y - tl), (-x, -y + bl)]


class Part:
    """Faces gathered from bevelled shells, each tagged with its material and the node it ends up on."""

    def __init__(self, name):
        self.name = name
        self.bm = bmesh.new()
        self.mats, self.nodes = [], []
        self.node = name

    def slot(self, mat):
        if mat not in self.mats:
            self.mats.append(mat)
        return self.mats.index(mat)

    def shell(self, verts, faces, mat, m=None, bevel=0.0, segments=1, smooth_angle=38.0, flip=False):
        bm = bmesh.new()
        vs = [bm.verts.new((m @ Vector(v)) if m is not None else v) for v in verts]
        for f in faces:
            bm.faces.new([vs[i] for i in f])
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
        if bevel > 0:
            edges = [e for e in bm.edges if len(e.link_faces) == 2 and e.calc_face_angle(0.0) > math.radians(24)]
            if edges:
                bmesh.ops.bevel(bm, geom=edges, offset=bevel, offset_type="OFFSET", segments=segments, profile=0.5,
                                affect="EDGES", clamp_overlap=True, loop_slide=True)
        if flip:
            bmesh.ops.reverse_faces(bm, faces=bm.faces[:])
        self.take(bm, mat, smooth_angle)

    def take(self, bm, mat, smooth_angle=38.0):
        slot = self.slot(mat)
        if self.node not in self.nodes:
            self.nodes.append(self.node)
        layer = bm.faces.layers.int.new("node")
        tint = bm.faces.layers.float.new("tint")  # each plate a little lighter or darker than its neighbours
        n, t = self.nodes.index(self.node), rng.random()
        for f in bm.faces:
            f.material_index = slot
            f[layer] = n
            f[tint] = t
            f.smooth = True
        for e in bm.edges:
            e.smooth = not (len(e.link_faces) == 2 and e.calc_face_angle(0.0) > math.radians(smooth_angle))
        me = bpy.data.meshes.new("tmp")
        bm.to_mesh(me)
        bm.free()
        self.bm.from_mesh(me)
        bpy.data.meshes.remove(me)

    # -- solids
    def loft(self, a, b, mat, m=None, bevel=0.004, segments=1, caps=(True, True)):
        n = len(a)
        faces = [[i, (i + 1) % n, n + (i + 1) % n, n + i] for i in range(n)]
        if caps[0]:
            faces.append(list(range(n))[::-1])
        if caps[1]:
            faces.append(list(range(n, 2 * n)))
        self.shell(list(a) + list(b), faces, mat, m, bevel, segments)

    def prism(self, pts, z0, z1, mat, m=None, bevel=0.004, segments=1):
        self.loft([(x, y, z0) for x, y in pts], [(x, y, z1) for x, y in pts], mat, m, bevel, segments)

    def box(self, x0, x1, y0, y1, z0, z1, mat, m=None, bevel=0.004, segments=1):
        self.prism([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], z0, z1, mat, m, bevel, segments)

    def plate(self, m, w, h, t, mat, cut=0.0, bevel=0.0025, z=0.0, cuts=(1, 1, 1, 1), segments=1):
        pts = octagon(w, h, cut, cuts) if cut > 0 else [(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)]
        self.prism(pts, z, z + t, mat, m, bevel, segments)

    def ring(self, m, outer, inner, z0, z1, mat, bevel=0.003, segments=1):
        n = len(outer)
        v = [(x, y, z0) for x, y in outer] + [(x, y, z0) for x, y in inner] + [(x, y, z1) for x, y in outer] + [(x, y, z1) for x, y in inner]
        f = []
        for i in range(n):
            j = (i + 1) % n
            f += [[i, j, 2 * n + j, 2 * n + i], [n + j, n + i, 3 * n + i, 3 * n + j],
                  [2 * n + i, 2 * n + j, 3 * n + j, 3 * n + i], [j, i, n + i, n + j]]
        self.shell(v, f, mat, m, bevel, segments)

    def cyl(self, m, r, h, mat, n=20, r1=None, bevel=0.0015, z=0.0, segments=1, caps=(True, True)):
        r1 = r if r1 is None else r1
        a = [(r * math.cos(2 * math.pi * i / n), r * math.sin(2 * math.pi * i / n), z) for i in range(n)]
        b = [(r1 * math.cos(2 * math.pi * i / n), r1 * math.sin(2 * math.pi * i / n), z + h) for i in range(n)]
        self.loft(a, b, mat, m, bevel, segments, caps)

    def lathe(self, m, profile, mat, n=24, bevel=0.0, smooth_angle=38.0):
        """Turns (radius, z) about local z; a zero radius closes the end."""
        verts, rows = [], []
        for r, z in profile:
            if r < 1e-6:
                rows.append([len(verts)] * n)
                verts.append((0.0, 0.0, z))
            else:
                rows.append(list(range(len(verts), len(verts) + n)))
                verts += [(r * math.cos(2 * math.pi * i / n), r * math.sin(2 * math.pi * i / n), z) for i in range(n)]
        faces = []
        for a, b in zip(rows, rows[1:]):
            for i in range(n):
                j = (i + 1) % n
                q = [a[i], a[j], b[j], b[i]]
                q = [v for k, v in enumerate(q) if v not in q[:k]]
                if len(q) >= 3:
                    faces.append(q)
        self.shell(verts, faces, mat, m, bevel, smooth_angle=smooth_angle)

    def bolt(self, m, r=0.007, mat="steel", z=0.0):
        """A hex bolt on its washer, open underneath: there are over a hundred, each a few millimeters across."""
        self.cyl(m, r * 1.45, r * 0.25, mat, n=10, r1=r * 1.34, bevel=0, z=z, caps=(False, True))
        self.cyl(m, r, r * 0.84, mat, n=6, r1=r * 0.94, bevel=0, z=z + r * 0.25, caps=(False, True))

    def bolts(self, m, spots, r=0.006, mat="steel", z=0.0):
        for x, y in spots:
            self.bolt(m @ shift(x, y) @ rot("Z", rng.uniform(0, 60)), r, mat, z)

    def tube(self, points, r, mat, n=12, steps=10, ridges=0.0):
        """A hose along a Catmull-Rom curve through [points]; [ridges] ribs its radius."""
        p = [Vector(q) for q in points]
        p = [p[0] * 2 - p[1]] + p + [p[-1] * 2 - p[-2]]
        path = []
        for i in range(1, len(p) - 2):
            for s in range(steps):
                t = s / steps
                path.append(0.5 * ((2 * p[i]) + (p[i + 1] - p[i - 1]) * t + (2 * p[i - 1] - 5 * p[i] + 4 * p[i + 1] - p[i + 2]) * t * t
                                   + (3 * p[i] - p[i - 1] - 3 * p[i + 1] + p[i + 2]) * t ** 3))
        path.append(p[-2])
        tangent = (path[1] - path[0]).normalized()
        side = tangent.orthogonal().normalized()
        verts, faces = [], []
        for k, at in enumerate(path):
            t2 = (path[min(k + 1, len(path) - 1)] - path[max(k - 1, 0)]).normalized()
            side = (side - t2 * side.dot(t2)).normalized()
            up = t2.cross(side)
            rr = r * (1.0 + ridges * (1 if k % 2 else -1))
            for i in range(n):
                a = 2 * math.pi * i / n
                verts.append(at + side * (rr * math.cos(a)) + up * (rr * math.sin(a)))
        for k in range(len(path) - 1):
            for i in range(n):
                j = (i + 1) % n
                faces.append([k * n + i, k * n + j, (k + 1) * n + j, (k + 1) * n + i])
        self.shell(verts, faces, mat, None, 0.0, smooth_angle=60)
        return path

    def clamp(self, path, k, r, mat="steel"):
        t = (path[min(k + 1, len(path) - 1)] - path[max(k - 1, 0)]).normalized()
        self.lathe(frame(path[k] - t * 0.012, t, t.orthogonal()), [(r * 1.0, 0), (r * 1.28, 0.001), (r * 1.28, 0.023), (r * 1.0, 0.024)], mat, n=10)

    def louvers(self, m, w, h, n, mat="hull_dark", frame_mat="hull"):
        self.plate(m, w, h, 0.004, "cavity", bevel=0.0, z=-0.001)
        self.ring(m, octagon(w + 0.02, h + 0.02, 0.006), octagon(w, h, 0.004), 0.0, 0.010, frame_mat, bevel=0.0015)
        pitch = h / n
        for i in range(n):
            self.box(-w / 2 + 0.002, w / 2 - 0.002, -pitch * 0.36, pitch * 0.36, 0.0, 0.0035, mat,
                     m @ shift(0, -h / 2 + pitch * (i + 0.5), 0.005) @ rot("X", -32), bevel=0)

    # -- glowing strokes
    def stroke(self, m, pts, width, mat, lift=0.0012, closed=False, caps=True):
        """A flat ribbon along 2D points, mitred, with round ends."""
        pts = [Vector((x, y)) for x, y in pts]
        pts = [p for i, p in enumerate(pts) if i == 0 or (p - pts[i - 1]).length > 1e-6]
        if closed and (pts[0] - pts[-1]).length < 1e-6:
            pts = pts[:-1]
        n = len(pts)
        if n < 2:
            return
        bm = bmesh.new()
        left, right = [], []
        for i, p in enumerate(pts):
            a = pts[i - 1] if (i > 0 or closed) else None
            b = pts[(i + 1) % n] if (i < n - 1 or closed) else None
            d0 = (p - a).normalized() if a is not None else (b - p).normalized()
            d1 = (b - p).normalized() if b is not None else d0
            t = d0 + d1
            t = t.normalized() if t.length > 1e-4 else d0
            nrm = Vector((-t.y, t.x))
            k = width / 2 / max(0.45, nrm.dot(Vector((-d1.y, d1.x))))
            left.append(bm.verts.new(m @ Vector((p.x + nrm.x * k, p.y + nrm.y * k, lift))))
            right.append(bm.verts.new(m @ Vector((p.x - nrm.x * k, p.y - nrm.y * k, lift))))
        for i in range(n if closed else n - 1):
            j = (i + 1) % n
            bm.faces.new([right[i], right[j], left[j], left[i]])
        self.take(bm, mat, 90)
        if caps and not closed:
            for p in (pts[0], pts[-1]):
                self.dot(m, p.x, p.y, width / 2, mat, lift)

    def dot(self, m, x, y, r, mat, lift=0.0012, n=12):
        bm = bmesh.new()
        bm.faces.new([bm.verts.new(m @ Vector((x + r * math.cos(2 * math.pi * i / n), y + r * math.sin(2 * math.pi * i / n), lift))) for i in range(n)])
        self.take(bm, mat, 90)

    def seam(self, m, pts, width=0.003, closed=False):
        """A panel line scored into a face."""
        self.stroke(m, pts, width, "cavity", lift=0.0006, closed=closed, caps=False)

    def stencil(self, m, rows, width, h=0.004):
        """A small printed label: a few short bars, like the clip's fine print."""
        for k in range(rows):
            x = -width / 2
            while x < width / 2 - 0.004:
                w = min(rng.choice((0.004, 0.007, 0.012, 0.018)), width / 2 - x)
                self.stroke(m, [(x, -k * h * 1.9), (x + w, -k * h * 1.9)], h * 0.55, "ink", lift=0.0007, caps=False)
                x += w + 0.004

    def glyph(self, m, g, size, mat="glow_cyan", stroke=0.085, lift=0.0012):
        """A glyph [size] tall (120 units), centred."""
        k = size / 120.0
        for path in g["paths"]:
            pts, closed = path_points(path)
            self.stroke(m, [((x - 50) * k, (60 - y) * k) for x, y in pts], stroke * size, mat, lift, closed)
        for x, y, r in g["dots"]:
            self.dot(m, (x - 50) * k, (60 - y) * k, r * k * 1.1, mat, lift)


def path_points(d):
    """A glyph path's points: M, L (implicit), H, V, Q and Z."""
    out, closed, i, cmd, at, toks = [], False, 0, None, (0.0, 0.0), []
    for t in d.replace(",", " ").split():
        if t[0].isalpha():
            toks.append(t[0])
            if len(t) > 1:
                toks.append(t[1:])
        else:
            toks.append(t)

    def num():
        nonlocal i
        i += 1
        return float(toks[i - 1])

    while i < len(toks):
        if toks[i].isalpha():
            cmd = toks[i]
            i += 1
            if cmd == "Z":
                closed = True
                continue
        if cmd in "ML":
            at = (num(), num())
            out.append(at)
            cmd = "L"
        elif cmd == "H":
            at = (num(), at[1])
            out.append(at)
        elif cmd == "V":
            at = (at[0], num())
            out.append(at)
        elif cmd == "Q":
            c, e = (num(), num()), (num(), num())
            for s in range(1, 9):
                t = s / 8
                out.append(tuple((1 - t) ** 2 * at[k] + 2 * t * (1 - t) * c[k] + t * t * e[k] for k in (0, 1)))
            at = e
    return out, closed


def load_glyphs():
    data = json.loads(GLYPHS.read_text(encoding="utf-8"))
    table = {g["id"]: g for g in data["glyphs"]}
    table["query"] = data["query"]
    return table


# --------------------------------------------------------------------------------------------------------------------
# The console


def arc(cx, cy, rx, ry, a0, a1, n=24):
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * i / n)), cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def mirror(pts):
    return [(-x, y) for x, y in reversed(pts)]


def rivet_row(p, m, x0, x1, y, n, r=0.0035, mat="steel"):
    for i in range(n):
        x = x0 + (x1 - x0) * i / max(1, n - 1)
        p.cyl(m @ shift(x, y), r, r * 0.6, mat, n=8, r1=r * 0.7, bevel=0)


def desk(p, g, glyphs):
    """The desk: a middle, two arms, the glyph plates, the eye, the pads' wells and the light tray. [p] upper atlas."""
    mid = [(-0.298, 0.0), (0.298, 0.0), (0.298, 0.44), (-0.298, 0.44)]
    arm = [(0.302, 0.0), (0.425, -0.135), (0.745, -0.135), (0.935, 0.06), (0.935, 0.44), (0.302, 0.44)]
    for pts in (mid, arm, mirror(arm)):
        p.loft([(x, y, SKIRT_Z) for x, y in pts], [(x, y, desk_z(y) - 0.022) for x, y in pts], "hull", bevel=0.007, segments=2)
        cx, cy = sum(x for x, _ in pts) / len(pts), sum(y for _, y in pts) / len(pts)
        top = [(cx + (x - cx) * 0.985, cy + (y - cy) * 0.975) for x, y in pts]
        p.loft([(x, y, desk_z(y) - 0.019) for x, y in top], [(x, y, desk_z(y)) for x, y in top], "hull_top", bevel=0.006, segments=2)
        under = [(cx + (x - cx) * 0.90, cy + 0.02 + (y - cy) * 0.84) for x, y in pts]
        p.loft([(x, y, SKIRT_Z - 0.055) for x, y in under], [(x, y, SKIRT_Z - 0.004) for x, y in pts], "hull_dark", bevel=0.005)
    for s in (-1, 1):
        # The arm's front: the glyph plate in a frame, rivets and a trim strip.
        f = frame((s * 0.585, -0.135, (SKIRT_Z + desk_z(-0.135) - 0.022) / 2), (0, -1, 0))
        p.ring(f, octagon(0.306, 0.106, 0.016), octagon(0.278, 0.080, 0.010), 0.0, 0.009, "steel", bevel=0.002)
        p.plate(f, 0.282, 0.084, 0.004, "plate", cut=0.010, bevel=0.0)
        p.bolts(f, [(x, y) for x in (-0.143, 0.143) for y in (-0.043, 0.043)], r=0.0035, z=0.009)
        word = ["aru", "tick", "aru", "dash", "oru", "dots", "aru"] if s < 0 else ["aru", "psa", "wyn", "oru", "suu", "query"]
        x = -0.118 if s < 0 else -0.108
        step = 0.0395 if s < 0 else 0.0435
        for w in word:
            at = f @ shift(x, 0.0, 0.0042)
            if w == "dash":
                g.stroke(at, [(-0.013, 0), (0.013, 0)], 0.005, "glow_cyan")
            elif w == "dots":
                g.dot(at, -0.007, 0, 0.0035, "glow_cyan")
                g.dot(at, 0.007, 0, 0.0035, "glow_cyan")
            elif w == "tick":
                g.stroke(at, [(-0.016, -0.009), (0.016, -0.009)], 0.005, "glow_cyan")
                g.dot(at, 0, 0.010, 0.0035, "glow_cyan")
            else:
                g.glyph(at, glyphs[w], 0.052)
            x += step
        # The slanted faces either side of the plate.
        a, b = Vector((0.302 * s, 0.0, 0)), Vector((0.425 * s, -0.135, 0))
        d = (b - a).normalized()
        nrm = Vector((d.y, -d.x, 0)) * (1 if s > 0 else -1)
        f1 = frame((a + b) / 2 + Vector((0, 0, 0.678)), nrm)
        p.plate(f1, 0.130, 0.085, 0.006, "hull_dark", cut=0.014)
        p.plate(f1, 0.086, 0.010, 0.004, "steel", z=0.006, bevel=0.0015)
        p.plate(f1 @ shift(0, -0.024), 0.086, 0.006, 0.003, "cavity", z=0.006, bevel=0)
        a, b = Vector((0.745 * s, -0.135, 0)), Vector((0.935 * s, 0.06, 0))
        d = (b - a).normalized()
        nrm = Vector((d.y, -d.x, 0)) * (1 if s > 0 else -1)
        f2 = frame((a + b) / 2 + Vector((0, 0, 0.685)), nrm)
        p.plate(f2, 0.215, 0.100, 0.007, "hull", cut=0.020)
        p.plate(f2 @ shift(0.0, 0.012), 0.170, 0.046, 0.005, "hull_dark", cut=0.010, z=0.007)
        p.bolts(f2, [(x, -0.034) for x in (-0.085, 0.085)], r=0.004, z=0.007)
        for k in range(5):
            p.plate(f2 @ shift(-0.04 + k * 0.02, 0.012), 0.008, 0.026, 0.003, "steel", z=0.012, bevel=0.001)

        # The pad's well on the desk.
        c = desk_frame(s * 0.615, 0.145)
        p.ring(c, octagon(0.372, 0.302, 0.034), octagon(0.316, 0.246, 0.022), -0.002, 0.014, "hull", bevel=0.004, segments=2)
        p.ring(c, octagon(0.318, 0.248, 0.022), octagon(0.290, 0.222, 0.016), -0.002, 0.008, "steel", bevel=0.002)
        p.plate(c, 0.300, 0.232, 0.002, "cavity", bevel=0, z=-0.001)
        p.bolts(c, [(x, y) for x in (-0.172, 0.172) for y in (-0.105, 0.0, 0.105)], r=0.0045, z=0.012)
        p.seam(c, octagon(0.414, 0.346, 0.050), closed=True)
        for y in (-0.118, 0.118):
            p.seam(c, [(0.207 * s, y), (0.300 * s, y)])
            p.seam(c, [(-0.207 * s, y), (-0.290 * s, y)])
        p.stencil(c @ shift(-0.120, 0.160), 1, 0.070)
        p.stencil(c @ shift(0.110, -0.160), 1, 0.090)
        # Between the pad and the middle: a bank of keys, a slotted block and a small screen.
        k = desk_frame(s * 0.372, 0.155)
        p.plate(k, 0.088, 0.250, 0.008, "hull_dark", cut=0.012)
        for r_ in range(4):
            for q in range(2):
                p.plate(k @ shift(-0.019 + q * 0.038, -0.086 + r_ * 0.034), 0.030, 0.024, 0.008, "key", cut=0.004, z=0.008, bevel=0.002)
        p.plate(k @ shift(0, 0.068), 0.070, 0.050, 0.010, "hull", cut=0.008, z=0.008)
        p.plate(k @ shift(0, 0.068), 0.054, 0.034, 0.002, "cavity", z=0.018, bevel=0)
        for q in range(3):
            g.stroke(k @ shift(0, 0.068, 0.0195), [(-0.020, 0.010 - q * 0.010), (-0.020 + 0.040 * rng.uniform(0.4, 1), 0.010 - q * 0.010)], 0.0032, "glow_cyan", lift=0.001)
        # The outer block: two little glyph screens and a latch.
        b2 = desk_frame(s * 0.868, 0.235)
        p.plate(b2, 0.098, 0.240, 0.026, "hull", cut=0.016, bevel=0.004, segments=2)
        for q, gid in enumerate(("han", "wyn") if s > 0 else ("lom", "tir")):
            e = b2 @ shift(0, 0.062 - q * 0.060, 0.026)
            p.ring(e, octagon(0.076, 0.050, 0.006), octagon(0.062, 0.036, 0.004), 0, 0.005, "steel", bevel=0.0012)
            p.plate(e, 0.064, 0.038, 0.001, "cavity", bevel=0)
            g.glyph(e @ shift(-0.013, 0, 0.001), glyphs[gid], 0.024)
            g.stroke(e @ shift(0.012, 0, 0.001), [(-0.006, 0.006), (0.010, 0.006)], 0.003, "glow_cyan")
            g.stroke(e @ shift(0.012, 0, 0.001), [(-0.006, -0.006), (0.004, -0.006)], 0.003, "glow_cyan")
        p.plate(b2 @ shift(0, -0.078), 0.060, 0.034, 0.012, "steel", cut=0.006, z=0.026)
        p.cyl(b2 @ shift(0, -0.078) @ rot("Z", 30), 0.011, 0.010, "hull_dark", n=6, z=0.038)
        # A bevelled armrest along the arm's front edge.
        p.prism([(-0.160, -0.018), (0.160, -0.018), (0.146, 0.018), (-0.146, 0.018)], 0.0, 0.012, "hull_dark", desk_frame(s * 0.585, -0.070), bevel=0.004, segments=2)

    # The middle: the light tray, its frame and steps, and the eye on the front.
    t = desk_frame(0, 0.245)
    p.ring(t, octagon(0.512, 0.176, 0.030), octagon(0.452, 0.126, 0.018), -0.002, 0.020, "steel", bevel=0.004, segments=2)
    p.ring(t, octagon(0.454, 0.128, 0.018), octagon(0.424, 0.100, 0.012), -0.002, 0.011, "hull_dark", bevel=0.002)
    p.plate(t, 0.44, 0.116, 0.002, "cavity", bevel=0)
    for s in (-1, 1):
        for q in range(3):
            p.box(-0.006, 0.006, -0.048, 0.048, 0.0, 0.010, "steel", t @ shift(s * (0.150 + q * 0.022), 0), bevel=0.0015)
    p.prism([(-0.235, -0.060), (0.235, -0.060), (0.200, 0.038), (-0.200, 0.038)], 0.0, 0.016, "hull", desk_frame(0, 0.085), bevel=0.005, segments=2)
    rivet_row(p, desk_frame(0, 0.085, 0.016), -0.19, 0.19, -0.044, 9)
    d0 = desk_frame(0, 0.2)
    for s in (-1, 1):
        p.seam(d0, [(s * 0.275, -0.19), (s * 0.275, 0.20)])
        p.seam(d0, [(s * 0.275, -0.030), (s * 0.245, -0.055)])
        p.bolts(d0, [(s * 0.288, y) for y in (-0.15, 0.02, 0.17)], r=0.0045)
        p.stencil(d0 @ shift(s * 0.205, -0.050), 2, 0.060)
    p.seam(d0, [(-0.275, 0.175), (0.275, 0.175)])
    f = frame((0, 0.0, 0.678), (0, -1, 0))
    p.prism([(-0.270, -0.052), (0.270, -0.052), (0.270, 0.052), (-0.270, 0.052)], 0.0, 0.008, "hull_dark", f, bevel=0.003)
    p.prism([(-0.168, 0.060), (-0.205, 0.0), (-0.130, -0.100), (-0.070, -0.232), (0.070, -0.232), (0.130, -0.100), (0.205, 0.0), (0.168, 0.060)],
            -0.06, 0.024, "hull", f, bevel=0.006, segments=2)
    p.prism([(-0.140, 0.046), (-0.170, 0.0), (-0.108, -0.092), (-0.052, -0.205), (0.052, -0.205), (0.108, -0.092), (0.170, 0.0), (0.140, 0.046)],
            0.024, 0.030, "plate", f, bevel=0.002)
    e = f @ shift(0, -0.004, 0.030)
    lid = arc(0, -0.055, 0.112, 0.110, 150, 30, 20)
    low = arc(0, 0.055, 0.112, 0.110, 210, 330, 20)
    g.stroke(e, lid, 0.0048, "glow_cyan")
    g.stroke(e, low, 0.0048, "glow_cyan")
    g.stroke(e, arc(0, 0, 0.034, 0.034, 0, 360, 36), 0.0055, "glow_cyan", closed=True)
    g.stroke(e, arc(0, 0, 0.024, 0.024, 0, 360, 30), 0.0025, "glow_cyan", closed=True)
    g.dot(e, 0, 0, 0.0125, "glow_cyan", n=20)
    for s in (-1, 1):
        g.stroke(e, [(s * 0.098, 0.0), (s * 0.160, 0.010)], 0.003, "glow_cyan")
        g.stroke(f @ shift(0, 0, 0.008), [(s * 0.208, 0.010), (s * 0.262, 0.016)], 0.003, "glow_cyan", lift=0.001)
        g.stroke(f @ shift(0, 0, 0.008), [(s * 0.212, -0.012), (s * 0.262, -0.026)], 0.0024, "glow_cyan", lift=0.001)
        g.dot(f @ shift(0, 0, 0.008), s * 0.238, 0.0135, 0.0045, "glow_cyan", lift=0.001)
    g.stroke(e, [(0, 0.040), (0, 0.052)], 0.003, "glow_cyan")
    g.stroke(e, [(0, -0.040), (0, -0.150)], 0.0026, "glow_cyan")
    for q in range(3):
        g.stroke(e, [(-0.012 + 0.012 * q, -0.168), (-0.012 + 0.012 * q, -0.176)], 0.003, "glow_cyan")


def screen_housing(p, g, glyphs):
    """The screen's frame, its fins of glyphs and the block behind it."""
    m = screen_frame()
    outer = octagon(SCREEN_W + 0.190, SCREEN_H + 0.150, 0.105)
    middle = octagon(SCREEN_W + 0.070, SCREEN_H + 0.062, 0.075)
    inner = octagon(SCREEN_W, SCREEN_H, SCREEN_CUT)
    p.ring(m, outer, middle, -0.070, 0.046, "hull", bevel=0.008, segments=2)
    p.ring(m, middle, inner, -0.030, 0.020, "hull_dark", bevel=0.004, segments=2)
    p.plate(m, SCREEN_W + 0.02, SCREEN_H + 0.02, 0.004, "cavity", cut=SCREEN_CUT, bevel=0, z=-0.012)
    p.loft([(x * 0.74, y * 0.80 - 0.02, -0.210) for x, y in outer], [(x * 0.985, y * 0.985, -0.066) for x, y in outer], "hull_dark", m, bevel=0.010, segments=2)
    p.plate(m @ shift(0, 0, -0.216), 0.72, 0.34, 0.012, "hull", cut=0.05)
    p.louvers(m @ shift(0, 0.02, -0.216) @ rot("Y", 180), 0.44, 0.16, 7)
    # Raised plates along the frame, its light slits, bolts and seams.
    top = m @ shift(0, SCREEN_H / 2 + 0.053, 0.046)
    for x, w in ((-0.42, 0.26), (0.0, 0.40), (0.42, 0.26)):
        p.plate(top @ shift(x, 0), w, 0.030, 0.008, "hull_top", cut=0.008, bevel=0.002)
        g.stroke(top @ shift(x, -0.004, 0.0085), [(-w / 2 + 0.030, 0), (w / 2 - 0.030, 0)], 0.0045, "glow_cyan")
    bottom = m @ shift(0, -SCREEN_H / 2 - 0.053, 0.046)
    for x, w in ((-0.44, 0.24), (0.44, 0.24)):
        p.plate(bottom @ shift(x, 0), w, 0.030, 0.007, "hull_top", cut=0.008, bevel=0.002)
        rivet_row(p, bottom @ shift(x, 0, 0.007), -w / 2 + 0.02, w / 2 - 0.02, 0, 5)
    p.prism([(-0.200, -0.020), (0.200, -0.020), (0.170, 0.022), (-0.170, 0.022)], 0.0, 0.016, "steel", bottom, bevel=0.003)
    g.stroke(bottom @ shift(0, 0, 0.0165), [(-0.120, 0), (0.120, 0)], 0.005, "glow_cyan")
    ring_face = m @ shift(0, 0, 0.046)
    for x in (-0.555, -0.235, 0.235, 0.555):
        for s in (-1, 1):
            p.seam(ring_face, [(x, (SCREEN_H / 2 + 0.032) * s), (x, (SCREEN_H / 2 + 0.066) * s)])
    for s in (-1, 1):
        p.seam(ring_face, [(s * (SCREEN_W / 2 + 0.036), 0), (s * (SCREEN_W / 2 + 0.086), 0)])
        p.stencil(ring_face @ shift(s * 0.52, -SCREEN_H / 2 - 0.072), 1, 0.060)
    for s in (-1, 1):
        side = m @ shift(s * (SCREEN_W / 2 + 0.065), 0, 0.046)
        for y in (-0.13, 0.13):
            p.plate(side @ shift(0, y), 0.028, 0.180, 0.007, "hull_top", cut=0.008, bevel=0.002)
        p.bolts(m, [(s * (SCREEN_W / 2 + 0.030), y) for y in (-0.20, 0.20)], r=0.005, z=0.020)
        for yy in (-1, 1):
            p.bolts(m, [(s * (SCREEN_W / 2 + 0.018), yy * (SCREEN_H / 2 + 0.050))], r=0.006, z=0.044)
        # The fin: a slab leaning out to the desk, its glyphs down a set-in strip.
        fin = [(0.678, -0.365), (0.930, -0.372), (0.905, -0.205), (0.800, 0.270), (0.745, 0.318), (0.678, 0.318)]
        fin = fin if s > 0 else mirror(fin)
        p.prism(fin, -0.120, 0.036, "hull", m, bevel=0.008, segments=2)
        back = [(x + (0.028 if x * s > 0.7 else 0) * s, y - 0.03) for x, y in fin]
        p.prism(back, -0.200, -0.124, "hull_dark", m, bevel=0.006)
        strip = [(0.712, -0.205), (0.872, -0.205), (0.782, 0.252), (0.712, 0.252)]
        edge = [(0.700, -0.217), (0.889, -0.217), (0.794, 0.264), (0.700, 0.264)]
        strip, edge = (strip, edge) if s > 0 else (mirror(strip), mirror(edge))
        p.prism(strip, 0.036, 0.041, "plate", m, bevel=0.0015)
        p.ring(m, edge, strip, 0.036, 0.046, "steel", bevel=0.002)
        col = ["lom", "han", "fen", "aru", "psa"] if s > 0 else ["tir", "oru", "wyn", "lom", "qel"]
        for k, gid in enumerate(col):
            y = 0.200 - k * 0.088
            xmid = (0.712 + (0.782 + (0.872 - 0.782) * (0.252 - y) / 0.457)) / 2
            g.glyph(m @ shift(s * xmid, y, 0.0412), glyphs[gid], 0.066)
        p.seam(m @ shift(0, 0, 0.036), [(s * 0.682, -0.236), (s * 0.900, -0.236)])
        p.stencil(m @ shift(s * 0.845, -0.345, 0.036), 1, 0.060)
        v = m @ shift(s * 0.800, -0.292, 0.036)
        p.louvers(v, 0.070, 0.052, 4)
        p.bolts(m, [(s * 0.700, -0.336), (s * 0.890, -0.336), (s * 0.712, 0.292)], r=0.005, z=0.036)


def neck(p, g):
    """What carries the screen: a stepped block from the desk up, seen between the desk and the frame."""

    def pts(w, y0, y1):
        return [(-w, y0), (w, y0), (w, y1), (-w, y1)]

    p.loft([(x, y, 0.70) for x, y in pts(0.90, 0.415, 0.80)], [(x, y, 0.965) for x, y in pts(0.80, 0.470, 0.83)], "hull", bevel=0.008, segments=2)
    p.loft([(x, y, 0.06) for x, y in pts(0.80, 0.58, 0.80)], [(x, y, 0.71) for x, y in pts(0.80, 0.50, 0.80)], "hull_dark", bevel=0.008)
    f = frame((0, 0.442, 0.895), (0, -1, 0.22))
    for x in (-0.62, -0.36, 0.36, 0.62):
        p.plate(f @ shift(x, 0), 0.220, 0.052, 0.008, "hull_top", cut=0.012)
        rivet_row(p, f @ shift(x, 0, 0.008), -0.09, 0.09, 0.0, 4)
    p.plate(f, 0.40, 0.060, 0.010, "hull_dark", cut=0.014)
    for k in range(13):
        w = 0.010 if k % 3 else 0.022
        g.stroke(f @ shift(-0.15 + k * 0.025, 0.004, 0.0105), [(-w / 2, 0), (w / 2, 0)], 0.004, "glow_cyan", caps=False)
    g.dot(f @ shift(0, 0.004, 0.0107), 0, 0, 0.008, "glow_cyan", n=16)
    # The back.
    b = frame((0, 0.80, 0.42), (0, 1, 0))
    p.plate(b, 1.40, 0.60, 0.012, "hull", cut=0.06)
    for x in (-0.42, 0.42):
        p.louvers(b @ shift(x, 0.06, 0.012), 0.36, 0.26, 9)
    p.plate(b @ shift(0, 0.05, 0.012), 0.34, 0.38, 0.010, "hull_dark", cut=0.03)
    p.bolts(b, [(x, y) for x in (-0.66, -0.2, 0.2, 0.66) for y in (-0.26, 0.26)], r=0.007, z=0.012)


def base(p, g, glyphs):
    """The plinth, the middle's door and pillars, the side cabinets with their vents and light bars, the wings."""
    plinth = [(-0.94, -0.03), (0.94, -0.03), (1.03, 0.07), (1.03, 0.74), (0.96, 0.83), (-0.96, 0.83), (-1.03, 0.74), (-1.03, 0.07)]
    p.prism(plinth, 0.0, 0.034, "hull_dark", bevel=0.008, segments=2)
    p.prism([(x * 0.972, 0.40 + (y - 0.40) * 0.955) for x, y in plinth], 0.034, 0.064, "hull", bevel=0.007, segments=2)
    rivet_row(p, frame((0, -0.03, 0.017), (0, -1, 0)), -0.88, 0.88, 0, 23, r=0.005)

    # The middle.
    p.box(-0.335, 0.335, 0.14, 0.70, 0.064, SKIRT_Z, "hull_dark", bevel=0.006)
    f = frame((0, 0.14, 0.0), (0, -1, 0))
    for s in (-1, 1):
        p.prism([(s * 0.180, 0.070), (s * 0.292, 0.070), (s * 0.292, 0.600), (s * 0.180, 0.600)][::s], 0.0, 0.055, "hull", f, bevel=0.007, segments=2)
        pil = f @ shift(s * 0.236, 0, 0.055)
        p.louvers(pil @ shift(0, 0.300), 0.056, 0.270, 13, mat="hull_dark")
        p.plate(pil @ shift(0, 0.495), 0.076, 0.030, 0.006, "steel", cut=0.006)
        p.plate(pil @ shift(0, 0.105), 0.086, 0.044, 0.010, "hull_top", cut=0.010)
        p.bolts(pil, [(x, y) for x in (-0.046, 0.046) for y in (0.085, 0.470, 0.520)], r=0.0042)
        g.plate(pil @ shift(0, 0.558), 0.074, 0.013, 0.004, "glow_amber", bevel=0.001)
        p.ring(pil @ shift(0, 0.558), octagon(0.092, 0.030, 0.006), octagon(0.076, 0.015, 0.002), 0, 0.008, "steel", bevel=0.0015)
    door = f @ shift(0, 0.275)
    p.plate(door, 0.318, 0.390, 0.018, "hull", cut=0.030, bevel=0.005, segments=2)
    p.ring(door, octagon(0.292, 0.364, 0.026), octagon(0.268, 0.340, 0.022), 0.018, 0.024, "steel", bevel=0.002)
    d = door @ shift(0, -0.060, 0.018)
    p.ring(d, octagon(0.222, 0.094, 0.016), octagon(0.196, 0.068, 0.010), 0, 0.010, "steel", bevel=0.002)
    p.plate(d, 0.20, 0.072, 0.002, "cavity", bevel=0)
    g.stroke(d @ shift(0, -0.010, 0.002), [(-0.070, 0), (0.070, 0)], 0.008, "glow_cyan")
    for x in (-0.085, 0.085):
        g.dot(d @ shift(0, -0.010, 0.002), x, 0, 0.004, "glow_cyan")
    for k in range(5):
        g.stroke(d @ shift(-0.052 + k * 0.026, 0.014, 0.002), [(-0.008, 0), (0.008, 0)], 0.004, "glow_cyan", caps=False)
    p.louvers(door @ shift(0, -0.142, 0.018), 0.200, 0.044, 4)
    p.bolts(door, [(x, y) for x in (-0.138, 0.138) for y in (-0.172, 0.172)], r=0.005, z=0.018)

    for s in (-1, 1):
        cab = [(0.345, 0.075), (0.800, 0.075), (0.880, 0.160), (0.880, 0.70), (0.345, 0.70)]
        cab = cab if s > 0 else mirror(cab)
        p.prism(cab, 0.064, SKIRT_Z - 0.052, "hull_dark", bevel=0.008, segments=2)
        f = frame((s * 0.572, 0.075, 0.0), (0, -1, 0))
        # Panels on the cabinet's front: a tall riveted one, a vented one, a light bar over each.
        a, b = f @ shift(-s * 0.112, 0.310), f @ shift(s * 0.108, 0.310)
        p.plate(a, 0.212, 0.430, 0.014, "hull", cut=0.022, bevel=0.005, segments=2)
        p.plate(a @ shift(0, 0.060), 0.164, 0.250, 0.008, "hull_dark", cut=0.018, z=0.014, bevel=0.003)
        p.bolts(a, [(x, y) for x in (-0.090, 0.090) for y in (-0.195, -0.095, 0.195)], r=0.0048, z=0.014)
        p.seam(a @ shift(0, 0, 0.014), [(-0.098, -0.080), (0.098, -0.080)])
        p.stencil(a @ shift(-0.03, 0.190, 0.014), 2, 0.080)
        p.stencil(b @ shift(0.02, 0.098, 0.014), 1, 0.070)
        p.plate(a @ shift(0, -0.148), 0.130, 0.060, 0.010, "steel", cut=0.012, z=0.014, bevel=0.003)
        p.plate(b, 0.206, 0.430, 0.014, "hull", cut=0.022, bevel=0.005, segments=2)
        p.louvers(b @ shift(0, -0.062, 0.014), 0.140, 0.150, 7)
        p.plate(b @ shift(0, 0.078), 0.160, 0.034, 0.006, "hull_dark", cut=0.008, z=0.014)
        bar = b @ shift(0, 0.148, 0.014)
        p.ring(bar, octagon(0.152, 0.044, 0.008), octagon(0.128, 0.022, 0.003), 0, 0.010, "steel", bevel=0.002)
        g.plate(bar, 0.126, 0.020, 0.004, "glow_amber", bevel=0.001)
        p.bolts(b, [(x, y) for x in (-0.086, 0.086) for y in (-0.195, 0.195)], r=0.0048, z=0.014)
        # The corner's slanted face and the wing beside it, with its column of light or of glyphs.
        c = frame((s * 0.840, 0.1175, 0.30), (s * 0.728, -0.685, 0))
        p.plate(c, 0.092, 0.440, 0.010, "hull", cut=0.016)
        wing = [(0.868, 0.215), (0.955, 0.215), (1.005, 0.290), (1.005, 0.640), (0.868, 0.640)]
        wing = wing if s > 0 else mirror(wing)
        p.loft([(x, y, 0.064) for x, y in wing], [(x - s * 0.022 if abs(x) > 0.93 else x, y + 0.02, 0.700) for x, y in wing], "hull", bevel=0.008, segments=2)
        w = frame((s * 0.912, 0.222, 0.40), (0, -1, 0.02))
        p.plate(w, 0.066, 0.420, 0.006, "plate", cut=0.010)
        if s < 0:
            for k in range(6):
                g.plate(w @ shift(0, 0.150 - k * 0.030, 0.006), 0.042, 0.013, 0.003, "glow_cyan", bevel=0.001)
        else:
            for k, gid in enumerate(("aru", "han", "vesh", "fen")):
                g.glyph(w @ shift(0, 0.150 - k * 0.072, 0.0062), glyphs[gid], 0.050)
        p.bolts(w, [(0, -0.185)], r=0.005, z=0.006)
        o = frame((s * 1.000, 0.465, 0.38), (s, 0, 0.035))
        p.plate(o, 0.300, 0.480, 0.010, "hull_dark", cut=0.030)
        p.louvers(o @ shift(0, -0.09, 0.010), 0.200, 0.130, 6)
        p.bolts(o, [(x, y) for x in (-0.125, 0.125) for y in (-0.215, 0.215)], r=0.006, z=0.010)
        # Hoses: from under the arm down to the floor and back into the plinth.
        for k in range(3):
            x = s * (0.372 + k * 0.044)
            r = (0.017, 0.021, 0.015)[k]
            path = p.tube([(x, 0.055, 0.600), (x + s * 0.004, -0.010 - k * 0.012, 0.500), (x + s * 0.030, -0.045 - k * 0.016, 0.330),
                           (x + s * 0.070, -0.075 - k * 0.020, 0.150), (x + s * 0.150, -0.085 - k * 0.026, 0.045 + r * 0.3),
                           (x + s * 0.290, -0.076 - k * 0.030, r + 0.002), (s * (0.960 + k * 0.045), -0.060 - k * 0.030, r),
                           (s * (1.100 + k * 0.040), 0.090 - k * 0.020, r), (s * (1.105 + k * 0.030), 0.260, r), (s * 1.000, 0.370 + k * 0.05, r + 0.004)], r, "rubber", n=9, steps=6)
            for q in (2, 8, 15):
                p.clamp(path, q, r)


def build_console_parts():
    glyphs = load_glyphs()
    upper, lower, glow = Part("upper"), Part("lower"), Part("glow")
    desk(upper, glow, glyphs)
    screen_housing(upper, glow, glyphs)
    neck(lower, glow)
    base(lower, glow, glyphs)
    return upper, lower, glow


# --------------------------------------------------------------------------------------------------------------------
# The lever under glass

CASE = [(-0.215, 0.664), (0.215, 0.664), (0.215, 0.985), (0.125, 1.112), (-0.165, 1.112), (-0.215, 1.062)]  # (x, z), front on
CASE_Y0, CASE_Y1 = -0.225, 0.215


def lever_parts():
    p, g = Part("LeverBase"), Part("leverglow")
    # The pedestal.
    p.prism([(-0.27, -0.275), (0.27, -0.275), (0.285, -0.25), (0.285, 0.26), (0.26, 0.285), (-0.26, 0.285), (-0.285, 0.26), (-0.285, -0.25)], 0.0, 0.046, "hull_dark", bevel=0.007, segments=2)
    p.box(-0.245, 0.245, -0.245, 0.250, 0.046, 0.600, "hull", bevel=0.010, segments=2)
    p.prism([(-0.250, -0.270), (0.250, -0.270), (0.272, -0.248), (0.272, 0.252), (0.252, 0.272), (-0.252, 0.272), (-0.272, 0.252), (-0.272, -0.248)], 0.588, 0.650, "hull_top", bevel=0.009, segments=2)
    p.box(-0.236, 0.236, -0.240, 0.236, 0.648, 0.660, "steel", bevel=0.004)
    f = frame((0, -0.245, 0.0), (0, -1, 0))
    mid = f @ shift(-0.020, 0.330)
    p.plate(mid, 0.270, 0.430, 0.014, "hull_top", cut=0.022, bevel=0.005, segments=2)
    p.ring(mid, octagon(0.250, 0.410, 0.020), octagon(0.236, 0.396, 0.016), 0.014, 0.018, "steel", bevel=0.0015)
    p.bolts(mid, [(x, y) for x in (-0.108, 0.108) for y in (-0.180, 0.180)], r=0.0055, z=0.014)
    # The high-voltage sign: a black-edged yellow triangle with a bolt of lightning.
    sign = mid @ shift(0, 0.085, 0.014)

    def tri(r):
        return [(r * math.cos(math.radians(a)), r * math.sin(math.radians(a))) for a in (210, 330, 90)]

    p.prism(tri(0.083), 0.0, 0.004, "black", sign, bevel=0.002, segments=2)
    p.prism(tri(0.066), 0.004, 0.0055, "yellow", sign, bevel=0.0006)
    zig = [(0.006, 0.036), (-0.017, -0.002), (-0.003, -0.002), (-0.011, -0.030), (0.016, 0.008), (0.002, 0.008), (0.014, 0.036)]
    p.prism(zig, 0.0055, 0.0068, "black", sign @ shift(0, -0.004), bevel=0)
    p.louvers(mid @ shift(0, -0.105, 0.014), 0.170, 0.110, 6)
    p.seam(mid @ shift(0, 0, 0.014), [(-0.116, -0.030), (0.116, -0.030)])
    p.stencil(mid @ shift(0, -0.012, 0.014), 1, 0.090)
    p.stencil(mid @ shift(-0.05, 0.182, 0.014), 2, 0.070)
    right = f @ shift(0.180, 0.330)
    p.plate(right, 0.096, 0.430, 0.012, "hull", cut=0.016, bevel=0.004, segments=2)
    lamp = right @ shift(0, 0.130, 0.012)
    p.ring(lamp, octagon(0.074, 0.074, 0.012), octagon(0.048, 0.048, 0.006), 0, 0.018, "steel", bevel=0.003)
    p.plate(lamp, 0.052, 0.052, 0.003, "cavity", bevel=0)
    p.plate(right @ shift(0, 0.028), 0.060, 0.060, 0.010, "hull_dark", cut=0.010, z=0.012)
    p.cyl(right @ shift(0, 0.028), 0.018, 0.014, "steel", z=0.022, n=20)
    p.plate(right @ shift(0, 0.028) @ rot("Z", 35), 0.006, 0.030, 0.004, "black", z=0.036, bevel=0.001)
    p.plate(right @ shift(0, -0.100), 0.064, 0.130, 0.006, "hull_dark", cut=0.010, z=0.012)
    p.bolts(right, [(x, y) for x in (-0.036, 0.036) for y in (-0.195, 0.195)], r=0.0045, z=0.012)
    left = f @ shift(-0.200, 0.330)
    p.plate(left, 0.066, 0.430, 0.010, "hull", cut=0.014, bevel=0.004)
    for k in range(3):
        p.plate(left @ shift(0, 0.120 - k * 0.056), 0.034, 0.030, 0.012, "hull_dark", cut=0.005, z=0.010)
    p.bolts(left, [(0, -0.190), (0, 0.190)], r=0.0045, z=0.010)
    for s in (-1, 1):
        side = frame((s * 0.245, 0, 0.330), (s, 0, 0))
        p.plate(side, 0.400, 0.430, 0.012, "hull_top", cut=0.030, bevel=0.005, segments=2)
        p.plate(side @ shift(0, 0.06), 0.300, 0.200, 0.008, "hull_dark", cut=0.024, z=0.012)
        p.louvers(side @ shift(0, -0.125, 0.012), 0.220, 0.090, 5)
        p.bolts(side, [(x, y) for x in (-0.170, 0.170) for y in (-0.185, 0.185)], r=0.006, z=0.012)
        path = p.tube([(s * 0.20, 0.23, 0.50), (s * 0.26, 0.30, 0.40), (s * 0.30, 0.31, 0.20), (s * 0.335, 0.24, 0.045), (s * 0.340, 0.14, 0.018), (s * 0.270, 0.06, 0.024)], 0.016, "rubber", n=9, steps=6)
        p.clamp(path, 3, 0.016)
        p.clamp(path, 15, 0.016)
    back = frame((0, 0.250, 0.330), (0, 1, 0))
    p.plate(back, 0.40, 0.44, 0.012, "hull_dark", cut=0.03)
    p.louvers(back @ shift(0, 0, 0.012), 0.26, 0.22, 8)

    # The case's frame: bars along every edge, corner lugs, hinges and latches.
    bar = 0.0105

    def rail(a, b, w=bar, mat="case"):
        a, b = Vector(a), Vector(b)
        d = b - a
        m = frame(a, d, Vector((0, 1, 0)) if abs(d.normalized().y) < 0.9 else Vector((0, 0, 1)))
        p.prism([(-w, -w), (w, -w), (w, w), (-w, w)], -w * 0.8, d.length + w * 0.8, mat, m, bevel=0.003, segments=2)

    for y in (CASE_Y0, CASE_Y1):
        for (x0, z0), (x1, z1) in zip(CASE, CASE[1:] + CASE[:1]):
            rail((x0, y, z0), (x1, y, z1))
    for x, z in CASE:
        rail((x, CASE_Y0, z), (x, CASE_Y1, z), w=bar * 0.9)
    ff = frame((0, CASE_Y0 - bar, 0), (0, -1, 0))
    for x in (-0.150, 0.105):
        h = ff @ shift(x, 1.098)
        p.plate(h, 0.048, 0.044, 0.012, "steel", cut=0.010, bevel=0.003)
        p.cyl(h @ shift(0, 0.004, 0.012), 0.015, 0.010, "steel", n=20, bevel=0.002)
        p.cyl(h @ shift(0, 0.004, 0.022), 0.008, 0.004, "hull_dark", n=6)
    for x in (-0.165, 0.165):
        h = ff @ shift(x, 0.682)
        p.plate(h, 0.044, 0.074, 0.014, "steel", cut=0.016, bevel=0.004, segments=2)
        p.cyl(h @ shift(0, 0.016, 0.014), 0.015, 0.012, "hull_dark", n=20, bevel=0.002)
        p.cyl(h @ shift(0, 0.016, 0.026), 0.007, 0.004, "steel", n=6)
    p.plate(ff @ shift(0, 0.684), 0.200, 0.018, 0.008, "steel", bevel=0.002)
    g.node = "CaseLight"
    g.plate(ff @ shift(0.02, 0.684, 0.008), 0.120, 0.006, 0.002, "glow_warm", bevel=0)
    top = frame((-0.020, 0.0, 1.100), (0, 0, -1), (0, 1, 0))
    p.plate(top, 0.200, 0.050, 0.010, "hull_dark", cut=0.008)
    g.plate(top @ shift(0, 0, 0.010), 0.180, 0.026, 0.004, "glow_warm", bevel=0.001)

    # Inside: the deck plate, the lever's mechanism, the beacon and a few hoses.
    d = shift(AXLE.x, AXLE.y, 0.660)
    p.prism(octagon(0.285, 0.300, 0.026), 0.0, 0.008, "steel", d, bevel=0.002)
    p.bolts(d, [(x, y) for x in (-0.125, 0.125) for y in (-0.130, 0.0, 0.130)], r=0.006, z=0.008)
    side = [(-0.112, 0.008), (0.100, 0.008), (0.094, 0.060), (0.058, 0.122), (0.020, 0.136), (-0.030, 0.132), (-0.066, 0.102), (-0.110, 0.052)]  # (y, z)
    for s in (-1, 1):
        x0, x1 = (0.020, 0.066) if s > 0 else (-0.066, -0.020)
        p.loft([(x0, y, z) for y, z in side], [(x1, y, z) for y, z in side], "redpaint", d, bevel=0.006, segments=2)
        p.loft([(s * 0.0665, y * 0.72, 0.016 + z * 0.60) for y, z in side][::s], [(s * 0.0705, y * 0.70, 0.016 + z * 0.58) for y, z in side][::s], "redpaint", d, bevel=0.001)
        p.cyl(d @ shift(s * 0.066, 0, AXLE.z - 0.660) @ rot("Y", 90 * s), 0.022, 0.012, "steel", n=24, bevel=0.003)
        p.cyl(d @ shift(s * 0.078, 0, AXLE.z - 0.660) @ rot("Y", 90 * s), 0.010, 0.006, "hull_dark", n=6)
        br = [(-0.090, 0.0), (-0.030, 0.0), (0.006, 0.122), (-0.022, 0.136), (-0.052, 0.126)]
        p.loft([(s * 0.094, y, z) for y, z in br][::s], [(s * 0.112, y, z) for y, z in br][::s], "case", d, bevel=0.004, segments=2)
        for z in (0.028, 0.070, 0.112):
            p.cyl(d @ shift(s * 0.112, -0.056 + z * 0.36, z) @ rot("Y", 90 * s), 0.006, 0.004, "steel", n=12)
        p.box(-0.012, 0.012, -0.075, 0.020, 0.0, 0.016, "case", d @ shift(s * 0.112, -0.02, 0.006), bevel=0.003)
    p.box(-0.020, 0.020, -0.104, 0.090, 0.008, 0.040, "cavity", d, bevel=0)
    p.box(-0.060, 0.060, -0.128, -0.108, 0.008, 0.036, "steel", d, bevel=0.004, segments=2)
    p.box(-0.052, 0.052, -0.114, -0.100, 0.052, 0.062, "redpaint", d, bevel=0.002)
    b = shift(-0.115, 0.105, 0.660)
    p.cyl(b, 0.064, 0.016, "hull_dark", n=32, bevel=0.003)
    p.lathe(b, [(0.060, 0.016), (0.060, 0.026), (0.056, 0.030), (0.050, 0.030)], "steel", n=32)
    for pts in ([(-0.19, -0.14, 0.664), (-0.16, -0.10, 0.700), (-0.13, -0.04, 0.690), (-0.10, 0.02, 0.672), (-0.06, 0.06, 0.668)],
                [(0.17, 0.17, 0.664), (0.19, 0.12, 0.720), (0.18, 0.05, 0.730), (0.15, 0.02, 0.690), (0.13, 0.0, 0.672)]):
        p.tube(pts, 0.008, "rubber", n=8, steps=5)
    p.box(-0.03, 0.03, -0.02, 0.02, 0.0, 0.030, "hull", shift(0.16, 0.185, 0.660), bevel=0.004)

    # The lever itself, upright; its node pivots on the axle.
    p.node = "Lever"
    l = shift(AXLE.x, AXLE.y, AXLE.z)
    p.cyl(l @ shift(-0.019, 0, 0) @ rot("Y", 90), 0.026, 0.038, "redpaint", n=28, bevel=0.003)
    p.loft([(x, y, 0.0) for x, y in ((-0.016, -0.020), (0.016, -0.020), (0.016, 0.020), (-0.016, 0.020))],
           [(x, y, 0.205) for x, y in ((-0.013, -0.015), (0.013, -0.015), (0.013, 0.015), (-0.013, 0.015))], "redpaint", l, bevel=0.004, segments=2)
    p.box(-0.022, 0.022, -0.022, 0.022, 0.186, 0.204, "redpaint", l, bevel=0.005, segments=2)
    h = l @ shift(-0.088, 0, 0.222) @ rot("Y", 90)
    p.lathe(h, [(0, 0), (0.026, 0), (0.0285, 0.003), (0.0285, 0.054), (0.0255, 0.056), (0.0255, 0.060), (0.0285, 0.062), (0.0285, 0.114),
                (0.0255, 0.116), (0.0255, 0.120), (0.0285, 0.122), (0.0285, 0.173), (0.026, 0.176), (0, 0.176)], "redpaint", n=32, smooth_angle=30)

    g.node = "BeaconDome"
    g.lathe(b, [(0.048, 0.028), (0.0475, 0.070), (0.044, 0.098), (0.036, 0.112), (0.020, 0.119), (0, 0.120)], "beacon", n=32, smooth_angle=60)
    g.node = "BeaconCore"
    g.lathe(b, [(0.018, 0.030), (0.020, 0.075), (0.012, 0.094), (0, 0.097)], "glow_red", n=20, smooth_angle=60)
    g.node = "Lamp"
    g.plate(lamp, 0.044, 0.044, 0.006, "glow_lamp", cut=0.004, z=0.003, bevel=0.002)
    glass_panes(g)
    return p, g


def clip_convex(poly, a, b):
    """The part of a convex polygon on the left of the line a to b."""
    out = []
    d = (b[0] - a[0], b[1] - a[1])

    def side(q):
        return d[0] * (q[1] - a[1]) - d[1] * (q[0] - a[0])

    for i, q in enumerate(poly):
        r = poly[(i + 1) % len(poly)]
        sq, sr = side(q), side(r)
        if sq >= 0:
            out.append(q)
        if (sq > 0 > sr) or (sq < 0 < sr):
            t = sq / (sq - sr)
            out.append((q[0] + (r[0] - q[0]) * t, q[1] + (r[1] - q[1]) * t))
    return out


def glass_panes(g):
    """The case's panes: the front one as shards round where a fist lands, the rest whole."""
    g.node = "Glass"
    n = len(CASE)
    for i in range(1, n):
        (x0, z0), (x1, z1) = CASE[i], CASE[(i + 1) % n]
        g.shell([(x0, CASE_Y0, z0), (x1, CASE_Y0, z1), (x1, CASE_Y1, z1), (x0, CASE_Y1, z0)], [[0, 1, 2, 3]], "glass")
    g.shell([(x, CASE_Y1, z) for x, z in CASE], [list(range(n))[::-1]], "glass")
    g.node = "Pane"  # the front pane whole; the app swaps it for the shards when it breaks
    g.shell([(x, CASE_Y0, z) for x, z in CASE], [list(range(n))], "glass")
    hit = (0.045, 0.900)
    face = [(x * 0.985, 0.664 + (z - 0.664) * 0.992) for x, z in CASE]
    rays = sorted(rng.uniform(-0.09, 0.09) + 2 * math.pi * k / 13 for k in range(13))
    rings = [0.0, 0.052, 0.125, 0.232, 0.9]
    k = 0

    def pt(a, r):
        return (hit[0] + r * math.cos(a), hit[1] + r * math.sin(a))

    def wobble(a, r):
        return r * (1 + 0.18 * math.sin(7 * a + r * 40))

    for i, a0 in enumerate(rays):
        a1 = rays[(i + 1) % len(rays)]
        b1 = a1 + (2 * math.pi if i == len(rays) - 1 else 0)
        for r0, r1 in zip(rings, rings[1:]):
            outer = [pt(a0, wobble(a0, r1)), pt(b1, wobble(a1, r1))]
            cell = [hit] + outer if r0 == 0 else [pt(a0, wobble(a0, r0))] + outer + [pt(b1, wobble(a1, r0))]
            for a, b in zip(face, face[1:] + face[:1]):
                cell = clip_convex(cell, a, b)
                if len(cell) < 3:
                    break
            if len(cell) < 3 or abs(sum(p[0] * q[1] - q[0] * p[1] for p, q in zip(cell, cell[1:] + cell[:1]))) < 4e-5:
                continue
            g.node = f"Shard_{k:02d}"
            k += 1
            t = 0.0035
            g.loft([(x, CASE_Y0 - t / 2, z) for x, z in cell], [(x, CASE_Y0 + t / 2, z) for x, z in cell], "glass", bevel=0)


# --------------------------------------------------------------------------------------------------------------------
# Nine's cables


def cable_parts():
    p, g = Part("CableLink"), Part("cableglow")
    m = Matrix.Identity(4)
    link = 0.062  # a link's length, along +Z; a piece is two, so a cable takes half the draw calls
    pitch = link * 2
    # A link: a neck, a waist and a collar. The collar hides the next link's open neck.
    for at in (-link / 2, link / 2):
        c = shift(0, 0, at)
        p.lathe(c, [(0.0185, -0.030), (0.0185, -0.016), (0.0150, -0.013), (0.0150, 0.013), (0.0185, 0.016),
                    (0.0240, 0.018), (0.0240, 0.0305), (0.0150, 0.0315)], "case", n=10, smooth_angle=32)
        for k in range(3):
            p.box(0.0170, 0.0225, -0.0045, 0.0045, -0.024, 0.018, "hull_dark", c @ rot("Z", 120 * k), bevel=0)
    p.node = "CableHead"
    h = shift(0.2, 0, 0)
    p.lathe(h, [(0, -0.030), (0.0175, -0.030), (0.0235, -0.010), (0.0260, 0.012), (0.0250, 0.030), (0.0190, 0.036), (0, 0.036)], "case", n=14, smooth_angle=32)

    def taper(z):
        return 0.0065 * (1 - 0.6 * (z - 0.03) / 0.126)

    claw = [(0.010, 0.030), (0.024, 0.034), (0.030, 0.070), (0.024, 0.112), (0.006, 0.156), (0.012, 0.108), (0.015, 0.070)]
    for k in range(3):
        a = rot("Z", 120 * k + 90)
        p.loft([(x, -taper(z), z) for x, z in claw], [(x, taper(z), z) for x, z in claw], "steel", h @ a, bevel=0.0016)
    g.node = "CableHead"
    g.lathe(h, [(0.0, 0.036), (0.012, 0.037), (0.011, 0.052), (0.004, 0.074), (0, 0.078)], "glow_cyan", n=12, smooth_angle=60)
    g.lathe(h, [(0.0262, 0.006), (0.0272, 0.010), (0.0272, 0.016), (0.0258, 0.020)], "glow_cyan", n=14, smooth_angle=60)
    g.node = "CableLink"
    g.lathe(shift(0, 0, link / 2), [(0.0150, -0.0035), (0.0163, -0.002), (0.0163, 0.002), (0.0150, 0.0035)], "glow_cyan", n=10, smooth_angle=60)
    return p, g, pitch


# --------------------------------------------------------------------------------------------------------------------
# Procedural materials (Cycles), read only by the bake: each gives a colour, a roughness, a metalness and a height


class Shader:
    def __init__(self, name):
        self.mat = bpy.data.materials.new("src_" + name)
        self.mat.use_nodes = True
        self.tree = self.mat.node_tree
        self.bsdf = self.tree.nodes["Principled BSDF"]
        self.out = self.tree.nodes["Material Output"]
        self.p = self.tree.nodes.new("ShaderNodeTexCoord").outputs["Object"]
        self.n = self.tree.nodes.new("ShaderNodeNewGeometry").outputs["Normal"]
        self.emit = self.tree.nodes.new("ShaderNodeEmission")
        self.sockets = {}

    def put(self, v, s):
        if isinstance(v, bpy.types.NodeSocket):
            self.tree.links.new(v, s)
        elif s.type == "RGBA" and len(v) == 3:
            s.default_value = (*v, 1.0)
        else:
            s.default_value = v

    def node(self, kind, inputs=(), **props):
        n = self.tree.nodes.new(kind)
        for k, v in props.items():
            setattr(n, k, v)
        for k, v in inputs:
            self.put(v, n.inputs[k])
        return n

    def math(self, op, a, b=0.0):
        return self.node("ShaderNodeMath", [(0, a), (1, b)], operation=op).outputs[0]

    def mul(self, a, b):
        return self.math("MULTIPLY", a, b)

    def vmath(self, op, a, b=(0.0, 0.0, 0.0), scale=None):
        n = self.node("ShaderNodeVectorMath", [(0, a), (1, b)], operation=op)
        if scale is not None:
            self.put(scale, n.inputs["Scale"])
        return n.outputs["Value" if op == "DOT_PRODUCT" else "Vector"]

    def shade(self, c, f):
        return self.vmath("SCALE", c, scale=f)

    def lerp(self, a, b, f):
        return self.vmath("ADD", a, self.vmath("SCALE", self.vmath("SUBTRACT", b, a), scale=f))

    def mix(self, a, b, f):
        return self.math("ADD", a, self.mul(self.math("SUBTRACT", b, a), f))

    def ramp(self, v, lo, hi, a=0.0, b=1.0):
        return self.node("ShaderNodeMapRange", [("Value", v), ("From Min", lo), ("From Max", hi), ("To Min", a), ("To Max", b)], clamp=True).outputs["Result"]

    def noise(self, scale, detail=5.0, rough=0.55, stretch=None, offset=(0.0, 0.0, 0.0), distort=0.0):
        v = self.vmath("ADD", self.p if stretch is None else self.vmath("MULTIPLY", self.p, stretch), offset)
        return self.node("ShaderNodeTexNoise", [("Vector", v), ("Scale", scale), ("Detail", detail), ("Roughness", rough), ("Distortion", distort)]).outputs["Fac"]

    def edge(self, radius=0.006, samples=8):
        """Convex edges: how far a rounded normal turns from the face's."""
        b = self.node("ShaderNodeBevel", [("Radius", radius)], samples=samples).outputs["Normal"]
        return self.math("SUBTRACT", 1.0, self.vmath("DOT_PRODUCT", b, self.n))

    def cavity(self, distance=0.05, samples=12):
        return self.math("SUBTRACT", 1.0, self.node("ShaderNodeAmbientOcclusion", [("Distance", distance)], samples=samples).outputs["AO"])

    def finish(self, color, rough, metal, height, strength=0.35, distance=0.002):
        self.sockets = {"color": color, "rough": rough, "metal": metal}
        bump = self.node("ShaderNodeBump", [("Strength", strength), ("Distance", distance), ("Height", height)])
        self.put(bump.outputs["Normal"], self.bsdf.inputs["Normal"])
        return self

    def show(self, what):
        """Routes a channel to the output for an EMIT bake, or the surface for a NORMAL one."""
        links = self.tree.links
        for l in list(self.out.inputs["Surface"].links):
            links.remove(l)
        if what == "normal":
            links.new(self.bsdf.outputs["BSDF"], self.out.inputs["Surface"])
            return
        for l in list(self.emit.inputs["Color"].links):
            links.remove(l)
        v = self.sockets[what]
        if isinstance(v, bpy.types.NodeSocket):
            links.new(v, self.emit.inputs["Color"])
        else:
            self.emit.inputs["Color"].default_value = (v, v, v, 1.0) if isinstance(v, float) else (*v, 1.0)
        links.new(self.emit.outputs["Emission"], self.out.inputs["Surface"])


RUST, RUST_DARK = (0.215, 0.094, 0.040), (0.072, 0.034, 0.018)
BRIGHT = (0.56, 0.585, 0.61)  # where paint and plating are worn through


def painted_steel(name, deep, pale, wear=0.85, rust=0.7, rough=(0.34, 0.60), metal=0.16):
    """Weathered hull plating, after the clip's: cool two-tone steel, each plate its own shade, bright worn edges, chips,
    scratches and pits, rain streaks, rust in the creases and round the chips. Barely metallic: PICO gives metal little to
    reflect, so it renders near black (F69, F71)."""
    sh = Shader(name)
    tint = sh.node("ShaderNodeAttribute", attribute_name="tint").outputs["Fac"]
    broad = sh.ramp(sh.noise(2.6, 3.0, 0.5), 0.34, 0.66)
    cloud = sh.ramp(sh.noise(13.0, 6.0, 0.62), 0.32, 0.70)
    fine = sh.noise(130.0, 5.0, 0.65)
    flat_ = sh.math("ABSOLUTE", sh.vmath("DOT_PRODUCT", sh.n, (0.0, 0.0, 1.0)))
    wall = sh.ramp(flat_, 0.5, 0.85, 1.0, 0.0)
    streak = sh.mul(sh.ramp(sh.noise(46.0, 5.0, 0.6, stretch=(1.0, 1.0, 0.055)), 0.52, 0.74), wall)
    pale_streak = sh.mul(sh.ramp(sh.noise(70.0, 4.0, 0.6, stretch=(1.0, 1.0, 0.04), offset=(4.0, 1.0, 0.0)), 0.60, 0.76), wall)
    cav = sh.cavity()
    edge = sh.ramp(sh.edge(0.009), 0.006, 0.085)
    ragged = sh.math("SUBTRACT", sh.noise(30.0, 7.0, 0.74), 0.5)
    worn = sh.ramp(sh.math("ADD", edge, sh.mul(ragged, 1.5)), 0.42, 0.56)
    worn = sh.mul(worn, sh.ramp(edge, 0.03, 0.25))
    region = sh.ramp(sh.noise(6.0, 3.0, 0.5, offset=(3.1, 1.7, 0.4)), 0.44, 0.60)
    chips = sh.mul(sh.ramp(sh.noise(52.0, 6.0, 0.75, distort=0.6), 0.615, 0.640), region)
    scratch = sh.math("MAXIMUM", sh.ramp(sh.noise(95.0, 2.0, 0.4, stretch=(0.06, 1.0, 1.0)), 0.735, 0.755),
                      sh.ramp(sh.noise(85.0, 2.0, 0.4, stretch=(1.0, 0.05, 0.6), offset=(7.0, 0.0, 2.0)), 0.745, 0.762))
    scratch = sh.mul(scratch, sh.ramp(sh.noise(9.0, 3.0, 0.5, offset=(8.0, 3.0, 5.0)), 0.48, 0.60))
    bare = sh.mul(sh.math("MAXIMUM", worn, sh.mul(scratch, 0.65)), wear)
    blotch = sh.ramp(sh.noise(5.2, 6.0, 0.68, distort=0.8, offset=(9.0, 4.0, 2.0)), 0.53, 0.66)
    blotch = sh.mul(blotch, sh.ramp(sh.noise(44.0, 6.0, 0.72), 0.40, 0.58))
    crease = sh.mul(sh.ramp(cav, 0.22, 0.60), sh.ramp(sh.noise(22.0, 5.0, 0.65), 0.42, 0.58))
    runs = sh.mul(sh.ramp(sh.noise(58.0, 4.0, 0.6, stretch=(1.0, 1.0, 0.05), offset=(2.0, 6.0, 1.0)), 0.60, 0.72), sh.mul(wall, region))
    rusty = sh.math("MAXIMUM", sh.math("MAXIMUM", blotch, crease), sh.math("MAXIMUM", sh.mul(chips, 0.95), sh.mul(runs, 0.7)))
    rusty = sh.mul(rusty, rust)
    color = sh.lerp(deep, pale, sh.math("ADD", sh.math("ADD", sh.mul(broad, 0.25), sh.mul(cloud, 0.35)), sh.mul(tint, 0.40)))
    color = sh.shade(color, sh.ramp(fine, 0.3, 0.7, 0.88, 1.12))
    color = sh.shade(color, sh.ramp(streak, 0.0, 1.0, 1.0, 0.62))
    color = sh.shade(color, sh.ramp(pale_streak, 0.0, 1.0, 1.0, 1.35))
    color = sh.lerp(color, sh.lerp(RUST, RUST_DARK, sh.ramp(sh.noise(30.0, 4.0, 0.6, offset=(1.0, 7.0, 3.0)), 0.35, 0.65)), rusty)
    color = sh.lerp(color, sh.shade(BRIGHT, sh.ramp(fine, 0.3, 0.7, 0.8, 1.1)), sh.mul(bare, sh.math("SUBTRACT", 1.0, sh.mul(rusty, 0.6))))
    color = sh.shade(color, sh.ramp(cav, 0.25, 0.95, 1.0, 0.70))
    r = sh.mix(rough[0], rough[1], cloud)
    r = sh.mix(r, 0.80, rusty)
    r = sh.mix(r, 0.30, bare)
    r = sh.mix(r, 0.24, sh.mul(streak, 0.7))  # wet
    mt = sh.mix(sh.mix(metal, 0.45, bare), 0.02, rusty)
    height = sh.math("ADD", sh.mul(fine, 0.10), sh.mul(cloud, 0.12))
    height = sh.math("SUBTRACT", height, sh.mul(chips, 0.32))
    height = sh.math("SUBTRACT", height, sh.mul(scratch, 0.35))
    height = sh.math("SUBTRACT", height, sh.mul(worn, 0.15))
    return sh.finish(color, r, mt, height, strength=0.38)


def red_paint():
    """The lever's red paint: thick, chipped to steel on its edges, scratched, grimy in its creases."""
    sh = Shader("redpaint")
    cloud = sh.ramp(sh.noise(16.0, 5.0, 0.6), 0.3, 0.7)
    edge = sh.ramp(sh.edge(0.005), 0.006, 0.07)
    chip = sh.mul(sh.ramp(sh.math("ADD", edge, sh.mul(sh.math("SUBTRACT", sh.noise(60.0, 6.0, 0.74), 0.5), 1.6)), 0.50, 0.60), sh.ramp(edge, 0.03, 0.2))
    spots = sh.ramp(sh.noise(38.0, 6.0, 0.7, distort=0.5, offset=(5.0, 2.0, 8.0)), 0.645, 0.665)
    chip = sh.math("MAXIMUM", chip, spots)
    scratch = sh.ramp(sh.noise(110.0, 3.0, 0.5, stretch=(1.0, 0.04, 0.12)), 0.70, 0.76)
    cav = sh.cavity(0.03)
    color = sh.lerp((0.42, 0.018, 0.014), (0.66, 0.040, 0.026), cloud)
    color = sh.lerp(color, (0.22, 0.012, 0.010), sh.mul(scratch, 0.6))
    color = sh.lerp(color, sh.lerp((0.40, 0.40, 0.41), RUST_DARK, sh.ramp(sh.noise(50.0, 4.0, 0.6), 0.42, 0.58)), chip)
    color = sh.shade(color, sh.ramp(cav, 0.2, 0.9, 1.0, 0.55))
    r = sh.mix(sh.mix(0.28, 0.42, cloud), 0.52, chip)
    return sh.finish(color, r, sh.mix(0.0, 0.35, chip), sh.math("SUBTRACT", sh.mul(cloud, 0.1), sh.mul(chip, 0.9)), strength=0.6, distance=0.0015)


def bare_steel(name, base_color, rough, metal=0.28):
    sh = Shader(name)
    tint = sh.node("ShaderNodeAttribute", attribute_name="tint").outputs["Fac"]
    grain = sh.noise(150.0, 5.0, 0.6)
    cloud = sh.ramp(sh.noise(11.0, 5.0, 0.6), 0.3, 0.7)
    edge = sh.ramp(sh.edge(0.004), 0.006, 0.08)
    cav = sh.cavity(0.03)
    stain = sh.mul(sh.ramp(sh.noise(22.0, 6.0, 0.70), 0.54, 0.64), 0.7)
    stain = sh.math("MAXIMUM", stain, sh.mul(sh.ramp(cav, 0.3, 0.8), sh.ramp(sh.noise(26.0, 5.0, 0.6), 0.42, 0.56)))
    color = sh.shade(base_color, sh.ramp(cloud, 0.0, 1.0, 0.78, 1.14))
    color = sh.shade(color, sh.ramp(tint, 0.0, 1.0, 0.84, 1.14))
    color = sh.shade(color, sh.ramp(grain, 0.3, 0.7, 0.90, 1.10))
    color = sh.lerp(color, sh.lerp(RUST, RUST_DARK, cloud), sh.mul(stain, 0.75))
    color = sh.lerp(color, (0.66, 0.68, 0.70), sh.mul(edge, 0.55))
    color = sh.shade(color, sh.ramp(cav, 0.2, 0.9, 1.0, 0.62))
    r = sh.mix(sh.mix(rough, rough + 0.16, cloud), 0.7, stain)
    return sh.finish(color, r, sh.mix(metal, 0.05, stain), sh.math("SUBTRACT", sh.mul(grain, 0.2), sh.mul(stain, 0.25)), strength=0.25, distance=0.001)


def flat(name, color, rough, metal=0.0, grain=0.12):
    sh = Shader(name)
    n = sh.ramp(sh.noise(70.0, 5.0, 0.6), 0.3, 0.7)
    edge = sh.ramp(sh.edge(0.004), 0.01, 0.10)
    c = sh.shade(color, sh.ramp(n, 0.0, 1.0, 1.0 - grain, 1.0 + grain))
    c = sh.shade(c, sh.ramp(edge, 0.0, 1.0, 1.0, 1.5))
    c = sh.shade(c, sh.ramp(sh.cavity(0.04), 0.2, 0.9, 1.0, 0.62))
    return sh.finish(c, sh.mix(rough, min(1.0, rough + 0.15), n), metal, sh.mul(n, 0.15), strength=0.2, distance=0.001)


def ink():
    """Stencilled paint, half worn off."""
    sh = Shader("ink")
    n = sh.ramp(sh.noise(85.0, 5.0, 0.7), 0.42, 0.58)
    return sh.finish(sh.lerp((0.085, 0.092, 0.10), (0.40, 0.43, 0.45), n), 0.6, 0.0, 0.0)


def source_materials():
    return {
        "hull": painted_steel("hull", (0.100, 0.111, 0.125), (0.215, 0.232, 0.250)),
        "hull_top": painted_steel("hull_top", (0.135, 0.148, 0.163), (0.275, 0.292, 0.310), rust=0.8, rough=(0.28, 0.52)),
        "hull_dark": painted_steel("hull_dark", (0.055, 0.062, 0.071), (0.118, 0.128, 0.140), wear=0.75, rust=0.6),
        "plate": painted_steel("plate", (0.034, 0.040, 0.048), (0.066, 0.075, 0.086), wear=0.45, rust=0.3, rough=(0.28, 0.44)),
        "steel": bare_steel("steel", (0.36, 0.375, 0.39), 0.32),
        "case": bare_steel("case", (0.43, 0.445, 0.46), 0.26),
        "key": flat("key", (0.085, 0.093, 0.103), 0.42),
        "cavity": flat("cavity", (0.010, 0.012, 0.015), 0.55, grain=0.05),
        "rubber": flat("rubber", (0.036, 0.039, 0.043), 0.46),
        "redpaint": red_paint(),
        "yellow": flat("yellow", (0.66, 0.42, 0.035), 0.5, grain=0.25),
        "black": flat("black", (0.018, 0.018, 0.020), 0.5),
        "ink": ink(),
    }


# --------------------------------------------------------------------------------------------------------------------
# Objects, atlases and the bake


def clear_scene():
    if bpy.context.object and bpy.context.object.mode != "OBJECT":
        bpy.ops.object.mode_set(mode="OBJECT")
    for s in list(bpy.data.scenes)[1:]:
        bpy.data.scenes.remove(s)
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    for coll in (bpy.data.meshes, bpy.data.materials, bpy.data.cameras, bpy.data.lights, bpy.data.images, bpy.data.curves):
        for block in list(coll):
            coll.remove(block)
    sc = bpy.data.scenes[0]
    sc.render.use_sequencer = False
    sc.unit_settings.system = "METRIC"
    sc.unit_settings.scale_length = 1.0
    if sc.world is None:
        sc.world = bpy.data.worlds.new("World")


def select_only(*objs):
    for o in bpy.context.scene.objects:
        o.select_set(o in objs)
    bpy.context.view_layer.objects.active = objs[0]


def to_object(part, materials, weighted=True):
    me = bpy.data.meshes.new(part.name)
    part.bm.to_mesh(me)
    part.bm.free()
    obj = bpy.data.objects.new(part.name, me)
    bpy.context.scene.collection.objects.link(obj)
    for name in part.mats:
        me.materials.append(materials[name])
    if weighted:
        w = obj.modifiers.new("WeightedNormal", "WEIGHTED_NORMAL")
        w.mode, w.keep_sharp, w.weight = "FACE_AREA", True, 50
        deps = bpy.context.evaluated_depsgraph_get()
        new = bpy.data.meshes.new_from_object(obj.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
        obj.modifiers.clear()
        obj.data = new
        bpy.data.meshes.remove(me)
        new.name = part.name
    return obj


def new_image(name, size, color):
    img = bpy.data.images.new(name, size, size, alpha=False)
    if not color:
        img.colorspace_settings.name = "Non-Color"
    return img


def pixels(img, size=None):
    if size and img.size[0] != size:
        img = img.copy()
        img.scale(size, size)
        a = np.empty(size * size * 4, np.float32)
        img.pixels.foreach_get(a)
        bpy.data.images.remove(img)
        return a.reshape(size, size, 4)
    a = np.empty(img.size[0] * img.size[1] * 4, np.float32)
    img.pixels.foreach_get(a)
    return a.reshape(img.size[1], img.size[0], 4)


def fill_gaps(a, covered):
    """Fills every texel outside the UV islands from its neighbours (build_a9_tower.py's push-pull pyramid)."""
    color, weight = [a * covered[..., None]], [covered.astype(np.float32)]
    while color[-1].shape[0] > 1:
        c, w = color[-1], weight[-1]
        n = c.shape[0] // 2
        color.append(c.reshape(n, 2, n, 2, -1).sum(axis=(1, 3)))
        weight.append(w.reshape(n, 2, n, 2).sum(axis=(1, 3)))
    filled = color[-1] / np.maximum(weight[-1], 1e-8)[..., None]
    for c, w in zip(reversed(color[:-1]), reversed(weight[:-1])):
        up = filled.repeat(2, axis=0).repeat(2, axis=1)
        filled = np.where((w > 0)[..., None], c / np.maximum(w, 1e-8)[..., None], up)
    return np.where(covered[..., None], a, filled)


def unwrap(obj, small=()):
    """Smart-projects a part into one atlas; faces the player can't see well (backs, undersides) take less of it."""
    me = obj.data
    uv = me.uv_layers.new(name="Atlas")
    me.uv_layers.active = uv
    uv.active_render = True
    select_only(obj)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.0015)
    bm = bmesh.from_edit_mesh(me)
    layer = bm.loops.layers.uv["Atlas"]
    tiny = {obj.data.materials.find("src_" + m) for m in small}
    for f in bm.faces:
        k = 1.0
        if f.normal.y > 0.75:
            k = 0.45
        elif f.normal.z < -0.8:
            k = 0.4
        if f.material_index in tiny:
            k = min(k, 0.35)
        if k < 1.0:
            c = sum((l[layer].uv for l in f.loops), Vector((0.0, 0.0))) / len(f.loops)
            for l in f.loops:
                l[layer].uv = c + (l[layer].uv - c) * k
    bmesh.update_edit_mesh(me)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin=0.0012)
    bpy.ops.object.mode_set(mode="OBJECT")


def use_gpu():
    """Bakes on an OptiX or CUDA card when there is one (minutes instead of a quarter of an hour), else on the CPU."""
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    for kind in ("OPTIX", "CUDA"):
        try:
            prefs.compute_device_type = kind
            prefs.get_devices()
        except TypeError:
            continue
        cards = [d for d in prefs.devices if d.type == kind]
        if cards:
            for d in prefs.devices:
                d.use = d.type == kind
            sc.cycles.device = "GPU"
            return kind
    return "CPU"


def bake(obj, label, shaders, size=ATLAS, aux=AUX):
    used = [shaders[m.name.replace("src_", "").split(".")[0]] for m in obj.data.materials]
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.use_denoising = False
    select_only(obj)
    nodes = []
    for sh in used:
        n = sh.tree.nodes.new("ShaderNodeTexImage")
        sh.tree.nodes.active = n
        nodes.append(n)

    def run(img, kind, channel, samples, **kw):
        for sh in used:
            sh.show(channel)
        for n in nodes:
            n.image = img
        sc.cycles.samples = samples
        bpy.ops.object.bake(type=kind, margin=4, use_clear=True, **kw)

    color, normal = new_image(label + "_Color", size, True), new_image(label + "_Normal", size, False)
    rough, metal = new_image(label + "_Rough", aux, False), new_image(label + "_Metal", aux, False)
    ao, mask = new_image(label + "_AO", aux, False), new_image(label + "_Mask", size, False)
    run(color, "EMIT", "color", COLOR_SAMPLES)
    run(normal, "NORMAL", "normal", 4, normal_space="TANGENT")
    run(rough, "EMIT", "rough", 8)
    run(metal, "EMIT", "metal", 8)
    sc.world.light_settings.distance = AO_DISTANCE
    run(ao, "AO", "normal", AO_SAMPLES)
    for sh in used:
        sh.sockets = dict(sh.sockets, one=1.0)
        sh.show("one")
    for n in nodes:
        n.image = mask
    sc.cycles.samples = 1
    bpy.ops.object.bake(type="EMIT", margin=0, use_clear=True)
    for sh, n in zip(used, nodes):
        sh.tree.nodes.remove(n)
        sh.show("normal")

    covered = pixels(mask)[..., 0] > 0.5
    k = covered.shape[0] // aux
    small = covered.reshape(aux, k, aux, k).any(axis=(1, 3))
    occ = pixels(ao, size)[..., 0]
    c = pixels(color)
    c[..., :3] *= (AO_FLOOR + (1 - AO_FLOOR) * occ)[..., None]
    c[..., 3] = 1
    color.pixels.foreach_set(fill_gaps(c, covered).ravel())
    normal.pixels.foreach_set(fill_gaps(pixels(normal), covered).ravel())
    mr = pixels(rough).copy()
    mr[..., 0] = pixels(ao)[..., 0]
    mr[..., 2] = pixels(metal)[..., 0]
    mr[..., 3] = 1.0
    packed = new_image(label + "_MetalRough", aux, False)
    packed.pixels.foreach_set(fill_gaps(mr, small).ravel())
    for img in (color, normal, packed):
        img.pack()
    for img in (rough, metal, ao, mask):
        bpy.data.images.remove(img)
    return color, packed, normal


def baked_material(label, color, packed, normal):
    mat = bpy.data.materials.new(label)
    mat.use_nodes = True
    mat.use_backface_culling = True
    nt = mat.node_tree
    bsdf = nt.nodes["Principled BSDF"]

    def tex(img):
        n = nt.nodes.new("ShaderNodeTexImage")
        n.image = img
        return n

    nt.links.new(tex(color).outputs["Color"], bsdf.inputs["Base Color"])
    sep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(tex(packed).outputs["Color"], sep.inputs["Color"])
    nt.links.new(sep.outputs["Green"], bsdf.inputs["Roughness"])
    nt.links.new(sep.outputs["Blue"], bsdf.inputs["Metallic"])
    nm = nt.nodes.new("ShaderNodeNormalMap")
    nt.links.new(tex(normal).outputs["Color"], nm.inputs["Color"])
    nt.links.new(nm.outputs["Normal"], bsdf.inputs["Normal"])
    return mat


def glow_material(name, color, strength=1.0, base_color=(0.0, 0.0, 0.0)):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    b = mat.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*base_color, 1)
    b.inputs["Roughness"].default_value = 0.6
    b.inputs["Emission Color"].default_value = (*color, 1)
    b.inputs["Emission Strength"].default_value = strength
    return mat


def glass_material(name, color, alpha, emission=None, rough=0.06):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    b = mat.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Alpha"].default_value = alpha
    if emission:
        b.inputs["Emission Color"].default_value = (*emission, 1)
        b.inputs["Emission Strength"].default_value = 1.0
    mat.surface_render_method = "BLENDED"
    return mat


def picture(name, w, h, draw):
    """An image drawn in numpy: [draw](x, y) gets coordinates in units of the height, centred, and returns RGB."""
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    rgb = draw((xs - (w - 1) / 2) / h, (ys - (h - 1) / 2) / h)
    a = np.ones((h, w, 4), np.float32)
    a[..., :3] = np.clip(rgb, 0, 1)
    img = bpy.data.images.new(name, w, h, alpha=False)
    img.pixels.foreach_set(a.ravel())
    img.pack()
    return img


def line(d, w):
    return np.clip(1 - np.abs(d) / w, 0, 1)


def screen_picture():
    """The screen at rest: Nine's eye in its rings and crosshair, as the clip shows it."""

    def draw(x, y):
        ex, ey = x, y - 0.14
        r = np.hypot(ex / 1.25, ey)
        a = np.arctan2(ey, ex / 1.25)
        v = 0.06 + 0.10 * np.exp(-((x / 0.9) ** 2 + (y / 0.36) ** 2))
        for rr, s in ((0.085, 0.9), (0.135, 1.0), (0.175, 0.5), (0.205, 0.9), (0.245, 0.4), (0.285, 0.35)):
            v = v + s * line(r - rr, 0.0045) * (0.35 + 0.65 * (np.sin(a * 5 + rr * 30) > -0.4))
        v = v + 0.8 * line(ey, 0.003) * np.exp(-np.abs(ex) / 0.28) + 0.7 * line(ex, 0.003) * np.exp(-np.abs(ey) / 0.20)
        v = v + 0.9 * np.exp(-(r / 0.05) ** 2) * (0.6 + 0.4 * np.abs(np.sin(a * 23)))
        v = v + 1.0 * line(r - 0.026, 0.012)
        v = np.where(r < 0.015, 0.25, v)
        edge = np.maximum(line(np.abs(x) - 1.06, 0.004), line(np.abs(y) - 0.455, 0.004)) * (np.abs(x) < 1.065) * (np.abs(y) < 0.46)
        v = v + 0.5 * edge
        return np.stack([0.16 * v + 0.45 * np.clip(v - 1, 0, 1), 0.72 * v, 0.98 * v], -1) * np.array([0.85, 0.95, 1.0])

    return picture("nine_screen", 1024, 452, draw)


def pad_picture():
    def draw(x, y):
        r = np.hypot(x, y * 1.18)
        a = np.arctan2(y, x)
        v = 0.05 + 0.10 * np.exp(-(r / 0.3) ** 2)
        for rr, s in ((0.30, 0.35), (0.235, 0.8), (0.20, 0.5), (0.115, 1.0)):
            v = v + s * line(r - rr, 0.010) * (0.4 + 0.6 * (np.sin(a * 4 + rr * 9) > -0.6))
        v = v + 0.6 * np.exp(-((r - 0.10) / 0.03) ** 2)
        v = v + 0.35 * line(x, 0.006) * (r < 0.36) * (r > 0.12)
        box = np.maximum(line(np.abs(x) - 0.585, 0.008) * (np.abs(y) < 0.43), line(np.abs(y) - 0.43, 0.008) * (np.abs(x) < 0.585))
        v = v + 0.6 * box
        return np.stack([0.18 * v, 0.66 * v, 0.95 * v], -1)

    return picture("nine_pad", 512, 384, draw)


def picture_material(name, img, strength, base_color=(0.004, 0.008, 0.012)):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    b = nt.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*base_color, 1)
    b.inputs["Roughness"].default_value = 0.22
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = img
    nt.links.new(t.outputs["Color"], b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = strength
    return mat


def quad(name, m, pts, w, h, mat):
    """A flat display: [pts] in its frame, UVs over the w x h box."""
    me = bpy.data.meshes.new(name)
    me.from_pydata([m @ Vector((x, y, 0)) for x, y in pts], [], [list(range(len(pts)))])
    uv = me.uv_layers.new(name="UVMap")
    for l in me.loops:
        x, y = pts[l.vertex_index]
        uv.data[l.index].uv = (x / w + 0.5, y / h + 0.5)
    me.materials.append(mat)
    obj = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def split_nodes(obj, part, material, pivots=None):
    """A baked (or glowing) part's nodes as objects of their own, each on its pivot."""
    out = []
    for i, name in enumerate(part.nodes):
        bm = bmesh.new()
        bm.from_mesh(obj.data)
        layer = bm.faces.layers.int["node"]
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if f[layer] != i], context="FACES")
        pivot = (pivots or {}).get(name)
        if pivot is not None:
            bmesh.ops.translate(bm, vec=-Vector(pivot), verts=bm.verts[:])
        me = bpy.data.meshes.new("node_" + name)
        bm.to_mesh(me)
        bm.free()
        for a in [a for a in me.attributes if a.name in ("node", "tint")]:
            me.attributes.remove(a)
        if material is not None:
            me.materials.clear()
            me.materials.append(material)
            for poly in me.polygons:
                poly.material_index = 0
        else:
            used = sorted({poly.material_index for poly in me.polygons})
            mats = [obj.data.materials[k] for k in used]
            idx = [used.index(poly.material_index) for poly in me.polygons]
            me.materials.clear()
            for mt in mats:
                me.materials.append(mt)
            for poly, k in zip(me.polygons, idx):
                poly.material_index = k
        new = bpy.data.objects.new("node_" + name, me)
        if pivot is not None:
            new.location = Vector(pivot)
        bpy.context.scene.collection.objects.link(new)
        out.append(new)
    return out


def rename(objs):
    for o in objs:
        o.name = o.data.name = o.name.split("node_", 1)[-1]
    return objs


def join(objs, name):
    select_only(*objs)
    with bpy.context.temp_override(active_object=objs[0], selected_editable_objects=objs, selected_objects=objs):
        bpy.ops.object.join()
    objs[0].name = objs[0].data.name = name
    return objs[0]


def hide(obj):
    obj.name = obj.data.name = obj.name + "Source"
    obj.hide_render = True
    obj.hide_set(True)


def export(path, objs):
    select_only(*objs)
    bpy.ops.export_scene.gltf(filepath=str(path), export_format="GLB", use_selection=True, export_yup=True, export_apply=True,
                              export_normals=True, export_tangents=False, export_materials="EXPORT", export_image_format="JPEG",
                              export_jpeg_quality=JPEG_QUALITY, export_image_quality=JPEG_QUALITY, export_extras=False, export_animations=False)
    return path.stat().st_size


def tris(objs):
    return sum(len(p.vertices) - 2 for o in objs for p in o.data.polygons)


def build(stage="all"):
    """[stage] "shape" models only (a quick look); "all" bakes and exports."""
    rng.seed(9)
    clear_scene()
    sh = source_materials()
    mats = {k: v.mat for k, v in sh.items()}
    mats.update({
        "glow_cyan": glow_material("nine_glow_cyan", (0.16, 0.72, 1.0), 2.2),
        "glow_amber": glow_material("nine_glow_amber", (1.0, 0.56, 0.22), 2.2),
        "glow_red": glow_material("nine_glow_red", (1.0, 0.045, 0.02), 3.0),
        "glow_lamp": glow_material("nine_glow_lamp", (1.0, 0.045, 0.02), 3.0),
        "glow_warm": glow_material("nine_glow_case", (1.0, 0.74, 0.62), 2.2),
        "beacon": glass_material("nine_beacon", (0.55, 0.01, 0.01), 0.62, (0.20, 0.004, 0.003), 0.12),
        "glass": glass_material("nine_glass", (0.16, 0.22, 0.27), 0.13),
    })
    upper, lower, glow = build_console_parts()
    lp, lg = lever_parts()
    cp, cg, pitch = cable_parts()
    objs = {p.name: to_object(p, mats) for p in (upper, lower, lp, cp)}
    glows = {p.name: to_object(p, mats, weighted=False) for p in (glow, lg, cg)}
    info = {k: tris([o]) for k, o in {**objs, **glows}.items()}
    if stage == "shape":
        for o in (objs["LeverBase"], glows["leverglow"]):
            o.location = (1.36, 0.10, 0)
            o.rotation_euler = (0, 0, math.radians(-16))
        for o in (objs["CableLink"], glows["cableglow"]):
            o.location = (-1.6, -0.2, 0.5)
        return info

    info["device"] = use_gpu()
    out = {}
    everything = list(objs.values()) + list(glows.values())
    labels = {"upper": "nine_upper", "lower": "nine_lower", "LeverBase": "nine_lever", "CableLink": "nine_cable"}
    for name in labels:
        unwrap(objs[name], small=("cavity",))
        size = 1024 if name == "CableLink" else ATLAS
        pair = (objs["upper"], objs["lower"])
        for o in everything:
            o.hide_render = not (o is objs[name] or (name in ("upper", "lower") and o in pair))
        out[name] = baked_material(labels[name], *bake(objs[name], labels[name], sh, size, size // 2))
    for o in everything:
        o.hide_render = False

    body = join(split_nodes(objs["upper"], upper, out["upper"]) + split_nodes(objs["lower"], lower, out["lower"]), "NineConsole")
    lit = join(split_nodes(glows["glow"], glow, None), "Glow")
    select_only(lit)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.separate(type="MATERIAL")
    bpy.ops.object.mode_set(mode="OBJECT")
    lights = [o for o in bpy.context.scene.objects if o.name.startswith("Glow")]
    for o in lights:
        o.name = o.data.name = {"nine_glow_cyan": "GlowCyan", "nine_glow_amber": "GlowAmber"}[o.data.materials[0].name]
    screen = quad("Screen", screen_frame(0, 0, -0.006), octagon(SCREEN_W, SCREEN_H, SCREEN_CUT), SCREEN_W, SCREEN_H, picture_material("nine_screen", screen_picture(), 1.3))
    pad_mat = picture_material("nine_pad", pad_picture(), 1.2)
    pads = [quad(n, desk_frame(x, 0.145, 0.003), octagon(0.290, 0.222, 0.016), 0.290, 0.222, pad_mat) for n, x in (("PadL", -0.615), ("PadR", 0.615))]
    tray = quad("Tray", desk_frame(0, 0.245, 0.0035), octagon(0.424, 0.100, 0.012), 0.424, 0.100, glow_material("nine_glow_tray", (0.10, 0.48, 0.72), 1.0))
    console_objs = [body, screen, tray] + pads + lights

    lever = split_nodes(objs["LeverBase"], lp, out["LeverBase"], {"Lever": AXLE})
    lever += split_nodes(glows["leverglow"], lg, None, {"BeaconDome": (-0.115, 0.105, 0.660), "BeaconCore": (-0.115, 0.105, 0.660)})
    cable = split_nodes(objs["CableLink"], cp, out["CableLink"], {"CableHead": (0.2, 0, 0)})
    cable_glow = split_nodes(glows["cableglow"], cg, None, {"CableHead": (0.2, 0, 0)})
    for o in everything:
        hide(o)
    rename(lever)
    for o in lever:
        if o.name.startswith("Shard_") or o.name == "Lamp":
            c = sum((v.co for v in o.data.vertices), Vector()) / len(o.data.vertices)
            o.data.transform(Matrix.Translation(-c))
            o.location = c
    pairs = [[o for o in cable + cable_glow if o.name.split("node_", 1)[-1].startswith(n)] for n in ("CableLink", "CableHead")]
    plain = pairs[0][0].copy()
    plain.data = plain.data.copy()
    bpy.context.scene.collection.objects.link(plain)
    lit_link = join(pairs[0], "CableLinkLit")
    plain.name = plain.data.name = "CableLink"
    head = join(pairs[1], "CableHead")
    head.location = (0, 0, 0)
    cab = [plain, lit_link, head]

    ASSETS.mkdir(parents=True, exist_ok=True)
    info["console"] = {"triangles": tris(console_objs), "bytes": export(ASSETS / "nine_console.glb", console_objs), "nodes": [o.name for o in console_objs]}
    info["lever"] = {"triangles": tris(lever), "bytes": export(ASSETS / "nine_lever.glb", lever), "nodes": [o.name for o in lever]}
    info["cable"] = {"triangles": {o.name: tris([o]) for o in cab}, "bytes": export(ASSETS / "nine_cable.glb", cab), "nodes": [o.name for o in cab]}

    def gl(v):
        return [round(v.x, 4), round(v.z, 4), round(-v.y, 4)]

    def box(center, size):
        return {"center": [round(c, 4) for c in center], "size": [round(c, 4) for c in size]}

    def bounds(o):
        """The object's mesh in its own frame (its pivot at the origin), as a glTF box."""
        lo = [min(v.co[k] for v in o.data.vertices) for k in range(3)]
        hi = [max(v.co[k] for v in o.data.vertices) for k in range(3)]
        mid = Vector([(a + b) / 2 for a, b in zip(lo, hi)])
        return box(gl(mid), (hi[0] - lo[0], hi[2] - lo[2], hi[1] - lo[1]))

    by_name = {o.name: o for o in lever}
    facts = {
        "version": 2,
        "frame": "glTF: meters, y up, the player at +z; each model's pivot on the floor under its middle",
        "files": {"console": "nine_console.glb", "lever": "nine_lever.glb", "cable": "nine_cable.glb", "glyphs": "nine_glyphs.json"},
        "nodes": {
            "screen": "Screen", "padL": "PadL", "padR": "PadR", "lever": "Lever", "lamp": "Lamp", "beacon": "BeaconCore", "pane": "Pane",
            "link": "CableLink", "linkLit": "CableLinkLit", "head": "CableHead",
        },
        "lights": ["nine_glow_cyan", "nine_glow_amber", "nine_glow_tray", "nine_pad"],
        "shards": sorted(o.name for o in lever if o.name.startswith("Shard_")),
        # The gesture boxes: the pads' in the console's frame, the pane's in the lever model's, the handle's in the Lever node's.
        "targets": {
            "padL": box(gl(desk_frame(-0.615, 0.145, 0.003).translation), (0.29, 0.06, 0.222)),
            "padR": box(gl(desk_frame(0.615, 0.145, 0.003).translation), (0.29, 0.06, 0.222)),
            "pane": bounds(by_name["Pane"]),
            "lever": bounds(by_name["Lever"]),
        },
        "screen": {"center": gl(screen_frame(0, 0, -0.006).translation), "size": [SCREEN_W, SCREEN_H], "leanDeg": round(math.degrees(SCREEN_LEAN), 3), "cut": SCREEN_CUT},
        "pads": {"size": [0.29, 0.222], "left": gl(desk_frame(-0.615, 0.145, 0.003).translation), "right": gl(desk_frame(0.615, 0.145, 0.003).translation)},
        "lever": {"axle": gl(AXLE), "restDeg": LEVER_REST, "throwDeg": LEVER_THROW, "handle": gl(AXLE + Vector((0, 0, 0.222))), "strike": [0.045, 0.9, 0.225]},
        "cable": {"pitch": pitch, "headLength": 0.156},
        "triangles": {k: info[k]["triangles"] for k in ("console", "lever", "cable")},
    }
    (ASSETS / "stopword.json").write_text(json.dumps(facts, indent=2) + "\n", encoding="utf-8", newline="\n")
    (ASSETS / "nine_glyphs.json").write_text(GLYPHS.read_text(encoding="utf-8"), encoding="utf-8", newline="\n")
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT_DIR / "nine_console.blend"), compress=True)
    (OUT_DIR / "nine_console.blend1").unlink(missing_ok=True)
    return info


if __name__ == "__main__":
    print(json.dumps(build(), indent=1))
