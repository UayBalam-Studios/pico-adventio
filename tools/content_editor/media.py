"""Clip media: what each clip has on disk, what the app will pick, the pending list, and the clip operations.

The app's ClipLibrary picks `<name>.mp4`, then `<name>.mov`, then `PH_<name>.mp4` as the video, and
`<name>.jpg`, then `PH_<name>.jpg` as the thumbnail. A clip's beat may also have a voice track (2026-10-27),
`voice/<story>/<name>.mp3`, which the app's VoiceLibrary finds, and a story a score (2026-10-28), `music/<name>.mp3`,
which its MusicLibrary finds. Names must match exactly (Android's AssetManager is case-sensitive; Windows isn't), so
every lookup here uses exact directory listings.
"""
import os
import re
import secrets
import subprocess
import time
from dataclasses import dataclass, field
from pathlib import Path

import config
import fsops
import glbprobe
import imageinfo
import mp3probe
import mp4probe

VIDEO_EXTS = (".mp4", ".mov")
PENDING_HEADER = (
    "# Clip ids that have no video yet, one per line. Written by tools/content_editor (--sync or any clip change);\n"
    "# ClipCompletenessTest checks it against app/src/main/assets/video.\n"
)


def video_root(root):
    return Path(root) / config.VIDEO_DIR


def voice_root(root):
    return Path(root) / config.VOICE_DIR


def voice_name(name):
    return f"{name}{config.VOICE_EXT}"


def music_root(root):
    return Path(root) / config.MUSIC_DIR


def music_name(track):
    return f"{track}{config.MUSIC_EXT}"


def music_tracks(root, pattern):
    """(scores, strays) in the music folder: the names of the `<name>.mp3` files whose name the app accepts ([pattern],
    ContentValidator.MUSIC_NAME), sorted; and every other file there, which no story can name."""
    tracks, strays = [], []
    for name in sorted(listing(music_root(root))):
        if fsops.TEMP_MARK in name:
            continue
        stem = name[: -len(config.MUSIC_EXT)] if name.endswith(config.MUSIC_EXT) else None
        if stem is not None and re.fullmatch(pattern, stem):
            tracks.append(stem)
        else:
            strays.append(name)
    return tracks, strays


def listing(folder):
    """Exact file names in [folder], or an empty set."""
    try:
        return {entry.name for entry in os.scandir(folder) if entry.is_file()}
    except (FileNotFoundError, NotADirectoryError):
        return set()


def expected_names(name):
    return {f"{name}.mp4", f"{name}.mov", f"{name}.jpg", f"PH_{name}.mp4", f"PH_{name}.jpg"}


@dataclass
class ClipState:
    row: object  # shotlist.Row
    video: str = None  # the file the app will play, if any
    thumbnail: str = None
    shadowed: list = field(default_factory=list)  # other videos that lose to the chosen one
    wrong_case: list = field(default_factory=list)  # files the app won't find because of letter case
    voice: str = None  # the beat's voice track, if any (2026-10-27)
    voice_wrong_case: list = field(default_factory=list)

    @property
    def final_video(self):
        return self.video is not None and not self.video.startswith("PH_")

    @property
    def final_thumbnail(self):
        return self.thumbnail is not None and not self.thumbnail.startswith("PH_")

    @property
    def status(self):
        if self.video is None:
            return "still" if self.thumbnail else "missing"
        if self.thumbnail is None:
            return "no-thumbnail"
        return "final" if self.final_video else "placeholder-video"


def clip_state(row, names, voice_names=frozenset()):
    """What the app picks for [row] from its video folder's [names], and its voice track from [voice_names]."""
    name = row.name
    state = ClipState(row=row)
    videos = [n for n in (f"{name}.mp4", f"{name}.mov", f"PH_{name}.mp4") if n in names]
    state.video = videos[0] if videos else None
    state.shadowed = videos[1:]
    thumbs = [n for n in (f"{name}.jpg", f"PH_{name}.jpg") if n in names]
    state.thumbnail = thumbs[0] if thumbs else None
    wanted = {n.lower(): n for n in expected_names(name)}
    state.wrong_case = sorted(n for n in names if n.lower() in wanted and n not in wanted.values())
    voice = voice_name(name)
    state.voice = voice if voice in voice_names else None
    state.voice_wrong_case = sorted(n for n in voice_names if n.lower() == voice.lower() and n != voice)
    return state


