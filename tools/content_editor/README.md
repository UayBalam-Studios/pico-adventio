# Adventio content editor

A local web page for editing Adventio's stories, companions and clip media. It is modelled on Dreadpick's `tools/editor`. It needs Python 3.11 only (standard library), with no npm, no build and no ffmpeg.

```
python3.11 -I -B tools/content_editor/serve.py
```

This opens `http://127.0.0.1:8766/`. In the Claude desktop app you can also start `content-editor` from `.claude/launch.json`.

| Flag | What it does |
| --- | --- |
| `--port N` / `--strict-port` | Choose the port (default 8766). Without `--strict-port`, the next free port is used. |
| `--no-browser` | Don't open a browser. |
| `--root DIR` | Edit another checkout or a scratch copy of this repo. |
| `--check` | Check content, derived files and clips, then exit (exit 1 on problems). |
| `--sync [--mirror]` | Rewrite `docs/video/shotlist.csv` and `pending-clips.txt`. With `--mirror`, also copy `docs/content` over the app's copy. |
| `--lan` | Also serve other computers on the local network (see "Use it from another computer"). |

`python3.11 -I -B tools/content_editor/shotlist.py --self-test | --write` is the PRD's `clips.py shotlist`. `tools/clips.py check` builds its per-clip report from this editor's modules, so the two never disagree; its tests are in `tests/test_clips_cli.py`.

Art isn't managed here: drop the PNGs in by hand as `app/src/main/assets/art/companions/<companionId>.png` and `app/src/main/assets/art/genres/<GENRE_ID>.png` (exact names, PRD §6.10).

## What it does

**Stories**
- Edit every field. Each one has a live `n/max` counter, and problems show on the field itself.
- Shot-brief fields sit in collapsed sections, each with a preview of the full brief the studio gets.
- Choose the six props and their yaw, and each scene's losing card.
- Use New, Duplicate and Delete, and Mark reviewed, which removes a draft note.

**Companions**
- Edit them, and add, delete or reorder them. The order is the app's order.
- The ability fields follow the kind: REVEAL has no rescue line or rescue clip, and only GAMBLE has a fail line.

**Clips**
- Every clip of the saved content, with its thumbnail, status, timing, brief and checks.
- **Add or replace a video:** pick or drop an `.mp4` or `.mov`. While it uploads, the browser makes the 640×360 JPEG thumbnail from its first frame. If the browser can't decode the video (HEVC or ProRes), it asks for an image instead.
- **Thumbnails:** replace one with any image (centre-cropped to 16:9), or re-capture it from the video.
- **Other actions:** preview a clip, remove its final media, and move unused files to the trash.
- **Checks shown:**
  - a fragmented MP4, which plays but which the app can't time, so its thumbnail stays up;
  - a codec other than H.264;
  - a picture that isn't 16:9;
  - a Git LFS pointer instead of the video;
  - the duration against the target (information only).

**Saving**
- One Save writes the change to `docs/content` and to the app's byte-identical copy.
- It also regenerates `docs/video/shotlist.csv` and `docs/video/pending-clips.txt`.
- If anything will be deleted or moved to the trash, Save shows a summary and asks first.
- Clip changes apply immediately, and update the pending list themselves.

## Files it writes

