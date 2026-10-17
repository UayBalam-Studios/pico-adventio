#!/usr/bin/env python3
"""Writes the placeholder prop models (PRD §6.6) as binary glTF 2.0 files.

Python 3 standard library only. Every model is 1.0 unit tall with its pivot at the bottom center and is built
from boxes, 16-segment cylinders and 16-segment cones, one material per part (baseColorFactor, metallic 0,
roughness 0.9). Part transforms are baked into the vertices.

Usage:
    python3 tools/gen_placeholder_props.py --out app/src/main/assets/props
    python3 tools/gen_placeholder_props.py --out app/src/main/assets/props --unlit --ids pine_tree
    python3 tools/gen_placeholder_props.py --out app/src/main/assets/props --self-test
    python3 tools/gen_placeholder_props.py --out app/src/main/assets/props --catalog app/src/main/assets/props/catalog.json

--unlit writes PH_<id>_unlit.glb with KHR_materials_unlit. --catalog writes props/catalog.json (§6.6) from the same
table, or merges into an existing one, which the content editor manages: its entries are kept, recipe props get their
PH_ name back, and missing recipe props are added. --self-test re-reads every PH_*.glb in --out: glTF
magic, version 2, chunk lengths, at most 1000 triangles, and the measured half-width (the largest horizontal
distance from the pivot ÷ the height) within ±0.02 of the table's halfWidthFrac.
"""

import argparse
import json
import math
import os
import struct
import sys

SEGMENTS = 16
MAX_TRIANGLES = 1000
HALF_WIDTH_TOLERANCE = 0.02
ROUGHNESS = 0.9

# The recipe gives a different half-width than the §6.6 table; reported in docs/PROGRESS.md (Phase 1).
# The table value is larger than the model, so FR-24's fit rule stays on the safe side.
KNOWN_TABLE_MISMATCHES = {
    "console_pillar": "table 0.28; the recipe's 0.40 x 0.30 body puts its corners at 0.25",
}

# Parts: ("box", w, h, d) | ("cylinder", r, h) | ("cone", r, h), with "y" (base height), "x" (center offset),
# "yaw" (degrees about +Y) and "tilt" ("left" | "right" | "back", degrees, about the part's base).
CATALOG = {
    "pine_tree": {
        "heightDp": 760,
        "halfWidthFrac": 0.30,
        "parts": [
            {"shape": ("cylinder", 0.04, 0.20), "color": "#5A3A22"},
            {"shape": ("cone", 0.30, 0.40), "y": 0.15, "color": "#2E5E3A"},
            {"shape": ("cone", 0.24, 0.35), "y": 0.40, "color": "#2E5E3A"},
            {"shape": ("cone", 0.17, 0.35), "y": 0.65, "color": "#2E5E3A"},
        ],
    },
    "rock_cluster": {
        "heightDp": 180,
        "halfWidthFrac": 1.10,
        "parts": [
            {"shape": ("box", 1.0, 1.0, 0.9), "color": "#6B6B6B"},
            {"shape": ("box", 0.7, 0.7, 0.6), "x": 0.65, "yaw": 25, "color": "#6B6B6B"},
            {"shape": ("box", 0.6, 0.5, 0.5), "x": -0.6, "yaw": -30, "color": "#6B6B6B"},
        ],
    },
    "crystal_cluster": {
        "heightDp": 300,
        "halfWidthFrac": 0.26,
        "parts": [
            {"shape": ("cone", 0.10, 1.0), "color": "#7FD6E8"},
            {"shape": ("cone", 0.08, 0.75), "tilt": ("left", 20), "color": "#7FD6E8"},
            {"shape": ("cone", 0.07, 0.6), "tilt": ("right", 25), "color": "#7FD6E8"},
            {"shape": ("cone", 0.06, 0.5), "tilt": ("back", 15), "color": "#7FD6E8"},
        ],
    },
    "console_pillar": {
        "heightDp": 420,
        "halfWidthFrac": 0.28,
        "parts": [
            {"shape": ("box", 0.40, 0.80, 0.30), "color": "#2B3440"},
            {"shape": ("box", 0.36, 0.20, 0.02), "y": 0.80, "tilt": ("back", 30), "color": "#4FA3D9"},
        ],
    },
    "antenna_mast": {
        "heightDp": 860,
        "halfWidthFrac": 0.20,
        "parts": [
            {"shape": ("cylinder", 0.02, 1.0), "color": "#9AA3AD"},
            {"shape": ("box", 0.40, 0.02, 0.02), "y": 0.55, "color": "#9AA3AD"},
            {"shape": ("box", 0.30, 0.02, 0.02), "y": 0.72, "color": "#9AA3AD"},
            {"shape": ("box", 0.20, 0.02, 0.02), "y": 0.88, "color": "#9AA3AD"},
        ],
    },
    "cargo_crate": {
        "heightDp": 240,
        "halfWidthFrac": 0.83,
        "parts": [
            {"shape": ("box", 1.3, 1.0, 1.0), "color": "#8A6D3B"},
            {"shape": ("box", 1.32, 0.06, 1.02), "y": 0.94, "color": "#6E5530"},
        ],
    },
    "light_post": {
        "heightDp": 780,
        "halfWidthFrac": 0.09,
        "parts": [
            {"shape": ("cylinder", 0.03, 1.0), "color": "#2B2B2B"},
            {"shape": ("box", 0.06, 0.60, 0.06), "y": 0.35, "x": 0.05, "color": "#E048C8"},
        ],
    },
    "oil_barrel": {
        "heightDp": 260,
        "halfWidthFrac": 0.34,
        "parts": [
            {"shape": ("cylinder", 0.33, 1.0), "color": "#3E6E4E"},
            {"shape": ("cylinder", 0.34, 0.03), "y": 0.30, "color": "#2A4A34"},
            {"shape": ("cylinder", 0.34, 0.03), "y": 0.70, "color": "#2A4A34"},
        ],
    },
    "road_barrier": {
        "heightDp": 220,
        "halfWidthFrac": 1.00,
        "parts": [
            {"shape": ("box", 0.10, 1.0, 0.30), "x": -0.80, "color": "#5A5A5A"},
            {"shape": ("box", 0.10, 1.0, 0.30), "x": 0.80, "color": "#5A5A5A"},
            {"shape": ("box", 2.0, 0.40, 0.08), "y": 0.50, "color": "#D9643A"},
        ],
    },
    "lantern_post": {
        "heightDp": 720,
        "halfWidthFrac": 0.10,
        "parts": [
            {"shape": ("cylinder", 0.03, 0.85), "color": "#2B2B2B"},
            {"shape": ("box", 0.14, 0.18, 0.14), "y": 0.82, "color": "#F2C14E"},
        ],
    },
}


