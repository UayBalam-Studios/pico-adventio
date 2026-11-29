"""Reads and writes the content JSON: `docs/content/` is the source, `app/src/main/assets/content/` its copy.

Files are written exactly as `json.dumps(obj, indent=2, ensure_ascii=False) + "\\n"` in UTF-8 with LF, which is
how every content file already looks, so untouched files round-trip byte for byte. Keys follow the Kotlin
data classes' order; unknown keys are kept after the known ones, except an object's `dropped` keys: fields that
were removed from the app, which a save leaves out (the companion clips' shot-brief fields, descoped 2026-10-19, and
GAMBLE's fail line, gone with its rescue 2026-11-28).
"""
import hashlib
import json
from dataclasses import dataclass, field
from pathlib import Path

import config


class Obj:
    """An object's known keys in order, each with a child spec or None, and the keys a save drops."""

    def __init__(self, *fields, dropped=()):
        self.fields = fields
        self.keys = [key for key, _ in fields]
        self.dropped = frozenset(dropped)


class ListOf:
    def __init__(self, item):
        self.item = item


SETTING = Obj(("intro", None), ("anchor", None), ("video", None), ("audio", None))
# A story prop's spot in the room (branch room-stage-props, 2026-10-26): meters from the window, and its turn.
ROOM = Obj(("x", None), ("z", None), ("yawDeg", None))
PROP = Obj(("asset", None), ("slot", None), ("yawDeg", None), ("room", ROOM))
# A story's creature (2026-10-29): its model, the moment it arrives at (2026-11-25), and the options it falls on and
# breathes fire on.
CREATURE = Obj(("model", None), ("arrives", None), ("fallOn", None), ("breatheOn", None))
OPTION = Obj(("id", None), ("text", None), ("losing", None), ("outcome", None), ("video", None))
# A scene played as a mini-game in place of its cards (2026-11-23): the game, and the options its win and loss pick.
MINIGAME = Obj(("kind", None), ("win", None), ("lose", None))
SCENE = Obj(("id", None), ("situation", None), ("video", None), ("hint", None), ("minigame", MINIGAME), ("options", ListOf(OPTION)))
EPILOGUE = Obj(("text", None), ("video", None))
# A story's prelude (2026-11-25): a beat between the intro and scene 1, its text and its clip's shot brief.
PRELUDE = Obj(("text", None), ("video", None))
# A story's gate (2026-11-25): its opening mini-game, between the intro and the prelude: the game, the console's offer
# and its own clip's shot brief (looping like a scene's, 2026-11-25), the loss's outcome and that clip's shot brief.
GATE = Obj(("kind", None), ("offer", None), ("offerVideo", None), ("outcome", None), ("video", None))
# A story's breach (Hold the Gate, 2026-11-27): its mini-game between two scenes, laid out as the gate: the game, the
# scene it follows, the console's offer and its own clip's shot brief, the loss's outcome and that clip's shot brief.
BREACH = Obj(("kind", None), ("after", None), ("offer", None), ("offerVideo", None), ("outcome", None), ("video", None))
# A story's console game (The Last Word, 2026-11-29): its mini-game after a scene, in two parts: the scene, the console's
# offer, the cut between the parts and the win (each with its clip's shot brief), and the losing option its loss plays.
CONSOLE = Obj(
    ("kind", None), ("after", None), ("offer", None), ("offerVideo", None), ("cut", None), ("cutVideo", None), ("win", None), ("winVideo", None), ("lose", None),
)
STORY = Obj(
    ("version", None),
    ("draft", None),
    ("id", None),
    ("genre", None),
    ("difficulty", None),
    # Hidden from players (2026-11-27): the app leaves the story out of the lobby; left out when shown.
    ("hidden", None),
    ("title", None),
    ("logline", None),
    ("setting", SETTING),
    ("gate", GATE),
    ("prelude", PRELUDE),
    ("breach", BREACH),
    ("console", CONSOLE),
    ("props", ListOf(PROP)),
    ("swingDuring", None),
    # The story's score (2026-10-28): the name of `music/<name>.mp3`, left out for none.
    ("music", None),
    # Its opening music (2026-11-26): another score's name, played from the intro through the gate, then crossfaded
    # into the score at the prelude (or scene 1); left out for none.
    ("openingMusic", None),
    ("creature", CREATURE),
    ("scenes", ListOf(SCENE)),
    ("epilogue", EPILOGUE),
)
PERSONALITY = Obj(("tag", None), ("line", None))
EQUIPMENT = Obj(("name", None), dropped=("visual",))
# Only GUARD has a rescue line (2026-11-28); GAMBLE's `failLine` went with its 50/50 rescue, so a save drops it.
ABILITY = Obj(("kind", None), ("name", None), ("rescueLine", None), dropped=("videoCue", "failLine"))
COMPANION = Obj(
    ("id", None),
    ("name", None),
    ("title", None),
    ("backstory", None),
    ("personality", PERSONALITY),
    ("equipment", EQUIPMENT),
    ("presentation", None),
    ("ability", ABILITY),
    dropped=("visual",),
)
COMPANIONS_FILE = Obj(("version", None), ("draft", None), ("companions", ListOf(COMPANION)))
LOBBY_FILE = Obj(("version", None), ("draft", None), ("props", ListOf(PROP)))
# The editor changes only a genre's `hidden` (2026-11-27: the app leaves a hidden genre and its stories out of the lobby).
GENRE = Obj(("id", None), ("name", None), ("tagline", None), ("style", None), ("accent", None), ("order", None), ("hidden", None))
GENRES_FILE = Obj(("version", None), ("draft", None), ("genres", ListOf(GENRE)))


