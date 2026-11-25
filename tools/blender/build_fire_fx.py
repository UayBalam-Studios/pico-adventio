"""Rukul's fire textures (2026-11-24): flipbooks and sprites for the Spatial Editor particles of his breath and fireball.

Runs inside Blender 5.2 for its numpy: `blender --background --factory-startup --python tools/blender/build_fire_fx.py`.
Seeded, so a rebuild writes the same pixels. It writes, in the Editor project's Sources/Textures/fx/:
  fire_puff.png   4x4 frames, 1024 px: one flame puff over its life, frame 0 top left, row by row. A tight hot core swells
                  into domain-warped licks that lift, thin and break up into wisps. Warm white, so each emitter's colour
                  over life sets the colour; its falloff is in alpha only (PICO's additive blend multiplies the colour by
                  the alpha, F81, so a falloff in both would be squared).
  fire_swirl.png  4x4 frames, 1024 px, looping: a ball of swirling flame filaments (the human's reference), ridged noise
                  on a turning sphere with a hot centre and a ragged rim of wisps. Coloured by heat, deep red to white.
  smoke_puff.png  4x4 frames, 512 px: a billowing grey puff that thins out. Its emitter's colour darkens it.
  spark.png       64 px: a bright dot with a soft edge.
  glow.png        128 px: a radial falloff, for the hot core and the glow at his mouth.
and a contact sheet, docs/evidence/rukul-fire/01_textures.png: the three flipbooks, the spark and the glow, the fire
drawn additively over near-black and the smoke over light grey, as the particles blend them.
Colours are sRGB, as PNGs are. Every texel keeps its colour where its alpha is 0, so filtering leaves no dark fringe.
"""

import math
import struct
import sys
import zlib
from pathlib import Path

import numpy as np

REPO = Path(globals().get("REPO") or Path(__file__).resolve().parents[2])
OUT_DIR = REPO / "editor-asset" / "src" / "main" / "res3d" / "SpatialPackContent" / "Sources" / "Textures" / "fx"
SHEET = REPO / "docs" / "evidence" / "rukul-fire" / "01_textures.png"

GRID = 4  # 4x4 frames per flipbook
FRAMES = GRID * GRID
SEED = 2411

# fire_puff: cell size, the puff's radius (share of the half cell) at birth and at death, how far the licks push the
# edge, the noise's scale and how fast it evolves over the puff's life, how much of the puff burns away by its end.
PUFF_CELL = 256
PUFF_RADIUS = (0.64, 1.02)
PUFF_LICKS = 0.8
PUFF_SCALE = 2.3
PUFF_EVOLVE = 1.9
PUFF_RISE = 0.85  # the noise lifts this far (in cells) over the life, so the licks rise
PUFF_BURN = (0.06, 0.7)  # the density cut at birth and at death: the puff breaks into wisps
PUFF_CORE = 0.16  # the hot core's radius at birth
PUFF_FADE = 0.7  # how much of its opacity the puff has lost by its last frame
# Warm white for the puff, from its thin edges (0) to its hot core (1).
PUFF_RAMP = ((0.0, (1.0, 0.6, 0.28)), (0.45, (1.0, 0.84, 0.6)), (1.0, (1.0, 1.0, 0.96)))

# fire_swirl: cell size, the drawn area (the sphere's radius is 1, its wisps reach RIM), the filaments' noise scale,
# how sharp they are, the twist that makes them swirl, the axis the ball turns about.
SWIRL_CELL = 256
SWIRL_EXTENT = 1.32
SWIRL_RIM = 1.3
SWIRL_SCALE = 2.1
SWIRL_SHARP = (5.0, 9.0)
SWIRL_TWIST = 1.4
SWIRL_AXIS = (0.25, 1.0, 0.35)
# Heat to colour: deep red, orange, yellow, white.
FIRE_RAMP = ((0.0, (0.22, 0.015, 0.0)), (0.28, (0.72, 0.1, 0.01)), (0.52, (1.0, 0.4, 0.05)),
             (0.76, (1.0, 0.76, 0.28)), (1.0, (1.0, 0.97, 0.86)))

# smoke_puff: cell size, radius at birth and death, billow scale.
SMOKE_CELL = 128
SMOKE_RADIUS = (0.62, 1.0)
SMOKE_SCALE = 1.9
SMOKE_GREY = (0.62, 1.0)  # its billows' shade, darkest to lightest

SPARK_PX = 64
GLOW_PX = 128

SHEET_BG_FIRE = 0.06
SHEET_BG_SMOKE = 0.78
SHEET_SMOKE_TINT = 0.12  # the smoke emitters' dark grey, to show the puff as it will look


# ---- noise ----

