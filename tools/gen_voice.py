#!/usr/bin/env python3
"""Make narration tracks with ElevenLabs' Eleven v4 from a story's tagged scripts (2026-11-29).

    python3.11 -I -B tools/gen_voice.py --check                           # the scripts' words against docs/content
    python3.11 -I -B tools/gen_voice.py scifi-arcology-nine --dry-run     # what would be sent
    python3.11 -I -B tools/gen_voice.py scifi-arcology-nine               # make the tracks that are missing
    python3.11 -I -B tools/gen_voice.py scifi-arcology-nine console-cut --force
    python3.11 -I -B tools/gen_voice.py --voices                          # the account's voices and their ids
    python3.11 -I -B tools/gen_voice.py scifi-arcology-nine --narrator    # the voices that read this story's texts before
    python3.11 -I -B tools/gen_voice.py --self-test

The scripts are docs/voice/<storyId>.json: the console's text, word for word, with v4's audio tags in square brackets. A track
whose words don't match the story's text is refused, so a voice never reads something the console doesn't show.

The key is ELEVENLABS_API_KEY, from the environment or else from the repo root's .env, which git ignores and
`elevenlabs onboard init` writes; it's never printed or put in a tracked file. The voice is --voice, else the script's
"voice" (a Voice Library id, which isn't secret), else ELEVENLABS_VOICE_ID. The script's "effects" are ElevenLabs' audio
effects, e.g. {"filter_preset_id": "old_radio"}, which don't change a request's cost. Each track is one request, which costs the account characters; --voices and --narrator only read. The files are mp3 at 44.1 kHz, 128 kbps, in
app/src/main/assets/voice/<storyId>/<track>.mp3 (Git LFS); one that's already there stays unless --force.

v4 reads tags, punctuation, ellipses and capitals; it has no SSML and no style or speed setting. Stdlib only.
"""

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENV_FILE = ROOT / ".env"
SCRIPTS = ROOT / "docs" / "voice"
STORIES = ROOT / "docs" / "content" / "stories"
VOICES = ROOT / "app" / "src" / "main" / "assets" / "voice"
MODEL = "eleven_v4"
API = "https://api.elevenlabs.io"
URL = API + "/v1/text-to-speech/{voice}?output_format={format}"
FORMAT = "mp3_44100_128"
KEY, VOICE = "ELEVENLABS_API_KEY", "ELEVENLABS_VOICE_ID"
TIMEOUT_S = 180


def env_values(text):
    """An env file's values: NAME=value lines, with an optional `export` and quotes; blank lines and # comments don't count."""
    out = {}
    for line in text.splitlines():
        name, eq, value = line.strip().removeprefix("export ").partition("=")
        if eq and name.strip() and not name.lstrip().startswith("#"):
            value = value.strip()
            if len(value) > 1 and value[0] == value[-1] and value[0] in "\"'":
                value = value[1:-1]
            out[name.strip()] = value
    return out


def setting(name):
    """A value from the environment, or else from the repo's .env."""
    value = os.environ.get(name, "").strip()
    if not value and ENV_FILE.is_file():
        value = env_values(ENV_FILE.read_text(encoding="utf-8-sig")).get(name, "")
    return value


def api_key():
    return setting(KEY) or sys.exit(f"no {KEY} in the environment or {ENV_FILE.name}: run `npx -y @elevenlabs/cli@latest onboard init`")


def get(path, key):
    """A read of ElevenLabs' API, as JSON."""
    try:
        with urllib.request.urlopen(urllib.request.Request(API + path, headers={"xi-api-key": key}), timeout=TIMEOUT_S) as reply:
            return json.load(reply)
    except urllib.error.HTTPError as e:
        sys.exit(f"{path.partition('?')[0]}: ElevenLabs answered {e.code}: {e.read().decode('utf-8', 'replace')[:400]}")
    except urllib.error.URLError as e:
        sys.exit(f"{path.partition('?')[0]}: {e.reason}")


def list_voices():
    voices = get("/v1/voices", api_key())["voices"]
    for v in sorted(voices, key=lambda v: (v.get("category", ""), v["name"])):
        labels = ", ".join(str(x) for x in (v.get("labels") or {}).values())
        print(f"{v['voice_id']}  {v.get('category', '?'):12} {v['name']}{f'  ({labels})' if labels else ''}")
    print(f"{len(voices)} voices")