@dataclass
class Inventory:
    clips: list = field(default_factory=list)  # ClipState, in shot-list order
    orphans: list = field(default_factory=list)  # repo-relative paths of files/folders no clip uses

    def pending(self):
        return [c.row.clip_id for c in self.clips if c.video is None]

    def by_id(self):
        return {c.row.clip_id: c for c in self.clips}


def inventory(root, rows):
    root = Path(root)
    base = video_root(root)
    voices = voice_root(root)
    listings = {}
    voice_listings = {}
    inv = Inventory()
    used = {}
    for row in rows:
        names = listings.setdefault(row.folder, listing(base / row.folder))
        voice_names = voice_listings.setdefault(row.folder, listing(voices / row.folder))
        inv.clips.append(clip_state(row, names, voice_names))
        used.setdefault(row.folder, set()).update(expected_names(row.name))
    # Orphans: unknown folders (including an old `companions/` folder: companion clips were descoped on
    # 2026-10-19), and files in known folders that belong to no clip.
    story_folders = {r.folder for r in rows}
    if base.is_dir():
        for entry in sorted(os.scandir(base), key=lambda e: e.name):
            if entry.is_dir() and entry.name not in story_folders:
                inv.orphans.append(f"{config.VIDEO_DIR}/{entry.name}")
            elif not entry.is_dir():
                inv.orphans.append(f"{config.VIDEO_DIR}/{entry.name}")
    for folder, names_used in used.items():
        for name in sorted(listings.get(folder, set())):
            if name not in names_used and fsops.TEMP_MARK not in name:
                inv.orphans.append(f"{config.VIDEO_DIR}/{folder}/{name}")
    # Voice tracks: a folder per story, a `<clip name>.mp3` per beat; anything else is unused.
    if voices.is_dir():
        for entry in sorted(os.scandir(voices), key=lambda e: e.name):
            if not entry.is_dir() or entry.name not in story_folders:
                inv.orphans.append(f"{config.VOICE_DIR}/{entry.name}")
    for folder, voice_names in voice_listings.items():
        wanted = {voice_name(r.name) for r in rows if r.folder == folder}
        for name in sorted(voice_names):
            if name not in wanted and fsops.TEMP_MARK not in name:
                inv.orphans.append(f"{config.VOICE_DIR}/{folder}/{name}")
    return inv


def pending_bytes(clip_ids):
    return (PENDING_HEADER + "".join(f"{clip_id}\n" for clip_id in clip_ids)).encode("utf-8")


def _read(path):
    try:
        return Path(path).read_bytes()
    except OSError:
        return None


def jpeg_info(path):
    """(width, height, complete) of a baseline/progressive JPEG, or None when it isn't one."""
    data = _read(path)
    return imageinfo.jpeg(data) if data is not None else None


def png_info(path):
    """(width, height, complete) of a PNG, or None when it isn't one."""
    data = _read(path)
    return imageinfo.png(data) if data is not None else None


class ProbeCache:
    """Probe results keyed by path, size and modification time; [reader] is mp4probe.probe or glbprobe.probe."""

    def __init__(self, reader=mp4probe.probe):
        self._reader = reader
        self._cache = {}

    def probe(self, path):
        try:
            stat = os.stat(path)
        except OSError:
            return None
        key = (str(path), stat.st_size, stat.st_mtime_ns)
        if key not in self._cache:
            self._cache[key] = self._reader(path)
        return self._cache[key]


def video_notes(probe, row, facts_probe_paths=()):
    """(warnings, info) for a final video's probe result."""
    warnings, info = [], []
    if probe is None:
        return ["can't read the file"], info
    if probe.get("error"):
        warnings.append(probe["error"])
        return warnings, info
    if probe.get("fragmented"):
        warnings.append(
            "Fragmented MP4: it plays, but the app can't tell when it starts, so the thumbnail stays over the video "
            "for the whole clip. Re-export it as a regular MP4 (not fragmented)."
        )
    video = probe.get("video") or {}
    codec = video.get("codecName")
    if codec and codec != "H.264":
        warnings.append(f"{codec} video: only H.264 is known to play in the app; check it on the headset.")
    width, height = video.get("width"), video.get("height")
    if width and height and abs(width / height - 16 / 9) > config.ASPECT_TOLERANCE:
        warnings.append(f"{width}x{height} isn't 16:9; the screen is 16:9, so it will be cropped or stretched.")
    duration = probe.get("durationS")
    if duration is not None and row is not None:
        info.append(f"{duration:.1f} s ({'within' if row.length_fits(duration) else 'outside'} the {row.length_range} range)")
    if width and height:
        info.append(f"{width}x{height}" + (f" {video.get('fps'):g} fps" if video.get("fps") else ""))
    if codec:
        info.append(" ".join(x for x in (codec, video.get("profile"), video.get("level")) if x))
    if probe.get("faststart") is False:
        info.append("index at the end (not faststart)")
    if probe.get("audio"):
        info.append("has audio (the app never plays clip audio)")
    return warnings, info


