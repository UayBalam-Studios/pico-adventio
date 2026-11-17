"""Builds Adventio's app icon (2026-11-16) from Claude Design's AppIcon (variant "ribbon", framed).

The design is an open book with three ribbon bookmarks on a navy disc. PICO OS 6 shows a layered icon (the 6.1
knowledge base, "App icon and layered design"): a background layer and one or two foreground layers, each a 1024 x 1024
PNG inside the canvas's inscribed circle. The background is opaque there; the foregrounds have sharp edges and no soft
shadows. Each layer also needs an SDF image for the system's highlights and edge glow, which PICO's App Identity
Configurator (an Android Studio plugin) would generate. This tool writes the same files the PICO template ships,
under the same names, so the manifest's `icon.3d.list` and `icon.sdf.list` keep working:

- `res/drawable/icon_3d_layer_0.png`: the background: a navy circle with a lighter disc;
- `res/drawable/icon_3d_layer_1.png`: the foreground: the book and its ribbons;
- `res/drawable/icon_3d_sdf_0.png`, `icon_3d_sdf_1.png`: each layer's SDF, in the template's encoding: inside the
  layer's shape, 8 per pixel of distance from its edge, up to 255; 0 outside; all four channels equal;
- `res/mipmap-xxxhdpi/ic_spatial_launcher.png` (and the unused adaptive icon's `ic_launcher_foreground.png`): both
  layers together, the single-layer icon for anything that can't show layers.

The SVG sources go to `design/source/app-icon/`. Rendering them needs an SVG renderer: macOS's `sips` here; on another
machine, render the SVGs at their own size with any renderer and run `--sdf` on the PNGs.

Usage: python3.11 -I tools/app_icon.py [--svg] [--render] [--sdf] [--self-test]   (no option: all three steps)
"""
import argparse
import math
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "design/source/app-icon"
RES = ROOT / "app/src/main/res"
LAYER_PX = 1024
FLAT_PX = 1424

# The SDF's encoding, read off the PICO template's own icon_3d_sdf_*.png: 8 per pixel inside, saturating 32 px in.
SDF_PER_PX = 8.0
SDF_EDGE_PX = 0.5
INSIDE_ALPHA = 128

# The AppIcon component's geometry and colours (claude.ai/artifact/6X1yGDiALFNfWQCstN8VCi, project/AppIcon.dc.html),
# in its 512-unit space. Framed, it draws no outlines.
NAVY = "#1e2a48"
DISC = "#2a3a5e"
DISC_CIRCLE = 'cx="256" cy="262" r="206"'
# The background reaches a hair past the inscribed circle, so no pixel inside it is transparent (PICO's rule).
BG_RADIUS = 257
BOOK = """
  <polygon points="242.5,271.4 269.5,284.6 210.7,405 204.3,384.1 183.8,391.9" fill="#e2b04e"/>
  <polygon points="242.5,284.6 269.5,271.4 328.2,391.9 307.7,384.1 301.3,405" fill="#e2683a"/>
  <polygon points="241,278 271,278 271,416 256,400 241,416" fill="#4e90d2"/>
  <path d="M86 254 L86 270 C170 258 240 274 256 296 L256 280 C240 258 170 242 86 254 Z" fill="#d6c8b0"/>
  <path d="M426 254 L426 270 C342 258 272 274 256 296 L256 280 C272 258 342 242 426 254 Z" fill="#cbbca3"/>
  <path d="M256 148 C240 126 170 106 86 118 L86 254 C170 242 240 258 256 280 Z" fill="#f7efe0"/>
  <path d="M256 148 C272 126 342 106 426 118 L426 254 C342 242 272 258 256 280 Z" fill="#efe3cc"/>
  <path d="M256 148 C252 141 246 136 236 132 L236 262 C246 266 252 272 256 280 Z" fill="#342215" opacity=".1"/>
  <path d="M256 148 C260 141 266 136 276 132 L276 262 C266 266 260 272 256 280 Z" fill="#342215" opacity=".12"/>
  <path d="M116 156 L214 166 M116 180 L214 190 M116 204 L214 214 M116 228 L180 234" fill="none" stroke="#ddd0b9" stroke-width="8" stroke-linecap="round"/>
  <path d="M396 156 L298 166 M396 180 L298 190 M396 204 L298 214 M396 228 L332 234" fill="none" stroke="#ddd0b9" stroke-width="8" stroke-linecap="round"/>
"""


# The book scaled about the disc's centre so its farthest corner (86, 118) sits 183 units out, inside the disc's 206
# with a margin, not on the outer ring (the human's request, 2026-11-16).
BOOK_SCALE = 0.82
BOOK_GROUP = f'\n  <g transform="translate(256 262) scale({BOOK_SCALE}) translate(-256 -262)">{BOOK}  </g>'


