#!/usr/bin/env python3
"""Checks how a built APK packs its assets (CI builds, 2026-11-21).

Two packing mistakes break the app on the headset without failing the build:
- An asset the app reads in place is compressed instead of stored. The app plays clips through asset file
  descriptors, and PICO loads Spatial Editor bundles straight from the APK. `noCompress` in app/build.gradle.kts
  lists those extensions; `pico-cli app bundle verify` checks the bundles alone.
- A Git LFS pointer file is packed in place of its asset. A checkout without Git LFS does this, and the props
  then fail with ResourceLoadingException.

Stdlib only. Run from the repo root:
    python3.11 -I -B tools/ci/check_apk.py app/build/outputs/apk/debug/app-debug.apk --stored-from app/build.gradle.kts
    python3.11 -I -B tools/ci/check_apk.py --self-test
"""

import argparse
import io
import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

ASSETS = "assets/"
# PICO loads Spatial Editor bundles in place, so they are checked even when the build file doesn't list them.
ALWAYS_STORED = {"bundle"}
LFS_POINTER = b"version https://git-lfs.github.com/spec/v1"
# A pointer file is about 130 bytes; only assets up to this size are read to look for one.
POINTER_MAX_BYTES = 1024
NO_COMPRESS = re.compile(r"noCompress\s*\+=\s*listOf\(([^)]*)\)")


def stored_extensions(gradle_file):
    """The extensions that `noCompress += listOf(...)` names in a Gradle Kotlin build file, plus `bundle`."""
    text = Path(gradle_file).read_text(encoding="utf-8")
    found = set()
    for match in NO_COMPRESS.finditer(text):
        found.update(ext.lower().lstrip(".") for ext in re.findall(r'"([^"]+)"', match.group(1)))
    if not found:
        raise ValueError(f"{gradle_file}: found no `noCompress += listOf(...)`")
    return found | ALWAYS_STORED


def extension(name):
    base = name.rsplit("/", 1)[-1]
    return base.rsplit(".", 1)[-1].lower() if "." in base else ""


def check(apk, stored):
    """Problems with how `apk` (a path or a file object) packs its assets, and the counts for the summary."""
    problems = []
    counts = {"assets": 0, "checked": 0, "compressed": 0, "pointers": 0}
    with zipfile.ZipFile(apk) as z:
        for info in z.infolist():
            name = info.filename
            if not name.startswith(ASSETS) or name.endswith("/"):
                continue
            counts["assets"] += 1
            if extension(name) in stored:
                counts["checked"] += 1
                if info.compress_type != zipfile.ZIP_STORED:
                    counts["compressed"] += 1
                    problems.append(f"{name} is compressed (zip method {info.compress_type}); its extension is in noCompress, so it must be stored")
            if info.file_size <= POINTER_MAX_BYTES and z.read(info).startswith(LFS_POINTER):
                counts["pointers"] += 1
                problems.append(f"{name} is a Git LFS pointer, not the asset; check the repo out with Git LFS")
    return problems, counts


def report(problems):
    """Prints the problems; inside GitHub Actions each one also becomes an error annotation."""
    annotate = os.environ.get("GITHUB_ACTIONS") == "true"
    for p in problems:
        print(f"::error title=APK packaging::{p}" if annotate else f"FAIL {p}")


def self_test():
    problems = []

    # The build file's noCompress list, plus bundle.
    with tempfile.TemporaryDirectory() as tmp:
        gradle = Path(tmp) / "build.gradle.kts"
        gradle.write_text('androidResources {\n    noCompress += listOf("mp4", ".JPG", "glb")\n}\n', encoding="utf-8")
        if stored_extensions(gradle) != {"mp4", "jpg", "glb", "bundle"}:
            problems.append(f"parsed {sorted(stored_extensions(gradle))}")
        gradle.write_text("android {}\n", encoding="utf-8")
        try:
            stored_extensions(gradle)
            problems.append("a build file without noCompress was accepted")
        except ValueError:
            pass

    # A small APK: what passes, what fails, and what is ignored.
    pointer = LFS_POINTER + b"\noid sha256:" + b"0" * 64 + b"\nsize 1234\n"
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("assets/fireflies.bundle", b"bundle" * 100, zipfile.ZIP_STORED)        # ok
        z.writestr("assets/a9_display.bundle", b"bundle" * 100, zipfile.ZIP_DEFLATED)     # compressed
        z.writestr("assets/video/s1.mp4", b"\0" * 4096, zipfile.ZIP_STORED)               # ok
        z.writestr("assets/props/tree.glb", pointer, zipfile.ZIP_STORED)                  # pointer
        z.writestr("assets/content/story.json", b'{"id": "x"}' * 50, zipfile.ZIP_DEFLATED)  # not in noCompress
        z.writestr("assets/notes.txt", b"short text", zipfile.ZIP_DEFLATED)               # small, not a pointer
        z.writestr("assets/video/", b"", zipfile.ZIP_STORED)                              # a directory entry
        z.writestr("res/raw/other.bundle", b"x" * 100, zipfile.ZIP_DEFLATED)              # outside assets/
    found, counts = check(io.BytesIO(buf.getvalue()), {"mp4", "glb", "bundle"})
    if counts != {"assets": 6, "checked": 4, "compressed": 1, "pointers": 1}:
        problems.append(f"counts {counts}")
    if len(found) != 2 or "a9_display.bundle" not in found[0] or "tree.glb" not in found[1]:
        problems.append(f"problems {found}")

    for p in problems:
        print("FAIL", p)
    print("self-test", "ok" if not problems else f"failed ({len(problems)})")
    return 0 if not problems else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("apk", nargs="?", type=Path)
    parser.add_argument("--stored-from", type=Path, metavar="BUILD_FILE",
                        help="read the stored extensions from this build file's noCompress (default: bundle only)")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    if args.apk is None:
        parser.error("give the APK to check, or --self-test")
    stored = stored_extensions(args.stored_from) if args.stored_from else set(ALWAYS_STORED)
    problems, counts = check(args.apk, stored)
    print(f"{args.apk}: {args.apk.stat().st_size / 1e6:.1f} MB, {counts['assets']} assets")
    print(f"stored extensions: {', '.join(sorted(stored))}")
    print(f"checked {counts['checked']}: {counts['compressed']} compressed, {counts['pointers']} LFS pointers")
    report(problems)
    print("ok" if not problems else f"failed ({len(problems)})")
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main())
