"""Content rules: the app's ContentValidator (FR-21), plus the editor's stricter rules and the shot-brief checks.

Anything the editor accepts must also pass the app. The extra rules only ever reject more: text can't be
empty or contain line breaks, scene ids must be exactly s1..s3, ids are slugs. Option ids are 2 or 3 of sN-a..sN-c in
letter order, and a scene has a safe and a losing card, as in the app (2026-10-20). Only the kind that rescues (GUARD
since 2026-11-28) has a rescue line; a stray `failLine` (GAMBLE's, gone with its 50/50 rescue) isn't checked, as the
app ignores it and Save drops it. A malformed companions file stops the whole app from loading content, so types are checked first.
`realFiles_pass` in `:core:test` remains the final word.

Errors and warnings carry index paths into the posted arrays, e.g. `stories[2].scenes[0].options[1].video`.
"""
import math
import re
from collections import Counter

import config
import shotlist

_ID = re.compile(config.ID_PATTERN)
_CONTROL = re.compile(r"[\x00-\x1f\x7f]")


class Report:
    def __init__(self):
        self.errors = []
        self.warnings = []
        self.briefs = {}  # field path -> the full brief it produces (live previews)

    def error(self, path, message):
        self.errors.append({"path": path, "message": message})

    def warn(self, path, message):
        self.warnings.append({"path": path, "message": message})

    def to_json(self):
        return {"errors": self.errors, "warnings": self.warnings, "briefs": self.briefs}


# The game a story's gate plays (MinigameKind.GATE, 2026-11-25): never a scene's.
GATE_KIND = "GATE"
# The game a story's breach plays between two scenes (MinigameKind.BREACH, Hold the Gate, 2026-11-27): never a scene's.
BREACH_KIND = "BREACH"
# The game a story's console plays after a scene (MinigameKind.STOPWORD, The Last Word, 2026-11-29): never a scene's.
CONSOLE_KIND = "STOPWORD"


def _is_number(value):
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def _text(report, path, value, limit=None, required=True):
    if not isinstance(value, str):
        report.error(path, "is missing" if value is None else "must be text")
        return
    if required and not value.strip():
        report.error(path, "can't be empty")
    if _CONTROL.search(value):
        report.error(path, "contains a line break or another control character")
    if value != value.strip():
        report.warn(path, "starts or ends with a space")
    if limit is not None and len(value) > limit:
        report.error(path, f"{len(value)} characters, at most {limit}")


def _object(report, path, value):
    if not isinstance(value, dict):
        report.error(path, "is missing" if value is None else "must be an object")
        return {}
    return value


def check_id(report, path, value, what):
    if not isinstance(value, str) or not value:
        report.error(path, f"the {what} id is missing")
        return
    if not _ID.match(value):
        report.error(path, f"the {what} id must be lowercase letters, digits and single hyphens (like `{what}-name`)")
    if not config.ID_MIN_LENGTH <= len(value) <= config.ID_MAX_LENGTH:
        report.error(path, f"the {what} id must be {config.ID_MIN_LENGTH}-{config.ID_MAX_LENGTH} characters")
    if value in config.RESERVED_IDS:
        report.error(path, f"`{value}` is reserved (a media folder or a Windows device name)")


def _duplicates(values):
    return {value for value, count in Counter(values).items() if count > 1}