def spec_for(name):
    """The spec of a content file by its (content-relative or repo-relative) name."""
    name = "/" + name.replace("\\", "/")
    if name.endswith("/" + config.GENRES_FILE):
        return GENRES_FILE
    if name.endswith("/" + config.COMPANIONS_FILE):
        return COMPANIONS_FILE
    if name.endswith("/" + config.LOBBY_FILE):
        return LOBBY_FILE
    if f"/{config.STORIES_DIR}/" in name:
        return STORY
    return None


def normalize(value, spec):
    """Orders known keys per [spec] and drops known keys whose value is null (optional fields are left out)."""
    if spec is None:
        return value
    if isinstance(spec, ListOf):
        return [normalize(item, spec.item) for item in value] if isinstance(value, list) else value
    if not isinstance(value, dict):
        return value
    out = {}
    for key, child in spec.fields:
        if key in value and value[key] is not None:
            out[key] = normalize(value[key], child)
    for key, item in value.items():
        if key not in spec.keys and key not in spec.dropped:
            out[key] = item
    return out


def dumps(obj):
    return (json.dumps(obj, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


class LoadError(Exception):
    pass


def _reject_constant(name):
    raise ValueError(f"{name} is not valid JSON")


def loads(data, where):
    """Parses content bytes the way the app can: UTF-8 without a BOM, standard JSON only."""
    if data.startswith(b"\xef\xbb\xbf"):
        raise LoadError(f"{where}: starts with a UTF-8 BOM, which the app's JSON decoder rejects")
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError as e:
        raise LoadError(f"{where}: not UTF-8 ({e})") from e
    try:
        return json.loads(text, parse_constant=_reject_constant)
    except ValueError as e:
        raise LoadError(f"{where}: invalid JSON ({e})") from e


@dataclass
class Snapshot:
    """Everything the editor reads from disk at one moment."""

    files: dict = field(default_factory=dict)  # repo-relative path -> bytes (content JSON + catalog)
    genres_file: dict = field(default_factory=dict)
    companions_file: dict = field(default_factory=dict)
    lobby_file: dict = field(default_factory=dict)
    stories: dict = field(default_factory=dict)  # id -> story object, from docs/content
    catalog: dict = field(default_factory=dict)
    errors: list = field(default_factory=list)  # fatal: the editor can't save until fixed
    warnings: list = field(default_factory=list)
    diverged: list = field(default_factory=list)  # names that differ between docs and assets
    fingerprint: str = ""

    @property
    def genres(self):
        return self.genres_file.get("genres", []) if isinstance(self.genres_file, dict) else []

    @property
    def companions(self):
        return self.companions_file.get("companions", []) if isinstance(self.companions_file, dict) else []

    @property
    def catalog_ids(self):
        props = self.catalog.get("props", []) if isinstance(self.catalog, dict) else []
        return [p.get("id") for p in props if isinstance(p, dict)]

    @property
    def story_ids(self):
        return sorted(self.stories)


class Repo:
    def __init__(self, root):
        self.root = Path(root).resolve()
        self.docs = self.root / config.DOCS_CONTENT
        self.assets = self.root / config.ASSETS_CONTENT

    def rel(self, path):
        return Path(path).resolve().relative_to(self.root).as_posix()

    def content_pair(self, name):
        """The docs file and its assets copy for a content-relative name like `stories/x.json`."""
        return self.docs / name, self.assets / name

    def story_name(self, story_id):
        return f"{config.STORIES_DIR}/{story_id}.json"

    def _content_names(self, base):
        names = []
        for top in (config.GENRES_FILE, config.COMPANIONS_FILE, config.LOBBY_FILE):
            if (base / top).is_file():
                names.append(top)
        stories = base / config.STORIES_DIR
        if stories.is_dir():
            names += [f"{config.STORIES_DIR}/{p.name}" for p in sorted(stories.iterdir()) if p.is_file() and p.suffix == ".json"]
        return names

    def read_files(self):
        """Repo-relative path -> bytes for every content JSON file in docs and assets, plus the catalog."""
        files = {}
        for base in (self.docs, self.assets):
            for name in self._content_names(base):
                path = base / name
                files[self.rel(path)] = path.read_bytes()
        catalog = self.root / config.CATALOG
        if catalog.is_file():
            files[config.CATALOG] = catalog.read_bytes()
        return files

    @staticmethod
    def fingerprint(files):
        digest = hashlib.sha256()
        for path in sorted(files):
            digest.update(path.encode("utf-8") + b"\0")
            digest.update(hashlib.sha256(files[path]).digest())
        return digest.hexdigest()

    def load(self):
        snap = Snapshot()
        snap.files = self.read_files()
        # The catalog changes through the Props tab, which applies at once; Save's conflict check covers the content.
        snap.fingerprint = self.fingerprint({rel: data for rel, data in snap.files.items() if rel != config.CATALOG})
        docs_prefix = config.DOCS_CONTENT + "/"
        assets_prefix = config.ASSETS_CONTENT + "/"

        def parse(rel):
            try:
                data = snap.files[rel]
                if b"\r\n" in data:
                    snap.warnings.append(f"{rel}: has CRLF line endings; saving rewrites it with LF")
                return loads(data, rel)
            except LoadError as e:
                snap.errors.append(str(e))
                return None

        genres = docs_prefix + config.GENRES_FILE
        companions = docs_prefix + config.COMPANIONS_FILE
        if genres not in snap.files:
            snap.errors.append(f"{genres} is missing")
        else:
            snap.genres_file = parse(genres) or {}
        if companions not in snap.files:
            snap.errors.append(f"{companions} is missing")
        else:
            snap.companions_file = parse(companions) or {}
        lobby = docs_prefix + config.LOBBY_FILE
        if lobby not in snap.files:
            snap.errors.append(f"{lobby} is missing")
        else:
            snap.lobby_file = parse(lobby) or {}
        if config.CATALOG not in snap.files:
            snap.errors.append(f"{config.CATALOG} is missing")
        else:
            snap.catalog = parse(config.CATALOG) or {}

        story_prefix = docs_prefix + config.STORIES_DIR + "/"
        for rel in sorted(snap.files):
            if not rel.startswith(story_prefix):
                continue
            story = parse(rel)
            if story is None:
                continue
            stem = rel[len(story_prefix):-len(".json")]
            if not isinstance(story, dict) or story.get("id") != stem:
                snap.errors.append(f"{rel}: the story's id must equal the file name ({stem})")
                continue
            snap.stories[stem] = story

        docs_names = {rel[len(docs_prefix):] for rel in snap.files if rel.startswith(docs_prefix)}
        assets_names = {rel[len(assets_prefix):] for rel in snap.files if rel.startswith(assets_prefix)}
        for name in sorted(docs_names | assets_names):
            if snap.files.get(docs_prefix + name) != snap.files.get(assets_prefix + name):
                snap.diverged.append(name)
        return snap

    def canonical_bytes(self, snap):
        """For --check: each docs file whose bytes differ from its canonical form."""
        different = []
        for rel, data in sorted(snap.files.items()):
            if not rel.startswith(config.DOCS_CONTENT + "/"):
                continue
            try:
                obj = loads(data, rel)
            except LoadError:
                continue
            spec = spec_for(rel)
            canonical = dumps(normalize(obj, spec) if spec else obj)
            if canonical != data:
                different.append(rel)
        return different
