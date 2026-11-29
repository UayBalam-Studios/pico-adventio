#!/usr/bin/env python3
"""Cut a clip losslessly at its keyframes (2026-11-29; The Last Word's beats are parts of Arcology Nine's clips).

    python3.11 -I -B tools/clip_cut.py <in.mp4> --info
    python3.11 -I -B tools/clip_cut.py <in.mp4> <out.mp4> --start <s> [--end <s>]
    python3.11 -I -B tools/clip_cut.py --self-test

It copies the video track's samples from the keyframe at --start up to the one at --end (or the clip's end), untouched, into
a regular MP4 with its index first; any sound is left out (the app never plays a clip's). Both times must fall on keyframes
(--info lists them), so nothing is decoded or encoded again. Stdlib only.
"""

import argparse
import struct
import sys
import tempfile
from pathlib import Path

CONTAINERS = {b"moov", b"trak", b"mdia", b"minf", b"stbl"}


def boxes(data, start=0, end=None):
    """(type, body start, body end, box start) of each box in [start, end)."""
    at, end = start, len(data) if end is None else end
    while at + 8 <= end:
        size, kind = struct.unpack(">I4s", data[at : at + 8])
        head = 8
        if size == 1:
            size, head = struct.unpack(">Q", data[at + 8 : at + 16])[0], 16
        elif size == 0:
            size = end - at
        if size < head:
            raise ValueError(f"bad box {kind!r} at {at}")
        yield kind, at + head, at + size, at
        at += size


def find(data, path, start=0, end=None):
    """The body of the first box at [path], a list of types."""
    for kind, a, b, _ in boxes(data, start, end):
        if kind == path[0]:
            return (a, b) if len(path) == 1 else find(data, path[1:], a, b)
    return None


def box(kind, *bodies):
    body = b"".join(bodies)
    return struct.pack(">I4s", 8 + len(body), kind) + body


def full(kind, body, version=0, flags=0):
    return box(kind, struct.pack(">I", version << 24 | flags), body)


class Track:
    """The clip's video track: its samples' decode times, composition offsets, sizes, file offsets and keyframes."""

    def __init__(self, data):
        self.data = data
        moov = find(data, [b"moov"])
        if moov is None:
            raise ValueError("no moov box: not a regular MP4")
        if any(kind == b"moof" for kind, *_ in boxes(data)):
            raise ValueError("a fragmented MP4: remux it first")
        self.mvhd = find(data, [b"mvhd"], *moov)
        trak = None
        for kind, a, b, _ in boxes(data, *moov):
            if kind == b"trak":
                h = find(data, [b"mdia", b"hdlr"], a, b)
                if data[h[0] + 8 : h[0] + 12] == b"vide":
                    trak = (a, b)
                    break
        if trak is None:
            raise ValueError("no video track")
        self.trak = trak
        self.tkhd = find(data, [b"tkhd"], *trak)
        self.mdhd = find(data, [b"mdia", b"mdhd"], *trak)
        self.hdlr = find(data, [b"mdia", b"hdlr"], *trak)
        self.minf = find(data, [b"mdia", b"minf"], *trak)
        self.stbl = find(data, [b"mdia", b"minf", b"stbl"], *trak)
        version = data[self.mdhd[0]]
        self.timescale = struct.unpack(">I", data[self.mdhd[0] + (20 if version else 12) : self.mdhd[0] + (24 if version else 16)])[0]
        self.read_samples()

    def table(self, kind):
        at = find(self.data, [kind], *self.stbl)
        return None if at is None else self.data[at[0] : at[1]]

    def read_samples(self):
        u32 = lambda d, i: struct.unpack(">I", d[i : i + 4])[0]
        stts, stsz, stsc = self.table(b"stts"), self.table(b"stsz"), self.table(b"stsc")
        self.deltas = []
        for i in range(u32(stts, 4)):
            self.deltas += [u32(stts, 12 + 8 * i)] * u32(stts, 8 + 8 * i)
        count = u32(stsz, 8)
        self.sizes = [u32(stsz, 4)] * count if u32(stsz, 4) else [u32(stsz, 12 + 4 * i) for i in range(count)]
        ctts = self.table(b"ctts")
        self.ctts_version = ctts[0] if ctts else 0
        self.offsets = [0] * count
        if ctts:
            self.offsets = []
            for i in range(u32(ctts, 4)):
                n, o = struct.unpack(">Ii" if self.ctts_version else ">II", ctts[8 + 8 * i : 16 + 8 * i])
                self.offsets += [o] * n
        stss = self.table(b"stss")
        self.keys = [u32(stss, 8 + 4 * i) - 1 for i in range(u32(stss, 4))] if stss else list(range(count))
        stco = self.table(b"stco")
        if stco:
            chunks = [u32(stco, 8 + 4 * i) for i in range(u32(stco, 4))]
        else:
            co64 = self.table(b"co64")
            chunks = [struct.unpack(">Q", co64[8 + 8 * i : 16 + 8 * i])[0] for i in range(u32(co64, 4))]
        runs = [(u32(stsc, 8 + 12 * i), u32(stsc, 12 + 12 * i)) for i in range(u32(stsc, 4))]
        self.positions = []
        sample = 0
        for c, at in enumerate(chunks, start=1):
            per = [n for first, n in runs if first <= c][-1]
            for _ in range(per):
                if sample < count:
                    self.positions.append(at)
                    at += self.sizes[sample]
                    sample += 1
        self.times = []
        t = 0
        for d in self.deltas[:count]:
            self.times.append(t)
            t += d
        self.end = t
        self.count = count

    def seconds(self, sample):
        """When [sample] starts, by its decode time (a keyframe's shows first in its group)."""
        return (self.times[sample] if sample < self.count else self.end) / self.timescale

    def key_at(self, s, what):
        for k in self.keys + [self.count]:
            if abs(self.seconds(k) - s) < 0.5 * max(self.deltas) / self.timescale:
                return k
        raise ValueError(f"{what} {s} s isn't on a keyframe: {', '.join(f'{self.seconds(k):.3f}' for k in self.keys)}")

    def leading(self, first, last):
        """Samples of [first, last) shown before their first keyframe: they need the group before, so it isn't a clean cut."""
        shown = lambda i: self.times[i] + self.offsets[i]
        return [i for i in range(first + 1, last) if shown(i) < shown(first)]