GRAD3 = np.array([[1, 1, 0], [-1, 1, 0], [1, -1, 0], [-1, -1, 0], [1, 0, 1], [-1, 0, 1], [1, 0, -1], [-1, 0, -1],
                  [0, 1, 1], [0, -1, 1], [0, 1, -1], [0, -1, -1]], dtype=np.float64)


class Perlin:
    """Ken Perlin's improved gradient noise in 3D, vectorized; about -1..1."""

    def __init__(self, seed):
        p = np.random.default_rng(seed).permutation(256)
        self.p = np.concatenate([p, p]).astype(np.int64)

    def __call__(self, x, y, z):
        fx, fy, fz = np.floor(x), np.floor(y), np.floor(z)
        xf, yf, zf = x - fx, y - fy, z - fz
        xi, yi, zi = fx.astype(np.int64) & 255, fy.astype(np.int64) & 255, fz.astype(np.int64) & 255
        u, v, w = fade(xf), fade(yf), fade(zf)
        p = self.p
        a, b = p[xi] + yi, p[xi + 1] + yi
        aa, ab, ba, bb = p[a] + zi, p[a + 1] + zi, p[b] + zi, p[b + 1] + zi

        def g(h, dx, dy, dz):
            gr = GRAD3[p[h] % 12]
            return gr[..., 0] * dx + gr[..., 1] * dy + gr[..., 2] * dz

        x1 = lerp(g(aa, xf, yf, zf), g(ba, xf - 1, yf, zf), u)
        x2 = lerp(g(ab, xf, yf - 1, zf), g(bb, xf - 1, yf - 1, zf), u)
        x3 = lerp(g(aa + 1, xf, yf, zf - 1), g(ba + 1, xf - 1, yf, zf - 1), u)
        x4 = lerp(g(ab + 1, xf, yf - 1, zf - 1), g(bb + 1, xf - 1, yf - 1, zf - 1), u)
        return lerp(lerp(x1, x2, v), lerp(x3, x4, v), w)


def fade(t):
    return t * t * t * (t * (t * 6 - 15) + 10)


def lerp(a, b, t):
    return a + (b - a) * t


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def fbm(noise, x, y, z, octaves=5, lacunarity=2.0, gain=0.5):
    total, amp, freq, norm = 0.0, 1.0, 1.0, 0.0
    for i in range(octaves):
        total = total + amp * noise(x * freq + 17.3 * i, y * freq - 9.1 * i, z * freq + 3.7 * i)
        norm += amp
        amp *= gain
        freq *= lacunarity
    return total / norm


def warped(noise, x, y, z, strength, octaves=5):
    """Inigo Quilez's domain warp: the noise read at a point pushed by two more layers of noise; swirling, lick-like."""
    qx = fbm(noise, x, y, z, 4)
    qy = fbm(noise, x + 5.2, y + 1.3, z, 4)
    rx = fbm(noise, x + strength * qx + 1.7, y + strength * qy + 9.2, z, 4)
    ry = fbm(noise, x + strength * qx + 8.3, y + strength * qy + 2.8, z, 4)
    return fbm(noise, x + strength * rx, y + strength * ry, z, octaves)


def ramp(stops, t):
    """The colour at t (0..1) along `stops`, ((position, (r, g, b)), ...), as an (..., 3) array."""
    t = np.clip(t, 0.0, 1.0)
    pos = np.array([s[0] for s in stops])
    cols = np.array([s[1] for s in stops])
    return np.stack([np.interp(t, pos, cols[:, c]) for c in range(3)], axis=-1)


def cell_coords(px, extent=1.0):
    """Pixel centres of a px-square cell as (u, v) from -extent to extent, v up (row 0 is the top)."""
    s = (np.arange(px) + 0.5) / px * 2.0 - 1.0
    u, v = np.meshgrid(s * extent, -s * extent)
    return u, v


def edge_mask(u, v, extent=1.0):
    """1 inside, falling to 0 at the cell's border, so no sprite shows a hard edge."""
    m = np.maximum(np.abs(u), np.abs(v)) / extent
    return smoothstep(1.0, 0.86, m)


# ---- the textures ----

