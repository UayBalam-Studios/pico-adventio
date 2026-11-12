"""Reads a binary glTF (.glb) without third-party code: the container, what the PICO loader accepts, triangles,
textures, the model's bounds and its named parts (what a swing can name). `normalize` fits a model to the app's prop
convention. Neither raises on bad input.

The convention (PRD §6.6): a prop model is 1.0 unit tall with its pivot at the bottom center, because PropRenderer
scales it by heightDp × meters-per-dp. `halfWidthFrac` is the largest horizontal distance from the pivot ÷ the
height, so FR-24's fit rule holds at any yaw.

Bounds come from the vertices when POSITION can be read (float or quantized, not sparse, not Draco or meshopt
compressed), and otherwise from each accessor's required min/max corners, which is larger but never smaller.
"""
import base64
import json
import math
import re
import struct

import config
import imageinfo

MAGIC = b"glTF"
LFS_POINTER = b"version https://git-lfs.github.com/spec/v1"
JSON_CHUNK = 0x4E4F534A
BIN_CHUNK = 0x004E4942
WRAPPER_NAME = "adventio_normalize"

# PICO Spatial SDK 6.1, "Supported model formats": the glTF extensions its loader supports.
SUPPORTED_EXTENSIONS = frozenset(
    {
        "KHR_materials_pbrSpecularGlossiness",
        "KHR_materials_unlit",
        "KHR_materials_sheen",
        "KHR_materials_clearcoat",
        "KHR_materials_ior",
        "KHR_materials_emissive_strength",
        "KHR_texture_transform",
        "KHR_texture_basisu",
        "EXT_texture_webp",
        "KHR_draco_mesh_compression",
        "KHR_mesh_quantization",
        "EXT_meshopt_compression",
        "EXT_mesh_gpu_instancing",
        "KHR_animation_pointer",
    }
)
# The same page: primitives the loader can't draw.
UNSUPPORTED_MODES = {0: "POINTS", 1: "LINES", 2: "LINE_LOOP", 3: "LINE_STRIP"}
TRIANGLES, TRIANGLE_STRIP, TRIANGLE_FAN = 4, 5, 6
# componentType -> (struct code, bytes, divisor when normalized)
COMPONENTS = {
    5120: ("b", 1, 127.0),
    5121: ("B", 1, 255.0),
    5122: ("h", 2, 32767.0),
    5123: ("H", 2, 65535.0),
    5125: ("I", 4, None),
    5126: ("f", 4, None),
}
IDENTITY = (1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0)


class _Bad(Exception):
    pass


# ---------- container ----------

def _container(data):
    """(gltf, bin bytes, end of the JSON chunk); raises _Bad."""
    if data.startswith(LFS_POINTER):
        raise _Bad("a Git LFS pointer file, not the model itself (run `git lfs pull`)")
    if len(data) < 20:
        raise _Bad("too short to be a .glb file")
    magic, version, length = struct.unpack_from("<4sII", data, 0)
    if magic != MAGIC:
        raise _Bad("not a binary glTF (.glb) file")
    if version != 2:
        raise _Bad(f"glTF version {version}; the app needs version 2")
    if length != len(data):
        raise _Bad(f"the header says {length} bytes but the file has {len(data)} (cut short?)")
    chunk_len, chunk_type = struct.unpack_from("<II", data, 12)
    if chunk_type != JSON_CHUNK or 20 + chunk_len > length:
        raise _Bad("the first chunk isn't the glTF JSON")
    try:
        gltf = json.loads(data[20 : 20 + chunk_len].decode("utf-8"))
    except (UnicodeDecodeError, ValueError) as e:
        raise _Bad(f"the glTF JSON can't be read ({e.__class__.__name__})") from e
    if not isinstance(gltf, dict):
        raise _Bad("the glTF JSON isn't an object")
    json_end = 20 + chunk_len
    binary = b""
    offset = json_end
    while offset + 8 <= length:
        size, kind = struct.unpack_from("<II", data, offset)
        if offset + 8 + size > length:
            raise _Bad("a chunk runs past the end of the file")
        if kind == BIN_CHUNK and not binary:
            binary = data[offset + 8 : offset + 8 + size]
        offset += 8 + size
    return gltf, binary, json_end


def _list(gltf, key):
    value = gltf.get(key)
    return value if isinstance(value, list) else []


# ---------- transforms ----------

def _mul(a, b):
    """4x4 column-major a × b."""
    return tuple(sum(a[k * 4 + r] * b[c * 4 + k] for k in range(4)) for c in range(4) for r in range(4))