def runs_of(values):
    out = []
    for v in values:
        if out and out[-1][1] == v:
            out[-1][0] += 1
        else:
            out.append([1, v])
    return out


def cut(data, start, end=None):
    t = Track(data)
    first = t.key_at(start, "--start")
    last = t.count if end is None else t.key_at(end, "--end")
    if last <= first:
        raise ValueError("nothing between --start and --end")
    if t.leading(first, last):
        raise ValueError("the group at --start is open: its first frames need the group before it")
    n = last - first
    duration = (t.times[last] if last < t.count else t.end) - t.times[first]
    sizes = t.sizes[first:last]
    samples = b"".join(data[p : p + s] for p, s in zip(t.positions[first:last], sizes))
    shift = t.offsets[first]
    table = lambda rows, fmt: struct.pack(">I", len(rows)) + b"".join(struct.pack(fmt, *r) for r in rows)
    stsd = t.table(b"stsd")
    ftyp = box(b"ftyp", b"isom", struct.pack(">I", 512), b"isomiso2avc1mp41")
    movie_scale = 1000
    movie_ms = round(duration * movie_scale / t.timescale)

    def moov(base):
        tables = [
            box(b"stsd", stsd),
            full(b"stts", table([(c, v) for c, v in runs_of(t.deltas[first:last])], ">II")),
            full(b"stss", table([(k - first + 1,) for k in t.keys if first <= k < last], ">I")),
        ]
        if any(t.offsets[first:last]):
            tables.append(full(b"ctts", table([(c, v) for c, v in runs_of(t.offsets[first:last])], ">Ii" if t.ctts_version else ">II"), version=t.ctts_version))
        tables += [
            full(b"stsc", table([(1, n, 1)], ">III")),
            full(b"stsz", struct.pack(">II", 0, n) + b"".join(struct.pack(">I", s) for s in sizes)),
            full(b"stco", table([(base,)], ">I")),
        ]
        rest = b"".join(data[s:e] for kind, _, e, s in boxes(data, *t.minf) if kind != b"stbl")
        tkhd = bytearray(data[t.tkhd[0] : t.tkhd[1]])
        mvhd = bytearray(data[t.mvhd[0] : t.mvhd[1]])
        mdhd = bytearray(data[t.mdhd[0] : t.mdhd[1]])
        if tkhd[0] or mvhd[0] or mdhd[0]:
            raise ValueError("64-bit headers aren't supported")
        tkhd[20:24] = struct.pack(">I", movie_ms)
        mvhd[12:20] = struct.pack(">II", movie_scale, movie_ms)
        mdhd[16:20] = struct.pack(">I", duration)
        # The first frame's composition offset is taken off, so the clip starts at its first frame.
        edts = box(b"edts", full(b"elst", struct.pack(">I", 1) + struct.pack(">Iihh", movie_ms, shift, 1, 0)))
        mdia = box(b"mdia", box(b"mdhd", bytes(mdhd)), box(b"hdlr", data[t.hdlr[0] : t.hdlr[1]]), box(b"minf", rest, box(b"stbl", *tables)))
        return box(b"moov", box(b"mvhd", bytes(mvhd)), box(b"trak", box(b"tkhd", bytes(tkhd)), edts, mdia))

    head = len(ftyp) + len(moov(0)) + 8
    return ftyp + moov(head) + box(b"mdat", samples)