def fire_puff_frame(noise, k):
    a = k / (FRAMES - 1)
    u, v = cell_coords(PUFF_CELL)
    r = np.hypot(u, v)
    n = warped(noise, u * PUFF_SCALE, (v - PUFF_RISE * a) * PUFF_SCALE, PUFF_EVOLVE * a, 1.7)
    n01 = np.clip(0.5 + 0.5 * n / 0.6, 0.0, 1.0)
    radius = PUFF_RADIUS[0] + (PUFF_RADIUS[1] - PUFF_RADIUS[0]) * a ** 0.75
    reach = r / radius - PUFF_LICKS * (n01 - 0.5) * (0.55 + 0.9 * a)
    body = smoothstep(1.05, 0.3, reach)
    burn = PUFF_BURN[0] + (PUFF_BURN[1] - PUFF_BURN[0]) * a ** 1.35
    dens = np.clip((body * (0.5 + 0.95 * n01) - burn) / (1.0 - burn), 0.0, 1.0)
    core = np.exp(-(r / (PUFF_CORE + 0.25 * a)) ** 2) * (1.0 - a) ** 2.2
    heat = np.clip(dens ** 1.6 * (0.6 + 0.6 * n01) * (0.95 - 0.45 * a) + 0.8 * core, 0.0, 1.0)
    # It thins as it ages: the texture's own fade, under the emitter's alpha over life.
    thin = (0.55 + 0.6 * n01) * (1.0 - PUFF_FADE * a ** 1.3)
    alpha = np.clip((dens * 1.2 + core * 0.7) * thin, 0.0, 1.0) ** 0.85 * edge_mask(u, v)
    return ramp(PUFF_RAMP, heat), alpha


def rotate(vx, vy, vz, axis, angle):
    """Rodrigues' rotation of the vectors (vx, vy, vz) about the unit `axis` by `angle` (arrays, radians)."""
    kx, ky, kz = axis
    c, s = np.cos(angle), np.sin(angle)
    dot = kx * vx + ky * vy + kz * vz
    cx, cy, cz = ky * vz - kz * vy, kz * vx - kx * vz, kx * vy - ky * vx
    return (vx * c + cx * s + kx * dot * (1 - c),
            vy * c + cy * s + ky * dot * (1 - c),
            vz * c + cz * s + kz * dot * (1 - c))


def fire_swirl_frame(noise, k):
    turn = 2 * math.pi * k / FRAMES
    u, v = cell_coords(SWIRL_CELL, SWIRL_EXTENT)
    r = np.hypot(u, v)
    axis = np.array(SWIRL_AXIS) / np.linalg.norm(SWIRL_AXIS)
    inside = r < 1.0
    z = np.sqrt(np.clip(1.0 - r * r, 0.0, 1.0))
    # The sphere turns about its axis, faster near its equator than its poles, which twists the filaments into swirls.
    lat = axis[0] * u + axis[1] * v + axis[2] * z
    sx, sy, sz = rotate(u, v, z, axis, turn + SWIRL_TWIST * (1.0 - lat * lat))
    qx, qy, qz = sx * SWIRL_SCALE, sy * SWIRL_SCALE, sz * SWIRL_SCALE
    wx = fbm(noise, qx, qy, qz, 3)
    wy = fbm(noise, qx + 4.1, qy - 2.3, qz + 7.7, 3)
    wz = fbm(noise, qx - 6.2, qy + 3.9, qz - 1.4, 3)
    px, py, pz = qx + 0.9 * wx, qy + 0.9 * wy, qz + 0.9 * wz
    filaments = (1.0 - np.abs(noise(px, py, pz))) ** SWIRL_SHARP[0]
    fine = (1.0 - np.abs(noise(px * 2.1 + 3.3, py * 2.1, pz * 2.1 - 1.1))) ** SWIRL_SHARP[1]
    mottle = 0.5 + 0.5 * fbm(noise, qx * 1.4, qy * 1.4, qz * 1.4, 4)
    centre = np.exp(-(r / 0.5) ** 2)
    ball = (0.16 * mottle + (0.72 * filaments + 0.42 * fine) * (0.5 + 0.5 * z) + 0.42 * centre)
    ball = ball * smoothstep(1.02, 0.8, r)
    # The rim: licks round the edge, turning with the ball (periodic in the turn, so the loop closes).
    phi = np.arctan2(v, u) + turn
    lick = fbm(noise, np.cos(phi) * 2.6, np.sin(phi) * 2.6, (r - 1.0) * 3.0 - 0.4 * np.sin(phi * 3.0), 4)
    licks = np.clip(0.5 + 0.5 * lick / 0.5, 0.0, 1.0) ** 2.5
    wisps = licks * smoothstep(SWIRL_RIM, 0.95, r) * smoothstep(0.82, 1.0, r) * 0.9
    heat = np.clip(np.where(inside, np.maximum(ball, wisps), wisps), 0.0, 1.0)
    alpha = np.clip(heat * 1.35, 0.0, 1.0) * edge_mask(u, v, SWIRL_EXTENT)
    return ramp(FIRE_RAMP, heat), alpha


