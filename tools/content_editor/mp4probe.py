"""Reads an MP4 or QuickTime file's box structure (no ffmpeg): container, faststart, fragmentation, duration,
video codec, size and frame rate, and whether there's an audio track. Never raises on bad input.

Why it matters to Adventio: a fragmented MP4 (moof boxes, or mvex in the moov) plays on the headset, but the
player reports position 0, so the app never sees the first frame and the thumbnail stays over the video.
"""
import struct

LFS_POINTER = b"version https://git-lfs.github.com/spec/v1"
_CONTAINERS = {b"moov", b"trak", b"mdia", b"minf", b"stbl", b"edts", b"dinf"}
_CODECS = {
    "avc1": "H.264",
    "avc3": "H.264",
    "hvc1": "HEVC",
    "hev1": "HEVC",
    "mp4v": "MPEG-4",
    "ap4h": "ProRes",
    "ap4x": "ProRes",
    "apch": "ProRes",
    "apcn": "ProRes",
    "apcs": "ProRes",
    "apco": "ProRes",
    "av01": "AV1",
    "vp09": "VP9",
}
_AVC_PROFILES = {66: "Baseline", 77: "Main", 88: "Extended", 100: "High", 110: "High 10", 122: "High 4:2:2", 244: "High 4:4:4"}
_HEVC_PROFILES = {1: "Main", 2: "Main 10", 3: "Main Still Picture"}


class _Truncated(Exception):
    pass


def _boxes(f, start, end):
    pos = start
    while pos + 8 <= end:
        f.seek(pos)
        header = f.read(8)
        if len(header) < 8:
            raise _Truncated("box header past the end of the file")
        size, kind = struct.unpack(">I4s", header)
        header_len = 8
        if size == 1:
            ext = f.read(8)
            if len(ext) < 8:
                raise _Truncated("64-bit box size past the end of the file")
            size = struct.unpack(">Q", ext)[0]
            header_len = 16
        elif size == 0:
            size = end - pos
        if size < header_len or pos + size > end:
            raise _Truncated(f"box {kind!r} at {pos} runs past its parent (truncated or corrupt file)")
        yield kind, pos + header_len, pos + size
        pos += size


def _read(f, at, n):
    f.seek(at)
    data = f.read(n)
    if len(data) < n:
        raise _Truncated("field past the end of its box")
    return data


def _times(f, body):
    """(timescale, duration) of an mvhd or mdhd box body."""
    version = _read(f, body, 1)[0]
    if version == 1:
        return struct.unpack(">IQ", _read(f, body + 20, 12))
    return struct.unpack(">II", _read(f, body + 12, 8))


def _track(f, start, end):
    track = {"kind": None}
    for kind, body, box_end in _boxes(f, start, end):
        if kind == b"tkhd":
            width, height = struct.unpack(">II", _read(f, box_end - 8, 8))
            track["width"], track["height"] = width >> 16, height >> 16
        elif kind == b"mdia":
            for mkind, mbody, mend in _boxes(f, body, box_end):
                if mkind == b"mdhd":
                    track["timescale"], track["duration"] = _times(f, mbody)
                elif mkind == b"hdlr":
                    track["kind"] = _read(f, mbody + 8, 4).decode("latin-1")
                elif mkind == b"minf":
                    _media_info(f, mbody, mend, track)
    return track