def info(path):
    t = Track(path.read_bytes())
    print(f"{path.name}: {t.count} frames, {t.seconds(t.count):.3f} s, {t.timescale} ticks/s, keyframes at {', '.join(f'{t.seconds(k):.3f}' for k in t.keys)}")
    ends = t.keys[1:] + [t.count]
    open_groups = [f"{t.seconds(k):.3f}" for k, e in zip(t.keys, ends) if t.leading(k, e)]
    print(f"  composition offsets: {sorted(set(t.offsets))[:6]}, open groups: {', '.join(open_groups) or 'none'}")


def self_test():
    """Cuts a small MP4 made here and reads the pieces back."""
    frames = [bytes([i]) * (10 + i) for i in range(12)]
    stsd = struct.pack(">I", 0) + struct.pack(">I", 1) + box(b"avc1", bytes(78))
    u = lambda rows, fmt: struct.pack(">I", len(rows)) + b"".join(struct.pack(fmt, *r) for r in rows)
    ftyp = box(b"ftyp", b"isom", struct.pack(">I", 512))

    def moov(base):
        stbl = box(
            b"stbl",
            box(b"stsd", stsd),
            full(b"stts", u([(12, 100)], ">II")),
            full(b"stss", u([(1,), (5,), (9,)], ">I")),
            full(b"stsc", u([(1, 12, 1)], ">III")),
            full(b"stsz", struct.pack(">II", 0, 12) + b"".join(struct.pack(">I", len(f)) for f in frames)),
            full(b"stco", u([(base,)], ">I")),
        )
        mdhd = full(b"mdhd", struct.pack(">IIIIHH", 0, 0, 1000, 1200, 0, 0))
        hdlr = full(b"hdlr", struct.pack(">I4s", 0, b"vide") + bytes(13))
        tkhd = full(b"tkhd", bytes(80), flags=3)
        mvhd = full(b"mvhd", struct.pack(">IIII", 0, 0, 1000, 1200) + bytes(80))
        return box(b"moov", mvhd, box(b"trak", tkhd, box(b"mdia", mdhd, hdlr, box(b"minf", full(b"vmhd", bytes(8), flags=1), stbl))))

    data = ftyp + moov(len(ftyp) + len(moov(0)) + 8) + box(b"mdat", *frames)
    for start, end, want in ((0.0, 0.4, range(0, 4)), (0.4, 0.8, range(4, 8)), (0.8, None, range(8, 12)), (0.4, None, range(4, 12))):
        piece = cut(data, start, end)
        t = Track(piece)
        got = [piece[p : p + s] for p, s in zip(t.positions, t.sizes)]
        assert got == [frames[i] for i in want], (start, end)
        assert abs(t.seconds(t.count) - len(want) * 0.1) < 1e-6
        assert t.keys[0] == 0
        kinds = [k for k, *_ in boxes(piece)]
        assert kinds == [b"ftyp", b"moov", b"mdat"], kinds
    for bad in ((0.15, None), (0.4, 0.4)):
        try:
            cut(data, *bad)
            raise AssertionError(f"{bad} should be refused")
        except ValueError:
            pass
    with tempfile.TemporaryDirectory() as d:
        p = Path(d) / "x.mp4"
        p.write_bytes(data)
        info(p)
    print("self-test ok")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("source", nargs="?", type=Path)
    parser.add_argument("out", nargs="?", type=Path)
    parser.add_argument("--start", type=float, default=0.0)
    parser.add_argument("--end", type=float)
    parser.add_argument("--info", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    if args.source is None:
        parser.error("a clip is needed")
    if args.info or args.out is None:
        return info(args.source)
    try:
        piece = cut(args.source.read_bytes(), args.start, args.end)
    except ValueError as e:
        sys.exit(f"{args.source}: {e}")
    args.out.write_bytes(piece)
    print(f"wrote {args.out} ({len(piece) / 1e6:.1f} MB)")
    info(args.out)


if __name__ == "__main__":
    main()
