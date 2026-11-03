<!-- pico-cli:plugin-context:pico-spatial-agentic-tools:start -->
@./PICO-SPATIAL-AGENTIC-TOOLS.AGENTS.md
<!-- pico-cli:plugin-context:pico-spatial-agentic-tools:end -->

<!-- pico-cli:plugin-context:pico-general-agentic-tools:start -->
@./PICO-GENERAL-AGENTIC-TOOLS.AGENTS.md
<!-- pico-cli:plugin-context:pico-general-agentic-tools:end -->

# Adventio

Project: Adventio. A choose-your-own-adventure game for PICO OS 6: each scene plays as a bundled video on a floating theater screen, and one of three choices ends your story unless your companion saves you. Full spec: docs/PRD.md. Progress: docs/PROGRESS.md. Evidence: docs/evidence/.

## Stack (recorded in Phase 0, 2026-10-12)
| Item | Version |
| --- | --- |
| PICO CLI | 0.6.0, public npm `@picoxr/pico-cli` (primer-cli 0.0.2-alpha.7) |
| PICO Spatial SDK | BOM `com.pico.spatial:bom` 6.1.9 |
| PICO development knowledge | 6.1 (agent-vault 6.1.2), project-local setup, region `us` |
| Kotlin / AGP / Gradle wrapper | 2.1.20 / 8.13.2 / 8.13 (from the template) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI filters | arm64-v8a |
| JVM target | 11 (`:app` and `:core`) |
| JDK for Gradle | Oracle JDK 21.0.1, `C:\Program Files\Java\jdk-21` (JAVA_HOME isn't set system-wide) |
| JUnit | 4.13.2 (template); `:core` uses the same |
| Emulator | AVD `Pico_Emulator_6_1`, bundle 6.1.0 |
| Headset | PICO OS build and refresh rate: <recorded by the human> |
| Python | 3.11.13, `python3.11` (installed by `pico-cli setup` through uv; nothing else installed). `python3` in Git Bash is the Windows Store stub |
| ffmpeg / ffprobe | 9.0.2 (Gyan full build), installed for the user with winget on 2026-10-15 (the human's OK). On PATH in new shells; otherwise `%LOCALAPPDATA%\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0.2-full_build\bin`. The content editor's thumbnails use it; `tools/clips.py` doesn't |
| kotlinx-serialization-json | 1.8.1 with the Kotlin serialization plugin 2.1.20 (`:core`, Phase 1) |
| Git LFS | yes (3.4.0); `git lfs install --local` done; patterns in .gitattributes |
| Spatial Editor | 6.1.7, installed with `pico-cli editor install -y` on 2026-10-26 (the human's OK; a 911 MB download) at `%LOCALAPPDATA%\PICO\sdk\6.1\editor\SpatialEditor`. Project `editor-asset/src/main/res3d/SpatialPackContent` (the managed default). Its automation tools (MCP and the script API) can't add or set a Particle component, so particles are made in the Editor window |
| Bundled fonts | Cinzel, Alegreya Sans, Chakra Petch, IBM Plex Sans, JetBrains Mono, Anton, Barlow Semi Condensed (SIL OFL 1.1), from github.com/google/fonts at e7db6ca (2026-10-23), in `app/src/main/res/font`; licences in `assets/licenses/fonts`. Only the genre UI themes use them |

Window size unit: dp. One window (the human's choice in Phase 1, following the mockups): the default container `theater`, `defaultsize` 2640x1712 (1460 until the console took the mockups' sizes on 2026-10-19), `resizetype` 2 (ContentSize) with `windowConstraints` on the root (min = max), `worldscaletype` 2 (Fixed), `materialbackground` 0 (the wings stay transparent; the screen region and the console carry their own glass).

Emulator video (Phase 1 probe, docs/evidence/phase-1/04_probe*.txt): H.264 plays through `CypressMediaPlayer` + `VideoPlayerComponent` on the emulator. Standard MP4/MOV files report their position and duration; fragmented MP4s play through but report position 0 and duration 0, so their first frame is never detected and the thumbnail stays up (D-06). The supplied `intro.mp4` and `s1.mp4` were fragmented; on 2026-10-15 they were remuxed losslessly into regular MP4s (`ffmpeg -i in.mp4 -map 0 -c copy -movflags +faststart out.mp4`; identical packets) and now report a first frame. Fix any new fragmented clip the same way; the content editor flags them. `onCompleted` arrives after a clean boot; after hours of uptime the emulator's audio path stalls and only the position-stall fallback ends clips (CypressVideoBackend).

Recorded in Phase 1 (2026-10-12/13, emulator):
- METERS_PER_DP: 0.000800 (`dpToLength(1000 dp)` in the theater window), so the 1600×900 dp video panel is 1.28 × 0.72 m and its center is 0.325 m above the window center (0.22 m in the 1460 dp window). The SpatialView origin is the window center in x and y (the 5 cm crate marker showed there); in depth, see Phase 2.
- SOURCE_MODE: ASSET_FD (first mode with ok=true; FILE_COPY also works; ASSET_URI isn't documented for CypressMediaPlayer and is skipped). HOLD_MODE: LAST_FRAME (the position stays at the end, 10006 ms of 10006 ms).
- Loop gap: 206–212 ms with the completion callback; about 620 ms when the stall fallback has to end the clip (it waits END_STALL_MS = 500 ms).
- PicoTheme type roles: every role is PICO's, scaled by 26/16 for the 2640 dp theater (`AdventioTheme`; PRD body role = 26 sp). PRD role → PicoTheme role: display → displayLarge (65 sp; the Title wordmark is displayLarge × 3), headline → displayMedium (52 sp), title → displaySmall (45.5 sp), body → bodyLarge (26 sp), label → labelLarge (22.75 sp), caption → bodySmall (19.5 sp). Buttons use titleLarge. The console has its own sizes since 2026-10-19: the mockups' console at × 1.6 (`AdventioType.ConsoleSp`, swapped in by `ConsoleTheme`; narration 35 sp).
- Memory baseline (debug build, x86_64 emulator, `dumpsys meminfo`): TOTAL PSS 226,223 KB on the Title screen; 244,664 KB 10 s into the probe's loop clip.
- Cold start to `launch_window_shown`: 6.6–8.4 s on the emulator.

Recorded in Phase 2 (2026-10-13, emulator):
- SpatialView depth: by default a SpatialView's 3D origin sits at the center of its depth box, half the window depth in front of the 2D content (6.1 knowledge base, "Depth and layout"). `AdventioWindow` wraps it as `Box(Modifier.alignDepth(DepthAlignment.DepthBack)) { SpatialView(Modifier.requiredDepth(0.dp)) }`, so z = 0 is the window plane (D-22).
- Content behind the window plane doesn't render on the emulator, so `TheaterConfig.BEHIND_ALLOWED = false`: the video panel sits 1 mm in front of the plane, the outer prop slots at +0.02 m (`PropPlanner`'s behind fallback), the screen overlays float 8 dp in front with `Modifier.offset(z)`, and the panel carries `SortAsUIElementComponent(-0.05)`. The headset's "behind" answer decides whether SP-04's −0.02 m and SP-05's −0.12 m come back.
- GambleSeeds (Mara, Normal, picking `s1-b`): win = 1, loss = 4.
- Memory after a full story (debug build, emulator): TOTAL PSS 257,024 KB.

Recorded in Phase 3 (2026-10-16, emulator):
- `app_started` → `progress_loaded`: 232–547 ms on cold launches of the debug build (median 267); the store's read and first JSON decode take 6–306 ms of it (docs/PROGRESS.md, F17). The PRD's 100 ms gate is the headset's.
- Saves run on the stores' IO queue: `progress_saved` median 11 ms, `snapshot_saved` median 9 ms.
- Memory on the Title after the Phase 3 runs (debug build): TOTAL PSS 227,997 KB.
- After an emulator restart the window can sit nearer or further away, so check each screenshot's crop (F18).

Recorded in Phase 4 (2026-10-16, emulator):
- `content_loaded`: 290–427 ms on three cold launches right after an emulator restart (211–272 ms earlier that day). The PRD's 300 ms gate is the headset's (docs/PROGRESS.md, F21).
- Memory after eight stories in one process (debug build): TOTAL PSS 259,241 KB on the Title.
- Once the log buffer fills, one `pico-cli log -n 0 -b all` poll takes seconds. A DBG command that must land in a short phase (CHOOSE lasts 1 s under autoplay) should be timed from an earlier command, not from a polled event.

To be recorded later:
- TheaterConfig.SCALE and the probe answers (front/behind/lit/hold): <from the human's headset checks>. Phase 2 runs on SCALE 1.0, front=1, lit=1, hold=1, and behind=0 from the emulator.
- Platform-services SDK and App ID: <recorded in Phase 6>.

Log tag: Adventio

## Scaffold
- Created with `pico-cli project create --template planar --name Adventio --package com.uaybalam.adventio --dir ../adventio-scaffold` and moved into the repo root unchanged.
- `pico-cli project create` options:
  - `--name` and `--package` (required).
  - `--template`: spatial `planar` | `volumetric` | `stage`; unity `PICOSpatial` | `OpenXR` | `PICOXR`.
  - `--dir` (default: current directory), `--sdk-type` (`spatial` | `unity`; defaults to the platform in `.pico-env.json`), `--sdk` (SDK version override), `--force` (overwrite an existing Gradle project).

## Commands
These are PowerShell commands, run from the repo root. pico-cli 0.6.0 uses the space form (`group cmd`); every pico-cli command below was checked with `--help`.

**Gradle.** Prefix each Gradle command with `$env:JAVA_HOME='C:\Program Files\Java\jdk-21';`.
- Build: `.\gradlew.bat :app:assembleDebug`
- Unit tests: `.\gradlew.bat testDebugUnitTest :core:test`
- Lint: `.\gradlew.bat :app:lintDebug`

**Environment check.** `pico-cli doctor --format json --platform spatial --agent-tool claude-code`. Run it from the repo root: 0.6.0 has no `--project` flag.

**Tools.** Python is `python3.11`.
- Placeholder props: `python3.11 -I tools/gen_placeholder_props.py --out app/src/main/assets/props` (all 10), then `--unlit --ids pine_tree` for `PH_pine_tree_unlit.glb`, then `--self-test` (expects one documented WARN for `console_pillar`).
- Props catalog: the content editor's Props tab manages it. `python3.11 -I tools/gen_placeholder_props.py --out app/src/main/assets/props --catalog app/src/main/assets/props/catalog.json` (§6.6) only merges into it: it keeps every entry, gives recipe props their `PH_` name back and adds missing recipe props (a deleted recipe prop comes back).
- Labeled stills for clips without video (Phase 2): `powershell -NoProfile -ExecutionPolicy Bypass -File tools\gen_placeholder_stills.ps1` writes `PH_<name>.jpg` for every expected clip id that has neither a video nor a thumbnail; `-Force` rewrites existing stills.
- Content editor (stories, companions, clip media, art, prop models; tools/content_editor/README.md): `python3.11 -I -B tools/content_editor/serve.py` serves http://127.0.0.1:8766 (or `content-editor` in `.claude/launch.json`). The Art tab crops and shrinks portraits and genre images into PNGs. The Props tab fits uploaded `.glb` models to 1.0 unit tall with a bottom-center pivot (one root node; meshes untouched), shows them in 3D (three.js 0.170.0, vendored in `static/vendor/three`), and keeps the catalog's widths, heights, swings and entries. `--check` verifies content, derived files, clips, prop models and art; `--sync` rewrites `docs/video/shotlist.csv` and `pending-clips.txt`; `--root <dir>` edits a scratch copy; `--lan` also serves other computers on the local network (no key; `content-editor-lan` in launch.json; the README covers the Windows firewall setup). The Stories and Lobby tabs show a 3D preview of the props around the window (2026-10-21), placed with the app's rules (`static/js/scene_math.js` mirrors `PropPlanner` and the swing's hinge and offsets; `tests/test_scene_math.py` runs it in node), so a change to the window's layout or the prop rules in Kotlin needs the same change there. On branch `room-stage-props` the Stories tab also has a Room card (a top-down plan where a story's props stand in the room) and the 3D preview a Room mode; `static/js/room_math.js` mirrors `RoomPlanner` (`tests/test_room_math.py`), so a change to the room rules in Kotlin needs the same change there too. The Clips tab also sets each beat's voice track (2026-10-27; `mp3probe.py` reads them), and the Stories tab's Music card picks a story's score and adds or deletes the scores in `assets/music/` (2026-10-28). Tests: `python3.11 -I -B -m unittest discover -s tools/content_editor/tests -t tools/content_editor`.
- Shot list (the PRD's `clips.py shotlist`): `python3.11 -I -B tools/content_editor/shotlist.py --self-test | --write`, or the same through `tools/clips.py shotlist`.
- Clip check (Phase 4, stdlib only): `python3.11 -I -B tools/clips.py check [--story <id> ...] [--all] [--report <path>] [--require-final] [--strict]`.
  - It prints one row per clip and exits 1 on missing media, a video that's unreadable, fragmented or not H.264, a thumbnail that isn't a complete 640×360 JPEG, or wrong letter case.
  - Stills pass unless `--require-final`. Lengths, bitrates and the 150 MB total (PERF-08) are warnings unless `--strict`.
  - There's no `placeholders` or `probe` subcommand (the human's decision, 2026-10-16: the labeled stills stay until the final clips arrive).
  - Its tests run in the editor's suite (`test_clips_cli.py`).
- UI mockups: the pages in docs/ui/mockups load a script, so they need a server: `ui-mockups` in `.claude/launch.json` serves them on http://127.0.0.1:8777 (`Adventio Mockups.dc.html` shows every state). Measure sizes there with the browser pane's JavaScript; the app's dp are the mockups' px × 1.43 on the screen region and × 1.6 on the console (UiConfig).
- Design-style check: `verify-design-style.sh app/src --no-design-colors` from the pico-spatial-agentic-tools `spatial-ui-design-style` skill.
  - It calls `python3` and `python`, so put shims that run `python3.11` first on PATH for that shell. In Git Bash the PATH entry must be a POSIX path (`/c/...`).
  - The genre UI themes add one run per genre with its whole palette: `verify-design-style.sh app/src $(python3.11 -I tools/theme_colors.py FANTASY)`, then SCIFI and ACTION. Strip the `\r` from the tool's output in Git Bash (`| tr -d '\r'`).

**Spatial Editor** (2026-10-26; the fireflies, docs/PROGRESS.md "Enchanted pine tree")
- Open the project in the Editor's window: the `pico-spatial-editor` MCP's `show_editor_window`, with the repo root as its workspace. `stop_editor` saves the scene and closes the window.
- Pack a scene into the app with the window closed (F40), from the repo root: `$r = (Get-Location).Path; pico-cli editor pack --project "$r\editor-asset\src\main\res3d\SpatialPackContent" --scene-files "Sources/Scenes/fireflies.usda" --target-app-root $r --output-path "$r\app\src\main\assets\fireflies.bundle" --sidecar-dir "$r\editor-asset" --bundle-name fireflies --format json`. It warns `UNMANAGED_EDITOR_PACKAGE`, as every pack outside a managed workflow run does.
- After a build: `pico-cli app bundle verify app\build\outputs\apk\debug\app-debug.apk` checks that the APK stores the bundles uncompressed.

**Emulator**
- Health: `pico-cli emulator doctor --format json` · `pico-cli emulator status --format json` · `pico-cli shell getprop sys.boot_completed` (returns `1` when booted)
- Start with auto-reconnect: `pico-cli emulator start --avd Pico_Emulator_6_1 --watch -y`. It is long-running and restarts the emulator if it exits or adb goes offline (`--watch-interval <s>`, default 5).
- Stop: `pico-cli emulator stop`

**App on the emulator or device** (add `-d <device>` to pick one)
- Install: `pico-cli app install app\build\outputs\apk\debug\app-debug.apk --replace`
- Launch: `pico-cli app launch com.uaybalam.adventio` (activity `.platform.LaunchActivity`)
- Stop: `pico-cli app stop com.uaybalam.adventio`
- Logs: `pico-cli app logcat -p com.uaybalam.adventio -n 0`. Add `-l E` for errors and `-C` to clear first. Device-wide: `pico-cli log -t Adventio -n 0`; `pico-cli shell logcat -c` clears.
- Crash watch: `pico-cli app watch-crash com.uaybalam.adventio [--start]`
- Screenshot: `pico-cli capture screenshot -o docs\evidence\phase-N\<name>.png`
- Recording: `pico-cli capture record -o docs\evidence\phase-N\<name>.mp4 -t <seconds>`
- Profiler: `pico-cli perf doctor` · `pico-cli perf session|trace|live|daemon` (options from `--help`). `pico-cli perf doctor install --all` installs the missing profiler dependencies.
- Shell: `pico-cli shell <command ...>`. Never use `input tap` for spatial containers.
- Debug input (debug builds): `pico-cli shell "am broadcast -a com.uaybalam.adventio.DEBUG -p com.uaybalam.adventio --es cmd <cmd> --es arg <value>"`. Pass the whole command as one quoted string; values have no spaces. docs/PRD.md writes this as "DBG <cmd> [arg]". Every command logs `debug_cmd cmd arg`.
  - Phase 1 commands (setup is Genre → Story → Companion since 2026-10-20; there's no `difficulty` command, the story sets it, but `run_difficulty` below overrides it for testing): `route <title|genre|story|companion|settings>`, `genre <FANTASY|SCIFI|ACTION>` (selects and goes to Story), `story <story-id>` (selects and goes to Companion), `companion <aldric|rook|mara>` (selects and stays on Companion), `begin`, `dump_state`, `probe` (then the current clip is cued again), `probe_result front=1,behind=1,lit=1,hold=1` (1 = yes, 0 = no), `video_backend <cypress|poster>` (persisted; applies to the next window).
  - Phase 2 commands: `seed <n>` (the next run's seed), `continue`, `choose <1|2|3|option-id>` (1–3 = the shown order), `ability`, `pause` / `resume` (USER), `background` / `foreground` (SYSTEM), `restart`, `exit_story` (alias `end_story`), `results <play_again|try_again|change_companion|change_story|lobby>`, `hide_clip <clip-id|none>` (persisted), `complete_story <story-id>`, `reset_progress`. `dump_state` logs route, run, phase, scene, clip, clip_state, clip_pos_ms, props and charges. `restart`, `exit_story` and `reset_progress` skip the two-tap arm.
  - Phase 4 command: `autoplay <safe|losing|off>`. The current run plays itself: it picks the first safe card in the shown order (or the first losing one) a second after the cards appear, and presses Continue as soon as it unlocks. It logs `autoplay run mode`. A pause holds it, and the next run starts without it.
  - Phase 3 commands: `restore` (the Title's Resume), `kill_now` (ends the process at once, like the system; the receiver handles it), `text_scale <1.0|1.25|1.5>`, `reduce_motion <on|off>` and `sfx <on|off>` (saved like the Settings controls). `dump_state` adds the selection, the last picks, the saved scene, the Resume offer and the settings. `reset_progress` also clears the last picks and the saved run.
  - Genre UI theme commands (2026-10-23):
    - `ui_theme <lobby|fantasy|scifi|action|auto>` puts the story UI in that theme; `auto` follows the genre.
    - `hover_card <1|2|3|none>` makes that card, in the shown order, look hovered.
    - `run_difficulty <easy|normal|hard|story>`: runs begun from now on play at that difficulty (hints, charges, countdown) on a copy of the story; `story` clears it. Nothing is saved; a run saved under it is dropped on Resume, and a finished one counts in progress at that difficulty.
    - `dump_state` adds `ui_theme`, `theme_override`, `hover_card` and `run_difficulty`.
  - Prop swap command (2026-10-26): `prop_swap <from>:<to>|none` makes the prop sets placed from now on (a story begun, the lobby on the next window) stand catalog asset `<to>` wherever theirs has `<from>`. For example, `pine_tree:enchanted_pine_tree` tries the fireflies without editing a story. Nothing is saved. It logs `prop_swap from to`, or `prop_swap_rejected arg`. `dump_state` adds `effects=on|off,<copies>` and `prop_swap`.
  - Swing command (2026-10-22): `swing_during <intro,s1,…|none|story>` makes the current run's swinging props move during these moments instead of the story's `swingDuring` (`story` goes back to it; the story file doesn't change). It logs `swing_during run moments`, and lasts until the run ends or restarts. `dump_state` adds `swing=moving|still[,paused],<parts>` and `swing_tweens` (per part: the hinge's pitch, then the current and the previous tween controller with their state and time).
  - Narration command (2026-10-27): `narration <on|off>`, saved like the Settings toggle; off stops the voice, on plays the current text's track from its start. `dump_state` adds `narration_on` and `narration=<track>,<preparing|playing|paused|finished>,<pos_ms>`.
  - Music command (2026-10-28): `music <on|off>`, saved like the Settings toggle; off fades the score out, on plays it again from its start. `dump_state` adds `music_on` and `music=<track>,<preparing|playing|paused|stopping>,<pos_ms>,<volume %>`.
  - Room commands (branch `room-stage-props`, 2026-10-26). Nothing is saved:
    - `room_props <on|off>`: whether stories begun from now on open the room; off, their props stand around the window, as on `main`.
    - `room_scale <f>`: the room props' size, times their window size (0.5–5, `RoomConfig.SCALE` 2.5 by default); the room's props stand again.
    - `room_replace`: the room's props stand again from where the window stands now.
    - `room_fail <not_allowed|error|none>`: the room's next openings get that answer instead of opening.
    - `dump_state` adds `space`, `room`, `props_space`, `room_props`, `room_swing`, `room_effects`, `room_pose`, `room_enabled` and `room_scale`.
- Saved data (Phase 3): `files/progress.json` (DATA-03), `files/run.json` (the Resume snapshot, DATA-04) and `shared_prefs/adventio_prefs.xml` (DATA-05). Read them with `pico-cli shell "run-as com.uaybalam.adventio cat files/progress.json"`. A corrupt `progress.json` is kept as `progress.json.corrupt-<epochMs>`; a corrupt `run.json` is deleted.
- Emulator quirks (Phase 1):
  - Screenshots lag: wait at least 5 s after a UI change before `capture screenshot`. A capture 2–3 s after a state change can mix the old frame and the new one (a new narration over an unflipped card), so wait 8 s (docs/PROGRESS.md, F35).
  - HOME doesn't background the window (shared space). `input keyevent KEYCODE_SLEEP` does (`lifecycle state=background`), but the emulator then can't be woken by key events; recover with `pico-cli emulator stop`, then the start command above.
  - `pico-cli emulator stop` also ends the `--watch` session's restarts; start it again afterwards.
  - The main log buffer holds 2 MiB, which the system fills within a few minutes. In a long DBG run, dump `pico-cli log -t Adventio -n 0` after each story and clear it, or the early events are lost (docs/PROGRESS.md, F13).
  - After a cold boot, wait until `pico-cli shell uptime` shows a load average under about 5 (around 4 minutes) before launching or capturing. During the boot storm PICO's system services ANR, an app launched then gets a "failed to complete startup" ANR whose dialog stays on screen, and screenshots can come back blank white (Phase 2 polish, F12).

**Desktop Terminal panel.** The Claude desktop app's Terminal panel can't see `%APPDATA%\npm`, so `pico-cli` isn't on its PATH. Run pico-cli from Claude's shell tool or a regular Windows terminal.

## Rules
- Work one phase at a time. Stop at the end of each phase and wait for the human.
- The PICO Spatial SDK is pre-1.0. Confirm every SDK API in the PICO knowledge base for the pinned version before using it. Stop and report if it's missing. Never use APIs from Meta's Spatial SDK, Android XR (Jetpack XR), or visionOS.
- Don't add dependencies, change toolchain or SDK versions, or add permissions unless the current phase says to.
- Domain logic lives in pure Kotlin with JVM unit tests. ViewModels expose StateFlow. Composables stay as stateless as possible.
- Use Spatial UI components and PicoTheme tokens before writing custom composables. No color or size literals outside the theme and config files.
- Asset loading, I/O, and ML run off the main thread. SDK calls that must run on the main thread stay there.
- Every tunable number lives in a config object.
- Every acceptance-relevant state change logs "Adventio EVT <event_name> key=value" through the Log wrapper.
- Never hand-edit PICO Spatial Editor scene files unless the PICO docs mark the format as text-editable.
- Placeholder assets use the PH_ prefix.
- Secrets go in local.properties or environment variables, never in source.
- Project-specific:
  - The app has no network code; only the Phase 6 platform-services SDK talks to PICO.
  - Content in `assets/content/` is a byte-identical copy of docs/content/. The content editor writes both; `--sync --mirror` copies docs over. Hand edits only fix a validation failure (logged).
  - `docs/content/genres.json`, `companions.json` and the five stories other than `fantasy-sunlit-grove` are Claude's drafts (flagged `"draft"`). `fantasy-castle-defense` replaced The Glass Wyrm's Pass on 2026-10-19: the outline, the losing options and the ending are the human's, and the rest is Claude's draft. Edits the human makes in the content editor are theirs, and its Mark reviewed removes the note. Validated files supplied later replace the content only when the human says so.
  - Clip names, lengths and briefs come from docs/video/shotlist.csv, which the content editor regenerates from docs/content (PRD §6.5); shot briefs may change through the editor. Final clips replace `PH_` clips under the same names and need a `<name>.jpg` thumbnail (the editor makes it from the first frame). `docs/video/pending-clips.txt` lists the clips without video; `ClipCompletenessTest` checks it. Run `tools/clips.py check --all` after adding clips.
  - Art (§6.10, Phase 4): PNGs named exactly `app/src/main/assets/art/companions/<companionId>.png` (square, at most 1024 px) and `art/genres/<GENRE_ID>.png` (square, at most 600 px) replace the placeholder art. Any other name keeps the placeholder, and debug builds log `art_missing kind id` once per id. Add art through the content editor's Art tab.
  - Lobby props (the human's decision, 2026-10-20): `content/lobby.json` lists up to 6 props (asset, slot, yawDeg, like a story's) that stand around the screen on every lobby screen. A story's props replace them while it runs (`TheaterSession.enterStory` / `leaveStory`); `props_placed` logs `set=lobby|story`. A missing or invalid lobby shows none (`lobby_invalid`). Edit it in the content editor's Lobby tab.
  - Prop models (§6.6): `props/<id>.glb` beats `PH_<id>.glb`. A model must be 1.0 unit tall with its pivot at the bottom center, and the catalog's `halfWidthFrac` must cover it. Add models through the content editor's Props tab, which does both. A prop added there has no placeholder (`PropAsset.ph` is optional), and `PropFilesTest` checks every catalog entry has a model. `PropRenderer` clones models recursively and places them through a holder entity, so a model's own root transform stays (docs/PROGRESS.md, F24). `prop_loaded` logs the loaded root, its children and its size, and `prop_bounds` where each placed prop stands. An empty `prop_bounds` means nothing drew.
  - Props stay inside the window's box (2026-10-21): a Planar WindowContainer is a box from the window plane (its back wall) to 640 dp in front (`TheaterConfigCore.WINDOW_DEPTH_DP`), and PICO clips 3D content outside it. While `BEHIND_ALLOWED` is false, `PropRenderer` measures each placed prop and `PropPlanner.depthFit` moves it forward or back to stay 5 mm inside, shrinking only a prop deeper than the box (`prop_depth_fit asset slot dz scale`; `props_placed moved=`).
  - Swinging props (the human's decisions, 2026-10-22; docs/PROGRESS.md, "Swinging props"):
    - A catalog entry may have `"swing": {"part", "degrees", "periodS"}`: a named node of its model (e.g. `bell_tower`'s `tripo_part_3`, the bell) that swings `degrees` each way, a swing there and back taking `periodS` (≤ 45°, 1–10 s; `ContentLimits`). A story lists the moments when its swinging props move in `"swingDuring"` (after `props`): `intro`, scene ids, `epilogue`. Missing means still; the lobby never swings. Set both in the content editor (Props tab, and the story's Props card).
    - The app swings the part in code with a PICO tween, PICO's documented way to move a transform: no rig, no animation clip in the model. `PropRenderer` hangs the part on a hinge entity at the top centre of its bounds (`SwingControl.pivot`), turns it about the model's x axis (toward and away from the viewer at yaw 0) with a looping `TweenAnimation` (REVERSE, INFINITE, EASE_INOUT), eases in with a CROSSFADE (`SWING_START_S`), and starts each further swinging prop of a set `SWING_PHASE_STEP` of a sweep later. To settle it plays a from-to tween from the hinge's current pitch (its TransformComponent reads the animated angle) to 0° over `SWING_SETTLE_S`, with STOP_AND_CROSSFADE and no transition: a tween with only `to` completed at once on the emulator and the bell snapped to rest.
    - `SwingMoments` maps run phases to moments (the results are none, so a loss's fade settles them); `StoryDirector` sends the answer to `TheaterSession`, which adds the run's pause (frozen) and Reduce Motion (still). Events: `prop_swing_rig` (`moved` should be 0), `prop_swing_missing`, `prop_swing state=start|settle|pause|resume`, `prop_swing_moment`.
    - A model's own animation clips aren't played: PICO 6.1 documents clip playback only for skinned (rigged) meshes.
  - Prop effects (the human's decisions, 2026-10-26; docs/PROGRESS.md, "Enchanted pine tree"):
    - A catalog entry may have `"effect": "<name>"` (`ContentValidator.EFFECT_NAME`). That names the Spatial Editor bundle `assets/<name>.bundle` (Git LFS, packed with `pico-cli editor pack`) and its scene `<name>`, made around a 1.0-unit-tall prop standing at the origin.
    - `enchanted_pine_tree` is `pine_tree.glb` with `fireflies`; every other pine tree stays plain. Props may share a model file.
    - `PropFilesTest` checks every effect has its bundle. Set an effect in the content editor's Props tab.
    - PICO particles come only from Spatial Editor: code can't create a `ParticleComponent`, only change an existing one (`isEmitting`, start color, attractor, vortex). Editor 6.1.7's automation can't author them either, so the Particle component is set by hand in the Editor window; the recipe is in docs/PROGRESS.md.
    - `PropRenderer` loads each bundle once, off the main thread. A bundle is closed only once no scene load from it is running.
    - It loads the scene once per placed copy and hangs it under the copy's holder, so the effect takes the copy's place, yaw and scale.
    - Templates are keyed by model file, so props sharing a model load it once.
    - The particles emit unless the run is paused or Reduce Motion is on (D-23). A running effect can't be frozen, so it fades as its particles die and starts again on resume.
    - Events: `prop_effect_bundle`, `prop_effect asset slot effect particles emitting`, `prop_effect state=on|off count`, `prop_effect_missing`, `prop_effect_bundle_failed`.
  - Room props (an experiment on branch `room-stage-props`, the human's decisions, 2026-10-26; docs/PROGRESS.md, "Room props in Full Space"). It deviates from PRD D-02, D-03, §5.4 and SP-06 until the human decides whether to merge it:
    - **The room:** while a story runs, its props stand on the user's floor in a Stage `room` (`RoomConfig.STAGE_ID`), opened in Full Space with `StageStyle.Mixed` (passthrough) through the window's `SpatialNavigator`.
      - Begin story and Resume open it, and the story ending closes it with the top-level `closeStage()`: Exit story, the results' routes back to setup, or a closed window. Restart, Play again and Try again keep it.
      - The lobby stays in the Shared Space with its props around the window.
      - `RoomStageMachine` (`:core`) owns the room's lifecycle. A refused or failed opening, or the room switched off, stands the story's props around the window.
    - **Room spots:** a story prop may have `"room": {"x", "z", "yawDeg"}` after its `yawDeg`, relative to the window on the floor: x meters right of the screen's center line, z meters from the screen toward the user, yawDeg 0 facing the user as the screen does.
      - Without one, a prop stands at its slot's default spot (`RoomConfigCore.defaultSpot`).
      - `ContentValidator` keeps |x| ≤ 4 m and z from −4 m to 1.45 m (0.3 m ahead of the user). Lobby props have none.
      - Set spots in the content editor's Room card.
    - **Placement:** props are `RoomConfig.SCALE` (2.5) times their window size, on the floor, turned as set. Nothing turns them toward the user (the human's decision). `RoomPlanner` keeps each 0.3 m ahead of the user and 0.5 m clear of them.
    - **The window's pose:** `RoomSession` measures the window's anchor in Stage space once the Stage has lined up with the user. That's no sooner than 1.5 s after it's ready, then two measured samples that agree (F43). It stands the props again when the window moves.
    - **The window draws over room content, even nearer content (F45).** Keep props out of the wedge between the user and the screen or the console; the editor warns.
    - **Props in the room have no box,** so the window-box rule and the depth fit apply only around the window.
    - **Code:** `PropHost` (window or room) and `PropLayout` let one `PropRenderer` class stand props in either place. Swings and effects work in the room.
    - **Events:** `room_stage`, `room_open_result`, `room_close_result`, `room_root`, `room_ready`, `room_gone`, `room_theater`, `room_replace`, and `props_placed space=room spots= scale= pose= blocked=`.
    - **Room-only props** (the human's decisions, 2026-10-28; docs/PROGRESS.md, "Room-only props"; deviates from PRD D-16, FR-21, SP-05 and PERF-06):
      - A story has up to `ContentLimits.MAX_STORY_PROPS` (16) props. A prop without a `slot` is room-only: it needs a `room` spot and stands only in the room, never around the window. Each of the six slots still holds one prop, and the lobby keeps `MAX_WINDOW_PROPS` (6), each with a slot.
      - Logs and the editor name a prop by its slot, or `ROOM_<k>` for the k-th room-only prop in list order (`propLabel`), so adding or removing a slotted prop doesn't renumber them.
      - In the room each prop fades in as soon as it stands (`PropLayout.appearEach`); around the window the set fades in together. `PropRenderer` never evicts a model the set it's placing uses, however many that is (`PROP_CACHE_MAX` is the budget between sets).
      - Add them with the content editor's Room card: + Add prop picks a free spot (`room_math.js` `freeSpot`).
      - Events: `props_placed` adds `skipped=` (props the layout doesn't stand: room-only ones around the window) and `appear=each|all`, with `first_ms=` in the room.
  - English only for now (the human's decision, 2026-10-16). The Chinese UI and content (PRD Phase 4 tasks 6–9) are written in one pass once all the stories are final. Until then, Settings keeps its Language control, which has no effect.
  - Tests that need particular content (the Sunlit Grove's losing options, Mara's GAMBLE seeds, the companion order) use the frozen copies in `core/src/test/resources/fixtures/` through `Fixtures.kt`. Tests over the real assets only check that whatever is there is valid.
  - Final clips are 2K and supplied by the human (2026-10-13). §6.5's 1280×720 / 2 Mbps spec is not the target until the PRD is revised; don't propose downscaled re-encodes.
  - Clip lengths (the human's decision, 2026-10-22): the shot list asks for 10 s, and a clip passes from its §6.5 length up to 10 s (intro and epilogue 8–10 s, scenes and safe options 6–10 s, danger 4–10 s; `BEAT_TIMING` in `tools/content_editor/config.py`). The app plays every clip to its real end before it loops, so nothing in the app depends on the length.
  - Clip audio is never played (the human's decision, 2026-10-13).
  - Voice narration (the human's decisions, 2026-10-27; docs/PROGRESS.md, "Voice narration"; deviates from PRD D-02, D-27 and AUD-03):
    - **Files:** `app/src/main/assets/voice/<storyId>/<clip name>.mp3` (Git LFS, `noCompress`), one per console text that has a clip: `intro`, a scene id (its situation), an option id (its outcome), `epilogue`. Exact case. A text without a file is silent. `VoiceFilesTest` checks every file names a clip. Add them in the content editor's Clips tab.
    - **Playback:** a track plays once when its text appears (`NarrationBeats`, `:core`). Continue stops it, a card pick stops a scene's, the run's pause pauses it, and Restart, Exit or a closed window stops it (`NarrationControl`, applied by `StoryDirector` after every step). DANGER into LOST keeps the outcome's voice; the flip, the rescue line and the results have none.
    - **Player:** `MediaPlayerNarrationPlayer` (Android MediaPlayer, non-positional, never looping), one for the app, owned by `AppContainer`. PICO's 6.1 docs send non-spatial audio to the native players. The Narration setting (`Settings.narration`, on by default) switches it.
    - **Events:** `narration_play`, `narration_started`, `narration_finished`, `narration_stopped track reason pos_ms state`, `narration_paused`, `narration_resumed`, `narration_missing` (once per track), `narration_error`.
  - Story scores (the human's request, 2026-10-28; docs/PROGRESS.md, "Story scores"; deviates from PRD D-02, D-27 and AUD-03):
    - **Files:** `app/src/main/assets/music/<name>.mp3` (Git LFS, `noCompress`). A story names its score in `"music"`, after `swingDuring`; without one it's silent. Names are lower-case letters, digits and underscores (`ContentValidator.MUSIC_NAME`). Stories may share a score. `MusicFilesTest` checks every story's score has its file and that `music/` holds nothing else. Add, pick and delete them in the content editor's Music card (Stories tab).
    - **Playback:** the score loops from the intro through the results (`MusicMoments`, `MusicControl`, `:core`, applied by `StoryDirector` after every step). The run's pause pauses it; an exit, the results' routes back to setup, a closed window or Music off fade it out. Restart, Play again and Try again keep it playing (`music_kept`).
    - **Player:** `MediaPlayerMusicPlayer` (Android MediaPlayer, looping, non-positional: PICO's 6.1 docs give app-wide background music to the native players), one for the app, owned by `AppContainer`. It fades (`MusicConfig`) and dips from `VOLUME` (0.5) to `DUCKED_VOLUME` (0.18) while the narration speaks (`NarrationPlayer.speaking`). The Music setting (`Settings.music`, on by default) switches it.
    - **Events:** `music_play`, `music_started`, `music_kept`, `music_paused`, `music_resumed`, `music_duck on volume`, `music_stopped track reason pos_ms state`, `music_released`, `music_missing` (once per score), `music_error`.
  - Companion clips are descoped (the human's decision, 2026-10-19): there's no entrance or rescue clip. RESCUE cues nothing, so the danger clip holds its last frame through the rescue line; the console text, the 2.5 s minimum and Continue stay. `companions.json` has no `visual`, `equipment.visual` or `ability.videoCue`, and the shot list has one row per clip: 14 for a story whose scenes all have 3 choices, 11 for one whose scenes all have 2 (75 today). Don't add clips under `video/companions/` (docs/PROGRESS.md, "Companion clips descoped").
  - The companion entrance beat is removed (the human's decision, 2026-10-20): the intro's Continue goes straight to scene 1 (`run_phase from=INTRO to=PRESENT`); there's no COMPANION run phase or "{name} is with you…" row. Companions keep their `presentation` line in `companions.json` and the editor, unused, in case the beat comes back.
  - Flexible options and per-story difficulty (the human's decisions, 2026-10-20; docs/PROGRESS.md):
    - A scene has 2 or 3 options with at least one safe and one losing (`ContentLimits.MIN_/MAX_OPTIONS_PER_SCENE`). Option ids are any of `sN-a`, `sN-b`, `sN-c` in letter order and stay put when one is removed, so each keeps its clip; the content editor trashes a removed option's media on Save.
    - Each story sets `"difficulty": "EASY" | "NORMAL" | "HARD"` after `genre` (missing = NORMAL); the six stories are Normal. The lobby has no difficulty step: Title → Genre → Story → Companion → Begin story. Last picks keep only the companion and genre.
    - REVEAL marks the first losing card in the shown order (no RNG draw). A saved run whose story's difficulty changed is dropped (`snapshot_cleared reason=difficulty_changed`).
    - Tests for these use the frozen `Fixtures.flexible` (`core/src/test/resources/fixtures/variants/`).
  - Achievements are descoped (the human's decision, 2026-10-13): no achievement code, UI, events or PICO reporting. Skip FR-14, FR-27, UI-16, §6.11 and the achievement parts of FR-13, FR-23, UI-01, DATA-03 and the later phases (docs/PROGRESS.md, "Phase 2 polish").
  - Buttons, chips and segmented controls are pills (`AdventioShapes.Pill`) in the lobby's look, as in docs/ui/mockups; the genre themes have their own shapes.
  - Genre UI themes (the human's decisions, 2026-10-23; docs/PROGRESS.md, "Genre UI themes"):
    - **Where each applies:** the setup screens keep the lobby's look (PICO's font and roles, unchanged). From Begin story to the results, the story's console and screen overlays take its genre's theme (`UiTheme.forStory`; `GenreThemes` in `ui/theme/GenreTheme.kt`, from docs/ui/mockups Theater.dc.html). A genre without a theme keeps the lobby's look.
    - **Code:** story UI reads `LocalGenreTheme` and `StoryType` and keeps the lobby's code path as it is. Theme colors, shapes and type live only in the theme files; each theme's PicoTheme roles are its `GenreRoles`.
    - **Cards:** stay centered, without the mockups' index labels.
    - **Video panel:** its corner follows the theme's screen corner (`TheaterSession.setTheme`). `setMesh` releases the mesh it replaces, so never set a mesh twice (F33).
    - **Console decorations:** drawn level with the console, `genreOrnaments` around it and `genreOrnamentsOnPanel` on its glass. Never lift a layer over controls with `offset(z)`: a lifted layer is a hit-test target, PICO sends a ray click only to the frontmost one, and the controls behind it stop responding (F38).
    - **Content editor:** its 3D preview reads the corners itself (`kotlin_facts` `themeCorners`): UiTheme's entries and UiConfig's `<THEME>_CONSOLE_CORNER_DP`.
  - Text size (UI-15) scales only reading text: narration with its hint and rescue or fail line, option text and lobby body text use `AdventioType.reading(style)`. Titles, labels, buttons, chips and the console's header stay fixed. Every new animation reads `LocalReduceMotion` (D-23).
  - Saved progress, the Resume snapshot and the settings change only through their repositories (`ProgressRepository`, `SnapshotRepository`, `SettingsRepository`), whose IO queue loads first and saves in order. Nothing touches those files on the main thread.
  - Video plays only through `ClipController` → `VideoBackend`; never create a second player or panel.
  - Never commit final clips without Git LFS (D-25).
  - Chinese text follows docs/l10n/glossary.md.
- Commits never credit Claude: no `Co-Authored-By: Claude` trailer and no "Generated with Claude Code" line in commit messages or PR descriptions. The author and committer are the git user (sergio-nnz). `.claude/settings.local.json` turns attribution off.
- PICO tooling files:
  - `pico-cli setup --scope local` owns `.claude/skills/`, `.claude/hooks/`, `.claude/settings.json` and `.pico-env.json`. They are gitignored because they hold machine-specific paths or get re-synced.
  - It also owns `.mcp.json`, `PICO-*-AGENTIC-TOOLS.AGENTS.md` and the plugin-context block at the top of this file. These are committed.
  - Re-run setup instead of hand-editing any of them.
- Don't install machine-wide dev tools (Python, ffmpeg, …) ahead of need. When a phase needs one, ask the human; they may supply the generated files instead (docs/placeholder-assets.md).

Definition of done: the app builds, unit tests pass, it installs and launches on the emulator without a crash or ANR, the evidence is saved, docs/PROGRESS.md is updated, and the human checklist is printed.

## Working together (added 2026-11-03)
Everything above this section is sergio-nnz's and stays as sergio-nnz wrote it. This section and the ones after it were added through PRs, with sergio-nnz's OK, so the team shares one CLAUDE.md. Where they differ from a rule above, they say so.
- **Who.**
  - sergio-nnz started Adventio and built its phases, owns `main`, and reviews and merges PRs.
  - TechnomancerDev joined on 2026-10-28, works on Windows, makes the 3D assets (Tripo → Blender) and takes on tasks sergio-nnz hands over, such as story rewrites.
  - "The human" above means whoever is driving the session.
- **Commits.** The Rules above name sergio-nnz as the author and committer. TechnomancerDev's commits are authored and committed as TechnomancerDev, the git identity on the Windows machine. Neither credits Claude: no `Co-Authored-By` trailer in commits and no "Generated with Claude Code" line in PRs, whatever a tool's default says.
- **TechnomancerDev's branches.**
  - Each feature, asset or handed-over task gets its own `feature/technomancer/<topic>` branch, cut from the latest `origin/main` with `--no-track`, and a PR into `main`.
  - Sessions on the Windows machine never commit to or push `main`, never touch `feature/sergio/*`, `room-stage-props` or another session's branch, never force-push, and never merge their own PRs.
- **Leave sergio-nnz's setup alone.** Don't change:
  - the plugin-context block at the top of this file, `PICO-*.AGENTS.md`, `.mcp.json` or `.claude/launch.json`;
  - the toolchain or SDK versions;
  - the existing lines of `.gitignore` and `.gitattributes` (a feature that needs a pattern adds a line of its own);

  unless a PR both agreed on says so. Add context in sections of its own instead of rewriting existing lines.
- **No PICO setup in Adventio on the Windows machine** (TechnomancerDev's instruction, 2026-10-28). Don't run `pico-cli setup`, in any scope, in an Adventio clone, and don't add or regenerate the files it owns ("PICO tooling files" in the Rules). pico-cli's other commands work without it. Where a step above or in the PRD says to run setup, skip it and say so.
- **Independent setups, one repo.** Each person's setup lives in sections and files of its own here, so either of them can rebuild their workspace from a fresh clone and keep working alone. TechnomancerDev's is "TechnomancerDev's sessions", "Asset pipeline: Tripo → Blender → Adventio", "TechnomancerDev's Windows machine", docs/assets/tripo-pipeline.md, `tools/workspace/` and `tools/blender/blender_bridge.py`. None of it is read by the app, the build, the content editor or sergio-nnz's setup.

### Pull requests from `feature/technomancer` branches
Open one only when TechnomancerDev says so.
1. **Prepare.** Commit everything. Merge the latest `origin/main` in with a merge commit (`Merge main (<what it brings>) into the <Feature> branch`). Keep both sides' docs/PROGRESS.md sections, rewrite a conflicted `docs/video/shotlist.csv` with `serve.py --sync`, and rerun the checks.
2. **Push.** `git push -u origin feature/technomancer/<topic>`
3. **Create.** `gh pr create --repo UayBalam-Studios/pico-adventio --base main --head feature/technomancer/<topic> --title "<title>" --body-file <file> --assignee TechnomancerDev --reviewer sergio-nnz`
   - Not a draft, and no labels. sergio-nnz merges it.

**Title:** `<Feature>: <what the player gets, in plain words>`, in sentence case, with no type prefix and no closing period, such as "Rukul: the castle story's dragon in the room".

**Body**, in this order (as in PRs #2–#4):
1. **Opening, with no heading.** What it is and what the player sees, often with bullets (one a scene, for a story).
2. **`## Changes`.** Bullets led by a bold category: **Content**, **`:core`**, **`:app`**, **Assets**, **Tools**, **Docs**.
3. **Optional sections about the feature,** such as Rukul's "The tour" and "The fire".
4. **`## Checks`.**
   - **Gradle:** the tasks, with test counts and lint errors.
   - **Content editor:** its suite, `serve.py --check` and `tools/clips.py check`.
   - **Blender,** for an asset: what was measured or rendered.
   - What ran on the emulator, and what didn't.
   - "**Not run on a headset yet.**" when true.
   - `Evidence: docs/evidence/<topic>/`.
5. **`## Known issues`** (with their F-numbers) and/or **`## Notes`.**
6. **Last line:** ``Details are in `docs/PROGRESS.md`, "<section>".``

**Commits.**
- Headline: `<Feature>: <what changed>`.
- Body: plain sentences or `- ` bullets.
- End with a `<Feature>: checks, evidence and docs` commit.

**Docs.** Each feature gets:
- a docs/PROGRESS.md section at the end, ``## <Title> (branch `feature/technomancer/<topic>`, <date>)``, with `### Human request and decisions (<date>)`, `### Done`, `### Checks` (a Step | Result table), `### Findings` when there are any, `### Deviations` and `### Human checklist`;
- findings numbered on from the highest F-number in use, open PRs included (Rukul's PR #2 has F54–F59);
- evidence in `docs/evidence/<topic>/`.

### TechnomancerDev's sessions (Claude desktop app)
- **Folders.** `D:\Freelance\PICO_XR_SpatialApps\07_Adventio\Repo\` holds:
  - `pico-adventio`, the main clone;
  - one worktree per feature or asset, `pico-adventio-<slug>`, such as `pico-adventio-rukul`.
- **Outside git, in `07_Adventio\`.** `tools/workspace/setup_workspace.ps1` writes these (see "Restoring the workspace"):
  - `CLAUDE.md`, which only imports this file;
  - `.mcp.json`, with only `blender`, on port 9877;
  - `.claude\launch.json`: the content editor on 8766 and 8767 and the UI mockups on 8777, with absolute paths into the clone. The repo's `.claude/launch.json` has paths relative to the repo root, which don't resolve from the workspace.
- **Source material, also outside git.** GitHub doesn't have it, so it needs a backup of its own. Nothing in it is read by the build.
  - `Content\`: the raw Sunlit Grove clips and thumbnails, `rukul_reference.png` (Rukul's Wrath's look), and `Voice\sg_*.mp3`, the raw narration, renamed into `assets/voice/fantasy-sunlit-grove/<clip>.mp3`.
  - `ChooseYourPath\`: sergio-nnz's original brief (`ChooseYourPath_PendingTitle.docx`) and `Stories and Prompts.docx`, the Sunlit Grove's video prompts.
  - `Thumbnail Prompts.docx`: the image prompts for the three genre cards and the three companion portraits.
  - PRD v1.5 as `.md` and `.docx` (docs/PRD.md and `docs/PRD_Product_v1.5.docx` are the repo's copies), and PRD v1.4's `shotlist.csv` and `fantasy-sunlit-grove.json`, which the repo's `docs/` versions replace.
- **Where sessions start.** In `07_Adventio` (the PICOXR-Adventio preset), so they get the `blender` MCP and the launch entries. They then work in their own worktree.
- **One session per asset.** When TechnomancerDev asks for a new asset, an Adventio session starts a dedicated session for it instead of building it in place:
  1. Pick a lowercase-hyphen slug, and check that no branch or folder uses it.
  2. From the main clone: `git fetch origin --prune`, then `git worktree add --no-track -b feature/technomancer/<slug> ../pico-adventio-<slug> origin/main`.
  3. Call `start_session` (`user_asked`, `fresh`, cwd `07_Adventio`) with title `<Asset name> asset` and name `asset-<slug>`. The brief gives the request in TechnomancerDev's words, the worktree's path, and "Follow CLAUDE.md".
  4. File it under the **PICOXR-Adventio** sidebar group and share its link.
- **The emulator.** Don't start or stop the shared emulator (`PICO_6.1`) unless TechnomancerDev says so (2026-10-29).

### Restoring the workspace
If the Windows workspace is lost, GitHub and the script bring back everything but the source material. Nothing here changes sergio-nnz's files or setup.
1. **Git LFS.** It's in Git for Windows' system config here, so a clone fetches the clips, art and models. On a new machine, run `git lfs install` once first.
2. **Clone.** `git clone https://github.com/UayBalam-Studios/pico-adventio.git D:\Freelance\PICO_XR_SpatialApps\07_Adventio\Repo\pico-adventio`
3. **Run the script.** `powershell -ExecutionPolicy Bypass -File D:\Freelance\PICO_XR_SpatialApps\07_Adventio\Repo\pico-adventio\tools\workspace\setup_workspace.ps1`
   - It writes the workspace's `CLAUDE.md`, `.mcp.json` and `.claude\launch.json`, pointing at the clone it runs from. A different file already there is kept as `<name>.bak`.
   - It lists the tools it finds and the ones missing (Git LFS, python3.11, uvx and its Python 3.14, Blender, the JDK, the Android SDK, pico-cli, ffmpeg), and installs nothing.
   - It never runs `pico-cli setup`.
   - `-BlenderPort`, `-BlenderPath`, `-Python` and `-Workspace` override the defaults.
   - Run from a worktree, it points the workspace at that worktree instead. Rerun it from the main clone to switch back.
4. **The source material.** Copy `Content\`, `ChooseYourPath\` and the documents back into `07_Adventio\` from their backup.
5. **Reopen in the desktop app.**
   - Start a session in `07_Adventio` and approve its `blender` MCP server.
   - Recreate the **PICOXR-Adventio** sidebar group and the PICOXR-Adventio preset (folder `07_Adventio`). The app keeps those, not the repo.
6. **Branches.** Feature branches come back from `origin` (`git worktree add ../pico-adventio-<slug> feature/technomancer/<slug>`). Work that was never pushed is lost.

## Asset pipeline: Tripo → Blender → Adventio (added 2026-11-03)
- **The rules above apply as they are.** A final prop is `props/<id>.glb`, 1.0 unit tall with its pivot at the bottom center, added through the content editor's Props tab ("Prop models" in the Rules). PERF-06 allows at most 10,000 triangles and 1024² textures a prop, and 60,000 triangles a story. A story's creature is a skinned model built by a script in `tools/blender/` from its Tripo model (`build_rukul.py`, on Rukul's branch).
- **The steps.** Details, the prompt template and the Blender settings are in docs/assets/tripo-pipeline.md.
  1. Write the Tripo prompt from the story and the catalog row, and save it as `design/source/props/<id>/tripo.md`.
  2. TechnomancerDev generates the model in Tripo and downloads the GLB. A prop's download stays outside the repo, in `07_Adventio\Assets\<id>\`. A creature's goes in `design/source/<story-id>/` (Git LFS), because its build script rebuilds from it.
  3. In Blender:
     - apply its transforms;
     - scale it to 1.0 m tall, with the pivot at the bottom center and its front facing −Y (+Z in glTF);
     - decimate it to at most 10,000 triangles;
     - resize its textures to 1024².
  4. Add it through the Props tab, place it in the stories and run the checks. Commit the model, the catalog, the story files and `tripo.md`.
- **Blender on the Windows machine.**
  - Blender 5.2 with the Blender Lab MCP extension v1.0.3 (`bl_ext.user_default.mcp`). The extension's saved port stays 9876.
  - Adventio's bridge runs on port **9877**. Neon Marimba and the Roblox project use the default 9876, and Gaia uses 9878.
  - Start it from the main clone with `& "C:\Program Files\Blender Foundation\Blender 5.2\blender.exe" --python tools\blender\blender_bridge.py -- --port 9877`. `tools/blender/blender_bridge.py` takes the port, stops a bridge the extension autostarted on its saved port, and leaves the extension's saved preferences alone.
  - `07_Adventio\.mcp.json` registers the `blender` MCP with `BLENDER_MCP_PORT=9877`. Its uvx is pinned to `--python 3.14`: without the pin, uvx picks a broken CPython 3.11.13 in the Claude app's private AppData and the server dies with "Connection closed" (2026-10-28).
  - The bridge speaks null-delimited JSON on its port, `{"type": "execute", "code": "...", "strict_json": false}`, as the MCP's `execute_blender_code` does, so a script can drive Blender when a session hasn't loaded the MCP.
  - `build_rukul.py` runs through the bridge or with `blender --background --python`.

## TechnomancerDev's Windows machine (added 2026-11-03)
The Stack table above was recorded on sergio-nnz's machine. This one differs as below (checked 2026-11-03). The commands above work unchanged unless a row says otherwise.

| Item | This machine |
| --- | --- |
| Shells | PowerShell 5.1 (primary) and Git Bash |
| PICO CLI | 0.6.1, global npm at `%APPDATA%\npm\pico-cli`. The Terminal panel note above applies |
| PICO setup | None in Adventio clones ("Working together"). The global `%USERPROFILE%\.pico\.pico-env.json` is **unity**, for the Unity projects |
| JDK for Gradle | Eclipse Temurin 21.0.12.1+1 at `C:\Program Files\Java\jdk-21`, the Stack table's path, so the Gradle prefix works unchanged. `JAVA_HOME` is also set machine-wide. Temurin, not Oracle, because Oracle's free terms for JDK 21 updates ended in September 2026 |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk` (platforms android-35 and android-37.0). There's no local.properties, so add `$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk";` to the Gradle prefix |
| Emulator | AVD **`PICO_6.1`**, bundle 6.1.0, in `%USERPROFILE%\.pico\avd` (not `~\.android\avd`), with the bundle in `%LOCALAPPDATA%\PICO\sdk\6.1\emulator`. It's shared with other projects and boots in about 2 minutes: `pico-cli emulator start --avd PICO_6.1 --watch -y` |
| Python | `python3.11` is `C:\Users\m_riq\.local\bin\python3.11.exe`, uv's CPython 3.11.16 in `C:\Users\m_riq\.local\share\uv\python`. `C:\Python314\python.exe` (3.14) runs the Blender MCP. `python3` in Git Bash is the Windows Store stub |
| Installs from Claude's shells | The Claude desktop app is an MSIX package: what its shells write under `%APPDATA%` lands in `%LOCALAPPDATA%\Packages\Claude_pzs8sxrjxfjjc\LocalCache\`, where other programs don't see it. Install per-user tools outside AppData (uv's Pythons went in with `UV_PYTHON_INSTALL_DIR`). A stray CPython 3.11.13 stuck there is harmless |
| ffmpeg | Not installed. The content editor's thumbnails need it; `tools/clips.py` doesn't. Ask before installing it (Rules) |
| Spatial Editor | 6.1.9 at `%LOCALAPPDATA%\PICO\sdk\6.1\editor\SpatialEditor`. Rukul's fire scene was saved with it, so the project file says 6.1.9 on his branch |
| Blender | 5.2 at `C:\Program Files\Blender Foundation\Blender 5.2\blender.exe` ("Asset pipeline") |
| Git | Git LFS 3.5.1 in Git for Windows' system config, and `core.autocrlf=true` |

**Notes:**
- **Gradle:** prefix each command with `$env:JAVA_HOME='C:\Program Files\Java\jdk-21'; $env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk";`. Kotlin 2.1 writes a `.kotlin/` folder at the repo root that `.gitignore` doesn't list: leave it untracked.
- **Content editor:** a second copy on port 8767 (`content-editor-8767` in the workspace's launch.json) serves when 8766 is already taken, such as by an editor TechnomancerDev started.
