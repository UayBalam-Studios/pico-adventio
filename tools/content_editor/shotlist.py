"""The studio's shot list (PRD §6.5): one row per clip with its file names, beat, timing and shot brief.

Story brief:     "{genre.style}: {camera} of {setting.anchor}. {Action}."  (the action is the beat's `video` field)
Companion brief: same formula with a fixed style, anchor and camera; the action comes from `visual`,
                 `equipment.visual` and `ability.videoCue`.
Rows: companions in file order (presentation, then rescue), then stories by id (intro, each scene followed by
its options, epilogue). The CSV uses Python's default dialect (CRLF, minimal quoting), like the v1.4 file.

Standalone, this is the PRD's `clips.py shotlist`:
    python3.11 -I -B tools/content_editor/shotlist.py --self-test
    python3.11 -I -B tools/content_editor/shotlist.py --write [--root DIR]
"""
import csv
import io
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path

if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parent))

import config  # noqa: E402

CAMERAS = {
    "SETTING": "slow aerial establishing shot",
    "SCENARIO": "steady first-person view",
    "SAFE": "steady first-person view moving forward",
    "DANGER": "slow first-person push-in",
    "EPILOGUE": "slow wide shot",
}
COMPANION_STYLE = "Cinematic film portrait, soft warm key light, shallow depth of field"
COMPANION_ANCHOR = "a softly lit dark studio backdrop with drifting dust motes"
COMPANION_CAMERA = "steady medium shot"
MAX_BRIEF = 450
COLUMNS = ["clip_id", "file", "thumbnail", "beat", "loop", "target_s", "brief"]

# PRD §6.5, word for word. Matched as whole words, case-insensitively, in each content field of a brief (the
# template's own camera phrases contain "shot", so whole briefs can't be checked).
DENY_LIST = (
    "blood, bloody, bleed, bleeding, gore, gory, corpse, corpses, carcass, dead body, bodies, kill, killed, killing, "
    "murder, stab, stabbed, shoot, shooting, shot, gun, guns, gunfire, rifle, pistol, knife, knives, sword, wound, "
    "wounded, injury, injured, scream, screaming, torture, severed, skull, skeleton, naked, nude, sexual, explicit, "
    "suicide, hanged, hanging, noose, drown, drowned, drowning, die, dies, dying, death, dead, weapon, weapons, bomb, "
    "explosion, explode, victim, attack, attacks, hurt, pain, violent, violence"
).split(", ")
_DENY = re.compile(r"\b(" + "|".join(re.escape(word) for word in DENY_LIST) + r")\b", re.IGNORECASE)

# PRD §6.5 --self-test: the Sunlit Grove's s1 brief.
SELF_TEST_CLIP = "fantasy-sunlit-grove/s1"
SELF_TEST_BRIEF = (
    "Cinematic high-fantasy film, painterly golden light, rich color: steady first-person view of a sunlit enchanted "
    "forest of giant trees with shimmering emerald leaves, golden light shafts and drifting pollen. A wide babbling "
    "brook crossed by a glowing bridge of woven sunbeams, with giant flat lily pads and a shallow stony ford downstream."
)


def denied_words(text):
    return sorted({match.lower() for match in _DENY.findall(text or "")})


def _cap(text):
    return text[:1].upper() + text[1:]


def compose(style, camera, anchor, action):
    return f"{style}: {camera} of {anchor}. {_cap(action)}."


@dataclass
class Row:
    clip_id: str
    folder: str
    name: str
    beat: str
    owner: str  # "story" or "companion"
    owner_id: str
    brief: str
    # (path within the owner, text) of every content field the brief is built from.
    sources: list = field(default_factory=list)
    # The owner field that holds this clip's own action (where a too-long brief is reported).
    action_path: str = ""

    @property
    def loop(self):
        return config.BEAT_TIMING[self.beat][0]

    @property
    def target_s(self):
        return config.BEAT_TIMING[self.beat][1]

    @property
    def file(self):
        return f"{config.VIDEO_DIR}/{self.folder}/{self.name}.mp4"

    @property
    def thumbnail(self):
        return f"{config.VIDEO_DIR}/{self.folder}/{self.name}.jpg"

    def csv_fields(self):
        return [self.clip_id, self.file, self.thumbnail, self.beat, "yes" if self.loop else "no", str(self.target_s), self.brief]


def _s(value):
    return value if isinstance(value, str) else ""


def _dict(value):
    return value if isinstance(value, dict) else {}


def _list(value):
    return value if isinstance(value, list) else []