# ---------- vector helpers ----------

def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def normalize(v):
    length = math.sqrt(dot(v, v))
    return (v[0] / length, v[1] / length, v[2] / length) if length > 0 else (0.0, 1.0, 0.0)


class Mesh:
    """Positions, normals and triangle indices of one part, in the part's local space (base center at origin)."""

    def __init__(self):
        self.positions = []
        self.normals = []
        self.indices = []

    def vertex(self, position, normal):
        self.positions.append(position)
        self.normals.append(normalize(normal))
        return len(self.positions) - 1

    def triangle(self, a, b, c, outward):
        """Adds a triangle wound counter-clockwise as seen from the side [outward] points to (glTF front face)."""
        pa, pb, pc = self.positions[a], self.positions[b], self.positions[c]
        if dot(cross(sub(pb, pa), sub(pc, pa)), outward) < 0:
            b, c = c, b
        self.indices.extend((a, b, c))

    def flat_quad(self, corners, normal):
        ids = [self.vertex(p, normal) for p in corners]
        self.triangle(ids[0], ids[1], ids[2], normal)
        self.triangle(ids[0], ids[2], ids[3], normal)


def box(w, h, d):
    mesh = Mesh()
    x, z = w / 2, d / 2
    faces = [
        ((1, 0, 0), [(x, 0, -z), (x, h, -z), (x, h, z), (x, 0, z)]),
        ((-1, 0, 0), [(-x, 0, z), (-x, h, z), (-x, h, -z), (-x, 0, -z)]),
        ((0, 1, 0), [(-x, h, -z), (-x, h, z), (x, h, z), (x, h, -z)]),
        ((0, -1, 0), [(-x, 0, z), (-x, 0, -z), (x, 0, -z), (x, 0, z)]),
        ((0, 0, 1), [(-x, 0, z), (x, 0, z), (x, h, z), (-x, h, z)]),
        ((0, 0, -1), [(x, 0, -z), (-x, 0, -z), (-x, h, -z), (x, h, -z)]),
    ]
    for normal, corners in faces:
        mesh.flat_quad(corners, normal)
    return mesh