def _media_info(f, start, end, track):
    for kind, body, box_end in _boxes(f, start, end):
        if kind == b"stbl":
            for skind, sbody, send in _boxes(f, body, box_end):
                if skind == b"stsd" and send - sbody >= 16:
                    entry = sbody + 8
                    entry_size, fmt = struct.unpack(">I4s", _read(f, entry, 8))
                    fourcc = fmt.decode("latin-1")
                    track["codec"] = fourcc
                    entry_end = min(entry + entry_size, send)
                    children = entry + 8 + 8 + 70  # SampleEntry (8) + VisualSampleEntry fields (70)
                    if fourcc in ("avc1", "avc3", "hvc1", "hev1") and children < entry_end:
                        for ckind, cbody, _ in _boxes(f, children, entry_end):
                            if ckind == b"avcC":
                                _, profile, _, level = _read(f, cbody, 4)
                                track["profile"] = _AVC_PROFILES.get(profile, f"profile {profile}")
                                track["level"] = f"{level / 10:.1f}"
                            elif ckind == b"hvcC":
                                profile = _read(f, cbody + 1, 1)[0] & 0x1F
                                track["profile"] = _HEVC_PROFILES.get(profile, f"profile {profile}")
                elif skind == b"stts" and send - sbody >= 8:
                    count = struct.unpack(">I", _read(f, sbody + 4, 4))[0]
                    samples = 0
                    for i in range(min(count, (send - sbody - 8) // 8)):
                        samples += struct.unpack(">I", _read(f, sbody + 8 + i * 8, 4))[0]
                    track["samples"] = samples
        elif kind in _CONTAINERS:
            _media_info(f, body, box_end, track)


def probe(path):
    """A dict describing the file; `error` is set when it can't be read as MP4/QuickTime."""
    result = {
        "container": None,
        "brand": None,
        "size": 0,
        "faststart": None,
        "fragmented": False,
        "fragments": 0,
        "durationS": None,
        "video": None,
        "audio": False,
        "lfsPointer": False,
        "error": None,
    }
    try:
        with open(path, "rb") as f:
            f.seek(0, 2)
            end = f.tell()
            result["size"] = end
            f.seek(0)
            head = f.read(len(LFS_POINTER))
            if head == LFS_POINTER:
                result["lfsPointer"] = True
                result["error"] = "a Git LFS pointer file, not the video itself (run `git lfs pull`)"
                return result
            moov = None
            order = []
            for kind, body, box_end in _boxes(f, 0, end):
                order.append(kind)
                if kind == b"ftyp":
                    result["brand"] = _read(f, body, 4).decode("latin-1")
                elif kind == b"moov":
                    moov = (body, box_end)
                elif kind == b"moof":
                    result["fragments"] += 1
            if moov is None:
                result["error"] = "no moov box: not an MP4 or QuickTime file the player can open"
                return result
            result["container"] = "mov" if (result["brand"] or "qt  ") == "qt  " else "mp4"
            if b"mdat" in order:
                result["faststart"] = order.index(b"moov") < order.index(b"mdat")
            tracks = []
            movie_scale = movie_duration = 0
            fragment_duration = None
            for kind, body, box_end in _boxes(f, *moov):
                if kind == b"mvhd":
                    movie_scale, movie_duration = _times(f, body)
                elif kind == b"mvex":
                    result["fragmented"] = True
                    for xkind, xbody, _ in _boxes(f, body, box_end):
                        if xkind == b"mehd":
                            version = _read(f, xbody, 1)[0]
                            fmt, size = (">Q", 8) if version == 1 else (">I", 4)
                            fragment_duration = struct.unpack(fmt, _read(f, xbody + 4, size))[0]
                elif kind == b"trak":
                    tracks.append(_track(f, body, box_end))
            if result["fragments"]:
                result["fragmented"] = True
            if movie_scale and movie_duration:
                result["durationS"] = round(movie_duration / movie_scale, 3)
            elif movie_scale and fragment_duration:
                result["durationS"] = round(fragment_duration / movie_scale, 3)
            for track in tracks:
                if track.get("kind") == "soun":
                    result["audio"] = True
                elif track.get("kind") == "vide" and result["video"] is None:
                    codec = track.get("codec")
                    video = {
                        "codec": codec,
                        "codecName": _CODECS.get(codec or "", codec or "unknown"),
                        "profile": track.get("profile"),
                        "level": track.get("level"),
                        "width": track.get("width"),
                        "height": track.get("height"),
                        "fps": None,
                    }
                    scale, duration, samples = track.get("timescale"), track.get("duration"), track.get("samples")
                    if scale and duration and samples:
                        video["fps"] = round(samples * scale / duration, 2)
                    result["video"] = video
            if result["video"] is None:
                result["error"] = "no video track"
    except _Truncated as e:
        result["error"] = str(e)
    except (OSError, struct.error, ValueError, IndexError) as e:
        result["error"] = f"can't read the file ({e.__class__.__name__}: {e})"
    return result
