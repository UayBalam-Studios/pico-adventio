"""Reads the app's own definitions from the Kotlin sources, so the editor's rules can't drift from the app's.

- ContentLimits.kt: the FR-21 length limits, the structure counts (2 or 3 options a scene since 2026-10-20; up to
  16 props a story, one per window slot plus room-only ones, since 2026-10-28) and a swinging part's limits
  (2026-10-22).
- ContentValidator.kt: which limits the app checks. Every one must map to a field below, or loading fails. Also the
  pattern a prop effect's name must match (2026-10-26).
- ClipIds.kt: the intro's, the prelude's and the epilogue's names, which with the scene ids are a story's swing moments,
  the gate's two clips' names, its offer's and its loss's (2026-11-25), and the breach's (Hold the Gate, 2026-11-27).
- TheaterConfigCore.kt: the TheaterSlot names, sides and kinds, the slot rules, the window's size and depth, the console,
  and the screen sizes with their default (2026-11-07). `theater_for` lays a size out as TheaterLayout.kt does: the
  screen and console centered, the props' ground line and the slots' dx; `theater` holds the default size's.
- PropPlanner.kt and the app's TheaterConfig.kt: the fit rule's margin and fallbacks, the depth fit's clearance,
  the app's SCALE and video plane, the shipped probe answers (front and behind) and a swing's timing, so the
  editor's FR-24 fits and its 3D preview match the app's.
- UiConfig.kt: the console's corner radius, for the 3D preview.
- UiTheme.kt: the genre UI themes, whose screen and console corners the 3D preview takes for a story of that genre.
- AbilityKind.kt: the kinds, and the one that rescues, so it has a rescue line (GUARD since 2026-11-28: REVEAL and TIME
  have none).
- Difficulty.kt and Story.kt: the difficulty names, and the one a story without `difficulty` gets; Story.kt also the
  mini-games (MinigameKind, 2026-11-23): a scene's, a story's gate and its breach, and its console game.
- VideoConfig.kt: the clip paths the debug probe opens directly.
- RoomConfigCore.kt and the app's RoomConfig.kt (branch room-stage-props, 2026-10-26): each slot's default room spot,
  the spots' limits, where the user is taken to stand, and the size props stand at in the room.
If a pattern is missing the editor refuses to run instead of guessing.
"""
import re
from dataclasses import dataclass, field
from pathlib import Path

import config

# Field path (as validate.py names it) -> ContentLimits constant. A field without one has no limit: the introduction's
# was removed (the human's decision, 2026-11-09).
STORY_LIMITS = {
    "title": "STORY_TITLE",
    "logline": "LOGLINE",
    "setting.anchor": "ANCHOR",
    "setting.video": "SETTING_VIDEO",
    "setting.audio": "SETTING_AUDIO",
    "prelude.video": "PRELUDE_VIDEO",
    "gate.offer": "GATE_OFFER",
    "gate.offerVideo": "GATE_OFFER_VIDEO",
    "gate.outcome": "GATE_OUTCOME",
    "gate.video": "GATE_VIDEO",
    # A story's breach (Hold the Gate, 2026-11-27): the game between two scenes, with the gate's limits.
    "breach.offer": "BREACH_OFFER",
    "breach.offerVideo": "BREACH_OFFER_VIDEO",
    "breach.outcome": "BREACH_OUTCOME",
    "breach.video": "BREACH_VIDEO",
    # A story's console game (The Last Word, 2026-11-29): its texts are beats of their own, so they run longer.
    "console.offer": "CONSOLE_OFFER",
    "console.offerVideo": "CONSOLE_OFFER_VIDEO",
    "console.cut": "CONSOLE_CUT",
    "console.cutVideo": "CONSOLE_CUT_VIDEO",
    "console.win": "CONSOLE_WIN",
    "console.winVideo": "CONSOLE_WIN_VIDEO",
    "scene.situation": "SITUATION",
    "scene.video": "SCENE_VIDEO",
    "scene.hint": "HINT",
    "option.text": "OPTION_TEXT",
    "option.outcome": "OUTCOME",
    "option.video": "OPTION_VIDEO",
    "epilogue.text": "EPILOGUE_TEXT",
    "epilogue.video": "EPILOGUE_VIDEO",
}
COMPANION_LIMITS = {
    "name": "COMPANION_NAME",
    "title": "COMPANION_TITLE",
    "backstory": "BACKSTORY",
    "personality.tag": "PERSONALITY_TAG",
    "personality.line": "PERSONALITY_LINE",
    "equipment.name": "EQUIPMENT_NAME",
    "presentation": "PRESENTATION",
    "ability.name": "ABILITY_NAME",
    "ability.rescueLine": "RESCUE_LINE",
    # No ability.failLine since 2026-11-28: GAMBLE's fail line (FAIL_LINE) went with its 50/50 rescue.
}
STRUCTURE_LIMITS = (
    "SCENES_PER_STORY",
    "MIN_OPTIONS_PER_SCENE",
    "MAX_OPTIONS_PER_SCENE",
    "MAX_STORY_PROPS",
    "MAX_WINDOW_PROPS",
    "MAX_MINIGAMES_PER_STORY",
)
# A swinging part (2026-10-22): page key -> ContentLimits constant.
SWING_LIMITS = {"maxDegrees": "MAX_SWING_DEG", "minPeriodS": "MIN_SWING_PERIOD_S", "maxPeriodS": "MAX_SWING_PERIOD_S"}
# The slot kinds with a default room spot (RoomConfigCore.<KIND>_SPOT_X_M and _Z_M); a slot is LEFT_ or RIGHT_ a kind.
ROOM_SPOT_KINDS = ("FLANK", "OUTER", "FRONT")


