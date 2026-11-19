"""The prop catalog (`app/src/main/assets/props/catalog.json`, PRD §6.6) and the models beside it.

The app (PropRenderer) loads `props/<file>` when it's there and `props/<ph>` otherwise; `ph` is optional, so a prop
added here may have no placeholder. Props may share a model file (2026-10-26: enchanted_pine_tree is pine_tree's model
with an effect), so a model another prop uses stays when one of them changes. A prop's `effect` names a Spatial Editor
bundle in the app's assets, and so does its `display` (2026-11-09), which also names the model's screens' material.
Each placement's fit follows FR-24 (PropPlanner) with the shipped probe answers, which
kotlin_facts reads from the Kotlin sources. The catalog is written exactly like `tools/gen_placeholder_props.py
--catalog` (indent 2, LF).
"""
import importlib.util
import json
import re
from pathlib import Path

import config
import kotlin_facts

GEN_PLACEHOLDERS = Path(__file__).resolve().parents[1] / "gen_placeholder_props.py"
PROP_ID_PATTERN = r"^[a-z0-9]+(_[a-z0-9]+)*$"
_recipes = None


def recipes():
    """The placeholder table of tools/gen_placeholder_props.py (id -> heightDp, halfWidthFrac, parts), or {}."""
    global _recipes
    if _recipes is None:
        try:
            spec = importlib.util.spec_from_file_location("gen_placeholder_props", GEN_PLACEHOLDERS)
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)
            _recipes = dict(module.CATALOG)
        except (OSError, AttributeError, ImportError, SyntaxError):
            _recipes = {}
    return _recipes


def props_dir(root):
    return Path(root) / config.PROPS_DIR


def number(value):
    """Whole numbers stay ints in the JSON (heightDp 760), others keep two decimals (halfWidthFrac 0.3)."""
    value = float(value)
    return int(value) if value.is_integer() else round(value, 2)


def entry(prop_id, height_dp, half_width_frac, ph=None):
    """A catalog entry in gen_placeholder_props' key order; `ph` only when there's a placeholder."""
    item = {"id": prop_id, "heightDp": number(height_dp), "halfWidthFrac": number(half_width_frac), "file": f"{prop_id}.glb"}
    if ph:
        item["ph"] = ph
    return item


def catalog_bytes(catalog):
    return (json.dumps(catalog, indent=2) + "\n").encode("utf-8")


# ---------- a swinging part (2026-10-22) ----------

def swing_entry(swing):
    """A posted swing as the catalog stores it: {part, degrees, periodS}; raises ValueError when it isn't one."""
    if not isinstance(swing, dict):
        raise ValueError("the swing must be an object with part, degrees and periodS")
    part = swing.get("part")
    if not isinstance(part, str):
        raise ValueError("the swing needs the name of a part")
    try:
        degrees, period = float(swing.get("degrees")), float(swing.get("periodS"))
    except (TypeError, ValueError) as e:
        raise ValueError("the swing's degrees and period must be numbers") from e
    return {"part": part.strip(), "degrees": number(degrees), "periodS": number(period)}


def swing_problems(swing, parts, limits):
    """What's wrong with a catalog entry's swing, as the app's ContentValidator and PropRenderer see it: [parts] are
    the names in the model the app loads (None when there's no model), [limits] the facts' swing limits."""
    if not isinstance(swing, dict):
        return ["the swing must be an object with part, degrees and periodS"]
    problems = []
    part = swing.get("part")
    if not isinstance(part, str) or not part.strip():
        problems.append("the swing has no part")
    elif parts is not None and part not in parts:
        problems.append(f"the swing's part {part} isn't in the model, so the app can't swing it; pick one of the model's parts")
    degrees, period = _float(swing.get("degrees")), _float(swing.get("periodS"))
    if not 0 < degrees <= limits["maxDegrees"]:
        problems.append(f"the swing's {swing.get('degrees')} degrees must be more than 0 and at most {limits['maxDegrees']}")
    if not limits["minPeriodS"] <= period <= limits["maxPeriodS"]:
        problems.append(f"the swing's period of {swing.get('periodS')} s must be {limits['minPeriodS']} to {limits['maxPeriodS']} s")
    return problems