def validate_companions(report, companions_file, facts):
    file = _object(report, "companionsFile", companions_file)
    companions = file.get("companions")
    if not isinstance(companions, list):
        report.error("companions", "the companions list is missing")
        return []
    if not companions:
        report.error("companions", "at least one companion is needed")
    limits = facts.companion_limits
    for i, companion in enumerate(companions):
        base = f"companions[{i}]"
        c = _object(report, base, companion)
        check_id(report, f"{base}.id", c.get("id"), "companion")
        for key in ("name", "title", "backstory", "presentation"):
            _text(report, f"{base}.{key}", c.get(key), limits[key])
        personality = _object(report, f"{base}.personality", c.get("personality"))
        for key in ("tag", "line"):
            _text(report, f"{base}.personality.{key}", personality.get(key), limits[f"personality.{key}"])
        equipment = _object(report, f"{base}.equipment", c.get("equipment"))
        _text(report, f"{base}.equipment.name", equipment.get("name"), limits["equipment.name"])
        ability = _object(report, f"{base}.ability", c.get("ability"))
        kind = ability.get("kind")
        _text(report, f"{base}.ability.name", ability.get("name"), limits["ability.name"])
        if kind not in facts.kinds:
            report.error(f"{base}.ability.kind", f"must be one of {', '.join(facts.kinds)}")
        elif not facts.rescues(kind):
            if "rescueLine" in ability:
                report.error(f"{base}.ability.rescueLine", f"{kind} has no rescueLine; leave it out")
        else:
            _text(report, f"{base}.ability.rescueLine", ability.get("rescueLine"), limits["ability.rescueLine"])
    for key, what in (("id", "id"), ("name", "name")):
        values = [c.get(key) for c in companions if isinstance(c, dict) and isinstance(c.get(key), str)]
        for dup in _duplicates(values):
            index = max(i for i, c in enumerate(companions) if isinstance(c, dict) and c.get(key) == dup)
            report.error(f"companions[{index}].{key}", f"another companion has the same {what}: {dup}")
    names = [
        c["ability"].get("name")
        for c in companions
        if isinstance(c, dict) and isinstance(c.get("ability"), dict) and isinstance(c["ability"].get("name"), str)
    ]
    for dup in _duplicates(names):
        index = max(
            i for i, c in enumerate(companions) if isinstance(c, dict) and isinstance(c.get("ability"), dict) and c["ability"].get("name") == dup
        )
        report.error(f"companions[{index}].ability.name", f"another companion's ability has the same name: {dup}")
    if len(companions) > config.SOFT_MAX_COMPANIONS:
        report.warn(
            "companions",
            f"{len(companions)} companions: the lobby stacks them in one column, so past {config.SOFT_MAX_COMPANIONS} "
            "the tiles get cramped; check the Companion screen",
        )
    return companions


def _hidden_flag(report, path, value):
    """`hidden` (2026-11-27), on a story or a genre: the app's decoder takes only true or false."""
    if value is not None and not isinstance(value, bool):
        report.error(path, "must be true or false")