class ParseError(Exception):
    """A Kotlin source no longer has the shape the editor reads."""


@dataclass
class Facts:
    story_limits: dict = field(default_factory=dict)
    companion_limits: dict = field(default_factory=dict)
    scenes_per_story: int = 0
    min_options: int = 0
    max_options: int = 0
    # A story's props, slotted and room-only, and the props around the window: one per slot (2026-10-28).
    max_story_props: int = 0
    max_window_props: int = 0
    swing: dict = field(default_factory=dict)
    # A prop effect's name: its Spatial Editor bundle's and scene's (ContentValidator.EFFECT_NAME, 2026-10-26).
    effect_pattern: str = ""
    # A story's score: the name of `music/<name>.mp3` (ContentValidator.MUSIC_NAME, 2026-10-28).
    music_pattern: str = ""
    intro: str = ""
    # A story's prelude beat (2026-11-25), between its intro and scene 1.
    prelude: str = ""
    # A story's gate (2026-11-25): its loss's clip name, between the intro and the prelude.
    gate: str = ""
    # The gate's offer's clip name (2026-11-25), which loops while the gate waits, before the loss's.
    gate_offer: str = ""
    # A story's breach (Hold the Gate, 2026-11-27), after one of its scenes: its loss's clip name, and its offer's, which
    # plays while the game waits.
    breach: str = ""
    breach_offer: str = ""
    # A story's console game (The Last Word, 2026-11-29): its offer's clip name, the cut's between its two parts, its win's.
    console_offer: str = ""
    console_cut: str = ""
    console_win: str = ""
    epilogue: str = ""
    slots: list = field(default_factory=list)
    kinds: list = field(default_factory=list)
    # AbilityKind.rescues (2026-11-28): the kind that rescues, and every other kind, which has no rescue line.
    rescue_kinds: list = field(default_factory=list)
    non_rescue_kinds: list = field(default_factory=list)
    difficulties: list = field(default_factory=list)
    default_difficulty: str = ""
    # The mini-games a scene can play (MinigameKind, 2026-11-23), and how many scenes of a story may play one.
    minigame_kinds: list = field(default_factory=list)
    max_minigames: int = 0
    probe_paths: list = field(default_factory=list)
    # The prop fit rule (FR-24, PropPlanner): slot name -> (dx dp, z m) at the default screen size, and the theater's
    # constants with the default size's layout (theater_for lays out any other).
    slot_offsets: dict = field(default_factory=dict)
    theater: dict = field(default_factory=dict)
    # Where a story's props stand in the room (branch room-stage-props): default spots by slot kind, limits, size.
    room: dict = field(default_factory=dict)

    @property
    def scene_ids(self):
        return [f"s{k}" for k in range(1, self.scenes_per_story + 1)]

    @property
    def moments(self):
        """When a story's swinging props may move, in order (ContentValidator.MOMENTS)."""
        return [self.intro, self.prelude, *self.scene_ids, self.epilogue]

    @property
    def option_letters(self):
        return [chr(ord("a") + i) for i in range(self.max_options)]

    def option_ids(self, scene_id):
        """Every id an option of [scene_id] may have, in order; a scene uses 2 or 3 of them (the ids stay stable)."""
        return [f"{scene_id}-{letter}" for letter in self.option_letters]

    def rescues(self, kind):
        return kind in self.rescue_kinds

    def to_json(self):
        return {
            "storyLimits": self.story_limits,
            "companionLimits": self.companion_limits,
            "scenesPerStory": self.scenes_per_story,
            "minOptions": self.min_options,
            "maxOptions": self.max_options,
            "optionLetters": self.option_letters,
            "maxStoryProps": self.max_story_props,
            "maxWindowProps": self.max_window_props,
            "swing": self.swing,
            "effectPattern": self.effect_pattern,
            "musicPattern": self.music_pattern,
            "moments": self.moments,
            "intro": self.intro,
            "prelude": self.prelude,
            "gate": self.gate,
            "gateOffer": self.gate_offer,
            "breach": self.breach,
            "breachOffer": self.breach_offer,
            "consoleOffer": self.console_offer,
            "consoleCut": self.console_cut,
            "consoleWin": self.console_win,
            "epilogue": self.epilogue,
            "slots": self.slots,
            "kinds": self.kinds,
            "nonRescueKinds": self.non_rescue_kinds,
            "difficulties": self.difficulties,
            "defaultDifficulty": self.default_difficulty,
            "minigameKinds": self.minigame_kinds,
            "maxMinigames": self.max_minigames,
            "probePaths": self.probe_paths,
            "sceneIds": self.scene_ids,
            "slotOffsets": {name: {"dxDp": dx, "zM": z} for name, (dx, z) in self.slot_offsets.items()},
            "theater": self.theater,
            "room": self.room,
        }


