"""Adventio's clip tool (PRD §6.5, TECH-06), standard library only.

    python3.11 -I -B tools/clips.py shotlist [--self-test] [--write] [--root DIR]
    python3.11 -I -B tools/clips.py check [--story ID ...] [--all] [--report PATH] [--require-final] [--strict]
                                          [--root DIR]

`shotlist` is tools/content_editor/shotlist.py. `check` reads the clips through the content editor's own modules
(the shot-list rows, the media inventory with the app's file-name rules, the MP4 box reader and the JPEG size
reader), so the editor and this report never disagree. It prints one row per clip in scope, then the problems and
the totals, and exits 1 when a clip has
- no video and no thumbnail, or a video without a thumbnail;
- a video that can't be read (a Git LFS pointer, no moov box), is fragmented, or isn't H.264;
- a thumbnail that isn't a complete 640x360 JPEG;
- a file whose letter case the app won't match;
- a voice track (2026-10-27, `voice/<story>/<clip name>.mp3`) that isn't a readable MP3.
A clip with only its labeled still passes unless --require-final is given: the stills stand in until the final
clips arrive (the human's decision, 2026-10-16). Durations against the shot list, bitrates and the 150 MB total
(PERF-08) are warnings, because the final clips are 2K and the studio's (2026-10-13); --strict makes them
failures. There's no pixel-format or loudness check without ffmpeg, and clip audio is never played.

Not here (2026-10-16): `placeholders` (clips without video keep their labeled stills) and `probe` (Phase 1's
probe clips are committed).
"""
import argparse
import os
import sys
from datetime import datetime
from pathlib import Path

EDITOR = Path(__file__).resolve().parent / "content_editor"
if str(EDITOR) not in sys.path:
    sys.path.insert(0, str(EDITOR))

import config  # noqa: E402
import content_io  # noqa: E402
import media  # noqa: E402
import mp3probe  # noqa: E402
import mp4probe  # noqa: E402
import shotlist  # noqa: E402

REPO = Path(__file__).resolve().parents[1]
COLUMNS = ("clip", "state", "video", "codec", "frame", "fps", "length", "Mbps", "notes", "thumbnail", "voice")
ERROR, WARN = "ERROR", "WARN "


class Report:
    def __init__(self):
        self.rows = []
        self.problems = []  # (level, where, message)

    def add(self, level, where, message):
        self.problems.append((level, where, message))

    @property
    def errors(self):
        return sum(1 for level, _, _ in self.problems if level == ERROR)

    @property
    def warnings(self):
        return sum(1 for level, _, _ in self.problems if level == WARN)