def validate_story(report, index, story, genre_ids, catalog_ids, facts, music_ids=None):
    base = f"stories[{index}]"
    s = _object(report, base, story)
    limits = facts.story_limits
    check_id(report, f"{base}.id", s.get("id"), "story")
    genre = s.get("genre")
    if genre not in genre_ids:
        report.error(f"{base}.genre", f"must be one of {', '.join(sorted(genre_ids))}")
    elif isinstance(s.get("id"), str) and not s["id"].startswith(genre.lower() + "-"):
        report.warn(f"{base}.id", f"story ids usually start with the genre (`{genre.lower()}-`)")
    # The story's own difficulty (2026-10-20); a file without one is the app's default.
    if s.get("difficulty", facts.default_difficulty) not in facts.difficulties:
        report.error(f"{base}.difficulty", f"must be one of {', '.join(facts.difficulties)}")
    _hidden_flag(report, f"{base}.hidden", s.get("hidden"))
    for key in ("title", "logline"):
        _text(report, f"{base}.{key}", s.get(key), limits[key])
    setting = _object(report, f"{base}.setting", s.get("setting"))
    for key in ("intro", "anchor", "video", "audio"):
        _text(report, f"{base}.setting.{key}", setting.get(key), limits.get(f"setting.{key}"))

    validate_props(report, base, s.get("props", []), catalog_ids, facts, facts.max_story_props)
    validate_room_spots(report, base, s.get("props", []), facts)
    validate_swing_during(report, base, s.get("swingDuring", []), facts, has_prelude="prelude" in s)
    validate_music(report, base, s.get("music"), facts, music_ids)
    validate_music(report, base, s.get("openingMusic"), facts, music_ids, key="openingMusic")
    validate_creature(report, base, s.get("creature"), s.get("scenes"), has_prelude="prelude" in s, facts=facts)
    validate_minigames(report, base, s.get("scenes"), s.get("creature"), facts)

    scenes = s.get("scenes")
    if not isinstance(scenes, list):
        report.error(f"{base}.scenes", "the scenes are missing")
        scenes = []
    scene_ids = [sc.get("id") if isinstance(sc, dict) else None for sc in scenes]
    if scene_ids != facts.scene_ids:
        report.error(f"{base}.scenes", f"the scenes must be {', '.join(facts.scene_ids)} in that order")
    for k, scene in enumerate(scenes):
        spath = f"{base}.scenes[{k}]"
        sc = _object(report, spath, scene)
        for key in ("situation", "video", "hint"):
            _text(report, f"{spath}.{key}", sc.get(key), limits[f"scene.{key}"])
        options = sc.get("options")
        if not isinstance(options, list):
            report.error(f"{spath}.options", "the options are missing")
            continue
        scene_id = sc.get("id") if isinstance(sc.get("id"), str) else f"s{k + 1}"
        if not facts.min_options <= len(options) <= facts.max_options:
            report.error(f"{spath}.options", f"a scene has {facts.min_options} to {facts.max_options} choices, not {len(options)}")
        allowed = facts.option_ids(scene_id)
        ids = [o.get("id") if isinstance(o, dict) else None for o in options]
        if any(i not in allowed for i in ids) or ids != sorted(set(ids), key=allowed.index):
            report.error(f"{spath}.options", f"the choices must be {', '.join(allowed)} (any {facts.min_options} or more), in that order")
        losing = safe = 0
        for j, option in enumerate(options):
            opath = f"{spath}.options[{j}]"
            o = _object(report, opath, option)
            for key in ("text", "outcome", "video"):
                _text(report, f"{opath}.{key}", o.get(key), limits[f"option.{key}"])
            if not isinstance(o.get("losing"), bool):
                report.error(f"{opath}.losing", "must be true or false")
            elif o["losing"]:
                losing += 1
            else:
                safe += 1
        if options and (losing == 0 or safe == 0) and losing + safe == len(options):
            report.error(f"{spath}.options", f"every scene needs a safe card and a losing card ({losing} of {len(options)} lose)")
    # A story's gate (2026-11-25): optional; its opening mini-game, before the prelude.
    if "gate" in s:
        validate_gate(report, base, s.get("gate"), facts)
    # A story's prelude (2026-11-25): optional; its text has no limit, like the introduction's.
    if "prelude" in s:
        prelude = _object(report, f"{base}.prelude", s.get("prelude"))
        for key in ("text", "video"):
            _text(report, f"{base}.prelude.{key}", prelude.get(key), limits.get(f"prelude.{key}"))
    # A story's breach (Hold the Gate, 2026-11-27): optional; its mini-game after one of its scenes.
    if "breach" in s:
        validate_breach(report, base, s.get("breach"), scenes, facts)
    # A story's console game (The Last Word, 2026-11-29): optional; its mini-game after one of its scenes.
    if "console" in s:
        validate_console(report, base, s.get("console"), s, facts)
    epilogue = _object(report, f"{base}.epilogue", s.get("epilogue"))
    for key in ("text", "video"):
        _text(report, f"{base}.epilogue.{key}", epilogue.get(key), limits[f"epilogue.{key}"])


def validate_gate(report, base, gate, facts):
    """A story's gate (2026-11-25; the app's ContentValidator.gate): the GATE game, with the console's offer and its own
    clip's shot brief, its loss's outcome and that clip's shot brief, none of them blank (a story without a gate leaves
    the key out)."""
    path = f"{base}.gate"
    g = _object(report, path, gate)
    if g.get("kind") != GATE_KIND:
        report.error(f"{path}.kind", f"a story's opening game is the {GATE_KIND}")
    for key in ("offer", "offerVideo", "outcome", "video"):
        _text(report, f"{path}.{key}", g.get(key), facts.story_limits.get(f"gate.{key}"))