def ring(r, y):
    return [(r * math.cos(2 * math.pi * i / SEGMENTS), y, r * math.sin(2 * math.pi * i / SEGMENTS)) for i in range(SEGMENTS)]


def cap(mesh, r, y, normal):
    center = mesh.vertex((0.0, y, 0.0), normal)
    rim = [mesh.vertex(p, normal) for p in ring(r, y)]
    for i in range(SEGMENTS):
        mesh.triangle(center, rim[i], rim[(i + 1) % SEGMENTS], normal)


def cylinder(r, h):
    mesh = Mesh()
    bottom, top = ring(r, 0.0), ring(r, h)
    for i in range(SEGMENTS):
        j = (i + 1) % SEGMENTS
        ni, nj = (bottom[i][0], 0.0, bottom[i][2]), (bottom[j][0], 0.0, bottom[j][2])
        a, b = mesh.vertex(bottom[i], ni), mesh.vertex(bottom[j], nj)
        c, d = mesh.vertex(top[j], nj), mesh.vertex(top[i], ni)
        outward = normalize((ni[0] + nj[0], 0.0, ni[2] + nj[2]))
        mesh.triangle(a, b, c, outward)
        mesh.triangle(a, c, d, outward)
    cap(mesh, r, 0.0, (0, -1, 0))
    cap(mesh, r, h, (0, 1, 0))
    return mesh


def cone(r, h):
    mesh = Mesh()
    base = ring(r, 0.0)
    apex = (0.0, h, 0.0)
    for i in range(SEGMENTS):
        p, q = base[i], base[(i + 1) % SEGMENTS]
        normal = normalize(cross(sub(q, p), sub(apex, p)))
        mid = ((p[0] + q[0]) / 2, 0.0, (p[2] + q[2]) / 2)
        if dot(normal, mid) < 0:
            normal = (-normal[0], -normal[1], -normal[2])
        mesh.triangle(mesh.vertex(p, normal), mesh.vertex(q, normal), mesh.vertex(apex, normal), normal)
    cap(mesh, r, 0.0, (0, -1, 0))
    return mesh


def rotation(part):
    """3×3 rotation of a part: tilt about its base first, then yaw."""
    tilt = part.get("tilt")
    if tilt is None:
        tilt_m = ((1, 0, 0), (0, 1, 0), (0, 0, 1))
    else:
        direction, degrees = tilt
        # glTF: +Y up, the front faces +Z, so the viewer's left is -X and "back" is -Z.
        if direction in ("left", "right"):
            a = math.radians(degrees if direction == "left" else -degrees)
            c, s = math.cos(a), math.sin(a)
            tilt_m = ((c, -s, 0), (s, c, 0), (0, 0, 1))
        elif direction == "back":
            a = math.radians(-degrees)
            c, s = math.cos(a), math.sin(a)
            tilt_m = ((1, 0, 0), (0, c, -s), (0, s, c))
        else:
            raise ValueError("unknown tilt %r" % direction)
    a = math.radians(part.get("yaw", 0))
    c, s = math.cos(a), math.sin(a)
    yaw_m = ((c, 0, s), (0, 1, 0), (-s, 0, c))
    return tuple(tuple(sum(yaw_m[i][k] * tilt_m[k][j] for k in range(3)) for j in range(3)) for i in range(3))


def apply(m, v):
    return tuple(m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2] for i in range(3))


def build_part(part):
    kind, *dims = part["shape"]
    mesh = {"box": box, "cylinder": cylinder, "cone": cone}[kind](*dims)
    m = rotation(part)
    offset = (part.get("x", 0.0), part.get("y", 0.0), 0.0)
    positions = [tuple(r + o for r, o in zip(apply(m, p), offset)) for p in mesh.positions]
    normals = [normalize(apply(m, n)) for n in mesh.normals]
    return positions, normals, mesh.indices


# ---------- glTF writer ----------

def hex_to_linear_rgba(color):
    """sRGB hex → linear baseColorFactor (glTF factors are linear)."""
    rgb = [int(color[i : i + 2], 16) / 255.0 for i in (1, 3, 5)]
    linear = [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in rgb]
    return [round(c, 6) for c in linear] + [1.0]


def pad4(data, filler):
    return data + filler * ((4 - len(data) % 4) % 4)