def svg(body: str, px: int) -> str:
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{px}" height="{px}" viewBox="0 0 512 512">{body}</svg>\n'


def background(radius: int) -> str:
    return f'\n  <circle cx="256" cy="256" r="{radius}" fill="{NAVY}"/>\n  <circle {DISC_CIRCLE} fill="{DISC}"/>'


SVGS = {
    "icon_bg": (svg(background(BG_RADIUS), LAYER_PX), LAYER_PX),
    "icon_fg": (svg(BOOK_GROUP, LAYER_PX), LAYER_PX),
    # The single-layer icon is round like the layered one: the background stops at the inscribed circle.
    "icon_flat": (svg(background(256) + BOOK_GROUP, FLAT_PX), FLAT_PX),
}


def write_svgs() -> None:
    SOURCE.mkdir(parents=True, exist_ok=True)
    for name, (text, _) in SVGS.items():
        (SOURCE / f"{name}.svg").write_text(text, encoding="utf-8")
        print(f"wrote {(SOURCE / f'{name}.svg').relative_to(ROOT)}")


def render() -> None:
    if shutil.which("sips") is None:
        sys.exit("no sips: render design/source/app-icon/*.svg to PNGs of the same names, then run --sdf")
    for name, (_, px) in SVGS.items():
        src = SOURCE / f"{name}.svg"
        out = SOURCE / f"{name}.png"
        subprocess.run(["sips", "-s", "format", "png", str(src), "--out", str(out)], check=True, capture_output=True)
        width, height, _ = read_png(out)
        if (width, height) != (px, px):
            sys.exit(f"{out.name}: rendered {width} x {height}, expected {px} x {px}")
        print(f"rendered {out.relative_to(ROOT)} ({px} px)")


# ---------- PNG in and out (8-bit RGB or RGBA, not interlaced), so nothing beyond the standard library is needed


def read_png(path: Path) -> tuple[int, int, bytearray]:
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        sys.exit(f"{path}: not a PNG")
    pos, idat, width, height, channels = 8, bytearray(), 0, 0, 0
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos : pos + 8])
        chunk = data[pos + 8 : pos + 8 + length]
        if kind == b"IHDR":
            width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
            if depth != 8 or color not in (2, 6) or interlace:
                sys.exit(f"{path}: needs an 8-bit RGB(A) PNG without interlacing")
            channels = 4 if color == 6 else 3
        elif kind == b"IDAT":
            idat += chunk
        pos += 12 + length
    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    out = bytearray(width * height * 4)
    prev = bytearray(stride)
    for y in range(height):
        kind = raw[y * (stride + 1)]
        line = bytearray(raw[y * (stride + 1) + 1 : (y + 1) * (stride + 1)])
        for i in range(stride):
            left = line[i - channels] if i >= channels else 0
            up = prev[i]
            if kind == 1:
                line[i] = (line[i] + left) & 0xFF
            elif kind == 2:
                line[i] = (line[i] + up) & 0xFF
            elif kind == 3:
                line[i] = (line[i] + ((left + up) >> 1)) & 0xFF
            elif kind == 4:
                corner = prev[i - channels] if i >= channels else 0
                p = left + up - corner
                pa, pb, pc = abs(p - left), abs(p - up), abs(p - corner)
                line[i] = (line[i] + (left if pa <= pb and pa <= pc else up if pb <= pc else corner)) & 0xFF
        prev = line
        for x in range(width):
            o = (y * width + x) * 4
            s = x * channels
            out[o : o + 3] = line[s : s + 3]
            out[o + 3] = line[s + 3] if channels == 4 else 255
    return width, height, out


def write_png(path: Path, width: int, height: int, rgba: bytes) -> None:
    rows = b"".join(b"\x00" + bytes(rgba[y * width * 4 : (y + 1) * width * 4]) for y in range(height))

    def chunk(kind: bytes, body: bytes) -> bytes:
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


# ---------- the SDF


def squared_distances(f: list[float], n: int) -> list[float]:
    """Felzenszwalb and Huttenlocher's 1-D squared distance transform of the sampled function [f]."""
    v = [0] * n
    z = [0.0] * (n + 1)
    z[0], z[1] = -math.inf, math.inf
    k = 0
    for q in range(1, n):
        while True:
            p = v[k]
            s = ((f[q] + q * q) - (f[p] + p * p)) / (2 * (q - p))
            if s > z[k]:
                break
            k -= 1
        k += 1
        v[k] = q
        z[k] = s
        z[k + 1] = math.inf
    out = [0.0] * n
    k = 0
    for q in range(n):
        while z[k + 1] < q:
            k += 1
        out[q] = (q - v[k]) ** 2 + f[v[k]]
    return out