def validate_breach(report, base, breach, scenes, facts):
    """A story's breach (Hold the Gate, 2026-11-27; the app's ContentValidator.breach): the BREACH game after one of the
    story's [scenes], with the console's offer and its own clip's shot brief, its loss's outcome and that clip's shot
    brief, none of them blank (a story without a breach leaves the key out)."""
    path = f"{base}.breach"
    b = _object(report, path, breach)
    if b.get("kind") != BREACH_KIND:
        report.error(f"{path}.kind", f"a story's game between two scenes is the {BREACH_KIND}")
    scene_ids = [sc.get("id") for sc in scenes if isinstance(sc, dict)] if isinstance(scenes, list) else []
    if b.get("after") not in scene_ids:
        report.error(f"{path}.after", f"must be one of the story's scenes: {', '.join(str(i) for i in scene_ids)}")
    for key in ("offer", "offerVideo", "outcome", "video"):
        _text(report, f"{path}.{key}", b.get(key), facts.story_limits.get(f"breach.{key}"))


def validate_console(report, base, console, story, facts):
    """A story's console game (The Last Word, 2026-11-29; the app's ContentValidator.console): the STOPWORD game after one of
    the story's scenes (not its breach's, nor one played as a mini-game), with its offer, its cut and its win, each with its
    clip's shot brief and none of them blank, and a losing option of that scene for its loss."""
    path = f"{base}.console"
    c = _object(report, path, console)
    if c.get("kind") != CONSOLE_KIND:
        report.error(f"{path}.kind", f"a story's console game is the {CONSOLE_KIND}")
    scenes = [sc for sc in story.get("scenes") or [] if isinstance(sc, dict)] if isinstance(story.get("scenes"), list) else []
    scene = next((sc for sc in scenes if sc.get("id") == c.get("after")), None)
    if scene is None:
        report.error(f"{path}.after", f"must be one of the story's scenes: {', '.join(str(sc.get('id')) for sc in scenes)}")
    else:
        breach = story.get("breach")
        if isinstance(breach, dict) and breach.get("after") == c.get("after"):
            report.error(f"{path}.after", f"{c.get('after')} already leads to the story's breach")
        if "minigame" in scene:
            report.error(f"{path}.after", f"{c.get('after')} is played as a mini-game, and the console follows a scene's cards")
        options = {o["id"]: bool(o.get("losing")) for o in scene.get("options", []) if isinstance(o, dict) and isinstance(o.get("id"), str)}
        if c.get("lose") not in options:
            report.error(f"{path}.lose", f"must be one of {scene.get('id')}'s options ({', '.join(options)})")
        elif not options[c["lose"]]:
            report.error(f"{path}.lose", f"{c['lose']} is a safe option, expected a losing one")
    for key in ("offer", "offerVideo", "cut", "cutVideo", "win", "winVideo"):
        _text(report, f"{path}.{key}", c.get(key), facts.story_limits.get(f"console.{key}"))


def validate_briefs(report, stories, genres):
    """PRD §6.5: each brief at most 450 characters, and no deny-list word in any field a brief is built from."""
    story_index = {}
    for i, story in enumerate(stories):
        if isinstance(story, dict) and isinstance(story.get("id"), str):
            story_index.setdefault(story["id"], i)
    reported = set()
    for row in shotlist.rows_for(stories, genres):
        owner = f"stories[{story_index.get(row.owner_id, 0)}]"
        action = f"{owner}.{row.action_path}"
        report.briefs.setdefault(action, row.brief)
        if row.name == "intro":
            report.briefs.setdefault(f"{owner}.setting.anchor", row.brief)
        if len(row.brief) > shotlist.MAX_BRIEF:
            report.error(action, f"the {row.clip_id} shot brief would be {len(row.brief)} characters, at most {shotlist.MAX_BRIEF}")
        for source, text in row.sources:
            path = f"{owner}.{source}"
            words = shotlist.denied_words(text)
            if words and path not in reported:
                reported.add(path)
                report.error(path, f"shot briefs can't use {', '.join(words)} (PRD §6.5 deny-list)")