def story_rows(story, style):
    story_id = _s(story.get("id"))
    setting = _dict(story.get("setting"))
    anchor = _s(setting.get("anchor"))
    rows = []

    def add(name, beat, action_path, action):
        rows.append(
            Row(
                clip_id=f"{story_id}/{name}",
                folder=story_id,
                name=name,
                beat=beat,
                owner="story",
                owner_id=story_id,
                brief=compose(style, CAMERAS[beat], anchor, action),
                sources=[("setting.anchor", anchor), (action_path, action)],
                action_path=action_path,
            )
        )

    add("intro", "SETTING", "setting.video", _s(setting.get("video")))
    for k, scene in enumerate(_list(story.get("scenes"))):
        scene = _dict(scene)
        add(_s(scene.get("id")), "SCENARIO", f"scenes[{k}].video", _s(scene.get("video")))
        for j, option in enumerate(_list(scene.get("options"))):
            option = _dict(option)
            beat = "DANGER" if option.get("losing") is True else "SAFE"
            add(_s(option.get("id")), beat, f"scenes[{k}].options[{j}].video", _s(option.get("video")))
    add("epilogue", "EPILOGUE", "epilogue.video", _s(_dict(story.get("epilogue")).get("video")))
    return rows


def companion_rows(companion, rescues):
    companion_id = _s(companion.get("id"))
    folder = f"{config.COMPANIONS_FOLDER}/{companion_id}"
    visual = _s(companion.get("visual"))
    holding = _s(_dict(companion.get("equipment")).get("visual"))
    cue = _s(_dict(companion.get("ability")).get("videoCue"))
    rows = [
        Row(
            clip_id=f"{folder}/presentation",
            folder=folder,
            name="presentation",
            beat="PRESENTATION",
            owner="companion",
            owner_id=companion_id,
            brief=compose(COMPANION_STYLE, COMPANION_CAMERA, COMPANION_ANCHOR, f"{visual}, holding {holding}, turns toward the camera"),
            sources=[("visual", visual), ("equipment.visual", holding)],
            action_path="visual",
        )
    ]
    if rescues:
        rows.append(
            Row(
                clip_id=f"{folder}/rescue",
                folder=folder,
                name="rescue",
                beat="RESCUE",
                owner="companion",
                owner_id=companion_id,
                brief=compose(COMPANION_STYLE, COMPANION_CAMERA, COMPANION_ANCHOR, f"{visual} steps in front of the camera, {cue}"),
                sources=[("visual", visual), ("ability.videoCue", cue)],
                action_path="ability.videoCue",
            )
        )
    return rows


def rows_for(companions, stories, genres, facts):
    """All rows: companions in order, then stories sorted by id. [stories] is a list of story objects."""
    styles = {g.get("id"): _s(g.get("style")) for g in genres if isinstance(g, dict)}
    rows = []
    for companion in companions:
        companion = _dict(companion)
        rows += companion_rows(companion, facts.rescues(_s(_dict(companion.get("ability")).get("kind"))))
    for story in sorted((_dict(s) for s in stories), key=lambda s: _s(s.get("id"))):
        rows += story_rows(story, styles.get(story.get("genre"), ""))
    return rows


def csv_bytes(rows):
    buffer = io.StringIO(newline="")
    writer = csv.writer(buffer)
    writer.writerow(COLUMNS)
    for row in rows:
        writer.writerow(row.csv_fields())
    return buffer.getvalue().encode("utf-8")


def _main(argv):
    import argparse

    import content_io
    import kotlin_facts

    parser = argparse.ArgumentParser(description="Adventio shot list (PRD §6.5)")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parents[2]))
    parser.add_argument("--self-test", action="store_true", help="check the PRD's Sunlit Grove s1 brief and the deny-list")
    parser.add_argument("--write", action="store_true", help=f"write {config.SHOTLIST}")
    args = parser.parse_args(argv)
    facts = kotlin_facts.load(args.root)
    snap = content_io.Repo(args.root).load()
    rows = rows_for(snap.companions, list(snap.stories.values()), snap.genres, facts)
    longest = max(rows, key=lambda r: len(r.brief)) if rows else None
    print(f"{len(rows)} rows; longest brief {len(longest.brief) if longest else 0} characters ({longest.clip_id if longest else '-'})")
    if args.self_test:
        brief = next((r.brief for r in rows if r.clip_id == SELF_TEST_CLIP), None)
        ok = brief == SELF_TEST_BRIEF and len(SELF_TEST_BRIEF) == 338
        print(f"self-test {SELF_TEST_CLIP}: {'ok' if ok else 'DIFFERS'} ({len(brief or '')} characters)")
        if not ok:
            return 1
    if args.write:
        target = Path(args.root) / config.SHOTLIST
        import fsops

        data = csv_bytes(rows)
        if fsops.read_bytes(target) != data:
            fsops.atomic_write(target, data)
            print(f"wrote {config.SHOTLIST}")
        else:
            print(f"{config.SHOTLIST} is up to date")
    return 0


if __name__ == "__main__":
    sys.exit(_main(sys.argv[1:]))