# ---------- a Spatial Editor effect (2026-10-26) ----------

BUNDLE = ".bundle"


def effects(root):
    """The effects a prop can carry: each `<name>.bundle` that `pico-cli editor pack` wrote to the app's assets."""
    try:
        return sorted(p.name[: -len(BUNDLE)] for p in (Path(root) / config.ASSETS_DIR).iterdir() if p.is_file() and p.name.endswith(BUNDLE))
    except OSError:
        return []


def effect_problems(effect, available, pattern):
    """What's wrong with a catalog entry's effect, as the app's ContentValidator and PropFilesTest see it: [available]
    are the bundles in the app's assets, [pattern] ContentValidator's EFFECT_NAME."""
    if not isinstance(effect, str) or not re.match(pattern, effect):
        return [f"the effect {effect!r} isn't a lower-case name of letters, digits and underscores"]
    if effect not in available:
        return [f"the effect {effect} has no assets/{effect}{BUNDLE}, so the app shows the prop without it; pack it from Spatial Editor"]
    return []


# ---------- a display (2026-11-09) ----------

def display_problems(display, materials, available, pattern):
    """What's wrong with a catalog entry's display, as the app's ContentValidator and PropFilesTest see it: [materials]
    are the used model's material names (None when it can't be read), [available] the bundles in the app's assets,
    [pattern] ContentValidator's EFFECT_NAME, which a display's name follows too."""
    if not isinstance(display, str) or not re.match(pattern, display):
        return [f"the display {display!r} isn't a lower-case name of letters, digits and underscores"]
    problems = []
    if display not in available:
        problems.append(f"the display {display} has no assets/{display}{BUNDLE}, so the app keeps the model's own screens, a still picture; pack it from Spatial Editor")
    if materials is not None and display not in materials:
        problems.append(f"the model has no material named {display}, so the app can't find its screens; name the screens' material {display} in Blender")
    return problems


def material_names(probe):
    """The material names of a probed model, or None when it couldn't be read."""
    return probe.get("materialNames", []) if probe is not None and not probe.get("error") else None


# ---------- shared model files (2026-10-26) ----------

def model_names(item):
    """A catalog entry's model files: its final, and its placeholder with the unlit variant."""
    names = {item.get("file")}
    if item.get("ph"):
        names |= {item["ph"], item["ph"].removesuffix(".glb") + "_unlit.glb"}
    return {n for n in names if n}


def users_of(catalog, name, besides=None):
    """The catalog props other than [besides] that use the model file [name]."""
    return [item.get("id") for item in catalog.get("props", []) if isinstance(item, dict) and item is not besides and name in model_names(item)]


def valid_id(prop_id):
    return isinstance(prop_id, str) and 3 <= len(prop_id) <= config.ID_MAX_LENGTH and re.match(PROP_ID_PATTERN, prop_id) is not None


# ---------- FR-24, as PropPlanner computes it ----------

def slot_offset(slot, theater, offsets):
    """(dx dp, z m) of a slot under the shipped answers (PropPlanner.slotOffset)."""
    dx, z = offsets[slot]
    outer = slot in ("LEFT_OUTER", "RIGHT_OUTER")
    if theater["frontAllowed"]:
        return dx, theater["outerFallbackZM"] if outer and not theater["behindAllowed"] else z
    if slot in ("LEFT_FLANK", "RIGHT_FLANK"):
        return dx, theater["behindZM"]
    if slot == "LEFT_FRONT":
        return -theater["frontFallbackDxDp"], theater["behindZM"]
    if slot == "RIGHT_FRONT":
        return theater["frontFallbackDxDp"], theater["behindZM"]
    return dx, z


def fit(dx, height_dp, half_width_frac, theater):
    room = theater["windowWidthDp"] / 2 - theater["edgeMarginDp"] - abs(dx)
    width = half_width_frac * height_dp
    return 1.0 if width <= 0 else min(1.0, room / width)