def sdf(width: int, height: int, rgba: bytes) -> bytearray:
    """Inside the shape (alpha at least half), 8 per pixel from its edge up to 255; outside, 0. The canvas's
    border counts as outside, as the template's background SDF falls to 0 where its circle meets the edge."""
    far = 1e12  # far enough for any distance here, small enough that q * q still counts next to it
    w, h = width + 2, height + 2
    grid = [0.0] * (w * h)
    for y in range(height):
        for x in range(width):
            if rgba[(y * width + x) * 4 + 3] >= INSIDE_ALPHA:
                grid[(y + 1) * w + x + 1] = far
    for x in range(w):
        column = squared_distances(grid[x::w], h)
        for y in range(h):
            grid[y * w + x] = column[y]
    out = bytearray(width * height * 4)
    for y in range(height):
        row = squared_distances(grid[(y + 1) * w : (y + 2) * w], w)
        for x in range(width):
            d = math.sqrt(row[x + 1])
            value = 0 if d == 0 else max(0, min(255, round(SDF_PER_PX * (d - SDF_EDGE_PX))))
            o = (y * width + x) * 4
            out[o] = out[o + 1] = out[o + 2] = out[o + 3] = value
    return out


def build_sdfs() -> None:
    targets = {
        "icon_bg": ("icon_3d_layer_0", "icon_3d_sdf_0"),
        "icon_fg": ("icon_3d_layer_1", "icon_3d_sdf_1"),
    }
    for name, (layer, field) in targets.items():
        width, height, rgba = read_png(SOURCE / f"{name}.png")
        if (width, height) != (LAYER_PX, LAYER_PX):
            sys.exit(f"{name}.png is {width} x {height}; a layer is {LAYER_PX} x {LAYER_PX}")
        check_layer(name, rgba)
        write_png(RES / "drawable" / f"{layer}.png", width, height, rgba)
        write_png(RES / "drawable" / f"{field}.png", width, height, sdf(width, height, rgba))
        print(f"wrote drawable/{layer}.png and drawable/{field}.png")
    width, height, rgba = read_png(SOURCE / "icon_flat.png")
    for target in (RES / "mipmap-xxxhdpi/ic_spatial_launcher.png", RES / "drawable/ic_launcher_foreground.png"):
        write_png(target, width, height, rgba)
        print(f"wrote {target.relative_to(RES)}")


def check_layer(name: str, rgba: bytes) -> None:
    """PICO's rules: the background has no transparent pixel inside the inscribed circle; nothing lies outside it."""
    r = LAYER_PX / 2
    for y in range(LAYER_PX):
        for x in range(LAYER_PX):
            alpha = rgba[(y * LAYER_PX + x) * 4 + 3]
            inside = math.hypot(x + 0.5 - r, y + 0.5 - r) <= r
            if name == "icon_bg" and inside and alpha < 255:
                sys.exit(f"{name}: transparent pixel at {x},{y} inside the inscribed circle")
            if name == "icon_fg" and not inside and alpha > 0:
                sys.exit(f"{name}: content at {x},{y} outside the inscribed circle")


def self_test() -> None:
    """A disc's SDF ramps 8 per pixel from its edge and saturates; a PNG survives a round trip."""
    n, radius = 96, 40.0
    rgba = bytearray(n * n * 4)
    for y in range(n):
        for x in range(n):
            if math.hypot(x + 0.5 - n / 2, y + 0.5 - n / 2) <= radius:
                rgba[(y * n + x) * 4 + 3] = 255
    field = sdf(n, n, rgba)
    row = [field[(n // 2 * n + x) * 4] for x in range(n)]
    edge = next(x for x in range(n) if row[x] > 0)
    assert row[edge - 1] == 0 and row[edge] <= SDF_PER_PX, row[edge - 2 : edge + 2]
    assert all(abs(row[edge + i] - row[edge] - SDF_PER_PX * i) <= 1 for i in range(1, 20)), row[edge : edge + 20]
    assert row[n // 2] == 255
    with tempfile.TemporaryDirectory() as folder:
        path = Path(folder) / "sdf.png"
        write_png(path, n, n, field)
        assert read_png(path) == (n, n, field)
    print("self-test OK")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    parser.add_argument("--svg", action="store_true", help="write the SVG sources")
    parser.add_argument("--render", action="store_true", help="render the SVGs to PNGs with sips")
    parser.add_argument("--sdf", action="store_true", help="write the layers, their SDFs and the launcher icon")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return
    every = not (args.svg or args.render or args.sdf)
    if every or args.svg:
        write_svgs()
    if every or args.render:
        render()
    if every or args.sdf:
        build_sdfs()


if __name__ == "__main__":
    main()
