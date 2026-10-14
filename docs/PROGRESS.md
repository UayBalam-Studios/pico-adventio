# Adventio — Progress

PRD: docs/PRD.md (v1.5, saved unchanged on 2026-10-12). Evidence: docs/evidence/phase-N/.

| Phase | Status |
| --- | --- |
| 0 — Environment & scaffold | Done on the emulator (2026-10-12); human device steps pending |
| 1 — Spatial shell & playback probe | Closed on 2026-10-13: done on the emulator, deviations logged; human device steps pending |
| 2 — Core vertical slice (placeholder clips) | Not started |
| 3 — Progress, achievements, settings & resume | Not started |
| 4 — All content, clips & Chinese | Not started |
| 5 — Polish, performance & accessibility | Not started |
| 6 — Platform services & store readiness | Not started |

## Phase 0 — Environment & scaffold (2026-10-12)

### Done
- **Environment**
  - Node v24.19.0, npm 11.17.0, Git 2.42.0, Git LFS 3.4.0.
  - pico-cli updated 0.5.0 → 0.6.0 with `pico-cli update --yes`.
  - `pico-cli setup --agent-tool claude-code --platform spatial --region us --scope local --project <repo> --yes` installed pico-spatial-agentic-tools 0.6.0 and pico-general-agentic-tools 0.1.0 at local scope.
  - `pico-cli doctor --format json --platform spatial --agent-tool claude-code` reports PARTIAL (usable): runtime, CLI, plugin, project context, knowledge, emulator and Android SDK are ok. The remaining warnings are listed under Known issues.
- **Scaffold**
  - `pico-cli project create --template planar --name Adventio --package com.uaybalam.adventio --dir ../adventio-scaffold`, moved into the repo root unchanged (commit efc5191).
  - SpatialUI self-check passed: the root is wrapped in `PicoTheme`, with no Material/Material3 imports or dependencies.
- **`:core`**
  - Kotlin JVM module, JVM target 11, same Kotlin plugin version and JUnit as the template.
  - `CoreInfo.kt` (`CORE_VERSION = 1`) and `log/EvtFormat.kt` (TECH-02). `:app` depends on `:core`.
- **`:app`**
  - `log/CyLog.kt` (tag `Adventio`). The template's `platform/SpatialApplication.onCreate` emits `app_started`; Phase 1 renames it to `AdventioApp`.
  - `androidResources { noCompress += listOf("mp4", "jpg", "glb") }` (AGP 8.13 DSL).
- **Repo config**
  - `.gitignore`: the PRD list plus the files that pico setup manages.
  - Git LFS: `git lfs install --local`; `.gitattributes` tracks `app/src/main/assets/video/**/*.{mp4,jpg}` and `app/src/main/assets/props/*.glb`, and pins `gradlew` to LF.
