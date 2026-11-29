"""Re-cut Arcology Nine's clips from its own footage (2026-11-29; the human's request: no new videos).

    blender -b --factory-startup --python tools/blender/build_arcology_clips.py -- <work dir> extract
    blender -b --factory-startup --python tools/blender/build_arcology_clips.py -- <work dir> between <worker> <workers> [shot...]
    blender -b --factory-startup --python tools/blender/build_arcology_clips.py -- <work dir> compose <clip>...
    blender -b --factory-startup --python tools/blender/build_arcology_clips.py -- - self-test

<work dir>/orig holds the story's original 10 s clips: s1.mp4, s3.mp4 and s3-a.mp4 as they are in git at f78edc9 (Git LFS).
`extract` writes their frames as PNGs (6.6 GB), `between` the retimed frames (run several workers; each takes about 0.5 GB and
12 s a frame), `compose` the clips to <work dir>/out. Then copy each into the app with its index first:
`python3.11 -I -B tools/clip_cut.py <work dir>/out/s3.mp4 app/src/main/assets/video/scifi-arcology-nine/s3.mp4 --start 0`.

The edit is SHOTS (which source frames, at which speed) and CLIPS (which shots, how they're framed; 12-frame dissolves between
them). Slow motion makes real in-between frames: numpy optical flow (Lucas-Kanade, coarse to fine), both neighbours warped to
the moment and mixed by how well their flows agree. Where the two warps disagree too much (MAX_RES: the fastest whip pans),
the nearer real frame is kept.
"""

import os
import shutil
import sys

import bpy
import numpy as np

W, H, FPS = 2560, 1440, 24
FW, FH = 640, 360  # the flow's size
FADE = 12          # frames of dissolve
MAX_RES = {"s1": 0.035}  # the whip pans would bend the scanner in the hand
MAX_RES_ELSE = 0.06


def ramp(a, b, speed):
    """Source positions from a to b (either way) at a constant speed."""
    d = 1 if b >= a else -1
    return [a + d * min(k * speed, abs(b - a)) for k in range(int(round(abs(b - a) / speed)) + 1)]


def eased(a, b, s0, s1):
    """Source positions from a to b, the speed going smoothly from s0 to s1."""
    out, p = [], float(a)
    while p < b:
        out.append(p)
        u = (p - a) / (b - a)
        p += s0 + (s1 - s0) * u * u * (3 - 2 * u)
    return out + [float(b)]


# shot: (source clip, its frames from 1, fractions between two)
SHOTS = {
    # Floor 9, the whole clip at 75% speed: 10 s becomes 13.3 s
    "s1": ("s1", [min(1 + 0.75 * j, 240) for j in range(320)]),
    # floor 999: the console wakes, up to the lever before its alarm
    "s3": ("s3", ramp(1, 137, 0.85)),
    # the search: the reach, the touch and its wave, then the written lines, slower
    "search": ("s3-a", eased(10, 70, 0.7, 0.6)[:-1] + eased(70, 98, 0.55, 0.25)),
    # the offer, one take on from the search: Nine's line over the report, the cables rise; the lever; the eye
    "offer_a": ("s3-a", eased(98, 137, 0.3, 0.5)),
    "offer_b": ("s3", ramp(117, 133, 0.26)),
    "offer_c": ("s3", eased(50, 84, 0.45, 0.3)),
    # the cut: the eye closes (its opening, backwards), then the lever and its alarm at full speed
    "cut_a": ("s3", [134 - p for p in eased(50, 110, 0.45, 0.75)]),
    "cut_b": ("s3", [float(k) for k in range(121, 241)]),
}
FULL = [(0, 1.0, 0.5, 0.5), (1, 1.0, 0.5, 0.5)]
# clip: its shots, each with its framing as (share of the shot, zoom, centre x, centre y from the top) and, when it's cut
# short, its frames
CLIPS = {
    "s1": [("s1", FULL)],
    "s3": [("s3", FULL)],
    "s3-b": [("search", [(0, 1.3, 0.56, 0.47), (0.42, 1.3, 0.54, 0.46), (1, 2.0, 0.5, 0.40)])],
    "console-offer": [
        # it starts in the search's last framing, and stops before the cables take the hands
        ("offer_a", [(0, 2.0, 0.5, 0.40), (0.15, 2.0, 0.5, 0.40), (0.95, 1.0, 0.5, 0.5), (1, 1.0, 0.5, 0.5)], 88),
        ("offer_b", [(0, 2.0, 0.75, 0.53), (1, 2.25, 0.775, 0.53)]),
        ("offer_c", [(0, 1.9, 0.5, 0.44), (1, 2.3, 0.5, 0.43)]),
    ],
    # it starts in the offer's last framing
    "console-cut": [("cut_a", [(0, 2.3, 0.5, 0.43), (1, 1.7, 0.5, 0.46)]), ("cut_b", FULL)],
}