| File | When |
| --- | --- |
| `docs/content/companions.json`, `docs/content/stories/<id>.json` and the same files under `app/src/main/assets/content/` | Save, byte-identical, as `json.dumps(…, indent=2, ensure_ascii=False)` + LF |
| `docs/video/shotlist.csv` | Save and `--sync` (PRD §6.5 formula; CRLF, like the studio's v1.4 file) |
| `docs/video/pending-clips.txt` | Save, every clip change, and `--sync`; `ClipCompletenessTest` checks it |
| `app/src/main/assets/video/<story>/` and `…/companions/<id>/` | Clip changes, and the placeholder stills drawn by `tools/gen_placeholder_stills.ps1` |
| `.content-editor/staging/`, `.content-editor/trash/` (gitignored) | Uploads waiting to be applied; replaced or deleted media |

It never edits `genres.json`, the prop catalog, the Kotlin sources or git.

Ids are fixed after the first save, because they name the media folders and key saved progress. To rename something, duplicate it and delete the original.

Nothing is deleted outright: replaced and deleted media move to `.content-editor/trash/`, and Empty trash in the Clips tab clears it.

## Rules it checks

`validate.py` runs on the server for every edit; the page only counts characters.
- **The app's rules:** it mirrors `ContentValidator`. Length limits come from `ContentLimits.kt`, read at start-up, along with the slots, the ability kinds and the debug probe's clip paths. If a Kotlin source changes shape, the editor refuses to start rather than guess.
- **Stricter rules:**
  - text can't be empty or contain line breaks;
  - scene and option ids are exactly `s1`…`s3` and `s1-a`…`s3-c`;
  - ids are slugs;
  - a GUARD companion has no fail line.
- **Shot briefs (PRD §6.5):** at most 450 characters, and no deny-list word in any field a brief is built from.
- **Warnings:** more than 4 companions or more than 3 stories in a genre gets cramped in the lobby.

`realFiles_pass` in `:core:test` stays the final word, so run `gradlew testDebugUnitTest :core:test` after editing.

## Use it from another computer

```
python3.11 -I -B tools/content_editor/serve.py --lan
```

With `--lan` the editor listens on every network interface and prints the addresses to open on the other computer, for example:

```
On your network (anyone on it can edit while this runs):
  http://192.168.86.24:8766/   or   http://DESKTOP-5TJUTC6:8766/
  other address of this computer: http://192.168.56.1:8766/
```

- **Which address:** the first one is the computer's default network (its Wi-Fi or Ethernet). The "other" ones belong to virtual adapters (VirtualBox, Hyper-V) and only reach virtual machines. The name works where the network resolves computer names.
- **No key:** anyone on the network who opens the address can edit content and move clips to the trash, just as you can on this computer. Use it on a network you trust, and stop the server (Ctrl+C) when you're done. It is plain HTTP, so don't use it on a public network.
- **What still protects it:** the per-run token and the Origin check stop other websites from sending edits through a browser, and the Host check (this computer's addresses and name only) stops DNS rebinding.
- **Two people at once:** a save refuses to overwrite files someone else changed since you loaded them (409), so reload and redo the edit.
- **Windows setup, once:**
  1. Settings → Network & internet → Wi-Fi (or Ethernet) → your network → Network profile type: **Private**. On a Public network, Windows Firewall blocks the other computer.
  2. The first `--lan` start makes Windows ask whether Python may use the network. Tick **Private networks** only. If the prompt was dismissed, allow `python.exe` from `%APPDATA%\uv\python\cpython-3.11.13-windows-x86_64-none\` under Windows Security → Firewall & network protection → Allow an app through firewall.
- In the Claude desktop app, `content-editor-lan` in `.claude/launch.json` starts it the same way.

## Safety
- **Server:** it binds `127.0.0.1` only (every interface with `--lan`) and answers only Host headers naming this computer: `127.0.0.1`, `localhost`, and with `--lan` its network addresses and name. That defeats DNS rebinding.
- **Requests:** every API call needs the per-run token from the page, and POSTs from another origin are refused.
- **Paths:** file paths are built on the server from known clip ids; static files and media can't escape their folders.
- **Writes:** each write is atomic (a temp file, then replace). A save that fails part-way restores every file it already wrote.
- **Media:** responses read at most 2 MiB and close the file before sending, so Windows can still replace the file.

## Tests

```
python3.11 -I -B -m unittest discover -s tools/content_editor/tests -t tools/content_editor -v
```

The tests run against throwaway copies of the frozen fixtures in `core/src/test/resources/fixtures/`, and use a fake stills runner.
