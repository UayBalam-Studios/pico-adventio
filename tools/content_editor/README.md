# Adventio content editor

A local web page for editing Adventio's stories, companions, lobby props, clip media, art and prop models. It is modelled on Dreadpick's `tools/editor`. It needs Python 3.11 only (standard library), with no npm, no build and no ffmpeg. The 3D views (the Props tab's, and the props preview on the Stories and Lobby tabs) use three.js, which is vendored (see "Third-party code").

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

## What it does

**Stories**
- Edit every field. Each one has a live `n/max` counter, and problems show on the field itself.
- Shot-brief fields sit in collapsed sections, each with a preview of the full brief the studio gets.
- **Difficulty** (next to Genre): Easy, Normal or Hard. It's the story's own since 2026-10-20 (the lobby no longer asks), and it sets the ability uses, the hints and Hard's timer. A file without one is Normal.
- **Hidden from players** (2026-11-27): the app leaves the story out of the lobby. It stays here, in the checks, in the shot list and in the app's files. Save writes `"hidden": true` after `difficulty`, and nothing when it's shown. The sidebar tags a hidden story, and a hidden genre's heading, `hidden`.
- **Choices:** a scene has 2 or 3. **Remove** (on each choice while a scene has 3) takes one out; on Save its clip and thumbnail move to the trash and its placeholder still is deleted. **+ Add choice** (while a scene has 2) brings one back under the free letter, and Save draws its placeholder still. The other choices keep their ids (`s1-a` and `s1-c` stay when `s1-b` goes), so their clips stay theirs. A letter removed since the last save stays taken until you save.
- **Losing cards:** tick "Losing?" on one or two of a scene's choices; every scene needs a safe card and a losing card.
- **Hold the Gate** (2026-11-27): an optional mini-game between two scenes, in its own card after the Prelude card. After the scene it follows, the player holds the barred castle gate against a battering ram; a win goes on to the next scene, and a loss ends the story, whoever the companion is (2026-11-28).
  - **+ Add Hold the Gate** adds one after the first scene, and **After scene** picks any of the story's scenes. The card holds the console's offer, the shot brief of its offer clip (`breach-offer`), the outcome when the gate is breached and the shot brief of its loss clip (`breach`), each with its counter (300, 170, 260 and 170, `ContentLimits.kt`'s `BREACH_*`). **Remove Hold the Gate** takes it out.
  - Save writes it as `"breach": {"kind": "BREACH", "after", "offer", "offerVideo", "outcome", "video"}`, in that order, after `prelude`, and leaves it out when there's none.
  - The shot list puts its two clips right after the chosen scene's choices: `breach-offer` framed and timed like a scene's clip, `breach` like a losing choice's. The Clips tab shows them there, each with its voice track (`voice/<story>/breach-offer.mp3`, `breach.mp3`). Save draws no placeholder stills for them (`tools/gen_placeholder_stills.ps1` doesn't list them, as for a gate's and a prelude's clips), so `--check` reports them until each has a thumbnail. Removing the block leaves their media in place, under Unused media.
- **The Last Word** (2026-11-29): an optional mini-game after a scene, in its own card after Hold the Gate's. That scene's safe choice leads to it.
  - The card holds the console's offer, the cut between the game's two parts (it says why the glass can be broken) and the win, each with its clip's shot brief, and the losing choice its loss plays.
  - Save writes it as `"console": {"kind": "STOPWORD", "after", "offer", "offerVideo", "cut", "cutVideo", "win", "winVideo", "lose"}`, in that order, after `breach`, and leaves it out when there's none.
  - The shot list puts its three clips after the chosen scene's choices: `console-offer` and `console-cut` framed and timed like a scene's clip, `console-win` like a safe choice's. Each has a voice track.
- Choose the props in the six window slots and their yaw, and see them in the **3D preview** beside the picker (see "3D preview"). A story has up to 16 props (2026-10-28): the Room card's **+ Add prop** stands more, only in the room.
- **Swinging props move during** (2026-10-22): tick the moments (Intro, Scene 1–3, Epilogue) when the story's swinging props move, such as the bell tower's bell. A prop swings once the Props tab gives it a swing. The ticks are saved as `swingDuring`, in that order, and left out when none is ticked; the props hang still at other times, on the results and with Reduce Motion.
- **Room** (branch `room-stage-props`, 2026-10-26): where the story's props stand around your room while it plays in Full Space, and the props that stand only there (see "Room card").
- **Music** (2026-10-28): the story's score, which loops in the app from the introduction through the results and dips while the narration reads.
  - Pick one of the scores in `app/src/main/assets/music/`, or none, and play it in the card; stories can share one. Save writes the pick as `music`.
  - **Add a score…** saves it as `music/<name>.mp3`, its name made from the file's (`Stone_Against_Sky.mp3` → `stone_against_sky`), and picks it for that list. An `.mp3` dropped on the card is added the same way and becomes the score of a story that has none. A score of that name is replaced after you confirm, and the old file goes to the trash.
  - **Opening music** (2026-11-26): another score for the story's opening. In the app it plays from the introduction through the gate, then crossfades into the score at the prelude (or scene 1). Save writes it as `openingMusic`, left out for none.
  - The list under the pick shows every score with its length and the stories that use it. A score no story uses can be deleted (to the trash), and a file no story can name (wrong case, not an `.mp3`) can be moved to the trash.
  - The list is read when the page loads and after a Save; reload to see a score added outside the card.
- Use New, Duplicate and Delete, and Mark reviewed, which removes a draft note.

**Companions**
- Edit them, and add, delete or reorder them. The order is the app's order.
- The entrance line (`presentation`) isn't shown in the app since the entrance beat was removed (2026-10-20); it stays in `companions.json` in case the beat comes back.
- The ability fields follow the kind (the human's decisions, 2026-11-28):
  - **REVEAL** marks a losing card. It has no rescue line.
  - **GUARD** is called from the console before a pick. If the pick is a losing card, the companion takes the fall at the flip and the player picks again. Its rescue line follows the console's "{name} took the fall with {ability}." Only GUARD has one.
  - **TIME** buys 15 seconds in the timed mini-games: more time in the gate's countdown, a shorter hold at the breach. It has no rescue line.
  - Nobody rescues after a danger: a lost gate, breach or ballista, or a losing pick GUARD didn't catch, ends the story. GAMBLE is gone with its 50/50 rescue, and Save drops an old `failLine`.
- Companions have no clips (descoped 2026-10-19): the scene's clip keeps holding while GUARD takes the fall. So there are no look, equipment or rescue briefs, and Save drops the old `visual`, `equipment.visual` and `ability.videoCue` fields.

**Lobby**
- **Genres** (2026-11-27): tick a genre to hide it. The app then leaves it and all its stories out of the lobby. Each row says what the Genre page shows of it: its stories, or Coming soon when it has none shown. Save writes `"hidden": true` on that genre in `genres.json` (the only change the editor makes there), and nothing when it's shown.
- The props that stand around the screen on the Title, the setup steps and Settings (`lobby.json`). A story's props replace them while it runs, and they come back in the lobby.
- The same six-slot picker as a story's props (asset and facing per slot, up to 6), with the same rules and the same 3D preview, with the screen region as glass (the app hides the video in the lobby). Every lobby prop has a slot: the lobby has no room. Their triangles are on the Props tab.
- The lobby has no moments, so its props never swing.

**Clips**
- Every clip of the saved content, with its thumbnail, status, timing, brief and checks.
- **Timing** says "once" for every clip (2026-11-27): the app plays each clip once, then holds its last frame and fades it to gray, so a clip needn't loop seamlessly. The shot list's `loop` column reads "no".
- **Add or replace a video:** pick or drop an `.mp4` or `.mov`. While it uploads, the browser makes the 640×360 JPEG thumbnail from its first frame. If the browser can't decode the video (HEVC or ProRes), it asks for an image instead.
- **Thumbnails:** replace one with any image (centre-cropped to 16:9), or re-capture it from the video.
- **Other actions:** preview a clip, remove its final media, and move unused files to the trash.
- **Voice** (2026-10-27): each clip's beat may have a voice track that reads its text aloud in the app: the intro, a gate's offer (`gate-offer`) and its loss (`gate`), a prelude, a scene's situation, a choice's outcome, a breach's offer (`breach-offer`) and its loss (`breach`), the epilogue.
  - **Add voice…** (or drop an `.mp3` on the tile) saves it as `app/src/main/assets/voice/<story>/<clip name>.mp3`, whatever the file was called; **Replace voice…** moves the old one to the trash, and **Remove voice** too.
  - The tile shows its length, bitrate and channels and plays it. In the app a track plays once (its clip may already hold its last frame meanwhile, 2026-11-27); Continue, or a card pick for a scene, stops it.
  - Deleting a story moves its voice folder to the trash on Save, and removing a choice its track.
  - An `.mp3` in `voice/` that no clip names is listed under Unused media.
- **Checks shown:**
  - a fragmented MP4, which plays but which the app can't time, so its thumbnail stays up;
  - a codec other than H.264;
  - a picture that isn't 16:9;
  - a Git LFS pointer instead of the video;
  - the duration against the shot list's range, from the PRD's length up to 10 s (information only).

**Art** (PRD §6.10)
- A card per companion portrait and genre image. The app shows `art/companions/<companionId>.png` and `art/genres/<GENRE_ID>.png` when the names match exactly, and its placeholder art otherwise.
- **Upload or drop any image** (PNG, JPEG, WebP…): the page crops it to the middle square, shrinks it to the size the app draws (1024 px for portraits, 600 px for genre images; it never enlarges) and saves a PNG. The dialog shows the result, and a portrait also as the console's round avatar.
- **Remove** puts the placeholder art back. Misnamed or unused files are listed with Move to trash.
- The companion editor shows the portrait beside the name, with a Portrait button to this tab. Deleting a companion moves its portrait to the trash on Save.

**Props** (PRD §6.6, FR-24)
- The prop catalog (`app/src/main/assets/props/catalog.json`) and its models. The app loads `props/<id>.glb` when it's there and the `PH_<id>.glb` placeholder otherwise.
- **3D view:** the model on a grid, a gold line at 1.0 unit, the pivot, the catalog's half-width as a blue ring, and an arrow along +Z, where the viewer stands at yaw 0. Drag to orbit, scroll to zoom. It reads Draco, meshopt and KTX2 (Basis) models, like the headset.
- **Upload or drop a `.glb`** (binary glTF with everything embedded). The app scales every prop as if the model were 1.0 unit tall with its pivot at the bottom center, so the server fits the upload to that:
  - it adds one root node (`adventio_normalize`) with the scale and offset; the meshes, textures and binary chunk stay byte for byte;
  - the dialog shows the numbers as exported and as fitted, and the fitted model in 3D;
  - **Facing** turns it 90°, 180° or 270° about the vertical so its front faces the arrow; the turn goes into the same kind of root node.
- **Apply** writes `props/<id>.glb` and sets the catalog's `halfWidthFrac` to the measured value (rounded up), and the display height if you changed it.
- **Back to placeholder** moves the final model to the trash and restores the placeholder's width. **Set height** changes the display height (dp, before the fit rule).
- **Swing** (2026-10-22): pick a part of the model (its named nodes), how far it swings each way (up to 45°) and how long a swing there and back takes (1–10 s); **Set swing** writes `"swing": {"part", "degrees", "periodS"}` into the entry, and "— none —" removes it. Like the app, the part pivots on the top centre of its own bounds and swings toward and away from you (the model's x axis); the 3D view shows it, with a gold dot on the hinge. A part must be in the model the app loads (the final one, else the placeholder), and a model split into parts (Tripo's segmentation, Blender) has one node per part. Each story picks when it moves.
- **Effect** (2026-10-26): pick a Spatial Editor particle effect from the bundles in `app/src/main/assets` (`<name>.bundle`, packed with `pico-cli editor pack`); **Set effect** writes `"effect": "<name>"` into the entry, and "— none —" removes it. The app puts the bundle's scene `<name>` under each copy of the prop, at its base and scale, so an effect is made around a 1.0-unit-tall prop standing at the origin. This page can't play PICO particles, so neither 3D view draws it.
- **Display** (2026-11-09): pick the prop's screens, a material of its model, from the bundles in `app/src/main/assets` named like one of the model's materials; **Set display** writes `"display": "<name>"` into the entry, and "— none —" removes it. In every copy of the prop the app swaps that material for the shader graph of the same name in `<name>.bundle` (scene `<name>`, packed with `pico-cli editor pack`): its picture zooms, and it switches off when a won story reaches its epilogue. Arcology Nine's tower uses `a9_display`, Nine's eye. The 3D views show the model's own material, a still picture.
- **Shared models** (2026-10-26): props may share a model file (`enchanted_pine_tree` is `pine_tree.glb` with the fireflies). The Model card says which props share it. A new model for one changes it for all of them, and their widths follow. Back to placeholder isn't offered for a shared model, and Delete prop keeps the files another prop uses.
- **+ New prop** adds a catalog entry with your model and no placeholder (the app's `ph` is optional). **Delete prop** works once no story uses it.
- **Checks shown:**
  - from the PICO 6.1 loader's rules: a required glTF extension it doesn't support, points or lines, separate `.bin` or texture files, cameras, lights, skins, STEP animation, a Git LFS pointer;
  - a final model that isn't fitted, or a catalog width under the model's;
  - a swing whose part isn't in the model, or whose angle or period is out of range; two parts with the swing's name (the app swings the first);
  - an effect whose name isn't `ContentValidator`'s `EFFECT_NAME` (lower-case letters, digits and underscores), or that has no bundle in the app's assets (`PropFilesTest` fails then);
  - a display whose name isn't `EFFECT_NAME`, that has no bundle in the app's assets, or that isn't the name of one of the model's materials (`PropFilesTest` fails then);
  - each placement's FR-24 fit with the shipped probe answers: under 0.6, or taller than the window, fails `PropPlannerAllStoriesTest`. A room-only prop (2026-10-28) is listed as `ROOM_<k>` with no fit, since nothing bounds it in the room;
  - files over 10 MB, textures over 2048 px, and each story's triangles against the PRD's 60k gate, room-only props included.
- Catalog and model changes apply at once, not with Save, and the stories' prop pickers list new props straight away.

**Saving**
- One Save writes the change to `docs/content` and to the app's byte-identical copy.
- It also regenerates `docs/video/shotlist.csv` and `docs/video/pending-clips.txt`.
- If anything will be deleted or moved to the trash, Save shows a summary and asks first.
- Clip changes apply immediately, and update the pending list themselves.

**3D preview** (Stories and Lobby, 2026-10-21)
- Shows a story's or the lobby's props around the theater window at real scale. The window stands 1.75 m in front of you at eye height in a neutral room, as PICO opens it.
- The screen shows the story's intro thumbnail (or its labeled still), with the console's glass below. An unsaved story's screen stays dark until you save it.
- A story's screen and console take its genre's UI theme corners, as in the app (2026-10-23): fantasy 31 and 42 dp, sci-fi 9 and 10, action 6 and 10. The Lobby keeps the lobby's 43 and 64. The editor reads them from `UiTheme.kt` and UiConfig's `<THEME>_CONSOLE_CORNER_DP`.
- It follows the picker as you edit: a new asset or yaw redraws that slot at once.
- **Placement uses the app's own rules and numbers**, read from the Kotlin sources: the slot table, the ground line, FR-24's width fit, and the depth fit that keeps every prop inside the window's box (`PropPlanner.depthFit`).
  - Like the app, it measures each placed prop as the box around the model's own box corners (PICO's `getVisualBounds`), then moves it forward or back, shrinking only a prop deeper than the box.
  - "As the app will log it", under the legend, gives the `prop_depth_fit` and `prop_bounds` lines the app will log. For the Sunlit Grove, Rukul's Wrath and the lobby they matched the emulator's log exactly (`docs/evidence/scene-preview/`).
- **Cut at the window** cuts props at the window's box (2112 × 1370 dp around the window's centre, and from the window plane to 640 dp in front, 512 mm at 0.8 mm per dp), as PICO does. **Window box** draws that box.
- **Eye**, **Side** and **Top** move the camera; drag to orbit. The mouse wheel zooms after you click in the view, so scrolling the page over it still scrolls the page.
- **Legend:** each slot's asset, yaw, width fit (red under 0.6), how far the depth fit moved or shrank it, and whether its real geometry crosses a wall of the box (PICO cuts it there). A story's room-only props don't stand around the window; a line under the table counts them, and the log line's `skipped=` too.
- **Swing** (stories only, 2026-10-22): a prop with a swing has its part hung on a hinge as the app does, and the toggle runs the motion: the parts ease in, swing their angle and period with each further bell a step behind (the app's `SWING_PHASE_STEP`), and ease back to rest when you untick it. The legend gives each swing, warns when one reaches past a wall of the window's box at either end, and says when the story's ticked moments make it swing in the app. The log lines add the app's `prop_swing_rig`. PICO doesn't document its tween's ease-in-out curve, so the preview eases with a cosine: the same ends, a close middle.
- **Effects** (2026-10-26): a prop's Spatial Editor effect isn't drawn; the legend names it.
- **What isn't simulated:**
  - PICO's lighting (the preview uses a soft room light);
  - PICO particle effects;
  - the console's exact height (it follows its text in the app: about 350 dp in a story, 300 on the Title);
  - the player moving or resizing the window;
  - the headset's view.
- **Window / Room** (stories only, 2026-10-26): Room stands the story's props as they stand in Full Space instead, room-only props included: on an open floor at their room spots (see "Room card") and the room's size, with nothing cut. The floor shows the wedge the window draws over, the line props stay ahead of, and where you stand with the clearance the app keeps. **Top** looks down on the whole floor. In the app the window draws over any prop between you and the screen or the console; the preview draws by depth, and its legend flags those props.
- `window.__adventioScene.report()` in the browser's console returns what the preview placed.

**Room card** (Stories, branch `room-stage-props`, 2026-10-26)
- While a story plays, its props stand on your real floor around the theater window, in a PICO Stage in Full Space with passthrough, at `RoomConfig.SCALE` (2.5×) their window size. The card is a plan of that floor seen from above: the screen at the top, you at the bottom 1.75 m away (where PICO opens the window), on a 0.5 m grid.
- Each prop may have its own spot, saved after its `yawDeg` as `"room": {"x", "z", "yawDeg"}`: meters to the right of the screen's center line, meters from the screen toward you (negative is behind it), and its turn (0 faces you, as the screen does). Nothing turns props toward you; they stand as set.
- A prop without one stands at its slot's default spot, drawn dashed: flanks beside the screen (±1.45, 0.1), outers behind it and out to the sides (±2.0, −1.0), fronts beside you and a little ahead (±1.3, 1.35), turned by the prop's window yaw. The defaults come from `RoomConfigCore.kt`.
- **Move:** drag a prop. **Turn:** drag its round handle; the arrow is its front. Or type x, z and yaw in its row. **Default** clears its spot. Dragged spots are rounded to the centimetre and the degree.
- **+ Add prop** (2026-10-28): pick a model and add it. It's a room-only prop, saved as `{"asset", "room"}` without a slot: it stands only in the room, and not around the window when the room can't open (the six slots are the only places there).
  - It starts at a free spot: on rings around the screen's foot from 1.5 m out, beside the screen first, then behind and ahead, on the side with fewer props. The spot keeps the rules below, stays out of the window's middle column (the wedge in front and the area the screen and console hide behind), needs no push from you and keeps 0.1 m from every prop. Then move it where you want it.
  - Its row has a model picker, x, z and yaw, and **Remove**. The rows list the slotted props first, then the room-only ones as **Room prop 1, 2…** in the story's order; the app logs them as `ROOM_1`, `ROOM_2`…, and removing one renumbers the ones after it.
  - A story has at most 16 props in all (`ContentLimits.MAX_STORY_PROPS`); the count line says how many are in window slots and how many only in the room. At 16, + Add prop and the Props card's empty slots are disabled.
- **Rules (errors, as the app's `ContentValidator`):** at most 4 m to either side, at most 4 m behind the screen, and at most 1.45 m in front of it: 0.3 m ahead of you, so props never stand behind you. A prop without a slot needs a spot. Only a story's props have spots; the lobby's stay around the window.
- **Warnings (the card's own):** the screen draws over it (it stands in the shaded wedge between you and the screen or the console), it overlaps another prop, or it's so near you that the app moves it out to keep 0.5 m from you (a dashed ring shows where).
- The app keeps every prop 0.3 m ahead of you wherever PICO opened the window, and follows the window if you move it. A story's room spots don't change how the props stand around the window when the room can't open.

## Files it writes

| File | When |
| --- | --- |
| `docs/content/companions.json`, `docs/content/lobby.json`, `docs/content/stories/<id>.json` and the same files under `app/src/main/assets/content/` | Save, byte-identical, as `json.dumps(…, indent=2, ensure_ascii=False)` + LF |
| `docs/content/genres.json` and its copy under `app/src/main/assets/content/` | Save, when a genre's **Hidden** tick on the Lobby tab changed (2026-11-27); the same format |
| `docs/video/shotlist.csv` | Save and `--sync` (PRD §6.5 formula; CRLF, like the studio's v1.4 file) |
| `docs/video/pending-clips.txt` | Save, every clip change, and `--sync`; `ClipCompletenessTest` checks it |
| `app/src/main/assets/video/<story>/` | Clip changes, and the placeholder stills drawn by `tools/gen_placeholder_stills.ps1` |
| `app/src/main/assets/voice/<story>/<clip name>.mp3` | Voice changes in the Clips tab (2026-10-27) |
| `app/src/main/assets/music/<name>.mp3` | The Music card in the Stories tab: adding, replacing and deleting scores (2026-10-28) |
| `app/src/main/assets/art/companions/<id>.png`, `…/art/genres/<GENRE_ID>.png` | The Art tab |
| `app/src/main/assets/props/<id>.glb` and `props/catalog.json` | The Props tab; the catalog keeps `tools/gen_placeholder_props.py --catalog`'s format (`json.dumps(…, indent=2)` + LF), and that command now merges into it |
| `.content-editor/staging/`, `.content-editor/trash/` (gitignored) | Uploads waiting to be applied; replaced or deleted media |

In `genres.json` it changes only a genre's `hidden`: Save refuses any other change there. It never edits the Kotlin sources or git.

Ids are fixed after the first save, because they name the media folders and key saved progress. To rename something, duplicate it and delete the original.

Nothing is deleted outright: replaced and deleted media move to `.content-editor/trash/`, and Empty trash in the Clips tab clears it.

## Rules it checks

`validate.py` runs on the server for every edit; the page only counts characters.
- **The app's rules:** it mirrors `ContentValidator`. Length limits and the 2–3 choices a scene come from `ContentLimits.kt`, read at start-up, along with the slots, the ability kinds and the one that rescues (`AbilityKind.kt`'s `rescues`), the difficulties (`Difficulty.kt`, and `Story.kt`'s default) and the debug probe's clip paths. If a Kotlin source changes shape, the editor refuses to start rather than guess.
  - a companion's ability kind is one of `AbilityKind.kt`'s (REVEAL, GUARD, TIME since 2026-11-28); the kind that rescues (GUARD) needs a rescue line, and the others have none. An old `failLine` isn't checked: the app ignores it, and Save drops it;
  - a scene has 2 or 3 choices, with ids from `sN-a`, `sN-b`, `sN-c` in letter order;
  - every scene has at least one safe card and one losing card;
  - `difficulty`, when present, is EASY, NORMAL or HARD;
  - `hidden`, on a story or a genre, is true or false (2026-11-27);
  - `swingDuring`, when present, lists each of `intro`, the scene ids and `epilogue` at most once (`ClipIds.kt`, 2026-10-22), and a catalog swing stays within `ContentLimits.kt`'s angle and period.
  - a catalog effect's name matches `ContentValidator.kt`'s `EFFECT_NAME` (2026-10-26), and its bundle is in the app's assets (the Props tab and `--check`).
  - a catalog display's name matches `EFFECT_NAME` too (2026-11-09), its bundle is in the app's assets, and it names a material of the prop's model (the Props tab and `--check`).
  - a story's `music`, when present, matches `ContentValidator.kt`'s `MUSIC_NAME` (2026-10-28), and the score is in `app/src/main/assets/music/` (`MusicFilesTest` checks the same).
  - a story prop's room spot (branch `room-stage-props`) has numbers within `RoomConfigCore.kt`'s limits, and a lobby prop has none.
  - a story has at most `MAX_STORY_PROPS` (16) props and the lobby `MAX_WINDOW_PROPS` (6, one per slot) (2026-10-28); a slot, when given, is one of the six and used once; a story's prop without a slot needs a room spot, and every lobby prop has a slot.
  - a story's `breach` (Hold the Gate, 2026-11-27), when present, is the BREACH, `after` is one of the story's scene ids, and its offer, offer brief, outcome and brief aren't empty and keep `ContentLimits.kt`'s `BREACH_*` limits; no scene plays the GATE or the BREACH as its mini-game. The mini-games come from `Story.kt`'s `MinigameKind` and the breach's clip names from `ClipIds.kt`.
- **Stricter rules:**
  - text can't be empty or contain line breaks;
  - scene ids are exactly `s1`…`s3`;
  - ids are slugs.
- **Shot briefs (PRD §6.5):** at most 450 characters, and no deny-list word in any field a brief is built from. Only stories have briefs.
- **Warnings:** more than 4 companions or more than 3 shown stories in a genre gets cramped in the lobby. A shown genre whose stories are all hidden shows as Coming soon, and a lobby with every story hidden has nothing to play.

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
- **Media:** clip responses read at most 2 MiB and close the file before sending, so Windows can still replace the file. Models and art images (`/asset/…`, `/staged/…`) are sent whole, because the 3D view fetches a model in one request; they are read and closed first too.
- **Content-Security-Policy:** scripts load only from the editor itself. The one inline script, the import map for three.js, is allowed by its exact hash. `'wasm-unsafe-eval'`, `worker-src blob:` and `connect-src blob:` are there for the 3D view's decoders and the textures inside models.

## Third-party code

`static/vendor/three/` holds three.js 0.170.0 (MIT, `static/vendor/three/LICENSE`), fetched from `cdn.jsdelivr.net/npm/three@0.170.0/` on 2026-10-16. It holds `three.module.min.js` (the package's `build/` file), plus these files under `addons/` (the package's `examples/jsm/`): `GLTFLoader`, `DRACOLoader`, `KTX2Loader`, `OrbitControls`, `RoomEnvironment`, `BufferGeometryUtils`, `WorkerPool`, `ColorSpaces`, `ktx-parse`, `zstddec`, `meshopt_decoder`, and the Draco (wasm) and Basis decoders. The files are unchanged, and `.gitattributes` keeps them byte for byte. The Props, Stories and Lobby tabs load them (`static/js/three_common.js` holds what the views share). To update, fetch the same files for the new version and check the import map in `static/index.html`.

## Tests

```
python3.11 -I -B -m unittest discover -s tools/content_editor/tests -t tools/content_editor -v
```

The tests run against throwaway copies of the frozen fixtures in `core/src/test/resources/fixtures/`, and use a fake stills runner. The test models come from `tools/gen_placeholder_props.py`, wrapped in scaled, offset or turned root nodes.

`tests/test_scene_math.py` runs the 3D preview's placement math (`static/js/scene_math.js`, no imports) in node through `tests/scene_math_runner.mjs`. It checks it against the app's `PropPlannerTest` cases, `props.py`'s fit, the emulator's depth-fit numbers, and `SwingTest`'s pivot and offsets. `tests/test_room_math.py` does the same for the Room card's and Room mode's math (`static/js/room_math.js`) against `RoomPlannerTest`. Both are skipped where `node` isn't installed (pico-cli brings it).

`tests/test_mp3probe.py` covers `mp3probe.py`, the voice tracks' and scores' reader (no ffmpeg): it skips an ID3 tag, reads the first MPEG frame, and times the file from a Xing/Info header or its size at a constant bitrate. `tests/test_music.py` covers the scores (2026-10-28): adding, replacing and deleting them, a story's pick on Save, and what `--check` says.
