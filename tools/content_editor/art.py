"""Companion portraits and genre images (`app/src/main/assets/art/`, PRD §6.10, D-21).

The app (ArtIndex) uses `art/companions/<companionId>.png` and `art/genres/<GENRE_ID>.png` when the names match
exactly, and its placeholder art otherwise. The images are square, at most config.ART_MAX_PX a side; the page
crops, shrinks and encodes them as PNG before they're uploaded.
"""
from pathlib import Path

import config
import media


def folder(root, kind):
    return Path(root) / config.ART_DIR / config.ART_KINDS[kind]


def file_name(art_id):
    return f"{art_id}.png"


def _names(path):
    try:
        return {p.name for p in path.iterdir() if p.is_file()}
    except OSError:
        return set()


def file_json(root, kind, art_id):
    path = folder(root, kind) / file_name(art_id)
    # By exact name: Windows would also stat `Aldric.png` for `aldric.png`, which the app can't find.
    if path.name not in _names(path.parent):
        return None
    try:
        stat = path.stat()
    except OSError:
        return None
    info = media.png_info(path)
    return {
        "name": path.name,
        "path": f"art/{config.ART_KINDS[kind]}/{path.name}",
        "size": stat.st_size,
        "version": str(stat.st_mtime_ns),
        "width": info[0] if info else None,
        "height": info[1] if info else None,
        "complete": bool(info and info[2]),
    }


def problems(item, kind):
    """Why the app would show this file wrongly, or not at all."""
    found = item["file"]
    if found is None:
        return []
    if found["width"] is None:
        return ["not a PNG: the app won't draw it"]
    out = []
    if not found["complete"]:
        out.append("the PNG is cut short")
    if found["width"] != found["height"]:
        out.append(f"{found['width']}x{found['height']} isn't square; the app crops it to the middle")
    if max(found["width"], found["height"]) > config.ART_MAX_PX[kind]:
        out.append(f"{max(found['width'], found['height'])} px; {config.ART_MAX_PX[kind]} px is the most the app uses")
    return out


def listing(root, companions, genres):
    """One slot per companion and genre, then stray or wrong-case files in the two art folders."""
    slots = []
    for kind, items in (("companion", companions), ("genre", genres)):
        for obj in items:
            if not isinstance(obj, dict) or not isinstance(obj.get("id"), str):
                continue
            item = {
                "kind": kind,
                "id": obj["id"],
                "label": obj.get("name") or obj.get("title") or obj["id"],
                "max": config.ART_MAX_PX[kind],
                "file": file_json(root, kind, obj["id"]),
            }
            item["problems"] = problems(item, kind)
            slots.append(item)
    strays, wrong = [], []
    for kind, items in (("companion", companions), ("genre", genres)):
        wanted = {file_name(o["id"]) for o in items if isinstance(o, dict) and isinstance(o.get("id"), str)}
        lowered = {n.lower() for n in wanted}
        base = f"{config.ART_DIR}/{config.ART_KINDS[kind]}"
        for name in sorted(_names(folder(root, kind)) - wanted):
            (wrong if name.lower() in lowered else strays).append(f"{base}/{name}")
    return {"slots": slots, "orphans": strays + wrong, "wrongCase": wrong}