# ---- the in-between frames (float32 HxWx3, 0..1, as stored) ----
def box(a, r):
    """The mean over a (2r+1)-wide square, edges replicated."""
    for ax in (0, 1):
        pad = [(0, 0), (0, 0)]
        pad[ax] = (r + 1, r)
        c = np.cumsum(np.pad(a, pad, mode="edge"), axis=ax, dtype=np.float64)
        n = 2 * r + 1
        a = ((c[n:] - c[:-n]) if ax == 0 else (c[:, n:] - c[:, :-n])) / n
    return a.astype(np.float32)


def half(a):
    a = a[: a.shape[0] // 2 * 2, : a.shape[1] // 2 * 2]
    return (a[0::2, 0::2] + a[1::2, 0::2] + a[0::2, 1::2] + a[1::2, 1::2]) / 4


def gray(f):
    g = f @ np.array([0.299, 0.587, 0.114], np.float32)
    while g.shape[1] > FW:
        g = half(g)
    return g


def feature(g):
    """Local contrast, normalised, so flashes and glows don't read as motion."""
    m = box(g, 8)
    return (g - m) / (np.sqrt(np.maximum(box(g * g, 8) - m * m, 0)) + 0.02)


def sample(a, x, y):
    """Bilinear."""
    h, w = a.shape[:2]
    x, y = np.clip(x, 0, w - 1.001), np.clip(y, 0, h - 1.001)
    x0, y0 = x.astype(np.int32), y.astype(np.int32)
    fx, fy = (x - x0).astype(np.float32), (y - y0).astype(np.float32)
    if a.ndim == 3:
        fx, fy = fx[..., None], fy[..., None]
    i, f = y0 * w + x0, a.reshape(-1, *a.shape[2:])
    return (f[i] * (1 - fx) + f[i + 1] * fx) * (1 - fy) + (f[i + w] * (1 - fx) + f[i + w + 1] * fx) * fy


def cubic(a, x, y):
    """Catmull-Rom, for the full-size frames: bilinear would soften them."""
    h, w = a.shape[:2]
    x, y = np.clip(x, 1, w - 2.001), np.clip(y, 1, h - 2.001)
    x0, y0 = x.astype(np.int32), y.astype(np.int32)
    tx, ty = (x - x0).astype(np.float32), (y - y0).astype(np.float32)

    def weights(t):
        return ((-0.5 * t + 1) * t - 0.5) * t, (1.5 * t - 2.5) * t * t + 1, ((-1.5 * t + 2) * t + 0.5) * t, (0.5 * t - 0.5) * t * t

    wx, wy, f, i, out = weights(tx), weights(ty), a.reshape(-1, 3), y0 * w + x0, 0
    for j in range(4):
        row = 0
        for k in range(4):
            row = row + f[i + (j - 1) * w + (k - 1)] * wx[k][..., None]
        out = out + row * wy[j][..., None]
    return np.clip(out, 0, 1)


def grid(h, w):
    return np.meshgrid(np.arange(h, dtype=np.float32), np.arange(w, dtype=np.float32), indexing="ij")


def resized(u, h, w):
    """A flow field at another size, its vectors scaled with it."""
    y, x = grid(h, w)
    sx, sy = u.shape[1] / w, u.shape[0] / h
    return sample(u, (x + 0.5) * sx - 0.5, (y + 0.5) * sy - 0.5) * np.array([1 / sx, 1 / sy], np.float32)


def flow(g0, g1, rounds=(10, 10, 8, 6, 5), rad=5, damping=0.02):
    """Where each pixel of frame 0 has gone in frame 1: iterative Lucas-Kanade, coarse to fine."""
    p0, p1 = [g0], [g1]
    for _ in rounds[1:]:
        p0.append(half(p0[-1]))
        p1.append(half(p1[-1]))
    u = np.zeros(p0[-1].shape + (2,), np.float32)
    for n, (a, b) in zip(rounds, zip(p0[::-1], p1[::-1])):
        a, b = feature(a), feature(b)
        if u.shape[:2] != a.shape:
            u = resized(u, *a.shape)
        y, x = grid(*a.shape)
        for _ in range(n):
            bw = sample(b, x + u[..., 0], y + u[..., 1])
            iy, ix = np.gradient(0.5 * (a + bw))
            it = bw - a
            k = 1 / (1 + (it / 0.8) ** 2)  # large differences (glows, what's hidden) count less
            a11, a22 = box(k * ix * ix, rad) + damping, box(k * iy * iy, rad) + damping
            a12, b1, b2 = box(k * ix * iy, rad), -box(k * ix * it, rad), -box(k * iy * it, rad)
            det = a11 * a22 - a12 * a12
            u = u + np.clip(np.stack([(a22 * b1 - a12 * b2) / det, (a11 * b2 - a12 * b1) / det], -1), -1, 1)
            u = np.stack([box(u[..., 0], 1), box(u[..., 1], 1)], -1)
    return u


def between(f0, f1, t, u01, u10):
    """The frame a share t of the way from f0 to f1, and how far the two warps disagree (mean, 0..1)."""
    h, w = f0.shape[:2]
    y, x = grid(*u01.shape[:2])
    fh, fw = u01.shape[:2]
    # forward and backward agreement, on each side
    c0 = u01 + sample(u10, x + u01[..., 0], y + u01[..., 1])
    c1 = u10 + sample(u01, x + u10[..., 0], y + u10[..., 1])
    v0, v1 = np.exp(-(c0**2).sum(-1) / 2), np.exp(-(c1**2).sum(-1) / 2)

    def seen(u, s):  # the flow as the in-between frame sees it
        q = u
        for _ in range(2):
            q = sample(u, x - s * q[..., 0], y - s * q[..., 1])
        return q

    a0, a1 = seen(u01, t), seen(u10, 1 - t)
    trust = np.stack([
        sample(v0, x - t * a0[..., 0], y - t * a0[..., 1]),
        sample(v1, x - (1 - t) * a1[..., 0], y - (1 - t) * a1[..., 1]),
    ], -1)
    out, res, scale = np.empty_like(f0), 0.0, np.array([w / fw, h / fh], np.float32)
    for top in range(0, h, 120):  # in bands, so a worker stays small
        n = min(120, h - top)
        yy, xx = grid(n, w)
        yy = yy + top
        px, py = (xx + 0.5) * (fw / w) - 0.5, (yy + 0.5) * (fh / h) - 0.5
        m0, m1, k = sample(a0, px, py) * scale, sample(a1, px, py) * scale, sample(trust, px, py)
        w0 = cubic(f0, xx - t * m0[..., 0], yy - t * m0[..., 1])
        w1 = cubic(f1, xx - (1 - t) * m1[..., 0], yy - (1 - t) * m1[..., 1])
        s0, s1 = (1 - t) * (k[..., 0] + 0.02), t * (k[..., 1] + 0.02)
        q = (s1 / (s0 + s1))[..., None]
        out[top : top + n] = w0 * (1 - q) + w1 * q
        res += float(np.abs(w0 - w1).mean()) * n
    return out, res / h


# ---- files ----
def read_png(path):
    im = bpy.data.images.load(path, check_existing=False)
    q = np.empty(im.size[0] * im.size[1] * 4, np.float32)
    im.pixels.foreach_get(q)
    q = q.reshape(im.size[1], im.size[0], 4)[::-1, :, :3].copy()
    bpy.data.images.remove(im)
    return q


def write_png(path, f):
    o = np.ones((f.shape[0], f.shape[1], 4), np.float32)
    o[..., :3] = f
    im = bpy.data.images.new("o", o.shape[1], o.shape[0])
    im.pixels.foreach_set(o[::-1].ravel())
    im.filepath_raw, im.file_format = path, "PNG"
    im.save()
    bpy.data.images.remove(im)


def sequencer():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.sequence_editor_create()
    r = sc.render
    r.resolution_x, r.resolution_y, r.resolution_percentage = W, H, 100
    r.fps, r.fps_base, r.use_sequencer, r.use_compositing, r.dither_intensity = FPS, 1, True, False, 0
    r.use_file_extension = False
    sc.view_settings.view_transform, sc.view_settings.look = "Standard", "None"
    ed = sc.sequence_editor
    return sc, ed.strips if hasattr(ed, "strips") else ed.sequences


def extract(work):
    last = {}
    for clip, pos in SHOTS.values():
        last[clip] = max(last.get(clip, 1), int(max(pos)) + 1)
    for clip, n in last.items():
        sc, strips = sequencer()
        st = strips.new_movie("m", f"{work}/orig/{clip}.mp4", 1, 1)
        st.transform.scale_x = st.transform.scale_y = W / st.elements[0].orig_width
        r = sc.render
        r.image_settings.file_format, r.image_settings.color_mode, r.image_settings.compression = "PNG", "RGB", 5
        sc.frame_start, sc.frame_end = 1, min(n, st.frame_duration)
        r.filepath = f"{work}/fr/{clip}/f####.png"
        bpy.ops.render.render(animation=True)


def make_between(work, me, count, names):
    jobs = {}
    for name in names or SHOTS:
        clip, pos = SHOTS[name]
        os.makedirs(f"{work}/rt/{name}", exist_ok=True)
        for j, p in enumerate(pos):
            i = int(p + 1e-6)
            t = p - i
            t = 0.0 if t < 0.04 else t
            if t > 0.96:
                i, t = i + 1, 0.0
            jobs.setdefault((clip, i, t > 0), []).append((t, f"{work}/rt/{name}/j{j + 1:04d}.png"))
    for k, (clip, i, moving) in enumerate(jobs):
        todo = [(t, o) for t, o in jobs[clip, i, moving] if k % count == me and not os.path.exists(o)]
        src = [f"{work}/fr/{clip}/f{i + d:04d}.png" for d in (0, 1)]
        if todo and not moving:
            for _, o in todo:
                shutil.copyfile(src[0], o)
        elif todo:
            f0, f1 = read_png(src[0]), read_png(src[1])
            g0, g1 = gray(f0), gray(f1)
            u01, u10 = flow(g0, g1), flow(g1, g0)
            for t, o in todo:
                f, res = between(f0, f1, t, u01, u10)
                kept = res > MAX_RES.get(clip, MAX_RES_ELSE)
                if kept:
                    shutil.copyfile(src[int(t >= 0.5)], o)
                else:
                    write_png(o, f)
                print(f"{clip} {i + t:.2f} disagreement {res:.4f}{' real frame kept' if kept else ''}", flush=True)


def framing(keys, u):
    for (u0, *k0), (u1, *k1) in zip(keys, keys[1:]):
        if u <= u1:
            t = (u - u0) / (u1 - u0)
            t = t * t * (3 - 2 * t) if len(keys) > 2 else t
            return [p + (q - p) * t for p, q in zip(k0, k1)]
    return keys[-1][1:]


def compose(work, name):
    sc, strips = sequencer()
    at = 1
    for p, (shot, keys, *limit) in enumerate(CLIPS[name]):
        n = limit[0] if limit else len(SHOTS[shot][1])
        start = at if p == 0 else at - FADE
        st = strips.new_image(f"p{p}", f"{work}/rt/{shot}/j0001.png", 1 + p, start)
        for j in range(2, n + 1):
            st.elements.append(f"j{j:04d}.png")
        st.frame_final_duration = n
        st.transform.filter = "CUBIC_MITCHELL"
        for j in range(n if keys is not FULL else 1):
            z, cx, cy = framing(keys, j / (n - 1))
            t = st.transform
            t.scale_x = t.scale_y = z
            t.offset_x, t.offset_y = (0.5 - cx) * W * z, (cy - 0.5) * H * z
            for prop in ("scale_x", "scale_y", "offset_x", "offset_y"):
                t.keyframe_insert(prop, frame=start + j)
        if p:
            st.blend_type = "ALPHA_OVER"
            for j in range(FADE + 1):
                u = j / FADE
                st.blend_alpha = u * u * (3 - 2 * u)
                st.keyframe_insert("blend_alpha", frame=start + j)
        at = start + n
    sc.frame_start, sc.frame_end = 1, at - 1
    r = sc.render
    r.image_settings.media_type = "VIDEO"
    r.image_settings.file_format = "FFMPEG"
    f = r.ffmpeg
    f.format, f.codec, f.constant_rate_factor, f.ffmpeg_preset = "MPEG4", "H264", "HIGH", "BEST"
    f.gopsize, f.use_max_b_frames, f.max_b_frames, f.audio_codec = 60, True, 0, "NONE"
    os.makedirs(f"{work}/out", exist_ok=True)
    r.filepath = f"{work}/out/{name}.mp4"
    bpy.ops.render.render(animation=True)
    print(f"composed {name}: {at - 1} frames, {(at - 1) / FPS:.2f} s", flush=True)


def self_test():
    assert ramp(1, 3, 0.5) == [1, 1.5, 2, 2.5, 3] and ramp(3, 1, 1) == [3, 2, 1]
    e = eased(0, 10, 0.5, 0.25)
    assert e[0] == 0 and e[-1] == 10 and all(b > a for a, b in zip(e, e[1:])) and e[1] - e[0] > e[-3] - e[-4]
    for clip, parts in CLIPS.items():
        for shot, keys, *_ in parts:
            for k in range(101):  # never past the picture's edge
                z, cx, cy = framing(keys, k / 100)
                assert z >= 1 and 0.5 / z - 1e-6 <= min(cx, cy, 1 - cx, 1 - cy), (clip, shot, k, z, cx, cy)
    # a smooth texture moved 6 px across and 2 down: the frame halfway is the texture moved half as far
    rng = np.random.default_rng(1)
    big = box(rng.random((FH + 80, FW + 80), dtype=np.float32), 3) * 6 - 2.5

    def moved(dx, dy):
        y, x = grid(FH, FW)
        return np.repeat(np.clip(sample(big, x + 40 - dx, y + 40 - dy), 0, 1)[..., None], 3, -1)

    f0, f1, want = moved(0, 0), moved(6, 2), moved(3, 1)
    got, _ = between(f0, f1, 0.5, flow(gray(f0), gray(f1)), flow(gray(f1), gray(f0)))
    inner = (slice(20, -20), slice(20, -20))
    err, blend = np.abs(got - want)[inner].mean(), np.abs((f0 + f1) / 2 - want)[inner].mean()
    assert err < blend / 5, (err, blend)
    print(f"self-test ok (in-between error {err:.4f}, plain blend {blend:.4f})")


def main():
    work, stage, *rest = sys.argv[sys.argv.index("--") + 1 :]
    work = work.replace("\\", "/").rstrip("/")
    if stage == "extract":
        extract(work)
    elif stage == "between":
        make_between(work, int(rest[0]), int(rest[1]), rest[2:])
    elif stage == "compose":
        for name in rest or CLIPS:
            compose(work, name)
    elif stage == "self-test":
        self_test()
    else:
        sys.exit(f"unknown stage {stage}")


main()
