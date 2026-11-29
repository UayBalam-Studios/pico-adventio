"""The studio's shot list (PRD §6.5): one row per clip with its file names, beat, timing and shot brief.

Brief: "{genre.style}: {camera} of {setting.anchor}. {Action}."  (the action is the beat's `video` field)
Rows: stories by id (intro, a gate's offer and loss, a prelude, each scene followed by its options, a breach's offer and
loss after the options of the scene it follows, epilogue). Companions have no clips: their entrance and rescue clips
were descoped on 2026-10-19. The CSV uses Python's default dialect (CRLF, minimal quoting), like the v1.4 file.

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
    # A story's prelude (2026-11-25), between its intro and scene 1: framed like the intro.
    "PRELUDE": "slow aerial establishing shot",
    "SCENARIO": "steady first-person view",
    "SAFE": "steady first-person view moving forward",
    "DANGER": "slow first-person push-in",
    "EPILOGUE": "slow wide shot",
}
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
    owner: str  # "story"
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
    def min_s(self):
        """The shortest length that passes (BEAT_TIMING)."""
        return config.BEAT_TIMING[self.beat][1]

    @property
    def target_s(self):
        """The length the shot list asks for, and the longest that passes."""
        return config.BEAT_TIMING[self.beat][2]

    @property
    def length_range(self):
        return f"{self.min_s}-{self.target_s} s"

    def length_fits(self, duration):
        return self.min_s - config.DURATION_TOLERANCE_S <= duration <= self.target_s + config.DURATION_TOLERANCE_S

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
    # A story's gate (2026-11-25): its offer's clip plays while it waits, framed and timed like a scene's (SCENARIO),
    # and its loss plays like a losing pick's outcome, framed and timed as DANGER.
    if "gate" in story:
        g = _dict(story.get("gate"))
        add("gate-offer", "SCENARIO", "gate.offerVideo", _s(g.get("offerVideo")))
        add("gate", "DANGER", "gate.video", _s(g.get("video")))
    if "prelude" in story:
        add("prelude", "PRELUDE", "prelude.video", _s(_dict(story.get("prelude")).get("video")))
    # A story's breach (Hold the Gate, 2026-11-27): its offer's clip and its loss's, framed and timed as the gate's,
    # after the options of the scene it follows, where it plays; for a scene the story doesn't have (the checks report
    # it), before the epilogue, where ClipIds.story lists them.
    breach, after = [], ""
    if "breach" in story:
        b = _dict(story.get("breach"))
        breach = [
            ("breach-offer", "SCENARIO", "breach.offerVideo", _s(b.get("offerVideo"))),
            ("breach", "DANGER", "breach.video", _s(b.get("video"))),
        ]
        after = _s(b.get("after"))
    # A story's console game (The Last Word, 2026-11-29): its offer's clip and the cut's, framed and timed as a scene's, and
    # its win's as a safe choice's, after the options of the scene it follows.
    console, console_after = [], ""
    if "console" in story:
        c = _dict(story.get("console"))
        console = [
            ("console-offer", "SCENARIO", "console.offerVideo", _s(c.get("offerVideo"))),
            ("console-cut", "SCENARIO", "console.cutVideo", _s(c.get("cutVideo"))),
            ("console-win", "SAFE", "console.winVideo", _s(c.get("winVideo"))),
        ]
        console_after = _s(c.get("after"))
    for k, scene in enumerate(_list(story.get("scenes"))):
        scene = _dict(scene)
        add(_s(scene.get("id")), "SCENARIO", f"scenes[{k}].video", _s(scene.get("video")))
        for j, option in enumerate(_list(scene.get("options"))):
            option = _dict(option)
            beat = "DANGER" if option.get("losing") is True else "SAFE"
            add(_s(option.get("id")), beat, f"scenes[{k}].options[{j}].video", _s(option.get("video")))
        if after and scene.get("id") == after:
            for row in breach:
                add(*row)
            breach = []
        if console_after and scene.get("id") == console_after:
            for row in console:
                add(*row)
            console = []
    for row in breach + console:
        add(*row)
    add("epilogue", "EPILOGUE", "epilogue.video", _s(_dict(story.get("epilogue")).get("video")))
    return rows


def rows_for(stories, genres):
    """All rows: stories sorted by id. [stories] is a list of story objects."""
    styles = {g.get("id"): _s(g.get("style")) for g in genres if isinstance(g, dict)}
    rows = []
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

    parser = argparse.ArgumentParser(description="Adventio shot list (PRD §6.5)")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parents[2]))
    parser.add_argument("--self-test", action="store_true", help="check the PRD's Sunlit Grove s1 brief and the deny-list")
    parser.add_argument("--write", action="store_true", help=f"write {config.SHOTLIST}")
    args = parser.parse_args(argv)
    snap = content_io.Repo(args.root).load()
    rows = rows_for(list(snap.stories.values()), snap.genres)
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