def _trs(node):
    if isinstance(node.get("matrix"), list) and len(node["matrix"]) == 16:
        return tuple(float(v) for v in node["matrix"])
    tx, ty, tz = (node.get("translation") or [0, 0, 0])[:3]
    qx, qy, qz, qw = (node.get("rotation") or [0, 0, 0, 1])[:4]
    sx, sy, sz = (node.get("scale") or [1, 1, 1])[:3]
    rotation = (
        1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy + qz * qw), 2 * (qx * qz - qy * qw), 0.0,
        2 * (qx * qy - qz * qw), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz + qx * qw), 0.0,
        2 * (qx * qz + qy * qw), 2 * (qy * qz - qx * qw), 1 - 2 * (qx * qx + qy * qy), 0.0,
        0.0, 0.0, 0.0, 1.0,
    )  # fmt: skip
    scaled = tuple(rotation[i] * (sx, sy, sz, 1.0)[i // 4] for i in range(16))
    return scaled[:12] + (float(tx), float(ty), float(tz), 1.0)


def _apply(m, x, y, z):
    return (
        m[0] * x + m[4] * y + m[8] * z + m[12],
        m[1] * x + m[5] * y + m[9] * z + m[13],
        m[2] * x + m[6] * y + m[10] * z + m[14],
    )


def _scene_index(gltf):
    """The default scene (`scene`, else the first), or None when the file has no scenes."""
    scenes = _list(gltf, "scenes")
    if not scenes:
        return None
    index = gltf.get("scene", 0)
    index = index if isinstance(index, int) and 0 <= index < len(scenes) else 0
    return index if isinstance(scenes[index], dict) else None


def _scene_roots(gltf):
    nodes = _list(gltf, "nodes")
    scene = _scene_index(gltf)
    if scene is not None:
        return [n for n in gltf["scenes"][scene].get("nodes", []) if isinstance(n, int) and 0 <= n < len(nodes)]
    children = {c for n in nodes if isinstance(n, dict) for c in n.get("children", [])}
    return [i for i in range(len(nodes)) if i not in children]


def _part_names(gltf):
    """The names of the default scene's nodes, in scene order and repeats included, without the editor's own root:
    the parts a swing can name (2026-10-22; the app finds a part with `findEntity`, the first one of that name)."""
    nodes = _list(gltf, "nodes")
    names, seen = [], set()
    stack = list(reversed(_scene_roots(gltf)))
    while stack:
        index = stack.pop()
        if index in seen or not isinstance(nodes[index], dict):
            continue
        seen.add(index)
        node = nodes[index]
        name = node.get("name")
        if isinstance(name, str) and name and name != WRAPPER_NAME:
            names.append(name)
        stack.extend(c for c in reversed(node.get("children", [])) if isinstance(c, int) and 0 <= c < len(nodes))
    return names


def natural_key(name):
    """part_2 before part_10."""
    return [(0, int(t), "") if t.isdigit() else (1, 0, t) for t in re.split(r"(\d+)", name) if t]


def _mesh_instances(gltf):
    """(mesh index, world matrix, node) for every node with a mesh in the default scene."""
    nodes = _list(gltf, "nodes")
    out, seen = [], set()
    stack = [(i, IDENTITY) for i in _scene_roots(gltf)]
    while stack:
        index, parent = stack.pop()
        if index in seen or not isinstance(nodes[index], dict):
            continue
        seen.add(index)
        node = nodes[index]
        world = _mul(parent, _trs(node))
        if isinstance(node.get("mesh"), int):
            out.append((node["mesh"], world, node))
        for child in node.get("children", []):
            if isinstance(child, int) and 0 <= child < len(nodes):
                stack.append((child, world))
    return out


# ---------- geometry ----------

def _positions(gltf, binary, accessor):
    """Local POSITION vertices, or None when they can't be read here (compressed, sparse or external)."""
    if accessor.get("sparse") or accessor.get("type") != "VEC3":
        return None
    view_index = accessor.get("bufferView")
    views = _list(gltf, "bufferViews")
    if not isinstance(view_index, int) or not 0 <= view_index < len(views):
        return None
    view = views[view_index]
    if (view.get("extensions") or {}).get("EXT_meshopt_compression") or view.get("buffer", 0) != 0 or not binary:
        return None
    component = COMPONENTS.get(accessor.get("componentType"))
    count = accessor.get("count", 0)
    if component is None or component[0] == "I" or not count:
        return None
    code, width, divisor = component
    stride = view.get("byteStride") or 3 * width
    start = view.get("byteOffset", 0) + accessor.get("byteOffset", 0)
    if start + stride * (count - 1) + 3 * width > len(binary):
        return None
    fmt = "<3" + code
    if stride == 3 * width:
        values = struct.iter_unpack(fmt, binary[start : start + count * stride])
    else:
        values = (struct.unpack_from(fmt, binary, start + i * stride) for i in range(count))
    if accessor.get("normalized") and divisor:
        return ((max(x / divisor, -1.0), max(y / divisor, -1.0), max(z / divisor, -1.0)) for x, y, z in values)
    return values


def _corners(accessor):
    lo, hi = accessor.get("min"), accessor.get("max")
    if not (isinstance(lo, list) and isinstance(hi, list) and len(lo) >= 3 and len(hi) >= 3):
        return None
    component = COMPONENTS.get(accessor.get("componentType"))
    if accessor.get("normalized") and component and component[2]:
        lo = [v / component[2] for v in lo]
        hi = [v / component[2] for v in hi]
    return [(x, y, z) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]


def _triangles(gltf, primitive):
    accessors = _list(gltf, "accessors")
    mode = primitive.get("mode", TRIANGLES)
    source = primitive.get("indices")
    if not isinstance(source, int):
        source = (primitive.get("attributes") or {}).get("POSITION")
    if not isinstance(source, int) or not 0 <= source < len(accessors):
        return 0
    count = accessors[source].get("count", 0)
    if mode == TRIANGLES:
        return count // 3
    if mode in (TRIANGLE_STRIP, TRIANGLE_FAN):
        return max(count - 2, 0)
    return 0


def _vertex_sets(gltf, binary, instances):
    """(world matrix, local points, exact) per primitive."""
    meshes = _list(gltf, "meshes")
    accessors = _list(gltf, "accessors")
    for mesh_index, world, _ in instances:
        if not 0 <= mesh_index < len(meshes):
            continue
        for primitive in meshes[mesh_index].get("primitives", []):
            position = (primitive.get("attributes") or {}).get("POSITION")
            if not isinstance(position, int) or not 0 <= position < len(accessors):
                continue
            accessor = accessors[position]
            compressed = "KHR_draco_mesh_compression" in (primitive.get("extensions") or {})
            points = None if compressed else _positions(gltf, binary, accessor)
            if points is not None:
                yield world, points, True
            else:
                corners = _corners(accessor)
                if corners:
                    yield world, corners, False


def _measure(gltf, binary):
    """Bounds over the default scene: (min, max, exact) or None, then the half-width about two pivots."""
    instances = _mesh_instances(gltf)
    lo = [math.inf] * 3
    hi = [-math.inf] * 3
    exact = True
    for world, points, is_exact in _vertex_sets(gltf, binary, instances):
        exact = exact and is_exact
        for x, y, z in points:
            p = _apply(world, x, y, z)
            for i in range(3):
                if p[i] < lo[i]:
                    lo[i] = p[i]
                if p[i] > hi[i]:
                    hi[i] = p[i]
    if lo[0] == math.inf:
        return None
    cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2
    about_center = about_origin = 0.0
    for world, points, _ in _vertex_sets(gltf, binary, instances):
        for x, y, z in points:
            px, _, pz = _apply(world, x, y, z)
            about_center = max(about_center, math.hypot(px - cx, pz - cz))
            about_origin = max(about_origin, math.hypot(px, pz))
    return {"min": lo, "max": hi, "exact": exact, "center": (cx, cz), "halfWidthCenter": about_center, "halfWidthOrigin": about_origin}


# ---------- textures ----------

def _image_bytes(gltf, binary, image):
    view_index = image.get("bufferView")
    views = _list(gltf, "bufferViews")
    if isinstance(view_index, int) and 0 <= view_index < len(views):
        view = views[view_index]
        start = view.get("byteOffset", 0)
        return binary[start : start + view.get("byteLength", 0)] if view.get("buffer", 0) == 0 else b""
    uri = image.get("uri")
    if isinstance(uri, str) and uri.startswith("data:") and ";base64," in uri:
        try:
            return base64.b64decode(uri.split(";base64,", 1)[1])
        except ValueError:
            return b""
    return b""


# ---------- probe ----------

def round_up(value, places=2):
    """halfWidthFrac rounds up, so the catalog never under-states a model's width (float32 noise aside)."""
    factor = 10 ** places
    return math.ceil(value * factor - 1e-3) / factor


def probe_bytes(data):
    """A JSON-ready dict describing the model; `error` is set when the app can't use it."""
    result = {
        "size": len(data),
        "lfsPointer": data.startswith(LFS_POINTER),
        "error": None,
        "errors": [],
        "warnings": [],
        "info": [],
        "triangles": 0,
        "meshes": 0,
        "materials": 0,
        "materialNames": [],
        "textures": [],
        "maxTexture": 0,
        "extensionsUsed": [],
        "extensionsRequired": [],
        "animations": 0,
        "bounds": None,
        "height": None,
        "bottom": None,
        "center": None,
        "halfWidthFrac": None,
        "halfWidthAsIs": None,
        "exact": None,
        "fits": False,
        "wrapped": False,
        "parts": [],
    }
    try:
        gltf, binary, _ = _container(data)
    except _Bad as e:
        result["error"] = str(e)
        result["errors"].append(str(e))
        return result
    try:
        _inspect(gltf, binary, result)
    except (TypeError, ValueError, KeyError, IndexError, AttributeError, struct.error) as e:
        result["errors"].append(f"the glTF data can't be read ({e.__class__.__name__}: {e})")
    if result["errors"]:
        result["error"] = result["errors"][0]
    return result


def _inspect(gltf, binary, result):
    errors, warnings, info = result["errors"], result["warnings"], result["info"]
    if str((gltf.get("asset") or {}).get("version", "")).split(".")[0] != "2":
        errors.append("the asset version isn't 2.x")
    used = [e for e in gltf.get("extensionsUsed", []) if isinstance(e, str)]
    required = [e for e in gltf.get("extensionsRequired", []) if isinstance(e, str)]
    result["extensionsUsed"], result["extensionsRequired"] = used, required
    for name in required:
        if name not in SUPPORTED_EXTENSIONS:
            errors.append(f"it requires {name}, which the PICO loader doesn't support")
    for name in used:
        if name not in SUPPORTED_EXTENSIONS and name not in required:
            warnings.append(f"the PICO loader ignores {name}")
    for i, buffer in enumerate(_list(gltf, "buffers")):
        uri = buffer.get("uri") if isinstance(buffer, dict) else None
        if isinstance(uri, str) and not uri.startswith("data:"):
            errors.append(f"buffer {i} is a separate file ({uri}); export a single .glb with everything embedded")
    for i, image in enumerate(_list(gltf, "images")):
        uri = image.get("uri") if isinstance(image, dict) else None
        if isinstance(uri, str) and not uri.startswith("data:"):
            errors.append(f"texture image {i} is a separate file ({uri}); export a single .glb with textures embedded")
    meshes = _list(gltf, "meshes")
    result["meshes"] = len(meshes)
    result["materials"] = len(_list(gltf, "materials"))
    # A display (2026-11-09) names the screens' material, which the app finds by name.
    result["materialNames"] = sorted({m["name"] for m in _list(gltf, "materials") if isinstance(m, dict) and isinstance(m.get("name"), str) and m["name"]})
    if not meshes:
        errors.append("the file has no meshes")
    for mesh in meshes:
        for primitive in mesh.get("primitives", []) if isinstance(mesh, dict) else []:
            mode = primitive.get("mode", TRIANGLES)
            if mode in UNSUPPORTED_MODES:
                errors.append(f"it has {UNSUPPORTED_MODES[mode]} primitives, which the PICO loader can't draw")
            result["triangles"] += _triangles(gltf, primitive)
    if _list(gltf, "cameras"):
        warnings.append("it has cameras; the PICO loader doesn't import them")
    if "KHR_lights_punctual" in used:
        warnings.append("it has lights; the PICO loader doesn't import them")
    if _list(gltf, "skins"):
        warnings.append("it has skinned meshes; they're measured in their bind pose")
    if "EXT_mesh_gpu_instancing" in used:
        warnings.append("it uses GPU instancing; instance offsets aren't measured")
    animations = _list(gltf, "animations")
    result["animations"] = len(animations)
    if animations:
        info.append(f"{len(animations)} animation(s); the app doesn't play prop animations")
        if any(s.get("interpolation") == "STEP" for a in animations if isinstance(a, dict) for s in a.get("samplers", [])):
            warnings.append("an animation uses STEP interpolation, which the PICO loader doesn't support")
    for image in _list(gltf, "images"):
        found = imageinfo.size(_image_bytes(gltf, binary, image)) if isinstance(image, dict) else None
        if found:
            result["textures"].append({"mime": found[0], "width": found[1], "height": found[2]})
            result["maxTexture"] = max(result["maxTexture"], found[1], found[2])
        else:
            result["textures"].append({"mime": image.get("mimeType") if isinstance(image, dict) else None, "width": None, "height": None})
    result["wrapped"] = any(isinstance(n, dict) and n.get("name") == WRAPPER_NAME for n in _list(gltf, "nodes"))
    names = _part_names(gltf)
    result["parts"] = sorted(set(names), key=natural_key)
    repeated = sorted({n for n in names if names.count(n) > 1}, key=natural_key)
    if repeated:
        warnings.append(f"several parts are named {', '.join(repeated)}: a swing moves the first one the app finds")
    measured = _measure(gltf, binary)
    if measured is None:
        errors.append("no vertex positions to measure")
        return
    lo, hi = measured["min"], measured["max"]
    height = hi[1] - lo[1]
    result["bounds"] = {"min": [round(v, 5) for v in lo], "max": [round(v, 5) for v in hi]}
    result["height"] = round(height, 5)
    result["bottom"] = round(lo[1], 5)
    result["center"] = [round(measured["center"][0], 5), round(measured["center"][1], 5)]
    result["exact"] = measured["exact"]
    if not measured["exact"]:
        info.append("measured from the accessors' bounds (compressed or sparse positions), so the width errs large")
    if height <= 1e-6:
        errors.append("the model is flat (no height)")
        return
    tolerance = config.MODEL_FIT_TOLERANCE
    fits = abs(height - 1.0) <= tolerance and abs(lo[1]) <= tolerance and max(abs(c) for c in measured["center"]) <= tolerance
    result["fits"] = fits
    # The app's pivot is the model's origin and its nominal height 1.0 unit. Used as it is (a placeholder), the
    # width counts from the origin; once normalized (an upload), from the bounds' bottom center, per unit height.
    result["halfWidthAsIs"] = round_up(measured["halfWidthOrigin"])
    result["halfWidthFrac"] = result["halfWidthAsIs"] if fits else round_up(measured["halfWidthCenter"] / height)


def probe(path):
    try:
        with open(path, "rb") as f:
            data = f.read()
    except OSError as e:
        result = probe_bytes(b"")
        result["error"] = f"can't read the file ({e.__class__.__name__})"
        result["errors"] = [result["error"]]
        return result
    return probe_bytes(data)


# ---------- normalize ----------

def normalize(data, facing_deg=0):
    """(bytes, changed): the model scaled to 1.0 tall with its bounds' bottom center at the origin, then turned
    [facing_deg] about +Y. One root node is added above the default scene's roots; only the JSON chunk changes."""
    try:
        gltf, binary, json_end = _container(data)
        measured = _measure(gltf, binary)
    except (_Bad, TypeError, ValueError, KeyError, IndexError, AttributeError, struct.error):
        return data, False
    if measured is None:
        return data, False
    lo, hi = measured["min"], measured["max"]
    height = hi[1] - lo[1]
    if height <= 1e-6:
        return data, False
    cx, cz = measured["center"]
    tolerance = config.MODEL_FIT_TOLERANCE
    fits = abs(height - 1.0) <= tolerance and abs(lo[1]) <= tolerance and max(abs(cx), abs(cz)) <= tolerance
    facing = int(facing_deg) % 360
    if fits and not facing:
        return data, False
    scale = 1.0 if fits else 1.0 / height
    pivot = (0.0, 0.0, 0.0) if fits else (cx, lo[1], cz)
    theta = math.radians(facing)
    cos, sin = math.cos(theta), math.sin(theta)
    # T · R · S applied to (p − pivot): rotate and scale the pivot too, so the translation cancels it.
    px, py, pz = pivot
    rx, rz = cos * px + sin * pz, -sin * px + cos * pz
    wrapper = {"name": WRAPPER_NAME}
    translation = [-scale * rx, -scale * py, -scale * rz]
    if any(abs(v) > 1e-12 for v in translation):
        wrapper["translation"] = translation
    if facing:
        wrapper["rotation"] = [0.0, math.sin(theta / 2), 0.0, math.cos(theta / 2)]
    if scale != 1.0:
        wrapper["scale"] = [scale, scale, scale]
    nodes = gltf.setdefault("nodes", [])
    roots = _scene_roots(gltf)
    wrapper["children"] = roots
    nodes.append(wrapper)
    index = len(nodes) - 1
    scene = _scene_index(gltf)
    if scene is not None:
        gltf["scenes"][scene]["nodes"] = [index]
    else:
        gltf["scenes"] = [{"nodes": [index]}]
        gltf["scene"] = 0
    encoded = json.dumps(gltf, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    encoded += b" " * (-len(encoded) % 4)
    rest = data[json_end:]
    total = 12 + 8 + len(encoded) + len(rest)
    return struct.pack("<4sII", MAGIC, 2, total) + struct.pack("<II", len(encoded), JSON_CHUNK) + encoded + rest, True