def headroom(theater):
    """How tall a prop may stand above the ground line before it leaves the window, at the screen size that leaves the
    least (Small's 929 dp at SCALE 1): the ground line drops as the screen grows (2026-11-07)."""
    lowest = max(kotlin_facts.theater_for(theater, size)["groundLineYDp"] for size in theater["screenSizes"])
    return theater["windowHeightDp"] / 2 - lowest - theater["edgeMarginDp"]


# ---------- the listing ----------

def file_json(root, name):
    path = props_dir(root) / name
    try:
        stat = path.stat()
    except OSError:
        return None
    return {"name": name, "path": f"props/{name}", "size": stat.st_size, "version": str(stat.st_mtime_ns)}


LOBBY_ID = "lobby"
LOBBY_TITLE = "Lobby"


def listing(root, catalog, stories, facts, probes, lobby=None):
    """Every catalog prop with its files, measurements, placements and warnings, plus per-story triangle totals and
    the lobby's ([lobby] is lobby.json's object)."""
    names = _names(root)
    theater, offsets = facts.theater, facts.slot_offsets
    table = recipes()
    available = effects(root)
    props_out, by_id = [], {}
    for item in catalog.get("props", []):
        if not isinstance(item, dict):
            continue
        prop_id = item.get("id")
        final_name, ph_name = item.get("file"), item.get("ph")
        final = file_json(root, final_name) if final_name in names else None
        placeholder = file_json(root, ph_name) if ph_name and ph_name in names else None
        used = final or placeholder
        probe = probes.probe(props_dir(root) / used["name"]) if used else None
        out = {
            "id": prop_id,
            "heightDp": item.get("heightDp"),
            "halfWidthFrac": item.get("halfWidthFrac"),
            "file": final_name,
            "ph": ph_name,
            "swing": item.get("swing"),
            "effect": item.get("effect"),
            "display": item.get("display"),
            "sharedWith": users_of(catalog, final_name, item) if final_name else [],
            "final": final,
            "placeholder": placeholder,
            "uses": "final" if final else "placeholder" if placeholder else "missing",
            "probe": probe,
            "table": (table.get(prop_id) or {}).get("halfWidthFrac"),
            "placements": [],
            "errors": [],
            "warnings": [],
            "info": [],
        }
        _notes(out, probe, item, facts)
        if "effect" in item:
            out["errors"] += effect_problems(item["effect"], available, facts.effect_pattern)
        if "display" in item:
            out["errors"] += display_problems(item["display"], material_names(probe), available, facts.effect_pattern)
        props_out.append(out)
        by_id[prop_id] = out
    def place_set(set_id, title, prop_list, lobby):
        """Adds one story's (or the lobby's) placements to their props; returns the set's triangle row. A story's prop
        without a slot (2026-10-28) stands only in the room, where nothing bounds it: it counts in the triangles, has
        no fit, and is called ROOM_<k> as in the app's logs (PropPlanner.propLabel)."""
        triangles = 0
        room_props = 0
        for prop in prop_list if isinstance(prop_list, list) else []:
            if not isinstance(prop, dict):
                continue
            slot = prop.get("slot")
            room_props += slot is None
            target = by_id.get(prop.get("asset"))
            if target is None or (slot is None and lobby):
                continue
            if slot is None:
                room = prop.get("room") if isinstance(prop.get("room"), dict) else {}
                target["placements"].append(
                    {"story": set_id, "title": title, "lobby": lobby, "slot": None, "label": f"ROOM_{room_props}", "yawDeg": room.get("yawDeg", 0), "dxDp": None, "zM": None, "fit": None, "topDp": None}
                )
                triangles += (target["probe"] or {}).get("triangles") or 0
                continue
            if slot not in offsets:
                continue
            dx, z = slot_offset(slot, theater, offsets)
            height, width = _float(target["heightDp"]), _float(target["halfWidthFrac"])
            placement_fit = fit(dx, height, width, theater)
            top = height * placement_fit
            target["placements"].append(
                {"story": set_id, "title": title, "lobby": lobby, "slot": slot, "label": slot, "yawDeg": prop.get("yawDeg", 0), "dxDp": dx, "zM": z, "fit": round(placement_fit, 3), "topDp": round(top, 1)}
            )
            if placement_fit < config.MIN_FIT:
                target["errors"].append(f"{set_id} {slot}: shrunk to {placement_fit:.2f} of its size to fit (under {config.MIN_FIT}); try a smaller display height or another slot")
            # A story's props stand in the room (2026-10-28), where they may be taller than the window; only when the
            # room is off or refused do they stand around it. The lobby's always do.
            if top > headroom(theater) + 0.01:
                problem = f"{set_id} {slot}: {top:.0f} dp tall, above the window's {headroom(theater):.0f} dp of headroom"
                if lobby:
                    target["errors"].append(problem)
                else:
                    target["warnings"].append(f"{problem} (it sticks out only when the story's props stand around the window)")
            triangles += (target["probe"] or {}).get("triangles") or 0
        return {"id": set_id, "title": title, "triangles": triangles, "over": triangles > config.MAX_STORY_TRIANGLES}

    story_rows = []
    for story_id in sorted(stories):
        story = stories[story_id] if isinstance(stories[story_id], dict) else {}
        story_rows.append(place_set(story_id, story.get("title"), story.get("props", []), False))
    # The lobby's props stand on every setup screen; the same fit, headroom and triangle rules apply.
    lobby_row = place_set(LOBBY_ID, LOBBY_TITLE, (lobby or {}).get("props", []) if isinstance(lobby, dict) else [], True)
    return {
        "props": props_out,
        "stories": story_rows,
        "lobby": lobby_row,
        "effects": available,
        "orphans": orphans(root, catalog),
        "wrongCase": wrong_case(root, catalog),
    }