def check_clip(report, clip, folder, strict, require_final, voice_folder):
    """One table row for [clip], its problems into [report]; returns the bytes its video and thumbnail take."""
    row = clip.row
    where = row.clip_id
    soft = ERROR if strict else WARN
    cells = dict.fromkeys(COLUMNS, "-")
    cells.update(clip=row.clip_id, state=clip.status, length=f"- / {row.length_range}")
    size = 0
    if clip.status == "missing":
        report.add(ERROR, where, "no video and no thumbnail: the screen stays empty")
    elif clip.status == "no-thumbnail":
        report.add(ERROR, where, "a video without a thumbnail: nothing covers the screen until the video starts")
    elif clip.status == "still" and require_final:
        report.add(ERROR, where, "no final video yet (--require-final)")
    if clip.video:
        probe = mp4probe.probe(folder / clip.video)
        size += probe["size"]
        cells["video"] = clip.video
        notes = []
        if probe["lfsPointer"] or probe["error"]:
            report.add(ERROR, f"{where} ({clip.video})", probe["error"])
        else:
            video = probe["video"] or {}
            codec = video.get("codecName")
            cells["codec"] = " ".join(x for x in (codec, video.get("profile")) if x) or "-"
            width, height = video.get("width"), video.get("height")
            if width and height:
                cells["frame"] = f"{width}x{height}"
                if abs(width / height - 16 / 9) > config.ASPECT_TOLERANCE:
                    report.add(WARN, f"{where} ({clip.video})", f"{width}x{height} isn't 16:9; the screen is")
            if video.get("fps"):
                cells["fps"] = f"{video['fps']:g}"
            if codec != "H.264":
                report.add(ERROR, f"{where} ({clip.video})", f"{codec} video: the app plays H.264 only")
            if probe["fragmented"]:
                notes.append("fragmented")
                report.add(
                    ERROR,
                    f"{where} ({clip.video})",
                    "fragmented MP4: the app can't see its first frame, so the thumbnail stays up; remux it with "
                    "`ffmpeg -i in.mp4 -map 0 -c copy -movflags +faststart out.mp4`",
                )
            duration = probe["durationS"]
            if duration:
                cells["length"] = f"{duration:.1f} / {row.length_range}"
                if not row.length_fits(duration):
                    report.add(soft, f"{where} ({clip.video})", f"{duration:.1f} s; the shot list allows {row.length_range}")
                mbps = probe["size"] * 8 / duration / 1e6
                cells["Mbps"] = f"{mbps:.1f}"
                if mbps > config.MAX_CLIP_MBPS:
                    report.add(soft, f"{where} ({clip.video})", f"{mbps:.1f} Mbps, over PERF-08's {config.MAX_CLIP_MBPS:g}")
            if probe["faststart"] is False:
                notes.append("index-at-end")
            if probe["audio"]:
                notes.append("audio")
        cells["notes"] = ",".join(notes) or "-"
    if clip.thumbnail:
        path = folder / clip.thumbnail
        size += path.stat().st_size
        cells["thumbnail"] = clip.thumbnail
        info = media.jpeg_info(path)
        if info is None:
            with open(path, "rb") as f:
                pointer = f.read(len(mp4probe.LFS_POINTER)) == mp4probe.LFS_POINTER
            report.add(ERROR, f"{where} ({clip.thumbnail})", "a Git LFS pointer, not the image (run `git lfs pull`)" if pointer else "not a JPEG")
        else:
            width, height, complete = info
            cells["thumbnail"] += f" {width}x{height}"
            if (width, height) != (config.THUMB_WIDTH, config.THUMB_HEIGHT):
                report.add(ERROR, f"{where} ({clip.thumbnail})", f"{width}x{height}; thumbnails are {config.THUMB_WIDTH}x{config.THUMB_HEIGHT}")
            if not complete:
                report.add(ERROR, f"{where} ({clip.thumbnail})", "the JPEG is cut short")
    for name in clip.shadowed:
        report.add(WARN, where, f"{name} is ignored because {clip.video} wins")
    for name in clip.wrong_case:
        report.add(ERROR, where, f"{name} has the wrong letter case; the app won't find it")
    for name in clip.voice_wrong_case:
        report.add(ERROR, where, f"voice {name} has the wrong letter case; the app won't find it")
    if clip.voice:
        probe = mp3probe.probe(voice_folder / clip.voice)
        warnings, _ = media.voice_notes(probe, row)
        for warning in warnings:
            report.add(ERROR, f"{where} (voice {clip.voice})", warning)
        if probe.get("durationS") is not None:
            cells["voice"] = f"{probe['durationS']:.1f} s"
    report.rows.append(cells)
    return size


def tree_bytes(path):
    total = 0
    for folder, _, files in os.walk(path):
        for name in files:
            try:
                total += os.stat(os.path.join(folder, name)).st_size
            except OSError:
                pass
    return total


def table(rows):
    widths = {c: max([len(c)] + [len(r[c]) for r in rows]) for c in COLUMNS}
    line = lambda cells: "  ".join(cells[c].ljust(widths[c]) for c in COLUMNS).rstrip()  # noqa: E731
    return [line({c: c for c in COLUMNS})] + [line(r) for r in rows]


def megabytes(n):
    return f"{n / 1e6:.1f} MB"


