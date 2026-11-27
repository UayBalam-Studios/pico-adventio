"""The editor's core, shared by the HTTP API (serve.py) and the command line (--check, --sync)."""
import os
import re
import threading
from contextlib import contextmanager
from pathlib import Path

import art
import config
import content_io
import fsops
import glbprobe
import kotlin_facts
import media
import mp3probe
import props
import shotlist
import validate


# The keys a story names its scores under: its score (2026-10-28) and its opening music (2026-11-26).
MUSIC_KEYS = ("music", "openingMusic")


def _scores_of(story):
    """The scores a story names."""
    if not isinstance(story, dict):
        return set()
    return {story[key] for key in MUSIC_KEYS if isinstance(story.get(key), str) and story[key]}


class ApiError(Exception):
    def __init__(self, status, code, message, **extra):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message
        self.extra = extra

    def to_json(self):
        return {"error": self.message, "code": self.code, **self.extra}


class Editor:
    def __init__(self, root, stills_runner=media.run_stills):
        self.root = Path(root).resolve()
        self.repo = content_io.Repo(self.root)
        self.stills_runner = stills_runner
        self.staging = media.Staging(self.root)
        self.staging.clean()
        self.trash = fsops.Trash(self.root)
        self.probes = media.ProbeCache()
        self.models = media.ProbeCache(glbprobe.probe)
        self.voices = media.ProbeCache(mp3probe.probe)
        self.scores = media.ProbeCache(mp3probe.probe)
        self.attention = []  # files a failed rollback left in an unknown state; blocks every write
        self._lock = threading.Lock()

    # ----- state -----

    @contextmanager
    def writing(self):
        if self.attention:
            raise ApiError(423, "locked", "an earlier save failed half-way; fix the files listed, then restart the editor", files=self.attention)
        if not self._lock.acquire(blocking=False):
            raise ApiError(423, "busy", "another change is still being written; try again in a moment")
        try:
            yield
        finally:
            self._lock.release()

    def facts(self):
        try:
            return kotlin_facts.load(self.root)
        except kotlin_facts.ParseError as e:
            raise ApiError(500, "facts", f"the editor can't read the app's rules: {e}") from e

    def load(self):
        return self.repo.load()

    def rows(self, snap):
        return shotlist.rows_for(list(snap.stories.values()), snap.genres)

    def derived(self, stories, genres):
        """(shotlist bytes, pending bytes, rows) for the stories and the media now on disk."""
        rows = shotlist.rows_for(stories, genres)
        inventory = media.inventory(self.root, rows)
        return shotlist.csv_bytes(rows), media.pending_bytes(inventory.pending()), rows

    def content(self):
        facts = self.facts()
        snap = self.load()
        shot, pending, _ = self.derived(list(snap.stories.values()), snap.genres)
        facts_json = facts.to_json()
        facts_json.update(
            {
                "idPattern": config.ID_PATTERN,
                "idMinLength": config.ID_MIN_LENGTH,
                "idMaxLength": config.ID_MAX_LENGTH,
                "reservedIds": sorted(config.RESERVED_IDS),
                "softMaxCompanions": config.SOFT_MAX_COMPANIONS,
                "softMaxStoriesPerGenre": config.SOFT_MAX_STORIES_PER_GENRE,
                "maxBrief": shotlist.MAX_BRIEF,
            }
        )
        return {
            "root": str(self.root),
            "fingerprint": snap.fingerprint,
            "facts": facts_json,
            "scene": config.PREVIEW,
            "genres": snap.genres,
            "catalogIds": snap.catalog_ids,
            "companionsFile": snap.companions_file,
            "lobbyFile": snap.lobby_file,
            "genresFile": snap.genres_file,
            "stories": [{"origin": sid, "data": snap.stories[sid]} for sid in snap.story_ids],
            "loadErrors": snap.errors,
            "loadWarnings": snap.warnings,
            "diverged": snap.diverged,
            "derived": {
                "shotlistStale": fsops.read_bytes(self.root / config.SHOTLIST) != shot,
                "pendingStale": fsops.read_bytes(self.root / config.PENDING) != pending,
            },
            "attention": self.attention,
        }

    def validate_payload(self, payload):
        facts = self.facts()
        snap = self.load()
        companions_file, stories, lobby_file = self._model_from(payload)
        lobby_file = snap.lobby_file if lobby_file is None else lobby_file
        genres_file = payload.get("genresFile")
        genres = genres_file["genres"] if isinstance(genres_file, dict) and isinstance(genres_file.get("genres"), list) else snap.genres
        return validate.validate(companions_file, stories, genres, snap.catalog_ids, facts, lobby_file=lobby_file, music_ids=self._music_ids(facts))

    @staticmethod
    def _model_from(payload):
        if not isinstance(payload, dict):
            raise ApiError(400, "malformed", "expected a JSON object")
        companions_file = payload.get("companionsFile")
        entries = payload.get("stories")
        if not isinstance(entries, list):
            raise ApiError(400, "malformed", "stories must be a list")
        stories = []
        for entry in entries:
            if isinstance(entry, dict) and "data" in entry:
                stories.append(entry["data"])
            else:
                stories.append(entry)
        # Optional: a payload without the lobby leaves lobby.json as it is.
        return companions_file, stories, payload.get("lobbyFile")

    @staticmethod
    def _check_genres_file(new, old):
        """The editor changes only a genre's `hidden` (2026-11-27); everything else in genres.json stays the app's."""

        def without_hidden(file):
            if not isinstance(file, dict) or not isinstance(file.get("genres"), list):
                return None
            out = dict(file)
            out["genres"] = [{k: v for k, v in g.items() if k != "hidden"} if isinstance(g, dict) else g for g in file["genres"]]
            return out

        stripped = without_hidden(new)
        if stripped is None:
            raise ApiError(400, "malformed", "genresFile must hold a genres list")
        if stripped != without_hidden(old):
            raise ApiError(400, "genres_changed", "the editor can only hide or show a genre; the rest of genres.json can't change here")

    # ----- save -----

    def save(self, payload, dry_run=False):
        with self.writing():
            plan = self._plan(payload)
            if dry_run:
                return {"plan": plan["summary"]}
            return self._commit(plan)

    def _plan(self, payload):
        facts = self.facts()
        snap = self.load()
        if snap.errors:
            raise ApiError(409, "load_errors", "the content files have problems the editor can't save over", errors=snap.errors)
        if payload.get("fingerprint") != snap.fingerprint:
            raise ApiError(409, "stale", "The content files changed outside the editor since you loaded them; reload to see the changes.")
        if snap.diverged:
            raise ApiError(409, "diverged", "docs/content and the app's copy differ; sync them first", files=snap.diverged)

        entries = payload.get("stories")
        if not isinstance(entries, list) or not all(isinstance(e, dict) and isinstance(e.get("data"), dict) for e in entries):
            raise ApiError(400, "malformed", "stories must be a list of {origin, data}")
        companions_file = payload.get("companionsFile")
        if not isinstance(companions_file, dict) or not isinstance(companions_file.get("companions"), list):
            raise ApiError(400, "malformed", "companionsFile must hold a companions list")
        companions = companions_file["companions"]
        origins = payload.get("companionOrigins")
        if not isinstance(origins, list) or len(origins) != len(companions):
            raise ApiError(400, "malformed", "companionOrigins must list one origin (or null) per companion")
        deleted = payload.get("deleted") or {}
        lobby_file = payload.get("lobbyFile")
        if lobby_file is not None and (not isinstance(lobby_file, dict) or not isinstance(lobby_file.get("props", []), list)):
            raise ApiError(400, "malformed", "lobbyFile must hold a props list")
        # Optional: a payload without the genres leaves genres.json as it is.
        genres_file = payload.get("genresFile")
        if genres_file is not None:
            self._check_genres_file(genres_file, snap.genres_file)

        # Identities: existing items keep their ids, new ids are unused, and disappearances are declared.
        disk_stories = set(snap.stories)
        seen = set()
        for entry in entries:
            origin, sid = entry.get("origin"), entry["data"].get("id")
            if origin is None:
                if sid in disk_stories:
                    raise ApiError(409, "exists", f"a story with the id {sid} already exists")
            else:
                if origin not in disk_stories or origin in seen:
                    raise ApiError(400, "malformed", f"unknown or repeated story {origin}")
                if sid != origin:
                    raise ApiError(400, "id_changed", f"story ids can't change after the first save ({origin} -> {sid}); duplicate it instead")
                seen.add(origin)
        story_deletes = sorted(disk_stories - seen)
        if story_deletes != sorted(deleted.get("stories") or []):
            raise ApiError(400, "malformed", "the stories to delete don't match the ones removed", expected=story_deletes)

        disk_companions = [c.get("id") for c in snap.companions if isinstance(c, dict)]
        seen = set()
        for origin, companion in zip(origins, companions):
            cid = companion.get("id") if isinstance(companion, dict) else None
            if origin is None:
                if cid in disk_companions:
                    raise ApiError(409, "exists", f"a companion with the id {cid} already exists")
            else:
                if origin not in disk_companions or origin in seen:
                    raise ApiError(400, "malformed", f"unknown or repeated companion {origin}")
                if cid != origin:
                    raise ApiError(400, "id_changed", f"companion ids can't change after the first save ({origin} -> {cid})")
                seen.add(origin)
        companion_deletes = sorted(set(disk_companions) - seen)
        if companion_deletes != sorted(deleted.get("companions") or []):
            raise ApiError(400, "malformed", "the companions to delete don't match the ones removed", expected=companion_deletes)

        new_companions_file = content_io.normalize(companions_file, content_io.COMPANIONS_FILE)
        new_stories = [content_io.normalize(e["data"], content_io.STORY) for e in entries]
        new_lobby_file = content_io.normalize(lobby_file, content_io.LOBBY_FILE) if lobby_file is not None else None
        new_genres_file = content_io.normalize(genres_file, content_io.GENRES_FILE) if genres_file is not None else None
        report = validate.validate(
            new_companions_file, new_stories, snap.genres if new_genres_file is None else new_genres_file["genres"], snap.catalog_ids, facts,
            lobby_file=snap.lobby_file if new_lobby_file is None else new_lobby_file,
            music_ids=self._music_ids(facts),
        )
        if report.errors:
            raise ApiError(422, "invalid", f"{len(report.errors)} problems block saving", errors=report.errors)

        # File writes: docs first, then the assets copy, then the derived files; deletions last.
        docs_writes, asset_writes = [], []

        def stage(name, data):
            docs_path, asset_path = self.repo.content_pair(name)
            if fsops.read_bytes(docs_path) != data:
                docs_writes.append((docs_path, data))
            if fsops.read_bytes(asset_path) != data:
                asset_writes.append((asset_path, data))

        stage(config.COMPANIONS_FILE, content_io.dumps(new_companions_file))
        if new_lobby_file is not None:
            stage(config.LOBBY_FILE, content_io.dumps(new_lobby_file))
        if new_genres_file is not None:
            stage(config.GENRES_FILE, content_io.dumps(new_genres_file))
        for story in new_stories:
            stage(self.repo.story_name(story["id"]), content_io.dumps(story))
        shot, pending, rows = self.derived(new_stories, snap.genres)
        derived_writes = []
        for rel, data in ((config.SHOTLIST, shot), (config.PENDING, pending)):
            if fsops.read_bytes(self.root / rel) != data:
                derived_writes.append((self.root / rel, data))
        json_deletes = []
        for sid in story_deletes:
            json_deletes += [p for p in self.repo.content_pair(self.repo.story_name(sid)) if p.is_file()]

        # Media follow-ups, applied after the JSON is committed.
        video = media.video_root(self.root)
        voices = media.voice_root(self.root)
        trash_moves, ph_deletes, warnings = [], [], []
        for sid in story_deletes:
            for base in (video, voices):
                if (base / sid).exists():
                    trash_moves.append(base / sid)
        # Companions have no clips (descoped 2026-10-19); a deleted companion's portrait goes to the trash.
        for cid in companion_deletes:
            portrait = art.folder(self.root, "companion") / art.file_name(cid)
            if portrait.is_file():
                trash_moves.append(portrait)
        needs_stills = False
        for story in new_stories:
            old = snap.stories.get(story["id"])
            folder = video / story["id"]
            if old is None:
                needs_stills = True
                continue
            names = media.listing(folder)
            if story.get("genre") != old.get("genre"):
                stale = sorted(n for n in names if n.startswith("PH_") and n.endswith(".jpg"))
                ph_deletes += [folder / n for n in stale]
                needs_stills = needs_stills or bool(stale)
            old_losing = {o.get("id"): o.get("losing") for sc in old.get("scenes", []) for o in sc.get("options", []) if isinstance(o, dict)}
            # A removed choice (2026-10-20) takes its media to the trash; an added one gets a labeled still.
            new_ids = {option["id"] for scene in story["scenes"] for option in scene["options"]}
            for oid in sorted({oid for oid in old_losing if isinstance(oid, str)} - new_ids):
                trash_moves += [folder / n for n in (f"{oid}.mp4", f"{oid}.mov", f"PH_{oid}.mp4", f"{oid}.jpg") if n in names]
                if media.voice_name(oid) in media.listing(voices / story["id"]):
                    trash_moves.append(voices / story["id"] / media.voice_name(oid))
                if f"PH_{oid}.jpg" in names:
                    ph_deletes.append(folder / f"PH_{oid}.jpg")
            needs_stills = needs_stills or bool(new_ids - set(old_losing))
            for scene in story["scenes"]:
                for option in scene["options"]:
                    oid = option["id"]
                    if oid in old_losing and old_losing[oid] != option["losing"]:
                        if f"PH_{oid}.jpg" in names and (folder / f"PH_{oid}.jpg") not in ph_deletes:
                            ph_deletes.append(folder / f"PH_{oid}.jpg")
                            needs_stills = True
                        if any(f"{oid}{ext}" in names for ext in media.VIDEO_EXTS):
                            was = "DANGER (4 s, plays once)" if old_losing[oid] else "SAFE (6 s, loops)"
                            warnings.append(f"{story['id']}/{oid}: its video was made as a {was} clip; it now plays as the other beat")
        summary = {
            "writes": [self.repo.rel(p) for p, _ in docs_writes + asset_writes] + [p.relative_to(self.root).as_posix() for p, _ in derived_writes],
            "deletes": [self.repo.rel(p) for p in json_deletes],
            "trash": [self._trash_summary(p) for p in trash_moves],
            "phDeletes": [p.relative_to(self.root).as_posix() for p in ph_deletes],
            "stills": needs_stills,
            "warnings": warnings + [w["message"] for w in report.warnings if w["path"] in ("companions", "stories")],
            "deletedStories": story_deletes,
            "deletedCompanions": companion_deletes,
        }
        return {
            "writes": docs_writes + asset_writes + derived_writes,
            "deletes": json_deletes,
            "trash": trash_moves,
            "phDeletes": ph_deletes,
            "stills": needs_stills,
            "warnings": warnings,
            "summary": summary,
        }

    def _trash_summary(self, path):
        files, size = 0, 0
        if path.is_dir():
            for item in path.rglob("*"):
                if item.is_file():
                    files += 1
                    size += item.stat().st_size
        elif path.is_file():
            files, size = 1, path.stat().st_size
        return {"path": path.relative_to(self.root).as_posix(), "files": files, "bytes": size}

    def _commit(self, plan):
        transaction = fsops.Transaction()
        try:
            for path, data in plan["writes"]:
                transaction.write(path, data)
            for path in plan["deletes"]:
                transaction.delete(path)
        except Exception as e:  # noqa: BLE001 - roll back on any failure, then report it
            failed = transaction.rollback()
            if failed:
                self.attention = failed
            status = 423 if isinstance(e, fsops.FileLocked) else 500
            raise ApiError(status, "commit_failed", f"saving failed and was rolled back: {e}", rolledBack=not failed, unrestored=failed) from e

        warnings = list(plan["warnings"])
        trashed = []
        if plan["trash"]:
            batch = self.trash.new_batch("save")
            for path in plan["trash"]:
                try:
                    trashed.append(self.trash.move(path, batch).relative_to(self.root).as_posix())
                except (OSError, fsops.FileLocked) as e:
                    warnings.append(f"couldn't move {path.relative_to(self.root).as_posix()} to the trash: {e}")
        for path in plan["phDeletes"]:
            try:
                fsops.remove(path)
            except (OSError, fsops.FileLocked) as e:
                warnings.append(f"couldn't delete {path.name}: {e}")
        stills = None
        if plan["stills"] or plan["phDeletes"]:
            stills = self.stills_runner(self.root)
            if not stills["ok"]:
                warnings.append("the placeholder stills couldn't be drawn; use Retry stills (ClipCompletenessTest fails until they exist)")
        snap = self.load()
        return {
            "fingerprint": snap.fingerprint,
            "written": [self.repo.rel(p) for p, _ in plan["writes"]],
            "deleted": [self.repo.rel(p) for p in plan["deletes"]],
            "trashed": trashed,
            "stills": stills,
            "warnings": warnings,
        }

    # ----- clips -----

    def _row(self, snap, facts, clip_id):
        for row in self.rows(snap):
            if row.clip_id == clip_id:
                return row
        raise ApiError(404, "unknown_clip", f"{clip_id} isn't a clip of the saved content (save new stories first)")

    def _file_json(self, folder, row, name):
        if not name:
            return None
        try:
            stat = (folder / name).stat()
        except OSError:
            return None
        return {"name": name, "path": f"{row.folder}/{name}", "final": not name.startswith("PH_"), "size": stat.st_size, "version": str(stat.st_mtime_ns)}

    def _clip_json(self, clip, facts):
        row = clip.row
        folder = media.video_root(self.root) / row.folder
        warnings, info = [], []
        if clip.status == "no-thumbnail":
            warnings.append("A video without a thumbnail: nothing covers the screen until the video starts. Add a thumbnail.")
        if clip.final_video:
            notes = media.video_notes(self.probes.probe(folder / clip.video), row)
            warnings += notes[0]
            info += notes[1]
        if clip.final_thumbnail:
            jpg = media.jpeg_info(folder / clip.thumbnail)
            if jpg and (jpg[0], jpg[1]) != (config.THUMB_WIDTH, config.THUMB_HEIGHT):
                info.append(f"thumbnail {jpg[0]}x{jpg[1]} (the spec is {config.THUMB_WIDTH}x{config.THUMB_HEIGHT})")
        for name in clip.shadowed:
            warnings.append(f"{name} is ignored because {clip.video} wins")
        for name in clip.wrong_case:
            warnings.append(f"{name} has the wrong letter case; the app won't find it")
        warnings += self._probe_path_warnings(facts, row, media.listing(folder))
        voice = None
        if clip.voice:
            voice_folder = media.voice_root(self.root) / row.folder
            voice = self._file_json(voice_folder, row, clip.voice)
            if voice:
                notes = media.voice_notes(self.voices.probe(voice_folder / clip.voice), row)
                warnings += [f"Voice: {w}" for w in notes[0]]
                voice["info"] = notes[1]
        for name in clip.voice_wrong_case:
            warnings.append(f"voice/{row.folder}/{name} has the wrong letter case; the app won't find it")
        return {
            "clipId": row.clip_id,
            "folder": row.folder,
            "name": row.name,
            "beat": row.beat,
            "loop": row.loop,
            "minS": row.min_s,
            "targetS": row.target_s,
            "brief": row.brief,
            "status": clip.status,
            "video": self._file_json(folder, row, clip.video),
            "thumbnail": self._file_json(folder, row, clip.thumbnail),
            "voice": voice,
            "warnings": warnings,
            "info": info,
        }

    @staticmethod
    def _probe_path_warnings(facts, row, names):
        warnings = []
        prefix = f"video/{row.folder}/{row.name}."
        for path in facts.probe_paths:
            if path.startswith(prefix) and path.rsplit("/", 1)[1] not in names:
                warnings.append(
                    f"The debug probe (VideoConfig.kt) opens {path}, which is gone; update VideoConfig.kt (debug builds only)."
                )
        return warnings

    def clips(self):
        facts = self.facts()
        snap = self.load()
        rows = self.rows(snap)
        inventory = media.inventory(self.root, rows)
        titles = {sid: s.get("title") for sid, s in snap.stories.items()}
        genres = {sid: s.get("genre") for sid, s in snap.stories.items()}
        groups = []
        for clip in inventory.clips:
            row = clip.row
            if not groups or (groups[-1]["kind"], groups[-1]["id"]) != (row.owner, row.owner_id):
                groups.append(
                    {
                        "kind": row.owner,
                        "id": row.owner_id,
                        "folder": row.folder,
                        "title": titles.get(row.owner_id),
                        "genre": genres.get(row.owner_id),
                        "clips": [],
                    }
                )
            groups[-1]["clips"].append(self._clip_json(clip, facts))
        video_bytes = 0
        for dirpath, _, files in os.walk(media.video_root(self.root)):
            for name in files:
                try:
                    video_bytes += (Path(dirpath) / name).stat().st_size
                except OSError:
                    pass
        pending = media.pending_bytes(inventory.pending())
        return {
            "groups": groups,
            "voiceCount": sum(1 for c in inventory.clips if c.voice),
            "orphans": inventory.orphans,
            "trash": {"path": f"{config.WORK_DIR}/{config.TRASH_DIR}", "bytes": self.trash.size()},
            "pendingStale": fsops.read_bytes(self.root / config.PENDING) != pending,
            "pendingCount": len(inventory.pending()),
            "videoBytes": video_bytes,
            "thumb": {"width": config.THUMB_WIDTH, "height": config.THUMB_HEIGHT, "quality": config.THUMB_QUALITY},
        }

    def upload(self, stream, length, name, clip_id=None):
        """Streams a file into staging; no write lock (staging files belong to this upload only)."""
        try:
            record = self.staging.receive(stream, length, name)
        except ValueError as e:
            raise ApiError(400 if length <= config.MAX_VIDEO_BYTES else 413, "bad_upload", str(e)) from e
        if record["kind"] == "video":
            row = None
            if clip_id:
                try:
                    facts = self.facts()
                    row = self._row(self.load(), facts, clip_id)
                except ApiError:
                    row = None
            warnings, info = media.video_notes(record["probe"], row)
            record["notes"] = {"warnings": warnings, "info": info}
        elif record["kind"] == "audio":
            warnings, info = media.voice_notes(record["probe"], None)
            record["notes"] = {"warnings": warnings, "info": info}
        return record

    def discard_upload(self, upload_id):
        return self.staging.discard(upload_id)

    def _take(self, upload_id, kind):
        try:
            return self.staging.take(upload_id, kind)
        except KeyError as e:
            raise ApiError(404, "unknown_upload", str(e)) from e
        except ValueError as e:
            raise ApiError(400, "bad_upload", str(e)) from e

    def _move_to_trash(self, folder, names, label):
        """Moves [names] from [folder] into one trash batch; on any failure puts back what moved and raises 423."""
        batch = self.trash.new_batch(label)
        moved = []
        try:
            for name in names:
                moved.append((folder / name, self.trash.move(folder / name, batch)))
        except (OSError, fsops.FileLocked) as e:
            self._restore(moved)
            fsops.remove_empty_tree(batch)
            raise ApiError(423, "locked_file", str(e)) from e
        return moved

    @staticmethod
    def _restore(moved):
        for original, trashed in reversed(moved):
            try:
                fsops.replace(trashed, original)
            except (OSError, fsops.FileLocked):
                pass

    def apply_clip(self, clip_id, video_id, thumb_id):
        with self.writing():
            facts = self.facts()
            row = self._row(self.load(), facts, clip_id)
            if not video_id and not thumb_id:
                raise ApiError(400, "nothing", "choose a video, a thumbnail or both")
            folder = media.video_root(self.root) / row.folder
            names = media.listing(folder)
            video = self._take(video_id, "video") if video_id else None
            thumb = self._take(thumb_id, "image") if thumb_id else None
            if video and video.get("probe", {}).get("lfsPointer"):
                raise ApiError(400, "bad_upload", "that file is a Git LFS pointer, not a video")
            if thumb:
                info = media.jpeg_info(thumb["path"])
                if not info or not info[2]:
                    raise ApiError(400, "bad_thumbnail", "the thumbnail isn't a complete JPEG")
                if (info[0], info[1]) != (config.THUMB_WIDTH, config.THUMB_HEIGHT):
                    raise ApiError(400, "bad_thumbnail", f"the thumbnail must be {config.THUMB_WIDTH}x{config.THUMB_HEIGHT}, not {info[0]}x{info[1]}")
            final_jpg_after = bool(thumb) or f"{row.name}.jpg" in names
            if video and not final_jpg_after:
                raise ApiError(400, "thumbnail_required", "a new video needs a thumbnail (its first frame); add one")
            to_trash = []
            if video:
                to_trash += [n for n in (f"{row.name}.mp4", f"{row.name}.mov", f"PH_{row.name}.mp4") if n in names]
            if thumb and f"{row.name}.jpg" in names:
                to_trash.append(f"{row.name}.jpg")
            moved = self._move_to_trash(folder, to_trash, row.clip_id.replace("/", "-"))
            placed = []
            try:
                folder.mkdir(parents=True, exist_ok=True)
                for item, target in ((video, folder / f"{row.name}{video['ext']}" if video else None), (thumb, folder / f"{row.name}.jpg")):
                    if item:
                        fsops.replace(item["path"], target)
                        placed.append(target)
            except (OSError, fsops.FileLocked) as e:
                for path in placed:
                    try:
                        fsops.remove(path)
                    except (OSError, fsops.FileLocked):
                        pass
                self._restore(moved)
                raise ApiError(423, "locked_file", f"couldn't place the new files: {e}") from e
            for upload_id in (video_id, thumb_id):
                self.staging.items.pop(upload_id, None)
            warnings = []
            if final_jpg_after and f"PH_{row.name}.jpg" in names:
                try:
                    fsops.remove(folder / f"PH_{row.name}.jpg")
                except (OSError, fsops.FileLocked) as e:
                    warnings.append(f"couldn't delete PH_{row.name}.jpg: {e}")
            self.write_pending()
            clip = self._clip_json(self._state(row), facts)
            return {"clip": clip, "trashed": [t.relative_to(self.root).as_posix() for _, t in moved], "warnings": warnings}

    def remove_clip(self, clip_id, video, thumbnail):
        with self.writing():
            facts = self.facts()
            row = self._row(self.load(), facts, clip_id)
            folder = media.video_root(self.root) / row.folder
            names = media.listing(folder)
            has_final_video = any(f"{row.name}{ext}" in names for ext in media.VIDEO_EXTS)
            if thumbnail and not video and has_final_video:
                raise ApiError(400, "thumbnail_required", "removing only the thumbnail would leave the video without one; replace or re-capture it instead")
            to_trash = []
            if video:
                to_trash += [n for n in (f"{row.name}.mp4", f"{row.name}.mov", f"PH_{row.name}.mp4") if n in names]
            if thumbnail and f"{row.name}.jpg" in names:
                to_trash.append(f"{row.name}.jpg")
            if not to_trash:
                raise ApiError(404, "nothing", "there's no final media to remove")
            moved = self._move_to_trash(folder, to_trash, row.clip_id.replace("/", "-"))
            stills = None
            if not {f"{row.name}.jpg", f"PH_{row.name}.jpg"} & media.listing(folder):
                stills = self.stills_runner(self.root)
            self.write_pending()
            clip = self._clip_json(self._state(row), facts)
            return {"clip": clip, "trashed": [t.relative_to(self.root).as_posix() for _, t in moved], "stills": stills}

    def _state(self, row):
        """[row]'s media as the app finds it: its video folder and its voice folder."""
        return media.clip_state(row, media.listing(media.video_root(self.root) / row.folder), media.listing(media.voice_root(self.root) / row.folder))

    # ----- voice tracks (2026-10-27) -----

    def apply_voice(self, clip_id, upload_id):
        """Makes the upload [clip_id]'s voice track, `voice/<story>/<name>.mp3`; an older one goes to the trash."""
        with self.writing():
            facts = self.facts()
            row = self._row(self.load(), facts, clip_id)
            item = self._take(upload_id, "audio")
            probe = item.get("probe") or {}
            if probe.get("error"):
                raise ApiError(400, "bad_upload", probe["error"])
            folder = media.voice_root(self.root) / row.folder
            name = media.voice_name(row.name)
            moved = self._move_to_trash(folder, [name] if name in media.listing(folder) else [], f"voice-{row.clip_id.replace('/', '-')}")
            try:
                folder.mkdir(parents=True, exist_ok=True)
                fsops.replace(item["path"], folder / name)
            except (OSError, fsops.FileLocked) as e:
                self._restore(moved)
                raise ApiError(423, "locked_file", f"couldn't place the voice track: {e}") from e
            self.staging.items.pop(upload_id, None)
            return {"clip": self._clip_json(self._state(row), facts), "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    def remove_voice(self, clip_id):
        with self.writing():
            facts = self.facts()
            row = self._row(self.load(), facts, clip_id)
            folder = media.voice_root(self.root) / row.folder
            name = media.voice_name(row.name)
            if name not in media.listing(folder):
                raise ApiError(404, "nothing", f"{clip_id} has no voice track to remove")
            moved = self._move_to_trash(folder, [name], f"voice-{row.clip_id.replace('/', '-')}")
            fsops.remove_empty_tree(folder)
            return {"clip": self._clip_json(self._state(row), facts), "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    # ----- story scores (2026-10-28) -----

    def _music_ids(self, facts):
        """The scores a story can name: `music/<name>.mp3` with a name the app accepts."""
        return media.music_tracks(self.root, facts.music_pattern)[0]

    def music(self):
        """The scores in the music folder, each with its file, length and the saved stories that use it, and the files
        there that no story can name."""
        facts = self.facts()
        snap = self.load()
        folder = media.music_root(self.root)
        tracks, strays = media.music_tracks(self.root, facts.music_pattern)
        listed = []
        for track in tracks:
            name = media.music_name(track)
            try:
                stat = (folder / name).stat()
            except OSError:
                continue
            warnings, info = media.music_notes(self.scores.probe(folder / name))
            listed.append(
                {
                    "id": track,
                    "name": name,
                    "path": name,
                    "size": stat.st_size,
                    "version": str(stat.st_mtime_ns),
                    "info": info,
                    "warnings": warnings,
                    "usedBy": [sid for sid in snap.story_ids if track in _scores_of(snap.stories[sid])],
                }
            )
        return {
            "folder": config.MUSIC_DIR,
            "pattern": facts.music_pattern,
            "tracks": listed,
            "strays": [f"{config.MUSIC_DIR}/{name}" for name in strays],
        }

    def add_music(self, track_id, upload_id):
        """Puts the upload in the music folder as `<track_id>.mp3`, whatever the file was called; a score of that name
        (or one differing only in letter case) goes to the trash first. Stories pick it on Save."""
        with self.writing():
            facts = self.facts()
            if not isinstance(track_id, str) or not re.fullmatch(facts.music_pattern, track_id):
                raise ApiError(400, "bad_name", "a score's name is lower-case letters, digits and underscores, starting with a letter")
            item = self._take(upload_id, "audio")
            probe = item.get("probe") or {}
            if probe.get("error"):
                raise ApiError(400, "bad_upload", probe["error"])
            folder = media.music_root(self.root)
            name = media.music_name(track_id)
            replaced = sorted(n for n in media.listing(folder) if n.lower() == name.lower())
            moved = self._move_to_trash(folder, replaced, f"music-{track_id}")
            try:
                folder.mkdir(parents=True, exist_ok=True)
                fsops.replace(item["path"], folder / name)
            except (OSError, fsops.FileLocked) as e:
                self._restore(moved)
                raise ApiError(423, "locked_file", f"couldn't place the score: {e}") from e
            self.staging.items.pop(upload_id, None)
        result = self.music()
        result.update(track=track_id, trashed=[t.relative_to(self.root).as_posix() for _, t in moved])
        return result

    def delete_music(self, track_id):
        """Moves a score no saved story uses to the trash; the folder stays (the app's tests read it)."""
        with self.writing():
            snap = self.load()
            users = [sid for sid in snap.story_ids if track_id in _scores_of(snap.stories[sid])]
            if users:
                raise ApiError(409, "in_use", f"{', '.join(users)} {'uses' if len(users) == 1 else 'use'} it: pick another score there and save first")
            folder = media.music_root(self.root)
            name = media.music_name(track_id) if isinstance(track_id, str) else None
            if name is None or name not in media.listing(folder):
                raise ApiError(404, "nothing", f"there's no score {track_id} to delete")
            moved = self._move_to_trash(folder, [name], f"music-{track_id}")
        result = self.music()
        result.update(trashed=[t.relative_to(self.root).as_posix() for _, t in moved])
        return result

    def trash_orphan(self, path):
        with self.writing():
            facts = self.facts()
            snap = self.load()
            inventory = media.inventory(self.root, self.rows(snap))
            unused = set(inventory.orphans) | set(art.listing(self.root, snap.companions, snap.genres)["orphans"])
            unused |= set(props.orphans(self.root, snap.catalog)) | {f"{config.PROPS_DIR}/{n}" for n in props.wrong_case(self.root, snap.catalog)}
            unused |= {f"{config.MUSIC_DIR}/{n}" for n in media.music_tracks(self.root, facts.music_pattern)[1]}
            if path not in unused:
                raise ApiError(404, "unknown_orphan", f"{path} isn't an unused media file or folder")
            batch = self.trash.new_batch("orphan")
            try:
                moved = self.trash.move(self.root / path, batch)
            except (OSError, fsops.FileLocked) as e:
                raise ApiError(423, "locked_file", str(e)) from e
            return {"trashed": moved.relative_to(self.root).as_posix()}

    # ----- art (PRD §6.10) -----

    def art(self):
        snap = self.load()
        listing = art.listing(self.root, snap.companions, snap.genres)
        listing["max"] = config.ART_MAX_PX
        return listing

    def _art_slot(self, snap, kind, art_id):
        if kind not in config.ART_KINDS:
            raise ApiError(400, "bad_kind", "kind must be companion or genre")
        items = snap.companions if kind == "companion" else snap.genres
        if not any(isinstance(o, dict) and o.get("id") == art_id for o in items):
            raise ApiError(404, "unknown_id", f"{art_id} isn't a saved {kind} (save new companions first)")

    def apply_art(self, kind, art_id, upload_id):
        with self.writing():
            self._art_slot(self.load(), kind, art_id)
            item = self._take(upload_id, "png")
            info = media.png_info(item["path"])
            if not info or not info[2]:
                raise ApiError(400, "bad_image", "the image isn't a complete PNG")
            width, height, _ = info
            limit = config.ART_MAX_PX[kind]
            if width != height or width > limit:
                raise ApiError(400, "bad_image", f"the image must be square and at most {limit} px, not {width}x{height}")
            folder = art.folder(self.root, kind)
            name = art.file_name(art_id)
            moved = self._move_to_trash(folder, [name] if (folder / name).is_file() else [], f"art-{art_id}")
            try:
                folder.mkdir(parents=True, exist_ok=True)
                fsops.replace(item["path"], folder / name)
            except (OSError, fsops.FileLocked) as e:
                self._restore(moved)
                raise ApiError(423, "locked_file", f"couldn't place the image: {e}") from e
            self.staging.items.pop(upload_id, None)
            return {"art": self.art(), "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    def remove_art(self, kind, art_id):
        with self.writing():
            self._art_slot(self.load(), kind, art_id)
            folder = art.folder(self.root, kind)
            name = art.file_name(art_id)
            if not (folder / name).is_file():
                raise ApiError(404, "nothing", f"{kind} {art_id} has no image to remove")
            moved = self._move_to_trash(folder, [name], f"art-{art_id}")
            return {"art": self.art(), "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    # ----- props (PRD §6.6, FR-24) -----

    def _catalog(self):
        try:
            catalog = content_io.loads(fsops.read_bytes(self.root / config.CATALOG) or b"", config.CATALOG)
        except content_io.LoadError as e:
            raise ApiError(500, "catalog", f"the props catalog can't be read: {e}") from e
        if not isinstance(catalog, dict) or not isinstance(catalog.get("props"), list):
            raise ApiError(500, "catalog", f"{config.CATALOG} has no props list")
        return catalog

    def _write_catalog(self, catalog):
        fsops.atomic_write(self.root / config.CATALOG, props.catalog_bytes(catalog))

    @staticmethod
    def _entry(catalog, prop_id):
        for item in catalog["props"]:
            if isinstance(item, dict) and item.get("id") == prop_id:
                return item
        raise ApiError(404, "unknown_prop", f"{prop_id} isn't in the props catalog")

    @staticmethod
    def _height(height_dp):
        try:
            value = float(height_dp)
        except (TypeError, ValueError) as e:
            raise ApiError(400, "bad_height", "the display height must be a number of dp") from e
        if not 1 <= value <= config.MAX_PROP_HEIGHT_DP:
            raise ApiError(400, "bad_height", f"the display height must be between 1 and {config.MAX_PROP_HEIGHT_DP} dp")
        return round(value)

    def props(self):
        snap = self.load()
        catalog = self._catalog()
        listing = props.listing(self.root, catalog, snap.stories, self.facts(), self.models, snap.lobby_file)
        listing.update(
            catalogIds=[p["id"] for p in listing["props"]],
            limits={
                "minFit": config.MIN_FIT,
                "maxStoryTriangles": config.MAX_STORY_TRIANGLES,
                "headroomDp": props.headroom(self.facts().theater),
                "maxHeightDp": config.MAX_PROP_HEIGHT_DP,
                "facings": list(config.FACINGS),
                "idPattern": props.PROP_ID_PATTERN,
                "swing": self.facts().swing,
                "swingDefault": config.SWING_DEFAULT,
                "effectPattern": self.facts().effect_pattern,
            },
        )
        return listing

    def _model_bytes(self, upload_id, facing):
        """The staged model, turned to [facing] degrees; raises when the probe found it unusable."""
        if facing not in config.FACINGS:
            raise ApiError(400, "bad_facing", f"facing must be one of {', '.join(map(str, config.FACINGS))}")
        item = self._take(upload_id, "model")
        data = item["path"].read_bytes()
        found = glbprobe.probe_bytes(data)
        if found["error"]:
            raise ApiError(400, "bad_model", found["error"])
        if facing:
            data, _ = glbprobe.normalize(data, facing)
            found = glbprobe.probe_bytes(data)
        if not found["fits"]:
            raise ApiError(400, "bad_model", "the model couldn't be fitted to 1.0 tall with its pivot at the bottom center")
        return data, found

    def _place_model(self, name, data, label):
        folder = props.props_dir(self.root)
        moved = self._move_to_trash(folder, [name] if (folder / name).is_file() else [], label)
        try:
            folder.mkdir(parents=True, exist_ok=True)
            fsops.atomic_write(folder / name, data)
        except (OSError, fsops.FileLocked) as e:
            self._restore(moved)
            raise ApiError(423, "locked_file", f"couldn't place the model: {e}") from e
        return moved

    def _prop_result(self, prop_id, moved=()):
        listing = self.props()
        prop = next((p for p in listing["props"] if p["id"] == prop_id), None)
        return {"prop": prop, "props": listing, "catalogIds": listing["catalogIds"], "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    def apply_prop(self, prop_id, upload_id, height_dp=None, facing=0):
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            height = self._height(height_dp) if height_dp is not None else None
            data, found = self._model_bytes(upload_id, facing)
            name = item.get("file") or f"{prop_id}.glb"
            moved = self._place_model(name, data, f"prop-{prop_id}")
            # A shared model (2026-10-26) changes for every prop that uses it, so their widths follow.
            for user in [item, *(e for e in catalog["props"] if isinstance(e, dict) and e is not item and e.get("file") == name)]:
                user["halfWidthFrac"] = props.number(found["halfWidthFrac"])
            if height is not None:
                item["heightDp"] = props.number(height)
            self._write_catalog(catalog)
            self.staging.discard(upload_id)
            return self._prop_result(prop_id, moved)

    def create_prop(self, prop_id, height_dp, upload_id, facing=0):
        with self.writing():
            catalog = self._catalog()
            if not props.valid_id(prop_id):
                raise ApiError(400, "bad_id", "a prop id is lowercase letters and digits joined by single underscores (e.g. stone_arch)")
            if any(isinstance(p, dict) and p.get("id") == prop_id for p in catalog["props"]):
                raise ApiError(409, "exists", f"{prop_id} is already in the catalog")
            height = self._height(height_dp)
            data, found = self._model_bytes(upload_id, facing)
            item = props.entry(prop_id, height, found["halfWidthFrac"])
            moved = self._place_model(item["file"], data, f"prop-{prop_id}")
            catalog["props"].append(item)
            self._write_catalog(catalog)
            self.staging.discard(upload_id)
            return self._prop_result(prop_id, moved)

    def set_prop_height(self, prop_id, height_dp):
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            item["heightDp"] = props.number(self._height(height_dp))
            self._write_catalog(catalog)
            return self._prop_result(prop_id)

    def set_prop_swing(self, prop_id, swing):
        """A part of the prop's model that swings during the moments a story picks (2026-10-22); null removes it. The
        part must be in the model the app loads (the final one, else the placeholder)."""
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            if swing is None:
                item.pop("swing", None)
            else:
                try:
                    value = props.swing_entry(swing)
                except ValueError as e:
                    raise ApiError(400, "bad_swing", str(e)) from e
                folder = props.props_dir(self.root)
                used = next((folder / n for n in (item.get("file"), item.get("ph")) if n and (folder / n).is_file()), None)
                probe = self.models.probe(used) if used else None
                parts = probe.get("parts") if probe and not probe.get("error") else None
                if parts is None:
                    raise ApiError(400, "no_model", f"{prop_id} has no model the app can load, so it has no parts to swing")
                problems = props.swing_problems(value, parts, self.facts().swing)
                if problems:
                    raise ApiError(400, "bad_swing", problems[0])
                item["swing"] = value
            self._write_catalog(catalog)
            return self._prop_result(prop_id)

    def set_prop_effect(self, prop_id, effect):
        """A Spatial Editor particle effect the prop carries (2026-10-26): a bundle `pico-cli editor pack` wrote to the
        app's assets; null or empty removes it."""
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            if effect is None or effect == "":
                item.pop("effect", None)
            else:
                problems = props.effect_problems(effect, props.effects(self.root), self.facts().effect_pattern)
                if problems:
                    raise ApiError(400, "bad_effect", problems[0])
                item["effect"] = effect
            self._write_catalog(catalog)
            return self._prop_result(prop_id)

    def set_prop_display(self, prop_id, display):
        """The prop's screens (2026-11-09): the model's material of this name takes the shader graph of the same name
        from a bundle `pico-cli editor pack` wrote to the app's assets; null or empty removes it. The material must be
        in the model the app loads (the final one, else the placeholder)."""
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            if display is None or display == "":
                item.pop("display", None)
            else:
                folder = props.props_dir(self.root)
                used = next((folder / n for n in (item.get("file"), item.get("ph")) if n and (folder / n).is_file()), None)
                probe = self.models.probe(used) if used else None
                materials = props.material_names(probe)
                if materials is None:
                    raise ApiError(400, "no_model", f"{prop_id} has no model the app can load, so it has no screens")
                problems = props.display_problems(display, materials, props.effects(self.root), self.facts().effect_pattern)
                if problems:
                    raise ApiError(400, "bad_display", problems[0])
                item["display"] = display
            self._write_catalog(catalog)
            return self._prop_result(prop_id)

    def remove_prop_file(self, prop_id):
        """Back to the placeholder: the final model goes to the trash, and the width to the placeholder's."""
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            folder = props.props_dir(self.root)
            final = item.get("file")
            if not final or not (folder / final).is_file():
                raise ApiError(404, "nothing", f"{prop_id} has no final model to remove")
            users = props.users_of(catalog, final, item)
            if users:
                raise ApiError(409, "shared", f"{final} is also the model of {', '.join(users)}, so it stays; going back to the placeholder would take it from them too")
            ph = item.get("ph")
            if not ph or not (folder / ph).is_file():
                raise ApiError(400, "no_placeholder", f"{prop_id} has no placeholder to fall back to; replace its model, or delete the prop")
            moved = self._move_to_trash(folder, [final], f"prop-{prop_id}")
            table = (props.recipes().get(prop_id) or {}).get("halfWidthFrac")
            measured = (glbprobe.probe(folder / ph) or {}).get("halfWidthAsIs")
            width = table if table is not None else measured
            if width is not None:
                item["halfWidthFrac"] = props.number(width)
                self._write_catalog(catalog)
            return self._prop_result(prop_id, moved)

    def delete_prop(self, prop_id):
        with self.writing():
            catalog = self._catalog()
            item = self._entry(catalog, prop_id)
            snap = self.load()
            users = sorted(
                sid
                for sid, story in snap.stories.items()
                if any(isinstance(p, dict) and p.get("asset") == prop_id for p in (story.get("props") or []))
            )
            lobby_props = snap.lobby_file.get("props") if isinstance(snap.lobby_file, dict) else None
            if any(isinstance(p, dict) and p.get("asset") == prop_id for p in (lobby_props or [])):
                users.append("the lobby")
            if users:
                raise ApiError(409, "in_use", f"{prop_id} is used by {', '.join(users)}; take it out of those and save first")
            folder = props.props_dir(self.root)
            # A model file another prop uses stays (2026-10-26).
            names = sorted(n for n in props.model_names(item) if not props.users_of(catalog, n, item) and (folder / n).is_file())
            moved = self._move_to_trash(folder, names, f"prop-{prop_id}")
            catalog["props"] = [p for p in catalog["props"] if p is not item]
            self._write_catalog(catalog)
            listing = self.props()
            return {"props": listing, "catalogIds": listing["catalogIds"], "trashed": [t.relative_to(self.root).as_posix() for _, t in moved]}

    def retry_stills(self):
        with self.writing():
            result = self.stills_runner(self.root)
            self.write_pending()
            return result

    def empty_trash(self):
        with self.writing():
            return {"freedBytes": self.trash.empty()}

    # ----- derived files and checks -----

    def sync(self, mirror=False):
        """Rewrites the shot list and the pending list; with [mirror], also copies docs/content over the assets copy."""
        with self.writing():
            facts = self.facts()
            snap = self.load()
            written = []
            if mirror:
                for name in snap.diverged:
                    docs_path, asset_path = self.repo.content_pair(name)
                    data = fsops.read_bytes(docs_path)
                    if data is None:
                        fsops.remove(asset_path)
                    else:
                        fsops.atomic_write(asset_path, data)
                    written.append(self.repo.rel(asset_path) if asset_path.exists() else asset_path.as_posix())
            shot, pending, _ = self.derived(list(snap.stories.values()), snap.genres)
            for rel, data in ((config.SHOTLIST, shot), (config.PENDING, pending)):
                if fsops.read_bytes(self.root / rel) != data:
                    fsops.atomic_write(self.root / rel, data)
                    written.append(rel)
            return {"written": written}

    def write_pending(self):
        facts = self.facts()
        snap = self.load()
        _, pending, _ = self.derived(list(snap.stories.values()), snap.genres)
        if fsops.read_bytes(self.root / config.PENDING) != pending:
            fsops.atomic_write(self.root / config.PENDING, pending)
            return True
        return False

    def check(self):
        """--check: everything that should hold before committing. Returns (ok, report lines)."""
        lines, ok = [], True
        facts = self.facts()
        lines.append(
            f"app rules: {len(facts.story_limits) + len(facts.companion_limits)} field limits, slots {', '.join(facts.slots)}, "
            f"kinds {', '.join(facts.kinds)}"
        )
        snap = self.load()
        for error in snap.errors:
            ok = False
            lines.append(f"ERROR {error}")
        for warning in snap.warnings:
            lines.append(f"WARN  {warning}")
        docs_files = [rel for rel in snap.files if rel.startswith(config.DOCS_CONTENT + "/")]
        different = self.repo.canonical_bytes(snap)
        lines.append(f"round-trip: {len(docs_files) - len(different)} of {len(docs_files)} files identical")
        for rel in different:
            ok = False
            lines.append(f"ERROR {rel}: not in the canonical form the editor writes (saving would reformat it)")
        if snap.diverged:
            ok = False
            lines.append(f"ERROR docs/content and the app's copy differ: {', '.join(snap.diverged)}")
        else:
            lines.append("docs/content = app/src/main/assets/content")
        stories = list(snap.stories.values())
        report = validate.validate(
            snap.companions_file, stories, snap.genres, snap.catalog_ids, facts, lobby_file=snap.lobby_file, music_ids=self._music_ids(facts)
        )
        index = {i: s.get("id") for i, s in enumerate(stories)}
        for item in report.errors:
            ok = False
            lines.append(f"ERROR {_name_path(item['path'], index)}: {item['message']}")
        for item in report.warnings:
            lines.append(f"WARN  {_name_path(item['path'], index)}: {item['message']}")
        lines.append(f"validation: {len(report.errors)} errors, {len(report.warnings)} warnings")
        shot, pending, rows = self.derived(stories, snap.genres)
        for rel, data, what in ((config.SHOTLIST, shot, f"{len(rows)} rows"), (config.PENDING, pending, "pending clips")):
            current = fsops.read_bytes(self.root / rel)
            if current != data:
                ok = False
                lines.append(f"ERROR {rel} is {'missing' if current is None else 'out of date'} ({what}); run --sync")
            else:
                lines.append(f"{rel} is up to date ({what})")
        inventory = media.inventory(self.root, rows)
        finals = [c for c in inventory.clips if c.final_video]
        lines.append(
            f"clips: {len(inventory.clips)} expected, {len(finals)} with a final video, {len(inventory.pending())} pending"
        )
        for clip in inventory.clips:
            folder = media.video_root(self.root) / clip.row.folder
            if clip.status == "no-thumbnail":
                ok = False
                lines.append(f"ERROR {clip.row.clip_id}: a video without a thumbnail")
            if clip.status == "missing":
                ok = False
                lines.append(f"ERROR {clip.row.clip_id}: no video and no thumbnail")
            for name in clip.shadowed:
                lines.append(f"WARN  {clip.row.clip_id}: {name} is ignored because {clip.video} wins")
            for name in clip.wrong_case:
                ok = False
                lines.append(f"ERROR {clip.row.clip_id}: {name} has the wrong letter case; the app won't find it")
            if clip.final_video:
                warnings, _ = media.video_notes(self.probes.probe(folder / clip.video), clip.row)
                for warning in warnings:
                    lines.append(f"WARN  {clip.row.clip_id} ({clip.video}): {warning}")
            for name in clip.voice_wrong_case:
                ok = False
                lines.append(f"ERROR {clip.row.clip_id}: voice {name} has the wrong letter case; the app won't find it")
            if clip.voice:
                voice = media.voice_root(self.root) / clip.row.folder / clip.voice
                warnings, _ = media.voice_notes(self.voices.probe(voice), clip.row)
                for warning in warnings:
                    ok = False
                    lines.append(f"ERROR {clip.row.clip_id} (voice {clip.voice}): {warning}")
        lines.append(f"voices: {sum(1 for c in inventory.clips if c.voice)} of {len(inventory.clips)} beats have a voice track")
        for orphan in inventory.orphans:
            lines.append(f"WARN  {orphan}: no clip uses it")
        tracks, strays = media.music_tracks(self.root, facts.music_pattern)
        scored = set().union(*(_scores_of(s) for s in stories))
        lines.append(f"music: {len(tracks)} scores; {sum(1 for s in stories if isinstance(s, dict) and s.get('music'))} of {len(stories)} stories have one")
        for track in tracks:
            warnings, _ = media.music_notes(self.scores.probe(media.music_root(self.root) / media.music_name(track)))
            for warning in warnings:
                ok = False
                lines.append(f"ERROR {config.MUSIC_DIR}/{media.music_name(track)}: {warning}")
        for name in strays:
            ok = False
            lines.append(f"ERROR {config.MUSIC_DIR}/{name}: no story can name it; a score is <lower-case name>{config.MUSIC_EXT}")
        for track in sorted(set(tracks) - scored):
            lines.append(f"WARN  {config.MUSIC_DIR}/{media.music_name(track)}: no story uses it")
        catalog = snap.catalog if isinstance(snap.catalog, dict) else {}
        listing = props.listing(self.root, catalog, snap.stories, facts, self.models, snap.lobby_file)
        finals = sum(1 for p in listing["props"] if p["uses"] == "final")
        lines.append(f"props: {len(listing['props'])} in the catalog, {finals} with a final model")
        for prop in listing["props"]:
            for error in prop["errors"]:
                ok = False
                lines.append(f"ERROR props/{prop['id']}: {error}")
            for warning in prop["warnings"]:
                lines.append(f"WARN  props/{prop['id']}: {warning}")
        for story in listing["stories"]:
            if story["over"]:
                lines.append(f"WARN  stories[{story['id']}]: its props have {story['triangles']} triangles (the gate is {config.MAX_STORY_TRIANGLES})")
        lobby = listing["lobby"]
        lobby_count = len((snap.lobby_file or {}).get("props") or []) if isinstance(snap.lobby_file, dict) else 0
        lines.append(f"lobby: {lobby_count} props, {lobby['triangles']} triangles")
        if lobby["over"]:
            lines.append(f"WARN  lobby: its props have {lobby['triangles']} triangles (the gate is {config.MAX_STORY_TRIANGLES})")
        for name in listing["wrongCase"]:
            ok = False
            lines.append(f"ERROR {config.PROPS_DIR}/{name}: wrong letter case; the app won't find it")
        for orphan in listing["orphans"]:
            lines.append(f"WARN  {orphan}: no catalog entry uses it")
        images = art.listing(self.root, snap.companions, snap.genres)
        present = [s for s in images["slots"] if s["file"]]
        lines.append(f"art: {len(present)} of {len(images['slots'])} images (the rest show placeholder art)")
        for slot in present:
            for problem in slot["problems"]:
                fatal = problem.startswith(("not a PNG", "the PNG is cut short"))
                ok = ok and not fatal
                lines.append(f"{'ERROR' if fatal else 'WARN '} {slot['file']['path']}: {problem}")
        for path in images["wrongCase"]:
            ok = False
            lines.append(f"ERROR {path}: wrong letter case; the app won't find it")
        for path in sorted(set(images["orphans"]) - set(images["wrongCase"])):
            lines.append(f"WARN  {path}: no companion or genre uses it")
        return ok, lines


def _name_path(path, story_index):
    """stories[2].x -> stories[scifi-red-dust].x for readable command-line output."""
    if path.startswith("stories["):
        end = path.index("]")
        try:
            sid = story_index.get(int(path[8:end]))
        except ValueError:
            sid = None
        if sid:
            return f"stories[{sid}]" + path[end + 1 :]
    return path