- **docs/**
  - `PRD.md` and `PRD_Product_v1.5.docx`.
  - `ui/01_theater_mockup.png`, `ui/02_director_diagram.png`, `ui/03_story_flow.png`.
  - `content/stories/fantasy-sunlit-grove.json`.
  - `placeholder-assets.md`.
- **Build and tests**
  - `.\gradlew.bat :app:assembleDebug :core:test testDebugUnitTest` reports BUILD SUCCESSFUL. Debug APK is 32.8 MB.
  - Tests: CoreSmokeTest 1/1, EvtFormatTest 3/3, template ExampleUnitTest 1/1.
- **Emulator verification** (emulator-5554, `Pico_Emulator_6_1`, bundle 6.1.0)
  - Installed and launched.
  - `docs/evidence/phase-0/logcat.txt` contains `I Adventio: EVT app_started`.
  - `launch.png` shows the empty planar template window in the emulator room (not black).
  - `errors.txt`: the error-level lines are SDK/system noise; 0 FATAL/ANR.
- **Emulator auto-reconnect:** the emulator runs under `pico-cli emulator start --avd Pico_Emulator_6_1 --watch -y`, which restarts it if it exits or adb goes offline.

### Recorded values
- Spatial SDK BOM 6.1.9: the same version PICO's samples use.
- Kotlin 2.1.20, AGP 8.13.2, Gradle 8.13: from the template. The PRD's sample note says Kotlin 2.0.0 / AGP 8.8.0; the template wins (rule 4).
- compileSdk / minSdk / targetSdk 35 / 35 / 35; ABI arm64-v8a; JVM target 11.
- Template permissions: none declared (no `<uses-permission>` in the manifest).
- Window size unit: dp.
- Emulator video: the 6.1 knowledge base lists 8K and HEVC as unsupported on the emulator. H.264 is not listed, so the Phase 1 probe is expected to play on the emulator.

### Deviations
- **D1. Python 3 and ffmpeg are not installed.** The human chose to defer them on 2026-10-12.
  - Phase 0's goal "the dev machine can generate placeholder clips" is not met.
  - The human may supply the placeholders instead. The exact list, by phase, is in docs/placeholder-assets.md.
  - Phase 1 tasks 7 and 8 need either the tools or those files.
- **D2. The PRD bundle is incomplete.** The human chose to proceed anyway.
  - docs/content/ has only `stories/fantasy-sunlit-grove.json`. `genres.json`, `companions.json` and the other 5 stories are missing.
  - docs/video/shotlist.csv is missing. The available file, Downloads/shotlist.csv, is v1.4: it has `fantasy-drowned-library` rows and no Sunlit Grove rows, so it was not copied.
  - Part B step 0 says to stop here. These files are needed before Phase 2.
- **D3. The docs/ui/ PNGs were extracted from the Product PRD .docx.** They were matched by their captions: "Theater mockup", "Director diagram from the brief" and "Story flow from the brief".
- **D4. Files written by `pico-cli setup --scope local`.**
  - Gitignored: `.claude/settings.json` (absolute hook paths), `.pico-env.json`, `.claude/skills/` and `.claude/hooks/` (re-synced by setup).
  - Committed: `.mcp.json`, the plugin-context links in CLAUDE.md, and `PICO-*-AGENTIC-TOOLS.AGENTS.md`.
- **D5. pico-cli 0.6.0 command changes.** `doctor` has no `--project` flag (the PRD's §0 command uses one), so it runs from the repo root. `setup` now needs `--region` (the human chose `us`).
- **D6. JAVA_HOME isn't set system-wide.** Gradle runs with `$env:JAVA_HOME='C:\Program Files\Java\jdk-21'` for each session.
- **D7. The emulator watcher runs as a background task in Claude's shell.** The desktop app's Terminal panel runs in a virtualized AppData and can't see `%APPDATA%\npm`, where pico-cli is installed.
- **D8. Commit attribution:** commits carry no Claude co-author line, per the human. `.claude/settings.local.json` turns attribution off.

### Known issues
- **K1.** `pico-cli setup` couldn't upgrade graphify_vault because a file was locked. The existing graphify 0.5.8 works: `pico-cli knowledge doctor` reports SUCCESS. Re-run the same setup command with no Claude session open to finish the upgrade.
- **K2.** Remaining doctor warnings:
  - Perf dependencies: run `pico-cli perf doctor install --all` before the Phase 5 perf work.
  - JAVA_HOME (D6).
  - The Spatial Editor isn't installed; it isn't needed yet.
- **K3.** This repo now has a local 0.6.0 plugin setup, while the global (user-scope) Claude Code plugin is still 0.5.0. Restart Claude Code in the repo and approve the project MCP prompt so the local plugin and MCP load.
- **K4.** Resolved in Phase 1: the mockups are exported into docs/ui/mockups/.
- **K5.** The emulator watcher started from Claude's shell may end with that Claude session. Restart it with the CLAUDE.md command. It was restarted on 2026-10-13 at 00:14 after the Phase 1 sleep test (F4).

### Inputs needed
- **Before Phase 1:** resolved. The human supplied the first Sunlit Grove clips, Python 3.11 was already on the machine for the prop generator, and the mockups were exported (K4).
- **Before Phase 2:** `docs/content/genres.json`, `companions.json` and the other 5 stories, plus the v1.5 `docs/video/shotlist.csv` (89 rows, including `fantasy-sunlit-grove`).
- **Hardware:** a PICO Space Pro or remote testing (D-26).

### Human device checklist (PICO Space Pro)
- [ ] If no PICO Space Pro is available, ask PICO for a device or remote testing (SOW §4.4) and record the expected date here; the device steps below wait for it.
- [ ] Record the headset's PICO OS build and display refresh rate in CLAUDE.md.
- [ ] Record whether controllers are available for testing.
- [ ] Install the debug APK on the headset with `pico-cli app install app\build\outputs\apk\debug\app-debug.apk --replace -d <device>` and launch it; the template window appears.

## Phase 1 — Spatial shell & playback probe (2026-10-12 → 2026-10-13)

### Human decisions
- **One window, as in the mockups.** Setup and story are states of the same theater window: the screen region shows the pick or the clip, and the console under it always holds navigation and the main action. This replaces the PRD's LobbyWindow + TheaterWindow (see P1-D1).
- **Mockups:** exported from claude.ai as the free "Project archive" into docs/ui/mockups/ (not the standalone HTML export, which uses Claude usage).
- **Content:** the human supplied the first Sunlit Grove clips and thumbnails in `content/` and allowed moving and renaming them.
- **Phase 1 closed as is (2026-10-13)**, with the deviations below. If Phase 2 hits a roadblock, the plan gets readjusted then.
- **Final clips will be 2K**, supplied by the human. §6.5's final-clip spec (1280×720, ≤ 2.0 Mbps) isn't the target, so it needs a PRD revision (also PERF-08's size budget and `tools/clips.py check`). ffmpeg stays deferred, and task 7 (`tools/clips.py probe`, `PH_probe_*`) stays substituted by the supplied clips.
- **Clip audio won't be played.** This needs a PRD revision too: §6.5's audio line, AUD-01, and the Video volume setting (FR-23, UI-07).
- **The intro plays fine** in the probe (the human's check). The clip is usable; only its first-frame detection fails (F1).

### Done
- **Assets.** The supplied files moved to `app/src/main/assets/video/fantasy-sunlit-grove/` as `intro.mp4`, `s1.mp4`, `s1-a.mov` (sunbeam bridge), `s1-b.mp4` (lily pads, the losing option) and `s1-c.mp4` (shallow ford). Each has a 640×360 q85 `.jpg` thumbnail made from the supplied stills with .NET `System.Drawing`. The original stills are in `design/source/fantasy-sunlit-grove/` (LFS). `content/` was removed.
- **`:core`** (pure Kotlin): `config/{TheaterConfigCore,TheaterGeometry,PlaybackConfig,RunConfig}`, `nav/{LobbyRoute,LobbyNav,LobbySelection}`, `run/{Difficulty,ConfirmArm}`, `director/ClipCue`, `video/{ClipPlayback,PlaybackState,PlaybackInput,VideoCommand,OverlayCommand,FailReason,ClipMedia}` (FR-17), `content/AbilityKind`, `log/Evt`. kotlinx-serialization-json 1.8.1 and the serialization plugin are added (not used until Phase 2).
- **Unit tests:** 38 pass: LobbyNavTest 8, LobbySelectionTest 2, ConfirmArmTest 3, ClipPlaybackTest 17 (every FR-17 rule in the PRD's list), TheaterGeometryTest 3, plus Phase 0's 5.
- **Platform.** `AdventioApp` (renamed from `SpatialApplication`; creates `AppContainer`, installs the debug hooks, calls `launch(::mainApp)`), `MainApp` (`DefaultWindowContainer` → `AdventioTheme` → `AdventioWindow` with `windowConstraints` 2640×1460), `AppContainer`, and `DebugHooks` with a debug implementation and a release no-op. The manifest declares the default container `theater` (its meta-data is in CLAUDE.md).
- **Window** (`ui/windows/theater/`): `AdventioWindow` (a full-window SpatialView behind; the screen region at (520, 0), 1600×900 dp; the console at (520, 932), 1600 dp wide and up to 528 dp tall), `TheaterViewModel` (app-scoped `StateFlow<TheaterUiState>`), `TheaterSession` (window-scoped player, panel and props), `ScreenArea`, `ConsoleArea`, and the six setup screens in `setup/` (Title, Difficulty, Companion, Genre, Story, Settings) over `PreviewContent`.
  - Built-in SpatialUI components: `Button`, `IconButton`, `Icon`, `Text`, `Slider`, `Switch`, `SegmentControl`/`SegmentItem`, `HorizontalDivider`. Custom: `SelectableCard` and the settings toggle row (`spatialHoverEffect` → `clickable`/`toggleable` with `LocalIndication` → `controllerHapticFeedback`, sharing one interaction source).
  - Glass: the window's own glass is off (`materialbackground` 0) so the wings stay transparent. The screen region uses `Material.Regular` during setup and the console uses `Material.Thin`, both clipped to 24 dp corners.
  - `strings.xml` (§6.9 keys, mockup wording) and 9 vector icons.
- **Video.** `ecs/VideoPanelAssembler` (SP-04), `data/video/{VideoBackend,ClipSource,CypressVideoBackend,PosterVideoBackend}`, `domain/ClipController` (FR-17 on Main, `StateFlow<ScreenOverlayState>`).
- **Probes** (debug only). `ecs/VideoProbe` (FR-28 plus a format sweep), started by "Run probe" in the story console or DBG `probe`. `ecs/PropProbe` (SP-05 probe placement).
- **Props.** `tools/gen_placeholder_props.py` (stdlib only; 10 recipes, `--unlit`, `--ids`, `--self-test`) wrote the 10 `PH_*.glb` files and `PH_pine_tree_unlit.glb` into `app/src/main/assets/props/` (LFS). Self-test: 11 files, 0 failures, 1 documented warning (F5).
- **Debug source set.** `DebugCommandReceiver` (exported only in debug builds), `DebugHooksImpl` (StrictMode thread and VM policies, persisted DBG overrides) and `DebugSettings` (`adventio_debug`). All Phase 1 DBG commands work (the list is in CLAUDE.md).
- **Design-style verifier** (`verify-design-style.sh app/src --no-design-colors`): PASS, 0 errors, 0 warnings.

### Emulator verification (emulator-5554, 2026-10-12/13) — docs/evidence/phase-1/
| Step | Result | Files |
| --- | --- | --- |
| Launch | `app_started`, `lifecycle state=foreground`, `launch_window_shown elapsed_ms=6601–8360`, `meters_per_dp value=0.000800`, `video_panel_created w_m=1.28 h_m=0.72 y_m=0.22 z_m=-0.02`, `props_placed count=4` | 01_launch.txt, 01_title.png |
| Setup navigation | DBG `route difficulty`, `difficulty normal`, `companion aldric`, `genre FANTASY`, `story fantasy-sunlit-grove`, `route settings`, `route story`: every `lobby_route` and selection EVT is as expected | 02_nav.txt, 02_difficulty.png, 02_companion.png, 02_genre.png, 02_story.png, 02_settings.png |
| Begin story | `theater_open_requested`, `lobby_route STORY→RUN`, `clip_cued intro`, `clip_prepared ms=249–1337`, `theater_opened ms=180–967` | 03_theater.txt, 03_theater.png |
| Probe | ASSET_FD and FILE_COPY ok (table below). The two screenshots show different frames of the loop clip on the panel; they are 7 s apart because the capture tool takes about 6 s per image | 04_probe.txt, 04_probe_cleanboot.txt, 04_probe_a.png, 04_probe_b.png |
| Props | `props_placed count=4`: lit pine at LEFT_FRONT in front of the screen's left edge, pines at RIGHT_OUTER (behind the plane) and RIGHT_FLANK (unlit), 5 cm crate at the window center | 05_props.txt, 01_title.png |
| Poster backend | DBG `video_backend poster` + relaunch: no video panel, the thumbnail stays up, the story runs. Switched back to `cypress` afterwards | 05_poster_backend.txt |
| End story | `lobby_route RUN→STORY`, `theater_closed reason=user`, clip idle | 06_end_story.txt, 06_end_story.png |
| Window closed during a story | `am stack remove <task>` (what the system close control does): `lifecycle state=background`, `video_paused reason=SYSTEM`, `lobby_route RUN→STORY`, `theater_closed reason=window_closed`; the process then ends, and the next launch starts at Title | 06_window_closed.txt |
| Lifecycle | HOME has no effect on the window (shared space). Display sleep: `lifecycle state=background` + `video_paused reason=SYSTEM`. Relaunch: `foreground` + `video_resumed`, then `background` again because the emulator was still asleep (F4) | 07_lifecycle.txt |
| Process death | `run-as … kill -9` during a run: `has died: fg TOP`. The system didn't restore the window within 40 s. Relaunch → `app_started`, `launch_window_shown`, `route=TITLE run=-` (the run is lost, as SP-07 says for Phases 1–2), no crash | 08_process_death.txt, 08_after_process_death.png |
| Memory baseline | TOTAL PSS 226,223 KB (Title) and 244,664 KB (10 s into the loop clip): +18 MB, within PERF-07's +120 MB | meminfo_title.txt, meminfo_loop.txt |
| Error scan | Full session: 0 FATAL, 0 ANR, 0 StrictMode. 186 error-level lines in the app process, all SDK or system noise (grouped in the file), none tagged Adventio | 99_errors.txt, 99_app_session.txt |

### Probe results (FR-28)
| Mode | ok | prepared_ms | first_frame_ms | loop_gap_ms | completed_via | end_position_ms |
| --- | --- | --- | --- | --- | --- | --- |
| ASSET_URI | skipped: `setDataSource(path)` is documented for storage paths and URLs only | | | | | |
| ASSET_FD | yes | 491 | 596 | 207 (206–207) | callback | 10006 of 10006 (holds) |
| FILE_COPY | yes | 500 | 631 | 212 (207–212) | callback | 10006 of 10006 (holds) |

- These numbers are from the clean-boot run (04_probe_cleanboot.txt). On an emulator that had been up for hours, `onCompleted` never arrived and the stall fallback ended the clips, with gaps of 619–667 ms (04_probe.txt).
- Format sweep: `s1-a.mov` plays (first frame 613 ms); `intro.mp4` and `s1.mp4` prepare but never report a first frame (F1).
- `SOURCE_MODE` = ASSET_FD and `HOLD_MODE` = LAST_FRAME are recorded in CLAUDE.md and `VideoConfig`.
- `CypressMediaPlayer.setLoop` exists in the 6.1.9 API; looping still uses SeekTo(0). This is recorded for a later PRD revision, as task 6 asks.
- Perf gate (headset only). The emulator numbers aren't the gate, but for reference: `launch_window_shown` 6.6–8.4 s (gate ≤ 2.0 s), `theater_opened` ≤ 967 ms (gate ≤ 1.5 s), ASSET_FD `first_frame_ms` 596 (gate ≤ 500), `loop_gap_ms` 207 (gate ≤ 150).

### Deviations
- **P1-D1. One window instead of two** (D-03, SP-01, SP-02, §5.4; the human's decision). Consequences:
  - The default container is the theater (`theater`, 2640×1460 dp, ContentSize, WorldScale.Fixed, glass off). There is no LobbyWindow and no `WindowContainer(id = "theater")` opened through the navigator, so there is no RunSetup bundle (SP-02).
  - FR-01's NOW_PLAYING route becomes RUN, the story mode of the same window. UI-06 Now Playing doesn't exist, and `domain/RunRegistry` isn't needed, so it wasn't created.
  - SP-07 and F6: "Lobby closed while the theater is open" can't happen. Closing the window during a story abandons it (`theater_closed reason=window_closed`, setup back to Story), and the process ends, so the next launch starts at Title. The window's lifecycle is the default container's (`LaunchActivity`); a configuration change keeps the story.
  - FR-11 (Phase 2): "Change companion", "Choose another story" and "Lobby" will rebuild the setup stack in the same window (`LobbyNav.runEnded`) instead of closing a theater window.
  - File layout: the PRD's `ui/windows/lobby/*` and `TheaterWindow.kt` became `ui/windows/theater/{AdventioWindow,TheaterViewModel,TheaterSession,ScreenArea,ConsoleArea}.kt` and `setup/*Screen.kt`. `PreviewContent` lives in `data/content/`.
- **P1-D2. The setup flow and copy follow the mockups.**
  - A pick highlights the card, and the console's main action (Continue, Choose {name}, Begin story, Done) advances; FR-01 says "a pick advances". FR-02 still holds: there are no defaults, so each step's action stays disabled until a pick.
  - The setup screens fill the 1600×900 dp screen region the way the mockups lay them out, so UI-02–UI-05's lobby-window card sizes aren't used.
  - Wording follows the mockups where it differs from §6.9. Examples: "Choose a difficulty" for `difficulty_title`; label/value rule rows such as "Ability uses · 1 per story" and "Time to choose · 20 seconds"; "Clears stories and stats. Achievements stay." for the reset caption.
  - The Language control keeps the PRD's three options (System / English / 简体中文); the mockup shows two.
  - `continue` is a Java keyword, so its string key is `continue_action`.
- **P1-D3. The setup screen region is system glass** (`Material.Regular`), not the mockups' opaque dark backdrop. PicoTheme's adaptive labels turned dark in the emulator's bright room, which made dark-on-dark text, and the PRD allows no custom palette. On glass the labels stay readable in any surroundings.
- **P1-D4. Type roles are scaled.** `AdventioTheme` multiplies every PicoTheme type role by 26/16 so the body role is the PRD's 26 sp on the 2640 dp window. The mapping is in CLAUDE.md.
- **P1-D5. The probe clips are the supplied Sunlit Grove clips**, not `PH_probe_{loop,once}.mp4`: task 7 needs ffmpeg, which is deferred. LOOP = `s1-c.mp4`, ONCE = `s1-b.mp4`. They have no frame counter and no white "END" card, so the human judges the hold on the clip's last frame. `tools/clips.py` isn't written yet.
- **P1-D6. Probe additions:** a format sweep (`probe_format` for `intro.mp4`, `s1.mp4` and `s1-a.mov`) and a `probe_loop_detail` line (durations and how each loop ended). The probe seeks close to the end of each clip and waits up to a full play-through, because a seek lands on the keyframe before it (F2).
- **P1-D7. Completion fallback** (not in the PRD). `CypressVideoBackend` polls the position while a clip plays. When no `onCompleted` arrives, a position that stops within 150 ms of the duration for 500 ms counts as completion (`video_end via=stall`), and a late callback after that is ignored. With working callbacks it never fires (clean-boot run).
- **P1-D8. Run probe and the props probe are debug-only**, and End story is a single tap in Phase 1 (no two-tap confirmation yet).
- **P1-D9. `TheaterViewModel` is app-scoped** in `AppContainer`: `lifecycle-viewmodel-compose` isn't on the classpath, and no dependency was added.
- **P1-D10. The PICO design-to-app package-layout checker isn't applied**; the PRD's layout wins. The design-style verifier runs with `--no-design-colors` because the PRD allows no custom palette. Art colors are annotated tokens in `ui/theme/AdventioArt.kt`.

### Findings
- **F1. Fragmented MP4s play, but their first frame is never detected.**
  - `intro.mp4` and `s1.mp4` are fragmented MP4s (924 and 1,231 `moof` boxes, an empty `moov`, duration 0 in the header) at 1920×1080, H.264 Main@4.0.
  - They play through: the human confirmed the intro looks fine in the probe, where no overlay covers the panel, and `onCompleted` arrives every ~12.3 s. But `getCurrentPosition()` stays 0, so `FirstFrame` never fires.
  - In story mode the thumbnail therefore stays on top of the playing intro as a still (D-06). Left as is (the human's decision).
  - When the 2K clips arrive, check whether they're fragmented. If they are, Phase 2 needs a first-frame signal other than the playback position, or the files need a plain (non-fragmented) MP4 container.
- **F2. The supplied clips differ from §6.5**, whose resolution and bitrate the human is replacing with a 2K target:

  | File | Container | Video | Keyframes | Length (target) | Size |
  | --- | --- | --- | --- | --- | --- |
  | intro.mp4 | fragmented MP4 | 1920×1080 Main@4.0 + AAC | — | ~12.3 s (8 s) | 17.5 MB |
  | s1.mp4 | fragmented MP4 | 1920×1080 Main@4.0 + AAC | — | — (6 s) | 11.9 MB |
  | s1-a.mov | QuickTime | 1280×720 Main@3.1, 24 fps | every frame | 8.95 s (6 s) | 7.6 MB |
  | s1-b.mp4 | MP4 | 1280×720 High@3.1, 24 fps + AAC | 0 s and 7.5 s | 10.0 s (4 s) | 11.9 MB |
  | s1-c.mp4 | MP4 | 1280×720 High@3.1, 24 fps + AAC | 0 s only | 10.0 s (6 s) | 8.3 MB |

  - Together they make the debug APK 91.5 MB (Phase 0: 32.8 MB). 2K clips will be larger, so PERF-08's 150 MB clip budget needs revisiting with the PRD revision.
  - Whatever the resolution, a keyframe every 1–2 s keeps seeks precise; with the current files a seek lands at 0 s or 7.5 s (P1-D6).
- **F3. `onCompleted` is unreliable on a long-running emulator.** After a clean boot, every clip end arrives by callback. After hours of uptime the emulator's audio path stalls (OpenSL ES `pthread_mutex_lock_timeout_np returned 110`, SpatialAudioHelper start/stop churn), and neither a callback nor an error arrives at the end. P1-D7 covers it.
- **F4. Emulator lifecycle.** HOME doesn't background a shared-space window. `KEYCODE_SLEEP` backgrounds it (`Pause(SYSTEM)`, as SP-07 says), but the PICO emulator then can't be woken by key events (`mWakefulness=Asleep` stays). The emulator had to be restarted (`pico-cli emulator stop`, then the `--watch` start command). After process death the system didn't restore the window; the next launch starts at Title.
- **F5. PRD §6.6 table vs recipe.** `console_pillar`'s halfWidthFrac is 0.28 in the table, but its recipe measures 0.256 (the corners of the 0.40 × 0.30 body). The self-test reports it as a warning. The table value is the larger one, so FR-24's fit rule stays safe. A PRD revision should set 0.26, or make the body 0.40 × 0.40 (0.283).
- **F6. METERS_PER_DP is 0.0008 on the emulator**, so the panel is 1.28 × 0.72 m and the whole window is 2.11 m wide. The PRD's example `w_m=1.60` assumed 0.001. The human's SCALE check on the headset decides whether that size is comfortable (R-07).
- **F7. The emulator's screenshots lag** by a few seconds after a UI change, so evidence captures wait at least 5 s.

### Known issues
- **K6.** The placeholder pine's stacked cones leave visible gaps when seen from below. It's a placeholder; final art replaces it.
- **K7.** The SDK logs an error-level "TransformComponent already exists" when our code sets an entity's transform. The transform applies correctly; it's log noise.
- **K8.** In debug builds the 5 cm origin marker sits at the window center, inside the screen region. It goes away with PropProbe in Phase 2.
- **K9.** The debug prefs hold `probe_result front=test,…` from the DBG check. Overwrite them with the real answers (`probe_result front=<0|1>,behind=<0|1>,lit=<0|1>,hold=<0|1>`).

### Inputs needed
- **Before Phase 2**
  - Still open from Phase 0: `docs/content/genres.json`, `companions.json`, the other 5 stories, and the v1.5 `docs/video/shotlist.csv`.
  - The PRD revision for the 2K clip spec and for clip audio (decisions above), or the human's go-ahead to treat both as Phase 2 deviations.
- **When ready:** the 2K clips (they replace the files in `app/src/main/assets/video/fantasy-sunlit-grove/` under the same names).
- **Hardware:** a PICO Space Pro or remote testing for the checklist below.

### Human device checklist (PICO Space Pro) — Phase 1, one window
- [ ] Every setup screen is readable on the screen region; cards and tiles highlight on hover; Back works on every step; each step's main action stays disabled until a pick.
- [ ] Begin story switches the same window to story mode. Record the window's apparent size at the default distance. If it's uncomfortably large or small, record a SCALE value (0.6–1.4) to use from Phase 2 (R-07).
- [ ] Run probe (in the story console): the loop clip (shallow ford) plays inside the screen frame and fills it with no gap or overlap at the edges, motion is smooth, and the sound comes from the window. Record how noticeable the loop restart is (none / slight / jarring).
- [ ] The once clip (lily pads) ends and stays on its last frame (hold yes/no; "no" sets `HOLD_MODE = PAUSE_BEFORE_END` from Phase 2; R-03).
- [ ] Props:
  - Is the left tree in front of the window plane, overlapping the screen's left edge?
  - Is the right tree visible behind the plane through the transparent wing?
  - Do the trees look shaded, not black?
  - Is the unlit tree (right flank) readable (R-05, R-06)?

  Give the answers at the start of Phase 2. DBG `probe_result front=<0|1>,behind=<0|1>,lit=<0|1>,hold=<0|1>` replays them in the app.
- [ ] The origin marker sits at the window's center and looks about 5 cm tall (checks METERS_PER_DP and D-22).
- [ ] Take the headset off and put it back on during a story: the clip pauses and resumes. Close the window with its system control during a story and record what happens (expected: `theater_closed reason=window_closed`, the app closes, and the next launch starts at Title).
- [ ] With Claude, record the headset memory baseline and the perf-gate numbers in CLAUDE.md.
