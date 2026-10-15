"""Test helpers: a throwaway repo root built from the frozen fixtures, synthetic media, and a fake stills runner."""
import json
import shutil
import struct
import tempfile
from pathlib import Path

import config
import content_io
import shotlist
import kotlin_facts

REPO = Path(__file__).resolve().parents[3]
FIXTURES = REPO / "core" / "src" / "test" / "resources" / "fixtures"
KOTLIN_FILES = (
    config.CONTENT_LIMITS_KT,
    config.CONTENT_VALIDATOR_KT,
    config.THEATER_CONFIG_KT,
    config.ABILITY_KIND_KT,
    config.VIDEO_CONFIG_KT,
)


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


class FakeStills:
    """Stands in for gen_placeholder_stills.ps1: writes PH_<name>.jpg for clips with no media at all."""

    def __init__(self):
        self.calls = 0

    def __call__(self, root):
        self.calls += 1
        root = Path(root)
        repo = content_io.Repo(root)
        snap = repo.load()
        facts = kotlin_facts.load(root)
        # The real script reads the app's copy of the content.
        assets = root / config.ASSETS_CONTENT
        companions = json.loads((assets / config.COMPANIONS_FILE).read_text(encoding="utf-8"))["companions"]
        stories = [json.loads(p.read_text(encoding="utf-8")) for p in sorted((assets / config.STORIES_DIR).glob("*.json"))]
        written = 0
        for row in shotlist.rows_for(companions, stories, snap.genres, facts):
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
