"""Prints a genre UI theme's colors as the design-style verifier's arguments (2026-10-23).

Every color literal in that theme's GenreTheme block of
app/src/main/java/com/uaybalam/adventio/ui/theme/GenreTheme.kt: its PicoTheme roles (GenreRoles) under their
ColorScheme names, the fixed colors every genre theme shares (GenreFixed), then the rest under numbered slots. Run the
verifier once per genre (CLAUDE.md):

    bash verify-design-style.sh app/src $(python3.11 -I tools/theme_colors.py FANTASY)

Usage: python3.11 -I tools/theme_colors.py <FANTASY|SCIFI|ACTION>
"""
import re
import sys
from pathlib import Path

THEME_KT = Path(__file__).resolve().parent.parent / "app/src/main/java/com/uaybalam/adventio/ui/theme/GenreTheme.kt"
THEMES = {"FANTASY": "Fantasy", "SCIFI": "Scifi", "ACTION": "Action"}
ROLES = ("labelPrimary", "labelSecondary", "interaction", "dividerLine", "error", "alert", "passable")
COLOR = r"Color\(0x([0-9A-F]{8})\)"


def design_colors(theme_id: str, source: str) -> list[str]:
    """`slot=#AARRGGBB` for every color of [theme_id], each value once."""
    fixed_block = source.split("object GenreFixed", 1)[1].split("object GenreThemes", 1)[0]
    body = source.split("object GenreThemes", 1)[1]
    name = THEMES[theme_id]
    block = re.search(r"    val %s =\n(.*?)(?=\n    val (?:%s) =\n|\n}\n)" % (name, "|".join(THEMES.values())), body, re.S)
    if not block:
        raise ValueError(f"GenreThemes.{name} not found")
    roles = re.search(r"GenreRoles\((.*?)\n\s*\)", block.group(1), re.S)
    if not roles:
        raise ValueError(f"GenreThemes.{name} has no GenreRoles block")
    found = dict(re.findall(r"(\w+) = " + COLOR, roles.group(1)))
    missing = [role for role in ROLES if role not in found]
    if missing:
        raise ValueError(f"GenreThemes.{name}'s roles lack {', '.join(missing)}")
    slots, seen = [], set()
    for role in ROLES:
        slots.append(f"{role}=#{found[role]}")
        seen.add(found[role])
    for fixed_name, value in re.findall(r"val (\w+) = " + COLOR, fixed_block):
        if value not in seen:
            slots.append(f"fixed{fixed_name}=#{value}")
            seen.add(value)
    for i, value in enumerate(re.findall(COLOR, block.group(1))):
        if value not in seen:
            slots.append(f"{name.lower()}{i}=#{value}")
            seen.add(value)
    return slots


def main(argv: list[str]) -> int:
    if len(argv) != 1 or argv[0] not in THEMES:
        print(__doc__.strip().splitlines()[-1], file=sys.stderr)
        return 2
    try:
        slots = design_colors(argv[0], THEME_KT.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        print(f"theme_colors: {error}", file=sys.stderr)
        return 1
    print(" ".join(f"--design-color {slot}" for slot in slots))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