def smoke_puff_frame(noise, k):
    a = k / (FRAMES - 1)
    u, v = cell_coords(SMOKE_CELL)
    r = np.hypot(u, v)
    n = fbm(noise, u * SMOKE_SCALE, (v - 0.6 * a) * SMOKE_SCALE, 0.9 * a, 5)
    n01 = np.clip(0.5 + 0.5 * n / 0.55, 0.0, 1.0)
    radius = SMOKE_RADIUS[0] + (SMOKE_RADIUS[1] - SMOKE_RADIUS[0]) * a ** 0.7
    reach = r / radius - 0.38 * (n01 - 0.5)
    body = smoothstep(1.0, 0.18, reach)
    dens = np.clip(body * (0.55 + 0.65 * n01) * (1.0 - a) ** 0.55, 0.0, 1.0)
    grey = SMOKE_GREY[0] + (SMOKE_GREY[1] - SMOKE_GREY[0]) * n01
    rgb = np.stack([grey, grey, grey], axis=-1)
    return rgb, dens * edge_mask(u, v)


def atlas(frame, cell):
    """A GRID x GRID flipbook, frame 0 at the top left, row by row."""
    rgb = np.zeros((cell * GRID, cell * GRID, 3))
    alpha = np.zeros((cell * GRID, cell * GRID))
    for k in range(FRAMES):
        c, a = frame(k)
        y, x = (k // GRID) * cell, (k % GRID) * cell
        rgb[y:y + cell, x:x + cell] = c
        alpha[y:y + cell, x:x + cell] = a
    return rgb, alpha


def spark():
    u, v = cell_coords(SPARK_PX)
    r = np.hypot(u, v)
    alpha = np.clip(np.exp(-(r / 0.32) ** 2) + 0.35 * np.clip(1.0 - r, 0.0, 1.0) ** 3, 0.0, 1.0)
    return np.ones(u.shape + (3,)), alpha * edge_mask(u, v)


def glow():
    u, v = cell_coords(GLOW_PX)
    r = np.hypot(u, v)
    return np.ones(u.shape + (3,)), np.clip(1.0 - r, 0.0, 1.0) ** 2.2


# ---- output ----

def png_bytes(rgb, alpha):
    """An 8-bit RGBA PNG (sRGB values as given), stdlib only."""
    data = np.concatenate([rgb, alpha[..., None]], axis=-1)
    px = np.clip(np.round(data * 255.0), 0, 255).astype(np.uint8)
    h, w, _ = px.shape
    raw = b"".join(b"\x00" + px[y].tobytes() for y in range(h))

    def chunk(tag, body):
        return struct.pack(">I", len(body)) + tag + body + struct.pack(">I", zlib.crc32(tag + body) & 0xFFFFFFFF)

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def shrink(img, by):
    if by == 1:
        return img
    h, w = img.shape[:2]
    return img.reshape(h // by, by, w // by, by, *img.shape[2:]).mean(axis=(1, 3))


def sheet(textures):
    """The contact sheet: each texture at 512 px (smaller ones centred), fire added over near-black, smoke blended over
    light grey with its emitters' dark tint, with a gap between."""
    size, gap = 512, 24
    width = size * len(textures) + gap * (len(textures) + 1)
    out = np.full((size + 2 * gap, width, 3), 0.2)
    for i, (name, (rgb, alpha)) in enumerate(textures):
        by = max(1, rgb.shape[0] // size)
        rgb, alpha = shrink(rgb, by), shrink(alpha, by)
        smoke = name.startswith("smoke")
        bg = SHEET_BG_SMOKE if smoke else SHEET_BG_FIRE
        tile = np.full((size, size, 3), bg)
        h = rgb.shape[0]
        o = (size - h) // 2
        a = alpha[..., None]
        if smoke:
            tile[o:o + h, o:o + h] = tile[o:o + h, o:o + h] * (1 - a) + rgb * SHEET_SMOKE_TINT * a
        else:
            tile[o:o + h, o:o + h] = np.clip(tile[o:o + h, o:o + h] + rgb * a, 0.0, 1.0)
        x = gap + i * (size + gap)
        out[gap:gap + size, x:x + size] = tile
    return out, np.ones(out.shape[:2])


def build():
    noise = Perlin(SEED)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    textures = [
        ("fire_puff", atlas(lambda k: fire_puff_frame(noise, k), PUFF_CELL)),
        ("fire_swirl", atlas(lambda k: fire_swirl_frame(noise, k), SWIRL_CELL)),
        ("smoke_puff", atlas(lambda k: smoke_puff_frame(noise, k), SMOKE_CELL)),
        ("spark", spark()),
        ("glow", glow()),
    ]
    written = {}
    for name, (rgb, alpha) in textures:
        path = OUT_DIR / (name + ".png")
        path.write_bytes(png_bytes(rgb, alpha))
        written[name] = (rgb.shape[1], rgb.shape[0], path.stat().st_size)
    SHEET.parent.mkdir(parents=True, exist_ok=True)
    SHEET.write_bytes(png_bytes(*sheet(textures)))
    return written


if __name__ == "__main__":
    print("build_fire_fx", build(), file=sys.stderr)