def theater_for(theater, size):
    """[theater] laid out for screen size [size], as TheaterLayout.kt does: the screen centered across the window, the
    console under it after the gap (up to its cap where the window has the room), the two centered top to bottom. Adds the
    screen's size, center and ground line (dp from the window's center, +y up), the console's cap and the fronts' fallback dx."""
    screen = theater["screenSizes"][size]
    width, height = screen["widthDp"], screen["heightDp"]
    window_h = theater["windowHeightDp"]
    console = min(theater["consoleMaxHeightDp"], window_h - height - theater["consoleGapDp"])
    top = (window_h - (height + theater["consoleGapDp"] + console)) / 2
    return dict(
        theater,
        screenSize=size,
        screenWidthDp=width,
        screenHeightDp=height,
        consoleHeightDp=console,
        screenCenterYDp=window_h / 2 - top - height / 2,
        groundLineYDp=window_h / 2 - top - height,
        frontFallbackDxDp=width / 2 + theater["frontFallbackFromEdgeDp"],
    )


def slot_offsets_for(theater):
    """Each slot's (dx dp, z m) for [theater]'s screen size (TheaterLayout.slotDxDp)."""
    edge = theater["screenWidthDp"] / 2
    distance = {
        "FLANK": edge + theater["flankFromEdgeDp"],
        "FRONT": edge + theater["frontFromEdgeDp"],
        "OUTER": max(theater["windowWidthDp"] / 2 - theater["outerFromWindowEdgeDp"], edge + theater["outerMinFromEdgeDp"]),
    }
    return {name: (spec["side"] * distance[spec["kind"]], spec["zM"]) for name, spec in theater["slotSpecs"].items()}


def _read(root, relative):
    path = Path(root) / relative
    try:
        return path.read_text(encoding="utf-8")
    except OSError as e:
        raise ParseError(f"can't read {relative}: {e}") from e


def _enum_entries(text, name, relative):
    match = re.search(r"enum class " + name + r"\b[^{]*\{", text)
    if not match:
        raise ParseError(f"{relative}: enum class {name} not found")
    entries = re.findall(r"^\s*([A-Z][A-Z0-9_]*)\s*(?:\(|,|$)", _enum_body(text, match.end()), re.M)
    if not entries:
        raise ParseError(f"{relative}: enum class {name} has no entries the editor can read")
    return entries