def validate_props(report, base, props, catalog_ids, facts, limit):
    """A story's or the lobby's props (the app's ContentValidator.props): at most [limit], catalog assets, a slot (when
    given) that's known and used once, numeric yaw. Whether a prop needs a slot is the caller's rule: a story's prop
    without one stands only in the room (2026-10-28), a lobby prop needs one."""
    if not isinstance(props, list):
        report.error(f"{base}.props", "must be a list")
        props = []
    if len(props) > limit:
        report.error(f"{base}.props", f"{len(props)} props, at most {limit}")
    slots = []
    for j, prop in enumerate(props):
        path = f"{base}.props[{j}]"
        p = _object(report, path, prop)
        if p.get("asset") not in catalog_ids:
            report.error(f"{path}.asset", f"unknown prop asset {p.get('asset')!r}")
        slot = p.get("slot")
        if slot is not None and slot not in facts.slots:
            report.error(f"{path}.slot", f"unknown slot {slot!r}")
        elif slot is not None:
            slots.append(slot)
        if "yawDeg" in p and not _is_number(p["yawDeg"]):
            report.error(f"{path}.yawDeg", "must be a number")
    for dup in _duplicates(slots):
        report.error(f"{base}.props", f"two props use the slot {dup}")


def validate_room_spots(report, base, props, facts):
    """A story prop's room spot (branch room-stage-props, 2026-10-26; the app's ContentValidator.roomSpot): numbers, at
    most maxSideM to either side of the screen's center line and maxBehindM behind the screen, and ahead of where the
    user stands (props never stand behind the user). A slotted prop without one stands at its slot's default spot; a
    prop without a slot stands only in the room (2026-10-28), so it needs one."""
    room = facts.room
    max_forward = room["userDistanceM"] - room["aheadMarginM"]
    for j, prop in enumerate(props if isinstance(props, list) else []):
        spot = prop.get("room") if isinstance(prop, dict) else None
        if spot is None:
            if isinstance(prop, dict) and prop.get("slot") is None:
                report.error(f"{base}.props[{j}].room", "a prop without a slot stands only in the room, so it needs a room spot")
            continue
        path = f"{base}.props[{j}].room"
        if not isinstance(spot, dict):
            report.error(path, "must be an object with x, z and yawDeg")
            continue
        for key in ("x", "z"):
            if not _is_number(spot.get(key)):
                report.error(f"{path}.{key}", "must be a number")
        if "yawDeg" in spot and not _is_number(spot["yawDeg"]):
            report.error(f"{path}.yawDeg", "must be a number")
        x, z = spot.get("x"), spot.get("z")
        if _is_number(x) and abs(x) > room["maxSideM"]:
            report.error(f"{path}.x", f"at most {room['maxSideM']:g} m to either side of the screen")
        if _is_number(z) and z < -room["maxBehindM"]:
            report.error(f"{path}.z", f"at most {room['maxBehindM']:g} m behind the screen")
        if _is_number(z) and z > max_forward:
            report.error(f"{path}.z", f"must stay ahead of you: at most {max_forward:g} m in front of the screen")


def validate_swing_during(report, base, moments, facts, has_prelude=False):
    """When a story's swinging props move (2026-10-22; the app's ContentValidator.swingDuring): each moment once, from
    intro, prelude (only in a story with one, 2026-11-25), the scene ids and epilogue."""
    path = f"{base}.swingDuring"
    if not isinstance(moments, list):
        report.error(path, "must be a list of moments")
        return
    for moment in moments:
        if moment not in facts.moments:
            report.error(path, f"unknown moment {moment!r}: use {', '.join(facts.moments)}")
        elif moment == facts.prelude and not has_prelude:
            report.error(path, f"{moment} needs the story's prelude")
    for dup in sorted(_duplicates(m for m in moments if isinstance(m, str))):
        report.error(path, f"{dup} is listed twice")


def validate_music(report, base, music, facts, music_ids, key="music"):
    """A story's score (2026-10-28; the app's ContentValidator.MUSIC_NAME): the name of `music/<name>.mp3`, or none;
    the same for its opening music (key `openingMusic`, 2026-11-26). Given [music_ids] (the scores on disk), the name
    must be one of them, as `:core:test`'s MusicFilesTest checks."""
    if music is None:
        return
    path = f"{base}.{key}"
    if not isinstance(music, str) or not re.fullmatch(facts.music_pattern, music):
        report.error(path, "must be a score's name: lower-case letters, digits and underscores, starting with a letter")
    elif music_ids is not None and music not in music_ids:
        report.error(path, f"there's no {music}{config.MUSIC_EXT} in {config.MUSIC_DIR}: add it in the Music card, or pick another")