def voice_notes(probe, row):
    """(warnings, info) for a voice track's probe result (mp3probe)."""
    warnings, info = [], []
    if probe is None:
        return ["can't read the file"], info
    if probe.get("error"):
        return [probe["error"]], info
    if probe.get("layer") != 3:
        warnings.append(f"{probe.get('version')} Layer {probe.get('layer')}: export it as an MP3 (MPEG Layer III).")
    duration = probe.get("durationS")
    if duration is not None:
        note = f"{duration:.1f} s, plays once"
        if row is not None and duration > row.target_s:
            note += f" (its {row.target_s} s clip {'loops' if row.loop else 'holds its last frame'} meanwhile)"
        info.append(note)
    channels = {1: "mono", 2: "stereo"}.get(probe.get("channels"), "")
    vbr = " VBR" if probe.get("vbr") else ""
    info.append(" ".join(x for x in (f"{probe.get('bitrateKbps')} kbps{vbr}", f"{probe.get('sampleRate') / 1000:g} kHz", channels) if x))
    return warnings, info


def music_notes(probe):
    """(warnings, info) for a score's probe result (mp3probe): its length (it loops under the whole story) and format."""
    warnings, info = [], []
    if probe is None:
        return ["can't read the file"], info
    if probe.get("error"):
        return [probe["error"]], info
    if probe.get("layer") != 3:
        warnings.append(f"{probe.get('version')} Layer {probe.get('layer')}: export it as an MP3 (MPEG Layer III).")
    duration = probe.get("durationS")
    if duration is not None:
        minutes, seconds = divmod(round(duration), 60)
        info.append(f"{minutes}:{seconds:02d}, loops")
    channels = {1: "mono", 2: "stereo"}.get(probe.get("channels"), "")
    vbr = " VBR" if probe.get("vbr") else ""
    info.append(" ".join(x for x in (f"{probe.get('bitrateKbps')} kbps{vbr}", f"{probe.get('sampleRate') / 1000:g} kHz", channels) if x))
    return warnings, info


def _is_mp3(head):
    """An ID3v2 tag or an MPEG audio frame header (a JPEG's FF D8 doesn't match the frame sync)."""
    return head.startswith(b"ID3") or mp3probe.frame_header(head[:4]) is not None


def sniff(path):
    """'video', 'image' (a JPEG thumbnail), 'png' (art), 'model' (a .glb), 'audio' (an MP3 voice track), 'lfs' (a Git
    LFS pointer) or None."""
    try:
        with open(path, "rb") as f:
            head = f.read(len(mp4probe.LFS_POINTER))
    except OSError:
        return None
    if head.startswith(b"\xff\xd8\xff"):
        return "image"
    if head.startswith(imageinfo.PNG_SIGNATURE):
        return "png"
    if head.startswith(glbprobe.MAGIC):
        return "model"
    if head == mp4probe.LFS_POINTER:
        return "lfs"
    if len(head) >= 8 and head[4:8] in (b"ftyp", b"moov", b"mdat", b"wide", b"free", b"skip", b"pnot"):
        return "video"
    if _is_mp3(head):
        return "audio"
    return None