def _enum_body(text, start):
    """An enum's entry list: [text] from [start], just after the enum's `{`, up to the `;` that ends the entries or the
    enum's closing `}`, without its comments. A KDoc can hold a `;` (MinigameKind.BREACH's does), a brace or a capital
    word; string and character literals are kept whole, and brackets in an entry's arguments or body don't end it."""
    out, depth, i, n = [], 0, start, len(text)
    while i < n:
        if text.startswith("/*", i):
            end = text.find("*/", i + 2)
            end = n if end < 0 else end + 2
            out.append("\n" * text.count("\n", i, end))  # its line breaks stay: entries are read a line at a time
            i = end
            continue
        if text.startswith("//", i):
            end = text.find("\n", i)
            i = n if end < 0 else end
            continue
        c = text[i]
        if c in "\"'":
            j = i + 1
            while j < n and text[j] not in (c, "\n"):
                j += 2 if text[j] == "\\" else 1
            out.append(text[i : j + 1])
            i = j + 1
            continue
        if c in "({[":
            depth += 1
        elif c in ")}]":
            if depth == 0:
                break
            depth -= 1
        elif c == ";" and depth == 0:
            break
        out.append(c)
        i += 1
    return "".join(out)


def _theme_corners(theme_text, theater_text, ui_text):
    """
    A story's UI theme by its genre (UiTheme.forStory, 2026-10-23): each genre theme's screen corner, as its UiTheme entry
    names it in TheaterConfigCore, and its console corner, `<THEME>_CONSOLE_CORNER_DP` in UiConfig. Other genres keep the
    lobby's corners (videoCornerDp, consoleCornerDp).
    """
    entries = re.findall(r'^\s*([A-Z][A-Z0-9_]*)\(\s*(null|"([A-Z0-9_]+)")\s*,\s*TheaterConfigCore\.(\w+)\s*\)', theme_text, re.M)
    if not entries or not any(genre for _, _, genre, _ in entries):
        raise ParseError(f"{config.UI_THEME_KT}: UiTheme entries aren't all `NAME(\"GENRE\" or null, TheaterConfigCore.CORNER)` any more")
    return {
        genre: {
            "screenDp": _float_const(theater_text, corner, config.THEATER_CONFIG_KT),
            "consoleDp": _int_const(ui_text, f"{name}_CONSOLE_CORNER_DP", config.UI_CONFIG_KT),
        }
        for name, _, genre, corner in entries
        if genre
    }


def _room(root, slots):
    """
    Where a story's props stand in the room (branch room-stage-props, 2026-10-26; RoomConfigCore): each slot kind's
    default spot (x to the right, z toward the user, in meters; a LEFT_ slot mirrors x), the spots' limits, where the
    user is taken to stand and how far ahead of them a spot stays, the warnings' margins, and the app's room size.
    """
    text = _read(root, config.ROOM_CONFIG_CORE_KT)
    rel = config.ROOM_CONFIG_CORE_KT
    spots = {kind: [_float_const(text, f"{kind}_SPOT_X_M", rel), _float_const(text, f"{kind}_SPOT_Z_M", rel)] for kind in ROOM_SPOT_KINDS}
    for slot in slots:
        side, _, kind = slot.partition("_")
        if side not in ("LEFT", "RIGHT") or kind not in spots:
            raise ParseError(f"{config.THEATER_CONFIG_KT}: slot {slot} isn't LEFT_ or RIGHT_ followed by one of {', '.join(ROOM_SPOT_KINDS)}, so its room spot is unknown")
    return {
        "spots": spots,
        "maxSideM": _float_const(text, "SPOT_MAX_SIDE_M", rel),
        "maxBehindM": _float_const(text, "SPOT_MAX_BEHIND_M", rel),
        "userDistanceM": _float_const(text, "FALLBACK_DISTANCE_M", rel),
        "aheadMarginM": _float_const(text, "AHEAD_MARGIN_M", rel),
        "panelMarginM": _float_const(text, "PANEL_MARGIN_M", rel),
        "userClearanceM": _float_const(text, "USER_CLEARANCE_M", rel),
        "scale": _float_const(_read(root, config.APP_ROOM_CONFIG_KT), "SCALE", config.APP_ROOM_CONFIG_KT),
    }


def _float_const(text, name, relative):
    match = re.search(r"const val " + name + r"\s*=\s*(-?[\d.]+)f\b", text)
    if not match:
        raise ParseError(f"{relative}: `const val {name} = <n>f` not found")
    return float(match.group(1))


