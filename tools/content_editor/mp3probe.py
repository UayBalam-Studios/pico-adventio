"""Reads an MP3 file's first MPEG audio frame (no ffmpeg): MPEG version, layer, bitrate, sample rate, channels and
duration, from a Xing/Info or VBRI header when there is one, else from the size at a constant bitrate. Skips an
ID3v2 tag at the start and an ID3v1 tag at the end. Never raises on bad input.

The app plays voice tracks (2026-10-27) through Android's MediaPlayer, which reads MPEG-1/2 Layer III.
"""
import os
import struct

import mp4probe

LFS_POINTER = mp4probe.LFS_POINTER
_SEARCH_BYTES = 64 * 1024  # how far past the ID3 tag the first frame may start
_VERSIONS = {0: "MPEG-2.5", 2: "MPEG-2", 3: "MPEG-1"}
_LAYERS = {1: 3, 2: 2, 3: 1}
# Bitrates in kbps by version family and layer: [MPEG-1][layer], [MPEG-2/2.5][layer].
_BITRATES = {
    ("1", 1): [0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448],
    ("1", 2): [0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384],
    ("1", 3): [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320],
    ("2", 1): [0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256],
    ("2", 2): [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160],
    ("2", 3): [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160],
}
_SAMPLE_RATES = {3: [44100, 48000, 32000], 2: [22050, 24000, 16000], 0: [11025, 12000, 8000]}


def _id3v2_size(head):
    """The length of an ID3v2 tag at the start (header, body and footer), or 0."""
    if len(head) < 10 or head[:3] != b"ID3":
        return 0
    body = (head[6] & 0x7F) << 21 | (head[7] & 0x7F) << 14 | (head[8] & 0x7F) << 7 | (head[9] & 0x7F)
    footer = 10 if head[5] & 0x10 else 0
    return 10 + body + footer


def frame_header(header):
    """The fields of a 4-byte MPEG audio frame header, or None when it isn't a valid one."""
    if len(header) < 4 or header[0] != 0xFF or header[1] & 0xE0 != 0xE0:
        return None
    version_bits = (header[1] >> 3) & 0x03
    layer_bits = (header[1] >> 1) & 0x03
    bitrate_index = header[2] >> 4
    rate_index = (header[2] >> 2) & 0x03
    if version_bits == 1 or layer_bits == 0 or bitrate_index in (0, 15) or rate_index == 3:
        return None
    layer = _LAYERS[layer_bits]
    family = "1" if version_bits == 3 else "2"
    kbps = _BITRATES[(family, layer)][bitrate_index]
    rate = _SAMPLE_RATES[version_bits][rate_index]
    channels = 1 if (header[3] >> 6) == 3 else 2
    if layer == 1:
        samples = 384
    elif layer == 2 or family == "1":
        samples = 1152
    else:
        samples = 576
    return {"version": _VERSIONS[version_bits], "family": family, "layer": layer, "kbps": kbps, "sampleRate": rate, "channels": channels, "samples": samples}


def probe(path):
    """{error, lfsPointer, version, layer, bitrateKbps, sampleRate, channels, durationS, vbr, size}."""
    result = {"error": None, "lfsPointer": False, "version": None, "layer": None, "bitrateKbps": None, "sampleRate": None, "channels": None, "durationS": None, "vbr": False, "size": None}
    try:
        size = os.path.getsize(path)
        result["size"] = size
        with open(path, "rb") as f:
            head = f.read(10)
            if head + f.read(len(LFS_POINTER) - len(head)) == LFS_POINTER:
                result["lfsPointer"] = True
                result["error"] = "a Git LFS pointer file, not the audio itself (run `git lfs pull`)"
                return result
            start = _id3v2_size(head)
            f.seek(start)
            window = f.read(_SEARCH_BYTES)
            offset, frame = None, None
            for i in range(len(window) - 3):
                frame = frame_header(window[i : i + 4])
                if frame:
                    offset = start + i
                    break
            if frame is None:
                result["error"] = "no MPEG audio frame found; not an MP3"
                return result
            tail = b""
            if size - offset >= 128:
                f.seek(size - 128)
                tail = f.read(3)
            audio_bytes = size - offset - (128 if tail == b"TAG" else 0)
            f.seek(offset)
            first = f.read(512)
    except OSError as e:
        result["error"] = f"can't read the file: {e}"
        return result
    result.update(version=frame["version"], layer=frame["layer"], bitrateKbps=frame["kbps"], sampleRate=frame["sampleRate"], channels=frame["channels"])
    # A Xing/Info header sits after the side information; VBRI 32 bytes after the frame header.
    side = (32 if frame["channels"] == 2 else 17) if frame["family"] == "1" else (17 if frame["channels"] == 2 else 9)
    frames = None
    xing = first[4 + side : 4 + side + 12]
    if xing[:4] in (b"Xing", b"Info") and len(xing) == 12:
        flags = struct.unpack(">I", xing[4:8])[0]
        if flags & 0x1:
            frames = struct.unpack(">I", xing[8:12])[0]
        result["vbr"] = xing[:4] == b"Xing"
    elif first[36:40] == b"VBRI" and len(first) >= 36 + 18:
        frames = struct.unpack(">I", first[36 + 14 : 36 + 18])[0]
        result["vbr"] = True
    if frames:
        result["durationS"] = round(frames * frame["samples"] / frame["sampleRate"], 3)
    else:
        result["durationS"] = round(audio_bytes * 8 / (frame["kbps"] * 1000), 3)
    return result