def build_glb(prop_id, spec, unlit):
    buffer = bytearray()
    buffer_views, accessors, materials, primitives = [], [], [], []

    def add_view(data, target):
        nonlocal buffer
        buffer = bytearray(pad4(bytes(buffer), b"\x00"))
        buffer_views.append({"buffer": 0, "byteOffset": len(buffer), "byteLength": len(data), "target": target})
        buffer.extend(data)
        return len(buffer_views) - 1

    for index, part in enumerate(spec["parts"]):
        positions, normals, indices = build_part(part)
        pos_view = add_view(b"".join(struct.pack("<3f", *p) for p in positions), 34962)
        nrm_view = add_view(b"".join(struct.pack("<3f", *n) for n in normals), 34962)
        idx_view = add_view(struct.pack("<%dH" % len(indices), *indices), 34963)
        accessors.append(
            {
                "bufferView": pos_view,
                "componentType": 5126,
                "count": len(positions),
                "type": "VEC3",
                "min": [min(p[i] for p in positions) for i in range(3)],
                "max": [max(p[i] for p in positions) for i in range(3)],
            }
        )
        accessors.append({"bufferView": nrm_view, "componentType": 5126, "count": len(normals), "type": "VEC3"})
        accessors.append({"bufferView": idx_view, "componentType": 5123, "count": len(indices), "type": "SCALAR"})
        material = {
            "name": "%s_part%d" % (prop_id, index),
            "pbrMetallicRoughness": {
                "baseColorFactor": hex_to_linear_rgba(part["color"]),
                "metallicFactor": 0.0,
                "roughnessFactor": ROUGHNESS,
            },
        }
        if unlit:
            material["extensions"] = {"KHR_materials_unlit": {}}
        materials.append(material)
        base = len(accessors) - 3
        primitives.append({"attributes": {"POSITION": base, "NORMAL": base + 1}, "indices": base + 2, "material": index, "mode": 4})

    buffer = bytearray(pad4(bytes(buffer), b"\x00"))
    gltf = {
        "asset": {"version": "2.0", "generator": "Adventio tools/gen_placeholder_props.py"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"name": "PH_" + prop_id, "mesh": 0}],
        "meshes": [{"name": "PH_" + prop_id, "primitives": primitives}],
        "materials": materials,
        "accessors": accessors,
        "bufferViews": buffer_views,
        "buffers": [{"byteLength": len(buffer)}],
    }
    if unlit:
        gltf["extensionsUsed"] = ["KHR_materials_unlit"]
    json_chunk = pad4(json.dumps(gltf, separators=(",", ":")).encode("utf-8"), b" ")
    bin_chunk = bytes(buffer)
    total = 12 + 8 + len(json_chunk) + 8 + len(bin_chunk)
    return b"".join(
        [
            struct.pack("<4sII", b"glTF", 2, total),
            struct.pack("<I4s", len(json_chunk), b"JSON"),
            json_chunk,
            struct.pack("<I4s", len(bin_chunk), b"BIN\x00"),
            bin_chunk,
        ]
    )


def file_name(prop_id, unlit):
    return "PH_%s%s.glb" % (prop_id, "_unlit" if unlit else "")


# ---------- self-test ----------

def read_glb(path):
    with open(path, "rb") as f:
        data = f.read()
    magic, version, length = struct.unpack_from("<4sII", data, 0)
    if magic != b"glTF":
        raise ValueError("bad magic %r" % magic)
    if version != 2:
        raise ValueError("version %d, expected 2" % version)
    if length != len(data):
        raise ValueError("header length %d, file has %d bytes" % (length, len(data)))
    json_len, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or json_len % 4 or 20 + json_len > len(data):
        raise ValueError("bad JSON chunk")
    gltf = json.loads(data[20 : 20 + json_len].decode("utf-8"))
    offset = 20 + json_len
    bin_len, bin_type = struct.unpack_from("<I4s", data, offset)
    if bin_type != b"BIN\x00" or bin_len % 4 or offset + 8 + bin_len != len(data):
        raise ValueError("bad BIN chunk")
    if gltf["buffers"][0]["byteLength"] > bin_len:
        raise ValueError("buffer longer than the BIN chunk")
    return gltf, data[offset + 8 : offset + 8 + bin_len]