def check(args):
    """(exit code, report lines)."""
    root = Path(args.root)
    snap = content_io.Repo(root).load()
    unknown = sorted(set(args.story) - set(snap.stories))
    if unknown:
        return 2, [f"ERROR unknown story id: {', '.join(unknown)} (stories: {', '.join(sorted(snap.stories))})"]
    everything = args.all or not args.story
    stories = set(args.story)

    def in_scope(row):
        return everything or row.owner_id in stories

    report = Report()
    for error in snap.errors:
        report.add(ERROR, "content", error)
    rows = shotlist.rows_for(list(snap.stories.values()), snap.genres)
    inventory = media.inventory(root, rows)
    clips = [c for c in inventory.clips if in_scope(c.row)]
    scope_bytes = sum(
        check_clip(report, c, media.video_root(root) / c.row.folder, args.strict, args.require_final, media.voice_root(root) / c.row.folder) for c in clips
    )
    folders = {c.row.folder for c in clips}
    for orphan in inventory.orphans:
        base = config.VOICE_DIR if orphan.startswith(config.VOICE_DIR + "/") else config.VIDEO_DIR
        inside = orphan[len(base) + 1 :].rsplit("/", 1)[0] in folders
        if everything or inside:
            report.add(WARN, orphan, "no clip uses it")
    video_bytes = tree_bytes(media.video_root(root))
    if video_bytes > config.VIDEO_BUDGET_BYTES:
        report.add(ERROR if args.strict else WARN, config.VIDEO_DIR, f"{megabytes(video_bytes)}, over PERF-08's {megabytes(config.VIDEO_BUDGET_BYTES)}")

    states = {}
    for clip in clips:
        states[clip.status] = states.get(clip.status, 0) + 1
    scope = "all clips" if everything else ", ".join(f"--story {s}" for s in sorted(stories))
    lines = [f"clips.py check: {scope}" + (", --require-final" if args.require_final else "") + (", --strict" if args.strict else ""), ""]
    lines += table(report.rows)
    lines += ["", "problems:" if report.problems else "problems: none"]
    lines += [f"{level} {where}: {message}" for level, where, message in report.problems]
    lines += [
        "",
        f"{len(clips)} clips: " + ", ".join(f"{states.get(s, 0)} {s}" for s in ("final", "placeholder-video", "still", "no-thumbnail", "missing")),
        f"in scope: {megabytes(scope_bytes)} of video and thumbnails; {config.VIDEO_DIR}: {megabytes(video_bytes)} "
        f"of PERF-08's {megabytes(config.VIDEO_BUDGET_BYTES)}",
        f"voices: {sum(1 for c in clips if c.voice)} of {len(clips)} beats; {config.VOICE_DIR}: {megabytes(tree_bytes(media.voice_root(root)))}",
        f"check {'FAILED' if report.errors else 'passed'} ({report.errors} errors, {report.warnings} warnings)",
    ]
    return (1 if report.errors else 0), lines


def main(argv):
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if argv[:1] == ["shotlist"]:
        return shotlist._main(argv[1:])
    parser = argparse.ArgumentParser(prog="clips.py", description="Adventio clips (PRD §6.5)")
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("shotlist", help="the shot list (tools/content_editor/shotlist.py; its own options)")
    c = sub.add_parser("check", help="check the clips on disk against the shot list")
    c.add_argument("--root", default=str(REPO), help="repo root (default: this checkout)")
    c.add_argument("--story", action="append", default=[], metavar="ID", help="a story's clips (repeatable)")
    c.add_argument("--all", action="store_true", help="every clip (the default when no scope is given)")
    c.add_argument("--report", metavar="PATH", help="also write the report to PATH")
    c.add_argument("--require-final", action="store_true", help="fail clips that only have their labeled still")
    c.add_argument("--strict", action="store_true", help="fail lengths, bitrates and the total size too (PERF-08)")
    args = parser.parse_args(argv)
    code, lines = check(args)
    text = "\n".join(lines) + "\n"
    print(text, end="")
    if args.report:
        target = Path(args.report)
        target.parent.mkdir(parents=True, exist_ok=True)
        stamp = datetime.now().strftime("%Y-%m-%d %H:%M")
        target.write_bytes(f"# python3.11 -I -B tools/clips.py {' '.join(argv)}  ({stamp})\n\n{text}".encode("utf-8"))
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