class Staging:
    """Uploaded files waiting to be applied, under `.content-editor/staging/`."""

    def __init__(self, root):
        self.dir = Path(root) / config.WORK_DIR / config.STAGING_DIR
        self.items = {}  # upload id -> dict(path, kind, ext, size, created)

    def clean(self):
        if not self.dir.is_dir():
            return
        now = time.time()
        for entry in self.dir.iterdir():
            known = any(item["path"] == entry for item in self.items.values())
            try:
                if not known or now - entry.stat().st_mtime > config.STAGING_MAX_AGE_S:
                    entry.unlink()
            except OSError:
                pass

    def receive(self, stream, length, filename):
        """Streams [length] bytes into a new staging file; returns the upload record or raises ValueError."""
        if length <= 0:
            raise ValueError("empty upload")
        largest = max(config.MAX_VIDEO_BYTES, config.MAX_MODEL_BYTES)
        if length > largest:
            raise ValueError(f"the file is larger than {largest // 1024 ** 2} MB")
        self.dir.mkdir(parents=True, exist_ok=True)
        upload_id = secrets.token_hex(8)
        path = self.dir / upload_id
        received = 0
        try:
            with open(path, "xb") as f:
                while received < length:
                    chunk = stream.read(min(config.UPLOAD_CHUNK, length - received))
                    if not chunk:
                        raise ValueError("the upload stopped before the end")
                    f.write(chunk)
                    received += len(chunk)
            kind = sniff(path)
            if kind is None:
                raise ValueError("not an MP4/QuickTime video, an MP3, a JPEG or PNG image, or a .glb model")
            if kind == "lfs":
                raise ValueError("that file is a Git LFS pointer, not the file itself (run `git lfs pull`)")
            limit = {"video": config.MAX_VIDEO_BYTES, "model": config.MAX_MODEL_BYTES, "audio": config.MAX_AUDIO_BYTES}.get(kind, config.MAX_IMAGE_BYTES)
            if received > limit:
                raise ValueError(f"the file is larger than {limit // 1024 ** 2} MB")
            record = self._describe(upload_id, kind, path, received, Path(filename or "").suffix.lower())
        except BaseException:
            path.unlink(missing_ok=True)
            raise
        self.items[upload_id] = {**record, "path": path, "created": time.time()}
        return record

    @staticmethod
    def _describe(upload_id, kind, path, size, suffix):
        """The upload record. A model that isn't 1.0 tall with a bottom-center pivot is normalized in place."""
        record = {"uploadId": upload_id, "kind": kind, "size": size}
        if kind == "video":
            probe = mp4probe.probe(path)
            record.update(ext=suffix if suffix in VIDEO_EXTS else (".mov" if probe.get("container") == "mov" else ".mp4"), probe=probe)
        elif kind == "audio":
            record.update(ext=config.VOICE_EXT, probe=mp3probe.probe(path))
        elif kind == "model":
            data = path.read_bytes()
            before = glbprobe.probe_bytes(data)
            after = None
            if not before["error"] and not before["fits"]:
                fixed, changed = glbprobe.normalize(data)
                if changed:
                    path.write_bytes(fixed)
                    after = glbprobe.probe_bytes(fixed)
                    record["size"] = len(fixed)
            record.update(ext=".glb", before=before, after=after)
        else:
            info = (png_info if kind == "png" else jpeg_info)(path)
            record.update(ext=".png" if kind == "png" else ".jpg", image=None)
            if info:
                record["image"] = {"width": info[0], "height": info[1], "complete": info[2]}
        return record

    def take(self, upload_id, kind):
        item = self.items.get(upload_id or "")
        if item is None or not item["path"].is_file():
            raise KeyError(f"upload {upload_id} not found (it may have expired); upload the file again")
        if item["kind"] != kind:
            raise ValueError(f"upload {upload_id} is a {item['kind']}, not a {kind}")
        return item

    def discard(self, upload_id):
        item = self.items.pop(upload_id, None)
        if item:
            item["path"].unlink(missing_ok=True)
        return item is not None


def run_stills(root, timeout=config.STILLS_TIMEOUT_S):
    """Runs tools/gen_placeholder_stills.ps1, which writes PH_ stills for clips with no video and no thumbnail."""
    root = Path(root)
    script = root / config.STILLS_SCRIPT
    command = [
        "powershell.exe",
        "-NoProfile",
        "-NonInteractive",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        str(script),
        "-Assets",
        str(root / "app" / "src" / "main" / "assets"),
    ]
    try:
        done = subprocess.run(command, capture_output=True, timeout=timeout, cwd=str(root))
    except FileNotFoundError:
        return {"ok": False, "written": 0, "log": "PowerShell isn't available, so placeholder stills can't be drawn."}
    except subprocess.TimeoutExpired:
        return {"ok": False, "written": 0, "log": f"the stills script took longer than {timeout} s"}
    # Windows PowerShell writes with the console code page; decode leniently.
    log = (done.stdout + done.stderr).decode("utf-8", errors="replace")
    match = re.search(r"placeholder stills written: (\d+)", log)
    return {"ok": done.returncode == 0, "written": int(match.group(1)) if match else 0, "log": log[-6000:]}