def measure(gltf, binary):
    triangles = 0
    half_width = 0.0
    top = 0.0
    for mesh in gltf["meshes"]:
        for primitive in mesh["primitives"]:
            triangles += gltf["accessors"][primitive["indices"]]["count"] // 3
            accessor = gltf["accessors"][primitive["attributes"]["POSITION"]]
            view = gltf["bufferViews"][accessor["bufferView"]]
            start = view.get("byteOffset", 0) + accessor.get("byteOffset", 0)
            for i in range(accessor["count"]):
                x, y, z = struct.unpack_from("<3f", binary, start + 12 * i)
                half_width = max(half_width, math.hypot(x, z))
                top = max(top, y)
    return triangles, half_width, top


def self_test(out_dir):
    failures = 0
    names = sorted(n for n in os.listdir(out_dir) if n.startswith("PH_") and n.endswith(".glb"))
    if not names:
        print("self-test: no PH_*.glb in %s" % out_dir)
        return 1
    for name in names:
        prop_id = name[3:-4]
        if prop_id.endswith("_unlit"):
            prop_id = prop_id[: -len("_unlit")]
        spec = CATALOG.get(prop_id)
        try:
            gltf, binary = read_glb(os.path.join(out_dir, name))
            triangles, half_width, top = measure(gltf, binary)
        except (ValueError, KeyError, struct.error) as error:
            print("FAIL %s: %s" % (name, error))
            failures += 1
            continue
        problems = []
        if triangles > MAX_TRIANGLES:
            problems.append("%d triangles > %d" % (triangles, MAX_TRIANGLES))
        if spec is None:
            problems.append("not in the §6.6 table")
        status = "ok"
        if spec is not None and abs(half_width / top - spec["halfWidthFrac"]) > HALF_WIDTH_TOLERANCE:
            known = KNOWN_TABLE_MISMATCHES.get(prop_id)
            if known is None:
                problems.append("half-width %.3f, table %.2f" % (half_width / top, spec["halfWidthFrac"]))
            else:
                status = "WARN (%s)" % known
        if problems:
            print("FAIL %s: %s" % (name, "; ".join(problems)))
            failures += 1
        else:
            print("%s %s: triangles=%d height=%.3f half_width=%.3f table=%.2f" % (status, name, triangles, top, half_width / top, spec["halfWidthFrac"]))
    print("self-test: %d file(s), %d failure(s)" % (len(names), failures))
    return 1 if failures else 0


def write_catalog(path):
    """props/catalog.json (§6.6). A new file gets every recipe here. An existing one is merged: the content editor
    manages it (measured widths, display heights, props added there), so its entries stay as they are, except that a
    recipe prop gets its PH_ placeholder name back; recipe props it lacks are added at the end."""
    catalog = {"version": 1, "props": []}
    if os.path.isfile(path):
        with open(path, encoding="utf-8") as f:
            catalog = json.load(f)
    present = {item.get("id"): item for item in catalog["props"]}
    added = 0
    for prop_id, spec in CATALOG.items():
        if prop_id in present:
            present[prop_id]["ph"] = file_name(prop_id, False)
            continue
        catalog["props"].append(
            {"id": prop_id, "heightDp": spec["heightDp"], "halfWidthFrac": spec["halfWidthFrac"], "file": prop_id + ".glb", "ph": file_name(prop_id, False)}
        )
        added += 1
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(catalog, f, indent=2)
        f.write("\n")
    print("wrote %s (%d props, %d added)" % (path, len(catalog["props"]), added))


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", required=True, help="output directory, e.g. app/src/main/assets/props")
    parser.add_argument("--unlit", action="store_true", help="write PH_<id>_unlit.glb with KHR_materials_unlit")
    parser.add_argument("--ids", help="comma-separated prop ids (default: all 10)")
    parser.add_argument("--self-test", action="store_true", help="only re-read and check the PH_*.glb files in --out")
    parser.add_argument("--catalog", help="only write (or merge into) the props catalog JSON at this path")
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test(args.out)
    if args.catalog:
        write_catalog(args.catalog)
        return 0
    ids = args.ids.split(",") if args.ids else list(CATALOG)
    unknown = [i for i in ids if i not in CATALOG]
    if unknown:
        parser.error("unknown prop id(s): %s" % ", ".join(unknown))
    os.makedirs(args.out, exist_ok=True)
    for prop_id in ids:
        path = os.path.join(args.out, file_name(prop_id, args.unlit))
        data = build_glb(prop_id, CATALOG[prop_id], args.unlit)
        with open(path, "wb") as f:
            f.write(data)
        print("wrote %s (%d bytes)" % (path, len(data)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
