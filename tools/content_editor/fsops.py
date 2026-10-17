"""File operations that survive Windows: atomic writes, retries on locked files, trash moves and rollback."""
import os
import secrets
import shutil
import time
from datetime import datetime
from pathlib import Path

import config

# Temp files must never end in .json: the app and the tests load every *.json in a stories folder.
TEMP_MARK = ".editor-tmp-"


class FileLocked(Exception):
    """Another process holds the file; the message names it."""

    def __init__(self, path, cause):
        super().__init__(
            f"{path} is in use by another program (a media player, Explorer's preview, antivirus or a build). "
            f"Close it and try again. ({cause})"
        )
        self.path = path


def _retry(action, path):
    delay = config.LOCK_BACKOFF_S
    for attempt in range(config.LOCK_RETRIES + 1):
        try:
            return action()
        except PermissionError as e:
            if attempt == config.LOCK_RETRIES:
                raise FileLocked(path, e) from e
            time.sleep(delay)
            delay = min(delay * 2, config.LOCK_BACKOFF_MAX_S)


def replace(src, dst):
    """os.replace with retries while [dst] (or [src]) is locked."""
    _retry(lambda: os.replace(src, dst), dst)


def remove(path):
    """Deletes a file, retrying while it's locked; a missing file is fine."""

    def action():
        try:
            os.remove(path)
        except FileNotFoundError:
            pass

    _retry(action, path)


def temp_path(target):
    target = Path(target)
    return target.with_name(f".{target.name}{TEMP_MARK}{secrets.token_hex(4)}")


def write_temp(target, data):
    """Writes [data] to a new temp file beside [target] (same volume, so the later replace is atomic)."""
    target = Path(target)
    target.parent.mkdir(parents=True, exist_ok=True)
    tmp = temp_path(target)
    with open(tmp, "xb") as f:
        f.write(data)
        f.flush()
        os.fsync(f.fileno())
    return tmp


def atomic_write(target, data):
    tmp = write_temp(target, data)
    try:
        replace(tmp, target)
    except BaseException:
        Path(tmp).unlink(missing_ok=True)
        raise


def read_bytes(path):
    try:
        return Path(path).read_bytes()
    except FileNotFoundError:
        return None


class Transaction:
    """Writes files one by one and restores every earlier one if a later step fails."""

    def __init__(self):
        self._undo = []  # (path, previous bytes or None)

    def write(self, path, data):
        path = Path(path)
        previous = read_bytes(path)
        atomic_write(path, data)
        self._undo.append((path, previous))

    def delete(self, path):
        path = Path(path)
        previous = read_bytes(path)
        if previous is None:
            return
        remove(path)
        self._undo.append((path, previous))

    def rollback(self):
        """Puts back every touched file; returns the paths that couldn't be restored."""
        failed = []
        for path, previous in reversed(self._undo):
            try:
                if previous is None:
                    remove(path)
                else:
                    atomic_write(path, previous)
            except Exception:  # noqa: BLE001 - report every file that can't be restored
                failed.append(str(path))
        self._undo.clear()
        return failed


class Trash:
    """Moves replaced or deleted media into `.content-editor/trash/<time>-<label>/<path>`, where <path> is under the
    video folder for clips and under `app/src/main/assets` for art and prop models.

    Paths are kept short: Windows refuses paths over 260 characters, and repos can live deep in a profile folder.
    """

    def __init__(self, root):
        self.root = Path(root)
        self.base = self.root / config.WORK_DIR / config.TRASH_DIR
        self.video = (self.root / config.VIDEO_DIR).resolve()
        self.assets = (self.root / config.VIDEO_DIR).resolve().parent

    def new_batch(self, label):
        stamp = datetime.now().strftime("%y%m%d-%H%M%S")
        safe = "".join(c if c.isalnum() or c in "-_" else "-" for c in label)[:24]
        batch = self.base / f"{stamp}-{safe}-{secrets.token_hex(2)}"
        return batch

    def move(self, path, batch):
        """Moves a file or folder under [batch]; returns where it went."""
        path = Path(path)
        resolved = path.resolve()
        # Under the video folder: <story>/<file>; other assets: art/… or props/…; anything else from the root.
        base = next((b for b in (self.video, self.assets) if resolved.is_relative_to(b)), self.root.resolve())
        relative = resolved.relative_to(base)
        dest = batch / relative
        dest.parent.mkdir(parents=True, exist_ok=True)
        _retry(lambda: os.replace(path, dest), path)
        return dest

    def size(self):
        total = 0
        if self.base.is_dir():
            for dirpath, _, files in os.walk(self.base):
                for name in files:
                    try:
                        total += os.path.getsize(os.path.join(dirpath, name))
                    except OSError:
                        pass
        return total

    def empty(self):
        freed = self.size()
        if self.base.is_dir():
            shutil.rmtree(self.base)
        return freed


def remove_empty_tree(folder):
    """Deletes [folder] and its subfolders if they hold no files (what a failed trash move leaves behind)."""
    folder = Path(folder)
    if not folder.is_dir() or any(p.is_file() for p in folder.rglob("*")):
        return
    shutil.rmtree(folder, ignore_errors=True)


def clean_stray_temps(folder):
    """Removes temp files an interrupted run left behind in [folder] (not recursive)."""
    folder = Path(folder)
    if not folder.is_dir():
        return
    for entry in folder.iterdir():
        if entry.is_file() and TEMP_MARK in entry.name:
            try:
                entry.unlink()
            except OSError:
                pass