def narrators(items, wanted):
    """The tracks of a story found in the account's history, as (track, voice name, voice id, model), newest first."""
    by_text = {normal(text): track for track, text in wanted.items()}
    found = [(by_text.get(normal(i.get("text") or "")), i.get("voice_name"), i.get("voice_id"), i.get("model_id")) for i in items]
    return [f for f in found if f[0]]


def find_narrator(story_id):
    """Which of the account's voices read this story before. Only its own lines are printed, nothing else in the history."""
    story = json.loads((STORIES / f"{story_id}.json").read_text(encoding="utf-8"))
    key, after, items = api_key(), "", []
    while True:
        page = get(f"/v1/history?page_size=1000&source=TTS{after}", key)
        items += page.get("history", [])
        if not page.get("has_more") or not page.get("last_history_item_id"):
            break
        after = "&start_after_history_item_id=" + page["last_history_item_id"]
    found = narrators(items, texts(story))
    for track, name, voice, model in found:
        print(f"{track}: {name}  {voice}  {model}")
    print(f"{len(found)} of {len(items)} past generations read this story's texts")


def normal(text):
    """Text as it's compared: straight quotes, single spaces, none just inside a quote."""
    text = text.replace("“", '"').replace("”", '"').replace("’", "'")
    text = re.sub(r"\s+", " ", re.sub(r"\[[^\]]*\]", " ", text)).strip()
    return re.sub(r'" (?=\S)', '"', re.sub(r'(?<=\S) "', '"', text))


def texts(story):
    """The console's text for each voice track of a story."""
    out = {"intro": story["setting"]["intro"], "epilogue": story["epilogue"]["text"]}
    if "gate" in story:
        out["gate-offer"], out["gate"] = story["gate"]["offer"], story["gate"]["outcome"]
    if "prelude" in story:
        out["prelude"] = story["prelude"]["text"]
    if "breach" in story:
        out["breach-offer"], out["breach"] = story["breach"]["offer"], story["breach"]["outcome"]
    if "console" in story:
        out["console-offer"], out["console-cut"], out["console-win"] = (story["console"][k] for k in ("offer", "cut", "win"))
    for scene in story["scenes"]:
        out[scene["id"]] = scene["situation"]
        for option in scene["options"]:
            out[option["id"]] = option["outcome"]
    return out


def problems(script, wanted):
    """What keeps a story's scripts from being read: an unknown track, or words that aren't the console's."""
    out = []
    for track, tagged in script["tracks"].items():
        if track not in wanted:
            out.append(f"{track}: the story has no such text")
        elif normal(tagged) != normal(wanted[track]):
            out.append(f"{track}: its words aren't the console's\n  script:  {normal(tagged)}\n  console: {normal(wanted[track])}")
    return out


def load(story_id):
    script = json.loads((SCRIPTS / f"{story_id}.json").read_text(encoding="utf-8"))
    story = json.loads((STORIES / f"{story_id}.json").read_text(encoding="utf-8"))
    return script, texts(story)


def request(script, track, key, voice):
    body = {"text": script["tracks"][track], "model_id": script.get("model", MODEL), "voice_settings": script.get("settings", {})}
    for field, name in (("seed", "seed"), ("effects", "audio_effects")):
        if field in script:
            body[name] = script[field]
    return urllib.request.Request(
        URL.format(voice=voice, format=FORMAT),
        data=json.dumps(body).encode("utf-8"),
        headers={"xi-api-key": key, "Content-Type": "application/json", "Accept": "audio/mpeg"},
        method="POST",
    )


def is_mp3(data):
    return len(data) > 1000 and (data[:3] == b"ID3" or (data[0] == 0xFF and data[1] & 0xE0 == 0xE0))


def check():
    bad = 0
    for path in sorted(SCRIPTS.glob("*.json")):
        script, wanted = load(path.stem)
        found = problems(script, wanted)
        print(f"{path.stem}: {len(script['tracks'])} tracks, {'ok' if not found else 'PROBLEMS'}")
        for p in found:
            print("  " + p)
        bad += len(found)
    return bad