def _float(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return 0.0


def _notes(out, probe, item, facts):
    """Errors break the prop in the app (or PropPlannerAllStoriesTest); warnings are worth a look."""
    errors, warnings, info = out["errors"], out["warnings"], out["info"]
    if "swing" in item:
        usable = probe is not None and not probe.get("error")
        errors += swing_problems(item["swing"], probe.get("parts") if usable else None, facts.swing)
    if probe is None:
        errors.append("no model file: the app skips this prop wherever a story uses it")
        return
    if probe.get("error"):
        errors.append(f"the {out['uses']} model can't be used: {probe['error']}")
        return
    warnings += probe.get("warnings", [])
    info += probe.get("info", [])
    if out["uses"] == "final" and not probe.get("fits"):
        errors.append("the final model isn't 1.0 tall with its pivot at the bottom center; upload it here again to fix that")
    measured = probe.get("halfWidthAsIs")
    if measured is not None and _float(item.get("halfWidthFrac")) + config.HALF_WIDTH_TOLERANCE < measured:
        errors.append(f"the catalog's half-width {item.get('halfWidthFrac')} is less than the model's {measured}: the fit rule would let it poke out of the window")
    if probe.get("size", 0) > config.MODEL_WARN_BYTES:
        warnings.append(f"{probe['size'] / 1024 ** 2:.1f} MB: large for the APK (PERF-08); compress textures or geometry")
    if probe.get("maxTexture", 0) > config.MAX_TEXTURE_PX:
        warnings.append(f"a {probe['maxTexture']} px texture; {config.MAX_TEXTURE_PX} px is plenty at the props' size")


def _names(root):
    folder = props_dir(root)
    try:
        return {p.name for p in folder.iterdir() if p.is_file()}
    except OSError:
        return set()


def known_names(catalog):
    """The files the catalog accounts for: each final, each placeholder and its unlit variant, and the catalog."""
    names = {Path(config.CATALOG).name}
    for item in catalog.get("props", []):
        if isinstance(item, dict):
            names |= model_names(item)
    return names


def orphans(root, catalog):
    known = known_names(catalog)
    lowered = {n.lower() for n in known if n}
    return sorted(f"{config.PROPS_DIR}/{n}" for n in _names(root) if n not in known and n.lower() not in lowered)


def wrong_case(root, catalog):
    known = {n for n in known_names(catalog) if n}
    lowered = {n.lower(): n for n in known}
    return sorted(n for n in _names(root) if n not in known and n.lower() in lowered)