def _int_const(text, name, relative):
    match = re.search(r"const val " + name + r"\s*=\s*(-?\d+)\s*$", text, re.M)
    if not match:
        raise ParseError(f"{relative}: `const val {name} = <integer>` not found")
    return int(match.group(1))


def _string_const(text, name, relative):
    match = re.search(r"const val " + name + r'\s*=\s*"([^"]+)"', text)
    if not match:
        raise ParseError(f'{relative}: `const val {name} = "<text>"` not found')
    return match.group(1)


def _bool_const(text, name, relative):
    match = re.search(r"const val " + name + r"\s*=\s*(true|false)\b", text)
    if not match:
        raise ParseError(f"{relative}: `const val {name} = true|false` not found")
    return match.group(1) == "true"


def load(root):
    """Reads every fact from the sources under [root]; raises ParseError when one can't be found."""
    facts = Facts()

    limits_text = _read(root, config.CONTENT_LIMITS_KT)
    limits = {name: int(value) for name, value in re.findall(r"const val (\w+)\s*=\s*(\d+)", limits_text)}
    wanted = set(STORY_LIMITS.values()) | set(COMPANION_LIMITS.values()) | set(STRUCTURE_LIMITS) | set(SWING_LIMITS.values())
    missing = sorted(wanted - limits.keys())
    if missing:
        raise ParseError(f"{config.CONTENT_LIMITS_KT}: missing {', '.join(missing)}")
    facts.story_limits = {path: limits[name] for path, name in STORY_LIMITS.items()}
    facts.companion_limits = {path: limits[name] for path, name in COMPANION_LIMITS.items()}
    facts.scenes_per_story = limits["SCENES_PER_STORY"]
    facts.min_options = limits["MIN_OPTIONS_PER_SCENE"]
    facts.max_options = limits["MAX_OPTIONS_PER_SCENE"]
    facts.max_story_props = limits["MAX_STORY_PROPS"]
    facts.max_window_props = limits["MAX_WINDOW_PROPS"]
    facts.max_minigames = limits["MAX_MINIGAMES_PER_STORY"]
    facts.swing = {key: limits[name] for key, name in SWING_LIMITS.items()}
    if not 1 <= facts.min_options <= facts.max_options <= 26:
        raise ParseError(f"{config.CONTENT_LIMITS_KT}: MIN_OPTIONS_PER_SCENE and MAX_OPTIONS_PER_SCENE don't make a range of letters")

    validator_text = _read(root, config.CONTENT_VALIDATOR_KT)
    used = set(re.findall(r"ContentLimits\.(\w+)", validator_text))
    unknown = sorted(used - wanted)
    if unknown:
        raise ParseError(
            f"{config.CONTENT_VALIDATOR_KT} checks {', '.join(unknown)}, which the editor doesn't know: "
            "add them to kotlin_facts.py and validate.py"
        )
    effect = re.search(r'val EFFECT_NAME = Regex\("([^"]+)"\)', validator_text)
    if not effect:
        raise ParseError(f'{config.CONTENT_VALIDATOR_KT}: `val EFFECT_NAME = Regex("...")` not found')
    facts.effect_pattern = effect.group(1)
    music = re.search(r'val MUSIC_NAME = Regex\("([^"]+)"\)', validator_text)
    if not music:
        raise ParseError(f'{config.CONTENT_VALIDATOR_KT}: `val MUSIC_NAME = Regex("...")` not found')
    facts.music_pattern = music.group(1)

    theater_text = _read(root, config.THEATER_CONFIG_KT)
    facts.slots = _enum_entries(theater_text, "TheaterSlot", config.THEATER_CONFIG_KT)
    specs = {
        name: {"side": int(side), "kind": kind, "zM": float(z)}
        for name, side, kind, z in re.findall(
            r"^\s*([A-Z][A-Z0-9_]*)\(\s*(-?1)\s*,\s*SlotKind\.([A-Z]+)\s*,\s*(-?[\d.]+)f\s*\)", theater_text, re.M
        )
    }
    if set(specs) != set(facts.slots) or {s["kind"] for s in specs.values()} - set(ROOM_SPOT_KINDS):
        raise ParseError(f"{config.THEATER_CONFIG_KT}: TheaterSlot entries aren't all `NAME(±1, SlotKind.<KIND>, zf)` any more")
    sizes_block = re.search(r"enum class ScreenSize\b[^{]*\{(.*?);", theater_text, re.S)
    sizes = re.findall(r"^\s*([A-Z][A-Z0-9_]*)\(\s*([\d.]+)f\s*,\s*([\d.]+)f\s*\)", sizes_block.group(1), re.M) if sizes_block else []
    default_size = re.search(r"val DEFAULT = ([A-Z][A-Z0-9_]*)\b", theater_text)
    if not sizes or not default_size or default_size.group(1) not in [name for name, _, _ in sizes]:
        raise ParseError(f"{config.THEATER_CONFIG_KT}: enum class ScreenSize's `NAME(widthf, heightf)` entries or its DEFAULT not found")
    # Around the window a prop takes a slot, so the window holds one prop per slot; a story holds at least that.
    if facts.max_window_props != len(facts.slots) or facts.max_story_props < facts.max_window_props:
        raise ParseError(
            f"{config.CONTENT_LIMITS_KT}: MAX_WINDOW_PROPS must be the number of slots ({len(facts.slots)}) and MAX_STORY_PROPS at least that"
        )
    planner_text = _read(root, config.PROP_PLANNER_KT)
    app_theater_text = _read(root, config.APP_THEATER_CONFIG_KT)
    ui_text = _read(root, config.UI_CONFIG_KT)
    facts.theater = {
        "windowWidthDp": _float_const(theater_text, "WINDOW_WIDTH_DP", config.THEATER_CONFIG_KT),
        "windowHeightDp": _float_const(theater_text, "WINDOW_HEIGHT_DP", config.THEATER_CONFIG_KT),
        "edgeMarginDp": _float_const(planner_text, "EDGE_MARGIN_DP", config.PROP_PLANNER_KT),
        "behindZM": _float_const(planner_text, "BEHIND_Z_M", config.PROP_PLANNER_KT),
        "outerFallbackZM": _float_const(planner_text, "OUTER_FALLBACK_Z_M", config.PROP_PLANNER_KT),
        "frontAllowed": _bool_const(app_theater_text, "FRONT_ALLOWED", config.APP_THEATER_CONFIG_KT),
        "behindAllowed": _bool_const(app_theater_text, "BEHIND_ALLOWED", config.APP_THEATER_CONFIG_KT),
        # The window's layout and depth, the depth fit and the app's scale (the 3D preview, 2026-10-21).
        "consoleGapDp": _float_const(theater_text, "CONSOLE_GAP_DP", config.THEATER_CONFIG_KT),
        "consoleWidthDp": _float_const(theater_text, "CONSOLE_WIDTH_DP", config.THEATER_CONFIG_KT),
        "consoleMaxHeightDp": _float_const(theater_text, "CONSOLE_HEIGHT_DP", config.THEATER_CONFIG_KT),
        # The screen sizes (2026-11-07) and where the slots stand from the screen's edge (TheaterLayout.slotDxDp).
        "screenSizes": {name: {"widthDp": float(w), "heightDp": float(hgt)} for name, w, hgt in sizes},
        "defaultScreenSize": default_size.group(1),
        "slotSpecs": {name: specs[name] for name in facts.slots},
        "flankFromEdgeDp": _float_const(theater_text, "FLANK_FROM_EDGE_DP", config.THEATER_CONFIG_KT),
        "frontFromEdgeDp": _float_const(theater_text, "FRONT_FROM_EDGE_DP", config.THEATER_CONFIG_KT),
        "frontFallbackFromEdgeDp": _float_const(theater_text, "FRONT_FALLBACK_FROM_EDGE_DP", config.THEATER_CONFIG_KT),
        "outerFromWindowEdgeDp": _float_const(theater_text, "OUTER_FROM_WINDOW_EDGE_DP", config.THEATER_CONFIG_KT),
        "outerMinFromEdgeDp": _float_const(theater_text, "OUTER_MIN_FROM_EDGE_DP", config.THEATER_CONFIG_KT),
        "videoCornerDp": _float_const(theater_text, "VIDEO_CORNER_DP", config.THEATER_CONFIG_KT),
        "windowDepthDp": _float_const(theater_text, "WINDOW_DEPTH_DP", config.THEATER_CONFIG_KT),
        "nominalHeightM": _float_const(planner_text, "NOMINAL_HEIGHT_M", config.PROP_PLANNER_KT),
        "planeClearanceM": _float_const(planner_text, "PLANE_CLEARANCE_M", config.PROP_PLANNER_KT),
        "scale": _float_const(app_theater_text, "SCALE", config.APP_THEATER_CONFIG_KT),
        "videoPlaneZM": _float_const(app_theater_text, "VIDEO_PLANE_Z_M", config.APP_THEATER_CONFIG_KT),
        "consoleCornerDp": _int_const(ui_text, "CONSOLE_CORNER_DP", config.UI_CONFIG_KT),
        # A swing's ease in and out, and how far apart a set's swinging parts start (2026-10-22).
        "swingStartS": _float_const(app_theater_text, "SWING_START_S", config.APP_THEATER_CONFIG_KT),
        "swingSettleS": _float_const(app_theater_text, "SWING_SETTLE_S", config.APP_THEATER_CONFIG_KT),
        "swingPhaseStep": _float_const(app_theater_text, "SWING_PHASE_STEP", config.APP_THEATER_CONFIG_KT),
    }
    facts.theater["themeCorners"] = _theme_corners(_read(root, config.UI_THEME_KT), theater_text, ui_text)
    facts.theater = theater_for(facts.theater, facts.theater["defaultScreenSize"])
    facts.slot_offsets = slot_offsets_for(facts.theater)
    facts.room = _room(root, facts.slots)

    kinds_text = _read(root, config.ABILITY_KIND_KT)
    facts.kinds = _enum_entries(kinds_text, "AbilityKind", config.ABILITY_KIND_KT)
    # One kind rescues (GUARD since 2026-11-28, `this == GUARD`; it was `this != REVEAL` while GAMBLE rescued too).
    rescue = re.search(r"val rescues: Boolean get\(\) = this == (\w+)[ \t]*$", kinds_text, re.M)
    if not rescue or rescue.group(1) not in facts.kinds:
        raise ParseError(f"{config.ABILITY_KIND_KT}: the `rescues` rule isn't `this == <KIND>` any more")
    facts.rescue_kinds = [rescue.group(1)]
    facts.non_rescue_kinds = [kind for kind in facts.kinds if kind not in facts.rescue_kinds]

    difficulty_text = _read(root, config.DIFFICULTY_KT)
    facts.difficulties = _enum_entries(difficulty_text, "Difficulty", config.DIFFICULTY_KT)
    story_text = _read(root, config.STORY_KT)
    default = re.search(r'val difficulty: String = "(\w+)"', story_text)
    if not default or default.group(1) not in facts.difficulties:
        raise ParseError(f"{config.STORY_KT}: `val difficulty: String = \"<DIFFICULTY>\"` not found")
    facts.default_difficulty = default.group(1)
    facts.minigame_kinds = _enum_entries(story_text, "MinigameKind", config.STORY_KT)

    clip_ids_text = _read(root, config.CLIP_IDS_KT)
    facts.intro = _string_const(clip_ids_text, "INTRO", config.CLIP_IDS_KT)
    facts.prelude = _string_const(clip_ids_text, "PRELUDE", config.CLIP_IDS_KT)
    facts.gate = _string_const(clip_ids_text, "GATE", config.CLIP_IDS_KT)
    facts.gate_offer = _string_const(clip_ids_text, "GATE_OFFER", config.CLIP_IDS_KT)
    facts.breach = _string_const(clip_ids_text, "BREACH", config.CLIP_IDS_KT)
    facts.breach_offer = _string_const(clip_ids_text, "BREACH_OFFER", config.CLIP_IDS_KT)
    facts.console_offer = _string_const(clip_ids_text, "CONSOLE_OFFER", config.CLIP_IDS_KT)
    facts.console_cut = _string_const(clip_ids_text, "CONSOLE_CUT", config.CLIP_IDS_KT)
    facts.console_win = _string_const(clip_ids_text, "CONSOLE_WIN", config.CLIP_IDS_KT)
    facts.epilogue = _string_const(clip_ids_text, "EPILOGUE", config.CLIP_IDS_KT)

    video_text = _read(root, config.VIDEO_CONFIG_KT)
    facts.probe_paths = sorted(set(re.findall(r'"(video/[^"]+)"', video_text)))
    return facts