def self_test():
    assert normal('[low] He said, [whispers] “Go.”') == normal('He said, "Go."')
    assert normal('[a] One. [b] "Two." [c] Three.') == normal('One. "Two." Three.')
    assert normal("One. Two.") != normal("One. Too.")
    story = {
        "setting": {"intro": "i"}, "epilogue": {"text": "e"}, "console": {"offer": "o", "cut": "c", "win": "w"},
        "scenes": [{"id": "s1", "situation": "sit", "options": [{"id": "s1-a", "outcome": "out"}]}],
    }
    wanted = texts(story)
    assert wanted == {"intro": "i", "epilogue": "e", "console-offer": "o", "console-cut": "c", "console-win": "w", "s1": "sit", "s1-a": "out"}
    assert problems({"tracks": {"s1": "[x] sit"}}, wanted) == []
    assert len(problems({"tracks": {"s1": "sat", "s9": "?"}}, wanted)) == 2
    r = request({"tracks": {"s1": "[x] sit"}, "settings": {"stability": 0.5}}, "s1", "k", "v")
    assert r.full_url == "https://api.elevenlabs.io/v1/text-to-speech/v?output_format=mp3_44100_128"
    assert json.loads(r.data) == {"text": "[x] sit", "model_id": "eleven_v4", "voice_settings": {"stability": 0.5}}
    r = request({"tracks": {"s1": "sit"}, "effects": {"filter_preset_id": "old_radio"}, "seed": 7}, "s1", "k", "v")
    assert json.loads(r.data)["audio_effects"] == {"filter_preset_id": "old_radio"} and json.loads(r.data)["seed"] == 7
    values = env_values('# a comment\nA=1\nexport B = "two"\n\nC=\'3=3\'\n#D=4\nE\n')
    assert values == {"A": "1", "B": "two", "C": "3=3"}
    history = [{"text": "[low] Sit.", "voice_name": "N", "voice_id": "v", "model_id": "m"}, {"text": "other", "voice_id": "w"}, {}]
    assert narrators(history, {"s1": "Sit.", "s2": "Stand."}) == [("s1", "N", "v", "m")]
    assert is_mp3(b"ID3" + bytes(2000)) and is_mp3(b"\xff\xfb" + bytes(2000)) and not is_mp3(b'{"detail"') and not is_mp3(b"")
    print("self-test ok")


def make(args):
    script, wanted = load(args.story)
    found = problems(script, wanted)
    if found:
        sys.exit("\n".join(found))
    tracks = args.tracks or list(script["tracks"])
    unknown = [t for t in tracks if t not in script["tracks"]]
    if unknown:
        sys.exit(f"no script for {', '.join(unknown)}")
    folder = VOICES / args.story
    todo = [t for t in tracks if args.force or not (folder / f"{t}.mp3").exists()]
    for t in tracks:
        print(f"{t}: {len(script['tracks'][t])} characters{'' if t in todo else ' (already there, kept)'}")
    if args.dry_run or not todo:
        return
    key, voice = api_key(), (args.voice or script.get("voice") or setting(VOICE)).strip()
    if not voice:
        sys.exit(f'give the narrator\'s voice id: --voice, the script\'s "voice", or {VOICE} (--voices lists the account\'s)')
    folder.mkdir(parents=True, exist_ok=True)
    for t in todo:
        try:
            with urllib.request.urlopen(request(script, t, key, voice), timeout=TIMEOUT_S) as reply:
                data = reply.read()
        except urllib.error.HTTPError as e:
            # The reply says what was wrong (a bad voice id, no access to the model); the key is never in it.
            sys.exit(f"{t}: ElevenLabs answered {e.code}: {e.read().decode('utf-8', 'replace')[:400]}")
        except urllib.error.URLError as e:
            sys.exit(f"{t}: {e.reason}")
        if not is_mp3(data):
            sys.exit(f"{t}: the reply isn't an mp3 ({len(data)} bytes)")
        (folder / f"{t}.mp3").write_bytes(data)
        print(f"wrote {folder / (t + '.mp3')} ({len(data) // 1024} KB)")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("story", nargs="?")
    parser.add_argument("tracks", nargs="*")
    parser.add_argument("--voice", help=f"the voice id (else {VOICE})")
    parser.add_argument("--force", action="store_true", help="make tracks that are already there again")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--voices", action="store_true", help="list the account's voices")
    parser.add_argument("--narrator", action="store_true", help="the voices that read this story's texts before")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    if args.check:
        sys.exit(1 if check() else 0)
    if args.voices:
        return list_voices()
    if not args.story:
        parser.error("a story id is needed")
    if args.narrator:
        return find_narrator(args.story)
    make(args)


if __name__ == "__main__":
    main()
