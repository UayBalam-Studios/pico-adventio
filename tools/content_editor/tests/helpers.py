"""Test helpers: a throwaway repo root built from the frozen fixtures, synthetic media, and a fake stills runner."""
import importlib.util
import json
import shutil
import struct
import tempfile
from pathlib import Path

import config
import content_io
import shotlist

REPO = Path(__file__).resolve().parents[3]
FIXTURES = REPO / "core" / "src" / "test" / "resources" / "fixtures"
KOTLIN_FILES = (
    config.CONTENT_LIMITS_KT,
    config.CONTENT_VALIDATOR_KT,
    config.THEATER_CONFIG_KT,
    config.ABILITY_KIND_KT,
    config.DIFFICULTY_KT,
    config.STORY_KT,
    config.CLIP_IDS_KT,
    config.VIDEO_CONFIG_KT,
    config.PROP_PLANNER_KT,
    config.APP_THEATER_CONFIG_KT,
    config.UI_CONFIG_KT,
    config.UI_THEME_KT,
    config.ROOM_CONFIG_CORE_KT,
    config.APP_ROOM_CONFIG_KT,
)

_spec = importlib.util.spec_from_file_location("gen_placeholder_props", REPO / "tools" / "gen_placeholder_props.py")
placeholders = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(placeholders)


def make_root(with_stills=True):
    """A temp repo root: fixture content in docs and assets, the catalog, the Kotlin fact files, PH stills."""
    root = Path(tempfile.mkdtemp(prefix="content-editor-test-"))
    for rel in KOTLIN_FILES:
        target = root / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(REPO / rel, target)
    for base in (config.DOCS_CONTENT, config.ASSETS_CONTENT):
        shutil.copytree(FIXTURES / "content", root / base)
    catalog = root / config.CATALOG
    catalog.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(FIXTURES / "props" / "catalog.json", catalog)
    for prop_id, spec in placeholders.CATALOG.items():
        (catalog.parent / placeholders.file_name(prop_id, False)).write_bytes(placeholders.build_glb(prop_id, spec, False))
    if with_stills:
        FakeStills()(root)
    return root


def remove_root(root):
    shutil.rmtree(root, ignore_errors=True)


def jpeg(width=640, height=360):
    """A minimal JPEG header with a SOF0 frame size and an EOI; enough for the size parser."""
    app0 = b"\xff\xe0" + struct.pack(">H", 16) + b"JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00"
    sof0 = b"\xff\xc0" + struct.pack(">HBHHB", 11, 8, height, width, 1) + b"\x01\x11\x00"
    return b"\xff\xd8" + app0 + sof0 + b"\xff\xd9"


def box(kind, payload=b""):
    return struct.pack(">I4s", 8 + len(payload), kind) + payload


