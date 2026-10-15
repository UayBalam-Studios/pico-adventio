"""The editor's core, shared by the HTTP API (serve.py) and the command line (--check, --sync)."""
import threading
from contextlib import contextmanager
from pathlib import Path

import config
import content_io
import fsops
import kotlin_facts
import media
import shotlist
import validate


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

    def rows(self, snap, facts):
        return shotlist.rows_for(snap.companions, list(snap.stories.values()), snap.genres, facts)

    def derived(self, companions, stories, genres, facts):
        """(shotlist bytes, pending bytes, rows) for a model and the media now on disk."""
        rows = shotlist.rows_for(companions, stories, genres, facts)
        inventory = media.inventory(self.root, rows)
        return shotlist.csv_bytes(rows), media.pending_bytes(inventory.pending()), rows

    def content(self):
        facts = self.facts()
        snap = self.load()
        shot, pending, _ = self.derived(snap.companions, list(snap.stories.values()), snap.genres, facts)
        facts_json = facts.to_json()
        facts_json.update(
            {
                "idPattern": config.ID_PATTERN,
                "idMinLength": config.ID_MIN_LENGTH,
                "idMaxLength": config.ID_MAX_LENGTH,
                "reservedIds": sorted(config.RESERVED_IDS),
                "softMaxCompanions": config.SOFT_MAX_COMPANIONS,
                "softMaxStoriesPerGenre": config.SOFT_MAX_STORIES_PER_GENRE,
                "shotStyles": {"companion": shotlist.COMPANION_STYLE},
                "maxBrief": shotlist.MAX_BRIEF,
            }
        )
        return {
            "root": str(self.root),
            "fingerprint": snap.fingerprint,
            "facts": facts_json,
            "genres": snap.genres,
            "catalogIds": snap.catalog_ids,
            "companionsFile": snap.companions_file,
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
        companions_file, stories = self._model_from(payload)
        return validate.validate(companions_file, stories, snap.genres, snap.catalog_ids, facts)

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
        return companions_file, stories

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
            raise ApiError(409, "stale", "the content files changed outside the editor since you loaded them; reload to see the changes")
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
        report = validate.validate(new_companions_file, new_stories, snap.genres, snap.catalog_ids, facts)
        if report.errors:
            raise ApiError(422, "invalid", f"{len(report.errors)} problems block saving", errors=report.errors)
        new_companions = new_companions_file["companions"]

        # File writes: docs first, then the assets copy, then the derived files; deletions last.
        docs_writes, asset_writes = [], []

        def stage(name, data):
            docs_path, asset_path = self.repo.content_pair(name)
            if fsops.read_bytes(docs_path) != data:
                docs_writes.append((docs_path, data))
            if fsops.read_bytes(asset_path) != data:
                asset_writes.append((asset_path, data))

        stage(config.COMPANIONS_FILE, content_io.dumps(new_companions_file))
        for story in new_stories:
            stage(self.repo.story_name(story["id"]), content_io.dumps(story))
        shot, pending, rows = self.derived(new_companions, new_stories, snap.genres, facts)
        derived_writes = []
        for rel, data in ((config.SHOTLIST, shot), (config.PENDING, pending)):
            if fsops.read_bytes(self.root / rel) != data:
                derived_writes.append((self.root / rel, data))
        json_deletes = []
        for sid in story_deletes:
            json_deletes += [p for p in self.repo.content_pair(self.repo.story_name(sid)) if p.is_file()]

        # Media follow-ups, applied after the JSON is committed.
        video = media.video_root(self.root)
        trash_moves, ph_deletes, warnings = [], [], []
        for sid in story_deletes:
            if (video / sid).exists():
                trash_moves.append(video / sid)
        for cid in companion_deletes:
            folder = video / config.COMPANIONS_FOLDER / cid
            if folder.exists():
                trash_moves.append(folder)
        old_companions = {c.get("id"): c for c in snap.companions if isinstance(c, dict)}
        needs_stills = False
        for companion in new_companions:
            cid = companion["id"]
            old = old_companions.get(cid)
            rescues = facts.rescues(companion["ability"]["kind"])
            if old is None:
                needs_stills = True
                continue
            if not rescues and facts.rescues(old.get("ability", {}).get("kind")):
                folder = video / config.COMPANIONS_FOLDER / cid
                names = media.listing(folder)
                trash_moves += [folder / n for n in ("rescue.mp4", "rescue.mov", "rescue.jpg", "PH_rescue.mp4") if n in names]
                ph_deletes += [folder / "PH_rescue.jpg"] if "PH_rescue.jpg" in names else []
            elif rescues and not facts.rescues(old.get("ability", {}).get("kind")):
                needs_stills = True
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
            shot, pending, _ = self.derived(snap.companions, list(snap.stories.values()), snap.genres, facts)
            for rel, data in ((config.SHOTLIST, shot), (config.PENDING, pending)):
                if fsops.read_bytes(self.root / rel) != data:
                    fsops.atomic_write(self.root / rel, data)
                    written.append(rel)
            return {"written": written}

    def write_pending(self):
        facts = self.facts()
        snap = self.load()
        _, pending, _ = self.derived(snap.companions, list(snap.stories.values()), snap.genres, facts)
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
        report = validate.validate(snap.companions_file, stories, snap.genres, snap.catalog_ids, facts)
        index = {i: s.get("id") for i, s in enumerate(stories)}
        for item in report.errors:
            ok = False
            lines.append(f"ERROR {_name_path(item['path'], index)}: {item['message']}")
        for item in report.warnings:
            lines.append(f"WARN  {_name_path(item['path'], index)}: {item['message']}")
        lines.append(f"validation: {len(report.errors)} errors, {len(report.warnings)} warnings")
        shot, pending, rows = self.derived(snap.companions, stories, snap.genres, facts)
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
        for orphan in inventory.orphans:
            lines.append(f"WARN  {orphan}: no clip uses it")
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