def validate_creature(report, base, creature, scenes, has_prelude=False, facts=None):
    """A story's creature (2026-10-29; the app's ContentValidator.creature): a lower-case model name, falling only on
    the story's safe options and breathing fire only on its losing ones, each listed once. It arrives at a moment the
    story has (2026-11-25): the intro (the default), the prelude (only in a story with one) or a scene."""
    if creature is None:
        return
    path = f"{base}.creature"
    c = _object(report, path, creature)
    model = c.get("model")
    if not isinstance(model, str) or not re.fullmatch(r"[a-z][a-z0-9_]*", model):
        report.error(f"{path}.model", "must be a lower-case name of letters, digits and underscores")
    if "arrives" in c:
        intro = facts.intro if facts else "intro"
        prelude = facts.prelude if facts else "prelude"
        scene_ids = [sc.get("id") for sc in scenes if isinstance(sc, dict)] if isinstance(scenes, list) else []
        arrivals = [intro, *([prelude] if has_prelude else []), *scene_ids]
        if c.get("arrives") not in arrivals:
            report.error(f"{path}.arrives", f"must be one of {', '.join(str(a) for a in arrivals)}")
    losing = {}
    for scene in scenes if isinstance(scenes, list) else []:
        for option in scene.get("options", []) if isinstance(scene, dict) else []:
            if isinstance(option, dict) and isinstance(option.get("id"), str):
                losing[option["id"]] = bool(option.get("losing"))
    for key, wants_losing in (("fallOn", False), ("breatheOn", True)):
        ids = c.get(key, [])
        if not isinstance(ids, list):
            report.error(f"{path}.{key}", "must be a list of option ids")
            continue
        for dup in sorted(_duplicates(i for i in ids if isinstance(i, str))):
            report.error(f"{path}.{key}", f"option {dup} is listed twice")
        for option_id in ids:
            if option_id not in losing:
                report.error(f"{path}.{key}", f"unknown option {option_id!r}")
            elif losing[option_id] != wants_losing:
                kind = "a losing" if losing[option_id] else "a safe"
                report.error(f"{path}.{key}", f"{option_id} is {kind} option; use {'losing' if wants_losing else 'safe'} ones")


def validate_minigames(report, base, scenes, creature, facts):
    """A story's mini-game scenes (2026-11-23; the app's ContentValidator.minigames): at most `max_minigames`, each a
    known game whose `win` is one of its scene's safe options and `lose` one of its losing ones. A BALLISTA is played
    against the story's creature, so the story needs one that falls on the win and breathes fire on the loss."""
    scenes = scenes if isinstance(scenes, list) else []
    games = [(k, sc) for k, sc in enumerate(scenes) if isinstance(sc, dict) and sc.get("minigame") is not None]
    if len(games) > facts.max_minigames:
        names = ", ".join(str(sc.get("id")) for _, sc in games)
        report.error(f"{base}.scenes", f"{len(games)} mini-game scenes ({names}); a story has at most {facts.max_minigames}")
    c = creature if isinstance(creature, dict) else None
    for k, scene in games:
        path = f"{base}.scenes[{k}].minigame"
        game = _object(report, path, scene["minigame"])
        kind = game.get("kind")
        if kind not in facts.minigame_kinds:
            report.error(f"{path}.kind", f"must be one of {', '.join(facts.minigame_kinds)}")
        elif kind == GATE_KIND:
            report.error(f"{path}.kind", f"the {GATE_KIND} is a story's opening game (its gate), never a scene's")
        elif kind == BREACH_KIND:
            report.error(f"{path}.kind", f"the {BREACH_KIND} is a story's game between two scenes (its breach), never a scene's")
        elif kind == CONSOLE_KIND:
            report.error(f"{path}.kind", f"the {CONSOLE_KIND} is a story's console game, never a scene's")
        options = {o["id"]: bool(o.get("losing")) for o in scene.get("options", []) if isinstance(o, dict) and isinstance(o.get("id"), str)}
        for key, wants_losing in (("win", False), ("lose", True)):
            option_id = game.get(key)
            if option_id not in options:
                report.error(f"{path}.{key}", f"must be one of this scene's options ({', '.join(options)})")
            elif options[option_id] != wants_losing:
                report.error(f"{path}.{key}", f"{option_id} is {'a losing' if options[option_id] else 'a safe'} option; use {'a losing' if wants_losing else 'a safe'} one")
        if kind == "BALLISTA":
            if c is None:
                report.error(path, "a ballista is played against the story's creature, and the story has none")
                continue
            if game.get("win") not in (c.get("fallOn") or []):
                report.error(f"{path}.win", "must be in the creature's fallOn: winning shoots it down")
            if game.get("lose") not in (c.get("breatheOn") or []):
                report.error(f"{path}.lose", "must be in the creature's breatheOn: losing is its fire")