def mp4(
    fragmented=False,
    faststart=True,
    codec=b"avc1",
    width=1920,
    height=1080,
    seconds=6,
    fps=30,
    audio=False,
    brand=b"isom",
    profile=100,
    level=40,
):
    """A small synthetic MP4/QuickTime with one video track (and optionally an audio track)."""
    timescale = fps * 1000
    samples = seconds * fps
    ftyp = box(b"ftyp", brand + b"\x00\x00\x00\x00isom")
    mvhd = box(b"mvhd", bytes(4) + bytes(8) + struct.pack(">II", 1000, 0 if fragmented else seconds * 1000) + bytes(80))
    tkhd = box(b"tkhd", bytes(76) + struct.pack(">II", width << 16, height << 16))
    mdhd = box(b"mdhd", bytes(4) + bytes(8) + struct.pack(">II", timescale, 0 if fragmented else seconds * timescale) + bytes(4))

    def hdlr(kind):
        return box(b"hdlr", bytes(4) + bytes(4) + kind + bytes(12) + b"\x00")

    if codec in (b"avc1", b"avc3"):
        config_box = box(b"avcC", bytes([1, profile, 0, level]) + bytes(4))
    elif codec in (b"hvc1", b"hev1"):
        config_box = box(b"hvcC", bytes([1, 1]) + bytes(20))
    else:
        config_box = b""
    entry_body = bytes(8) + bytes(70) + config_box
    entry = struct.pack(">I4s", 8 + len(entry_body), codec) + entry_body
    stsd = box(b"stsd", bytes(4) + struct.pack(">I", 1) + entry)
    stts = box(b"stts", bytes(4) + struct.pack(">III", 1, samples, timescale // fps))
    video_trak = box(b"trak", tkhd + box(b"mdia", mdhd + hdlr(b"vide") + box(b"minf", box(b"stbl", stsd + stts))))
    tracks = video_trak
    if audio:
        audio_trak = box(b"trak", box(b"tkhd", bytes(84)) + box(b"mdia", box(b"mdhd", bytes(24)) + hdlr(b"soun")))
        tracks += audio_trak
    mvex = box(b"mvex", box(b"mehd", bytes(4) + struct.pack(">I", seconds * 1000))) if fragmented else b""
    moov = box(b"moov", mvhd + tracks + mvex)
    mdat = box(b"mdat", bytes(64))
    body = moov + mdat if faststart else mdat + moov
    if fragmented:
        body += box(b"moof", box(b"mfhd", bytes(8))) + box(b"mdat", bytes(32))
        body += box(b"moof", box(b"mfhd", bytes(8))) + box(b"mdat", bytes(32))
    return ftyp + body


def mp3(seconds=2, id3=True, xing_frames=None):
    """A minimal MPEG-1 Layer III file: 128 kbps, 44.1 kHz stereo frames of silence (417 bytes each, so 16000 bytes a
    second), after an optional ID3v2 tag; [xing_frames] puts an Info header in the first frame."""
    frame = b"\xff\xfb\x90\x00" + bytes(413)
    count = seconds * 16000 // len(frame)
    first = frame
    if xing_frames is not None:
        info = b"Info" + struct.pack(">II", 1, xing_frames)
        first = frame[:36] + info + frame[36 + len(info) :]
    tag = b"ID3\x04\x00\x00\x00\x00\x00\x0a" + bytes(10) if id3 else b""
    return tag + first + frame * (count - 1)


def wrap_glb(data, *, scale=1.0, translation=(0.0, 0.0, 0.0), matrix=None, gltf_edit=None):
    """[data] (a .glb) with its scene under one more root node, and optionally its JSON changed by gltf_edit(gltf)."""
    json_len = struct.unpack_from("<I", data, 12)[0]
    gltf = json.loads(data[20 : 20 + json_len])
    node = {"name": "export_root", "children": list(gltf["scenes"][0]["nodes"])}
    if matrix is not None:
        node["matrix"] = list(matrix)
    else:
        node.update(scale=[scale] * 3, translation=list(translation))
    gltf["nodes"].append(node)
    gltf["scenes"][0]["nodes"] = [len(gltf["nodes"]) - 1]
    if gltf_edit:
        gltf_edit(gltf)
    encoded = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    encoded += b" " * (-len(encoded) % 4)
    rest = data[20 + json_len :]
    return struct.pack("<4sII", b"glTF", 2, 20 + len(encoded) + len(rest)) + struct.pack("<I4s", len(encoded), b"JSON") + encoded + rest


def glb(prop_id="pine_tree", **wrap):
    """A placeholder model from tools/gen_placeholder_props.py, optionally wrapped (see wrap_glb)."""
    data = placeholders.build_glb(prop_id, placeholders.CATALOG[prop_id], False)
    return wrap_glb(data, **wrap) if wrap else data


def png(width=512, height=512, complete=True):
    """A minimal PNG: the signature, an IHDR with the size, and (unless cut short) an IEND chunk."""
    ihdr = struct.pack(">II", width, height) + bytes([8, 6, 0, 0, 0])
    data = b"\x89PNG\r\n\x1a\n" + struct.pack(">I", len(ihdr)) + b"IHDR" + ihdr + b"\0\0\0\0"
    return data + (b"\0\0\0\0IEND\xaeB`\x82" if complete else b"")


class FakeStills:
    """Stands in for gen_placeholder_stills.ps1: writes PH_<name>.jpg for clips with no media at all."""

    def __init__(self):
        self.calls = 0

    def __call__(self, root):
        self.calls += 1
        root = Path(root)
        repo = content_io.Repo(root)
        snap = repo.load()
        # The real script reads the app's copy of the content.
        assets = root / config.ASSETS_CONTENT
        stories = [json.loads(p.read_text(encoding="utf-8")) for p in sorted((assets / config.STORIES_DIR).glob("*.json"))]
        written = 0
        for row in shotlist.rows_for(stories, snap.genres):
            folder = root / config.VIDEO_DIR / row.folder
            names = {p.name for p in folder.iterdir()} if folder.is_dir() else set()
            if names & {f"{row.name}.mp4", f"{row.name}.mov", f"PH_{row.name}.mp4", f"{row.name}.jpg", f"PH_{row.name}.jpg"}:
                continue
            folder.mkdir(parents=True, exist_ok=True)
            (folder / f"PH_{row.name}.jpg").write_bytes(jpeg())
            written += 1
        return {"ok": True, "written": written, "log": f"placeholder stills written: {written}"}


def load_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))