def validate_lobby(report, lobby_file, catalog_ids, facts):
    """`lobby.json`: the props on every setup screen, with a story's prop rules. They stand only around the window, so
    there are at most as many as slots, each has a slot and none has a room spot."""
    lobby = _object(report, "lobby", lobby_file)
    validate_props(report, "lobby", lobby.get("props", []), set(catalog_ids), facts, facts.max_window_props)
    for j, prop in enumerate(lobby.get("props", []) if isinstance(lobby.get("props"), list) else []):
        if isinstance(prop, dict) and prop.get("slot") is None:
            report.error(f"lobby.props[{j}].slot", "a lobby prop needs a slot")
        if isinstance(prop, dict) and prop.get("room") is not None:
            report.error(f"lobby.props[{j}].room", "only a story's props stand in the room")


def validate(companions_file, stories, genres, catalog_ids, facts, lobby_file=None, music_ids=None):
    """Checks a whole model; [stories] is a list of story objects (in the order the UI posted them). [lobby_file] is
    checked when given, and each story's score against [music_ids] (the scores on disk) when given."""
    report = Report()
    companions = validate_companions(report, companions_file, facts)
    if lobby_file is not None:
        validate_lobby(report, lobby_file, catalog_ids, facts)
    genre_ids = {g.get("id") for g in genres if isinstance(g, dict)}
    for i, genre in enumerate(genres):
        if isinstance(genre, dict):
            _hidden_flag(report, f"genres[{i}].hidden", genre.get("hidden"))
    # Hidden genres and stories (2026-11-27) are checked like the rest, but the lobby leaves them out.
    hidden_genres = {g.get("id") for g in genres if isinstance(g, dict) and g.get("hidden") is True}
    music_ids = None if music_ids is None else set(music_ids)
    for i, story in enumerate(stories):
        validate_story(report, i, story, genre_ids, set(catalog_ids), facts, music_ids)
    ids = [s.get("id") for s in stories if isinstance(s, dict) and isinstance(s.get("id"), str)]
    for dup in _duplicates(ids):
        index = max(i for i, s in enumerate(stories) if isinstance(s, dict) and s.get("id") == dup)
        report.error(f"stories[{index}].id", f"another story has the id {dup}")
    if not stories:
        report.error("stories", "at least one story is needed")
    per_genre = Counter(s.get("genre") for s in stories if isinstance(s, dict))
    shown_per_genre = Counter(s.get("genre") for s in stories if isinstance(s, dict) and s.get("hidden") is not True)
    for genre in sorted(genre_ids - hidden_genres):
        count, shown = per_genre.get(genre, 0), shown_per_genre.get(genre, 0)
        if count == 0:
            report.warn("stories", f"{genre} has no stories, so the lobby shows it as Coming soon")
        elif shown == 0:
            report.warn("stories", f"{genre}'s stories are all hidden, so the lobby shows it as Coming soon; hide the genre on the Lobby tab to leave it out")
        elif shown > config.SOFT_MAX_STORIES_PER_GENRE:
            report.warn(
                "stories",
                f"{genre} has {shown} stories: the Story screen shows them side by side, so past "
                f"{config.SOFT_MAX_STORIES_PER_GENRE} the cards get narrow; check it",
            )
    if stories and not any(shown_per_genre.get(g, 0) for g in genre_ids - hidden_genres):
        report.warn("stories", "every story is hidden, so the lobby has nothing to play")
    validate_briefs(report, stories, genres)
    return report
