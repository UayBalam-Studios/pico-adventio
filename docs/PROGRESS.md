# Adventio — Progress

PRD: docs/PRD.md (v1.5, saved unchanged on 2026-10-12). Evidence: docs/evidence/phase-N/.

| Phase | Status |
| --- | --- |
| 0 — Environment & scaffold | Done on the emulator (2026-10-12); human device steps pending |
| 1 — Spatial shell & playback probe | Closed on 2026-10-13: done on the emulator, deviations logged; human device steps pending |
| 2 — Core vertical slice (placeholder clips) | Done on the emulator (2026-10-13), deviations logged; polished on 2026-10-14 (mockup corners, achievements descoped); the other five stories drafted on 2026-10-14; waiting for the human's review and device steps |
| 3 — Progress, achievements, settings & resume | Done on the emulator (2026-10-16): saved progress, Resume after process death, saved settings, and Text size and Reduce motion applied (moved up from Phase 5); achievements descoped; waiting for the human's device steps |
| 4 — All content, clips & Chinese | English part done on the emulator (2026-10-16): all six stories won by DBG autoplay, the art loader, `tools/clips.py check`; Chinese (tasks 6–9) waits until all the stories are final (the human's decision); waiting for the human's device steps |
| 5 — Polish, performance & accessibility | Not started. Text size (UI-15) and Reduce motion (D-23) already apply (Phase 3); Phase 5 re-checks them in Chinese |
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
  - Correction (Phase 2, F8): in Phase 1 the panel actually drew over the screen region's overlays, so the playing intro showed, not its thumbnail. Since Phase 2 the overlays are on top and the intro does show as its thumbnail.
  - **Resolved on 2026-10-15:** both files were remuxed losslessly into regular MP4s and now report a first frame (see "Clip remux" at the end).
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

## Phase 2 — Core vertical slice (2026-10-13)

### Human decisions
- **One window** (from Phase 1). Begin story, Restart, Play again and Try again run inside the open window; Results and Exit story route the same window back into setup.
- **Content: draft now, swap later.** Claude drafted `docs/content/genres.json` and `companions.json`. Each has a top-level `"draft"` note, which the decoder ignores. The human's validated files replace them unchanged.
- **Missing clips: labeled stills** (`PH_<name>.jpg`) until the 2K clips arrive. No ffmpeg.
- **Props: only during a story.**
- **Clip audio: removed.** The player always runs at volume 0, and the Video volume setting is gone.

### Done
- **Content** (`docs/content/` → `app/src/main/assets/content/`, copied unchanged):
  - `genres.json`: FANTASY, SCIFI and ACTION. Names and taglines come from the mockups; `style` from the v1.4 shotlist's brief prefixes; `accent` is the mockup gold, blue and orange.
  - `companions.json`: Sir Aldric (REVEAL, Truthsworn), Rook Alvarez (GUARD, Stunt Double) and Captain Mara Quill (GAMBLE, Lucky Vector), per §6.3. Rook's and Mara's backstory, presentation, rescue and fail lines are drafts.
  - `props/catalog.json` (§6.6), written by `tools/gen_placeholder_props.py --catalog`.
  - All files pass FR-21.
- **Labeled stills.** New `tools/gen_placeholder_stills.ps1` (PowerShell + .NET `System.Drawing`, built into Windows) wrote 14 `PH_<name>.jpg` files (640×360, q85): Sunlit Grove `s2`, `s3`, `s2-a…c`, `s3-a…c` and `epilogue`; the companions' `presentation`, plus `rescue` for Rook and Mara. Each still shows the genre accent at 60% brightness (companions `#7A6FB0`), a "PH" tag, the clip id (shrunk to fit) and "{BEAT} · loop|once · {target}s".
- **`:core`** (pure Kotlin, test-first):
  - `content/`: models, `ContentCodec`, `ContentValidator` (every FR-21 rule; lengths in code points), `ClipIds` and `ContentBundle`; `config/ContentLimits`.
  - `run/`: `Rng` (FR-05 xorshift64*), `RunModel` (RunSetup, RunPhase, RunAction, RunEffect, RunState), `RunEngine` (FR-06–FR-10, FR-12), `AbilityRules` and the `RunUi` projection. `RunConfig` gains the FR-06 timings.
  - `director/Director` (FR-15), `progress/` (ProgressReducer FR-13, AchievementPolicy FR-14, `config/AchievementConfig`) and `props/PropPlanner` (FR-24).
- **App:**
  - `data/content/AssetContentRepository` (FR-20; `content_loaded`, `story_invalid`, `content_failed`).
  - `data/video/ClipLibrary` (FR-16): `.mp4` > `.mov` > `PH_.mp4`, `.jpg` > `PH_.jpg`, `clips_indexed`, DBG `hide_clip`.
  - `data/progress/InMemoryProgressStore` and `domain/ProgressRepository` (`story_completed`, `achievement_unlocked`).
  - `domain/StoryDirector` (one per run: effects → Director → `TheaterSession.cue`, Main-thread ticks, the Hard countdown refreshed every 250 ms).
  - `ecs/PropRenderer`: loads off Main, caches up to 8 templates and clones repeats (`instancing=clone`), sets transforms through the entity's existing `TransformComponent` (K7 gone), fades in over 400 ms with `OpacityControllerComponent`. `PropProbe` and the origin marker are gone (K8).
  - `TheaterViewModel` orchestrates the run; `PreviewContent` is deleted.
- **UI** (docs/ui/mockups/Theater.dc.html story states):
  - Story console: companion chip with charge pips; "Introduction / Scene n of 3 / Epilogue · {difficulty}" with three pips; the REVEAL `ButtonChip` "Use {ability} ({n} left)"; the Hard countdown chip (a draining `CircularProgressIndicator`, m:ss, "Hurry" at ≤ 5 s); a Pause `IconButton`; narration (scrolls when long) with Continue at its end; entrance, rescue, hint and notice rows; and the cards.
  - New composables: `OptionCard` (UI-10: 900 ms rotationY flip, the Danger mark with icon + label + error border, 40% for the cards not chosen), `PauseMenu` (UI-11), Results (UI-12), `AchievementBanners` (UI-16) and `ui/common/TwoTapButton` (also Settings → Reset).
  - Screen region: the paused dim (UI-08), and the title chip on every new run.
  - Setup on real content: the companion detail ("{tag} — {line}", "Carries {equipment}", §6.3 effect text); genre cards with the content accent and the `ic_genre_{fantasy,scifi,action}` glyph at 25% (UI-13); story cards with the intro thumbnail and "Won on {difficulty}"; Play waits for the content (a spinner, or "Content couldn't be loaded").
  - Settings: no Video volume.
- **Debug commands** (§5.7, Phase 2 rows; the list is in CLAUDE.md): `seed`, `continue`, `choose`, `ability`, `pause`/`resume`, `background`/`foreground`, `restart`, `exit_story`, `results`, `hide_clip`, `complete_story`, `reset_progress`, and a fuller `dump_state`.
- **Tests:** 102 `:core` tests pass (Phase 1: 38): RunEngineTest 22, ClipPlaybackTest 18, ContentValidatorTest 10, LobbyNavTest 8, ProgressReducerTest 6, AchievementPolicyTest 5, PropPlannerTest 5, TheaterGeometryTest 4, RngTest 4, AbilityRulesTest 4, ContentCodecTest 3, ConfirmArmTest 3, EvtFormatTest 3, ClipCompletenessTest 2, DirectorTest 2, LobbySelectionTest 2, CoreSmokeTest 1. `:app` keeps the template's ExampleUnitTest.
- **GambleSeeds** (Mara on Normal, picking scene 1's losing option `s1-b`): **win = 1, loss = 4**.
- **Checks:** `:app:assembleDebug`, `:app:compileReleaseKotlin`, `testDebugUnitTest` and `:core:test` are green. Lint: 0 errors, 39 warnings (template leftovers, the PRD strings that lint calls plural candidates, the debug receiver). Design-style verifier: PASS, 0 errors, 0 warnings. Props self-test: 11 files, 0 failures. `catalog.json` matches the generator.

### Emulator verification (emulator-5554, 2026-10-13) — docs/evidence/phase-2/
| Step | Result | Files |
| --- | --- | --- |
| 00 Launch | `content_loaded genres=3 companions=3 stories=1 skipped=0`, `clips_indexed final=5 ph=0 missing=14` (the 14 stills), `video_panel_created … z_m=0.00`, Title with live stats | 00_launch.txt, 00_title.png |
| 01 Begin story | `seed 4242` … `begin` → `run_started … seed=4242`, `clip_cued beat=SETTING`, `props_placed count=6 front_allowed=true behind_allowed=false instancing=clone` | 01_begin.txt, 01_begin.png |
| 02 Continue ×2 | INTRO → COMPANION (Aldric's labeled still and "Sir Aldric is with you…") → PRESENT → CHOOSE, `options_shown scene=0 order=s1-c,s1-b,s1-a` | 02_continue.txt, 02_companion.png, 02_choose.png |
| 03 REVEAL | `ability_used kind=REVEAL scene=0 charges_left=0`; the lily pads card shows the Danger mark; the chip drops to "(0 left)", disabled | 03_reveal.txt, 03_reveal.png |
| 04 Safe path | s1-a (the real `.mov`: `clip_first_frame`), s2-a, s3-b, EPILOGUE (stills) → `run_won`, `story_completed first=true difficulty=NORMAL`, `achievement_unlocked FIRST_WIN`; Results: "You win: The Sunlit Grove", the banner, Play again / Choose another story / Lobby | 04_safe_path.txt, 04_safe_s1.png, 04_epilogue.png, 04_results_won.png |
| 05 Play again | `run_restarted old new`, a new SecureRandom seed, props kept (no second `props_placed`), the title chip again, Continue disabled for INTRO's 4 s | 05_play_again.txt, 05_play_again.png |
| 06 GUARD rescue, then a loss | Rook: s2-c → DANGER → `rescue kind=GUARD result=saved`, `achievement_unlocked RESCUED`, RESCUE ("Or so you thought — …" plus Rook's line); s3-a → `run_phase DANGER→LOST`, `clip_cued beat=LOSS` (same clip), fade to black, `run_lost scene=2` | 06_guard_rescue_loss.txt, 06_danger.png, 06_rescue.png, 06_lost_faded.png |
| 07 GAMBLE | Mara, seed 1: `rescue kind=GAMBLE result=saved`, `LUCKY_BREAK`. Seed 4: `result=failed`, `run_lost scene=0`; Results show her fail line and "A losing choice · Hop across the giant lily pads". Change companion routes to COMPANION | 07_gamble.txt, 07_gamble_saved.png, 07_gamble_failed.png |
| 08 Hard timeout | The countdown chip, "0:05 Hurry" in the warning style, then `choice_made scene=0 option=s1-a losing=false by=timeout` | 08_hard_timeout.txt, 08_countdown.png, 08_hurry.png |
| 09 Hidden clip | `hide_clip fantasy-sunlit-grove/s1` → `clip_missing clip=fantasy-sunlit-grove/s1`, its thumbnail as the still, the debug chip; the run continues. `hide_clip none` afterwards | 09_hide_clip.txt, 09_hidden_clip.png |
| 10 Pause and lifecycle | DBG `pause`: the console's pause menu and the screen's dim over the paused video. `background` → `run_paused reason=SYSTEM`, `video_paused reason=SYSTEM`; `foreground` → `run_resumed reason=SYSTEM`, `video_resumed`; `dump_state` before and after | 10_background.txt, 10_paused_video.png |
| 11 Setup on content | Title "Stories won 1 of 6 · Achievements 3 of 6"; companion detail; genre cards with accents and glyphs ("1 of 2 won", Coming soon); story card with "Won on Normal"; Settings without Video volume | 11_setup.txt, 11_title_stats.png, 11_companion.png, 11_genre.png, 11_story.png, 11_settings.png |
| 12 Easy | `hint_shown scene=0`: the "Hint" pill and the italic hint above the cards; two charge pips, "Use Truthsworn (2 left)" | 12_easy_hint.txt, 12_easy_hint.png |
| Memory | TOTAL PSS 257,024 KB after a full story (Phase 1: 226,223 on the Title, 244,664 in the loop clip): within PERF-07's +120 MB | meminfo_after_story.txt |
| Error scan | One uninterrupted session (a win, a GUARD rescue, a loss, a pause): 0 FATAL, 0 ANR, 0 StrictMode, empty crash buffer. 162 error-level lines, all SDK or system (CypressPlayer codec messages, OpenSL ES, IPC), none from Adventio; no "TransformComponent already exists" | 99_app_session.txt, 99_crash_buffer.txt |

Before-fix captures are kept for the findings: `f8_before_depth_fix_paused.png` (the dim hidden behind the panel) and `f10_before_fade_fix_lost.png` (no fade on a still).

### Deviations
- **P2-D1. One window** (P1-D1). `RunSetup` is built in the view model; there is no window bundle, no RunRegistry and no Now Playing. FR-11's "close the theater" routes become `LobbyNav.runEnded(COMPANION | STORY | TITLE)`; Exit story returns to STORY.
- **P2-D2. Drafted content.** `genres.json` and `companions.json` are Claude's drafts, flagged `"draft"`. Rook's and Mara's copy is placeholder writing.
- **P2-D3. Labeled stills instead of `PH_` videos** (the human's decision), and `tools/clips.py` stays deferred (it needs ffmpeg, the v1.5 shotlist and all six stories). ClipCompletenessTest requires a thumbnail for every expected id and keeps the 14 ids without video on a pending list, which the 2K clips will empty.
- **P2-D4. `.mov` accepted.** ClipLibrary prefers `.mp4`, then `.mov`, then `PH_.mp4`.
- **P2-D5. Clip audio muted, Video volume removed** (the human's decision; AUD-01, FR-23, UI-07 need the PRD revision).
- **P2-D6. Layout follows the mockups:** Continue sits at the end of the narration row (UI-09 puts it in the action row); achievement banners are side by side (UI-16 stacks them); the pause menu covers the console (UI-11: a 560×360 popup).
- **P2-D7. The SpatialView sits on the window plane** (F8). Its 3D origin now matches D-22, SP-04 and SP-05.
- **P2-D8. Nothing behind the window plane** (F9). `TheaterConfig.BEHIND_ALLOWED = false`:
  - The video panel sits 1 mm in front of the plane (`VIDEO_PLANE_Z_M`) instead of SP-04's −0.02 m.
  - The outer prop slots stand at +0.02 m instead of SP-05's −0.12 m (`PropPlanner`'s new `behindAllowed` fallback, still behind the flanks at +0.06).
  - The screen overlays float 8 dp (6.4 mm) in front of the plane with `Modifier.offset(z)`, and the panel carries `SortAsUIElementComponent(−0.05)`, so UI-08's overlays always draw over the video.
  - The headset's "behind" answer can restore SP-04's and SP-05's values.
- **P2-D9. The loss fade also covers stills** (FR-17). Phase 1's ClipPlayback faded only a playing clip; a LOSS cue on a clip that is showing its still (missing or failed) now fades too, without a second `clip_missing`.
- **P2-D10. Text on dark scrims uses `labelPrimaryLight`** (the title, clip-missing and Won chips, the paused dim and the genre backdrop). The adaptive `labelPrimary` turns dark in bright rooms (P1-D3).
- **P2-D11. Probe defaults used:** front allowed, lit props, hold on the last frame, SCALE 1.0, because the headset checks haven't run. "Behind" uses the emulator's answer (F9). The intro shows as its thumbnail (F1).
- **P2-D12. DBG `complete_story`** records the win with the current selection's companion and difficulty (Aldric and Normal when none).

### Findings
- **F8. A SpatialView's 3D origin isn't on the window plane by default.**
  - The 6.1 knowledge base ("Depth and layout") puts it at the center of the view's depth box, half the window depth in front of the 2D content.
  - In Phase 1 the panel therefore floated well in front of the screen region. It looked about 17% larger, and it covered every UI-08 overlay: thumbnail, stills, black fade, chips.
  - `Box(Modifier.alignDepth(DepthAlignment.DepthBack)) { SpatialView(Modifier.requiredDepth(0.dp)) }` (the knowledge base's method 1 for video players) puts the origin on the plane. The panel now lines up with the screen region exactly.
- **F9. On the emulator, 3D content behind the window plane doesn't render.** Both the panel at −0.02 m and the outer props at −0.12 m vanished. A panel exactly on the plane z-fought the 2D dim (stripes), hence the 1 mm offset and the floating overlays (P2-D8).
- **F10. The loss fade didn't apply to a still** (P2-D9). It's fixed, with a ClipPlayback test.
- **F11. Emulator timings, for reference** (the perf gate is headset-only): the `.mov`'s first frame arrives in 0.4–1.5 s; the fragmented `intro.mp4` and `s1.mp4` still never report one (F1). `theater_opened` 230–1140 ms; `launch_window_shown` 7.6–8.3 s. On a long-running emulator the stall fallback ends the clips (F3).

### Known issues
- **K7, K8:** resolved (transforms go through the existing component; PropProbe and the origin marker are gone).
- **K9:** still open (the `probe_result` prefs).
- **K10.** In debug builds the "Clip missing" chip stays above the loss's black fade.
- **K11.** Progress lives in memory until Phase 3: stopping the app forgets wins and achievements. Resolved in Phase 3 (`progress.json`).
- **K12.** The two-tap Restart, Exit and Reset run only by hand: `input tap` can't drive the spatial window, and the DBG `restart`, `exit_story` and `reset_progress` skip the arm.

### Inputs needed
- **Before Phase 3:** the human's review of the drafted `genres.json` and `companions.json` (or the validated files), and the headset answers below.
- **Still open:** the other 5 stories (drafted on 2026-10-14, see "Story drafts" below) and the v1.5 `docs/video/shotlist.csv`; the 2K clips (14 ids still need video, and `intro.mp4`/`s1.mp4` need a plain MP4 container so their first frame is detected); the PRD revision for the 2K clip spec and for clip audio.

### Human device checklist (PICO Space Pro) — Phase 2, one window
- [ ] Play The Sunlit Grove with each companion on Normal. Every beat shows its clip or labeled still inside the screen frame, with no gap or overlap at the edges.
- [ ] Cards: hover lifts, a pinch chooses, the flip reads well. Easy shows hints; Hard counts down and warns at 5 s.
- [ ] Aldric's REVEAL marks the losing card (icon, "Danger", red border). Rook's GUARD saves once. Mara's 50/50 is sometimes saved, sometimes not.
- [ ] A loss fades the screen to black under "Your story ends here". Results' buttons go where they say (Try again / Play again restart in place).
- [ ] Pause: the menu covers the console and the screen dims. Resume works; Restart and Exit need a second tap within 3 s.
- [ ] Take the headset off and put it back on during a story: the run pauses and resumes.
- [ ] Props: are all six visible? The outer rock and pine now stand just in front of the plane. Record whether content behind the plane shows on the headset (`probe_result … behind=<0|1>`); if it does, SP-04's and SP-05's depths can come back.
- [ ] The Phase 1 answers still open (SCALE, front, lit, hold).

## Phase 2 polish — mockup corners, achievements removed (2026-10-14)

### Human decisions (2026-10-13)
- **Corners follow the mockups.** Every text button is a pill, and so are the Text size and Language segments. The option cards take the mockups' 28 px corners instead of UI-10's 16 dp.
- **Achievements are descoped**, both in the app and on PICO's platform.

### Done
- **Corners:**
  - `ui/theme/AdventioShapes.Pill` (a 50% `RoundedCornerShape`) is now the one pill shape. `ActionButton` and `TwoTapButton` pass it to PICO's `Button` (6.1.9's `Button` takes a `shape`), and the chips and pips use it too.
  - Settings: `SegmentControl(cornerRadius = 40 dp)`, half the control's height.
  - Option cards: 44 dp corners (the mockups' 28 px at the console's × 1.6 scale).
  - The Back and Pause icon buttons, the REVEAL chip and the switches were already round.
- **Achievements removed:**
  - `:core`: `AchievementId`, `AchievementPolicy` and `AchievementConfig` are gone. `Progress` keeps runs, wins, losses and the won stories; companion wins, rescues and gamble saves only fed achievements, so they went too. `RunEffect.Rescue` is gone; the `rescue run scene kind result` EVT stays. Reset clears everything.
  - App: Results has no banners, the Title's stats line reads "Stories won n of 6" (6 = genres × 2 stories), and `achievement_unlocked` is no longer logged. The achievement strings, the trophy icon and the banner constants are deleted.
- **Tests:** 95 `:core` tests pass. The 5 AchievementPolicyTest cases and the 2 progress tests on rescue counts and companion wins are gone; the reset test now checks that the next win counts as first again.
- **Checks:** build, release compile, unit tests and lint are green (0 errors, 38 warnings). Design-style verifier: PASS.

### Emulator verification — docs/evidence/phase-2/polish/
| Step | Result | Files |
| --- | --- | --- |
| Title | Pill Play and Settings; the stats line reads "Stories won 0 of 6" | 01_title.png |
| Settings | Pill Text size and Language segments, pill Reset ("Clears stories and stats."), pill Done; the Sound effects caption no longer lists achievements | 02_settings.png |
| Setup steps | Pill "Choose Sir Aldric" and "Begin story" | 03_step_companion.png, 04_step_story.png |
| CHOOSE + REVEAL | 44 dp option cards; the Danger mark clears the corners | 05_choose_reveal.png |
| SAFE | The flipped "You press on" card and the pill Continue | 06_safe_continue.png |
| Pause | Pill Resume, Restart story and Exit story | 07_pause_menu.png |
| Results | Win: "You win: The Sunlit Grove" with pill Play again / Choose another story / Lobby, no banner. Loss: pill Try again / Change companion / Choose another story / Lobby, fade to black | 08_results_won.png, 09_results_lost.png |
| Back to Title | "Stories won 1 of 6" | 10_title_after.png |
| Logs | `story_completed id=fantasy-sunlit-grove first=true difficulty=NORMAL`, `run_won`, `run_restarted`, `run_lost`; no `achievement_unlocked` anywhere | polish.txt |
| Error scan | App session: 0 FATAL, 0 ANR, 0 StrictMode; no `am_anr` on this boot | 99_app_session.txt |

### PRD items now out of scope (achievements)
- FR-14 (the achievement policy), FR-27 (reporting to PICO), UI-16 (the banners) and §6.11 (the achievement table).
- The achievement parts of FR-13 (companionWins, rescues, gambleSaves), FR-23 (Reset "keeps achievements"), UI-01 (the stats line's second half) and DATA-03 (the `companionWins`, `rescues`, `gambleSaves`, `achievements` and `achievementsPending` fields).
- Later phases:
  - Phase 3: `achievementsPending` in Progress.
  - Phase 4: "every achievement can be earned", and the EVERY_PATH and FULL_PARTY tests and checks.
  - Phase 6: AchievementReportQueue, FR-27 reporting, `docs/store/achievements.md`, configuring achievements in the Developer Console, and the "earn First Win in PICO's achievements UI" device step.

### Findings
- **F12. Right after a cold boot the emulator's system services ANR.** About a minute after boot, `com.pico.spatial.resourceupdater`, `SpatialRuntimeService` (waited 20 s), `com.picovr.settings` and `systemui:decor` all ANR'd, with the CPU saturated (load average around 14). Adventio, launched during that storm, got a "failed to complete startup" ANR. PICO's system UI then kept its "isn't responding" dialog on screen after the app was stopped and relaunched, and several screenshots came back blank white. A clean emulator restart, waiting about 4 minutes for the load to drop, had none of it. Wait after a cold boot before launching or capturing (CLAUDE.md).

### Deviations
- **P2-D13. Option cards have 44 dp corners** (UI-10: 16 dp), following the mockups.

## Story drafts — the other five stories (2026-10-14)

### Human decision (2026-10-14)
- Draft the remaining stories before Phase 3.

### Done
- `docs/content/stories/`: `fantasy-glass-wyrm`, `scifi-red-dust`, `scifi-arcology-nine`, `action-night-express` and `action-avalanche-run`. Each has a top-level `"draft"` note, which the decoder ignores, like `genres.json` and `companions.json`. The human's validated files replace them unchanged.
- Sources:
  - Ids, titles, losing options and props: PRD §6.4.
  - Loglines: the Product PRD's pitches (section 8).
  - Shot-brief fields (`anchor`, `setting.video`, `scenes[].video`, `options[].video`, `epilogue.video`): word for word from the v1.4 shot list (Downloads/shotlist.csv). v1.5 only swapped the Drowned Library for the Sunlit Grove, so those rows are the validated briefs for these five stories, and clips made from that shot list fit the drafts. All 70 rows rebuild exactly with §6.5's brief template.
  - Red Dust Relay's scene 2 says "the uplink is down" (PRD v1.4 change log).
- Drafted by Claude:
  - Intros, situations, hints, option texts, outcomes and epilogue texts.
  - `setting.audio`, which is never played (clip audio is off), and the prop yaws.
  - Two names: Nine, Arcology Nine's AI; Avalanche Run's ranger is "she".
- Writing rules followed:
  - Each situation introduces all three choices.
  - Each scene follows from any choice in the scene before it, including after a rescue.
  - Each hint warns off the losing card without naming it.
- Tone:
  - Fantasy and Sci-Fi losses end in a fairy-tale or comic way, like the Sunlit Grove's: sealed in an ice cave, a figurine in the dragon's hoard, locked in by the tower's AI, stuck waist-deep in Mars dust.
  - Action losses stop at the moment of danger (the tunnel mouth, the broken bridge, the wall of snow), so the rescue line reads as the next beat.
  - Nothing is graphic.

### Checks — docs/evidence/phase-2/stories/
| Check | Result | File |
| --- | --- | --- |
| FR-21 with the app's code: a temporary `:core` test, deleted after the run, decoded the files with `ContentCodec` and ran `ContentValidator.story` and `PropPlanner.plan` | 6 stories, 0 errors, no duplicate ids. 84 story clip ids, 89 with the companions'. All 6 props of every story are placed; the outer fits are 0.81–1.00, as for the Sunlit Grove | validator.txt |
| PRD §6.4, lengths and shot briefs (a Python check) | Losing options and props as in §6.4. Every field is within its FR-21 limit. The 70 rebuilt briefs equal the v1.4 rows. The longest brief is 347 characters, the PRD's figure. No deny-list word appears, even in the player-facing text | check_stories.txt |

### In the app (2026-10-14)
The human asked to make the drafts playable now instead of in Phase 4. This pulls Phase 4 task 1 and part of task 4 forward.
- **Content:** the five files are copied unchanged into `app/src/main/assets/content/stories/`. `content_loaded` reports 6 stories, 0 skipped.
- **Stills:** `tools/gen_placeholder_stills.ps1` wrote 70 labeled `PH_` stills (the genre accent at 60%), so every beat has a picture. The story cards show each story's intro still.
- **Genres:** Sci-Fi and Action turn on by themselves, because a genre is enabled once it has stories.
- **Totals (task 4):** the genre counts ("n of 2 won") and the Title's "Stories won n of 6" now take their totals from the loaded content. `STORIES_PER_GENRE` is gone.
- **ClipCompletenessTest:** a `PENDING_STORIES` set lists the five stories, none of which has a clip yet. The test still fails as soon as any clip lands, so the lists stay accurate.
- **Checks:** build, `testDebugUnitTest` and `:core:test` pass (95 + 1 tests); `ContentValidatorTest.realFiles_pass` now covers all six stories. Lint: 0 errors, 38 warnings. No Compose code changed, so the design-style verifier wasn't rerun.

### Emulator verification (emulator-5554, 2026-10-14) — docs/evidence/phase-2/stories/
| Step | Result | Files |
| --- | --- | --- |
| Launch | `content_loaded genres=3 companions=3 stories=6 skipped=0`; `clips_indexed final=5 ph=0 missing=84` (the 84 ids show their stills) | stories_run.txt |
| Genre and story screens | All three genres are enabled, each "0 of 2 won". Sci-Fi lists Arcology Nine and Red Dust Relay; Action lists Avalanche Run and The Night Express | 01_genres.png, 02_scifi_stories.png, 03_action_stories.png |
| Red Dust Relay, Sir Aldric, Normal | REVEAL marks the beacon card; three safe picks; `run_won`, `story_completed first=true` | 04_red_dust_s1_reveal.png, 05_red_dust_won.png |
| Arcology Nine, Captain Mara Quill, Normal | Scene 2 with the mirrored light posts, the antenna masts, the console pillar and the crate; won | 06_arcology_s2.png |
| The Night Express, Rook Alvarez, Normal | Losing pick `s2-c` → `rescue kind=GUARD result=saved` with Rook's line; won | 07_night_express_rescue.png |
| Avalanche Run, Sir Aldric, Normal | Losing pick `s1-c` → `run_lost`; fade to black under "Your story ends here" | 08_avalanche_lost.png |
| The Glass Wyrm's Pass, Sir Aldric, Easy | `hint_shown` in all three scenes; won | 09_wyrm_s1_easy_hint.png |
| Afterwards | Title "Stories won 4 of 6"; genres Fantasy 1 of 2, Sci-Fi 2 of 2, Action 1 of 2 | 10_title_after.png, 11_genres_after.png |
| Props | Every run logs `props_placed count=6`; the outer pines and rocks are fitted at 0.81–0.93, as for the Sunlit Grove | stories_run.txt |
| Error scan | 0 FATAL, 0 ANR, 0 StrictMode in the app session; no `am_anr` or `am_crash` events on this boot. The only errors are 2 `BoostFramework` lines from the platform at process start, also in the earlier Phase 2 logs | 99_app_session.txt, 98_anr_crash_events.txt |
| Memory (debug build) | TOTAL PSS 340,316 KB right after the five stories and 346,124 KB two minutes later; 347,188 and 347,034 KB after two more runs, so nothing grows per run. A fresh launch (Title) is already at 328,234 KB, about 100 MB above Phase 1's Title baseline, on this emulator, which had been up for 8.5 hours. PERF-07 is measured in Phase 5 | 97_meminfo.txt |

### Findings
- **F13. A long DBG run needs per-story log dumps.**
  - The emulator's main log buffer is 2 MiB, and the system fills it within a few minutes. A single dump at the end of a 12-minute run only covered its last 5 minutes.
  - In that first pass, the second run was Avalanche Run with Sir Aldric, not Arcology Nine with Captain Mara Quill as the DBG commands asked. It was then won with the picks meant for Arcology Nine. Its log had already rotated out, so the cause is unknown.
  - DBG commands run in order, and only a tap can select a story the commands didn't name, so input in the emulator window is the likely cause. The run in this table dumped the log after every story and checked each `run_started` line; all five matched.

### Still Phase 4
- The clips: the human's 2K clips, or `tools/clips.py` placeholders once ffmpeg is allowed. Also the art (task 3), the DBG autoplay (task 5), the Chinese UI and content (tasks 6 and 7), and the v1.5 `docs/video/shotlist.csv`.

### Inputs needed
- The human's review of the five drafts (or the validated files), especially the tone of the Action losses.

### Human device checklist (PICO Space Pro) — the five new stories
- [ ] Play one Sci-Fi and one Action story end to end. Check that the longer situations (up to 260 characters) fit the console at 100% and 150% text size.
- [ ] Props: each story's six props stand clear of the screen and the console. In The Glass Wyrm's Pass, check whether the front rocks hide the short flank crystals as much as on the emulator.
- [ ] Story cards: the labeled intro stills are cropped to the card (the clip id is cut off). This is expected until the clips arrive.

## Content editor — tools/content_editor (2026-10-15)

### Human decisions (2026-10-15)
- Build a tool for updating content: stories, companions, and clip thumbnails and videos. Dreadpick's `tools/editor` is the reference.
- Stories and companions can be added and removed, not just edited.
- No portraits yet: the app has none until Phase 4 task 3.
- Shot briefs are editable, with the PRD §6.5 checks, and the tool regenerates `docs/video/shotlist.csv`.
- Fragmented MP4s get a warning only.

### Done
- **The tool** (`tools/content_editor`, see its README; commits `050b33a` and `13006bb`):
  - A Python 3.11 standard-library server on `127.0.0.1:8766`, with a vanilla-JS page that needs no npm or build.
  - **Stories, Companions and Clips tabs.** Every field has a live counter, and validation errors show on the field. Shot briefs come with a preview of the full brief.
  - **Media.** The browser makes the 640×360 thumbnail from a video's first frame, with no ffmpeg. A box parser checks each clip for fragmentation, codec, size and duration.
  - **Save.** It writes docs and the assets copy together. It asks first when something will be deleted or trashed, and a failed save is rolled back.
  - **Trash.** Replaced or deleted media go to `.content-editor/trash`; nothing is deleted outright.
  - **CLI.** `--check` and `--sync` work from the command line.
- **Generated files** (the first `--sync`):
  - `docs/video/shotlist.csv`: 89 rows, replacing the v1.5 file that never arrived. 75 rows are byte-identical to the studio's v1.4 file; the 14 new rows are the Sunlit Grove's. The PRD self-test passes (Grove `s1`, 338 characters) and the longest brief is 347.
  - `docs/video/pending-clips.txt`: the 84 clip ids without video.
- **Tests:**
  - **Fixtures.** Logic tests now read frozen copies of the 2026-10-14 content (`core/src/test/resources/fixtures/`, `Fixtures.kt`), so content edits can't break them. Those tests are RunDriver (RunEngineTest, GambleSeeds), ContentValidatorTest's broken-copy cases, and ContentCodecTest's details.
  - **Real files.** `realFiles_pass` stays on the real files.
  - **ClipCompletenessTest** takes its pending ids from `pending-clips.txt` (a new `pendingClips` system property in `core/build.gradle.kts`) and matches file names exactly, as Android does.
- **Repo settings:** `.gitattributes` keeps the content JSON and the pending list at LF and the shot list at CRLF. `.gitignore` covers `__pycache__/` and `.content-editor/`.

### Checks
| Check | Result |
| --- | --- |
| Editor tests | 76 pass (`python3.11 -I -B -m unittest discover -s tools/content_editor/tests -t tools/content_editor`) |
| `:core:test` | 96 pass (95 before, plus `fixtureFiles_decode`) |
| `--check` on the repo | 8 of 8 files round-trip byte for byte; docs = assets; 0 validation errors; derived files up to date; 89 clips, 84 pending; fragmented-MP4 warnings for the Grove's `intro.mp4` and `s1.mp4` |
| Browser walkthrough (a scratch copy, `--root`) | Editing with live errors; Save; Duplicate (14 stills drawn by the real script); Rook to REVEAL (his rescue still removed, row and pending id gone); upload and apply (thumbnail from frame 0, `PH_` still removed, pending updated); Remove (trash, still redrawn); stale-file refusal (409); delete story (folder to trash) |
| Security probe (curl) | 403 for no or wrong token, foreign Host, cross-origin POST and media without a token; 404 for path traversal; 206 for ranges (capped at 2 MiB); 416 out of range; CSP, X-Frame-Options, nosniff and no-store set |

### Findings
- **F14. Windows path length.** Trash batches first kept the full repo path. On the long scratch-copy path, Windows refused the move (WinError 206, over 260 characters). Trash now keeps paths relative to the video folder with short batch names, and a failed move leaves no empty folders.
- **F15. The emulator's `--watch` exited.** After about 8 hours it stopped with "Timed out while waiting for the file lock: emulator-storage-layout.lock". The emulator itself stayed up and online. Restart the watch when needed.

### Not done
- **Emulator check of a real edit.** The plan's last check is to make an edit and upload a clip through the tool in the real repo, check them in the app, then revert. The permission system blocked editing the real content files, so this needs the human's OK.
  - A first attempt (before the block) made those edits, and `:app:assembleDebug :core:test` passed on them. They were reverted before installing; the test clip sits in `.content-editor/trash/test-revert`.

### On the local network (2026-10-16)
- **Human decision:** the editor should be usable from another computer on the home network, with **no access key**.
- **Done:** `serve.py --lan` listens on every interface and answers this computer's network addresses and name, besides `127.0.0.1` and `localhost`. The per-run token, the Origin check and the stale-file check stay. It prints the addresses, default route first. `.claude/launch.json` gains `content-editor-lan`, and the README covers the Windows setup.
- **Checks:** 81 editor tests pass (5 new). The `--lan` handler was also run through loopback, since a real network bind makes Windows show its firewall prompt, which is the human's to answer. It served the page for `192.168.86.24` and `DESKTOP-5TJUTC6`, refused other Hosts and Origins (403), and still required the token for the API. The built-in browser loaded the stories through it.
- **The human's steps:**
  1. Set the Wi-Fi's network profile to Private. It is Public now, so the firewall blocks other computers.
  2. Allow Python on private networks at the first `--lan` start.
  3. Open the printed address on the other computer.

### Phase 3 notes
- `storiesWon` (TheaterViewModel) counts `progress.completed`. Once progress persists, it must ignore stories that no longer exist, since the editor can delete stories. Done in Phase 3 (`Progress.wonCount`).
- Saved snapshots whose story or companion is gone are discarded (FR-22). Done in Phase 3 (`SnapshotPolicy`).

### Inputs needed
- An OK for the real-repo edit check on the emulator, or run it yourself: an edit and a clip upload in the editor, `gradlew :app:assembleDebug`, install, play.

## Clip remux — the fragmented Sunlit Grove clips (2026-10-15)

### Human decisions (2026-10-15)
- Reformat the clips that can't be played: the fragmented `intro.mp4` and `s1.mp4` (F1).
- Install ffmpeg for it: Gyan.FFmpeg 9.0.2 with winget, user scope, GPL-3.0, a 258 MB download from github.com/GyanD/codexffmpeg.

### Done
- **Remux.** `ffmpeg -i in.mp4 -map 0 -c copy -movflags +faststart out.mp4` turned both files into regular MP4s with the index at the front.
  - It is lossless: the SHA-256 of every video and audio packet is identical before and after.
  - Unchanged: H.264 Main@4.0, 1920×1080, 30 fps, 360 and 480 video packets, 12.03 s and 16.02 s.
  - The files shrank slightly (17.46 → 17.37 MB and 11.91 → 11.80 MB) because the fragment headers are gone.
- **Thumbnails.** `intro.jpg` and `s1.jpg` were made again, from each clip's first frame (640×360, JPEG quality 85, PRD §6.5).
  - The Phase 1 thumbnails had been made from the supplied stills, because ffmpeg wasn't available. Those stills are framed differently from the videos' first frames, so once the first frame is detected the 150 ms crossfade would jump.
  - The Sunlit Grove's story card uses `intro.jpg`, so it now shows the intro's first frame.
- **Backups.** The originals are in `.content-editor/trash/261015-175212-remux-originals/` (gitignored) and in git LFS history.

### Checks — docs/evidence/phase-2/remux/
| Check | Result | File |
| --- | --- | --- |
| Content editor `--check` | Passes; no fragmented-MP4 warnings left | — |
| Build and `:core:test` | Pass; the clip ids are unchanged, so `pending-clips.txt` is too | — |
| Emulator, Sunlit Grove with Sir Aldric on Normal | `clip_first_frame clip=fantasy-sunlit-grove/intro ms=935` and `…/s1 ms=658` (never logged before); both loop; `dump_state` shows `s1` playing at 4.9 s, where it used to stay at 0. The screenshots show the videos playing, not their thumbnails | remux_run.txt, 01_intro_playing.png, 02_s1_playing.png |

### Findings
- **F16. Two other thumbnails don't match their clip's first frame:** `s1-a.jpg` (sunbeam bridge) and `s1-c.jpg` (shallow ford). Like the old intro and s1 thumbnails, they were made from the stills, which are framed differently. Those clips already detect their first frame, so the screen jumps when their video starts. `s1-b.jpg` matches. Making them from frame 0 would fix it.
  - **Resolved on 2026-10-15** (the human's decision): both were made again from frame 0 (ffmpeg, 640×360, JPEG quality 85 with the stills script's encoder). The clips are unchanged. The originals are in `.content-editor/trash/261015-f16-thumbnail-originals/`. `03_f16_thumbnails.png` shows the old thumbnail, frame 0 and the new thumbnail for each. `--check` and `:core:test` pass.


## Phase 3 — Progress, settings & resume (2026-10-15 → 2026-10-16)

### Human decisions (2026-10-15)
- **Text size and Reduce motion apply now** (UI-15 and D-23, moved up from Phase 5). Phase 5 keeps the Chinese re-check.
- **Achievements stay descoped:** no achievement fields in the saved files.
- Before Phase 3: commit the polish re-crop as it was (510ee25), and make `s1-a.jpg` and `s1-c.jpg` from frame 0 (F16, 1eb55f0).

### Done (e4a1704, 24e526b, 922c47c)
- **`:core`** (pure Kotlin):
  - **Progress.** It keeps the last picks (DATA-03 `last`). `LastPicks.toSelection` turns them into the lobby's defaults, dropping a deleted companion or a genre without stories. Reset clears them too, and `Progress.wonCount` counts only stories that still exist.
  - **Codecs.** `ProgressCodec` and `SnapshotCodec` read and write `progress.json` and `run.json` (version 1). Unknown fields are ignored, so the PRD's achievement fields still load. A file that doesn't decode or has impossible values comes back as `Decoded.Corrupt`.
  - **Snapshot.** `RunSnapshot` has the FR-22 fields without `earned`; `rngDraws` counts only FR-05 step-2 draws. `SnapshotPolicy` discards a saved run that is older than 24 h (`RESUME_MAX_AGE_MS`), whose story or companion is gone, or whose values don't fit the rules (at most two step-2 draws per earlier scene).
  - **Engine.** It records how each scene began (`SceneStart`: charges, revealed scenes, step-2 draws).
    - Every phase change from PRESENT(0) on emits `SaveSnapshot`.
    - WON, LOST and Exit story emit `DeleteSnapshot`; a closed window keeps the snapshot.
    - `RunEngine.restore` starts the run again at PRESENT(k). The orders come from the seed and the RNG replays the scene's draws.
  - **Settings.** `Settings` and `SettingsConfig.TEXT_SCALES` hold the three saved settings.
- **App:**
  - **Stores.** `AtomicTextFile` writes a `.tmp` file, syncs it and renames it. `StoreQueue` gives each store one IO queue that loads first and then applies changes in order. On top of those: `FileProgressStore`, `FileSnapshotStore` and `PrefsSettingsStore` (`adventio_prefs`: `sfx`, `text_scale`, `reduce_motion`). `InMemoryProgressStore` is gone.
  - **Repositories.** `ProgressRepository` (rewritten), `SnapshotRepository` and `SettingsRepository`. They log `progress_loaded`, `progress_saved`, `snapshot_loaded`, `snapshot_saved`, `snapshot_cleared reason`, `settings_loaded` and `store_failed`. `AppContainer` starts them before the content.
  - **Runs.** `StoryDirector.restore` exists, and the two snapshot effects reach the snapshot store.
  - **`TheaterViewModel`:**
    - Play waits for progress and the saved run to load.
    - It applies the lobby defaults (`lobby_defaults`) and saves every pick.
    - It offers Resume through `SnapshotPolicy`, deleting a saved run that fails with its reason, and restores it with `restoreRun`.
    - A new run (Begin, Restart, Play again, Try again) replaces the saved one (`new_run`).
    - Reset also clears the saved run and the lobby's picks.
    - The settings changes are saved.
  - **Title.** Resume sits between Play and Settings: a two-line pill, "Resume" over "{story} · Scene {n}" (`resume_subtitle`). The Reset caption says it clears the saved story.
  - **Text size.** `AdventioType.reading(style)` scales:
    - the narration with Easy's hint and the rescue or fail line;
    - option text;
    - lobby body text: difficulty blurbs and rules, companion texts, taglines, loglines and the Settings rows.

    Titles, labels, buttons, chips and the console's header stay fixed. Layout at larger sizes:
    - The narration and its rescue or fail line scroll together in the room the hint and the cards leave, and fade out at their foot while more text follows (`NARRATION_FADE_DP`, `AdventioArt.FadeMask`).
    - The option cards fit their text: a minimum of 200 dp ÷ the text scale, the tallest height shared, and no ellipsis.
    - Loglines aren't cut, and the companion backstory scrolls.
  - **Reduce motion.** `LocalReduceMotion`: the option cards crossfade over the flip's 900 ms instead of turning, and the thumbnail and title-chip fades are instant.
  - **Debug commands:** `restore`, `kill_now` (in the receiver), `text_scale`, `reduce_motion` and `sfx`, plus a fuller `dump_state`.
- **Tests:**
  - 123 `:core` tests (96 before). New: RunEngineRestoreTest 8, ProgressCodecTest 5, SnapshotCodecTest 4, SnapshotPolicyTest 4, SettingsTest 2, and 4 new ProgressReducerTest cases.
  - 8 app JVM tests: FileProgressStoreTest 4, FileSnapshotStoreTest 3, and the template test.
- **Checks:** build, unit tests and lint (0 errors, 38 warnings) are green, and the design-style verifier passes.

### Emulator verification (emulator-5554, 2026-10-15/16) — docs/evidence/phase-3/
| Step | Result | Files |
| --- | --- | --- |
| 01 Persist | **Fresh start:** `progress_loaded runs=0 … corrupt=false`, `lobby_defaults` empty.<br>**Win** (Sunlit Grove, Aldric, Normal, by DBG): `run_won`, `snapshot_cleared reason=won`, `story_completed first=true`, `progress_saved runs=1 completed=1`.<br>**After a stop and relaunch:** `progress_loaded runs=1 wins=1 completed=1 corrupt=false` and `lobby_defaults difficulty=NORMAL companion=aldric genre=FANTASY`; the Title reads "Stories won 1 of 6" with no Resume; "Won on Normal" on the story card; the Story step's subtitle "Normal · Sir Aldric · Fantasy" | 01_persist.txt, 01_title.png, 01_badge.png |
| 02 Resume | **Aldric, seed 4242:** played to CHOOSE(1) (`options_shown scene=1 order=s2-b,s2-c,s2-a`, `snapshot_saved scene=1`), then `kill_now` (no process; `run.json` holds scene 1).<br>**Relaunch:** `snapshot_loaded scene=1`; the Title offers "Resume · The Sunlit Grove · Scene 2".<br>**DBG `restore`:** `snapshot_cleared reason=resumed`, `snapshot_restored scene=1` and the same order. The win then gave `snapshot_cleared reason=won`.<br>**Mara, seed 1:** s2-c → `rescue kind=GAMBLE result=saved`; `kill_now` in RESCUE(1); after the restore the same pick rolled `result=saved` again. Exit story gave `snapshot_cleared reason=exit` | 02_resume.txt, 02_resume_title.png, 02_resume.png |
| 03 Corrupt files | **Setup:** with the app stopped, `progress.json` = `{broken` and `run.json` = `not-json` through `run-as`.<br>**Relaunch:** `progress_loaded … corrupt=true` (detail and the `progress.json.corrupt-<ms>` name logged) and `snapshot_cleared reason=corrupt`; `run.json` is deleted, the broken text is kept aside, and the process is alive | 03_corrupt.txt |
| 04 Settings | DBG `text_scale 1.5`, `reduce_motion on`, `sfx off` → three `settings_changed`; `adventio_prefs.xml` holds them; after a relaunch, `settings_loaded sfx=false text_scale=1.50 reduce_motion=true` | 04_settings.txt |
| 05 Text size | **At 150%:** the Title, Difficulty, Companion, Genre, Story and Settings screens, CHOOSE on Easy with the hint, RESCUE, SAFE and Results.<br>**At 125%:** CHOOSE with the hint and Companion.<br>Nothing is clipped. The emulator's view moved closer partway through, so `05_text150_safe`, `_results` and both 125% shots are cropped from the full frame | 05_text150_*.png, 05_text125_*.png |
| 06 Reduce motion | The same flip recorded with it off and on. Mid-flip frames: the card turns edge-on, then a perspective back face; with it on, the front and back faces overlap on a flat card | 06_reduce_motion.txt, 06_flip_rotate.png, 06_flip_crossfade.png |
| 07 Reset | A saved run (`kill_now`, relaunch, Resume offered), then DBG `reset_progress` → `snapshot_cleared reason=reset`, `progress_saved runs=0`; the selection and last picks are empty and the settings unchanged. After a relaunch: `progress_loaded runs=0 wins=0 completed=0`, no snapshot, empty `lobby_defaults`, "Stories won 0 of 6". The two-tap arm stays a hand check (K12) | 07_reset.txt, 07_reset_title.png |
| 08 Perf | `app_started` → `progress_loaded`: 232–547 ms over 11 cold launches (median 267), of which the read and decode are 6–306 ms. Saves on the IO queue: `progress_saved` median 11 ms, `snapshot_saved` median 9 ms (max 106 and 102). See F17 | 08_perf.txt |
| 99 Errors | Every segment, dumped from all buffers: 0 StrictMode, 0 FATAL, 0 ANR, nothing in the crash buffer. TOTAL PSS 227,997 KB on the Title after the runs (Phase 1: 226,223) | 99_errors.txt |

### Deviations
- **P3-D1. One window** (P2-D1). Resume restores the run in the same window, so there is no Bundle `resume=true` and no "Nothing is playing." (PRD Phase 3 task 4). One view model holds the settings, so there is no SettingsViewModel or LobbyViewModel.
- **P3-D2. No achievement data.** `progress.json` has no `achievements`, `achievementsPending`, `companionWins`, `rescues` or `gambleSaves`, and `run.json` has no `earned`. `progress_loaded` has no `achievements` field. A file with those fields still loads.
- **P3-D3. No Video volume and no DBG `volume`** (P2-D5).
- **P3-D4. Snapshots keep the scene-start values.** All snapshots within scene k hold its starting charges, revealed scenes and draws, so a restore replays the scene exactly. A kill in the epilogue restores at scene 3.
- **P3-D5. One saved run.** Begin story, Restart, Play again and Try again delete the saved run (`new_run`). Resume deletes it (`resumed`), and the restored run saves itself again at once.
- **P3-D6. Resume wording follows the mockup:** "Resume" over "{story} · Scene {n}" (UI-01: "Resume: {story} — Scene {n} of 3").
- **P3-D7. UI-15 and D-23 are moved up from Phase 5** (the human's decision), with DBG `text_scale` and `reduce_motion`.
  - Text size scales reading text only, not titles, labels or buttons.
  - The option cards' 200 dp (UI-10) is a minimum at 100% and is divided by the text scale above it.
  - Reduce motion makes the flips crossfade and the thumbnail and title-chip fades instant; the loss fade stays.
- **P3-D8. Debug-only additions:**
  - DBG `restore` (the Title's Resume) and `sfx`.
  - Events: `lobby_defaults`, `settings_loaded`, `snapshot_loaded`, `store_failed`, and a `ms` field on `progress_loaded`, `progress_saved` and `snapshot_saved`.
- **P3-D9. Language isn't saved yet.** It stays in memory until Phase 4 keeps it in the per-app locale (FR-25).
- **P3-D10. A snapshot that is impossible for the rules is discarded** (`invalid`). That covers too many charges, a revealed scene that isn't earlier, or more than two step-2 draws per earlier scene, which also bounds the replay.

### Findings
- **F17. `progress_loaded` comes 232–547 ms after `app_started` on the emulator** (median 267; the PRD gate is ≤ 100 ms on the headset).
  - About 230 ms passes before the load starts, even with no file to read (the 04 launch: 232 ms total, 6 ms load). That time goes to app start and the first coroutine dispatch in a debug build.
  - The first JSON decode adds 70–300 ms.
  - The stores already start before the content. A release build on the headset is likely faster; measure it there (human checklist). If it misses, the next step is to start the load on a plain thread in `AdventioApp.onCreate`.
- **F18. The emulator's view moves between launches.** After this session's emulator restart, the window sat lower and further back; later it came closer. Evidence crops were adjusted per capture, and the raw frames are full 2160×2158.
- **F19. A closed window keeps the run, but `input tap` can't close the window**, so that path (SP-07) is covered by the engine test and the human checklist.

### Human device checklist (PICO Space Pro) — Phase 3
- [ ] Win a story, then restart the headset. The "Won on" badge, "Stories won n of 6", the settings and the last difficulty, companion and genre are still there.
- [ ] Force-stop the app from the system mid-scene, then reopen it. The Title offers Resume with the story and scene, and Resume returns to the start of that scene with the same companion, difficulty and card order.
- [ ] Close the window with its system control mid-scene, then reopen the app. Resume is offered.
- [ ] Settings → Text size 150%: every screen and the story console are readable and nothing is cut off. On Easy, the hint stays visible and long narration scrolls with a fade at its foot.
- [ ] Settings → Reduce motion: the cards crossfade instead of flipping.
- [ ] Reset progress needs two taps and clears the badges, the stats, the last picks and the saved story. The settings stay.
- [ ] Note how long after `app_started` `progress_loaded` comes in `pico-cli log -t Adventio` on a cold start (F17; the gate is 100 ms).

## Phase 4 — All content, clip check, art & autoplay; English only (2026-10-16)

### Human decisions (2026-10-16)
- **English only for now.** The Chinese UI and content (PRD tasks 6–9: the glossary, `values-zh-rCN`, the zh-Hans overlays, Language through the per-app locale, the CJK check) are done in one pass once all the stories are final. Settings keeps its Language control as it is.
- **Keep the labeled stills.** No `PH_` placeholder videos; the 84 clips without video keep their stills until the final clips arrive (P2-D3). `tools/clips.py` gets only its `check` report.
- **Build the art loader now.**

### Done (b2128c5, 65ef28b, 1a64e60, 6abba80)
- **Earlier (2026-10-14):** task 1 (all six stories in the app) and task 4 (all genres enabled, story cards per genre, totals from the content).
- **Art loader** (task 3, §6.10, D-21, UI-13):
  - `data/art/ArtSource.kt`: `ArtIndex` lists `art/companions/` and `art/genres/` once, on IO, and counts only exact-case `<id>.png` names (Android's asset names are case-sensitive). `BundledArtSource` exposes `ready` and logs `art_missing kind id` once per id in debug builds.
  - `BitmapCache` decodes off Main at the drawn size (`ArtSampling.inSampleSize`, the largest power of two that still covers the box) and keeps 24 bitmaps (`ArtConfig.CACHE_ENTRIES`). `AssetImage` (BoxWithConstraints) draws through it, with a fallback while loading or when the file is missing or unreadable. The story-card thumbnails use the same path.
  - The art reaches the companion tiles and detail portrait, the console's header and entrance avatars (round crop) and the genre cards through `SetupCatalog.companionArt`, `GenreUi.art` and `StoryHeader.companionArt`; the composables stay stateless. Without art the placeholders look as before.
- **DBG autoplay** (task 5):
  - `core/run/Autoplay.kt` (pure): in CHOOSE, the first safe card in the shown order (`safe`) or the losing one (`losing`), `AUTOPLAY_CHOOSE_DELAY_MS` (1 s) after the cards enable; in INTRO, COMPANION, SAFE, RESCUE and EPILOGUE, Continue at its unlock time; nothing while paused or finished.
  - `StoryDirector.autoplay(mode)` plans the next move after every applied step and runs it through the same actions as the buttons, so the logs are the usual ones. DBG `autoplay safe|losing|off` (current run only) logs `autoplay run mode`.
  - The emulator pass found a scheduling bug, fixed before the evidence (F20).
- **Clip check** (task 2 without placeholders): `tools/clips.py` (stdlib).
  - `shotlist` is the editor's `shotlist.py`. `check [--story ID ...] [--companions] [--all] [--report PATH] [--require-final] [--strict]` reads the clips through the editor's own modules (shot-list rows, media inventory, MP4 box reader, JPEG reader) and prints one row per clip: state, video, codec and profile, frame size, fps, length against the shot list, overall Mbps, notes (fragmented, index at the end, audio) and the thumbnail with its size. Then the problems and the totals.
  - It exits 1 on missing media, a video without a thumbnail, an unreadable (LFS pointer, no moov), fragmented or non-H.264 video, a thumbnail that isn't a complete 640×360 JPEG, and wrong letter case. Stills pass unless `--require-final`. Lengths, bitrates and the 150 MB total are warnings unless `--strict` (see P4-D3).
  - `VIDEO_BUDGET_BYTES` and `MAX_CLIP_MBPS` live in the editor's `config.py`.
- **Clips today:** 89 in the shot list: **5 final** (Sunlit Grove intro, s1, s1-a, s1-b, s1-c), **84 labeled stills**, 0 `PH_` videos, 0 missing. `assets/video/` holds 54.0 MB.
- **Tests:**
  - 133 `:core` tests (123 before): AutoplayTest 8 (safe runs win and losing runs lose for every companion and difficulty with no early Continue, the planned times, pause, and the phases that move by themselves) and PropPlannerAllStoriesTest 2 (every real story's props are placed, stay inside the window, keep at least 0.6 of their size, and stand in front of the plane with the shipped answers).
  - 14 app JVM tests (8 before): ArtIndexTest 3, ArtSamplingTest 3.
  - 92 editor tests (81 before): `test_clips_cli.py` 11.
- **Checks:** build, unit tests and lint (0 errors, 38 warnings) are green; the design-style verifier passes; `serve.py --check` passes; `tools/clips.py shotlist --self-test` is ok.

### Emulator verification (emulator-5554, 2026-10-16) — docs/evidence/phase-4/
| Step | Result | Files |
| --- | --- | --- |
| 01 Content | Three cold launches after an emulator restart: `content_loaded genres=3 companions=3 stories=6 skipped=0` in 290, 404 and 427 ms (F21); `clips_indexed final=5 ph=0 missing=84`; `progress_loaded` in 34–187 ms; `art_missing` once for each of the 3 genres and 3 companions | 01_content.txt |
| 02 All stories | DBG `reset_progress`, then Rook on Normal through all six stories. Each went to CHOOSE(0) by DBG `continue` for the screenshot, then `autoplay safe` played the rest, and `results lobby` closed it.<br>`run_won` ×6, `props_placed count=6 front_allowed=true behind_allowed=false` ×6, `story_completed first=true` ×6, then `progress_saved runs=6 completed=6`, and no `run_ignored`. The Title reads "Stories won 6 of 6". The 51 `clip_missing` lines are the stills (P4-D2) | 02_all_stories.txt, 02_<story>.png ×6, 02_title_6_of_6.png, 02_title_6_of_6_stat.png |
| 03 Loss | Aldric on Normal, `autoplay losing` from INTRO: autoplay pressed Continue in INTRO and COMPANION, picked s1-b (`losing=true`), and DANGER ended in `run_lost scene=0` (REVEAL can't rescue) with `snapshot_cleared reason=lost` | 03_loss.txt, 03_loss.png |
| 03 Pause | Rook, Red Dust, `autoplay safe`; DBG `pause` landed 0.25 s into CHOOSE(2). Nothing moved during the 22 s pause; 0.77 s after `resume`, the pick came (the rest of its 1 s delay) and the run was won | 03_pause.txt |
| 04 Art | **Without art:** `art_missing` once per id, and the placeholders look as before.<br>**With a temporary 1024 px Aldric portrait and a 600 px Fantasy PNG** (generated, deleted afterwards, never committed): the art shows in the companion tile and detail, the genre card, and the console's header and entrance avatars; `art_missing` only for the other four ids | 04_art.txt, 04_art_companion.png, 04_art_genre.png, 04_art_console.png |
| Clips | `tools/clips.py check --all` exits 0: 5 final and 84 stills. 10 warnings: the five finals' lengths (9.0–16.0 s against their 4–8 s targets) and bitrates (5.9–10.2 Mbps against 2.2). `assets/video/` holds 54.0 MB of the 150 MB budget | clips_check.txt |
| 99 Errors | 01–03 dumped per segment from all buffers: 0 StrictMode, FATAL, ANR or crash lines. One process ran all eight stories; TOTAL PSS 259,241 KB on the Title afterwards (Phase 2, after one story: 257,024) | 99_errors.txt |

### Deviations
- **P4-D1. English only** (the human's decision). PRD tasks 6–9 wait until all the stories are final. The Language control stays in Settings without effect (P3-D9), and there is no `locales_config.xml`, `AppLocales`, DBG `locale`, glossary or overlay yet.
- **P4-D2. Stills instead of `PH_` videos** (the human's decision). `clips_indexed … missing=84`, and debug logs show `clip_missing` for those clips. `ClipCompletenessTest` keeps checking the pending list instead of "all 89 resolve to a video".
- **P4-D3. The clip check runs on the editor's MP4 reader, not ffprobe.** There's no pixel format, audio codec, sample rate or loudness check (clip audio is never played), and the bitrate is the file's overall rate. Lengths, bitrates and the PERF-08 total are warnings unless `--strict`: the final clips are 2K and their lengths are the studio's (2026-10-13), and all five current finals differ from the shot list (F23). There are no `placeholders` or `probe` subcommands.
- **P4-D4. Achievements stay descoped.** "Stories won 6 of 6" stands in for `EVERY_PATH`, and the PRD's FULL_PARTY step (03_full_party) is dropped, so the loss is evidence step 03 and the art step 04.
- **P4-D5. One window** (P2-D1): no Now Playing art. Story cards keep the intro thumbnail.
- **P4-D6. Autoplay waits 1 s before each pick** so screenshots can catch the cards, has an `off` mode, and applies to the current run only.
- **P4-D7. File names:** `ArtSource` and `BundledArtSource` share `data/art/ArtSource.kt`, and the PRD's `ui/common/ArtImage.kt` is `AssetImage.kt`, which story-card thumbnails already used.

### Findings
- **F20. A due job could escape cancellation (fixed).**
  - On `Main.immediate`, a job whose delay is already 0 runs inside `launch`. The step it applies can store its successor in `autoplayJob` (or `tickJob`), and the outer `job = launch {…}` then overwrote it with the finished job.
  - The successor kept running where nothing could cancel it. In the first emulator pass this sent a second Continue right after WON (`run_ignored action=continue phase=WON`); a pause wouldn't have held it either.
  - The tick scheduling had the same pattern, reachable when a deadline is already due.
  - `StoryDirector.runAt` now hands the job over before it starts (`CoroutineStart.LAZY`, 6abba80). The evidence is from the fixed build: no `run_ignored` in any autoplayed run.
- **F21. `content_loaded` took 290, 404 and 427 ms on three cold launches** right after an emulator restart (PRD gate ≤ 300 ms). Earlier launches today gave 211–272 ms. It's a debug build on an x86 emulator; measure a release build on the headset (checklist).
- **F22. With front=0 and behind=0 no prop would show.** Without front placement every slot moves behind the window plane, and `behindAllowed` isn't consulted. The shipped answers (front=1, behind=0) are fine. If the headset answers both 0, the props need another plan (or none); decide then.
- **F23. At the current finals' rate, the clips would be 3–6× over PERF-08.**
  - The five finals average 7.6 Mbps and run 1.8× their shot-list lengths (55 s for 30 s of targets).
  - At 7.6 Mbps the shot list's 518 s alone is about 494 MB; at their current lengths, nearer 900 MB. PERF-08 allows 150 MB for all clips (2.2 Mbps over 518 s is about 142 MB).
  - This is the human's call before Phase 6 (R-13, OQ-04): shorter clips, a lower bitrate, or a larger budget.

### Human device checklist (PICO Space Pro) — Phase 4
- [ ] When final clips or art arrive, add them: clips through the content editor, art as `assets/art/companions/<id>.png` and `assets/art/genres/<GENRE>.png`. Then ask Claude Code to re-run `tools/clips.py check --all`.
- [ ] Play one Sci-Fi and one Action story end to end; note typos and tone problems here.
- [ ] Each genre's props suit it and stand around the screen like the mockup.
- [ ] Note `content_loaded ms` on a cold start (`pico-cli log -t Adventio`; the gate is 300 ms, F21).
- [ ] Decide the clip budget (F23) before Phase 6.
- [ ] Tell Claude Code when all the stories are final, so the Chinese translations (PRD tasks 6–9) can start.

## Content editor: art and props (2026-10-16)

### Human decisions (2026-10-16)
- **Upload companion portraits and prop GLBs from the editor**, and genre images too.
- **New props can be added**, not only finals for the 10 placeholder props.
- **A GLB that isn't 1.0 unit tall with a bottom-center pivot is fitted on upload**, not refused.
- **An interactive 3D viewer:** three.js 0.170.0 vendored into the editor (download approved).

### Done
- **Art tab** (§6.10):
  - A card per companion portrait (`art/companions/<id>.png`, up to 1024 px) and genre image (`art/genres/<GENRE>.png`, up to 600 px).
  - Any image is cropped to the middle square, shrunk (never enlarged) and saved as PNG in the browser. The server checks it's a complete, square PNG within the size.
  - Remove; misnamed and stray files are listed with Move to trash.
  - The companion editor shows the portrait with a Portrait button. Deleting a companion moves its portrait to the trash on Save.
- **Props tab** (§6.6, FR-24):
  - **The catalog and its models:** which file the app uses (final, placeholder or none), the measurements, and every placement's fit with the shipped probe answers. Each story's triangle total is shown against the PRD's 60k.
  - **Upload or drop a `.glb`.** `glbprobe.py` (stdlib) reads it:
    - against the PICO 6.1 loader's rules (supported extensions, no points or lines, no separate files);
    - triangles and texture sizes;
    - bounds through the node hierarchy, from the vertices or, for Draco and meshopt files, from the accessors' bounds.
  - **Fitting:** a model that isn't 1.0 tall with its pivot at the bottom center gets one `adventio_normalize` root node. Facing 90°/180°/270° adds the turn the same way. Meshes, textures and the binary chunk stay byte for byte.
  - **Apply** writes `props/<id>.glb` and the measured `halfWidthFrac` (rounded up). There's also **Set height**, **Back to placeholder** (the placeholder table's width returns) and **+ New prop** (no placeholder). **Delete prop** is refused while a story uses it.
  - Changes apply at once, and the stories' prop pickers list new props without a reload.
- **3D view:** `viewer.js` on three.js (orbit, a room environment, Draco, meshopt and KTX2 decoders). It shows the 1.0-unit line, the pivot, the half-width ring and an arrow toward the viewer at yaw 0.
- **Server and safety:**
  - routes `/api/props…`, `/api/art…`, and whole-file `/asset/` and `/staged/` (token-checked);
  - the Content-Security-Policy allows the inline import map by its hash, plus `'wasm-unsafe-eval'` and `blob:` workers for the decoders;
  - `--check` adds the prop and art checks;
  - the Save fingerprint leaves out `catalog.json`, so a prop change doesn't block a pending text Save;
  - `kotlin_facts` reads the slot offsets, the window size, the fit margins and the shipped probe answers from the Kotlin sources.
- **App and core:**
  - `PropAsset.ph` is optional; `PropRenderer` logs `prop_missing` and skips a prop with neither file.
  - **`PropRenderer` places real models correctly now** (F24):
    - each placement is a recursive clone (`Entity.CloneOptions(recursive = true)`) under a new holder entity;
    - the holder carries the placement's transform and the fade, so the model's own root transform stays.
    - `prop_loaded` (the loaded root, its children and size) and `prop_bounds` (where each placed prop stands) show this in the log.
  - `PropFilesTest` (real assets): every catalog entry has a model, and every model has an entry.
  - `ContentCodecTest`: the real catalog is checked for validity only, the frozen one for its 10 placeholders, and an entry without `ph` decodes.
  - `PropPlannerTest` uses the frozen catalog. It read pine_tree's placeholder width from the real one, which the first final model would have broken; the Gradle run with the test assets caught it (F25).
- **Other tools:** `gen_placeholder_props.py --catalog` merges into the catalog instead of overwriting it. `.gitattributes` puts art PNGs in Git LFS and keeps the vendored files byte for byte.
- **Tests:** 131 editor tests (92 before): `test_glbprobe.py` 19, `test_props.py` 12, `test_art.py` 8, and the CSP check in `test_server.py`. 137 `:core` tests (133 before): PropFilesTest 2 and ContentCodecTest 2 more.
- **Fixed during the browser check:**
  - a stray "null" under the 3D view;
  - the upload finishing before the 3D view started, leaving the model out of the preview;
  - confirm dialogs that didn't settle while the window wasn't drawing (`dialog()` now settles on the click);
  - trash paths over Windows' 260 characters (art and models now keep paths under `app/src/main/assets`);
  - a Windows connection reset when the gate refused a POST, which made `test_gate` flaky.

### Checks — docs/evidence/editor-art-props/
| Step | Result | Files |
| --- | --- | --- |
| Editor tests | 131 pass. `serve.py --check` passes on the repo. `gen_placeholder_props.py --catalog` rewrites the current catalog byte for byte, and `--self-test` passes | — |
| Browser (built-in, on a scratch copy of the repo) | **Art:** a 1600×1200 image was cropped to the middle square and shrunk to 1024 px, with the round avatar preview; a 900 px genre image shrank to 600 px; Remove; Move to trash; the companion editor's portrait and Portrait button.<br>**Props:** the 3D view; a pine exported 2.5× tall and off-center was fitted to 1.0 unit with its pivot at the bottom center, turned 90° and applied (catalog 760 dp, 0.3); a new prop `stone_arch` from an off-center barrier, then shown in a story's prop picker, refused deletion while an unsaved story used it, then deleted; Back to placeholder; Move to trash. The scratch catalog ended byte-identical | 01_art_tab.jpg, 02_props_upload_fitted.jpg, 03_props_new_prop.jpg |
| App (emulator-5554, debug) | **Test assets written through the editor's operations, never committed:** Aldric's portrait, and `pine_tree.glb`, the light-post placeholder exported 3× too tall and off-center, fitted and turned 90°.<br>**Portrait:** no `art_missing` for Aldric; it shows on the tile, the detail and the console avatar.<br>**Model:** the first build placed three empty props (F24); after the fix the posts stand where the pines were, 0.608 m tall (760 dp) on the floor line. The placeholder props' bounds are unchanged by the holder.<br>**Cleanup:** both assets removed through the editor, so the catalog is byte-identical again. Then a clean build played the Sunlit Grove to `run_won` on the placeholders: `props_placed count=6`, pines 0.608 m (0.49 m in the outer slot, fit 0.807), 0 StrictMode, FATAL or ANR lines | 04_app_companion_portrait.png, 05_app_fitted_models.png, 05_app.txt, 06_app_placeholders.png, 06_app_placeholders.txt |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green; lint 0 errors, 38 warnings | — |

### Findings
- **F24. Props with child nodes rendered empty (fixed).** Most real GLBs have child nodes, and the editor's fit adds one.
  - `Entity.clone()` copies only the root unless `CloneOptions(recursive = true)`, so every placed copy of such a model was empty, though `props_placed` still counted it. The placeholders keep their mesh on the root node, which is why it never showed before.
  - `Entity.loadSuspend` returns the file's top node, and `PropRenderer` replaced that node's transform with the placement. That would have dropped an exporter's root scale or rotation, and the editor's fit when no Facing is chosen.
  - Fixed in `PropRenderer` (recursive clone, placement on a holder entity). `prop_loaded` and `prop_bounds` make both visible in the log.
- **F25. `PropPlannerTest` read exact sizes from the real catalog**, which the Props tab now changes. It uses the frozen fixture catalog, as the project's test rule says.
- **F26. Under heavy load the editor tests and the emulator crawled.** A game and the emulator together left Python waiting seconds to read its own files. The suite ran in 28 s once the machine was free, so only rerun the timing-sensitive checks when it isn't busy.

### Human checklist
- [ ] Upload the companion portraits and genre images in the Art tab, and your prop GLBs in the Props tab. For each model, turn it with Facing until its front faces the arrow. Then tell Claude Code, which re-runs `--check`, the tests and the emulator.
- [ ] If a model's fit drops under 0.6 anywhere, lower its display height, or move it to a slot nearer the screen.
- [ ] On the headset: the props stand on the floor line at a sensible size, and the portraits look sharp on the companion tiles and the console avatar.

## Companion clips descoped (2026-10-19)

### Human decisions (2026-10-19)
- **The companion entrance and rescue clips are descoped:** `companions/<id>/presentation` (×3) and `companions/<id>/rescue` (Rook, Mara). Each story's own clips, intro included, stay.
- **The screen keeps the clip already on.** The story's intro keeps looping through the entrance line, and the danger clip plays out and holds its last frame through the rescue line. The COMPANION and RESCUE phases are unchanged: the console text, the 2.5 s minimum and Continue.
- **The shot-brief fields that only fed those clips are removed:** companion `visual`, `equipment.visual` and `ability.videoCue`.

### Done (70e01d8)
- **Core:**
  - `RunEngine` enters MEETING and RESCUE with a Continue deadline and no cue, so `StoryDirector` keeps the clip that's showing, also on window re-attach and Resume.
  - `BeatKind` loses COMPANION and RESCUE, and `Director.cue(beat, storyId)` no longer takes a companion. `ClipIds` lists the story clips only.
  - `Companion` drops the three fields; older files still load (`ignoreUnknownKeys`). `ContentValidator` and `ContentLimits` drop their limits and the "GUARD and GAMBLE need a videoCue" rule.
- **App:** `ClipLibrary` indexes the story folders only. The five `PH_` companion stills are deleted.
- **Content:** `companions.json` (docs, assets and the frozen fixture) was rewritten through the editor's writer. Only the three fields go, plus the draft note's mention of them. The shot list has 84 rows, and the pending list lost the five companion ids.
- **Content editor and tools:**
  - `shotlist.py` has no companion rows, and the media inventory no companion folder (an old `video/companions/` shows as unused).
  - Save has no companion clip follow-ups; a deleted companion's portrait still goes to the trash.
  - The Companions page keeps only the equipment name. Save drops the three fields and keeps other unknown keys.
  - `tools/clips.py` loses `--companions`, and `gen_placeholder_stills.ps1` its companion section.
- **Tests:**
  - `RunEngineTest`: the entrance cues no clip and still waits for Continue; in a rescue, DANGER stays the last beat.
  - `DirectorTest`, `ClipCompletenessTest` and the editor tests follow (89 → 84 clips; Save leaves media alone; the descoped keys are dropped).
  - 138 `:core` tests (137 before), 14 app tests, 133 editor tests (131 before).

### Checks — docs/evidence/companion-clips-descoped/
| Step | Result | Files |
| --- | --- | --- |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green; lint 0 errors, 38 warnings, as before.<br>**The commit on its own**, in a temporary worktree without the human's uncommitted files: `:core:test` 138 pass, and `--check` passes (84 clips, 79 pending) | — |
| Tools | Editor suite 133 pass. `serve.py --check` passes. `tools/clips.py check --all`: 84 clips, 0 errors; 18 warnings, because the human's new Sunlit Grove clips are 10 s at about 10 Mbps. Design-style verifier: PASS, 0 errors, 0 warnings | — |
| Emulator (emulator-5554, debug, after a cold boot) | The build included the human's uncommitted Sunlit Grove clips, story edits and three prop models.<br>**Cold launch:** `clips_indexed final=9 ph=0 missing=75`, so 84 clips.<br>**Entrance** (Rook on Normal, the Sunlit Grove): COMPANION logged no `clip_cued`, and `dump_state` gave `clip=fantasy-sunlit-grove/intro clip_state=Playing` twice (at 1141 ms, then 9282 ms).<br>**Rescue** (the losing card `s1-b`): `clip_cued beat=DANGER`, then `rescue kind=GUARD result=saved` 3.5 s later with no `clip_cued`. During RESCUE, `dump_state` gave `clip=fantasy-sunlit-grove/s1-b clip_state=Holding clip_pos_ms=10005`.<br>**Then** `autoplay safe` to `run_won`. The run logged 8 `clip_cued`, all story clips. 0 FATAL, ANR, StrictMode, AndroidRuntime or Adventio E/W lines | 01_cold_launch.txt, 02_entrance_over_intro.png, 03_rescue_over_danger.png, 04_run.txt, 05_error_scan.txt |

### Deviations
- **PRD v1.5 isn't changed**, as with the achievements. These parts no longer apply:
  - D-04's 89 clips (84 now) and `ClipCompletenessTest`'s 89 ids;
  - FR-15's COMPANION and RESCUE rows: those beats cue nothing;
  - FR-21's "GUARD and GAMBLE have `videoCue`", and the `visual`, `equipment.visual` and `videoCue` limits;
  - §6.2's companion `visual`, `equipment.visual` and `videoCue` fields;
  - §6.5's PRESENTATION and RESCUE rows, companion clip paths and companion brief formula.

### Findings
- **F27. A danger clip longer than `DANGER_MS` plays on under the rescue line.** RESCUE starts 3.5 s after DANGER, so the human's 10 s `s1-b` was still playing when the rescue line appeared; it ended at 10 s and held its last frame. With the shot list's 4 s, the hold starts about half a second into RESCUE. To have the rescue line land on a still frame, keep danger clips near 4 s.

### Human checklist
- [ ] In the content editor, check the descoping: the Companions page has no look or rescue briefs, and the Clips tab lists the six stories only.
- [ ] On the headset: the entrance line reads well over the looping intro, and the rescue line over the held danger frame.
- [ ] Your Sunlit Grove clips, story edits and prop models are still uncommitted. The working tree's shot list and pending list already include them, so commit those two files with them.

## Castle Defense replaces The Glass Wyrm's Pass (2026-10-19)

### Human decisions (2026-10-19)
- **Replace The Glass Wyrm's Pass with a new Fantasy story from the human's outline.** A royal guard defends the castle against Rukul, the red dragon of legend, and its goblin army:
  - scene 1, the goblin horde at the wall: order the archers, stand and fight, or fall back;
  - scene 2, a forest troll in the main gate: stand and fight, the lance guard, or a grease bottle;
  - scene 3, the ballista on the tower: the head, the wings or the chest.
  - The dragon falls, its army retreats, and the kingdom is saved.
- **Losing options:** s1-c "Fall back", s2-a "Stand and fight the troll" and s3-c "Aim for the chest".

### Done (9673590)
- **The story** `fantasy-castle-defense`, "Castle Defense", written through the content editor's Save (docs and assets, byte-identical):
  - Claude's draft, flagged `"draft"`: Highcrest Castle, the logline, intro, situations, hints, option wording, outcomes and epilogue. The tone follows the other stories: nobody is hurt, and the losing ends are whimsical (stirring goblin soup, a troll's pet, guarding Rukul's treasure).
  - New shot briefs, with no deny-list word; the longest is 329 of 450 characters.
  - Props: flanks `lantern_post` ×2; fronts `oil_barrel` and `road_barrier`; outers `pine_tree` and `cargo_crate`. 40,163 triangles.
  - Two prop changes along the way. `forest_bush` in an outer slot made 69,445 triangles, over the PRD's 60k gate, so a road barrier took its place. Behind the crate the barrier barely showed, so the two swapped slots.
- **Removed:** the Glass Wyrm's story files. Its 14 labeled stills went to the editor's trash, and 14 new ones were drawn.
- **Derived files:** the shot list (84 rows) and the pending list swap the Glass Wyrm's 14 clips for the castle's.
- **App:** `AdventioArt` drops the Glass Wyrm's card gradient. The castle card uses the Fantasy genre's, and shows its intro still until the clip exists.
- **Saved data:** `progress.json` keeps `fantasy-glass-wyrm` in `completed`. The lobby counts only the loaded stories, so it's ignored. A saved Resume run of it is dropped as `story_missing`.

### Checks — docs/evidence/castle-defense/
| Step | Result | Files |
| --- | --- | --- |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green: 138 `:core` and 14 app tests; lint 0 errors, 38 warnings. `PropPlannerAllStoriesTest` passes with the final prop layout.<br>**The commit on its own**, in a temporary worktree without the human's uncommitted files: `:core:test` 138 pass, `--check` passes | — |
| Tools | Editor suite 133 pass. `serve.py --check`: 0 validation errors or warnings, derived files up to date, no triangle warning for the castle. `tools/clips.py check --all`: 84 clips, 0 errors | — |
| Emulator (emulator-5554, debug) | **Launch:** `content_loaded … stories=6 skipped=0`, `clips_indexed final=9 ph=0 missing=75`.<br>**Story picker:** Castle Defense comes first in the Fantasy row, before the Sunlit Grove.<br>**Sir Aldric on Easy:** `hint_shown` in all three scenes; s1-a, s2-c and s3-b to the epilogue, then `run_won`.<br>**Play again:** s1-c gives `run_lost scene=0` with the Fall back outcome and the results buttons.<br>**Rook on Normal** with the final prop layout: `props_placed count=6`, the barrier in front and the crate behind it. 07_runs.txt still has the first layout's `prop_bounds`.<br>0 FATAL, ANR, StrictMode, AndroidRuntime or Adventio E/W lines | 01_cold_launch.txt, 02_story_picker.png, 03_scene1_hint.png, 04_scene3_wings.png, 05_epilogue.png, 06_loss_fall_back.png, 07_runs.txt, 08_error_scan.txt, 09_props_intro.png, 09_props_intro.txt |

### Deviations
- **PRD v1.5 isn't changed.** D-12 and §6.4 still list The Glass Wyrm's Pass, with its id, losing options and props.

### Human checklist
- [ ] Read Castle Defense in the content editor and change anything you like. Mark reviewed removes the draft note.
- [ ] Two briefs show weapons at a distance: s1-a (a volley of arrows) and s2-b (guards with long lances). PRD §6.5's authoring rule says no weapons on screen. Keep them or reword them before the clips are made. Scene 3's briefs show only the dragon; the ballista is only in the narration.
- [ ] Make the 14 clips (`fantasy-castle-defense/*` in docs/video/shotlist.csv) and add them through the Clips tab.
- [ ] On the headset: the lanterns, the oil barrel, the barricade and the crate read as a castle wall's props.

## Corner radii from the mockups (2026-10-19)

### Human request (2026-10-19)
- **The UI's corner radii should match docs/ui/mockups**, starting with the console (40 px in the mockups).

### Done
- **Conversion:** each radius uses its region's mockup scale, rounded to whole dp: × 1.6 on the console (1000 px → 1600 dp) and × 1.43 on the screen region (1120 px → 1600 dp). `UiConfig`'s header records this.

| Element | Mockup | Before | Now |
| --- | --- | --- | --- |
| Console (and the pause menu inside it) | 40 px | 24 dp | 64 dp |
| Screen region and video panel (`VIDEO_CORNER_DP`) | 30 px | 24 dp | 43 dp |
| Difficulty and genre cards | 32 px | 40 dp | 46 dp |
| Story cards | 30 px | 40 dp | 43 dp |
| Companion tiles, detail panel, portrait | 26 / 32 / 24 px | 40 / 40 / 40 dp | 37 / 46 / 34 dp |
| Ability block (and the Settings rows' hover shape) | 22 px | 32 dp | 31 dp |
| Entrance row in the console | 22 px | 32 dp | 35 dp |
| Option cards, Settings panels, logo diamond | 28 / 28 / 20 px | 44 / 40 / 28 dp | unchanged |

- **F28. The story overlays kept square corners (fixed).** In a story, the screen's overlays (the thumbnail, the labeled still, the loss fade) were clipped before their `offset(z)`, and the lifted layer drew outside the clip. `ScreenArea` now clips after the offset. It showed with every labeled still; at 24 dp it was easy to miss.

### Checks — docs/evidence/ui-radii/
| Step | Result | Files |
| --- | --- | --- |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green (138 and 14 tests; lint 38 warnings, as before). Design-style verifier: PASS, 0 errors, 0 warnings | — |
| Emulator (emulator-5554, debug) | Title, Companion and Story picker screens; the console with the entrance row; scene 1's cards; the Sunlit Grove's video panel. Nothing near the rounder corners is clipped. 0 FATAL, ANR, AndroidRuntime or Adventio E/W lines | 01_title.png … 06_video_panel.png |

### Not changed
- The console's padding stays 24 dp; the mockups' is 28/36/30 px (45/58/48 dp). Content near the 64 dp corners stays inside them.
- Colors: the mockups' dark glass and white text are a separate decision (asked on 2026-10-19).

## Padding and sizes from the mockups (2026-10-19)

### Human decisions (2026-10-19)
- **Text sat too close to the console's new 64 dp corners.** The padding and sizes should follow docs/ui/mockups.
- **"Mockup padding and sizes"**, chosen over keeping the PRD's sizes: the console takes the mockups' proportions even though the window grows (about 1740 dp tall was quoted; 1712 dp was enough).

### How the mockups map to dp
- The mockups render through a local server now (`ui-mockups` in `.claude/launch.json`, port 8777), so every state was measured in the browser pane rather than read from CSS.
- **Screen region × 1.43** (1120×630 px → 1600×900 dp); **console × 1.6** (1000 px → 1600 dp). UiConfig gives each value's mockup px.
- PICO's base type sizes, logged once from the app: display 40/32/28, headline 24/20/16, title 20/16/14, body 16/14/12/10 and label 14/12/11 sp. The theater scales them by 1.625.

### Done
- **Console** (`ConsoleArea`, `StoryConsole`, `OptionCard`, `PauseMenu`, `ActionButtons`):
  - Padding 45 / 58 / 48 dp (top / sides / bottom; it was 24 dp), 29 dp between rows.
  - Its own type sizes: `AdventioType.ConsoleSp`, swapped in by `ConsoleTheme`, so the composables keep their roles. Narration and option text 35 sp (was 26), buttons 34, labels 25, step title 58, results headline 74 (`displayLarge`).
  - Buttons: the Title's 122 dp tall, the step bar's 115, Continue, the results' and the pause menu's 102 (all were 72).
  - Header: avatar 90, ability and Hard chips 90, pause button 96, scene dots 54×10. Option cards: 224 dp minimum, 35/38 dp padding, 32 dp apart, 45 dp corners. The entrance row, the hint pill, the "Danger" pill and the card backs follow the same scale.
- **Window:** the console may grow to 780 dp (was 528), so the window is 2640×1712 dp (was 1460): the manifest's `defaultsize`, `TheaterConfigCore` and `windowConstraints`.
  - The screen center moves to 406 dp above the window center (was 280) and the ground line to −44 dp (was −170). The screen and the props keep their places relative to each other.
  - The props' headroom above the ground line stays 900 dp, so no fit changes.
  - `TheaterGeometryTest` gets a test that the window, center and ground line follow from the regions.
- **Setup screens** (already within a few dp):
  - Per-screen padding: Difficulty 63/57 dp, Companion and Settings 49/51, Genre and Story 57.
  - Gaps 34 dp (Story 37); inner gaps 23; Settings rows 34 dp sides and 111 dp tall.
  - Roles one step closer to the mockups: Difficulty names `displayLarge`, the companion detail name `displayMedium`, tile names `titleMedium`, Settings section headers and the "Won" badge `labelMedium`.

### Checks — docs/evidence/ui-sizing/
| Step | Result | Files |
| --- | --- | --- |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green: 139 `:core` tests (one new), 14 app tests; lint 38 warnings, as before. Design-style verifier PASS. Editor suite 133 pass, `--check` passes | — |
| Emulator (emulator-5554, debug, Text size 100%) | **Title, Difficulty, the entrance, the pause menu, a lost run's results, Companion, Story and Settings:** nothing reaches the corners.<br>**The tallest state at 100%** (Easy, the longest situation, its hint, Sir Aldric's ability chip and the cards): about 676 dp tall, inside the 780 dp cap. Narration runs about 88 characters a line (the mockups' 84).<br>**At 150% Text size** the narration scrolls inside the console, as UI-15 says (09_*). 0 FATAL, ANR, AndroidRuntime or Adventio E/W lines | 01_title … 07_settings, 09_choose_easy_hint_150.png |
| Mockup for comparison | The same state in the mockups, rendered by `ui-mockups` | 08_mockup_easy_hint.png |

### Deviations
- **PRD v1.5 isn't changed.** These numbers no longer apply:
  - D-18, SP-02 and SP-03's 2640×1460 window and 1600×528 console (now 1712 and up to 780);
  - UI-01's 360×72 Play;
  - UI-09's 24 dp padding, 26 sp body, 56 dp header and 360×72 Continue;
  - UI-10's 480×200 cards with 24 dp gaps;
  - UI-11's 560×360 pause menu.
  The screen region (1600×900) and the wings (520 dp) are unchanged.

### Findings
- **F29. The emulator kept 150% Text size from an earlier DBG run.** The first screenshots looked oversized for that reason. Check `dump_state`'s `text_scale` before judging sizes on the emulator.

### Human checklist
- [ ] On the headset: the window is 0.2 m taller and the screen sits 0.1 m higher above the window's center. Check that the screen and the console are both comfortable to read without tilting your head.
- [ ] The console text at 35 sp, the buttons and the cards read well at arm's length, including at 125% and 150% Text size.

## Lobby props (2026-10-20)

### Human decisions (2026-10-20)
- **Props in the lobby too**, which the human adds in the content editor.
- **Every lobby screen** (Title, the setup steps, Settings) shows them. A story's props replace them while it runs, and they come back in the lobby.
- **One lobby set**, on its own editor page.
- **The same six slots and rules** as a story's props.

### Done
- **Content:** `docs/content/lobby.json`, mirrored in `app/src/main/assets/content/`. It has the same `props` shape as a story (asset, slot, yawDeg). The starting set is Claude's draft (two lantern posts on the flanks, as in the mockups' Title), flagged `"draft"` until Mark reviewed. The frozen test fixture has the same two props.
- **Core:**
  - `Lobby`, `ContentCodec.lobby`, `ContentBundle.lobby`.
  - `ContentValidator.lobby` shares the story's prop rules through one `props()` helper: at most 6, known and unique slots, catalog assets.
  - Tests:
    - the lobby's rules;
    - an unknown slot and 7 props, which the stories lacked too;
    - an empty lobby decodes;
    - `PropPlannerAllStoriesTest` now covers the lobby as well (inside the window, fit ≥ 0.6, on the ground line, z ≥ 0).
  - 142 `:core` tests (139 before).
- **App:**
  - `AssetContentRepository` reads the lobby after the catalog. A missing or invalid file shows no lobby props (`lobby_invalid`) and never fails the load; `content_loaded` adds `lobby_props`.
  - `PropRenderer.place` takes a set key (`lobby` or `story:<id>`), and `props_placed` logs `set=lobby|story`.
  - `TheaterSession.setLobby` places the lobby set whenever no story runs. `enterStory` swaps in the story's set, and `leaveStory` puts the lobby's back.
  - `TheaterViewModel` hands over the lobby on `attach` and when the content becomes ready, whichever comes last.
- **Content editor:**
  - A **Lobby** tab with the story's six-slot picker (`propsCard`, now shared), the draft banner and Mark reviewed.
  - `lobby.json` is loaded like `companions.json` and written byte-identically to both copies on Save. It is part of the fingerprint, the divergence check, `--sync --mirror` and `--check`'s round-trip.
  - The save payload's `lobbyFile` is optional: without it, the file is left alone.
  - `validate_props` serves stories and the lobby.
  - The Props tab lists the lobby's placements and a "Lobby" triangle row. `--check` prints the lobby's count and triangles, and warns over 60k. Deleting a prop the lobby uses is refused, on the server and in the page.
  - 139 editor tests (133 before).

### Checks — docs/evidence/lobby-props/
| Step | Result | Files |
| --- | --- | --- |
| Gradle and tools | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green (142 and 14 tests; lint 38 warnings, as before). Editor suite 139 pass. `--check`: 9 of 9 files round-trip, 0 validation errors, "lobby: 2 props, 152 triangles" | — |
| Editor (browser pane, on a scratch copy built from the fixtures) | **The Lobby tab** showed the two lanterns. I added a pine in the left outer slot, turned the left lantern 30° and removed the right one. Save wrote both `lobby.json` copies, byte-identical.<br>**The Props tab** listed "Lobby · LEFT_OUTER · fit 0.81" and a "Lobby 236" triangle row.<br>**Deleting the pine** was refused, naming the stories and "the lobby". No console errors | 01_editor_lobby_saved.jpg, 02_editor_delete_refused.jpg |
| Emulator (emulator-5554, debug, after a cold boot) | **Cold launch:** `content_loaded … lobby_props=2`, then `props_placed set=lobby count=2` on the Title (the lanterns flank the screen).<br>**Settings and Difficulty:** the set stays up, not placed again (`dump_state props=2`).<br>**Begin story** (the Sunlit Grove): `props_placed set=story count=6`.<br>**Exit story:** `props_placed set=lobby count=2` again, 13 ms from the cache.<br>0 FATAL, ANR, StrictMode, AndroidRuntime, Adventio E/W or `lobby_invalid` lines | 03_title_lobby_props.png, 04_difficulty.png, 05_back_in_lobby.png, 06_cycle.txt, 07_error_scan.txt |

### Deviations
- **PRD v1.5 isn't changed.** D-16 and SP-05 describe props per story only; the lobby set is new.

### Human checklist
- [ ] In the content editor's Lobby tab, pick the lobby's props and facings, then Mark reviewed. Check the Props tab's "Lobby" row for fits and triangles.
- [ ] On the headset: the lobby props frame the Title and setup screens without crowding them, and the swap to a story's props reads well.

## Companion entrance beat removed (2026-10-20)

### Human decisions (2026-10-20)
- **The entrance lines go.** After playtesting they didn't feel good. The intro's Continue goes straight to scene 1, which saves one tap per story.
- **The `presentation` lines stay in `companions.json` and the editor, unused**, in case the beat comes back.
- **Rescues stay as they are:** the lead-in, then the companion's rescue or fail line.

### Done
- **Core:**
  - `RunPhase.Meeting` (COMPANION) is gone. `RunEngine` goes from INTRO to PRESENT(0), and `RunUi` loses the beat's narration and `entrance` flag.
  - Saved runs are unaffected: `run.json` stores the scene to restart from, never a phase.
  - Tests:
    - `RunDriver.toFirstChoice` and the tests that pressed Continue twice to reach scene 1 press it once;
    - `introContinue_goesStraightToScene1` replaces the entrance test (`run_phase` IDLE→INTRO→PRESENT);
    - 142 `:core` tests.
- **App:** `StoryConsole` loses the "{name} is with you…" row; `UiConfig` loses its `ENTRANCE_*` sizes and `strings.xml` loses `companion_entrance`. Autoplay, DBG `continue` and Resume follow the engine, so they needed no change.
- **Content editor:** the entrance line's label says the app doesn't show it (since 2026-10-20). Its length rule and the `companions.json` text are unchanged. The README is updated.

### Checks — docs/evidence/entrance-removed/
| Step | Result | Files |
| --- | --- | --- |
| Gradle and tools | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green (142 and 14 tests; lint 38 warnings, as before). Editor suite 139 pass, `--check` passes | — |
| Emulator (emulator-5554, debug, Text size 100%) | **Rook on Normal, the Sunlit Grove:** one `continue` after the intro logs `run_phase from=INTRO to=PRESENT scene=0`, and scene 1's narration and cards show. The run has no COMPANION phase; the only "COMPANION" lines are the setup screen's `lobby_route`.<br>**The losing card `s1-b`:** `rescue kind=GUARD result=saved`, with the lead-in and Rook's line on screen.<br>**`autoplay safe`:** to `run_won`.<br>**Resume:** a run killed in scene 2 (`kill_now`) comes back at scene 2 (`snapshot_loaded scene=1`, IDLE→PRESENT).<br>0 FATAL, ANR, StrictMode, AndroidRuntime or Adventio E/W lines | 01_scene1_after_intro.png, 02_rescue.png, 03_run.txt, 04_resume.txt, 05_error_scan.txt |

### Deviations
- **PRD v1.5 isn't changed.** These no longer apply:
  - the flow's step 7 ("Continue → the companion beat");
  - FR-06's COMPANION row in the run-phase table, and INTRO's Continue → COMPANION;
  - the PRD's test and Phase 2 steps that press Continue twice to reach scene 1.
  The mockups' entrance row isn't used.

### Human checklist
- [ ] On the headset: from the intro, Continue lands on scene 1 and the story reads well without the entrance line.

## Flexible options and per-story difficulty (2026-10-20)

### Human decisions (2026-10-20)
- **A scene can have 2 or 3 options**, and **2 of 3 can lose**. The rule: at least one safe and one losing option per scene.
- **Difficulty belongs to the story**, set in its JSON, instead of being picked in the lobby.
- **Setup order: Title → Genre → Story → Companion → Begin story.** The story card shows its difficulty, and the companion screen shows the ability's uses for it.
- **REVEAL marks one losing card.** With two, it marks the first one in the shown order: random to the player, with no RNG draw, so seeds and Resume replay the same runs (Claude's call, as planned).
- **The six stories are Normal for now**; the human sets each one in the content editor.

### Done
- **Content format:**
  - `stories/<id>.json` has `"difficulty": "EASY" | "NORMAL" | "HARD"` after `genre`. A file without one is Normal. The six stories got an explicit `"NORMAL"` through the editor's own save, so docs and assets stayed byte-identical; nothing else changed in them.
  - Option ids stay stable: any 2 or 3 of `sN-a`, `sN-b`, `sN-c` in letter order. Removing `s1-b` leaves `s1-a` and `s1-c`, so every option keeps its own clip.
  - Clips follow the options, so a 2-option scene has one clip less (the shot list, the pending list and the stills follow).
- **Core:**
  - `Story.difficulty` (a string, so a typo is a validation error) and `Story.level`.
  - `ContentLimits.MIN_OPTIONS_PER_SCENE = 2` and `MAX_OPTIONS_PER_SCENE = 3` replace `OPTIONS_PER_SCENE`.
  - `ContentValidator`: 2–3 options, ids from `sN-a..sN-c` in letter order, at least one safe and one losing, a known difficulty.
  - `SceneScript.losingIds`. `RunScript.of(story, abilityKind)` takes the difficulty from the story, and `RunSetup.difficulty` is the story's.
  - `RunState.revealedCard(scene)`: the first losing card in `order[scene]` once REVEAL is used there. `RunUi` marks only that card, and a card's back face comes from the run's own losing set.
  - Autoplay was already by shown order: SAFE takes the first safe card, LOSING the first losing one. The Hard timeout already picked from the cards shown (`nextInt(size)`).
  - `LastPicks` has no difficulty; an old `progress.json` with one still loads, even an unknown one. `StoryRecord.best` stays: it records the story's difficulty when won.
  - `SnapshotPolicy.DIFFICULTY_CHANGED`: a saved run whose story's difficulty changed since is dropped, like `story_missing`.
  - `LobbyRoute.DIFFICULTY` is gone. `SETUP_ORDER = TITLE, GENRE, STORY, COMPANION`, and `LobbySelection` has no difficulty (Begin needs genre, story and companion).
  - `Scene.losingOption`, unused, is gone.
  - Tests:
    - a new frozen fixture, `fixtures/variants/fantasy-flexible.json` (`Fixtures.flexible`): Hard, scene 1 with `s1-b` (losing) and `s1-c`, scene 2 with `s2-b` and `s2-c` losing. It sits outside `fixtures/content/`, so the editor's tests keep their counts;
    - the validator's new rules;
    - either losing card loses and the safe one goes on; a 2-option scene shuffles and plays; REVEAL marks the first losing card in the shown order, without a draw, and either one over 40 seeds; the story's difficulty sets charges, hints and the timer; the Hard timeout in a 2-option scene; autoplay on the flexible story;
    - `RunDriver` takes a story, and a difficulty sets it on a copy;
    - nav, selection, last picks (an old file's difficulty is ignored) and `difficulty_changed`;
    - 156 `:core` tests (142 before).
- **App:**
  - **Setup:** Play goes to Genre. Genre → Story → Companion, whose main action is Begin story. The step bar has 3 dots. Subtitles: Story shows the genre, and Companion "{story} · {difficulty}".
  - **Begin story** takes the difficulty from the story, so the console header ("Scene 1 of 3 · Hard"), the hints, the charges and the timer follow it. Resume and Restart keep the run's own.
  - **Story cards:** a difficulty label (the old screen's 1–3 diamond pips and the name, `DifficultyLabel.kt`) and a "Won" badge.
  - **Companion screen:** the ability's uses come from the selected story's difficulty.
  - **Removed:** `DifficultyScreen.kt`, its strings and `UiConfig` sizes, and the `difficulty_selected` event. `story_selected` logs the story's difficulty, and `lobby_defaults` and `dump_state` no longer have one.
  - **Strings:** REVEAL "Marks a losing option"; `companion_subtitle` is "{story} · {difficulty}"; `won_badge` "Won" replaces `won_on`.
  - **DBG:** `difficulty` and `route difficulty` are gone. `genre` goes to Story, `story` to Companion, and `companion` stays on Companion for `begin`.
  - The cards row already lays out by weight, so two cards fill it.
- **Content editor:**
  - It reads `MIN_`/`MAX_OPTIONS_PER_SCENE`, the difficulties (`Difficulty.kt`) and `Story.kt`'s default; the page gets `minOptions`, `maxOptions`, `optionLetters`, `difficulties` and `defaultDifficulty`.
  - `content_io` writes `difficulty` after `genre`. `validate.py` checks the same rules as the app.
  - **Story page:** a Difficulty select next to Genre; "Losing?" checkboxes instead of radio buttons; Remove on each choice of a 3-choice scene and "+ Add choice" in a 2-choice scene (the free letter, in letter order; a letter removed since the last save stays taken until Save). Error paths name the real option letter.
  - **Save:** a removed option's video and thumbnail move to the trash and its `PH_` still is deleted (listed in Save's summary); an added option gets its still drawn; the losing-flip redraw stays.
  - 153 editor tests (139 before), including the flexible fixture through the editor's validator and shot list.
- **Tools:** the stills script's comment ("each scene's 2 or 3 options"). `clips.py` already enumerated the real options.

### Checks — docs/evidence/flexible-options/
| Step | Result | Files |
| --- | --- | --- |
| Gradle and tools | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green (156 and 14 tests). Lint has 39 warnings, none in a changed file; the one more than before is a newer-version notice. Editor suite 153 pass. `serve.py --check` passes (the six stories now `"difficulty": "NORMAL"`). `clips.py check --all`: 84 clips, 0 errors. Design-style verifier: 0 errors, 0 warnings | — |
| Editor (browser pane, on a scratch copy of this repo's content) | **Red Dust Relay:** set it to Hard, removed choice `s1-b` and marked `s2-a` losing as well. Save's summary listed `PH_s1-b.jpg`, and `PH_s2-a.jpg` to redraw. Afterwards the JSON had `difficulty` after `genre`, scene 1 was `s1-a` and `s1-c`, the shot list had 13 rows for the story, docs and assets were identical, and `--check` passed.<br>**+ Add choice** brought back `s1-b` between them, and Save drew its still with the real stills script ("SAFE · loop · 6s").<br>**Three losing cards** in a scene: "every scene needs a safe card and a losing card (3 of 3 lose)", and Save was blocked | — |
| Emulator (emulator-5554, debug), scratch build | The app's copy of the Sunlit Grove was set to Hard with a 2-choice scene 1 (`s1-a`, `s1-b` losing) and two losing cards in scene 2 (`s2-b`, `s2-c`), only for the build, then restored. 6 stories loaded, 0 skipped; an old `progress.json` with a last difficulty loaded (`corrupt=false`).<br>**Setup:** Genre → Story (Normal and Hard labels, Won badges, 3 step dots) → Companion ("The Sunlit Grove · Hard", Rook "1 save per story", Begin story).<br>**Aldric, seed 4242:** two cards in scene 1, "Scene 1 of 3 · Hard" with the countdown, which then picked a card (`by=timeout`). In scene 2, REVEAL marked only `s2-b`, the first losing card of the shown `s2-b,s2-c,s2-a`.<br>**Either losing card:** `s2-b` (by the timeout) and, in the next run, `s2-c` (by hand) both end the run.<br>**Rook:** Guard saved `s1-b` in the 2-choice scene, and the next losing pick ended the run.<br>**`autoplay safe`:** `s1-a`, `s2-a`, `s3-c`, then `run_won`, and `story_completed difficulty=HARD`.<br>**Resume:** after `kill_now` at scene 2, the Title offered "The Sunlit Grove · Scene 2", and `restore` showed the same `s2-b,s2-a,s2-c`. | 01_story_cards_difficulty.png, 02_companion_last_step_hard.png, 03_two_choice_scene_hard.png, 04_reveal_marks_one_of_two_losing.png, 06_emulator_events.txt |
| Emulator, real build | The saved Hard run met the Normal Sunlit Grove: `snapshot_cleared reason=difficulty_changed`, and no `run.json` was left. The Story screen shows both Fantasy stories as Normal. No crash or ANR entries; the only E lines are the platform's usual ones | 05_real_content_story_cards_normal.png, 06_emulator_events.txt |

### Deviations
- **PRD v1.5 isn't changed.** These no longer apply as written:
  - D-08 and FR-21: 3 options per scene with exactly one losing. A scene now has 2 or 3, with at least one safe and one losing, and a story has a `difficulty`.
  - FR-01: the setup routes (DIFFICULTY is gone; the order is GENRE, STORY, COMPANION) and Results' rebuilt stacks.
  - FR-02: the selection has no difficulty; the last picks keep the companion and genre.
  - FR-03: the difficulty comes from the story.
  - FR-08: REVEAL marks *a* losing card, the first one in the shown order.
  - FR-09: the Hard timeout picks among the cards shown (`nextInt(2)` in a 2-option scene).
  - UI-02 (the Difficulty screen) is gone. UI-03's uses follow the story, and UI-05's badge says "Won", with the story's difficulty on each card.
- **The mockups' Difficulty screen and "Won on {difficulty}" badge** aren't used.

### Human checklist
- [ ] In the content editor, set each story's difficulty and Mark reviewed where it applies; try a 2-choice scene or a second losing card where a story wants one.
- [ ] On the headset: the setup reads well in its new order, and the story cards' difficulty labels are legible.

## Props kept inside the window's box (2026-10-21)

### Human request and decision (2026-10-21)
- **Request:** props were cut flat where they reached behind the screen (a screenshot of the lobby bookshelf from the side).
- **Why it happens:**
  - Adventio runs in one Planar `WindowContainer`. PICO documents it as a box with a clearly defined boundary, and content beyond it "is automatically clipped".
  - A Planar window's depth is fixed at 640 dp in front of the window's surface, so that surface is the box's back wall.
  - The emulator's room isn't app content, so it isn't clipped. Unbounded 3D needs a Stage, which would take over the space.
  - The slots stand only 6 cm (flanks) or 2 cm (outers, the behind fallback) in front of the plane, while the models reach further back. From the GLBs: the bookshelf turned 30° reaches about 10 cm back, the book stack 13 cm, the pine 22 cm.
- **Decision:** move props, keeping their size and turn, rather than shrink them or change the container.

### Done
- **Core:**
  - `TheaterConfigCore.WINDOW_DEPTH_DP = 640`.
  - `PropPlanner.PLANE_CLEARANCE_M = 0.005`.
  - `PropPlanner.depthFit(pivotZ, backZ, frontZ, boxDepthM, constraints)`: a prop whose back crosses the plane comes forward, and one whose front crosses the box's front goes back. Only a prop deeper than the box shrinks about its pivot, like the width fit. Nothing changes while `behindAllowed`.
  - Tests: the bookshelf, a prop already inside, one past the front, the 0.58 m-deep turned pine, and behind allowed. 157 `:core` tests.
- **App:**
  - `PropRenderer` measures each placed prop's bounds (its depth, turn and scale all count) and applies `depthFit` to the holder.
  - It logs `prop_depth_fit asset slot dz scale` and `props_placed moved=<n>`.
  - The slot table, the width fit and the content editor are unchanged.
- **Finding:** the first build only moved props forward. The Sunlit Grove's right-flank pine, turned 25°, is 0.58 m deep, more than the box, so its front then reached 0.585 m. Hence the front limit and the shrink-only-when-deeper rule.

### Checks — docs/evidence/props-depth-fit/
| Step | Result | Files |
| --- | --- | --- |
| Gradle | `:core:test testDebugUnitTest :app:assembleDebug :app:lintDebug` green (157 and 14 tests; lint 39 warnings, as before). The editor's `test_kotlin_facts` passes | — |
| Emulator (debug, the human's current content) | **Lobby:** the bookshelf came forward 5.0 cm and the book stack 7.4 cm.<br>**The Sunlit Grove:** 5 of 6 props moved; the right-flank pine shrank to 0.866.<br>**Rukul's Wrath:** 4 of 6 moved, the bell towers by 10–11.5 cm.<br>Every `prop_bounds` lies between z 0.005 and 0.507. No crash or ANR | 01_sunlit_grove.png, 02_rukuls_wrath.png, 03_events.txt |

### Deviations
- SP-05's slot depths are now where a prop's pivot starts; the prop's own depth decides where it ends up.

### Human checklist
- [ ] On the emulator or the headset, look at the props from the side: their backs and fronts are whole.
- [ ] The composition still reads well with props a little further out from the window (pines up to about 20 cm).

## 3D preview of prop placement in the content editor (2026-10-21)

### Human request and decisions (2026-10-21)
- **Request:** prop placement was blind. You picked an asset and a yaw per slot, then saved, rebuilt and looked on the emulator. You asked for a 3D visualizer in the content editor that simulates how the props will look in the PICO environment.
- **Decisions:**
  - Beside the six-slot picker, in each story's Props card and in the Lobby tab, updating live.
  - Editing stays in the picker; the 3D view adds orbit, zoom and Eye, Side and Top presets.
  - A neutral room at real scale, with the window 1.75 m away at eye height.
  - The story's intro thumbnail on the screen and a glass console below.

### Done
- **App facts (`kotlin_facts.py`):**
  - It also reads the window's screen, console, video-panel and depth sizes (TheaterConfigCore), `PLANE_CLEARANCE_M` and `NOMINAL_HEIGHT_M` (PropPlanner), `SCALE` and `VIDEO_PLANE_Z_M` (the app's TheaterConfig), and `UiConfig.CONSOLE_CORNER_DP` (a new `_int_const`).
  - A renamed or missing constant still stops the editor.
  - `config.PREVIEW` holds what the app doesn't:
    - 0.8 mm per dp (the app measures it at run time);
    - the eye 1.749 m away and 0.061 m above the window's centre, with a 54° field of view (from the emulator's log and screenshots);
    - the console's typical height;
    - the room.
- **`static/js/scene_math.js`:** a pure mirror of `PropPlanner` and `props.py`: the slot offsets, the width fit, the placement, the depth fit, the window's layout, and the app's log lines.
- **`static/js/scene.js`, the preview:**
  - One WebGL renderer per page, moved into each re-rendered card, and freed when you leave Stories and Lobby.
  - The models come from the Props listing (the final model, else the placeholder) and are cached.
  - Each slot is placed and depth-fitted from its measured bounds, as `PropRenderer` does. The measure is three.js's box around the model's box corners, the same kind of box as PICO's `getVisualBounds`.
  - Clipping planes cut props at the window's box. The legend reports width fits, depth moves and real cuts, and shows the log lines.
- **`static/js/three_common.js`:** the loader, environment and dispose helpers, shared with the Props tab's viewer (unchanged).
- **Tests:**
  - `test_scene_math.py` runs the JS in node: the `PropPlannerTest` cases, `props.py` parity, the window's layout, the log format, and the emulator's pine (0.196, 0.866).
  - `test_kotlin_facts.py` covers the new facts and a missing `WINDOW_DEPTH_DP`.
  - 160 editor tests (153 before).

### Checks — docs/evidence/scene-preview/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Editor suite 160 pass (the node test runs here), `serve.py --check` passes | — |
| Log lines vs the emulator | The preview's "As the app will log it" lines for the Sunlit Grove (11), Rukul's Wrath (10) and the lobby (4) equal `docs/evidence/props-depth-fit/03_events.txt`, character for character, including the pine shrunk to 0.866 | 05_log_comparison.txt |
| Views (browser pane, your current content, nothing saved) | **Eye:** the Sunlit Grove and Rukul's Wrath read like the emulator's screenshots (sizes, positions, facings, the console).<br>**Side and Top:** they show the depth and the window's box. The Lobby shows the glass screen | 01_sunlit_grove_eye.jpg, 02_sunlit_grove_side_box.jpg, 03_rukuls_wrath_eye_box.jpg, 04_lobby.jpg |
| Live behaviour | **A yaw edit** (right-flank pine 25° → 0°) redrew that slot: forward 16.5 cm at full size, the left one's mirror.<br>**An asset swap** (right front → bell tower) loaded and placed it.<br>**Removing a prop** re-rendered the page and kept one canvas.<br>**Tab round trip** Stories → Props → Lobby → Stories: one canvas throughout, and the Props viewer still works.<br>**A new unsaved story** showed its "Save the story…" note.<br>No console errors besides the thumbnail fallback's expected 404; Revert dropped the test edits | — |

### Deviations
- None to the PRD; this is an editor tool.

### Human checklist
- [ ] Restart your running content editor (it was started before this change, and the server side changed), then try the preview on a story and the lobby.
- [ ] Compare a few views with the headset when it's available. Lighting and the console's height are approximations.

## Clip lengths up to 10 s (2026-10-22)

### Human request and decisions (2026-10-22)
- **Request:** generated clips vary in length, and most come out at 10 s. Allow at least 10 s of video before a clip loops.
- **Decisions:**
  - Loop clips: anything from the PRD's length up to 10 s passes.
  - Danger clips: up to 10 s too.

### Done
- **The app needed no change.** `CypressVideoBackend` reports a clip's end only at its real duration, so a 10 s loop plays all 10 s before it restarts. The run leaves a danger clip after `DANGER_MS` (3.5 s) either way:
  - on a loss, the clip keeps playing under the 2 s fade to black;
  - on a rescue, it plays on behind the rescue line and holds its last frame.
- **Shot list and checks:**
  - `config.BEAT_TIMING` now holds each beat's shortest and target length: intro and epilogue 8–10 s, scenes and safe options 6–10 s, danger 4–10 s, with the 0.5 s tolerance at both ends.
  - `docs/video/shotlist.csv` asks for 10 s on every row (`target_s`); the names and briefs are unchanged.
  - The content editor's Clips tab shows the range and says whether a video is within it.
  - `tools/clips.py check` prints "duration / range" and warns only outside the range.
  - `gen_placeholder_stills.ps1` labels new stills with the range. Existing stills keep their old label until `-Force` redraws them.
- **Tests:** 161 editor tests (160 before), including the range's edges.

### Checks
| Step | Result |
| --- | --- |
| Tests | Editor suite 161 pass |
| `serve.py --sync` and `--check` | The shot list's 83 rows say 10 s; `pending-clips.txt` is unchanged; the check passes |
| `tools/clips.py check --all` | 83 clips (16 final, 67 stills), no length warnings |

### Deviations
- PRD §6.5: the inventory's target lengths (8, 6, 6, 4, 8 s) and "duration = target ± 0.5 s" are now each beat's shortest length and a range up to 10 s. The shot list's `target_s` says 10.

### Human checklist
- [ ] Restart your running content editor to pick up the change.
- [ ] Optional: redraw the labeled stills with the new lengths: `powershell -NoProfile -ExecutionPolicy Bypass -File tools\gen_placeholder_stills.ps1 -Force`.

## Swinging props (2026-10-22/23)

### Human request and decisions (2026-10-22)
- **Request:** you split `bell_tower.glb` into parts (Tripo's segmentation, 16 parts) so its bell can be animated, and asked how PICO plays animations.
- **What PICO offers (SDK 6.1 docs, BOM 6.1.9):**
  - a model's own clips through its skeleton (`findSkeletonRootEntity` or `findSkinnedMeshEntity`, then `getAnimationResources()` and `playAnimation`), documented only for skinned meshes;
  - tween animations made in code (`TweenAnimation`, played with `playAnimation`), meant for simple transform changes;
  - blend shapes, orbit animations and Spatial Editor timelines.
- **Decisions:**
  - The app swings the part in code with a PICO tween: no rig and no Blender work.
  - Each story picks the moments when its swinging props move: the intro, any of its scenes, the epilogue.

### Done
- **The model:** the bell is `tripo_part_3`, clapper included; the beam it hangs from (`tripo_part_10`, `tripo_part_13`) stays still. Every part's pivot is the tower's foot, so the app hangs the bell on a hinge at the top centre of its own bounds.
- **Content format:**
  - The catalog's `"swing": {"part", "degrees", "periodS"}`: up to 45° each way, a swing there and back in 1–10 s (`ContentLimits`).
  - A story's `"swingDuring"`, after `props`: `intro`, scene ids, `epilogue`. Missing means still, and the lobby never swings.
  - `ContentValidator` checks both. The app's decoder ignored unknown keys before, so older builds still read the new files.
- **:core:**
  - `props/Swing.kt` holds the moments, the state and the hinge:
    - `SwingMoments` maps a run phase to its moment. The results (Won, Lost) and anything outside a run are none, so the bells settle as a loss fades out.
    - `SwingState` adds Reduce Motion and the pause.
    - `SwingControl` gives the commands for a change of state (START, SETTLE, PAUSE, RESUME), the pivot and each part's start offset.
  - `SwingTest`, and the validator and codec tests.
- **App:**
  - **`PropRenderer`** hangs each placed copy's part on a hinge entity after the depth fit, at rest (`prop_swing_rig`; `moved` is 0).
    - The swing is a looping `TweenAnimation` on the hinge's Euler angles: from −degrees to +degrees in half a period, REVERSE, INFINITE, EASE_INOUT. It eases in with a CROSSFADE (`SWING_START_S`).
    - The second bell starts `SWING_PHASE_STEP` (0.3) of a sweep later, so the two don't move in step.
    - The settle eases back to rest over `SWING_SETTLE_S` from the hinge's current angle (F30).
  - **`StoryDirector`** sends the moment's answer after every step and on attach, so Restart and a new window pick it up (`prop_swing_moment`).
  - **`TheaterSession`** adds the run's pause (frozen) and Reduce Motion (still), which it follows from `SettingsRepository`.
  - **Debug:** `swing_during` overrides the run's moments without touching the story. `dump_state` adds `swing` and `swing_tweens`.
- **Content editor:**
  - **Props tab:** a Swing section (a part of the model, degrees, period, Set swing), and the 3D view swings the part. The model probe lists its named parts.
  - **Stories tab:** a "Swinging props move during" row in the Props card.
  - **3D preview:** a Swing toggle (stories only). The legend notes each swing and when it moves in the app, and warns when a swing would cross the window's box. The log lines add `prop_swing_rig`.
  - **Checks:** `validate.py`, `--check` and `kotlin_facts` follow the new rules. `kotlin_facts` now reads `ClipIds.kt` and the swing's timing too.
- **Your content:**
  - The bell tower's swing is set in the catalog (`tripo_part_3`, 15°, 3 s), uncommitted beside your new model and half-width.
  - Rukul's Wrath ticks no moments yet; pick them in the editor.
- **Tests:**
  - `:core`: `SwingTest` (8), plus 3 validator and 2 codec tests.
  - Editor: 171 (161 before).

### Checks — docs/evidence/prop-swing/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass; the editor suite's 171 pass (the node test runs here); `serve.py --check` passes | — |
| Rig (emulator, Rukul's Wrath) | Both bells hung at pivot (0.001, 0.808, 0.090) in the bell's parent's frame, offsets 0 and 0.45 s, `moved=0.0000`. The six bell tower lines equal the editor preview's, character for character | 07_rig_pause_reduce_motion_log.txt, 11_preview_vs_app.txt |
| The swing | `swing_during intro,s2`: `prop_swing state=start count=2`. The recording and the half-second strips show both bells swinging about their tops, out of step | 01_intro_bells_swinging.mp4, 02_bells_every_half_second.png |
| Pause and Reduce Motion | Pause froze both bells (`swing=moving,paused,2`) and Resume carried on. Reduce Motion on settled them; off started them again | 03_paused_bells_still.png, 07_rig_pause_reduce_motion_log.txt |
| Start and settle timing | Device-timed recordings scored against the rest pose: the start eases out over about 1 s. The settle first snapped (F30); after the fix it eases back over about 1.4 s | 04_settle_timing.txt, 04_settle_eases_strip.png |
| Moments | Autoplay with intro and s2 ticked: start at the intro, settle at s1, start at s2, settle at s3, still through the epilogue and the win | 05_moments_autoplay_log.txt |
| A loss and the lobby | s1 ticked, a losing pick: DANGER kept swinging and LOST settled them; Exit to the lobby left `swing=still,0` | 06_loss_and_lobby_log.txt |
| Content editor | **Props tab:** the bell tower's swing, and the viewer swinging it.<br>**Stories tab:** the moments row, the Swing toggle, and `report()` with the hinges moving out of step. The Lobby has no ticks | 08_editor_props_swing.jpg, 09_editor_story_moments.jpg, 10_editor_preview_swing.jpg |
| Crashes | No FATAL EXCEPTION, ANR or animation warning; the only errors are the video player's (CypressPlayer) when a clip is cued | 07_rig_pause_reduce_motion_log.txt |

### Findings
- **F30. A settle tween with only `to` completed at once, and the bells snapped to rest (fixed).**
  - The first build stopped the loop with STOP_AND_CROSSFADE (1.5 s) into a tween to 0°. `dump_state` showed it `complete@0.00` at once, and a device-timed recording showed the bells matching the rest pose from the very next frame.
  - The hinge's TransformComponent reads the swing's current angle, so the settle is now a from–to tween from that angle to 0° over `SWING_SETTLE_S`, played with STOP_AND_CROSSFADE and no transition.
  - The start's CROSSFADE did ease in, so it stays.
- **F31. pico-cli failed on its own lock files under Git Bash.**
  - Every command stopped with "Cannot determine process identity before acquiring file lock (emulator-storage-layout.lock)".
  - `emulator start --watch` started the emulator, then quit on "Timed out while waiting for the file lock (emulator-state.json.lock)".
  - From PowerShell both work, as CLAUDE.md's commands are written.
- **F32. One pico-cli call takes about 5 s.**
  - A recording started from a second call missed the command it was meant to catch.
  - To time an effect, record and trigger in one device shell: `pico-cli shell "screenrecord --time-limit 7 /sdcard/Download/x.mp4 & sleep 3; am broadcast …; wait"`, then `pico-cli files pull`.
  - In a PowerShell helper, quote a comma-separated DBG argument (`'intro,s2'`), or PowerShell splits it into two.

### Deviations
- PRD §6.6 props were static. The catalog gains an optional `swing`, and stories an optional `swingDuring`; the PRD's other prop rules are unchanged.

### Human checklist
- [ ] In the content editor (restart it if it was running), pick Rukul's Wrath's moments under "Swinging props move during", then play it on the emulator or the headset.
- [ ] Tune the bell's swing on the Props tab if 15° and 3 s don't feel right; the 3D view previews it.
- [ ] Commit the bell tower model, its half-width and its swing together; they're your content and stay uncommitted.
- [ ] On the headset: check that the swing reads well from your seat, and that a pause, Reduce Motion and a scene change stop it gracefully.

## Genre UI themes (2026-10-23)

### Human request and decisions (2026-10-23)
- **Request:** the updated mockups (claude.ai/design, "Adventio Mockups.dc.html", states 4a–4r) give each genre its own UI theme for the story's buttons, panels and fonts; implement them in the app.
- **Decisions:**
  - **Fonts:** bundle the mockups' Google Fonts (OFL) in the APK.
  - **Lobby:** keep PICO's font; the lobby stays exactly as it was.
  - **Cards:** stay centered, without the mockups' I/II/III, 01/02/03 or A/B/C labels.
  - **Mockups:** update docs/ui/mockups with the new pages and prop images (waiting for your export, below).

### Done
- **When a theme applies:** the setup screens always use the lobby's. From Begin story to the results, the story's console and screen overlays use its genre's (FANTASY, SCIFI, ACTION). A genre without a theme keeps the lobby's look.
- **:core:** `theme/UiTheme.kt`: the four themes, `forStory(genreId)` and each theme's screen corner (lobby 43, fantasy 31, sci-fi 9, action 6 dp; the mockups' 30, 22, 6 and 4 px at × 1.43). `UiThemeTest` (5). `TheaterGeometry.videoPanel` takes the corner.
- **Fonts:** 14 files from github.com/google/fonts at commit e7db6ca (3.0 MB) in `res/font`, only the weights and styles the mockups load:
  - Cinzel; Alegreya Sans 500, 700 and italic 500; Chakra Petch 600 and 700; IBM Plex Sans (and italic); JetBrains Mono; Anton; Barlow Semi Condensed 500, 600, 700 and italic 600.
  - The seven OFL 1.1 licences ship in `assets/licenses/fonts`.
  - Cinzel, IBM Plex Sans and JetBrains Mono come only as variable fonts, set by their weight axis (F36).
- **Theme layer (`ui/theme`):**
  - **`GenreTheme.kt`:** each theme's tokens: its PicoTheme roles (`GenreRoles`), panel, screen border, buttons, cards with their hover, avatar, dots, chips and pause scrim, and its text styles (`GenreType`, the mockups' px × 1.6). The fixed danger, safe, losing, hurry and armed-Restart colors are the same in every theme. The oklch values are converted to sRGB, clipped like the browser where out of gamut, and noted beside each literal.
  - **`GenreFonts.kt`, `GenreShapes.kt`:** the families; the chamfer, parallelogram, hexagon and slanted-avatar shapes.
  - **`AdventioGenreTheme`:** provides `LocalGenreTheme` and a PicoTheme whose color scheme names all 16 roles: the theme's text, muted text, accent, border, danger, hurry and safe over `systemColorScheme`. Built-ins follow it. `ConsoleTheme` now passes the current scheme on.
  - **`StoryType`:** the story UI's semantic text styles; on the lobby's theme each one is the role the console always used.
- **Story UI (the lobby's code paths kept as they were):**
  - **Console:** the glass gets the theme's tint, pattern (scan lines, hatching), frame and corner, and the pause scrim. The decorations (fantasy's diamond and gold lines, sci-fi's brackets, action's slashes) sit on a layer just in front of the glass (F34); since 2026-10-26 they're drawn level with it (F38).
  - **Buttons:** primary, secondary, two-tap, pause and ability buttons take the theme's shape, fill, border, rings and type, with capitals where the theme sets them. The ability button reads "Use {ability}", as in the mockups.
  - **Header:** the avatar's shape and ring, the scene dots (diamonds, bars, leaning bars), the countdown and hint chips. The scene progress takes the room between the ability and the countdown and ellipsizes rather than overflow.
  - **Option cards:** the theme's rest look; a hover look (fill, border, fantasy's ring and glow, sci-fi's inner glow, action's hard shadow) that fades in through a PICO hover group while the card lifts (no lift under Reduce Motion); the danger, safe and losing faces in the fixed colors.
  - **Pause menu, results, screen overlays:** themed. The screen's border and corner follow the theme, and the video panel swaps to a mesh with the same corner on entering and leaving a story (`ui_theme`, `video_panel_corner`; F33).
- **Debug (debug builds):**
  - `ui_theme <lobby|fantasy|scifi|action|auto>` puts the story UI in another theme.
  - `hover_card <1|2|3|none>` shows a card's hover look without a pointer.
  - `run_difficulty <easy|normal|hard|story>` plays the next runs at that difficulty (F37).
  - `dump_state` adds `ui_theme`, `theme_override`, `hover_card` and `run_difficulty`.
- **Content editor:** the 3D preview gives a story its genre theme's screen and console corners. `kotlin_facts` reads UiTheme.kt's entries and UiConfig's `<THEME>_CONSOLE_CORNER_DP` (`themeCorners`). Editor tests: 174 (171 before).
- **`tools/theme_colors.py`:** prints a genre's colors as the design-style verifier's `--design-color` arguments.

### Checks — docs/evidence/genre-themes/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass (lint: no new warnings); the editor suite's 174 pass; `serve.py --check` passes | — |
| Design style | `verify-design-style.sh app/src --no-design-colors`, and once per genre with its whole palette (`tools/theme_colors.py`: 49, 38 and 33 colors): 0 errors, 0 warnings each | — |
| The lobby unchanged | Title (with Resume), Genre, Story, Companion and Settings: byte-identical screenshots before and after. A story on the lobby's theme: console SSIM 0.99995–1.0 against the build before | 01_lobby_unchanged.txt |
| Fantasy, sci-fi, action | The Sunlit Grove (Aldric), Red Dust Relay (Rook) and The Night Express (Captain Quill): intro, pause, cards, hover, REVEAL's danger card, a safe pick, a losing pick, Rook's rescue, Lost, Won | 02, 04, 06_*_story.jpg; 03, 05, 07_*_results_and_variants.jpg |
| Variants | Easy's hint, 150% text (the cards stay whole; the narration scrolls), Reduce Motion's hover without the lift, Hard's countdown and "Hurry" | 03, 05, 07_*_results_and_variants.jpg; 08_consoles_hover_closeup.jpg |
| The panel's corner, logs | Every story start and end logs `ui_theme` and `video_panel_corner … ok=true`; no FATAL EXCEPTION or ANR after F33's fix | 09_theme_log.txt |

### Findings
- **F33. `VideoPlayerComponent.setMesh` releases the mesh it replaces (fixed).**
  - The first build cached a mesh per corner and set the lobby's back on leaving a story. It threw "You can't setMesh on a closed MeshResource", and the app crashed.
  - Each corner change now builds a new mesh. A replaced mesh is never set again, and a failed swap keeps the old corner.
- **F34. The console's glass hides what is level with it (fixed).**
  - A decoration drawn next to the panel showed only where it was outside the panel.
  - Lifted 2 dp in front with `offset(z)`, its layer clipped to its bounds, so the part outside went instead.
  - The decorations' layer is now laid out 32 dp past the console on every side, then lifted.
  - That layer took every click on the console; since 2026-10-26 the decorations are drawn level with it (F38).
- **F35. A screenshot can show part of the frame before the last change.**
  - A capture 2–3 s after a pick had the new narration but the card not yet flipped.
  - Waiting 8 s after a state change avoids it; Hard's countdown was captured in the device shell (F32).
- **F36. PICO's Compose (ui-text 1.2.5) doesn't set a variable font's weight from `Font(resId, weight)`.**
  - That overload passes empty variation settings, so Cinzel, IBM Plex Sans and JetBrains Mono would draw at 400.
  - `GenreFonts` uses the `variationSettings` overload, which this Compose marks `@ExperimentalTextApi` (opted in; stable in later Compose).
- **F37. A run's rules follow its story's difficulty, not the run's.**
  - `RunScript.of(story)` reads the story, so `run_difficulty` first only changed the label.
  - The override now starts the run on a copy of the story set to that difficulty.
  - A run saved under it is dropped on Resume (`difficulty_changed`), and a finished one counts in progress at that difficulty.

### Deviations
- **Blurred shadows and glows:** CSS blur has no Compose equivalent on PICO. The glows are drawn as gradients or fading rings, starting at half their color as a blur does, and the drop shadows under a hovered card are left out (they barely show on the dark panels).
- **Screen corners:** UI-08's one screen corner is now the theme's, and the video panel follows it.
- **Lobby fonts:** the mockups' lobby uses Bricolage Grotesque and Plus Jakarta Sans; the lobby keeps PICO's font (your decision).
- **Cards:** the mockups' index labels and "Pinch to choose" aren't shown; the cards stay centered (your decision; the app never showed "Pinch to choose").
- **Dimmed cards:** they keep the PRD's 40% (UI-10) rather than the mockups' 55%.
- **Variable fonts:** they use an API this Compose marks experimental (F36).

### Human checklist
- [ ] Export the design project (Share → Export → Project HTML → Project archive) into Downloads, so docs/ui/mockups gets the new pages and prop images.
- [ ] On the headset, in each genre:
  - hover a card (the lift, and fantasy's glow, sci-fi's inner glow, action's shadow);
  - check that the text reads well in your room;
  - check that the console's decorations sit in front of its glass;
  - check that the screen's border lines up with the video's corners.
- [ ] Say whether the lobby should get the mockups' lobby fonts later (Bricolage Grotesque, Plus Jakarta Sans).

## Console clicks in a genre theme (2026-10-26)

### Human report
- "Continue and Pause are not responding to my clicks", after the genre UI themes.

### Done
- **Cause (F38):** the console's decorations sat on a layer lifted 2 dp in front of it with `offset(z)` and laid out 32 dp past it (F34). That layer took every click and hover on the console.
- **Fix:** the decorations stay level with the console.
  - A node the console's size draws them around its edges (`genreOrnaments`).
  - The panel draws their part over it on its glass, after its frame, content and pause scrim (`genreOrnamentsOnPanel`); its clip keeps only that part.
  - `outset`, `UiConfig.ORNAMENT_Z_DP` and `ORNAMENT_MARGIN_DP` are gone.

### Checks — docs/evidence/console-clicks/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass (lint: 0 errors, 38 warnings, none in the changed files) | — |
| Design style | `verify-design-style.sh app/src --no-design-colors`, and once per genre with its whole palette: 0 errors, 0 warnings each | — |
| The decorations | The Sunlit Grove in the fantasy, sci-fi and action themes (`ui_theme`): the diamond and gold lines, the brackets and the slashes look as before, whole across the panel's edge | 01_consoles_decorations_level.jpg |
| A pointer click | In the sci-fi theme, Continue pressed on the emulator moved the run from the intro to scene 1, with no debug command between | 02_click_log.txt |
| Crashes | The app kept one pid; the crash buffer is empty | 02_click_log.txt |

### Findings
- **F38. A layer lifted with `offset(z)` takes the pointer from everything behind it (fixed).**
  - In PICO's Compose (foundation 6.1.9, ui 1.2.5), `offset(z)` makes its node a spatial hit-test target. `SpatialZOffsetModifierNode` extends `SpatialHittestConsumerNode`, whose collision is on unless an `enableSpatialHittestProvider(false)` below it turns it off.
  - The system's ray picks the frontmost hit-test layer, and the click goes only to the nodes in that layer (`LayoutNodeExt.findInputTargetNode` matches the layer's render node id).
  - So the decorations' layer, frontmost over the whole console, swallowed every click and hover there: Continue, Pause, the ability, the cards, the pause menu and the results. The lobby's console has no decorations, so the setup screens kept working.
  - The theme's checks drove the story with debug commands, which go around the pointer.
  - `Modifier.enableSpatialHittestProvider(false)` would keep the layer and turn its hit test off, but it's an experimental SpatialUI API. On a PICO device it throws unless the manifest sets `pico.spatial.use_experimental_api` to 1, and the 6.1 knowledge base names it only in the release notes (0.13.3). Drawing level needs neither.

### Human checklist
- [ ] In a fantasy, a sci-fi and an action story, on the emulator or the headset: click Continue, Pause, Resume, the ability, a card and a results button, and hover a card.

## Enchanted pine tree: fireflies (2026-10-26)

### Human request and decisions (2026-10-26)
- **Request:** "Can you add particle effects to the pine_tree? I want it to look enchanted, so I want to add small glowing orbs that move around the tree", with a reference image of an old tree at dusk with fireflies.
- **What PICO offers (SDK 6.1 docs, BOM 6.1.9):**
  - Particles come only from a Particle component made in Spatial Editor. It's packed into a `.bundle`, loaded with `AssetBundle.load` and `Entity.loadSuspend(scene, bundle)`, and then plays by itself.
  - Code can't create a working `ParticleComponent`, only change an existing one: `isEmitting`, the start color, the attractor and the vortex.
  - glTF can't carry a particle system, so Blender doesn't help.
- **Decisions:**
  - Real particles, made in Spatial Editor (you approved installing it, a 911 MB download).
  - A new catalog prop, `enchanted_pine_tree`: `pine_tree`'s model with the fireflies. Every other `pine_tree` stays plain.
  - The Editor's automation couldn't author particles (F39), so you built the Particle component in the Editor's window.

### Done
- **Spatial Editor:** 6.1.7, at `%LOCALAPPDATA%\PICO\sdk\6.1\editor\SpatialEditor`. Its project is `editor-asset/src/main/res3d/SpatialPackContent`, the managed default; its caches, settings and `Build/` output are ignored.
- **The effect (your work in the Editor):** scene `fireflies`, one node `Root/FireFlies` at (0, 0.55, 0) with a Particle component:
  - at most 48 particles, simulated and described in local space;
  - start size 0.025, start speed 0.03, lifetime 6 s;
  - 5 born a second, with a 6 s warm-up so the tree starts with fireflies;
  - born in a cylinder's volume (0.35 × 0.4 × 0.35), at any angle (180°);
  - noise on (strength 0.05, speed 1);
  - color over life from gold (1, 0.78, 0.30) to pale yellow (1, 0.95, 0.60), alpha 1 to 0.
- **The bundle:** `pico-cli editor pack` wrote `app/src/main/assets/fireflies.bundle` (2,505 bytes, Git LFS) and its scene list, `editor-asset/fireflies.scenes.json`. The pack's provenance holds this machine's paths, so it stays local.
- **Content format:** the catalog's optional `"effect": "<name>"` names bundle `<name>.bundle` and its scene `<name>` (`PropAsset.effect`). `ContentValidator` checks the name (`EFFECT_NAME`: lower-case letters, digits and underscores).
- **Catalog:** `enchanted_pine_tree`: 760 dp, half-width 0.37, `pine_tree.glb` (placeholder `PH_pine_tree.glb`), effect `fireflies`. No story uses it yet.
- **App:**
  - **`PropRenderer`:**
    - Templates are keyed by model file, so `pine_tree` and `enchanted_pine_tree` load the GLB once.
    - After the depth fit, a placed copy with an effect gets the effect's scene under its holder, so the effect takes the copy's place, yaw and scale.
    - Each bundle loads once per renderer, off the main thread (`prop_effect_bundle`). Each copy loads its own scene (`prop_effect asset slot effect particles emitting`). A missing bundle or scene logs `prop_effect_missing`, and the prop stands without it.
    - The particles emit unless the run is paused or Reduce Motion is on (`prop_effect state=on|off count`). A running PICO effect can't be frozen, so a pause lets its particles die out, and Resume starts it again.
    - The effects leave with their props. A bundle is closed only once no scene load from it is running.
  - **Build:** `noCompress` adds `bundle`, as `pico-cli app bundle verify` requires.
  - **Debug:** `prop_swap <from>:<to>|none` stands one catalog asset in place of another in the prop sets placed next. `dump_state` adds `effects` and `prop_swap`.
- **Content editor:**
  - **Props tab:** each prop's effect, set or cleared from the bundles in `app/src/main/assets` (Set effect).
  - **Checks:** `--check` fails on an effect whose bundle is missing or whose name breaks `EFFECT_NAME`, which `kotlin_facts` reads from ContentValidator.kt.
  - **Shared models:** the listing names the props that share a model file, and a new width updates them all. Deleting a prop, or going back to its placeholder, keeps a file another prop still uses.
  - **3D preview:** the legend notes the effect. The preview doesn't draw PICO particles.
- **Tests:**
  - `:core`: a validator and a codec test, and `PropFilesTest` checks every effect has its bundle.
  - Editor: 179 (174 before).

### Checks — docs/evidence/fireflies/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass; the editor suite's 179 pass; `serve.py --check` passes | — |
| The APK | `pico-cli app bundle verify`: "Verified 1 uncompressed AssetBundle entry" | — |
| Placed (emulator, The Sunlit Grove with Aldric, `prop_swap pine_tree:enchanted_pine_tree`) | The bundle loaded once, and each of the three enchanted trees got the effect (`particles=1 emitting=true`); `dump_state` shows `effects=on,3` | 01_sunlit_grove_enchanted_trees.png, 03_effect_log.txt |
| Pause and Reduce Motion | Pause stopped the emitting and Resume started it again; Reduce Motion on stopped it and off started it (count 3 each time) | 02_paused_fireflies_gone.png, 03_effect_log.txt |
| Leaving, and plain trees | Exit story: the engine removed the three particle components, and `dump_state` shows `effects=on,0`. After `prop_swap none` the story placed plain pine trees, reusing the template | 03_effect_log.txt |
| The look | The fireflies are faint gold specks, about 1.5 cm on these trees (F42) | 04_canopy_closeup_2x.png |
| Crashes | The app kept one pid; no FATAL EXCEPTION or ANR; only the audio and video player errors seen before | 03_effect_log.txt |

### Findings
- **F39. Spatial Editor 6.1.7's automation can't author particles.**
  - Its MCP tools cover models, materials, scenes, packing, Sketchfab search and custom data components, and its script API has no particle functions.
  - The managed workflow reached the scene plan, then its worker failed twice (`WORKFLOW_WORKER_RESUME_FAILED`), so the run was cancelled. Its live protocol also differs from the plugin's `contracts.md`: the first handoff is a SceneGenerationSpec, and submissions go through `resume_editor_workflow`.
  - So particles are set by hand in the Editor's window, and CLAUDE.md has the pack command.
- **F40. `pico-cli editor pack` needs the Editor's window closed.**
  - While the window is open, the pack fails: the project is "being used by an Editor whose ownership cannot be verified". `stop_editor` saves the scene and closes the window.
  - Without `--output-path` it writes into the project's `Build/`. With it and `--sidecar-dir`, the bundle goes into the app's assets and the scene list into `editor-asset/`.
  - Every pack outside a managed workflow run warns `UNMANAGED_EDITOR_PACKAGE`.
- **F41. `AssetBundle.isValid()` can't be called from Kotlin.**
  - It's in the SDK's bytecode, but the Kotlin compiler reports it as unresolved.
  - `PropRenderer` drops a bundle from its map when it closes it, so every bundle in the map is open.
- **F42. The fireflies barely show on the emulator.**
  - A start size of 0.025 comes to about 1.5 cm on a 760 dp tree (scale 0.6), and additive gold adds little over the bright room behind it.
  - A 4 s recording didn't show them at all, so it isn't kept.
  - Size, blending and texture can't be changed from code, only in the Editor, followed by a new pack.

### Deviations
- **The recipe:** the plan's fireflies were 0.012–0.025 units, lived 3–6 s, faded in and out, and used a soft glow texture with additive blending. Yours are a constant 0.025, live 6 s, start fully opaque and fade out, and use the renderer's defaults.
- **The handoff:** the plan's managed workflow run, with its review and packing, became your Editor work and an unmanaged pack (F39, F40).
- **Sidecars:** `fireflies.scenes.json` sits in `editor-asset/`, not beside the bundle, so it stays out of the APK. The provenance stays local.
- **Checks:** `validate.py` doesn't check the catalog, so the effect's checks live in the editor's `props.py`, which `--check` runs.
- **PRD §6.6:** props were static models. The catalog gains an optional `effect`; the other prop rules are unchanged.

### Human checklist
- [ ] Decide whether the fireflies should be easier to see. If so, I open the Editor's window and you change, then save:
  - Start Size: Random Between Two Constants, 0.05 and 0.09;
  - Rendering: Enable Renderer, Blending Mode Transparent (or keep Add, which glows only against darker surroundings);
  - an alpha key of 1 at 20%, for a fade-in.

  Then I pack, build and check again.
- [ ] Place `enchanted_pine_tree` where you want it (in the content editor, a story's or the lobby's props). Until then, `prop_swap pine_tree:enchanted_pine_tree` shows it in The Sunlit Grove.
- [ ] On the headset: the fireflies in your room, a pause and Reduce Motion.

## Room props in Full Space (experiment, branch `room-stage-props`, 2026-10-26)

### Human request and decisions (2026-10-26)
- **Request:** "create a new branch so we can try making the props of each adventio story use a RoomStage set to Full space with the Mixed (Passthrough) style so the props can show up around the room instead of just existing around the users screen".
- **After the spike:** "props that were placed around the room do not go away when the story is exited". Leaving a story now closes the room.
- **After the first layout ("Around you"):** "We must keep the props in the direction of the video screen. The props should not be behind the user", with a sketch: props around and behind the screen, and beside you a little ahead.
- **Placement:** "The system should be flexible, content editor should allow me to edit the placement and rotation. The objects should not require to "Face the screen" the should need to be in the direction of the screen or basically around it to improve immersion".
- **Your choices:**
  - every prop the same size, 2.5× its size around the window (a pine is 1.52 m);
  - only a story's own props go to the room; the lobby's stay around the window;
  - the editor gets a top-down view and a Room mode in its 3D preview.

### Done
- **Containers:**
  - `mainApp` declares a Stage `room` (`RoomConfig.STAGE_ID`) beside the theater window.
  - Begin story and Resume open it in Full Space with `StageStyle.Mixed` (passthrough), through the window's `SpatialNavigator`.
  - The story ending closes it with the top-level `closeStage()`: Exit story, the results' routes back to setup, or a closed window. Closing the Stage removes everything in it.
  - Restart, Play again and Try again keep it. The lobby stays in the Shared Space.
- **The room's lifecycle (`RoomStageMachine`, `:core`):** a pure reducer from OFF through OPENING, OPEN, REFUSED, ERROR, CLOSING to CLOSED.
  - While the room opens, the story's props wait (`RoomConfig.HOLD_MS`) so they appear once.
  - A refused or failed opening, or the system closing the room, puts them around the window.
  - It also handles stale answers and a reopen while closing.
- **Content format:** a story prop may have `"room": {"x", "z", "yawDeg"}` after its `yawDeg` (`RoomSpot`):
  - x is meters right of the screen's center line, z meters from the screen toward you (negative is behind it);
  - yawDeg is the turn, where 0 faces you, as the screen does;
  - nothing turns props toward you any more.
- **Default spots:** a prop without a spot stands at its slot's default spot (`RoomConfigCore.defaultSpot`), turned by its window yaw:

  | Slot | Default spot (x, z) |
  | --- | --- |
  | Flank | (±1.45, 0.10), beside the screen |
  | Outer | (±2.0, −1.0), behind it and out to the sides |
  | Front | (±1.3, 1.35), beside you, a little ahead |

  Since 2026-10-26 the Sunlit Grove has five spots of its own and Rukul's Wrath six; the other four stories use the defaults.
- **Validation (`ContentValidator`, mirrored by the editor's `validate.py`):**
  - |x| ≤ 4 m;
  - z ≥ −4 m;
  - z ≤ 1.45 m: 0.3 m ahead of where you stand, 1.75 m from the screen;
  - lobby props have no spot.
- **`RoomPlanner`:**
  - It stands each prop on the floor at the window's floor point + x along the window's right + z along its facing, turned by the window's yaw plus the spot's.
  - Its size is its window height × `RoomConfig.SCALE`.
  - Wherever PICO opened the window, it keeps each prop 0.3 m ahead of you, then pushes it out to keep 0.5 m clear of you.
  - `blocksPanels` flags a prop the window would draw over (F45).
- **`RoomSession`:**
  - It measures where the window stands: its anchor entity, converted through the room's root into Stage space, checked by `RoomPlanner.theaterPose`.
  - It reads the pose once the Stage has lined up (F43): no sooner than 1.5 s after the room is ready, then until two measured samples agree.
  - It re-reads the pose every 2 s and stands the props again if the window moved more than 5 cm.
  - **Fixed in this pass:** two fallback samples used to count as agreeing, because the fallback is a constant pose. One opening settled on the fallback and stood its props there until the watcher moved them 2 s later. Now only measured window samples settle.
- **`PropRenderer`:**
  - It stands a set on a host (`PropHost.Window` or `PropHost.Room`) as a layout plans it (`PropLayout`).
  - The window's placement, depth fit and logs are unchanged.
  - Swings and effects work in the room, with pause and Reduce Motion as around the window.
- **Debug:**
  - `room_props <on|off>`, `room_scale <f>`, `room_replace` and `room_fail <not_allowed|error|none>`.
  - `dump_state` adds `space`, `room`, `props_space`, `room_props`, `room_swing`, `room_effects`, `room_pose`, `room_enabled` and `room_scale`.
  - `props_placed` adds `space=room`, `spots=<own>/<count>`, `scale`, `pose` and `blocked`.
- **Content editor:**
  - **Room card (Stories tab):** a plan of your floor from above, on a 0.5 m grid: the screen, you 1.75 m away, the line props stay ahead of, and the wedge the window draws over.
    - Drag a prop to move it or its handle to turn it, type x, z and yaw, or press Default. Dragged spots are rounded to the centimetre and the degree.
    - A prop at its default spot is drawn dashed.
    - Warnings: the window draws over it, it overlaps another prop, or it's so near you that the app moves it.
  - **3D preview, Window/Room switch:** Room stands the story's props on an open floor at their spots and the room's size, uncut, with the same marks.
  - **Code and tests:** `static/js/room_math.js` mirrors `RoomPlanner` (no imports); `kotlin_facts` reads `RoomConfigCore.kt` and `RoomConfig.SCALE`.
- **Tests:**
  - `:core`: 31 new (`RoomPlannerTest`, `RoomPlannerAllStoriesTest`, `TheaterPoseTest`, `RoomStageMachineTest`, plus a validator and a codec case). `RoomPlannerAllStoriesTest` stands every story with its spots and with the defaults, the window 1.2–3.5 m away: on the floor, ahead of you and clear of you; the defaults block nothing and don't overlap.
  - Editor: 191 (179 before). `test_room_math.py` runs `room_math.js` in node against `RoomPlannerTest`'s cases.

### Checks — docs/evidence/room-props/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass: 209 `:core` and 14 `:app` tests; lint 0 errors, 38 warnings, none in the room code. The editor suite's 191 pass; `serve.py --check` passes | — |
| Design style | `verify-design-style.sh app/src --no-design-colors`, and once per genre with its whole palette: 0 errors, 0 warnings each | — |
| The spike | The Stage opens from a debug command in 160 ms and the window stays in the foreground. The window's pose converts into the Stage (1.75 m ahead, facing you). The window draws over nearer Stage content, and the video keeps playing. The Stage closes and reopens at once, and leaving a story closes it | spike/01–04 |
| Default spots | The Sunlit Grove's pines, and Rukul's Wrath's bell towers, beside the screen in your room, none behind you | 01_default_spots_grove.jpg, 02_default_spots_castle_bells.jpg |
| Own spots (a temporary debug build of the Sunlit Grove with six spots made in a scratch copy of the editor; the repo's content is unchanged) | All six stand where set (`spots=6/6`, `blocked=0`): each `prop_bounds` center is its spot moved into the room | 03_explicit_spots_grove.jpg, 04_explicit_spots_log.txt |
| The settle fix | Before it, the first opening settled on the fallback (`reason=height`), and the watcher moved the props 2 s later. After it, five openings settled on the window in 1552–1609 ms | 04_explicit_spots_log.txt, 13_fallbacks_and_size_log.txt |
| The editor | The Room card: drag, turn, type, Default, the server's errors on the fields, the warnings, and Save (`room` after `yawDeg` in both copies, byte-identical). Room mode: top, eye and side views, matching the emulator's view of the same spots. In the browser pane, on a scratch copy | 05–10 |
| Restart and the results | The room stays through Restart and a lost run's results. The results' Lobby closes it, and the lobby's props come back around the window | 11_restart_results_log.txt |
| Motion in the room | Rukul's Wrath's two bells swing in the room during the intro, stop on pause, start on Resume, and settle with Reduce Motion. The Sunlit Grove's fireflies (`prop_swap pine_tree:enchanted_pine_tree`) go off on pause and on with Resume on all three trees. Exit closes the room | 12_motion_in_room_log.txt |
| Fallbacks and size | `room_fail not_allowed` leaves the story's props around the window, and `room_props off` works as on `main`. `room_scale 1.5` and back to 2.5 stand the room's props again in 37 and 21 ms | 13_fallbacks_and_size_log.txt |
| Memory | TOTAL PSS 321,071 KB with the room open (the first runs), and 361,283 KB after a Restart; around the window it was 257,024–259,241 KB (Phases 2 and 4) | 11_restart_results_log.txt |
| Crashes | No FATAL EXCEPTION or ANR; `pico-cli app watch-crash` saw none after the runs | 11, 13 |

### Findings
- **F43. The Stage lines up with you late.**
  - Right after the room opens, converting the window's anchor into the Stage reads the Stage's frame from before it lined up with you.
  - In the spike that lasted up to 1.15 s, with the window turned 23° and too low: (−0.992, 0.514, −1.221) facing (0.392, 0.920).
  - Today one opening still read a pose below 0.2 m off the floor 1.5 s after the room was ready.
  - So `RoomSession` waits, samples until two measured poses agree (at most 3 s), and keeps watching for a move.
- **F44. In a Stage, `getVisualBounds(null)` comes back in the Stage SpatialView's own frame, not the Stage's.**
  - Add the room root's origin, (−0.512, 0.288, 0.256) on the emulator, to get Stage meters. `PropHost.Room` converts its bounds back.
- **F45. The window draws over room content even where that content is nearer to you.**
  - A prop between you and the screen or the console disappears behind the window's 2D layers where they overlap.
  - So the editor shades that wedge and warns, and `props_placed` counts `blocked` props. The defaults block nothing.
- **F46. Every room opening loads its models cold: 7.9–10.1 s on the emulator before the props appear.**
  - The room's renderer, and its template cache, come and go with the Stage. The window's renderer keeps its templates, so with the room off the props stood in 75 ms.
  - A template cache shared by both renderers would remove most of the wait.
- **F47. The room costs memory:** 321–361 MB PSS with the room open, against about 258 MB around the window.

### Deviations
- **PRD D-02, D-03, §5.4 and SP-06:** these keep Adventio in the Shared Space with no Stage or Full Space, and nothing outside the windows' bounds. On this branch a story opens a Full Space Stage and stands its props outside the window. The lobby and a story whose room is refused or switched off keep the PRD's behaviour.
- **The window-box rule (CLAUDE.md, F24 and `PropPlanner.depthFit`):** it applies only around the window. Room props have no box.
- **PRD §6.6:** props stood in the window's six slots. A story prop gains an optional `room` spot, and in the room it is 2.5× its window height, so up to 2.15 m (860 dp).
- **Not on the branch:** a room for the lobby, and a cache shared between the two renderers (F46).

### Human checklist
- [ ] Place each story's props in the Room card (Stories tab of the content editor), or keep the default spots. The Sunlit Grove and Rukul's Wrath have spots; the other four use the defaults.
- [ ] Close the theater window mid-story while the room is open (its close button, on the emulator or the headset): the room should close, its props go, and the lobby come back. I can't press the system's close button from here.
- [ ] On the headset, in Full Space with passthrough:
  - the props on your real floor, toward the screen and none behind you;
  - move the window and see them follow within about 2 s;
  - see whether 2.5× feels right, and how long the props take to appear (F46).
- [ ] Decide whether to merge the branch: the PRD deviations above, the memory (F47) and the load time (F46).

## Voice narration (branch `feature/sergio/narration`, 2026-10-27)

### Human request and decisions (2026-10-27)
- **Request:** "I want to add narration to this project and support .mp3 files of voice", with the Sunlit Grove's five tracks (`sg_intro_voice`, `sg_s1_intro`, `sg_s2_intro`, `sg_s3_intro`, `sg_outro`; MP3 128 kbps 44.1 kHz stereo, 17–20 s). "The narration should not loop after it's played and if the player chooses continue the current track should be paused".
- **Your choices:**
  - a card pick stops a scene's voice, as Continue stops the others;
  - a Narration setting, on by default;
  - every console text with a clip can have a voice: the intro, each scene's situation, each choice's outcome and the epilogue;
  - the content editor manages the files, in its Clips tab.

### Done
- **Files:** `app/src/main/assets/voice/<storyId>/<clip name>.mp3`, named like the clips. Your five are `intro`, `s1`, `s2`, `s3` and `epilogue` of `fantasy-sunlit-grove`. They're in Git LFS (`.gitattributes`) and stored uncompressed in the APK (`noCompress += "mp3"`).
- **Which text has which track (`NarrationBeats`, `:core`):**

  | Phase | Track | Ends by |
  | --- | --- | --- |
  | INTRO | `intro` | Continue |
  | PRESENT, CHOOSE | the scene's id (its situation) | a card pick |
  | SAFE, DANGER, LOST | the chosen option's id (its outcome); DANGER into LOST keeps it | Continue (SAFE), the rescue |
  | EPILOGUE | `epilogue` | Continue |
  | FLIP, RESCUE, WON, IDLE, ABANDONED | none | — |

- **Playback (`NarrationControl`, `:core`):**
  - A track starts when its text appears, plays once and stays finished; a change of track stops the old one.
  - The run's pause (the pause menu, or the window going to the background) pauses it, and Resume continues it.
  - Restart, Exit, the results' routes back to setup and a closed window stop it; a resumed run starts its scene's track again.
  - Narration off stops it; on again plays the current text's track from its start.
- **Player (`:app`):**
  - `MediaPlayerNarrationPlayer` (`data/audio`): Android's MediaPlayer, non-positional, never looping, one player for the app so two voices never overlap.
  - Why not PICO's audio components: PICO's 6.1 docs ("Choose the right audio API") send audio that needs no spatial processing to the native players. `ChannelAudioComponent` only adds the SDK's mixer groups, which we don't use.
  - `VoiceLibrary` indexes `voice/` on IO with exact names. `StoryDirector` applies the narration after every step, beside the swing, and stops it on `dispose`.
- **Setting:** "Narration · A voice reads the story aloud" under Sound in Settings, saved as `narration` in `adventio_prefs`.
- **Debug:** `narration <on|off>` (saved). `dump_state` adds `narration_on` and `narration=<track>,<preparing|playing|paused|finished>,<pos_ms>`.
- **Events:** `narration_play`, `narration_started` (with the prepare time and duration), `narration_finished`, `narration_stopped track reason pos_ms state` (reasons `continue`, `choice`, `next`, `exit`, `off`, `run_ended`), `narration_paused`, `narration_resumed`, `narration_missing` (once per track) and `narration_error`.
- **Content editor:**
  - **Clips tab:** each tile has a Voice row: Add/Replace voice… (or drop an `.mp3`), a player with its length, and Remove voice.
  - **Rules:** a story's deletion and a choice's removal take their voices to the trash on Save; strays in `voice/` are unused media.
  - **Checks:** `--check` and `tools/clips.py check` count voices and fail on an unreadable MP3 or a wrong letter case.
  - **Reader:** `mp3probe.py`, standard library only.
- **Tests:**
  - `:core`: 9 new (`NarrationTest`, which replays fixture runs as `StoryDirector` does, and `VoiceFilesTest` over the real `voice/`).
  - Editor: 199 (191 before).

### Checks — docs/evidence/narration/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass (lint 0 errors, 38 warnings, none in the new code); the editor suite's 199 pass; `serve.py --check` passes ("voices: 5 of 81 beats"); `clips.py check` lists the five voices | — |
| Design style | `verify-design-style.sh app/src --no-design-colors`, and once per genre with its whole palette: 0 errors, 0 warnings each | — |
| The setting | The Narration toggle under Sound, on | 01_settings_narration.jpg |
| A winning run | The intro played once (17,319 ms) and stayed finished while its clip looped. Continue started s1, which the pause menu paused at 11,703 ms and Resume continued from 11,714 ms. A card pick stopped s3 mid-track (`reason=choice`). The background paused s2, and the foreground resumed it. Outcomes without a voice stayed silent, logged once each. The epilogue played, and Continue to the results stopped it | 02_win_run_log.txt |
| Stops | Continue stopped the intro at 8,546 ms and s1 started 97 ms later. Restart stopped the old run's track (`run_ended`). The setting off stopped it, and on again played the intro from its start. Exit stopped it. A run killed in scene 1 and resumed played s1 from its start | 03_stop_cases_log.txt |
| The editor | In the browser pane, on a scratch copy: the five tracks with their lengths (17.3–20.2 s) play in the tile. Remove voice moved s2.mp3 to the trash, and an upload put it back byte for byte | 04_editor_voice_tile.jpg |
| Crashes | No FATAL EXCEPTION, ANR or `narration_error`; `watch-crash` saw none | — |

### Findings
- **F48. A track starts 75–420 ms after its text** (MediaPlayer's prepare on the emulator, from the APK). The first track after a launch is the slowest.
- **F49. Debug commands arrive about 6–7 s apart on the emulator** (`pico-cli shell am broadcast`), so the checks drive stops by command, not at exact times.

### Deviations
- **PRD D-02, D-27 and AUD-03:** these exclude voice-over and any audio besides the clips' and the sound effects. Narration is your decision.
- **SP-06:** kept. Only the theater speaks, only while a run is active and in the foreground.
- **Clip audio:** still muted (P2-D5).

### Human checklist
- [ ] Listen on the emulator or the headset. I checked the timing by logs, not by ear: Continue and a card pick cut the voice, the pause menu pauses it, and nothing loops.
- [ ] Add voices for the other stories and for the outcomes in the Clips tab (drop an `.mp3` on a tile).
- [ ] On Hard, a scene's 18–20 s voice runs against its 20 s choice timer; decide whether that's fine.

## Room-only props: up to 16 a story (branch `feature/sergio/room-only-props`, 2026-10-28)

### Human request and decisions (2026-10-28)
- **Request:** "I need you to allow for more props to be placed around the room. Ideally the content editor can adjust the number of pops an individual story could use. Basically from there I can decide if Sunlit grove could have 6 or even 12 props".
- **Why a new kind of prop:** the six slots are places around the theater window, used when a story plays there (the room refused or switched off). They can't multiply, so the extra props stand only in the room.
- **Your choices:**
  - up to 16 props a story;
  - the Props card keeps the six window slots, and the Room card gets **+ Add prop** for the rest, each with a model, a spot, a turn and Remove;
  - in the room the props appear one by one as each loads; around the window the set appears together, as before.

### Done
- **Format:** a story prop without a `slot` is room-only: it needs a `room` spot, for example `{"asset": "pine_tree", "room": {"x": -2.6, "z": -2.2, "yawDeg": 20}}`, and stands only in the room. Slotted props work as before. `PropRef.slot` is optional.
- **Labels:** logs and the editor call a prop by its slot, or `ROOM_<k>` for the k-th room-only prop in the story's list (`propLabel`), so adding or removing a slotted prop doesn't renumber them. The editor shows them as "Room prop k".
- **Rules (`ContentValidator`, mirrored by `validate.py`):**
  - a story has at most `MAX_STORY_PROPS` (16) props;
  - a slot, when given, is one of the six and used once;
  - a prop without a slot needs a room spot, which keeps the spot limits;
  - the lobby keeps at most `MAX_WINDOW_PROPS` (6, one per slot), each with a slot and none with a spot;
  - errors name the prop's index (`props[6].room`), not its slot.
- **Planners:** `PropPlanner` skips room-only props, so around the window only the slotted props stand. `RoomPlanner` stands every prop that has a spot. `PropPlacement` gains the prop's index and label, and its slot is null for a room-only prop.
- **`PropRenderer`:**
  - In the room each prop fades in as soon as it stands, and a swinging prop joins the swing's current state then (`PropLayout.appearEach`). Around the window the set fades in together, as before.
  - The model cache keeps its budget of 8 between sets, but never evicts a model the set it's placing uses, so a story with more than 8 model files loads each once.
  - Its logs use the label. `props_placed` adds `skipped=` (props the layout doesn't stand: the room-only ones around the window) and `appear=each|all`, with `first_ms=` in the room.
- **Content editor:**
  - **Room card:** **+ Add prop** with a model picker adds a room-only prop at a free spot (`room_math.js` `freeSpot`). It looks on rings around the screen's foot from 1.5 to 4 m: beside the screen first, then behind and ahead, starting on the side with fewer props. A spot must keep the spot rules, stay out of the window's middle column (`inPanelColumn`: the wedge the window draws over, and the area the screen and console hide behind them), need no push from you, and keep 0.1 m from every prop; failing that, it takes the roomiest.
  - **Room card rows:** the slotted props first, then the room-only ones, each with a model picker, x, z, yaw and Remove. A count line ("16 of 16 props: 6 in window slots, 10 only in the room"). At 16, Add and the Props card's empty slots are disabled, with the reason.
  - **Props card:** "Props around the window (6 slots)", with a hint about the Room card.
  - **3D preview:** Window mode stands the slotted props and says how many more stand only in the room; its log lines add `skipped=`. Room mode stands them all.
  - **Props tab:** a room-only placement shows as `ROOM_<k>` with "—" for fit and top, and counts in the story's triangles.
  - **Problems:** a prop's path reads "Left flank prop" or "Room prop 2".
  - **Facts:** `kotlin_facts` reads `MAX_STORY_PROPS` and `MAX_WINDOW_PROPS` (replacing `MAX_PROPS`) and refuses to start unless the window cap is the slot count and the story cap is at least that.
- **Tests:**
  - `:core`: 222 (218 before): room-only props in the validator, the codec and both planners; the all-stories tests count only slotted props around the window and check the default spots for slotted props.
  - Editor: 206 (199 before): the rules, the Props tab's room rows and triangles, the facts' cap check, and in node the labels, the panel column and `freeSpot` (ten props added to the Sunlit Grove's six keep every rule and alternate sides).

### Checks — docs/evidence/room-only-props/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` pass on the repo's content: 222 `:core` and 14 `:app` tests; lint 0 errors, 38 warnings, none in the changed files. They pass too with the temporary 16-prop Sunlit Grove below in the assets, where the all-stories tests stand it in the room. The editor suite's 206 pass; `serve.py --check` and `clips.py check --all` pass | — |
| Design style | `verify-design-style.sh app/src --no-design-colors`, and once per genre with its whole palette: 0 errors, 0 warnings each | — |
| The editor | In the browser pane, on a scratch copy: + Add prop ten times on the Sunlit Grove, with ten models. The spots alternate sides and none draws a warning. At 16, Add and the empty window slot lock, saying why. A z of 2 shows its error on the row. Remove renumbers the room props. Window mode stands 6 and says 10 more stand only in the room (`props_placed count=6 skipped=10 moved=5`); Room mode stands 16. Save writes `{"asset", "room"}` to both copies, byte-identical. The Props tab lists `ROOM_1` with "—", and the Grove's triangles become 196,072 | 07–09 |
| The room, 16 props (a temporary debug build of that Sunlit Grove: 6 slotted, 10 room-only, 13 model files; the repo's content is unchanged) | `props_placed space=room count=16 skipped=0 spots=15/16 blocked=0 appear=each first_ms=2686 ms=12021`, and 2271 and 11258 on the next opening. `prop_bounds` names ROOM_1 to ROOM_10. Each of the 13 files loaded once: nothing was evicted with more files than the cache's 8 | 01, 02, 04 |
| Again, and motion | `room_replace` stood all 16 again in 76 ms (the first at 7 ms) without loading a model. The three firefly pines went off on pause and with Reduce Motion, and on again after. With `prop_swap lantern_post:bell_tower` and `swing_during intro`, ROOM_8's bell started swinging as it stood (`prop_swing state=start count=1` before `props_placed`) | 05 |
| The room refused | `room_fail not_allowed`: the six slotted props stand around the window, `props_placed count=6 skipped=10 moved=5 appear=all`, the line the editor's preview gave | 03, 06 |
| Memory | TOTAL PSS 287,346 KB with the 16 props in the room, and 317,699 KB on the next opening; the 6-prop room measured 321,071–361,283 KB on 2026-10-26 | — |
| Crashes | No FATAL EXCEPTION or ANR, and no Adventio entry in the crash buffer. The real build, installed afterwards, launches with all six stories | — |

### Findings
- **F50. A full room fills in 11–13 s on the emulator.** The first prop appears after 2.3–2.7 s and the rest one by one, as their models load, one after another and cold on every opening (F46). With 6 props the room appeared all at once after 7.9–10.1 s.
- **F51. One emulator screenshot of the room caught the screen black** while the log had the clip looping normally; two captures a few seconds later showed it playing. It's the screenshot lag (F35), not the room.

### Deviations
- **PRD D-16, FR-21 and SP-05:** a story lists up to 6 props in the six named slots around the screen. Now a story has up to 16; the ones past its slotted props have no slot and stand only in the room. FR-21's rule becomes at most 16 props, slots unique when given, and a room spot for a prop without one.
- **PERF-06:** at most 6 props a story and 60k triangles. Up to 16 now, each counting in the story's triangles; three stories were already over 60k (the Sunlit Grove 177,767).
- **The lobby** keeps the PRD's rules: up to 6, one per slot.

### Human checklist
- [ ] Add props to the Sunlit Grove, or any story, with + Add prop in the content editor's Room card, then move them. The repo's content is unchanged.
- [ ] On the headset, judge how long a room of 12–16 props takes to fill (F50), and the frame rate.
- [ ] Triangles: each room-only prop adds its model's to the story's total (PERF-06), and each enchanted pine runs its own fireflies.
- [ ] Decide whether to merge the branch.

## Story scores (branch `feature/sergio/story-music`, 2026-10-28)

### Human request and decisions (2026-10-28)
- **Request:** "I want the stories to also play different scores, Stone Against Sky should be for castle defense and the other for sunlit groove. I should be able to set those songs from the content editor", with two tracks: `Stone_Against_Sky.mp3` (3:00) and `Beneath_the_Ancient_Boughs.mp3` (2:58), MP3 192 kbps 44.1 kHz stereo, about 4.3 MB each.
- **Claude's defaults (you didn't pick these; say if you want them changed):**
  - the score loops under the whole run, from the intro through the results, and leaving the story fades it out; Restart, Play again and Try again keep it playing;
  - it sits under the narration: 50% on its own, dipping to 18% while a voice reads;
  - a Music setting under Sound, on by default;
  - scores are one folder that every story picks from, so stories can share one.

### Done
- **Files:** `app/src/main/assets/music/<name>.mp3`, in Git LFS (`.gitattributes`) and stored uncompressed (`mp3` was already in `noCompress`). A story names its score in `"music"`, after `swingDuring` (`Story.music`); a story without one is silent. Names are lower-case letters, digits and underscores (`ContentValidator.MUSIC_NAME`), the exact names AssetManager needs.
  - `stone_against_sky` is Rukul's Wrath's, `beneath_the_ancient_boughs` the Sunlit Grove's; both files are byte for byte the ones supplied.
- **When it plays (`MusicMoments`, `MusicState`, `MusicControl` in `:core`):**
  - Every phase from INTRO to WON or LOST has the score; IDLE and ABANDONED don't. So it starts with the intro, plays through the flip, the rescue and the results, and an exit stops it.
  - The run's pause (the pause menu, or the window in the background) pauses it, and Resume continues it.
  - `StoryDirector` applies it after every step, beside the narration, and stops it in `dispose`: the results' routes back to setup and a closed window.
  - Music off stops it; on plays it again from its start.
- **Player (`:app`):**
  - `MediaPlayerMusicPlayer` (`data/audio`): Android's MediaPlayer, looping, non-positional, one for the app. PICO's 6.1 docs ("Choose the right audio API") give application-wide background music to the native players when it needs no SDK mixer.
  - Fades (`MusicConfig`, cosine-eased steps on Main): in over 1.5 s when a score starts, out over 1.2 s when it stops, 0.25 s before a pause, 0.4 s back after a resume.
  - It dips from `VOLUME` 0.5 to `DUCKED_VOLUME` 0.18 while the narration speaks: `NarrationPlayer.speaking` is true while a voice plays. A score that starts under a voice fades in straight to the dipped level.
  - Restart, Play again and Try again dispose the old run just before the new one starts the same score, so the player keeps it: the stop's fade is cancelled and the new run takes it over where it is (`music_kept`).
  - `MusicLibrary` indexes `music/` on IO with exact names; a story whose score has no file stays silent (`music_missing`, once).
- **Setting:** "Music · Each story plays its own score" under Sound in Settings, after Narration, saved as `music` in `adventio_prefs`.
- **Debug:** `music <on|off>` (saved). `dump_state` adds `music_on` and `music=<track>,<preparing|playing|paused|stopping>,<pos_ms>,<volume %>`.
- **Events:** `music_play`, `music_started` (the prepare time, the length and the starting volume), `music_kept`, `music_paused`, `music_resumed`, `music_duck on volume`, `music_stopped track reason pos_ms state` (reasons `exit`, `off`, `run_ended`), `music_released` (when the fade ends), `music_missing`, `music_error`.
- **Content editor:**
  - **Music card** (Stories tab, after Setting): the story's score from the folder's scores, or none, with a player and its length, bitrate and size. **Add a score…** (or an `.mp3` dropped on the card) uploads it as `music/<name>.mp3`, its name made from the file's (`Stone_Against_Sky.mp3` → `stone_against_sky`), and picks it; a score of that name is replaced after a confirmation, the old file to the trash. Save writes the pick.
  - **The folder's scores** under the pick: each with the stories that use it (unsaved picks included). A score no story uses can be deleted (to the trash); the server refuses one a saved story uses. A file there that no story can name is listed with Move to trash.
  - **Rules:** `validate.py` mirrors `MUSIC_NAME` (read from `ContentValidator.kt` by `kotlin_facts`) and refuses a score that isn't in the folder. `--check` counts the scores, fails on an unreadable MP3 or a misnamed file, and warns about a score no story uses.
  - **Server:** `GET /api/music`, `POST /api/music/add` and `/api/music/delete`, and `/music/<file>` for the player.
- **Tests:**
  - `:core`: 234 (222 before): `MusicTest` replays fixture runs as `StoryDirector` does (a win, a loss, the pause, an exit, Music off and on, a story without a score, a restored run); `MusicFilesTest` checks the real `music/`; the validator and the codec check `music`.
  - Editor: 218 (206 before): adding, replacing, naming, picking and deleting scores, the checks, strays, the field order, the rules, the facts and the `/music/` route.

### Checks — docs/evidence/story-music/
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `testDebugUnitTest :core:test :app:lintDebug :app:assembleDebug` pass: 234 `:core` and 14 `:app` tests; lint 0 errors, 38 warnings, none in the changed files (the three in `strings.xml` are older). The editor suite's 218 pass; `serve.py --check` passes ("music: 2 scores; 2 of 6 stories have one") | — |
| Design style | Not run: its script comes with `pico-cli setup --scope local`, which hasn't been run on this Mac clone. The Settings row reuses `ToggleRow` and string resources, with no new colors or sizes | — |
| The editor | In the browser pane, on the real content: the two files went in through the card's own calls (`/api/uploads`, then `/api/music/add`, with curl), and each story picked its score in its Music card. Save added one `"music"` line to each story, both copies identical. A generated 2 s MP3 dropped on Red Dust Relay's card was added as `test_drop_score` and picked, then unpicked and deleted from the list (to the trash); Revert dropped the edit | 01, 02 |
| Rukul's Wrath | `music_started` 655 ms after Begin (180,166 ms long, volume 0.50), playing at 6,265 ms. The pause menu paused it at 33,364 ms and Resume continued it at 33,720 ms. Restart kept it: `music_stopped reason=run_ended`, then `music_kept state=stopping` 4 ms later, and it was playing at 39,399 ms. Music off faded it out (`music_released` 1.2 s later), and on played it from its start. Exit faded it out | 04 |
| The Sunlit Grove | The intro's voice and the score started together, and the score faded in under the voice at 18%. When the voice ended (17,319 ms) it came back to 50%. The window in the background paused it, and the foreground resumed it. Scene 1's voice dipped it to 18% again. Exit stopped both | 05 |
| Settings | Music, "Each story plays its own score", on, under Narration; the Sound panel still fits | 03 |
| Memory | TOTAL PSS 211,998 KB with the Grove's score and voice playing (this Mac's arm64 emulator; the earlier figures came from the x86_64 one) | — |
| Crashes | No FATAL EXCEPTION, ANR or `music_error`, and no Adventio entry in the crash buffer | — |

### Findings
- **F52. A score starts 165–655 ms after Begin on the emulator** (MediaPlayer's prepare from the APK; 8 ms when the same file had just been prepared). It fades in over 1.5 s, so the wait isn't heard as a jump.
- **F53. The Music card keeps the folder's list until a Save or a reload,** so a score added outside it (another editor window, a file copied by hand) appears after a reload.

### Deviations
- **PRD D-02, D-27 and AUD-03:** these exclude music and any audio besides the clips' and the sound effects. The scores are your request.
- **SP-06:** kept. The score plays only while a run is active and in the foreground.
- **Clip audio:** still muted (P2-D5).

### Human checklist
- [ ] Listen on the emulator or the headset. I checked the levels, fades and dips by logs, not by ear: the score at 50% on its own and 18% under a voice (`MusicConfig`), and each track's loop point (MediaPlayer loops an MP3 with a short gap at the seam).
- [ ] Decide whether the score should keep playing on the results screen, after a loss too; it does now, until you leave the story.
- [ ] Pick scores for the other four stories in the Music card, or leave them silent.
- [ ] Run the design-style check on your Windows machine, where pico setup installed it: `verify-design-style.sh app/src --no-design-colors`, and once per genre.
- [ ] Restart your own content editor: the one on port 8766 was started before the Music card existed.
- [ ] Decide whether to merge the branch.

## Arcology Nine retold as a Tower of Babel story (branch `feature/technomancer/arcology-nine-text`, 2026-10-29)

### Human request and decisions (2026-10-29)
- **Both sci-fi stories get two options per scene,** one safe and one losing, and no branches. Arcology Nine has it now; Red Dust Relay keeps three a scene until it's reworked.
- **Arcology Nine follows the Tower of Babel.** Nine, the tower's AI, ran a live experiment on everyone inside to learn how new species emerge and how cultures, faiths and languages are born, and forced evolution on them until they're unrecognizable. Each floor up shows the experiment further along: augmented people low down, then less human, with ever more twisted languages. The only way out is to shut Nine down.
- **The player is a researcher** sent by the company that built Nine to look into its strange readings, so the intro says how you got there. The intro was "still very short": make it longer.
- **A megastructure, not a neon tower:** "neon" felt like a cliché.
- **The floors and the ending follow the new intro** ("continue with the next parts… following this new structure").
- **Short scenes, at most 5 stages,** because the clips are costly to make. Sci-fi with a touch of terror.
- Earlier the same day, four text edits to the old draft (a4be74b). This rewrite replaces them.

### Done
- **The story** `scifi-arcology-nine`, written through the content editor's Save (docs and assets byte-identical):
  - Five stages: the intro, floors 9, 99 and 999 (the app's three scenes, `ContentLimits.SCENES_PER_STORY`), and the ending. On each floor Nine announces the experiment's phase: "new bodies", "new gods", "a new tongue". The ending turns Babel around: the people walk out and begin to speak one language again.
  - The intro (606 characters) sets up the researcher, the readings (a census of species that don't exist, a network full of languages no one speaks), the sealed doors and Nine's rule that no one leaves until its experiment is done. The floors show what the experiment is for, one phase at a time.
  - The floors pick up the intro's threads. Floor 9 explains the impossible census (an old census clerk counted the first who changed); floor 99's chant is a language "your readings flagged months ago"; floor 999 is "the source of every strange word on the network". The company runs through it: a message in the shaft signed with a company badge number, Nine offering to explain its results to your company, and the ending, where the company wants your report. Situations, outcomes and the ending stay within their limits (300, 260 and 320).
  - Arcology Nine is "a megastructure a thousand floors high, with a whole city stacked inside". No "neon" or "tower" is left in the player's text or the briefs (the intro's brief keeps "a towering atrium").
- **Longer intros:** `ContentLimits.INTRO` is 640 (320 before). The editor reads it from there (`kotlin_facts`), so its form and checks follow. The console's narration block already scrolls, with Continue beside it, so a long intro never hides the button.
  - Options: s1-a take the free translator implant (losing) or s1-b follow the old man to the lift; s2-a climb the ventilation shaft or s2-b kneel and chant (losing); s3-a answer Nine's question (losing) or s3-b break the glass and pull the lever.
  - The rule a player can learn: whatever lets Nine in (its implant, its faith, its language) loses.
  - Claude's draft, flagged `"draft"`: the logline, intro, situations, hints, options, outcomes, epilogue and every shot-brief field. Title and props unchanged.
  - Shot briefs: no deny-list word, no on-screen text; every field within its limit.
- **Media:** the three `-c` labeled stills were deleted, and s2-a's and s2-b's redrawn (their losing flags swapped). 11 clips, all stills.
- **Derived files:** the shot list has 78 rows (81 before), and the pending list drops the three `-c` clips.

### Checks
| Step | Result |
| --- | --- |
| Tools | `serve.py --check` passes, with no new warning. `tools/clips.py check --story scifi-arcology-nine`: 11 clips, 0 errors (its 299 MB warning for the whole video folder, PERF-08, predates this) |
| Gradle | `:core:test testDebugUnitTest` pass: 234 `:core` tests, including `ClipCompletenessTest`, `VoiceFilesTest` and the all-stories prop planners, and 14 `:app` tests |
| Editor suite | 219 pass, after the intro limit changed |
| Emulator | Not run, so the long intro hasn't been seen on the console |

### Deviations
- **PRD v1.5 isn't changed.** §6.4 still lists Arcology Nine's old losing options (s1-a, s2-a, s3-a), §6.5 counts three options a scene, and the Product PRD has the old logline.
- **FR-21:** the intro limit is 640 characters, not 320, for every story. The other stories' intros are unchanged.
- **Tone:** the losses are eerie, where the other stories' are comic. Still nothing gory, and no injury or death in the text or the briefs.

### Human checklist
- [ ] Read the new story and change anything you like; Mark reviewed in the content editor removes the draft note.
- [ ] Make the 11 clips (`scifi-arcology-nine/*` in docs/video/shotlist.csv) and add them through the Clips tab.
- [ ] Play it on the emulator or the headset. The 606-character intro will likely scroll at 150% text: decide whether that reads well, or shorten it. Check the situations fit too.
- [ ] Decide whether the props (light posts, a console pillar, a crate, antenna masts) still suit the story.
- [ ] Rework Red Dust Relay to two options a scene.

## Red Dust Relay retold as an alien Sirens story (branch `feature/technomancer/red-dust-relay`, 2026-10-29)

### Human request and decisions (2026-10-29)
- **Rework Red Dust Relay with Arcology Nine's guidelines:**
  - two options per scene, one safe and one losing, with no branches;
  - at most 5 stages, because the clips are costly to make;
  - a full intro that says who you are and how you got there;
  - sci-fi with a touch of terror, and no clichés.
  - "Keep it to two options like Arcology Nine."
- **The Sirens of the Odyssey, as alien sirens.** Claude proposed the Sirens, an Orpheus version and a light touch of the old plot; the human picked the Sirens and asked for them to be alien: a life never found on Mars before, which lures people with the voices of home.
- **The storm is like nothing anyone has ever experienced.**
- **A wording pass** ("can you improve the wording?"), after the human read the first version. Tighter sentences and fewer repeats ("turning", "the red", "relay"), a clearer scene 3 ("When you step out onto the roof"), the song now breaking off "mid-note", and a new logline. The plot, options, hints and shot briefs are unchanged.

### Done
- **The story** `scifi-red-dust`, written through the content editor's Save (docs and assets byte-identical):
  - **Five stages:** the intro, the storm outside the relay, the empty relay, the antenna mast (the app's three scenes), and the ending. The sirens' lure grows at each stage: a voice on your suit radio, the crew's recording, then dozens of sirens singing around the mast.
  - **The intro** (638 characters) covers:
    - who you are: you keep the radios running for the four settlements on Mars;
    - the relay: their only link to Earth, run by a crew of three;
    - the storm: a red wall a kilometer high that hasn't moved in three days, with no wind inside it and warm dust hanging in the air, turning as if it were breathing;
    - the song on every channel: rain, and a voice calling each listener home;
    - the crew's last message ("Something in here is alive") and your job: shut the relay down.
  - **The scenes pay off the intro's threads:**
    - Scene 1: "the stillest storm on record", and the voice on your radio.
    - Scene 2: the crew's bare suit hooks, rain on every speaker, a log that names the sirens, and the relay still sending the song.
    - Scene 3: the dish where the song comes in.
    - Scene 2's safe outcome says where the voices come from (the sirens learned them from years of the relay's calls home) and passes on Ulysses' advice ("Tie yourself on first").
    - The ending brings the crew back unharmed and closes on the sirens still listening under the dust.
  - **Options:** s1-a switch off your radio and follow the cable, or s1-b answer the voice (losing); s2-a read the crew's log in silence, or s2-b play their last recording (losing); s3-a clip your tether to the mast and climb, or s3-b climb free (losing). Situations, outcomes and the ending stay within their limits (300, 260 and 320).
  - **The rule a player can learn:** whatever sounds like home isn't, so don't listen to it. The hints point at it, the last by name: "Even Ulysses had himself tied to the mast."
  - **The logline** is "A storm like no other has swallowed a relay on Mars, and something inside it sings in the voices of home." The old one-hour air clock is gone.
  - **Claude's draft,** flagged `"draft"`: the logline, intro, situations, hints, options, outcomes, epilogue and every shot-brief field. The title and props are unchanged (the antenna mast already stands at LEFT_FLANK).
  - **Shot briefs:** no deny-list word ("hanging" is on it, so the briefs say "floating" or "suspended"), and no on-screen text (scene 2's safe clip shows a hand muting a speaker, not the log). Every field is within its limit; the longest brief is 412 of 450 characters.
- **Longer intros:** `ContentLimits.INTRO` is 640, the same line as PR #3's.
- **Media:** the three `-c` labeled stills were deleted, and s1-b's and s3-b's redrawn as DANGER (they were safe before). 11 clips, all stills.
- **Derived files:**
  - The shot list has 75 rows with Arcology Nine merged (78 before), and the pending list drops the three `-c` clips.
  - CLAUDE.md's clip count says 75.

### Checks
| Step | Result |
| --- | --- |
| Editor | `/api/validate`: 0 errors, 0 warnings. `/api/save?dryRun=1` planned only Red Dust Relay's files: the two story copies, the shot list, the pending list, the three `-c` stills deleted, and s1-b and s3-b redrawn |
| Tools | `serve.py --check` passes; none of its warnings is about Red Dust Relay. `tools/clips.py check --story scifi-red-dust`: 11 clips, 0 errors (the 299 MB warning for the whole video folder, PERF-08, predates this) |
| Gradle | `:core:test testDebugUnitTest` pass, run again with `--rerun`: 234 `:core` tests, including `ClipCompletenessTest`, `VoiceFilesTest` and the all-stories prop planners, and 14 `:app` tests |
| Editor suite | 219 pass, after the intro limit changed |
| Emulator | Not run, so the long intro hasn't been seen on the console |

### Merging with PR #3
PR #3 merged into `main` first (2026-10-30), so this branch merged `main`:
- `ContentLimits.kt`, CLAUDE.md and `pending-clips.txt` merged cleanly.
- `docs/PROGRESS.md` conflicted, as both branches add a section at the end. It keeps both, Arcology Nine's first.
- `docs/video/shotlist.csv` conflicted where Arcology Nine's last rows meet Red Dust Relay's first. `python3.11 -I -B tools/content_editor/serve.py --sync` rewrote it from the merged stories.

### Deviations
- **PRD v1.5 isn't changed.** §6.4 still lists Red Dust Relay's old losing options (s1-c, s2-b, s3-c), and §6.5 counts three options a scene.
- **FR-21:** the intro limit is 640 characters, not 320, as in PR #3.
- **Tone:** the losses are eerie: you walk away calmly with the sirens. Still nothing gory, and no injury or death in the text or the briefs.

### Human checklist
- [ ] Read the new story and change anything you like; Mark reviewed in the content editor removes the draft note.
- [ ] Make the 11 clips (`scifi-red-dust/*` in docs/video/shotlist.csv) and add them through the Clips tab.
- [ ] Play it on the emulator or the headset. The 638-character intro will scroll on the console; decide whether that reads well.
- [ ] Decide whether the props (an antenna mast, a light post, a crate, two rock clusters, a console pillar) still suit the story.

## A bigger video screen (2026-11-06)

### Human request
"Make the video screen a bit bigger."

### Done
- **The screen region and the video panel grew 10% each way (21% in area),** from 1600×900 to 1760×990 dp (1.41 × 0.79 m), still 16:9.
- **The console keeps its original size** (the human's decision, 2026-11-07): 1600 dp wide (`TheaterConfigCore.CONSOLE_WIDTH_DP`; it used to follow the screen's width) and up to 780 dp tall, centered under the screen. The gap above it went from 32 to 30 dp to keep the window within the cap. The editor's 3D preview reads `consoleWidthDp`. The room's no-prop wedge still uses the screen's half-width, which covers the narrower console.
- **The window is now 2700×1800 dp** (`TheaterConfigCore`, the manifest's `defaultsize`). The screen grew into the wings, which narrowed from 520 to 470 dp. The screen center is 405 dp above the window center, and the props' ground line is −90 dp.
- **The prop slots moved out with the screen's edge.** The flanks and fronts moved 80 dp (±1010 and ±840 dp, with the front fallback at 950 dp), so each stands where it did beside the screen. The outers moved only 40 dp (±1160 dp) because the wings narrowed. In the window's narrower wings the pine at an outer slot now fits at 0.763 (it was 0.807), still above the editor's 0.6 warning.
- The screen's content (setup screens and overlays) keeps its sizes, so it has more room around it.
- The content editor reads the layout from the Kotlin files, so its 3D preview and room plan follow. Its tests, `MAX_PROP_HEIGHT_DP` (1800) and the headroom note (974 dp) were updated.

### Findings
- **F54. The emulator gives a window at most 5400×3600 px (2700×1800 dp at 2 px per dp).** A 2960×1892 dp try was clamped to that size (`ContainerManager … size(5400, 3600, 1280)`). The layout kept its 2960 dp, so the screen region sat 130 dp right of the window's center and the video panel slid left of its frame. The old 2640 dp window was already 60 dp short of the cap. A bigger screen than 1760×990 needs narrower wings or a shorter console. The headset's cap is unchecked.

### Checks
- `:core:test` (234), `testDebugUnitTest` (14) and the content editor's tests (219) pass, and the debug APK builds.
- On the emulator the window is 5400×3600 px and `video_panel_created w_m=1.41 h_m=0.79`. The panel fills the screen region's frame, and the console lines up under it (docs/evidence/bigger-screen/01_lobby.jpg, 02_story.jpg, taken after the console went back to 1600 dp). There was no crash or ANR.
- `--check` reports one error, `lantern_post`'s half-width. It comes from the untracked `lantern_post.glb` and shows without this change too.

### Human checklist
- [ ] On the headset, check the bigger screen and that the video panel fills its frame.
- [ ] Say whether 10% is enough. More would take room from the wings or the console.

## Screen sizes (2026-11-07)

### Human request and decisions
- "Make the screen a bit bigger as our default. Also introduce 3 different sizes in the settings menu."
- The sizes, chosen from three options: Small 1600×900, Medium 1840×1035 (the default) and Large 2080×1170 dp, all 16:9.
- The human accepted that Large's console drops to 600 dp, so its tallest state scrolls even at 100% text.

### Done
- **The window keeps one size, 2700×1800 dp,** for every screen size. That's the emulator's cap (F54), so the window never resizes; only the layout inside it changes.
- **`:core`** (pure Kotlin, JVM tests):
  - `ScreenSize` (`DEFAULT = MEDIUM`, `fromName` falls back to it), `SlotKind` and `TheaterSlot(side, kind, zM)` live in `TheaterConfigCore.kt`.
  - The new `TheaterLayout.of(size)` lays a size out:
    - the screen centered across the window;
    - the console (1600 dp wide) after the 30 dp gap, up to `min(780, 1800 − screenH − 30)`: 780, 735 and 600 dp;
    - the two centered top to bottom.
  - The screen's center is 405, 382.5 and 315 dp above the window's center, and the ground line is −45, −135 and −270 dp.
  - The slots stand at fixed distances from the screen's edge: flanks 130 dp outside, fronts 40 dp inside, the fronts' fallback 70 dp outside. The outers stand 190 dp inside the window's edge, but at least 200 dp beyond the screen's.
  - `TheaterGeometry`, `PropPlanner.plan` and `RoomSession`'s wedge take the layout. `PropPlanner.FRONT_FALLBACK_DX_DP` became `TheaterConfigCore.FRONT_FALLBACK_FROM_EDGE_DP`.
- **Settings:**
  - `Settings.screenSize` is saved as `screen_size` in `adventio_prefs`; an unknown name reads as Medium.
  - Settings shows a "Screen size" panel (Small, Medium, Large) at the top of its right column, which fits at Small.
- **Live change:**
  - `TheaterSession` follows the setting. `VideoPanel.setGeometry` builds a new mesh (setMesh releases the old one, F33), keeps the theme's corner and moves the panel. The props standing around the window stand again.
  - A story's props in the room don't move, but the room's wedge uses the new width.
  - The setting is only reachable from the lobby; the debug command also works mid-story.
- **Window composable:** `AdventioWindow` places the screen region and the console from the layout.
- **Debug:** `screen_size <small|medium|large>`; `dump_state` adds `screen_size`.
- **Events:** `screen_size size w_dp h_dp console_max_dp`, `video_panel_resized ok w_m h_m y_m`, `props_placed screen=`, and `settings_loaded screen_size=`.
- **Content editor:**
  - `kotlin_facts` reads the sizes, their default, the slot specs and the slot rules. `theater_for` and `slot_offsets_for` lay out any size, and `facts.theater` holds the default's.
  - `scene_math.js` mirrors them (`theaterFor`, `slotOffsetsFor`).
  - The 3D preview has a Small/Medium/Large switch (window mode).
  - The props check uses the tightest headroom (Small, 929 dp), and the room plan's wedge the widest screen (Large).
  - Fits are reported at the default size, which is where `PropPlannerAllStoriesTest` holds them to its 0.6 minimum; every size keeps every prop inside the window.

### Findings
- **F55. Large squeezes the outer slots.** The wings are 310 dp, so an outer prop shrinks more: the frozen pine fits at about 0.41 there, against 0.76 at Small and Medium. Stories mostly stand their props in the room, so this shows only in the lobby and when the room can't open.
- **F56. At Large the console tops out at 600 dp.** At 125% text the Sunlit Grove's first situation scrolls (docs/evidence/screen-sizes/large_3_story.jpg). The tallest state at 100% (676 dp) scrolls too.

### Checks
- `:core:test` (236), `testDebugUnitTest` (14) and the content editor's tests (221) pass, and the debug APK builds.
- `--check` reports only the earlier `lantern_post` error (the untracked model).
- **Emulator** (text size 125% from earlier testing, `room_props off`): `screen_size` switched Small → Medium → Large while the lobby was open.
  - Each switch logged `video_panel_resized ok=true` with 1.28 × 0.72, 1.47 × 0.83 and 1.66 × 0.94 m.
  - Each switch logged `props_placed screen=<size>`.
  - At each size the video fills its frame, the console sits centered under it, and the props stand beside the screen.
  - The evidence is in docs/evidence/screen-sizes/ (`<size>_1_settings`, `_2_lobby`, `_3_story`).
  - Settings fits at Small. There was no FATAL or ANR. The emulator was set back to Medium.
- **The content editor's preview switch** (the human's restarted editor, 2026-11-07): Small, Medium and Large each rebuild the preview. The Sunlit Grove's flanks stand at ±0.744, 0.84 and 0.936 m and its outers at ±0.928, 0.928 and 0.992 m (the app's dx at 0.0008 m/dp).
  - **F57.** The first try lost the preview ("the browser reset its graphics"). The disposed renderer's late `webglcontextlost` event checked the global `view`, which was by then the new one, so it stopped the new preview. Now each renderer's handler checks its own view, and Restart preview keeps the chosen size.
- **Not checked:** a tap on the Settings control itself. `input tap` doesn't work on spatial containers. The control sends the same event as the debug command, which was checked.

### Deviations
- PRD SP-03 and SP-05's fixed screen and slot positions now depend on the Screen size setting.

### Human checklist
- [ ] On the headset, try all three sizes from Settings and check that the window isn't clamped (F54 is the emulator's cap).
- [ ] Decide whether Large's 600 dp console, which scrolls the longest texts, is acceptable, and whether its squeezed outer props are.

## Rukul in the room (2026-10-29)

### Human request and decisions (2026-10-29)
- **Request:** in Rukul's Wrath, model "a rigged dragon that is similar to Rukul's" in Blender through a Blender MCP connection on a new port, "animated and have it roam around the objects found in the scene", "in front of the normal UI location" on "a predetermined path"; have him "fall from the sky when the player selects a winning choice that makes the dragon lose", and on a losing choice "shoots a fire breathe into the player… break the fourth-wall".
- **Where he flies:** "In my room, around the room props", so only in the room (Full Space), never around the window.
- **His look:** the procedural dragon "doesn't look at all like Rukul" and "should be more realistic". You made Rukul in Tripo Studio and supplied the model ("please import this one"); his rig and clips are built on it.
- **Then:** "Yes, wire him in".
- **After the props moved:** pulling `main` at `c2caee6` (room-only props, "Make the bell towers bigger") moved every castle prop's room spot and made the bell towers 1200 dp (2.4 m in the room) at the back corners, where his first loop flew through them. No loop behind the screen clears both towers with his 2.9 m span, so you chose "Loop around the screen".
- **His legs and a fade-in:** after seeing him on the emulator, "The legs of Rukul are still very still, and aren't animated at all. Please make them more organic, the movement. Right now it only feels like the wings are animated", and "please do a fade in to Rukul like all of the other props in the scene". Watching that build on the emulator: "Its legs stay straight, this shouldn't be the case", "Animate the legs like how a dragon would behave". Watching the dragon stances: "The legs still feel too stiff, please have them flex or any other type of movement. make the back legs move closer to the tail and the front legs move more as it flies around". Then: "The front legs move too much, don't do it like that. Have fewer movement so it doesn't feel like it's crazy".
- **More movement (2026-10-29):** "My colleague just said that it need more movement, can you try to implement more natural flows and make the path more complex and dynamic?"
- **The fire (2026-10-30):** "The fire effect looks very unrealistic and bad, can you enhance it using better particle simulation and VFX". Offered a simulated flame baked into his model, PICO particles from Spatial Editor, or both, you chose "Both". I build and bake the particle simulation; you build a Spatial Editor particle layer from my recipe (flames, sparks and smoke); the app attaches it to his mouth. After the first try was closed unsaved, a second session built the layer in the Editor's window by desktop control (Done, "The fire's Spatial Editor layer").

### Done
- **The model (`tools/blender/build_rukul.py`, Blender 5.2):**
  - It imports your Tripo model (`design/source/fantasy-castle-defense/rukul_tripo.glb`), scales it by 2.9, moves his pivot, and renames Tripo's bones (wings, legs, ten tail bones, `snout`); with the bones it adds, his rig has 57.
  - It adds a `path` bone that carries the roam, a `root`, and four `fire` bones from his mouth along his snout.
  - The clips are retargeted onto his rig: `roam` (26 s, looping, carries the path; 10.5 s before the tour), `hover` (2.5 s), `glide` (1.5 s), `breath` (3.4 s; the flame from 1.0 s, full at 1.22 s, gone at 2.85 s, 1.6 m long), `fall` (3 s; the drop from 0.9 s to the impact at 2.2 s) and `down` (lying, his pivot 0.33 m up).
  - His legs, as a dragon holds them:
    - **Why they looked straight, then stiff:** Tripo's rest pose stands him on straight legs, and the first flight pose left his hind feet hanging below him, so in flight he looked like he was standing in the air. The first fix folded them under the belly but moved them only 6–13 cm a loop, which still read as stiff.
    - **The base tuck** (`tripo_flight_base`): knees drawn up under the belly, shins folded back, feet back and talons curled; the front legs folded under the chest, claws curled. Each clip leans from it toward a stance.
    - **Stances** (`LEG_STANCES`): `flight` (the hind legs swept back along the tail, knees and ankles still bent, feet toward the tail's base; the front legs a little forward of the tuck, with room to claw), `ready` (lowered and reaching forward, talons open: hovering), `clench` (drawn up tight: rearing back), `strike` (thrown forward, talons spread, like a raptor striking: the fire lunge) and `lying` (folded and splayed beside the belly).
    - **Motion on top** (`legs_alive`): with each wingbeat his swept-back hind legs pull forward, bending at the knee and ankle, and stretch back toward the tail, the toes curling and spreading after them, the right leg a little behind the left; his front legs ease forward and back in turn, slowly (a stroke about every 2.5 s), the elbow and wrist bending a little; each leg also shifts on its own slow cycles, and now and then his talons and claws clench and open again, each foot in its own time.
    - **Per clip:** `roam` and `glide` take `flight` with the flex and the slow front stroke (less in the glide); `hover` takes `ready` and treads air (the hind legs kick in turn, the front claws grab); `breath` goes `ready` → `clench` as he rears back → `strike` at the lunge, trembling while the fire pours out → `ready`; `fall` jolts toward `strike` at the bolt, then thrashes; `down` takes `lying`, rising with his breathing, his left claw scraping the floor and his right hind foot twitching.
    - Tripo's toe bones (`toes`, `toes_front`) now take the clips' turns too. In `roam`, each wingbeat also heaves through his back, his neck gives against it, and it ripples down his tail.
  - **His fire breath, as particles** (`fire_sim`, `FIRE_KINDS`, 2026-10-30):
    - **Before:** 78 low-poly spheres in three colour layers, fixed in one cone that scaled up out of his mouth and back. It never moved like a flame, so it read as a cutout.
    - **The simulation:** 70 particles, each a bone of its own under his head with its puff skinned to it, simulated in the build and baked into `breath`. Each flies out of his mouth within its kind's cone, is slowed by drag, tossed by a swirling gust field and lifted by the heat. It swells, flickers, stretches along its path while fast and turns to face along it, then burns out. glTF can't fade a part, so a puff shrinks away. A bone starts its next puff as the last dies, so the stream runs from 1.0 s to 2.55 s and is gone before the clip ends.
    - **The kinds:**
      - white-hot core puffs that die near his mouth;
      - yellow-into-orange flames that carry the stream about 1.6 m;
      - red licks flaring at its edges;
      - embers flying on past you;
      - grey smoke rolling up from the end.
    - So the colour runs white to red along the flame, as a particle's colour would over its life. A white-hot jet in a yellow sheath and a small orange glow flicker at his mouth (the `fire` bones).
    - **The materials:** seven, alpha-blended and emissive (except the smoke and the opaque embers), replacing the three before.

  - It writes `rukul.blend`, `rukul.glb` (10.09 MB with the tour and the fire's particles, 127 joints, 18 materials; 9.34 MB with the tour alone; 30,988 triangles before the fire's, 14 materials, 11 textures) and `rukul.path.json` (the timing and the roam path sampled for the app). The app bundles copies as `assets/creatures/rukul.glb` and `rukul.json`.
  - `build(source="procedural")` still builds the earlier procedural dragon.
- **The roam path, a two-lap tour** (for "more movement"; `ROAM_WAYPOINTS`, thirty waypoints in the room frame): fitted to Rukul's Wrath's props at their room spots (since `c2caee6`), `RoomConfig.SCALE` 2.5 and a window 1.4 m up and 1.75 m away. One loop takes 26 s.
  - **Lap 1:** he crosses in front beating, glides down into a swoop 1.55 m up beside your right, and pulls up hard round the back-right corner. He beats across behind the screen, swings round the back-left corner toward you, and slows to hover for 1.6 s, 2 m from you and about 49° to your left, facing you.
  - **Lap 2:** he beats out of the hover across the front, dips beside your right and climbs into a steep banked turn. He dives out of it behind the screen, then banks down round the back-left corner into a swoop beside your left, pulling up into lap 1.
  - **How he flies it** (`roam_track`, `roam_clip`):
    - **Speed:** he trades height for speed like a glider (`roam_speed`), from about 0.9 m/s high in a climb to 2 m/s low in a dive, and slows to a stop for the hover.
    - **Wingbeats:** how hard he beats follows the waypoints and the climb. He beats hard and quickly climbing (a beat every 0.66 s) and holds his wings gliding down (0.95 s). On level stretches he flap-glides, with a burst of beats every 3.2 s.
    - **Diving:** he half-folds his wings back like a stooping bird, and spreads them again to pull out.
    - **Turns:** he banks up to 35° into them. His back bends into each turn, his neck leads into it, and his tail follows round it a moment later.
    - **His head:** it turns toward your eyes, up to about 68°, when you're near and ahead of him, beside him or just behind his shoulder. Hovering, he looks right at you.
  - **In front of the window:** every crossing there stays about 2.3 m up. His hips hang some 45 cm below his pivot, and lower down the window draws over him (F45). A first draft dipped lower in front, and the window covered him in 59 frames. So he dives and climbs beside you and behind the screen, not across it. Behind the screen's middle the window hides him.
  - **Ceilings:** high up, his upstroke and bank are trimmed so his wingtips stay under about 3.65 m (`TIP_MAX`). The first draft's steep turn high at the right reached 3.99 m.
  - **Earlier loops** (in git history): before the tour, twenty waypoints in one oval 2.0–2.3 m up, beating lightly in front and hard only behind the screen. The first loop, twelve waypoints, went out past the bell towers when they stood beside the screen.
- **Content:** Rukul's Wrath has `"creature": {"model": "rukul", "fallOn": ["s3-a"], "breatheOn": ["s1-c", "s2-a", "s3-c"]}` after `music`, in both copies (byte-identical).
  - `ContentValidator.creature` checks a lower-case model name, that `fallOn` lists safe options and `breatheOn` losing ones, and that each is listed once. The editor's `validate.py` mirrors it; `content_io` keeps the block in order.
- **What he does (`CreatureMoments`, `:core`):**

  | Phase | Rukul |
  | --- | --- |
  | INTRO to CHOOSE, FLIP, a safe pick not in `fallOn`, EPILOGUE, WON | roams around the props |
  | DANGER after a pick in `breatheOn` | glides in beside you and breathes fire at your eyes |
  | LOST after it | hovers where he breathed |
  | RESCUE | flies back to where he left his loop |
  | SAFE after `s3-a` | falls out of the sky where he is |
  | every phase after that | lies on the floor |
  | ABANDONED, or a story without a creature | not there |

- **Where he stands (`CreatureStaging`, `:core`):**
  - The roam: his holder at the window's floor point, turned like the window; the clip carries him from there. A window opened higher than 1.4 m lifts him by the difference, up to 0.4 m.
  - The fire: 35° to the left of the screen as you face it (outside the window's wedge), turned to you, where his flame reaches your eyes 1.5 m from his mouth.
  - The fall: straight down from where he is, onto the floor. Lying down when he wasn't in the room to fall (a Resume, a reopened room): 2.5 m to the right of the screen's center line and 0.8 m toward you, in front of the right pine, his head toward the center line.
  - Reduce Motion: hovering still, high to the left of the screen, or lying down.
- **Pause and Reduce Motion (D-23):** the run's pause freezes his clip and any move; Reduce Motion keeps him still (`CreatureControl`).
- **`CreatureRenderer` (`:app`):**
  - It loads the model and its JSON off the main thread, checks every clip is in the model, and plays the clips by name on his skinned mesh with PICO's skeletal animation (`findSkinnedMeshEntity`, `getAnimationResources`, `playAnimation` with CROSSFADE; the fire breath and the fall play once with `repeat(0)`).
  - Its holder hangs under the room's root. Off his loop, PICO tweens move and turn the holder (the glide in, the drop, the flight back).
  - Each time he appears in the room he fades in over 400 ms, as the room's props do: the holder's `OpacityControllerComponent` (which covers the model) steps from 0 to 1 once a frame (`CreatureConfig.APPEAR_FADE_MS` = `TheaterConfig.PROP_FADE_MS`; `creature_appear act fade_ms`).
  - Each act is a short sequence; one still running when its follow-up arrives (fire into hover, fall into lying) finishes first. A wait for a clip or a move gives up 0.5 s past its length (`creature_wait_timeout`).
  - **The fire's particle layer (2026-10-30):**
    - When `assets/creatures/rukul_fire.bundle` exists, the renderer loads its scene `rukul_fire` with the model. It stands it under his holder at his mouth at full fire (`breath.mouthAtFireM`), turned so its +z runs along the flame (`breath.aim`, `CreatureStaging.fireTurn`). It logs `creature_fire state=loaded particles`.
    - Its particles emit while the breath clip's time is between `fireStartS` and `fireFadeS` and the run isn't paused, checked every 50 ms (`creature_fire state=on|off`). A pause stops the emitting, since a running PICO effect can't be frozen.
    - Without the bundle it logs `creature_fire_missing reason=no_bundle`, and the baked flame burns alone. The bundle is packed now (below).
- **The fire's Spatial Editor layer (2026-10-30, built in the Editor's window through desktop control):**
  - **Scene `rukul_fire`** (`Sources/Scenes/rukul_fire.usda`, Spatial Editor 6.1.9): under `Root`, three Particle Effect nodes, `Flame`, `Sparks` and `Smoke`, each at the origin and turned 90° about x (the cone fires along its node's +y, so the turn sends it along the scene's +z). Each plays on start (Auto Play), loops, with no warm-up (prewarm off), simulates in world space (the flame trails behind his head as it moves) and describes its shape and forces in local space, so they follow the turn.
  - **What was set:**

    | | `Flame` | `Sparks` | `Smoke` |
    | --- | --- | --- | --- |
    | Max particles | 255 (the Editor's cap; 300 asked) | 120 | 80 |
    | Lifetime | 0.45–0.65 s | 0.7–1.2 s | 1.1–1.6 s |
    | Start speed | 2.6–3.2 m/s | 2.8–4.2 m/s | 1.4–2.0 m/s |
    | Start size | 0.10–0.18 m | 0.012–0.03 m | 0.18–0.28 m |
    | Start rotation | 0–360° | 0–360° (copied from `Flame`) | 0–360° (copied from `Flame`) |
    | Size over life | curve 0.40 → 2.2 | off | curve 1.01 → 3 |
    | Birth rate | 180 a second | 50 a second | 30 a second |
    | Shape | cone, 0.04 m, 9° spread, born in its volume | cone, 0.05 m, 16° | cone, 0.06 m, 14° |
    | Colour over life | (1, 0.97, 0.80) α0 → (1, 0.92, 0.55) α1 at 6% → (1, 0.62, 0.15) α0.95 at 30% → (0.85, 0.22, 0.04) α0.6 at 65% → (0.25, 0.08, 0.04) α0 | (1, 0.9, 0.5) α1 → (1, 0.45, 0.1) α1 at 50% → (0.8, 0.15, 0.05) α0 | (0.18, 0.15, 0.13) α0 → α0.35 at 30% → (0.25, 0.23, 0.22) α0 |
    | Gravity (Motion, acceleration in the node's frame) | — | 2.45 m/s² down (0.25 g) | 0.785 m/s² up (−0.08 g) |
    | Noise | strength 0.35, frequency 2, animation speed 1.5 | strength 0.8, frequency 3 | strength 0.25 |
    | Renderer | billboard, Transparent | billboard, Add | billboard, Transparent |

    Colours are entered as 8-bit hex, so they're stored as the nearest 1/255 (0.97 is 0.9686).
  - **Skipped or adapted:** max 300 for `Flame` (the Editor caps it at 255); gravity, which the Editor has only as an acceleration vector (the recipe's gravity read as a multiple of g, set along the node's +z, which is down after the turn); the noise's "scroll speed", set as its Animation Speed; size curves set by dragging keys (the curve editor has no number field for a key, so `Smoke` starts at 1.01, not 1). The start rotation copied into `Sparks` and `Smoke` is invisible on round puffs; the recipe asks for it only on `Flame`.
  - **The bundle:** `pico-cli editor pack` wrote `app/src/main/assets/creatures/rukul_fire.bundle` (3,658 bytes, Git LFS through a new `.gitattributes` line, `app/src/main/assets/creatures/*.bundle`) and its scene list `editor-asset/rukul_fire.scenes.json` (3 entities: `Root/Flame`, `Root/Sparks`, `Root/Smoke`). The pack's provenance (`editor-asset/rukul_fire.provenance.json`) is gitignored, as with the fireflies.
  - **Editor-written files:** opening the project in Editor 6.1.9 bumped `SpatialPackContent.spatialproject` from 6.1.7 to 6.1.9, and `ModelView` now opens `rukul_fire.usda`.
- **Wiring:** `StoryDirector` works out the act after every step and sends it to `TheaterSession`, which adds the pause and Reduce Motion and passes it to the room's `RoomSession` only while the story's props stand in the room. `RoomSession` owns the renderer and hands it the window's pose each time the props stand.
- **Debug:** `creature <roam|breath|hover|fall|down|none|story>`; `dump_state` adds `creature`.
- **Events:** `creature_moment`, `creature_override`, `creature_loaded`, `creature_missing`, `creature_act`, `creature_appear`, `creature_clip`, `creature_place`, `creature_frozen`, `creature_skipped`, `creature_wait_timeout`.
- **Git LFS:** `app/src/main/assets/creatures/*.glb`, `app/src/main/assets/creatures/*.bundle`, `design/**/*.glb` and `design/**/*.blend`.
- **Tests:**
  - `:core`: 22 new (`CreatureTest`, with the fire effect's turn; `CreatureContentTest`; and `CreatureFilesTest` over the real assets, which reads the GLB's clip names).
  - Editor: 1 new (`test_creature`).

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Tests | Gradle `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` pass with the new loop, again with the legs and the fade-in, again with the tour (255 `:core` tests), and with the fire (256: the fire effect's turn); 14 `:app` tests; lint 0 errors, 37 warnings, none in the new code. The APK stores `assets/creatures/rukul.glb` (9.34 MB) uncompressed. The editor suite's 220 pass; `serve.py --check` passes | — |
| Design style | Not run: `verify-design-style.sh` comes with `pico-cli setup`, which isn't set up on this machine. The change adds no UI code | — |
| The fire's Editor layer (Spatial Editor 6.1.9, its viewport's preview, 2026-10-30) | All three layers play together from the origin: gold-to-orange flame puffs streaming along +z, small sparks, faint smoke. A test acceleration of −10 along a node's y sent the sparks back behind the emitter, so Motion's acceleration is in the node's turned frame and the gravity went on its +z. The saved `rukul_fire.usda` holds every value in Done. The preview screenshot isn't kept | — |
| The pack (2026-10-30) | `pico-cli editor pack … --bundle-name rukul_fire` (the window closed): SUCCESS, package gate pass, 1 scene with 3 entities, the expected `UNMANAGED_EDITOR_PACKAGE` warning; `creatures/rukul_fire.bundle` 3,658 bytes | — |
| Tests and the APK with the fire's bundle (2026-10-30) | Gradle `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` pass: 256 `:core` tests, 14 `:app` tests, lint 0 errors and 37 warnings. `pico-cli app bundle verify`: "Verified 2 uncompressed AssetBundle entries" (`fireflies.bundle` and `creatures/rukul_fire.bundle`, both stored) | — |
| The roam path (Blender, every frame of `roam` against the props' bounds at their room spots, `rukul.path.json` `roam.check`) | **The tour:** the nearest he comes to a prop is 14.7 cm (his right wingtip, the right bell tower, frame 480 of 623), measured at his wingtips, toes and front claws. The window covers him in 0 of 623 frames. His highest wingtip reaches 3.66 m, and the mesh's highest point 3.56 m. **Drafts of the tour:** the first went 10.7 cm into the right tower, the window covered him in 59 frames (its front passes were too low), and its wingtip reached 3.99 m. Two more went 1.4 cm and 5.6 cm into the towers before the back corners moved forward. **Earlier loops:** the loop before the tour, 7.4 cm and 0 of 252. The first loop, 4.1 cm and 0 of 270 at the props' earlier spots; it flies through both towers at the current ones | — |
| His legs (Blender, side views with his wings folded away for the check, and from below and ahead as you see him) | At first his hind feet hung below him and his feet and claws moved 0 cm against his body in `roam`, `hover`, `glide` and `down`. Now, flying, his hind legs sweep back along the tail and flex, and his front legs ease forward and back; he reaches forward when he hovers, strikes forward at the fire and folds his legs beside him lying down. Over a clip, in `roam` the hind feet travel 20–23 cm, the toes 30–35 cm and the front claws 21–29 cm (the stiff tuck: 6, 12–13 and 12–22 cm; the front stroke you called too much: 34–50 cm, twice as fast); in `glide` 9–22 cm; in `hover` the toes 31 cm and the front claws 22–36 cm; in `breath` 18–34 cm and in `fall` 36–51 cm. Five tuck stances and three swept-back ones were tried before these. **In the tour**, flying (frames 0–200 and 380–600), the hind feet travel 22–26 cm, the toes 31–38 cm and the front claws 16–31 cm, about as before. Over the whole tour they travel more (the toes 69–72 cm), since he drops into `ready` to hover | 02_hover_legs_before.jpg, 02_hover_legs_after.jpg, 03_roam_legs_before.jpg, 03_roam_legs_after.jpg, 04_breath_legs_after.jpg, 06_down_legs_after.jpg, 07_roam_from_below.jpg, 08_hover_from_below.jpg, 09_leg_stances_tried.jpg, 10_hind_legs_swept_back_tried.jpg |
| His fixed spots (Blender, his clips' bone tips placed there against the same bounds) | The fire breath 0.54 m from the nearest prop, the Reduce Motion perch 0.97 m, lying down 0.56 m (the right pine). The earlier lying spot, 2.7 m right and 0.2 m behind the screen, came within 1.3 cm of the right rock at the current spots | — |
| Falls (lying where he'd land from each roam frame) | From 144 of the tour's 623 frames he'd land on part of a low prop, at worst 35 cm into the left rock (F61); 61 of 252 on the loop before. The first loop at the earlier spots: 121 of 270, onto the bell towers then beside the screen | — |
| Lying down | At the down pose his lowest point rests on the floor with his pivot 0.33 m up (0.67 m before his tail and wings were raised) | — |
| The look | A three.js viewer (a private artifact) plays all six clips on the GLB in the room with the story's props. It shows the first loop at the props' earlier spots | — |
| The fire breath (Blender EEVEE, plain sRGB, the `breath` clip from your side and from his left at 1.15–2.6 s; the old fire rendered from the previous `rukul.blend` in git) | Before: a fixed cone of hard-edged layers that scales up and back. After: a turbulent stream that billows, white-yellow at his mouth and orange-red further out, with embers flying past and smoke rolling off its end. Its white core reads a little less bright than the old cutout's. PICO renders emissive and blended materials its own way, so the look on the emulator or headset may differ | 14_fire_before_after.jpg |
| The tour, rendered (Blender Workbench, from the exported `rukul.blend`) | **From above:** the path coloured by height, a dot every second, and Rukul to scale at the hover. **From your seat, facing the window** (about 110° across, like a headset): he's high in front of you, and at your sides when he swoops and turns, where you'd turn your head. The window hides him behind its middle, and the hover sits at the left edge of that view. A video from behind your seat plays the whole loop; it isn't in the repo | 11_tour_from_above.jpg, 12_tour_from_your_seat.jpg |
| The emulator (`PICO_6.1`, bundle 6.1.0) | The build of `5cb142d`: the room opens in Full Space (2.7 s) and Rukul loads (7.9 s, then 6.0 s) and flies his loop around the props; the window opened 1.59 m up lifts him 0.19 m. One run ended when the home launcher came up (the window went to the background); the next stayed. The first leg build: Rukul fades in (`creature_appear act=roam fade_ms=400`), and you saw his legs hang straight. The dragon stances ran on it too, and you asked for more flex, the hind legs nearer the tail and more front-leg movement; then the flexing build, and you found the front legs too busy. The tour build, which also has the calmer front legs, ran on 2026-10-30: Rukul loads (8.1 s, `roam_s=25.96`), fades in and flies the tour. Eight screenshots over about 90 s caught him overhead in front, close at your left, beside the right tower, and out of view between them; in none does the window cover him. Its fire breath and fall weren't triggered. Each emulator session ended in an orderly shutdown; the third log shows its window asked to close (`EmulatorQtWindow::slot_requestClose` after a guest system sync), the first two then an access violation on exit, and the tour's session closed the same way. Nothing in the logs points at the app | 01_emulator_roam.jpg, 05_emulator_roam_log.txt, 13_emulator_tour.jpg |

### Findings
- **F58. Rukul's textures are large.** Tripo's eleven textures (4 at 2048², 4 at 1024², 3 at 512²) take about 85 MB of GPU memory uncompressed, on top of Rukul's Wrath's 144k prop triangles.
- **F59. His path is fitted to the story's prop spots.** It was fitted to Rukul's Wrath's room spots and sizes, `RoomConfig.SCALE` 2.5 and a window 1.4 m up and 1.75 m away. Moving a prop in the Room card, resizing one, another `room_scale` or a window much nearer or further can put a prop in his way, as `c2caee6` did. After such a change, rebuild him (`tools/blender/build_rukul.py`, which reads the story's spots) and read `roam.check` in `rukul.path.json`. Clearance is measured at the bone tips, so a wing between two tips can still graze a prop.
- **F60. His wingtips reach 3.6 m on the hardest upstrokes** (the mesh's highest point over the roam: 3.56 m on the tour, where `TIP_MAX` trims his upstroke and bank high up; 3.6 m on the loop before, behind the screen; 3.4 m on the first loop), higher than most ceilings. Passthrough has no ceiling check. An earlier note here said about 2.5 m; measured on the mesh, the first loop already reached 3.4 m.
- **F61. A fall can land him on a low prop.** He falls straight down where he is, so from about a quarter of his loop he'd lie partly through a rock or a pine behind the screen. `CreatureStaging.landing` doesn't look at the props.
- **F62. The baked fire is near a joint limit and has glTF's limits.**
  - Its 70 particle bones bring his skin to 127 joints. Renderers often cap a skin at 128 or 256 joints, and PICO's cap isn't documented, so this needs a run on the emulator or headset.
  - glTF has no camera-facing sprites, no additive blending and no per-part fade. So each puff is a lumpy translucent blob that shrinks away instead of fading, and blended puffs in one mesh can draw in the wrong order.
  - The Spatial Editor layer has none of these limits.
- **F63. Spatial Editor 6.1.9's Particle component, as the window shows it.**
  - It follows RealityKit's emitter more than Unity's: an Emitter tab (Auto Play, Loop, emission and idle durations, Warmup, Shape) and a Particles tab (birth rate and bursts, simulation and description space, lifetime, speed, mass, size, size over life, spreading angle, rotation, max count, colour, rendering and material, trail, collision, Motion, Noise, attractor, vortex, camera fade, spline).
  - Max Particle Count stops at 255. Gravity is only Motion's acceleration vector, in the description space. Noise has strength, scale, animation speed, seed, octaves and an integer frequency. A range is "Random Between Two Constants" (saved as `value` = min, `range` = max).
  - A cone emits along its node's +y; Emission Space Normal with the spreading angle gives the cone's width.
- **F64. Driving the Editor's window by desktop control is slow and flaky.**
  - The first click after a key press, Escape or a wheel scroll is often lost; a dropdown item takes a slow press (move onto it, hold, release), and only once the particle preview is stopped. A popup can stay open unseen and block the Inspector until Escape.
  - The gradient editor adds a stop on a double-click and drops one dragged off the bar; after a stop's Location changes, its panel shows stale values until the editor is reopened.
  - Building the three layers this way took about an hour. A change to the recipe is quicker done by you in the window, or by a short follow-up of mine with these notes.

### Deviations
- **PRD:** the PRD has no creature. He exists only in the room experiment (see "Room props in Full Space") and adds the content field `creature`.
- **Content hand edit:** the `creature` block was added to both copies of `fantasy-castle-defense.json` by hand, since the editor has no form for it yet; `serve.py --check` passes.
- **The fire's Editor layer:** the recipe's max 300 for the flame, its gravity and its noise scroll speed are adapted to what the Particle component offers, and `Smoke`'s size curve starts at 1.01 (Done, "Skipped or adapted"; F63).
- **Clip playback:** CLAUDE.md said a model's own animation clips aren't played. That stays true for props; Rukul is a skinned model, which PICO 6.1 documents clip playback for.

### Human checklist
- [ ] Watch Rukul's Wrath in the room, on the headset or the emulator: his tour around the props (the swoops, the banked turns, the hover facing you), his legs and his fade-in, the fire at your eyes on `s1-c`, `s2-a` and `s3-c`, and his fall on `s3-a`. The tour, his legs and his fade-in have run on the emulator, but not the fire breath or the fall; nothing has run on a headset.
- [ ] Decide whether his hover in the tour (2 m from you at your front-left, facing you) reads too much like the start of the fire breath, which he breathes from near there.
- [x] Build the fire's particle layer in Spatial Editor, then pack `creatures/rukul_fire.bundle`, build and check. Done on 2026-10-30: I built it in the Editor's window by desktop control, from this recipe; what was set, skipped or adapted is under "The fire's Spatial Editor layer" in Done.
  - Scene `rukul_fire` (`Sources/Scenes/rukul_fire.usda`). Its origin is his mouth and the fire shoots along +z.
  - Under `Root`, three nodes with a Particle component, each playing on start, looping, prewarm off:
    - **`Flame`:**
      - max 300; lifetime 0.45–0.65 s; speed 2.6–3.2; size 0.10–0.18, random start rotation;
      - size over life 0.4 → 2.2;
      - 180 a second from a cone of 9°, radius 0.04;
      - colour over life (1, 0.97, 0.80) α0 → (1, 0.92, 0.55) α1 at 6% → (1, 0.62, 0.15) α0.95 at 30% → (0.85, 0.22, 0.04) α0.6 at 65% → (0.25, 0.08, 0.04) α0;
      - noise strength 0.35, frequency 2, speed 1.5;
      - billboard, blending Transparent.
    - **`Sparks`:**
      - max 120; lifetime 0.7–1.2 s; speed 2.8–4.2; size 0.012–0.03; gravity 0.25;
      - 50 a second from a cone of 16°, radius 0.05;
      - colour over life (1, 0.9, 0.5) α1 → (1, 0.45, 0.1) α1 at 50% → (0.8, 0.15, 0.05) α0;
      - noise 0.8, frequency 3;
      - blending Add.
    - **`Smoke`** (optional):
      - max 80; lifetime 1.1–1.6 s; speed 1.4–2.0; size 0.18–0.28; size over life 1 → 3; gravity −0.08;
      - 30 a second from a cone of 14°, radius 0.06;
      - colour over life (0.18, 0.15, 0.13) α0 → α0.35 at 30% → (0.25, 0.23, 0.22) α0;
      - noise 0.25;
      - blending Transparent.
  - Skip whatever PICO's Particle component doesn't offer, and note it.
- [ ] Watch the fire breath on the emulator or the headset (DBG `creature breath`): the baked flame with the particle layer on top (`creature_fire state=loaded particles=3`, then `on`). Check that the flame runs along his breath, that the sparks' fall (0.25 g) and the smoke's rise (0.08 g) read right, and that the model's 127 joints draw correctly (F62). Nothing of the layer has run on the emulator or a headset yet.
- [ ] Decide whether his 85 MB of textures is fine, or whether to shrink them to 1024² (F58).
- [ ] Decide whether to commit his sources (`rukul.blend`, 32.6 MB, and `rukul_tripo.glb`, 8.8 MB) in Git LFS, or keep them outside the repo.
- [ ] Decide whether the editor should get a form for a story's creature.

## The arcology tower (Arcology Nine, branch `sergio/story/archology9`, 2026-11-09)

### Human request
- "Connect with the blender MCP and help me improve the top side of my tower, once finished lets ensure its added to the project on the archology 9 story."
- They supplied their Tripo model (`a9Tower.glb`) and their concept image.
- They also sent a Room card screenshot with a red circle on the screen's center line, about 1.75 m behind it, read as where the tower stands.
- Once the crown was textured: "That is looking much better, now do the rest of the strucutre". See "The body" below.
- Then a correction, with their emulator screenshot of the modelled body (six of its big pane rows boxed in red) and a render of Tripo's body: "The large, dark rectangular surfaces distributed around the tower's exterior are giant electronic display screens, NOT windows." They're off, since Nine has been shut down. They asked for Tripo's placement, sizes and curvature, smooth near-black faces with a subtle reflection, metal borders, no divisions, and the rest of the tower unchanged. See "The screens" below.

### Done
- **The model** (`tools/blender/build_a9_tower.py`, Blender 5.2 through the Blender MCP bridge):
  - The source is the human's Tripo model, kept as `design/source/scifi-arcology-nine/a9_tower_tripo.glb`. The build first rebuilt only the crown, on Tripo's body. Since the human asked for the rest, it models the whole tower after Tripo's and uses none of its mesh (see "The body" below).
  - The crown, from `CUT_Z` (0.75 of the height) up, after the concept:
    - a collar over the body;
    - a two-stage drum of dark glass between steel floors and pilasters, the upper one stepped in behind a balcony;
    - a deck;
    - four slender corner turrets, each with a corbel, a glass slit, a cap and three spires;
    - four rim spires with glowing beacons;
    - a tiered, finned central spire whose long needle tops everything.
  - Amber light lines run under the floors and round the collar, the deck and the spire's tiers. They glow on their sides only, so they read as lines from below and above.
  - The first crown used flat glTF materials (02, 04, 07). The human turned it down: "I didn't like the low poly style you added, can you improve the texture?" (their emulator screenshot showed a flat, dark crown). See "The crown's texture" below.
  - The crown parts are single-sided, closed shells.
  - The build scales the tower back to 1.0 unit tall. It writes `a9_tower.blend`, which keeps both parts' procedural materials (on the hidden `A9BodySource` and `A9CrownSource`), and `a9_tower.glb`.
  - The GLB is one node with two primitives (the body, 11,952 triangles, and the crown, 11,490), 23,442 triangles in all, with no glTF extensions, at 4.2 MB. Tripo's was 17.1 MB; the version with Tripo's body had 82,098 triangles at 6.3 MB. The build takes 11 s. Renders are in docs/evidence/a9-tower/.
- **The prop:** added through the content editor's own API, the same calls its Props tab makes.
  - `a9_tower` is in the catalog at 1800 dp, the most the editor allows, so it stands 3.6 m tall in the room. It has `halfWidthFrac` 0.30 (0.29 with Tripo's body: the spines' feet reach a little further), and its model is `assets/props/a9_tower.glb`.
  - The editor's probe found no errors or warnings: 1.0 tall, centred, textures within 2048.
- **The story:** Arcology Nine has the tower as its first room-only prop (`ROOM_1`): `{"asset": "a9_tower", "room": {"x": 0, "z": -1.75, "yawDeg": 0}}`. It was saved through the editor, which validated it and wrote both copies.

### The crown's texture (the human's feedback, same day)
- **Shapes:** every edge sharper than 35° has a 0.0007 chamfer (2.5 mm in the room) under weighted normals, so it catches the light. The spires are 12-sided and smooth.
- **Three procedural Cycles materials, baked:**
  - steel plating in an aligned grid of two-tone panels with fine seams, a few smaller plates set in or raised, rare tiny amber lights like those on Tripo's body, grime, and streaks down the walls (not on decks);
  - glass in a grid of framed windows, some showing a dim room, some lit amber or white;
  - segmented amber light lines.
- **Pattern coordinates:** every part carries pattern coordinates that run round its own axis, or across a block's faces, so panels stand upright and stay one size. Caps and decks carry rings.
- **The bake** (Cycles, 2048² for colour, normal and emission, 1024² for roughness and occlusion):
  - The crown gets its own atlas. Its horizontal faces get a third of their share (`CAP_UV_SCALE`), since they're mostly hidden between the stacked bands.
  - The colour is darkened lightly by ambient occlusion. Roughness and metal are packed as glTF's metallicRoughness reads them.
  - Every gap between the islands is filled from its neighbours (`fill_gaps`).
  - The crown then has one textured material, `A9_Crown`, with colour, metallicRoughness, normal and emissive maps.
- **Tuned on the emulator, not in Blender:** the steel is glossy (roughness 0.12–0.26, near Tripo's light frames) and light (its baked colour's median is 0.57 in sRGB, against Tripo's 0.42 overall and 0.56 on its frames). Blender's bright preview makes it look nearly white (11), but PICO renders it light steel grey beside the body (14). The same crown before these fixes rendered charcoal there (15).

### The body (the human's request, same day)
- **Shapes, after Tripo's body** (its measured profile, storeys and spines; docs/evidence/a9-tower/16_tripo_body_front.jpg against 17_modelled_front.jpg):
  - a round podium in two steps;
  - a ground-floor arcade: a pier every 15° on a sloping foot, before glazing lit from inside. The entrance at the front is a recess between two portal piers, its back wall lit, under a lintel and a canopy with a light line;
  - a cornice in three steps, with a light line;
  - a cone of seven storeys whose glazing tapers from a radius of 0.244 to 0.100 (Tripo's, frames included: 0.252 to 0.108). Each storey has a row of big panes (screens since the human's correction; see "The screens"), a sill and a steel band of small windows, under a ledge with a light line beneath it;
  - eight pilasters, each a plate with a rib. Those 45° off the front and the back keep their bearing and carry the crown's turrets. Those beside the middle keep their distance from it instead, so they stand nearly upright from the front, as Tripo's do, and come down to the ground as the entrance's portal piers;
  - down each side, a buttress spine like Tripo's: a plate between two rails that converge to a finial, a channel of dark panes down its middle with a rib at every ledge, on a foot in two steps (21).
- **Only what shows:** the body's parts are open where nothing sees in (the glazing's inside, the podium's underside, ends buried in other parts), so its atlas holds only what shows. Hard edges get a 0.001 chamfer (3.4 mm in the room), like the crown's.
- **Materials, baked into the body's own atlas** (the crown's sizes):
  - the crown's steel;
  - tinted panes in steel frames, a few lit: the storeys' curtain walls at first, now only the spines' channels;
  - steel bands with small windows punched in them, about 14% lit (the crown's windows: about a quarter);
  - the arcade's glazing, every pane aglow;
  - the light lines.
- **Windows:** each of the body's rows holds whole windows, so none is cut at a ledge or a sill, and their sides stand upright (F72). The body's glass has softer frames and a little less gloss than the crown's, since sharper ones glinted in Blender's sun.
- **Triangles:** the body had 9,288 (Tripo's had 70,608), so the tower had 20,778 and Arcology Nine's props 21,178, under the 60k guideline (F67). The screens since add 2,664.
- **Tuned on the emulator** (F71): a first body of dark glass rendered nearly black in PICO (25). Steel window bands, steel pane frames, lighter tinted glass and a bolder lattice (wider pilasters, deeper ledges) bring it to the crown's light grey (22, 23).
- From the seat in the room, the window still hides most of the body; its base shows under the console when the window opens high (24, F68).

### The screens (the human's correction, same day)
- **Where Tripo put them:** the build cast rays at Tripo's facade all the way round and unrolled its colour into a map, bearing across and height down (26; the modelled tower's is 27).
  - Its large dark rectangles stand in eight rows. Rows with a screen in every bay alternate with rows where only the centre bays, front and back, have one, with a narrow screen (about 12°) beside each. A stacked pair fills each centre bay under the crown.
  - The screens are the facade's outermost faces, each with a bright rim, between recessed rows of small lit windows (F73).
- **What the build does now** (`screen_row`, `Parts.screen`): each storey's row of big panes is a row of screens, after Tripo's rows (`ROW_SCREENS`, from the bottom: every bay, narrow, every bay, narrow, every bay, every bay, the centre pairs).
  - Tripo's eight rows map onto the seven storeys; its thin row of centre screens only, the fifth from the bottom, is left out.
  - Each screen is one smooth display, slightly curved with the storey's cone, set between the beams. A bright steel bezel 0.0035 wide stands 0.0035 off the wall (1.2 cm in the room), and the face sits inside it at 0.0015.
  - The bezels reach into the pilasters and the spines' rails, sit on the ledge and stop under the sill, so their outer sides show only where a narrow screen meets small windows. Bays without a screen get small windows.
  - The screens' row now takes 0.64 of a storey's wall (0.58 before): Tripo's screens fill about 0.6 of a storey, so the band of small windows above each row is a little narrower.
- **What stays:** the silhouette and the framework (podium, arcade, cornice, ledges, sills, light lines, pilasters, spines) and the crown are as they were. The pilasters 45° off the front and the back carry the crown's turrets, so they split each of Tripo's wide side screens in two. The spines keep their channel of tinted panes, which aren't screens.
- **The screens' material:** one near-black, blue-grey surface, glossy (roughness 0.22–0.34) with faint smudges and a faint sheen toward each screen's top. There's no emission, image or division, since the screens are off. In Tripo's own colour (its texels' median) they rendered as holes in PICO, so they're a little lighter (F74). The bezels are clean, bright steel.
- **Triangles:** the body has 11,952 with its screens, so the tower has 23,442 and Arcology Nine's props 23,842, under the 60k guideline (F67). The GLB is 4.2 MB.
- **On the emulator:** the screens read as smooth dark displays in light bezels, in Tripo's rhythm of rows (30, 31). From the seat, the bottom storeys' screens show under the console (32).

### Findings
- **F65. Tripo's crown was loose fragments, and only on the front.** Above the turret band the mesh was 263 disconnected pieces, none joined to the body. Its turrets stood only on the front half, since Tripo works from one image. That made cutting the crown off clean, and rebuilding it easier than straightening the spikes. The rebuilt crown is four-fold, so any yaw works.
- **F66. From a seat in the room, the deck's rim hides the central spire's lower part.**
  - With the tower 1.75 m behind the screen and the eyes about 1.3 m up, everything on the spire below about 0.89 of Tripo's height sits behind the deck's rim.
  - A first crown with the needle ending at Tripo's top showed only its tip.
  - The build lowers the deck to 0.835 and raises the needle to 1.07, then scales the tower back to 1.0. The spire's top fifth now shows, above the turrets' spires (docs/evidence/a9-tower/02_flat_crown_from_your_seat.jpg).
- **F67. Tripo's mesh put Arcology Nine over the 60k triangle guideline; the modelled tower doesn't.** With Tripo's body (70.6k triangles) and the textured crown, its props had 82,498, and `--check` warned. The modelled body has 11,952 with its screens, so the tower has 23,442 and the story's props 23,842. `--check` no longer warns for Arcology Nine.
- **F68. The window's height decides how much of the crown shows.**
  - PICO opens the window at the user's eye height, and the screen's top edge is the window's top: 0.72 m above its center, 1.75 m away.
  - At the tower's axis, 3.5 m away, everything below about 1.44 m above the window's center is hidden behind the screen. The crown starts 2.52 m up and the needle tops out at 3.6 m.
  - With the window 1.2 m up (seated), the whole crown shows. At 1.59 m (the emulator's first launch), its top half shows. At 2.07 m (its second launch, with the emulator's head moved), only the needle's tip shows above the screen, and the tower's base shows under the console (docs/evidence/a9-tower/08_emulator_room_window_high.jpg).
  - Moving the tower nearer the screen lowers that line. Its axis can come no nearer than about 1.05 m behind the screen, its footprint's radius.
- **F69. PICO renders a model's flat-lit colour much darker than Blender does, and Tripo's textures hide it.**
  - Tripo's colour maps have their lighting and highlights baked in, so its body looks light in PICO.
  - A crown with the same median colour rendered charcoal beside it. That held for the flat crown (base 0.43 sRGB) and for the first textured one, whose steel was set lighter.
  - Three causes, found one at a time:
    - The ambient-occlusion bake reached too far (0.02 model units, more than most gaps between the crown's parts). It called nearly every wall occluded and halved the colour (median 0.41 instead of 0.68); 0.006 and a floor of 0.8 fixed it.
    - A satin finish got little light: PICO's surfaces take much of their brightness from reflections.
    - The atlas had black gaps between its UV islands, which PICO's smaller mip levels blend in.
  - Judge colours on the emulator: Blender's preview is far brighter.
- **F70. Cycles' Bevel shader node breaks the normal bake on parts that touch.** The crown's bands stack with their caps touching, so the node rounded their normals against the neighbouring parts. A sixth of the normal map came out invalid (blue under 0.5). The modelled chamfers replace the node, and the normal map is now all valid.
- **F71. A large area of dark glass renders nearly black in PICO.**
  - The first modelled body used the crown's glass (linear 0.01–0.04) for its small windows, and similar panes.
  - On the crown's two small drums, that glass reads as dark windows among light steel. On the body, about two-thirds glass, it read as a black cone with grey lines (docs/evidence/a9-tower/25_emulator_first_body_dark_glass.jpg).
  - Tripo's body, in the same light, is mostly light lattice with black panels between.
  - Rows of steel with punched windows, steel pane frames and lighter tinted glass fixed it.
- **F72. On a tapering part, pattern coordinates measured at each vertex's radius make panels lean.**
  - The crown's `cylinder_uv` measures arc length at each vertex's own radius. Up a cone that radius shrinks, so a window's side, at a constant arc length, drifts round the axis as it rises.
  - On the body's front, the mullions leaned by about a pane per row.
  - The body's rows measure arc length at one radius each, so their windows' sides follow the bearing and stand upright.
- **F73. Tripo's screens are the outermost faces of its facade, with its rows of small lit windows set deep between them.**
  - Rays cast at Tripo's facade at every bearing and height map its colour and depth.
  - Each screen's face follows the tower's taper. Its rim is level with it, its ledges stand about 0.004 proud, and the rows of lit windows between the screens are set back 0.02–0.035.
  - The face is a dark blue-grey (sRGB 0.115, 0.148, 0.169), satin (roughness 0.55) and not metal.
  - Tripo's screens fill about 0.6 of a storey's height. Its centre bays keep a constant bearing (±15°), so they narrow toward the top.
  - The modelled screens stand proud too, but only as far as the sill above them: the framework stays as it was.
- **F74. In Tripo's colour, a screen renders as a hole in PICO.**
  - The emulator drew screens in Tripo's colour (luminance about 0.018 linear) at sRGB 0.065, black, as it drew Tripo's own (docs/evidence/a9-tower/13_emulator_textured_beside_screen.jpg and 33_emulator_screens_in_tripos_colour.jpg).
  - PICO draws flat colour at about 0.3 of it, the steel as well (F69).
  - It adds almost no reflection to dark glass: the first body's curtain walls, at roughness 0.08, showed none.
  - The screens are lifted to linear 0.034–0.050, which shows at about 0.08, still near-black. They're also glossier, with a faint sheen toward their tops for the reflection.
  - Lift `SCREEN_DARK` further if the headset still shows holes.

### Checks
- **Tests and build:** `:core:test` (258) and `testDebugUnitTest` (14) pass on a fresh run (`--rerun-tasks`), including `PropFilesTest` (every catalog entry has its model). The content editor's tests (222) pass, and the debug APK builds with the modelled tower and the story in it. All of this was rerun with the screens.
- **The modelled tower:** applied through the editor's Props API (`/api/props/apply`), as each version before it. The editor's probe passes it with no errors or warnings: 23,442 triangles with the screens, eight textures, none over 2048, and `halfWidthFrac` 0.30. Each replaced model goes to the editor's trash.
- **The screens, on the emulator:**
  - In the room: `room_open_result result=allowed`; `prop_bounds asset=a9_tower slot=ROOM_1 min=-1.050,0.000,-4.495 max=1.050,3.600,-2.503 space=room`; `props_placed ... count=7 ... blocked=0` (32).
  - Up close through the two switches: `prop_bounds asset=a9_tower slot=LEFT_FLANK min=-1.061,-0.108,0.005 max=-0.619,0.649,0.424` (30, 31).
  - Measured on the screenshots, the darkest 3% of the tower's pixels are sRGB 0.061 in Tripo's colour and 0.078 lifted (F74).
  - There was no FATAL or ANR, and nothing in the crash buffer. The app was relaunched afterwards, so the switches are off.
- **Content check:** `--check` reports only the earlier `lantern_post` error (the untracked model) and no longer warns about Arcology Nine's triangles (F67). Four other stories warn about theirs, as before.
- **Emulator, beginning Arcology Nine opens the room** (`room_open_result result=allowed`):
  - `prop_loaded asset=a9_tower ... size=0.583,1.000,0.553`.
  - `prop_bounds asset=a9_tower slot=ROOM_1 min=-1.050,0.000,-4.496 max=1.050,3.600,-2.504 space=room`: 3.6 m tall, its axis 1.75 m behind the window (which stood at the fallback 1.75 m).
  - `props_placed set=story space=room count=7 ... blocked=0`.
  - A later launch measured the window 3.4 m away and turned 24°. The tower stood behind it again; `blocked=1` was the cargo crate, between the user and that far window.
  - The emulator's head looked down on the room from above. The first launch opened the window out of view, and a relaunch brought it into view, with the tower's base under the console (24).
  - **Up close in PICO:** two debug switches stand the tower beside the screen in the flank slots, shrunk to fit: `room_props off` and `prop_swap light_post:a9_tower`. Neither is saved. The modelled tower renders light steel grey, its dark pane rows and light window bands in turn, light lines under every ledge, and the arcade aglow (22, 23).
  - There was no FATAL or ANR. The app was relaunched afterwards, so the switches are off.
- **Earlier, with Tripo's body:** the crown rendered with its materials and light lines from the side (07; the emulator's head stood about 2.5 m to the right of the seat). A relaunch faced the window (08, F68). Up close, the textured crown rendered light steel beside Tripo's body (13, 14). One run paused itself with `reason=USER` right after the room opened, from input on the emulator, not from a DBG command.

### Human checklist
- [ ] On the headset, look from your usual seat: does the crown rise above the screen? If the window opens high and hides it (F68), move the tower nearer the screen in the Room card (its axis no nearer than about 1.05 m behind it), or beside the screen.
- [ ] Decide whether 3.6 m (1800 dp, the editor's most) is the height you want.
- [ ] Decide whether the modelled tower suits the story, crown and body, beside Tripo's original (docs/evidence/a9-tower/16_tripo_body_front.jpg and 28_screens_front.jpg), or what to change. Its shapes, colours, panel sizes and roughness are constants and part functions in `tools/blender/build_a9_tower.py`, rebuilt through the Blender MCP and re-applied in the Props tab. Judge colours on the emulator or headset (F69, F71).
- [ ] Check the screens are what you meant. Their rows follow Tripo's (26 against 27), but the pilasters at 45° split Tripo's wide side screens in two. On the headset, check they read as dark screens, not holes or grey panels (`SCREEN_DARK`, F74). Since "Nine's eye on the tower" below, this is how they look after a won story's epilogue.

## Nine's eye on the tower (Arcology Nine, branch `sergio/story/archology9`, 2026-11-09)

### Human request
- With their eye image (a blue digital eye, 1774 × 887): "I want the screens to show this eye."
- "It they should also be animated so the image slowly zooms in and out."
- "I would also like the screens to be slightly emissive with a glowing blue light."
- "Use the Blender MCP to achieve this if possible."
- "The screens should also just down in the case the player beats the 3 scenarios and reaches the outro."
- Asked how (PICO can't animate a texture inside a GLB: its PBR materials have no UV transform, blend shapes move only positions, and glTF clips play only on skinned meshes), they chose a Spatial Editor shader graph for the zoom over an all-Blender trick (recessed screens with growing eye panels behind them). For the shutdown they chose "flicker, then off".

### Done
- **The model** (`tools/blender/build_a9_tower.py`, through the Blender MCP):
  - The human's eye is kept as `design/source/scifi-arcology-nine/a9_eye.png`. The build loads it at 1024 × 512 (`EYE_SIZE`).
  - Every screen face gets its own crop of the eye (the `Display` UV layer, `Parts.screen`): the eye fills the screen, its middle on the screen's middle, cut at the sides or top and bottom as the screen's shape needs. Wide screens show the whole eye, narrow ones the iris, each half of a stacked pair a band through the pupil.
  - At the join the screens move from the body's atlas to their own material, `a9_display`, and their crops become their UVs. Their islands in the atlas shrink to specks first (`SCREEN_UV_SCALE`), so the atlas loses nothing.
  - `a9_display` in the GLB is a still picture: a dark base (`DISPLAY_OFF`, the lifted `SCREEN_DARK`) with the eye in its emission at 0.85. The content editor's preview shows it, and the app falls back to it.
  - The GLB now has three primitives, `A9_Body`, `a9_display` and `A9_Crown`: 23,442 triangles as before, 4.5 MB (the eye adds 0.25 MB). Evidence 34 and 35.
- **The shader graph** (Spatial Editor 6.1.7 on this Mac, through its MCP):
  - Scene `a9_display` (`editor-asset/src/main/res3d/SpatialPackContent/Sources/Scenes/a9_display.usda`) holds a hidden plane whose material is the shader graph. Its eye is `Sources/Textures/a9_eye.jpg` (1024 × 512), and a copy of the material is in `Sources/Materials/a9_display.usda`.
  - The graph: texture coordinates scaled about (0.5, 0.5) by `uv_scale` (multiply and add nodes; Place 2D is uncatalogued for runtime), the eye (clamped), times a blue tint (0.8, 0.9, 1.0), times `glow`, times `power`, into the emission; the dark base, roughness 0.28, no metal. Its inputs `uv_scale`, `glow` and `power` are the runtime parameters.
  - Authored as USDA, validated, previewed (36 at `uv_scale` 1, 37 at 0.6), committed, then packed with the window closed: `pico-cli editor pack ... --scene-files Sources/Scenes/a9_display.usda --output-path app/src/main/assets/a9_display.bundle --bundle-name a9_display` (1.9 MB, Git LFS). The material's path in the bundle is `a9_display/Root/a9_display/DefaultMaterial`.
- **Core:**
  - `PropAsset.display` (the catalog's `"display"`): the model's material of that name takes the bundle's shader graph of the same name. `ContentValidator` checks the name only, with the effect's rule.
  - `DisplayMoments.on(phase)`: off for `Epilogue` and `Won` only, so a loss, a new run and the lobby are on. `DisplayState`, `DisplayControl.commands` (power curves and zoom pause/resume), `power()` and `zoom()`, with the timing in `DisplayConfigCore`: the zoom 1.0 to 1.3 over 8 s each way; a 400 ms fade on; the shutdown's two dips 350 ms apart, then a fade, about 1 s (PRD SP-09: no flashing faster than 3 Hz); under Reduce Motion an 800 ms fade instead (D-23).
  - Tests: `DisplayTest` (11: the phase rule, a win, a new run, a loss, pauses, Reduce Motion, the curves, SP-09, the zoom), and the catalog's codec, validator and file tests (every display has its bundle and names a material of its model).
- **App:**
  - `PropDisplays` (`ecs/`, owned by `PropRenderer`): per placed copy it finds the model's material by name, loads the shader graph from the bundle (off the main thread), sets `glow`, `uv_scale` and `power`, and puts it in the material's slot. Its zoom is a looping tween of `uv_scale` (`bindMaterial`), paused and resumed with the run; its power steps every 16 ms along the curve. Without the bundle, the material or its parameters, the copy keeps the GLB's still picture, whose emission the power dims.
  - `BundleShelf` (`ecs/`) now loads and closes the bundles of a renderer's effects and displays.
  - `StoryDirector` sends the display's moment after every step and on `attach`; `TheaterSession` adds the run's pause and Reduce Motion and passes the state to the window's renderer and the room's.
  - DBG `display <on|off|story>` and `display_fallback <on|off>`; `dump_state` adds `display` and `room_display`.
- **Content editor:** the probe lists a model's `materialNames`; the Props tab has a Display picker (bundles named like one of the model's materials); `--check` flags a display without its bundle or its material. Tests: 4 new (226 in all).
- **Fix, found on the way (F80):** Pause → Restart no longer leaves the new run paused.

### Findings
- **F75. PICO keeps a glTF material's name.** The loaded tower's entity `A9Tower` has a ModelComponent whose material 1 is named `a9_display`, so the app finds a display's screens by name (`prop_display ... entity=A9Tower index=1`).
- **F76. A tween's `bindMaterial(index, "<name>")` drives a shader graph's own input.** The zoom's tween of `uv_scale` runs in PICO and reads back moving (0.966, 0.991, 0.840 a few seconds apart); its controller pauses and resumes it.
- **F77. Spatial Editor's material validator rejects a graph whose visible colour comes only through the material's inputs** (`visual_effect_likely_invisible`, 30 of 100). With the tint and the dark base as constants on their nodes it passes (40 of 100, a warning). Only the material's inputs become runtime parameters (`uv_scale`, `glow`, `power`). Previewing needs the Editor's window (`show_editor_window`), and its screenshot camera only looked straight down (a `look_at` put it 720 m up), so the preview plane was laid flat to shoot it.
- **F78. The first shader graph load from a bundle took about 2.9 s** in the room (`load_ms=2865`), so the tower stood that much later than the other props; the second copy, around the window, took 1 ms.
- **F79. The emulator records the screen at one frame a second** (16 frames in 16 s), so the 1-second flicker can't be watched in a recording (42: on, mid-shutdown, off). Its log, `prop_display_power curve=flicker_off power=0.00 ms=1016`, and `DisplayTest` cover it; its look is for the headset.
- **F80. Pause, then Restart, left the session paused** (from before this work): the new run's clip showed its thumbnail and never played, and swings, the creature and the displays stayed frozen. `StoryDirector.attach` now resumes the session when the new run isn't paused: `run_restarted`, then `video_resumed`, and the clip and the zoom run.

### Checks
- **Tests and build:** `:core:test` (273) and `testDebugUnitTest` (14) pass on a fresh run (`--rerun-tasks`); the content editor's tests (226) pass. The debug APK builds, and `pico-cli app bundle verify` finds its three bundles stored uncompressed.
- **Content check:** `--check` reports only the earlier `lantern_post` error (the untracked model).
- **Emulator** (Arcology Nine, Rook):
  - In the room: `prop_display_bundle display=a9_display`, then `prop_display asset=a9_tower slot=ROOM_1 display=a9_display surface=shader entity=A9Tower index=1 params=uv_scale|glow|power driver=tween load_ms=2865 space=room` (38).
  - Up close, through `room_props off` and `prop_swap light_post:a9_tower`: both copies `surface=shader`; the screens show the eye, glowing (39).
  - Zoom: `room_display=on,1.00,1,shader@playing@14.00:0.966`, then `@17.00:0.991`, then `@21.00:0.840`.
  - Pause: `prop_display state=zoom_pause ... paused=true`, the zoom held at 0.840 over 3 s, then `zoom_resume`. Reduce Motion the same (`still`), and back.
  - A win (`autoplay safe`): at `to=EPILOGUE`, `prop_display_moment phase=EPILOGUE on=false`, `prop_display state=zoom_pause+off:flicker_off`, `prop_display_power curve=flicker_off power=0.00 ms=1016`; nothing at `to=WON` (`display=off,0.00`). The screens go dark (40, 42).
  - Play again: `run_restarted`, `prop_display state=on+zoom_resume`, `curve=fade_in power=1.00 ms=410`, with no second `props_placed`.
  - Under Reduce Motion a win logs `off:fade_off ... ms=816` (no flicker), and Play again `on` without the zoom until Reduce Motion is off.
  - A loss (`autoplay losing`): no `prop_display` event, `display=on` on the results, and none after Try again.
  - Pause, then Restart: `video_resumed`, `clip_pos_ms` moving (6126, then 9467), the swing and the zoom running (F80).
  - Fallback (`display_fallback on`, the story begun again): `prop_display_missing ... reason=forced`, `surface=pbr`, the GLB's still eye; `display off` flickers it dark too (41: the shader zoomed in, the still picture, both dark).
  - No FATAL or ANR; the only errors are the emulator's video codec messages. The app was relaunched afterwards, so the switches are off.

### Human checklist
- [ ] On the headset, look at the screens: the eye's brightness and blue (`DisplayConfig.GLOW` 0.85, the shader's tint), the zoom's depth and speed (`DisplayConfigCore` `ZOOM_MAX` 1.3, `ZOOM_SWEEP_S` 8 s), and whether every screen showing its own eye is what you meant.
- [ ] Win a run and watch the shutdown at the epilogue: two flickers, then dark (`FLICKER_OFF`). Do you want it longer, or the screens' "off" darker or lighter (`DISPLAY_OFF`)?
- [ ] When the room opens, check the tower doesn't pop in at full glow while the other props fade in, and whether its later arrival (F78) bothers you.
- [ ] Check the eye isn't upside down on the screens (the shader samples its own copy of the image).

## Introductions without a length limit (2026-11-09)

### Human request
- "I want to make a quit update to Arcologyy 9 introduction but the character limit is not letting me save, remove that safeguard."

### Done
- The introduction's limit is gone (FR-21 said 320; it became 640 on 2026-10-29): `ContentLimits.INTRO` and its check in `ContentValidator` are removed, the content editor no longer reads it (`kotlin_facts.STORY_LIMITS`, `validate.py`), and its Introduction field shows no counter. The other text limits stay.
- Tests: `ContentValidatorTest.storyIntro_hasNoLengthLimit`, and in the editor `test_an_introduction_has_no_length_limit` and a `test_kotlin_facts` check.

### Checks
- `:core:test` (274) and `testDebugUnitTest` (14) pass, and the app compiles; the content editor's tests (227) pass; `--check` reports only the earlier `lantern_post` error.

### Human checklist
- [ ] Restart the content editor to save the longer introduction (a running editor still has the old rule), and check how it reads in the console.
- [ ] If Arcology Nine's introduction has a voice track, record it again for the new text.

## The screens' glow (Arcology Nine, branch `sergio/story/archology9-followup`, 2026-11-10)

### Human request
- With a close-up of the tower's screens: "Now add the emission from the screens. I currently don't see any glow coming from them."

### Done
- **The model** (`tools/blender/build_a9_tower.py`; headless Blender 5.2.1, as the Blender MCP bridge didn't answer):
  - Each screen gets a halo: a ring from 2 mm inside its face's edge to 2.4 cm outside it (8.6 cm in the room), 0.8 mm in front of its bezel, with rounded corners. A stacked pair shares one ring: a ring per face crossed onto the other face.
  - Material `a9_display_glow`: its light is the emissive factor `GLOW_COLOR` (0.06, 0.30, 1.0), and its falloff the alpha of a 4 × 128 PNG (`glow_profile`): from 0 at the ring's inner edge up to 1 at the face's edge, then down to 0 as (1 − s)^1.6. Its base colour is the same blue, so Blender and the content editor's preview blend it as a soft blue glow (43).
  - The halos are built after the bake, so they shade nothing. The GLB has four primitives: 25,802 triangles (2,360 of them the halos), 4.7 MB.
- **App** (`PropDisplays`, `DisplayConfig`): `glowOf` finds `<display>_glow` in each placed copy and makes it additive, black and metallic (only its light shows), with back faces culled and no depth writes; in the room it also skips the depth test. Its light is `HALO` (1.0) times the GLB's, and the power moves its alpha (`setBaseColor(0, 0, 0, power)`), so the glow flickers off at a won epilogue and fades back on with the screens.
- **Applied** through the content editor's prop apply, on a temporary editor (port 8767; the running one has `main`'s code): `assets/props/a9_tower.glb` is byte-identical to the build, and the catalog didn't change.

### Findings
- **F81. glTF decodes an emissive texture as sRGB, and PICO's ADD blend multiplies the colour by the alpha** (PICO's own ADD demo: the additive contribution shrinks as alpha drops). The first two halos put their falloff in both, so their light fell as about (1 − t)^4.5, gone by the bezel's edge: they only tinted the bezels (45, left). Now the falloff lives only in the alpha (linear), and the light is a constant.
- **F82. The ledges (1 cm out) and pilasters (1.15 cm) stand in front of the halo**, while the bezels stand only 3.5 mm out, so they hid most of the ring even with the right falloff. In the room the halo skips the depth test (`setDepthTest(false)`, PICO 6.1) and lies over them like bloom; back-face culling keeps the far side's halos hidden, and the window still draws over the halos behind it (F45). Around the window the halo keeps the test, so it can't draw over the window's panels.
- **F83. A pale blue (0.40, 0.65, 1.0) added up to white** on the light steel (45, middle). A nearly pure blue (0.06, 0.30, 1.0) reads as blue light (45, right; 44).

### Checks
- **Tests and build:** `:core:test` (274) and `testDebugUnitTest` (14) pass on a fresh run (`--rerun-tasks`), and the content editor's tests (227) pass. `--check` reports only the earlier `lantern_post` error (the untracked model). `pico-cli app bundle verify` finds the three bundles stored uncompressed.
- **Emulator** (Arcology Nine, Rook, in the room):
  - `prop_display asset=a9_tower slot=ROOM_1 display=a9_display surface=shader ... glow=true load_ms=76 space=room`. A blue glow surrounds every screen, over its bezel, the ledges and the pilasters (44).
  - `display off`: `prop_display state=zoom_pause+off:flicker_off`, then `prop_display_power curve=flicker_off power=0.00 ms=1011`. The halos go out with the pictures (46). `display story`: `curve=fade_in power=1.00 ms=400`, and they're back.
  - Around the window (the Sunlit Grove with `room_props off` and `prop_swap enchanted_pine_tree:a9_tower`): three copies, `surface=shader ... glow=true`. Their halos sit behind the ledges and pilasters (the depth test on) and nothing draws over the window's panels (47).
  - No FATAL, ANR or exceptions in the app's error log. The overrides are off again.

### Human checklist
- [ ] On the headset, judge the glow's strength and reach (`DisplayConfig.HALO` 1.0; `GLOW_REACH`, `GLOW_FALLOFF` and `GLOW_COLOR` in the build), and whether it lying over the ledges and pilasters reads as light rather than a sticker.
- [ ] Walk round the tower and check no halo shows through it at the sides.
- [ ] Win a run and watch the glow go out with the screens.

## The whole screen glows (Arcology Nine, branch `sergio/story/archology9-followup`, 2026-11-10)

### Human request
- With a close-up of a screen after the halos: "only around the screen we have this emissive material, but I think you misunderstood. The entire screen needs to be emissive. The eye needs to be emissive as well. Not just around it, but the entire thing."
- "So commit what you currently have first, and then iterate again": the halos are commit `129b4b4`.

### Done
- **Why the eye looked printed:** the shader graph put the eye in the emission of a lit Preview Surface (a dark, glossy base reflecting the room) at 0.85, and PICO tone-mapped it. On the emulator the screens averaged luma 104 against the facade's 123: darker than the steel round them.
- **The shader graph** (Spatial Editor 6.1.7 through its MCP; scene `a9_display`, packed to `app/src/main/assets/a9_display.bundle`):
  - The screen is all emission now: a Preview Surface with a black base and metallic 1, so no light falls on it and nothing reflects in it.
  - Its emission is the dark "off" (`DISPLAY_OFF`, a little brighter toward one edge), plus (the eye × tint × `glow` + a blue (0.02, 0.06, 0.16) × `lift`) × `power`. A new input, `lift`, makes the eye's dark parts glow a dim blue instead of black.
  - The material asks for no tone mapping (`applyToneMapping = 0`), but PICO applies it anyway (F84).
  - The material's path in the bundle is unchanged (`a9_display/Root/a9_display/DefaultMaterial`).
- **App:** `DisplayConfig.LIFT` (1.5) and `PARAM_LIFT`, which `PropDisplays` sets with `glow`. `GLOW` went from 0.85 to 3.0 to rise through the tone curve. Nothing else changed: power, flicker, zoom, pause, Reduce Motion and the fallback keep their paths.

### Findings
- **F84. PICO tone-maps a shader graph's emission even with `applyToneMapping = 0`.**
  - A switched-off screen, emitting (0.034, 0.040, 0.050) × about 1.05, rendered at (26, 29, 35) instead of its raw (53, 58, 65). The lit screen's pupils came out at (42, 67, 128) instead of a raw (66, 95, 149).
  - The figures fit an ACES-like curve at about 0.6 exposure. The flag is documented for the built-in Unlit material only.
  - So the screen's brightness comes from `glow`. At 3.0 the screens average luma 145 against the facade's 125, their brightest pixels near white (223, 233, 237) and their pupils mid-blue (54, 88, 164) (48, 49).
- **F85. Spatial Editor's material validator refuses a graph on the Unlit Surface** (`ND__unlit_surfaceshader`): `visual_effect_likely_invisible`, 30 of 100. Its visibility check only follows a PBR surface's diffuse, emissive, normal and roughness inputs, so it never sees the unlit colour. An emission-only Preview Surface passes (40, a warning), as in F77.
- Opening the project in the Editor rewrote `ModelView` (its last scene) and the `.spatialproject` version (6.1.9 to this Mac's 6.1.7); both were put back.

### Checks
- **Tests and build:** `:core:test` (274) and `testDebugUnitTest` (14) pass on a fresh run, and the content editor's tests pass. `--check` reports only the `lantern_post` error. `pico-cli app bundle verify` finds the three bundles stored uncompressed.
- **Emulator** (Arcology Nine, Rook, in the room):
  - `prop_display asset=a9_tower slot=ROOM_1 display=a9_display surface=shader ... params=uv_scale|glow|power|lift driver=tween glow=true load_ms=70 space=room`.
  - The screens glow bright blue, brighter than the facade, their irises burning to white-cyan, the eye still readable (48; 49: before and after).
  - The zoom moves (`0.964`, then `0.790` four seconds later). `pause` holds it at `0.776` over 3 s, and `resume` lets it run again.
  - `display off`: `prop_display_power curve=flicker_off power=0.00 ms=1002`; the screens go dark and the halos out (50). `display story`: `curve=fade_in power=1.00 ms=402`.
  - No FATAL, ANR or exceptions in the app's error log.
  - This launch put the window against the emulator's curtain wall, so part of the tower stands in the virtual room's empty blue void behind it. That's the emulator's room, not the app.

### Human checklist
- [ ] On the headset, judge the screens' brightness: `DisplayConfig.GLOW` (3.0) for the picture, `LIFT` (1.5) for its dark parts. Both are set at runtime, so changing them needs no Spatial Editor work.
- [ ] Look at the switched-off screens after a won epilogue. Without reflections they're flatter and darker than before (the tone curve crushes their dark grey). Lighter means changing the graph's "off" colour and packing again.

## Storybook lobby (branch `sergio/lobby/storybook`, 2026-11-16)

### Human request
- Two pieces of feedback: "Main menu / Intro panel should give a bit more context about what the app is. Assume the user has no idea what the app is when launching." and "Main menu panel / aesthetics don't match the aesthetic of the stories, perhaps it should be styled more to look like a storybook or a page."
- Claude Design's answer, a clickable three.js prototype (claude.ai/artifact/GWzVdYsSwvnEohjVdnmmx4): a closed navy book with "Adventio" in gold foil, the emblem, "Your adventure begins here" and genre ribbons, with Play and Settings under it. Play opens it: the left page explains, the right page holds the choices (genre, story, companion; no difficulty). Continue and Back turn pages, and Back on the genre spread closes the book. Settings opens it at Sound and Comfort, then Language, Reset and About. Reduce motion swaps page turns for fades. Begin story turns to a blank spread, opens it flat and lays it down, and the screen fades in above it; Exit story stands it up and closes it.
- "I want you to implement this flow in the app."
- The human's choices: once flat, the book **slides below the window** as the screen fades in (Exit brings it back); **download** Fraunces and Literata; **include the page curl** now.

### Done
- **The book (`ecs/book/BookRenderer`):** a 3D hardcover in the window's SpatialView, built in code like the prototype.
  - **Parts:** cloth boards (the front one with the painted cover on its outer face), page blocks, blank paper, a spine that wraps the hinge as it closes, and three genre ribbons that hang straight whatever the book's tilt.
  - **Size and place:** a page is 525 × 722 dp (0.42 × 0.58 m), the most a 640 dp deep window allows for a cover swinging over the spine. The book stands centred on the screen region.
  - **Pages:** the live pages are two Compose attachment panels (`BOOK_PAGE_LEFT`/`RIGHT`) on its halves, so cards, toggles and segments stay native and clickable.
  - **Motion:** every move is stepped once a frame from `BookGeometry` (core), whose tests keep every pose and the curl inside the window's box at all three screen sizes.
- **The curl:** the turning leaf is a 40-segment strip rebuilt every frame along `PageCurl` (a port of the prototype's `integrate`/`updateTurn`). It has two layers a hair apart, textured from one atlas: the outgoing page on its front and the incoming page on its back.
  - The incoming page is composed on its side's panel without input (`LocalBookInput`), recorded into a `GraphicsLayer` but never drawn, and captured with the live page (`BookPageLayers`).
  - Blank paper stands in when the curl is off or a capture fails (`book_fallback`).
- **Textures (`BookArt`):** the cover (double foil frame, corner diamonds, the title in Fraunces Bold, a rule, the emblem from the prototype's paths, the subtitle) with metal and roughness maps, the cloth, and the blank paper. All painted off the main thread.
  - The pages and the leaf use `UnlitMaterial` without tone mapping, so they match the unlit panels.
- **Pages (`ui/windows/theater/book`):**
  - Three chapter guides (drop-capital introduction, "How to play" or "Good to know"), written for someone who has never seen the app: a book of short filmed stories, one card in each scene ends the story, three scenes to win, the companion's ability in the console.
  - The genres (art, tagline, won diamonds), the stories (intro still, WON stamp, logline), the companions (portrait medal, "ability · type", uses at the story's difficulty), and the two settings pages (About shows the emblem in ink). All copy is in `strings.xml`.
- **The paper console (`BookConsole`):** cover (Play, Resume, Settings, "Look at a button, then pinch to choose it.", stories won), chapters (round Back, "Chapter n of III", the picks so far, diamonds, Continue or Begin story) and Settings (Done).
  - Its buttons are PICO Buttons on a paper surface. It dims while the book moves, and the view model ignores the lobby's buttons and the pages' cards until the book stands still.
  - The story console is unchanged.
- **The flow (`TheaterSession`, `TheaterViewModel`):**
  - The book follows the lobby route (`BookView.forRoute`). The screen region is empty in the lobby.
  - **Begin story and Resume** wait for the book to turn to the blank spread and lie down (`book_lay_down`), then start the run. The video panel fades in over 900 ms (`VideoPanel.fade`, through its `OpacityControllerComponent`) and the screen's overlays with it, while the book slides below the window.
  - **Exit story and a closed window** now end at the cover (`leaveStory(TITLE)`): the screen fades out over 500 ms, then the book slides back, stands up and closes. The results' routes stand it up at the story or companion spread.
  - **Reduce motion:** motions take 0.45 of their time, and page turns crossfade (420 ms).
- **Removed:** the old setup screens (`setup/*Screen.kt`, `DifficultyLabel`), `SelectableCard`, `InfoChip`, the spike, and seven strings they used.
- **Fonts:** `res/font` has Fraunces and Literata, variable, roman and italic, from github.com/google/fonts (`ofl/fraunces`, `ofl/literata`), 2.6 MB. Licences are in `assets/licenses/fonts`. SHA-256 prefixes: fraunces 177ff6c0f14e, fraunces italic b24448c43702, literata b41138c93731, literata italic d483dfaeba9c.

### Findings
- **F86. An attachment panel parented to an entity follows its transform**, turning with it, and a model in front of it hides it. The spike turned a panel on a pivot to 35° and 130°, then stood a box 3 cm in front. The book's panels rest flat, so the turning leaf (6 dp up) hides the page panel (2.5 dp up) while it switches.
- **F87. `OpacityControllerComponent` doesn't reach an attachment panel**: the panel stayed opaque at 0.3. Panels fade in Compose (the crossfade).
- **F88. `OpacityControllerComponent` on the video panel fades the video.**
- **F89. `GraphicsLayer.record` + `toImageBitmap()` captures a page in an attachment panel, even one composed but never drawn.** On the emulator it takes 13–53 ms at 1050 × 1444 (2 px per dp).
- **F90. `TextureResource.create` throws "create texture from bitmap failed" on a HARDWARE bitmap**, which `toImageBitmap()` can return, so the capture copies it to ARGB_8888 first.
  - Created off the main thread, the leaf's 1050 × 722 atlas takes 39–75 ms. Painting and uploading the book's textures takes 0.8–1.1 s before `book_built`.
- **F91. Rebuilding a 164-vertex strip with `replaceWithMeshModel` every frame is cheap.** The curl runs at the emulator's frame rate: 23 frames in 0.96–0.99 s.
- **F92. PICO's `EulerAngles` turn by the right-hand rule, like `BookGeometry`'s maths.** Reading the spike's photos, the first build had assumed the opposite. The closed book's fore-edge then swung 9 cm behind the window plane and was clipped (`BookConfig.YAW_SIGN` and the others are now +1).
- **F93. A texture's v runs up from its bottom row.** The first curl showed the pages upside down; the leaf, paper and spine strips now put v = 0 at the bottom. The SDK's own box faces (the cover) were right.
- **F94. A change to `OpacityControllerComponent` takes hold a frame late.** Enabled in the same frame as its opacity went to 0, the video panel flashed black for a frame. `fade` now sets the opacity, waits a frame, then shows the panel.
- **F95. Starting a run blocks the main thread for a moment** (the director, the story's props, the clip). On the emulator the slide away freezes for about 0.3–0.5 s just after the book lies down, then catches up. Its time keeps running, so the book never ends late.
- **Design-style check** (`verify-design-style.sh app/src --no-design-colors`): 10 errors, all in code this work didn't touch (12 on `main`; `SelectableCard`'s and the setup glass's borders went with them).
  - The palette's literals carry `fixed-figma-color` annotations naming their place in the prototype.
  - The pages' ink hairlines are drawn in the draw phase (`inkOutline`), like the genre themes' and the paper console's outlines.

### Checks
- **Tests and build:** `:core:test` (294, with `BookPlanTest`, `PageCurlTest` and `BookGeometryTest`) and `testDebugUnitTest` (14) pass on a fresh run. `:app:lintDebug` passes, and the content editor's tests (227) pass. `--check` reports only the `lantern_post` error (the untracked model).
- **Emulator** (debug build; evidence in `docs/evidence/storybook/`):
  - Launch: `book_built ms=832`, the closed cover with its ribbons, and the paper console (`01_cover`).
  - Play opens the book (`book_motion kind=open ms=1607`) at the genre spread (`02_genre`, `02b_opening`).
  - A genre pick turns the page with snapshots (`book_turn_ready capture_ms=47 texture_ms=75`, `book_curl frames=23 ms=965 snapshots=true`; `06_turn_curl`, `06b_turn_landing`). Back turns it back. The story and companion spreads: `03_story`, `04_companion`.
  - Settings opens the settings spread (`05_settings`). `reduce_motion on`: `motions=crossfade` (420 ms) and a 566 ms close (`13_reduce_crossfade`).
  - Small and Large screens: the book stands centred on the screen, the console below it (`07_small`, `08_large`).
  - **Begin story** (the Sunlit Grove, Mara): `motions=turn_forward+lay_down+slide_away`, `book_lay_down ms=3402 laid=true`, then `run_phase IDLE→INTRO`, `video_fade dir=in ms=900`, and `theater_opened ms=105`. The book lies under the screen and slides away (`09_lying`), and the screen fades in from nothing (`10_screen_up`).
  - An `autoplay safe` sent during the lay-down applied to the run that started (`autoplay run=… mode=safe`).
  - **Exit story:** `video_fade dir=out ms=500`, `lobby_route RUN→TITLE`, `motions=slide_back+stand_up+close` (`11_exit_standing`, `12_back_to_cover`).
  - A won run's **Choose another story**: `motions=slide_back+stand_up+turn_back`, ending open at the story spread with both WON stamps.
  - `book_jump genre|settings` puts the book there at once. `dump_state` gives `book=cover,still,curl`.
  - No FATAL, ANR or crash entries. TOTAL PSS on the Title: 224,926 KB (Phase 3: 227,997).
- **Not checked here:** clicking the pages' cards and controls. The emulator can't be driven by clicks from here (computer use can't reach it), so every pick above went through DBG commands. On the headset this is the first thing to try.

### PRD deviations
- UI-01 to UI-07: the Title, Genre, Story, Companion and Settings screens are spreads of the book and its paper console, not glass screens; the story cards no longer show the difficulty.
- FR-12 and SP-07: Exit story and a closed window return to the cover, not to Story.
- The Begin story to first-frame time now includes the book's lay-down (3.4 s on the emulator). `theater_open_requested` is logged when the run starts, so `theater_opened` stays comparable.

### Human checklist
- [ ] On the headset, pick cards, flip the toggles and segments, and press Reset on the pages. They're attachment panels on 3D entities, unchecked by ray clicks here.
- [ ] Judge the gold foil on the cover (metal and roughness maps; `BookConfig.FOIL_*`) and whether the pages read at a window's distance (`BookUiConfig`'s sizes; Text size grows the reading text).
- [ ] Watch a page turn: the curl's shape (`BookConfigCore.CURL_BEND`, `CURL_BEND_POWER`) and whether the snapshot on the leaf matches the page it replaces.
- [ ] Begin a story and exit it: the lay-down, the slide away under the console, and the screen's fade.
- [ ] Read the new first-time copy on the three chapter guides (`book_*_intro`, `book_*_items` in `strings.xml`).

## App icon (branch `sergio/lobby/storybook`, 2026-11-16)

### Human request
- "Go ahead and add the app icon, it should also be in the claude artifact."

### Done
- **The design:** Claude Design's AppIcon (artifact "Adventio UI mockups design", `project/AppIcon.dc.html`), variant `ribbon`, framed: an open book with three ribbon bookmarks on a lighter navy disc, no outlines. The 3D intro artifact holds only the same mark, as the cover's emblem.
- **PICO's layered icon** (6.1 knowledge base, "App icon and layered design"): a background and one or two foreground layers, each a 1024 × 1024 PNG inside the canvas's inscribed circle; the background opaque there, the foregrounds sharp-edged. The PICO template's files keep their names, so the manifest's `icon.3d.list` and `icon.sdf.list` and `values/drawables_3d.xml` are unchanged:
  - `drawable/icon_3d_layer_0.png`: the background, a navy circle (#1e2a48) with the disc (#2a3a5e), reaching a hair past the inscribed circle so no pixel inside it is transparent;
  - `drawable/icon_3d_layer_1.png`: the book and its ribbons;
  - `drawable/icon_3d_sdf_0.png`, `icon_3d_sdf_1.png`: their SDFs;
  - `mipmap-xxxhdpi/ic_spatial_launcher.png` (and the unused adaptive icon's `ic_launcher_foreground.png`): both layers together, round, 1424 px.
- **The book sits inside the disc** (the human's request, same day: "center the book a bit more so it doesn't touches the outer ring"): it's scaled to 0.82 about the disc's centre (`BOOK_SCALE`), so its farthest corner stands 183 of the disc's 206 units out instead of 223.
- **`tools/app_icon.py`** (standard library only) writes the SVG sources to `design/source/app-icon/`, renders them with macOS `sips`, checks PICO's layer rules, and writes the layers, the SDFs and the single-layer icon. `--self-test` checks the SDF and the PNG round trip.

### Findings
- **F96. The icon's SDF images aren't documented.** PICO's App Identity Configurator (an Android Studio plugin) makes them. The template's read: RGBA with all four channels equal; inside the layer's shape, 8 per pixel of distance from its edge, reaching 255 about 32 px in; 0 outside. The tool writes the same from an exact Euclidean distance transform.

### Checks
- **The files:** the background has no transparent pixel inside the inscribed circle and the foreground nothing outside it. The SDFs ramp 4, 12, 20… from the edge, like the template's. `aapt2 dump badging` names `ic_spatial_launcher.png` the application icon, and the APK packs the layers and SDFs.
- **Emulator:** the PICO launcher shows Adventio with the new icon (`docs/evidence/storybook/14_app_icon_launcher`).

### Human checklist
- [ ] On the headset, hover the icon in the library: the book should lift off the disc, with PICO's highlight round its edge.
- [ ] For the PICO Store, upload `design/source/app-icon/icon_bg.png` as the background layer and `icon_fg.png` as the second layer. Running them once through the App Identity Configurator would replace the tool's SDFs with PICO's own.

## Guide pages to the updated prototype (branch `sergio/enh/book`, 2026-11-17)

### Human request
- "I want to improve the book instruction text layout of the current implementation. The mocks are updated and changed the following: 1. The first letter is not taking 3 spaces. 2. Rename chapter to section. I also noticed the current app text is way to big and takes the entire right page", with a capture of the updated prototype's genre guide page.

### Done
- **The three guide pages (`GuidePage`)** now use the prototype's `paintInstructions` exactly, at `BookUiConfig.PROTO_DP` (0.4375 dp per pixel of its 1200 px page canvas):
  - "SECTION I OF III" (13.1 sp, tracked 6 px), the title (45.5 sp, shrunk to fit one line like the prototype's `fit()`: "Choose a companion"), the ornament (66 dp rules, a 7 dp diamond), and the introduction as a plain paragraph (19.25 sp on 28.9 sp lines) with **no drop capital**.
  - "HOW TO PLAY" or "GOOD TO KNOW" (12.25 sp) over its rule, then the notes (17.5 sp on 24.5 sp lines, numerals 19.25 sp).
  - Set **baseline to baseline** as the prototype drew them (`firstBaselineAt`, `endAtLastBaseline`, `middleAt` in `BookParts`).
  - The page's text now ends about two-thirds of the way down; the earlier sizes (body 22 sp, notes 20 sp, a 78 sp drop capital) ran to the folio.
- **"Section" for "Chapter"** on the guide pages and the console (`book_section_of`, `sectionKicker`; `SectionConsole`, `SectionDiamonds`).
- **Every page's type at the prototype's optical sizes** (F97): `StorybookFonts.page` sets each page style's `opsz` to its size in prototype pixels. The console keeps the shared families.
- **The page frame** takes the prototype's text boxes, 52.5 dp from a page's outer edge and 70 dp from the gutter (44 and 60 before), so the guides break their lines where the prototype does. The cards on the right pages are 18.5 dp narrower, as in the prototype.
- **The folio** sits under the page's middle, 6 dp toward its outer edge, as in the prototype (it stood at the gutter corner), at its old height above the cards' foot.
- Removed: `DropCapParagraph`, `StorybookType.DropCap`, `BookUiConfig.DROP_CAP_SP`.

### Findings
- **F97. Android leaves a variable font's axes at the font's defaults, and browsers don't.** Fraunces's default `opsz` is 9 and Literata's 12, their small-text cuts: wide, with a large x-height. CSS sets `opsz` from the type size (`font-optical-sizing: auto`), so the prototype drew its pages at opsz 30–104. Measured in the browser, Google's Literata at 44 px sets "Adventio is a book of short filmed stories." in 850 px of the prototype's 920 px column; the pages now get the same cut (opsz = size ÷ `PROTO_DP`). The cover's painted type already set its own (`BookArt`).
- **F98. The emulator can run at about a frame a second** while its window isn't in front. This session it did: the book's open took 4.2 s of a planned 1.4 s and its close 2.6 s of 1.2 s, with the load average near 0.
  - A page turn then falls back to blank paper. The turn waits up to 800 ms for 6 frames after staging the next page (`book_fallback reason=stage_timeout`).
  - The app wasn't at fault: the staged page had drawn (`staged=GUIDE_STORY`). Check `book_motion`'s `ms` against `planned_ms` before reading a turn's result.
- **Design-style check:** the same 10 errors as before, none in this work's files.

### Checks
- **Tests and build:** `:core:test` and `testDebugUnitTest` pass, and so does `:app:lintDebug`.
- **Emulator** (debug build):
  - The emulator had Text size at 125% saved, so the first captures set the introduction and notes 25% larger (4 lines). At 100%, the genre guide breaks its lines as the prototype does (`15_guides_genre`).
  - The story, companion and settings spreads: `16_guides_story`, `17_guides_companion`, `18_settings_type`. "Choose a companion" and "Captain Mara Quill" fit on one line.
  - At 125% the genre guide still fits above the folio. At 150% it scrolls (`19_guide_text150`). The setting is back at 125%.
  - A page turn fell back to blank paper (F98). The curl itself wasn't seen this session.
  - No FATAL or ANR.

### Human checklist
- [ ] On the headset, read the guide pages at a window's distance, now at the prototype's sizes (19.25 sp body). Text size 125% and 150% grow the introduction and notes.
- [ ] Watch a page turn with the emulator's window in front, or on the headset: the curl should run (`book_curl … snapshots=true`) and its leaf should show the new guide page.
- [ ] The second note on the genre guide keeps the app's own copy ("Every scene ends with a choice of cards. One of them ends your story."), since scenes have two or three cards. The prototype says "three cards. One of them is a trap."

## Rukul's flight shape (branch `feature/technomancer/rukul-flight-pose`, 2026-11-11)

### Human request and decisions (2026-11-11)
- **Request:** "Can you fix Rukul's animation to implement an organic shape like in the image?" The image is a flight pose reference: a red dragon gliding, from the side, above and below, with notes. The front legs are tucked up and in against the chest, elbows bent, claws relaxed and a little curled. The rear legs are folded and swept back, hips and knees bent, ankles extended, talons trailing. It asks for a natural, aerodynamic flight posture.
- **Decided in this session, for you to confirm** (Human checklist):
  - his neck is stretched to about half again its length;
  - his wingtips may now reach about 4.1 m, so his strokes stay as big as before;
  - eight waypoints at the tour's back corners moved 17–18 cm toward you, so his wider wings clear the bell towers.

### Done
- **What was wrong** (the old glide against the reference, 01):
  - **The wings stood on edge (F99).** From above and below they were thin blades swept 45° back, and from ahead they were full kites.
  - **He was hunched.** His chest stood high above his hips, and the short neck put his head on his shoulders.
  - **A front claw hung below his chest.**
  - **His tail drooped.** It sloped down from his hips into its hook.
- **The wings (`wing_spread`, `tripo_wing_frames`):**
  - The build measures each rest wing's membrane on the mesh: its main axis and its leading edge (principal axes of the vertices its eight bones carry most).
  - In every clip the whole wing turns at the shoulder so the membrane lies flat: its span straight out, swept back `WING_SWEEP` (14°), raised `WING_DIHEDRAL` (4°), the wrist and thumb claw forward. That's the reference's bat wing from above and below.
  - The glide spans 3.3 m (3.15 m before). Tripo's own wing shape is unchanged, only turned.
  - The clips' wing turns were written for the code-built rig, whose rest wing is spread flat. `tripo_retarget` now applies each in that spread frame: it conjugates the turn by the base turns above it. So the flap, the forearm's follow-through and the fingers' fan act as they were written. Before, they acted in Tripo's rest frame.
- **The V (`WING_V`, 18°):** flying, his wings rise in a V, as in the reference's side view. Seen from the side, or from below and beside him where you see him from, a flat wing shows only its edge. Raised in a V, it shows its fingers fanned (02). Beating, the stroke centres lower (`WING_V` − 6° × effort).
- **Folding (`Pose.fold`, `wing_folded`):** `wings()` records its `fold`: up to 0.3 in a stoop, 1 in the fall, 0.8 lying down. `tripo_retarget` then blends the wing from the spread toward Tripo's half-raised rest wing, swung back `WING_FOLD_YAW` (35°) along his flank, and fades the clips' own wing turns. Falling, his wings tuck back along his body; lying down, they fold up over his back (05). The clips' fold turns, written for a flat rest wing, didn't fold Tripo's wing before or after the change (05, top row).
- **His body in flight (`FLIGHT_SHAPE`, `Pose.flight`):** `flight` is `flying` in `roam` and 1 in `glide`. The turns are:
  - the back flattened: `spine.01` −5°, `spine.02` −6°, `chest` −8°;
  - the neck raised 12° and the head 3°, so the neck rises in a curve with the head level ahead;
  - the tail's ten bones turned from −3.5° to +18.5°, so it carries on from his back and falls gently toward its tip instead of hanging from his hips.

  Hovering, rearing for the fire, falling and lying keep their shape (04).
- **His neck (`NECK_STRETCH`):** in every clip the neck's root slides 4 cm and his head 8 cm forward along the neck, so it's about half again as long. His mouth at full fire moved 11 cm forward (`mouthAtFireM` z 0.826 → 0.937 m), which `CreatureStaging.breath` reads, so his flame still reaches your eyes.
- **His legs (`LEG_STANCES` `flight`):**
  - **Front legs,** tucked up and in against the chest: the stance changed from arm +20°, forearm −20° to scapula −10°, arm −15°, forearm +15°, hand −25° and `toes_front` −15°. The new `splay` −8° draws all four legs in toward the body.
  - **Hind legs:** unchanged, swept back along the tail with the talons trailing. Folded like the reference on 2026-11-19 ("Rukul's hind legs folded" below).
  - `legs_alive` is unchanged, so they move as much as you tuned them (Checks).
- **The tour (`ROAM_WAYPOINTS`):**
  - **What moved:** waypoints 6, 7, 11, 12, 22, 23, 25 and 26, the corners behind the screen, came 17–18 cm toward you. The flat wing reaches about 1.7 m out and dips in his banked turns there; the first build had it 6.4 cm inside the right bell tower.
  - **Still the same:** the corners stay beside the screen or behind it, and the laps are unchanged otherwise.
  - **Its length:** the loop is 26.1 s (627 frames; 25.96 s before).
- **The ceiling (`TIP_MAX`, `TIP_REACH`, `SHOULDER`):** now 4.0 m, 2.0 m and 0.18 m (3.65, 1.6 and 0.12 before), measured on the flat wing (F101). On a full upstroke its tip rises about 2 m above the shoulder, the forearm's follow-through included.
- **The clearance check (`roam_report`):** `closestPropGapM` is now measured on every vertex of his skinned mesh in every roam frame (`evaluated_coords`), with `closestPart` the bone that carries the nearest vertex. `closestTipGapM` keeps the old bone-tip figure, which misjudges his reach (F100).
- **Outputs:** `rukul.blend`, `rukul.glb` (10.10 MB) and `rukul.path.json`, copied to `assets/creatures/rukul.glb` and `rukul.json`. The clips and their timing are unchanged except the roam's length.
- **Docs:** a "His flight shape" bullet under CLAUDE.md's "Story creatures". It also says what replaced two figures above it (`TIP_MAX` 3.6 m, and `closestPropGapM` at the bone tips).

### Checks
| Step | Result | Files |
| --- | --- | --- |
| The look (Blender 5.2 Workbench, the old and the new rig keyed with the same clip times and rendered from the same cameras) | **Glide:** from above and below the wings now spread broad like the reference's, where before they were thin swept-back blades. From the side his back is level, his neck longer and rising, and no claw hangs. Mid-stroke, from ahead they make a V, where before they were a kite; from the side and from below beside him they fan out. **Hover and fire:** the wings rise in a tall V at the top of the stroke and spread wide from above. **Fall and lying:** the wings tuck back along him falling and fold up over his back lying down. Before, they stood spread at odd angles in both | 01_glide_before_after.jpg, 02_glide_midstroke_before_after.jpg, 04_hover_and_fire_before_after.jpg, 05_fall_and_lying_before_after.jpg |
| The tour from your seat (twelve frames, each seen from your eyes at 1.3 m, the old build above the new) | The wings read broad when raised or lowered and thin when you see them edge-on mid-stroke (F102). The old wings looked big from everywhere because their membranes faced forward | 03_tour_from_your_seat_before_after.jpg |
| The build (`blender --background`, `build()`) | 100 s. 127 joints. Clips: `roam` 627 frames, `hover` 60, `glide` 36, `breath` 82, `fall` 72, `down` 72 | — |
| Clearance (`roam.check`, on the mesh) | Closest 8.8 cm (the right bell tower, `wing_b3.R`, frame 81). The window covers him in 0 of 627 frames. The old build measured the same way: 10.2 cm. The flat wing before the waypoints moved: −6.4 cm (the right tower, frame 459) and −2.9 cm (the left tower, frame 157). Bone tips alone: 0.7 cm now, 14.7 cm old (F100) | — |
| The ceiling (the mesh's highest point over the roam) | 4.14 m (frame 609, a hard climb); the hover's upstroke 3.97 m. The old build: 3.58 m. Flapping (flying frames): an average stroke of 24° each way, trimmed in 36% of frames, the top of the stroke at 58° (95th percentile). The old build: 26°, 22%, 61°. Trimmed to 3.65 m, the new wing would average 14° (F101) | — |
| His legs (bone ends in his body's frame; flying is the tour without the hover) | Flying: the hind feet travel 26 cm, the toes 38 cm, the front claws 24–31 cm (old: 26–27, 39–40, 25–34 cm). Over the whole tour: 57, 78–79 and 31–49 cm (old: 58, 78–79, 31–44 cm) | — |
| His fixed spots (`CreatureStaging`'s breath, perch and down spots at the window's fallbacks, every frame of the clip, mesh without the fire) | The fire breath clears the nearest prop by 0.47 m (the left bell tower; old 0.56 m, the left pine). The Reduce Motion perch clears it by 1.10 m (old 1.10 m), and lying down by 1.08 m (old 0.56 m: the wings no longer spread beside him). Lying, his belly is still his lowest point: `restingHeightM` 0.328 m, unchanged | — |
| Gradle (`:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`) | Pass: 258 `:core` tests (`CreatureFilesTest` reads the new GLB's clips), 14 `:app` tests, lint 0 errors and 37 warnings (as before). The APK stores `assets/creatures/rukul.glb` (10.10 MB) uncompressed; `pico-cli app bundle verify`: "Verified 2 uncompressed AssetBundle entries".<br>**After merging main** (2026-11-19): 294 `:core` and 14 `:app` tests pass, lint 0 errors and 37 warnings; bundle verify: 3 entries (main added `a9_display`) | — |
| Content editor | Its 222 tests pass. `serve.py --check` passes, with the earlier triangle warnings for three stories' props. `tools/clips.py check --all` passes: 0 errors, 38 warnings (the earlier video size and missing voices).<br>**After merging main** (2026-11-19): its 227 tests, `serve.py --check` and `tools/clips.py check --all` pass (0 errors). The new warnings are main's: Arcology Nine's triangles and a 4096 px texture | — |
| The emulator | Not run: the shared emulator wasn't running, and it isn't started unasked. **Not run on a headset yet** | — |

### Findings
- **F99. The first flight base left Rukul's wing membranes on edge.** Tripo modelled the wings half raised, each membrane standing beside him with its face toward his flank. `tripo_flight_base` only rolled the wing bones about his long axis, which spread the span but kept the membrane's face fore and aft. Spreading a wing properly takes a turn about another axis at the shoulder, measured from the membrane (`wing_spread`).
- **F100. Bone tips misjudge his reach.**
  - On the left, the membrane reaches about 0.4 m past the wing's last bone, because Tripo's left second finger is short.
  - On the right, the last bone (`wing_b3.R`) reaches about 6 cm past the membrane.
  - So the old clearance read 14.7 cm at the tips where the mesh had 10.2 cm. `closestPropGapM` is measured on the mesh now.
- **F101. The flat wing reaches higher.** Its tip rises about 2 m above the shoulder on a full upstroke, against about 1.6 m for the half-raised wing. Over the tour his wingtips reach 4.14 m and the hover's 3.97 m (3.58 m before). That supersedes F60's figures; passthrough still has no ceiling check. Holding 3.65 m would cut his strokes up high to about half.
- **F102. Seen from your seat, a wing is sometimes edge-on.** You see him from below and beside: about 20° up when he's 2.5 m away. Whenever the near wing rises at about that angle, you see only its edge, as with a real wing. The V makes this rarer from the side than a flat wing would, but it can't remove it.

### Deviations
- **CLAUDE.md:** two figures in its Rukul tools bullet are superseded: `TIP_MAX` near 3.6 m, and `closestPropGapM` at the bone tips. I left that line as written; a new bullet under "Story creatures" says what changed.
- **Neck:** `NECK_STRETCH` stretches Tripo's neck by moving its bones, so the neck's scales stretch with it. No tearing showed in the renders.

### Human checklist
- [ ] Watch his new flight on the emulator or the headset (DBG `creature roam`, then `glide`, `hover`, `breath`, `fall` and `down`). Check that the wings read well from your seat, the neck, and the tucked legs.
- [ ] Decide whether wingtips up to about 4.1 m are fine, or whether to hold 3.65 m with about half the stroke up high (F101).
- [ ] Decide whether the longer neck still reads as Rukul. `NECK_STRETCH` at 0 keeps Tripo's proportions.
- [ ] Say whether his wings' V (`WING_V`, 18°) should be steeper, as in the reference's side view, or flatter.

## Rukul's hind legs folded (branch `feature/technomancer/rukul-flight-pose`, 2026-11-19)

### Human request
- On the PR: "The animation from this PR is still not good, the hind leg positioning is terrible."
  - **Reference:** a flight pose reference (mid-flight glide): rear legs folded and swept back, hips and knees bent, ankles extended, talons trailing behind.
  - **Capture:** the PR's Rukul, with a hind leg hanging under the base of his tail.
  - **Method:** "You can use blender MCP to validate the animation."

### Done
- **What was wrong.** Measured in Blender through the MCP on the PR's build, seen from his side, from straight down (0°) toward the tail (90°):
  - **The legs:** they stretched almost straight out behind him. In the glide the thigh averaged 63°, the shin 100° and the foot 78°. The knee was bent only 28° at its straightest, and 13° in the roam's flying frames.
  - **The paws:** in the roam they swung from hanging straight down (0°) to flicking up past the tail (112°), like fins (06, 07).
- **The flight stance** (`LEG_STANCES["flight"]`):
  - **Values:** thigh −69, shin 122, foot −127, toes −3 (before: −120, 160, −115, 20).
  - **Resulting pose,** on top of `tripo_flight_base`'s tuck: the thigh hangs at about 15°, the shin and foot run back in one line (about 87° and 78°), and the paw trails at about 65° under the tail, its talons a little below that line.
  - **Unchanged:** the front legs, the other stances and the other clips.
- **The motion:**
  - **Flex** (`legs_alive`): the foot and toes swing 8° each instead of 13° and 26°. The knee still pumps (thigh ±17°, shin ±15°).
  - **Clench:** the roam's `grasp` is 0.3 + 0.3 × hover instead of 1.0 − 0.4 × hover, so flying it's 0.3 and hovering it stays 0.6.
- **Rebuilt** with `blender --background` (18 s on the Mac):
  - `rukul.blend` and `rukul.glb` (10.10 MB) are new; the GLB is copied to `assets/creatures/rukul.glb`.
  - `rukul.path.json`, and so `rukul.json`, came out byte-identical.
- **Docs:** CLAUDE.md's legs bullet, and the `LEG_STANCES` and `legs_alive` comments.

### Findings
- **F103. Tripo's toes bone points down past the paw.**
  - The paw lies forward along the ground, about 53° ahead of the bone, and 393 of its 416 vertices follow it.
  - Aiming the bone where the paw should go left the paw hanging straight down (the first try). The stance now aims the bone at about 123°, so the paw trails at about 70°.
  - Judge the paw on the posed mesh (its talon tip against its toe joint), not on the bone.
- **F104. Flying, a clench flicks the paw.**
  - Trailing paws have no claw bones of their own, so `grasp`'s −30° on the toes swings the whole paw up.
  - All 16 frames where the paw rose past 95° were clench frames: the squeeze averaged 0.82 there, against 0.18 overall.
  - Flex added to it: the foot's 13° and the toes' 26° summed to a 33° swing of the paw.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| The pose (Blender MCP: bone directions in his body frame, and the paw on the posed mesh, over every glide frame and the roam's 166 flying frames) | **Glide:** thigh 1–26° (mean 14°), shin 83–91° (87°), foot 68–88° (78°), paw 48–80° (64°); the knee always bent at least 65°.<br>**Roam:** thigh −8–35° (14°), shin 74–99° (87°), foot 63–95° (79°), paw 39–96° (66°; the right paw 36–94°); the knee always bent at least 51°.<br>**Before:** the paw 19–70° in the glide and 0–112° in the roam; the knee at least 28° and 13° | — |
| The look (Workbench, orthographic; the PR's build above, the new one below) | **Glide:** from the side, the thigh comes down from the hip, the knee bends, the shin and foot run back under the tail and the talons trail (06). From above and below, the paws tuck in beside the base of the tail instead of splaying out.<br>**Roam:** the legs keep the fold where the PR's paws stuck up above the tail (07).<br>**Extremes:** at frame 141 the paw droops a little, at frame 492 it lies level with the tail, and the hip and knee skin holds (08) | 06, 07, 08 |
| Motion (flying in the roam) | The hind feet travel 21 cm (26 cm before), the toes bone's end 24 cm (38 cm). In the glide: 12 cm and 14 cm | — |
| Clearance (`roam.check`) | Unchanged: 8.8 cm (the right bell tower, `wing_b3.R`, frame 81). The window covers him in 0 of 627 frames | — |
| Gradle (`:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`, `--rerun-tasks`) | Pass: 308 tests, among them `CreatureFilesTest` (3), `CreatureTest` (15) and `CreatureContentTest` (4). Lint: 0 errors, 38 warnings. The APK stores `rukul.glb` (10.10 MB) uncompressed, and `pico-cli app bundle verify` finds three bundles uncompressed | — |
| The emulator (Rukul's Wrath, Aldric, in the room) | `creature_loaded model=rukul meshes=1 clips=roam,hover,glide,breath,fall,down`, and the roam plays. He swoops past the window (09). No FATAL. DBG `creature glide` is rejected (`creature_rejected arg=glide`): glide is a clip, not an act | 09 |

### Human checklist
- [ ] Watch his hind legs on the emulator or the headset: folded under the hips, paws trailing under the tail, the knee pumping with the wingbeats.
- [ ] Say whether the paws should trail higher (level with the tail) or lower. The stance's toes value moves them (the paw sits about 53° below the bone).

## Room occlusion and positional sound (branch `sergio/feature/object-occlusion`, 2026-11-18)

### Human request
- "Part of the feedback I got was to use world mesh to occlude objects. We must use the capabilities of pico to introduce more spatial content into the app".
- **Decisions:**
  - **What hides content:** furniture and people only. Walls, the ceiling, doors, windows and the floor never do, so the stories' room sets keep their size. They were built as if the room had no walls: spots reach 4 m out, the Arcology tower is 3.6 m tall 1.75 m behind the screen, and Rukul flies up to about 3.6 m.
  - **The extra feature:** left to Claude, so it is positional sound. The human was asked twice and had no preference.
  - **Hands:** the user's real hands and arms draw in front of the room's content.
  - **The manual step:** the human built the occluder's two-node graph in Spatial Editor's window when its AI material tools refused it (F107).

### Done
- **Spike** (emulator, temporary debug code folded into the feature):
  - PICO's spatial mesh reaches RUNNING with no permission. Its wireframe lines up with the emulator's apartment (01).
  - The Occlusion Surface hides content over passthrough (02, 03); a zero-opacity material that writes depth does not (04).
  - The room opens with the hands mode.
- **Room occlusion:**
  - **`:core`:** `RoomMesh.kt` has `RoomMeshMode`, `RoomMeshLabels` (FURNITURE, NO_FLOOR, ALL), `RoomMeshFilter.split`, `bounds`, `labelCounts` and `RoomMeshBudget`. `RoomMeshConfigCore` holds the furniture labels, the 2-of-3 vote, a 150k-triangle budget and a 500 ms rebuild limit.
  - **`RoomOccluder`** (`ecs`, owned by `RoomSession`):
    - It loads the occluder from `room_occluder.bundle` and subscribes to `MeshTrackingManager`, which starts with the room and stops with it (shared app-wide by `MeshTracking`).
    - It splits each anchor's triangles off the main thread, builds one entity per anchor under `room_root` (its own copy of the material, F109) and places it where PICO says.
    - It places every anchor again when the props stand (F43).
  - **`room_occluder.bundle`** (32 KB, Git LFS), from Spatial Editor scene `room_occluder`.
  - **Hands:** `RoomConfig.UPPER_LIMB = Visible`, passed to `openStage` through `RoomStageDoor.hands`.
  - **DBG:** `room_mesh`, `room_mesh_labels`, `room_mesh_probe` and `room_hands`. `dump_state` adds `room_mesh` and `room_hands`.
  - **Content editor:** the 3D preview's room note now says real furniture and people hide the parts of props behind them on the headset. No rule changed.
- **Positional sound:**
  - **`:core`:** `SoundConfigCore` holds the names and files; `ObjectSoundPlan` decides which sounds a prop makes and when loops play.
  - **`ObjectSounds`** (`ecs`, one bank for the app in `AppContainer`) hands out `SoundEmitter`s.
    - **Props:** an emitter on each copy that rings, hums or flickers: the bell while it swings, the fireflies while they emit, the tower's hum while on and its power-down at the shutdown.
    - **Rukul:** a voice that follows him along his roam path or with his holder: wings in his flying clips, a roar as he glides in, a fire at his mouth while it burns, a thud at the fall's impact.
    - **Switches:** the Sound effects setting switches them, a pause holds them, and the narration ducks them.
  - **Placeholders:** `tools/gen_placeholder_sfx.py` (stdlib, with a self-test) wrote eight `PH_*.wav` placeholders (732 KB, Git LFS), and `noCompress` now covers `ogg` and `wav`.
- **Tests:** `RoomMeshTest` (10), `ObjectSoundPlanTest` (6) and `SfxFilesTest` (3, over the real assets).

### Findings
- **Numbering:** on the branch these findings and the glow's were F99–F108. Main had taken F99–F104 for Rukul's flight shape and hind legs, so merging it (2026-11-19) moved them up six, to F105–F114. The branch's commits of 2026-11-18 still cite the old numbers.
- **F105. PICO's spatial mesh works on the emulator, with no permission.**
  - `MeshTrackingManager.start()` reports `paused`, then `running` about 1 s later.
  - The apartment gives 48 anchors with 96,358 triangles. 35,306 of them are furniture: bed, cabinets, chairs, plants, lamps.
  - Each anchor carries one `SemanticLabelType` per vertex (all 48 are single-label here). Its vertices are centred on it, and PICO calls back on the main thread.
  - The wireframe sits on the apartment's bed, lamps, plants, shelf vases and curtains (01).
- **F106. Code has no way to occlude.** An `UnlitMaterial` set to TRANSPARENT at opacity 0 with depth write on still lets an opaque probe draw over the bed (04): it draws after the opaque props. PICO 6.1 has no occlusion material, colour mask or render queue. The occluder has to be Spatial Editor's Occlusion Surface.
- **F107. Spatial Editor's MCP material tools refuse the Occlusion Surface.** Both `validate_material_usda` and `preview_material_usda` report `visual_effect_likely_invisible` (30 of 100): an occluder is invisible by design. The human made the graph in the Editor's window.
- **F108. The Occlusion Surface hides content over passthrough.**
  - A probe cube inside the bed is cut at the bed's top, and the real bed shows where the cube goes into it (03; 02 with the mesh off).
  - The bell towers' bases behind the bedside furniture disappear too.
  - With `room_mesh_labels all`, all 96,358 triangles occlude.
- **F109. Destroying an entity releases its materials.** While the mesh parts shared one `ShaderGraphMaterial`, every build after `room_mesh off` then `occlude` failed with `IllegalArgumentException`: destroying the old parts had released the material. Each part now loads its own copy from the open bundle, which takes about 1 ms after the first (F78).
- **F110. An `AudioPlayerController` played again after `stop()` plays its loop once.**
  - The tower's hum played after its shutdown, but a few seconds later it wasn't playing. Setting the loop again before `play()` didn't help.
  - Loops now fade, pause and rewind instead of stopping. The hum then keeps going after each shutdown.
  - One-shots replay after `stop()` (the power-down twice in a row).
- **F111. The emulator builds the mesh at about two anchors a second** (F98's throttling), so after a mode switch the occluders appear over about 25 s.
  - **Memory:** the mesh adds about 14.6 MB PSS in Rukul's Wrath's room (299,637 KB occluding against 285,047 KB off), within F47's 321–361 MB.
  - **Existing errors:** `E SpatialPack: Entity ConvertPositionTo` every 2 s in the room comes from the window-pose watch that predates this work.
- **The tower's halo** still skipped the depth test in the room (F82), so furniture in front of the tower didn't hide its glow. Fixed the same day (F112, "The tower's glow behind furniture").

### Checks
- **Tests and build:**
  - `:core:test` and `testDebugUnitTest` pass (327, with `--rerun-tasks`). `:app:lintDebug` reports 0 errors, and none of its 38 warnings is in this work's files.
  - The debug APK builds, and `pico-cli app bundle verify` finds its 4 bundles uncompressed.
  - The content editor's tests pass and `--check` passes. The design-style check shows its 10 errors from before, none in this work's files.
- **Emulator, occlusion** (Rukul's Wrath, Rook):
  - The room opens with `hands=visible`.
  - `room_mesh state=running` comes about 1 s after the room is ready, and `room_mesh_material surface=shader load_ms=1653` the first time (125 later).
  - `room_mesh=occlude,furniture,running,48,35306/96358`.
  - Wire mode (01), the probe in the bed (02, 03) and the zero-opacity check (04).
  - Off, occlude, wire and all labels in turn all rebuild with no errors (311 builds).
  - The mesh log is in 05.
- **Emulator, sound:**
  - **Rukul's Wrath** (06): the wings and both bells play from their emitters. Pause and resume hold and continue them, and `sfx off` and `on` do the same. The breath gives a roar, then the fire's loop with the flame. The fall stops the wings and plays the thud at the impact.
  - **Arcology Nine** (07): the hum plays, the shutdown stops it and plays the power-down, and turning the display back on brings the hum back (still playing 9 s later).
  - **The Sunlit Grove** with `prop_swap pine_tree:enchanted_pine_tree` (08): five fireflies loops follow their particles through a pause.
  - The narration ducks them (`object_sound_duck`).
  - The emulator's Audio and Spatial Mesh overlays (its Settings panel) weren't captured: the logs and the wireframe stand in.
- **After merging main** (2026-11-19, with Rukul's flight shape and hind legs; the log is in 16):
  - **Tests and build:** `:core:test` (313) and `testDebugUnitTest` (14) pass on a fresh run. Lint reports 0 errors and the same 38 warnings, `pico-cli app bundle verify` finds the 4 bundles, and the content editor's 227 tests and `--check` pass.
  - **Occlusion** (Rukul's Wrath, Rook):
    - The room opens with `hands=visible`, the occluder loads (`surface=shader`), and the mesh reaches `occlude,furniture,running,48,35306/96358`.
    - After an emulator restart the window stood lower, and its console covered the probe in the bed, so the apartment's arc lamp stood in for it. With the mesh off, the left bell tower draws over the lamp (13). With it on, the lamp stands in front of the tower and the bed's platform cuts the tower's base (14).
    - Switched off and on again, the mesh rebuilt all 48 anchors within 13 s.
  - **Sound with main's new Rukul:**
    - `creature_loaded` lists his six clips (roam 26.1 s).
    - The wings and both bells play from their emitters, and the breath gives the roar, then the fire's loop with the flame.
    - A fall from his roam stops the wings and plays the thud 2.25 s in (the impact is at 2.2 s).
  - **A fall a second into the breath** (only DBG can send one then) missed the thud:
    - Its clip reported its end 2.0 s in, before the impact, on an emulator running far behind: page turns took 6.2–6.8 s against 0.95 s planned (F98).
    - Nothing the merge brought touches this code or the fall's timing (`rukul.json`'s `fall` is unchanged), and in a story the fall never comes during a breath.
  - **Errors:** no FATAL or ANR. Besides the errors from before, ActivityThread logged two activity timeouts at Exit story (`pauseTimeout`, `topResumeLossTimeout`), with the main thread in PICO's `createVideoPanel`, giving the video panel the lobby theme's corner.
- **Not checked here:**
  - Rukul flew in front of the apartment's furniture in every capture, so seeing him and his fire hidden is left to the headset.
  - The hands mode shows only on the headset.

### PRD deviations
- **§1 Product summary** ("no MR features: no planes, anchors or scene mesh"): the room uses PICO's scene mesh.
- **D-02, D-27 and AUD-01–03:** these exclude any audio besides the clips and the sound effects, and want those non-positional. The room's sounds are positional.

### Human checklist
- [ ] **Occlusion:** in a furnished room on the headset, a sofa, table or chair hides the props and Rukul behind it, and a person standing in the room does too. Note any lag as the mesh fills in while you look around, and any ghost mesh left where someone stood.
- [ ] **Probe:** `room_mesh_probe x,y,z` puts a magenta cube inside or behind your own furniture. `room_mesh wire` shows the mesh against the room. `room_mesh_labels nofloor` or `all` lets walls hide content too, if you'd rather have that.
- [ ] **Hands:** your hands and arms draw in front of Rukul and the props.
- [ ] **Sound placement:** Rukul's wings seem to come from where he flies, including behind you, the bells from their towers, and the tower's hum from the tower.
- [ ] **Placeholders:** the `PH_` sounds are only markers. Supply the final sounds as `app/src/main/assets/sfx/<name>.mp3|ogg|wav`:
  - `rukul_wings`, `rukul_roar`, `rukul_fire`, `rukul_thud`
  - `swing_bell`, `fireflies`, `a9_hum`, `a9_power_down`
- [ ] **The tower's halo:** see "The tower's glow behind furniture" below.

## The tower's glow behind furniture (branch `sergio/feature/object-occlusion`, 2026-11-18)

### Human request
- With an emulator capture of Arcology Nine's tower behind the bed, whose lower screens the bed hid while their blue rings lay over the bedspread: "Can you also include the glow is occluded from arcology 9?"

### Done
- **Why it showed:** the halo skipped the depth test in the room (F82), so nothing could hide it, the room's occluder included.
- **Options weighed:**
  - Moving the ring out past the ledges, pilasters and the ribs on them (1.5 cm out, 4–5 cm in the room) would let it keep the test, but from an angle it would slide off its screen by as much.
  - PICO's materials have no depth offset, and nothing documents when the Occlusion Surface draws. A `DrawOrderGroupComponent` sorts only semi-transparent entities, and the halo shares one entity with the opaque tower.
  - Spatial Editor's shader graph has a vertex stage (Geometry Modifier) and the camera's position, so the halo can be nudged toward the eye instead.
- **The halo's shader graph** (Spatial Editor, through the MCP's material tools; scene `a9_display`, a second hidden plane `a9_display_glow`; a copy in `Sources/Materials/a9_display_glow.usda`):
  - **Surface:** an additive Preview Surface, black and metallic. Its emission is the `color` input. Its opacity is the ring's falloff along v times `power`, repeating the GLB's alpha texture (`glow_profile`): a rise of 13 v and a fall of (1.083 (1 − v))^1.6.
  - **Vertex stage:** a Geometry Modifier moves each vertex `bias` toward the camera in object space (Camera Position and Position in `object` space, subtracted, normalized, scaled). Each eye still sees every point of the ring where it was, only nearer, so the halo can keep the depth test.
  - **Bundle:** `a9_display.bundle` packed again (1.90 → 2.00 MB); `ModelView` and the project's version put back.
- **App** (`PropDisplays`, `DisplayConfig`):
  - `glowOf` loads the halo's graph from the display's bundle (`glowMaterialPath`, `GLOW_PARAMS`) and sets its inputs:
    - `color`: the GLB's halo light times `HALO`, sRGB-encoded (F114).
    - `bias`: `HALO_BIAS`, 0.03 model units (10.8 cm on the room's tower, 4.3 cm around the window).
    - `power`: the power, which keeps moving it.
  - It makes the graph additive, culls back faces, writes no depth and keeps the depth test, then puts it in the halo's slot.
  - Without the bundle, the graph or its inputs, the copy keeps the GLB's own halo as before (in the room, out of the depth test). `display_fallback on` forces that.
  - `prop_display` logs `glow=shader|pbr|none`, `prop_display_missing` adds the `glow_*` reasons, and `dump_state` shows `+glow:shader|pbr`.
- **Build script:** the `GLOW_*` comment says the app's graph repeats the falloff, so the two change together.

### Findings
- **F112. A vertex offset toward the eye works as a depth bias.**
  - The halo's Geometry Modifier moves each vertex 0.03 model units toward the camera. Its depth test then passes over the ledges, pilasters and ribs in front of it (all within 1.5 cm, so nearer than 0.03 along any ray but grazing ones) and fails behind furniture. The halo doesn't move on screen.
  - On the emulator the bed cuts the lowest screens' glow at its edge (10), where the halo without the depth test lay over the bedspread (09).
  - Higher up, the rings still lie over the ledges and pilasters, and they go out with the screens at a shutdown (11).
- **F113. The material validator refuses an emission whose value it can't see.** With `emissiveColor` connected straight to a material input, it scored the halo 30/100 ("likely invisible") and refused it. Through a multiply by constant white (a no-op) it found "a strong bright constant", scored 40 and let it through with a warning.
- **F114. PICO's `Color3` and `Color4` are gamma colours** (their API reference), and `ShaderGraphMaterial.setParameter(Color3)` decodes them to linear.
  - `getEmissiveColor()` hands back the GLB's linear emissive factor unchanged. Passed straight in, the halo's (0.06, 0.30, 1.0) arrived as about (0.005, 0.07, 1.0).
  - The blue matched the old halo pixel for pixel, but green and red fell short and the glow turned violet.
  - `Color4.fromLinearColor` encodes the light first; the rings now match the old halo pixel for pixel (12).
- **Editor rewrites:** saving the scene, the Editor set the screens' material's `applyToneMapping` from 0 to 1 (no effect, F84) and wrote its eye's path relative to the scene (the same file).

### Checks
- **Tests and build:**
  - `testDebugUnitTest` and `:core:test` (327) pass on a fresh run (`--rerun-tasks`).
  - Lint: 0 errors, the same 38 warnings, none in the changed files.
  - `pico-cli app bundle verify` finds the four bundles stored uncompressed.
- **Emulator** (Arcology Nine, Rook, in the room):
  - **The halo's graph:** `prop_display asset=a9_tower slot=ROOM_1 display=a9_display surface=shader ... glow=shader space=room`. The tower stands left of the window behind the bed's platform, which hides its lower storeys and now their glow too (10).
  - **Fallback:** with `display_fallback on` and `room_replace`, the log shows `glow=pbr` and the hidden screens' rings lie over the bed again (09). Switched off again, it shows `glow=shader`.
  - **Shutdown:** `display off` gives `prop_display_power curve=flicker_off power=0.00 ms=1017`, and the screens and their glow go dark (11). `display story` gives `curve=fade_in power=1.00 ms=403`.
  - **Errors:** no FATAL or ANR. The app's remaining errors are the video player's buffer messages and system messages, as before.
- **After merging main** (2026-11-19; Arcology Nine, Rook, in the room; the log is in 16):
  - The tower loads the halo's graph: `prop_display … glow=shader space=room`.
  - The bed's platform cuts the lowest screens and their glow at its edge (15), as in 10.
  - `display off` flickers the screens and the halo out (`ms=1013`), stops the hum and plays the power-down. `display story` fades them back in (`ms=416`), and the hum plays again.

### Human checklist
- [ ] On the headset, put the tower behind real furniture: its glow should stop at the furniture's edge.
- [ ] Walk round the tower: the rings should still lie over the ledges and pilasters from the sides. Raise `DisplayConfig.HALO_BIAS` if a ledge cuts a ring at a steep angle, or lower it if the glow shows through something standing just in front of the tower.

## CI builds (branch `sergio/ci_cd`, 2026-11-21)

### Human request
- "I want to create a CI/CD for pico projects so I can build and download the APK from github actions."
- The human's choices:
  - Adventio first, written so the other PICO Spatial projects can copy it.
  - A debug APK signed with the Mac's debug key.
  - Downloads from GitHub Releases.
  - Unit tests and an APK packaging check on every push and pull request (no lint, no content editor checks).

### Done
- **What the build needs (measured):**
  - The PICO SDK resolves from ByteDance's public Volcengine Maven repo without credentials.
  - **Git LFS:** the APK and the unit tests read 200 LFS files (545 MB) under `app/src/main/assets`. The other ~110 MB, in `design/` and `editor-asset/`, aren't needed.
  - **APK and gradlew:** the debug APK is 578 MB, and `gradlew` isn't executable in git (mode 100644).
- **Why Releases** (GitHub's docs):
  - Workflow artifacts and Packages share a 500 MB pool on GitHub Free, which one APK overflows.
  - Release files have no storage or bandwidth quota, as long as each is under 2 GiB.
  - Git LFS bandwidth is 10 GiB a month on Free, shared with the team's own pulls, so CI caches its LFS objects.
- **Workflow** (`.github/workflows/apk.yml`, "APK"): one job on `ubuntu-24.04`.
  - **Triggers:** pull requests, pushes to `main`, `v*` tags and Run workflow. Changes only to `**/*.md`, `docs/evidence/**` or `design/**` start no run.
  - **LFS:**
    - It lists the object IDs under `LFS_INCLUDE` and restores `.git/lfs/objects` from the cache keyed on them, falling back to the newest cache.
    - It pulls only what's missing and saves the cache at once, so a failing build keeps it.
    - It fails if a file is still a pointer.
  - **Gradle:** Temurin 21 with `actions/setup-java`'s Gradle cache, then one Gradle run of `:core:test testDebugUnitTest :app:assembleDebug` with `-Padventio.versionName`.
  - **Signing:**
    - The `DEBUG_KEYSTORE_BASE64` secret becomes `$ANDROID_USER_HOME/debug.keystore`.
    - After the build, `apksigner`'s SHA-256 must equal the key's (`keytool`). Without the secret, PR and `main` runs warn and publishing runs fail.
  - **Publishing** with `gh` and the job's token (`contents: write`):
    - A tag gets a Release with GitHub's generated notes; a re-run replaces its APK.
    - A manual run deletes and recreates the branch's pre-release `ci-<branch>` at the run's commit.
  - **Reporting:** a job summary (file, size, versionName, signer, release link), and the test reports uploaded on failure (7 days).
  - **Settings:** the app name, `LFS_INCLUDE`, the Gradle tasks, the APK path and the build file the check reads sit in one `env` block, for porting.
  - **Action versions:** `actions/checkout@v7`, `actions/cache/restore` and `save@v6`, `actions/setup-java@v6`, `actions/upload-artifact@v7`. These are the current majors, all on Node 24.
- **`tools/ci/check_apk.py`** (stdlib only):
  - Every `assets/` entry whose extension `noCompress` names (read from `app/build.gradle.kts` with `--stored-from`; `bundle` always) must be stored, and no asset may be an LFS pointer.
  - Inside GitHub Actions each problem becomes an error annotation. `--self-test` builds a small zip in memory.
- **`app/build.gradle.kts`:** `versionName` reads the Gradle property `adventio.versionName` (default `1.0`), so the headset's app info shows which CI build is installed. `versionCode` stays 1, so any build installs over any other.
- **`CLAUDE.md`:** a CI block under Commands.

### Findings
- **F115. `apksigner` 37 prints `V2 Signer: certificate SHA-256 digest:`,** where older build-tools print `Signer #1 certificate SHA-256 digest:`. The workflow reads the first line with `certificate SHA-256 digest:` in it, so either works.
- **F116. `gradle/actions/setup-gradle` v6 moved its Gradle User Home caching into a closed-source component under Gradle's Terms of Use,** a free preview for private repositories (its docs and blog). Its `cache-provider: basic` and `actions/setup-java`'s `cache: gradle` stay on `actions/cache` (MIT). The workflow uses the latter and doesn't need `setup-gradle` at all.

### Checks
- **Packaging check:** `--self-test` passes.
  - On the APK built before this change: 221 assets, 194 checked (4 bundles, 21 GLBs, 75 JPEGs, 50 MP3s, 36 MP4s, 8 WAVs), none compressed, no pointers.
  - On the APK built with `-Padventio.versionName=local-test`: the same.
- **Build:** `aapt2 dump badging` shows `versionCode='1' versionName='local-test'`. The unit tests pass on a fresh run (`--rerun`): `:core:test` 313, `testDebugUnitTest` 14.
- **The workflow:** Ruby's YAML parser reads it, with the triggers, the `env` block and the 15 steps as written. Its shell steps ran against this repo:
  - 200 LFS object IDs, all 64 hex digits, and no pointer left.
  - Branch slugs: `sergio/ci_cd` → `sergio-ci-cd`, `feature/technomancer/Rukul-Flight` → `feature-technomancer-rukul-flight`.
  - The signer check: the local APK's signer equals the Mac's debug key (SHA-256 `bba72daa…`), once F115's pattern was fixed.
- **First run on GitHub** (PR #15): the tests, the build and the packaging check passed.
  - Its summary named `adventio-sergio-ci-cd-4e50262.apk` with versionName `sergio-ci-cd-4e50262`. A pull request builds GitHub's merge commit, hence `4e50262` rather than the branch's `c715c1a`.
  - It gave the size as 551: `du -m` counts MiB. The summary now prints MB (577.6, as here).
  - The run couldn't see a `DEBUG_KEYSTORE_BASE64` secret, so it warned and signed with a throwaway key (`4da89816…`). The key had gone into an environment of that name, and an environment's secrets reach only jobs that name it. It's now a repository secret.
- **Not checked yet:** signing with the secret, a second run restoring LFS from the cache, and publishing (Run workflow after the merge, then a tag).

### Human checklist
- [ ] Add the `DEBUG_KEYSTORE_BASE64` secret: run `base64 -i ~/.android/debug.keystore | pbcopy`, then in the repo open Settings → Secrets and variables → Actions → New repository secret, and paste.
- [ ] Open the pull request: its APK run should pass, and its summary's signer should start with `bba72daa`. A second run should restore LFS from the cache instead of downloading 545 MB again.
- [ ] After merging, start Run workflow on `main`. Download `adventio-main-<sha>.apk` from the `ci-main` pre-release and install it over a local build without uninstalling.
- [ ] For a first real release, push a tag: `git tag v0.0.5`, then `git push origin v0.0.5`.
- [ ] If publishing fails with a 403, check the repo's Settings → Actions → General → Workflow permissions: they must let the workflow's `contents: write` through.

## Ballista mini-game, phase 1: the spike (branch `sergio/feature/ballista-minigame`, 2026-11-23)

### Human request
- "Plan out how to incorporate a similar experience for the Adventio App of the Pico headset", after the three.js mockup of the ballista mini-game (claude.ai/artifact/FY9wZZtXL7Jxza2poDFivn).
- The human's decisions:
  - It **replaces the cards of Rukul's Wrath's last scene (s3)**.
  - **Only the standard spatial input:** gaze + pinch, which the system also maps hand rays and controller rays onto. There is no controller tracking.
  - **Three head hits** win; **Rukul's third fireball** loses, and fireballs always hit.
  - You aim by **swinging the ballista by its handles**.
- **The approved plan, in four phases, each ending with a stop:**
  1. This spike.
  2. The core logic, content, run plumbing and window minimize.
  3. The playable room build.
  4. Headset tuning and docs.

### Done
- **A throwaway test rig, behind DBG `spike_minigame`.** It isn't meant to be merged, only these findings and `docs/evidence/ballista-spike/`.
  - **New file:** `ui/stages/room/RoomSpike.kt`.
  - **Hooks marked "spike":** in `RoomSession`, `AdventioRoom`, `AdventioWindow`, `TheaterViewModel` and `CreatureRenderer`.
  - **Kept for phase 2:** `RoomStageDoor.minimizeWindow()` / `restoreWindow()`.
- **What it does:**
  - **Targets:** three test targets under `room_root`, each with `InteractableComponent` + `CollisionComponent` + `HoverEffectComponent`:
    - an orange box at (−0.45, 0.95, −1.0) Stage m;
    - a cyan sphere at (0.45, 0.95, −1.0);
    - a purple box behind at (0, 0.74, −1.7).
  - **Gestures:** the three standard-input detectors on the room's SpatialView, one `pointerInput` each, aimed at the targets: `detectSpatialTapGesture`, `detectSpatialPointerEvent` (down and up, with the hold time) and `detectSpatialDragGesture` (deltas in px and in meters). All are logged as `spike_input`.
  - **A test panel:** an `AttachmentPanel` in the room's SpatialView with a PICO button (`spike_panel`).
  - **Window and room events:** every lifecycle and container-state event of both (`spike_lifecycle`, `spike_state`).
  - **Probes:** the head pose, Rukul's joints, and frames (`spike_hmd`, `spike_joints`, `spike_frames`).
- **Commands:**
  - `spike_minigame on|off`
  - `view:dp1|none|fill` (the room SpatialView's size)
  - `minimize|restore` (the window's navigator)
  - `minimize_stage|restore_stage` (the Stage's navigator, by the window's id)
  - `hmd`, `joints`, `frames`

### Findings
- **F117. The app can minimize and restore the theater window while the room is open, and it comes back where it was.**
  - **Both navigators work:** the window's own (`minimizeWindowContainer()` / `restoreWindowContainer()`) and the room Stage's (`minimizeWindowContainer("theater", null)`). Each returns true, and the window's navigator still restores while it's minimized.
  - **The window's composition survives:** no `window_closed`, no abandoned run. The room's props didn't re-stand (no `room_theater` / `room_replace`).
  - **Window lifecycle:** minimize gives ON_PAUSE then ON_STOP; restore gives ON_START then ON_RESUME.
  - **Focus:** while the room is open, minimize moves focus to the room (room ON_FOCUSED), and restore brings it back (room ON_UNFOCUSED, theater ON_FOCUSED).
  - **Today's effect:** `TheaterViewModel.onLifecycle` turns ON_STOP into a SYSTEM pause, which pauses the clip, the swings, the sounds, Rukul and the music. The game must ignore that pause while it hid the window itself.
  - **Opening the room** already moves focus the same way (theater ON_UNFOCUSED, room ON_FOCUSED), with no lifecycle change.
- **F118. `HMDTrackingProvider` (`com.pico.spatial.tracking.hmd`) works in the Mixed room with no permission prompt.**
  - `start()` returns SUCCESS, the provider reports SUPPORTED and STARTED, and `latestData.hmdPose.position` is in Stage meters.
  - On the emulator the head stays at (0, 1.645, 0): its camera height at the Stage origin.
  - `HMDTrackingData.timestamp` is internal in 6.1.9.
- **F119. Rukul's joint entities exist but don't move with his clips.**
  - `findEntity` finds `head`, `chest`, `neck.01`, `path` and `Rukul_Rig` on his loaded model.
  - Their Stage positions were identical over 12 samples in 3 s while he roamed (the roam clip moves `path`).
  - Skinning doesn't write back to the joint entities, so bolt hits need head and chest points baked per clip in Blender (phase 3, `rukul_hits.py`).
- **F120. `Activity.spatialContainerStateObservable` is internal in 6.1.9.** The documented way works: the composition local `LocalSpatialContainerStateOwner` (`com.pico.spatial.ui.platform`) `.current.stateObservable.addObserver(SpatialContainerStateObserver)`.
- **F121. Interactable + Collision (box or sphere `ShapeResource`, `PhysicsMaterialResource()`) + HoverEffect attach to `ModelEntity`s in the room without errors.** The room's occlusion hides the far target behind the bed, as it hides the props (`01_rig_window_open.png`).
- **F122. An `AttachmentPanel` in the room's SpatialView renders, but tiny.**
  - Its entity (`attachments.entity(id)`) exists one 100 ms poll after the panel is composed, and parenting it under a room entity places it.
  - At its Compose size the panel is a few centimetres across at 1.2 m (`01_rig_window_open.png`), so the game's HUD needs an explicit size or scale in the room.
- **F123. Switching the room SpatialView's modifier doesn't disturb the room.** Neither `size(1.dp)`, no size, nor `fillMaxSize()` moves any room content (it all converts through Stage space) or recreates the view (no `room_gone`).
- **F98, again:** with its window not in front, the emulator delivered 1 fps to the frame probe, so the frame rate has to be measured on the headset.

### Checks
- **Build and tests:** `:app:assembleDebug` builds (577.6 MB) and the packaging check passes (194 assets stored, no LFS pointers). `:core:test` (313) and `testDebugUnitTest` (14) pass.
- **On the emulator:** installed and launched; Rukul's Wrath begun; the room opened (`room_open_result result=allowed`, `space=full_space`); no crash or ANR across all the spike commands.
- **Evidence** in `docs/evidence/ballista-spike/`:
  - `01_rig_window_open.png`: the rig with the window open.
  - `02_window_minimized.png`: the window minimized, the room fully visible with Rukul frozen by the SYSTEM pause.
  - `03_window_restored.png`: the window back in place.
  - `04_minimized_via_stage.png`
  - `05_view_fill.png` and `06_view_none.png`
  - `07_spike_log.txt`: the log excerpts.
  - `08_user_gesture_log.txt`: the human's gesture checks (below).

### Not checked yet (needs input the agent can't give)
The PICO emulator runs as a bare process, so computer use can't see or click its window.
- **S1:** do taps, press/release and drags reach the targets through the room's 1 dp SpatialView, and through `none` / `fill`? Does the system glow show on gaze? What `kind` does each input report?
- **S2:** does a still pinch-hold stay pressed until release (`down`, then `up held_ms=`)?
- **S4:** does the panel's button take a click, and does the panel block the purple target behind it?
- **S7:** the frame rate on the headset, with the window minimized.
- **On the headset:** minimize and restore again; the window's anchor while it's hidden; Home while it's hidden.

### The human's gesture checks (emulator, eye-gesture mode, 2026-11-23)
These come from the log saved before the phase 2 install (`08_user_gesture_log.txt`). The DBG commands sent before them had already rolled out of the log buffer, so the log doesn't show which SpatialView size was on (the room's default is 1 dp unless `view:` was sent). The window was open at the time: its intro clip kept looping.
- **S1, partly:**
  - **Inputs:** taps, presses and drags reached all three targets (`spike_box`, `spike_sphere`, `spike_far`) as `kind=GazePinch`.
  - **Detectors:** all three fired on the same gesture: `down`, then `drag_start` / `drag` / `drag_end` or `tap`, then `up`.
  - **Drag deltas:** they come in three components, in px and in meters (0.40 mm a px). A 0.2–0.5 s flick moved 0.1–1.1 m.
  - **Glow:** whether the system glow showed on gaze can't be read from the log.
- **S2: not shown.** The longest press lasted 435 ms, so the log has no still 2 s hold.
- **S4, partly:**
  - **Clicks:** the panel took 6 of them (`spike_panel event=click`).
  - **Blocking:** not shown. `spike_far` took taps, but they may have come from around the tiny panel (F122).

### Human checklist
- [ ] **Emulator** (the app is installed with the rig):
  1. Switch the emulator to eye-gesture mode with its lower-right buttons.
  2. Start the story, then turn the rig on and hide the window with these commands, in order:
     - `story fantasy-castle-defense`
     - `companion aldric`
     - `begin`
     - `spike_minigame on`
     - `spike_minigame minimize`
  3. Then, on the orange box and the cyan sphere:
     - hover (does it glow?);
     - click (tap);
     - press and hold 2 s;
     - click-drag.
  4. Click "Tap me".
  5. Repeat after `spike_minigame view:fill` and `spike_minigame view:none`.
  6. Then send `spike_minigame restore` and tell the agent; it reads the `spike_input` and `spike_panel` logs.
- [ ] **Headset:** the same, with gaze+pinch, the hand ray and, if handy, a controller ray. Also:
  - `spike_minigame frames` with the window minimized;
  - press Home while the window is minimized, then come back.
- [ ] **Decide** whether this spike's docs and evidence get committed (the rig itself is throwaway).

## Ballista mini-game, phase 2: core and plumbing (branch `sergio/feature/ballista-minigame`, 2026-11-23)

### Human request
- "Yes, start phase 2", while the human runs phase 1's gesture checks on the emulator. The build there isn't replaced until they report back, and the spike rig stays in the build until then.

### Done
- **Rukul's flip glitch, fixed.**
  - **Cause:** `RunEngine` records a pick as it enters FLIP, so `CreatureMoments` laid him down at the flip of the winning shot, then SAFE replayed his fall.
  - **Fix:** FLIP now shows the act from before the pick.
  - **Tests:** `CreatureTest`, including one driven through `RunDriver`.
- **Content: a scene may play a mini-game.**
  - **Schema:** `Scene.minigame`, a `SceneMinigame(kind, win, lose)` after `hint`; `MinigameKind.BALLISTA` is the only kind.
  - **`ContentValidator` rules:**
    - the kind is known;
    - `win` is one of its scene's safe options and `lose` one of its losing ones;
    - a BALLISTA needs the story's creature, falling on `win` and breathing fire on `lose`;
    - at most `ContentLimits.MAX_MINIGAMES_PER_STORY` (1) a story.
  - **Rukul's Wrath s3** now has `{"kind": "BALLISTA", "win": "s3-a", "lose": "s3-c"}`. It was written through the editor's `content_io` and mirrored with `--sync --mirror`; both copies are byte-identical.
  - **Editor parity:**
    - `content_io.py`: the MINIGAME spec, after `hint`;
    - `validate.py`: `validate_minigames`;
    - `kotlin_facts.py`: `minigame_kinds` from the enum, and `max_minigames`;
    - `stories.js`: a read-only note on the scene card, with its validation messages (there's no form);
    - tests.
- **Run engine.**
  - **Pick source:** `ChoiceBy` (USER, TIMEOUT, MINIGAME) on `RunAction.Choose`, logged as `choice_made by=`. A MINIGAME pick is taken only in a game scene, and only as its win or loss; anything else is `run_ignored`.
  - **No countdown:** a game scene has no Hard countdown.
  - **Autoplay** gives a game scene's result (the win, or the loss) `by=minigame`, without starting the game.
  - **Console projection:** `RunUi.minigame` (`MinigameUi`: kind, status, enabled) shows in place of the cards and REVEAL in the scene's PRESENT and CHOOSE while the game is on offer; its button is live only in CHOOSE, unpaused.
  - **After a game's pick** (`RunState.minigamePicks`), the scene's cards never show, and a loss has no "A losing choice" note.
- **Creature.**
  - **New inputs:** `CreatureAct.DIRECTED`, and `CreatureMoments.act(..., game: MinigameCreature)` with NONE, RUNNING, FELLED and SURVIVED.
  - **RUNNING:** DIRECTED in CHOOSE.
  - **FELLED:** FALL in CHOOSE (from where the game left him), then DOWN for the rest of the run, so the win's fall isn't replayed.
  - **SURVIVED:** HOVER in CHOOSE and FLIP, then BREATH, HOVER and ROAM as after a losing card.
  - **Reduce Motion** leaves DIRECTED to the game.
  - **`CreatureRenderer`:** DIRECTED hovers where he is until phase 3 gives the game his moves; from DIRECTED back to ROAM he glides back to his path.
- **The core game** (`core/minigame/`, tunables in `BallistaConfigCore`):
  - **`MinigameMachine`,** a reducer like the room's:
    - **Phases:** IDLE, OFFERED, STARTING, RUNNING, ENDING, DONE and FALLBACK.
    - **Offering:** it's offered at the game's scene unless something blocks it: `disabled`, `reduce_motion`, `no_room` (and phase 3's `loading`).
    - **Starting:** the press hides the window and stands the pieces, then the game runs.
    - **Ending:** a result brings the window back, then becomes the scene's pick.
    - **Every way out brings the window back first:** a stop, the run moving on, the room going, Reduce Motion, an exit.
    - **Window lifecycle:** the window's own ON_STOP and ON_START are the game's while it hides the window. A window the player brings back by hand pauses the run (USER), and resuming hides it again.
    - **Room lifecycle:** while the window is hidden, the room's ON_STOP pauses the run (SYSTEM).
    - **Refused minimize:** a refused or failed minimize brings the cards back for the rest of the run.
  - **`BallistaGame`,** a pure step function, sub-stepped at 1/120 s:
    - **Loading and winding:** load and wind in either order; two turns cock it (24 clicks).
    - **Firing:** the trigger fires only when the ballista is loaded and cocked.
    - **Flight:** a closed-form bolt flight with swept hit tests, the head before the chest.
    - **Chest hit:** the bolt glances off (spent), and his next attack comes within 3 s.
    - **Head hits:** three of them fell him. One while he draws breath chokes that fireball off (`HEAD_HIT_INTERRUPTS`).
    - **His fireballs** always arrive, bursting 0.6 m short of the eyes; the third ends the game.
    - **Rukul's movement:** he hovers at three spots and glides only to a neighbouring one.
    - **Random numbers:** its own generator, seeded from the run's seed and the scene, so the same run plays the same game.
  - **Pieces:** `Aim`, `Tiller` (inverted, clamped ±34° and −4…20°), `Crank`, `BallistaRig`, `Bolt`, `Flight`, `BallistaStaging` (the ballista 1.4 m ahead of the head, its range pointing at where the window stood) and `MinigameClock` (no time while paused, frames capped at 0.1 s).
  - **Rukul's pieces:** `RukulBrain`, `RukulTiming` (from `rukul.json`), `HitTrack` and `Fireball`.
  - **Placeholders until phase 3:** the rig's sizes, and Rukul's hit spheres (around his mouth, from `breath.mouthAtFireM`).
- **App.**
  - **`domain/MinigameDirector`:**
    - **Scope:** one per run of a story with a game scene, owned by the view model.
    - **Machine:** it feeds the machine the run's moment after every step (`StoryDirector.onStep`), and the window's and the room's lifecycle.
    - **Effects:** it carries them out: the window through `RoomStageDoor`, the pick and the pauses through the run, and the restore wait.
    - **Placement:** it reads the head pose once (`platform/HeadPose`, HMD tracking, F118) and the window's pose, and loads Rukul's breath timing.
    - **Game loop:** it steps the game once a frame (`awaitFrameNanos`) while it's played.
    - **Logs:** everything as `minigame_*` events.
  - **`StoryDirector`:**
    - `choose(id, by)`;
    - `setMinigame(MinigameView)`: the console status, the creature input, the narration hold (reason `minigame`) and the clip hold;
    - `paused` and `onStep`.
  - **Holds while the game hides the window:**
    - `TheaterSession.holdClip`: the hidden screen's clip waits, and the run's pause and the hold combine.
    - `RoomSession.holdLayout`: the props don't follow the hidden window's anchor.
  - **`TheaterViewModel`:**
    - **Exit paths:** the director goes (bringing the window back) before a run is replaced and before the room closes on leaving.
    - **Lifecycle:** the window's lifecycle goes to the game first.
    - **Inputs:** `AdventioRoom` sends the room's ON_START and ON_STOP.
    - **Events:** `TheaterEvent.StartMinigame`.
  - **Console:** `StoryConsole` `MinigameRow`, with the note and "Man the ballista"; its strings are in `strings.xml`.
- **DBG:**
  - `minigame start|win|lose|stop` (win and lose go through the real end path);
  - `minigame_enabled on|off`;
  - `minigame_minimize on|off|fail` (`fail` forces the refusal, to see the fallback);
  - `minigame_input rack|wind:<turns>|hold:on|off|aim:<yaw>,<pitch>|aim:head|aim:chest|tiller:<dx>,<dy>|fire`;
  - `minigame_rukul left|middle|right|attack|hold|go`;
  - `dump_state` adds `minigame=`, `minigame_enabled` and `minigame_minimize`.
- **Events:**
  - **Lifecycle:** `minigame_offer`, `minigame_state`, `minigame_rejected`, `minigame_window`, `minigame_lifecycle`, `minigame_fallback`, `minigame_end`.
  - **Game:** `minigame_place`, `minigame_start`, `minigame_step`, `minigame_wind`, `minigame_fire`, `minigame_hit`, `minigame_miss`, `minigame_rukul`, `minigame_fireball`, `minigame_over`, `minigame_frames`.
  - **Elsewhere:** `head_pose`, `video_hold`, `room_layout_hold`, `choice_made by=minigame`.

### Decisions folded in (say if you disagree)
- **The grips:** the same grips wind and aim. Before the ballista is cocked they wind; cocked, the windlass is locked and they swing the carriage. Phase 3 maps the gestures that way.
- **A head hit while Rukul draws breath chokes that fireball off.** It's tunable, and off makes the game harder.
- **Rukul's spots sit lower:** 2.0 m, the middle one 2.2 m. At 2.2 and 2.45 m his head needed 19.8° of the carriage's 20°, which left no margin; `hisHead_isReachableFromEverySpot` now keeps 2° of margin on every limit.
- **A game stopped without a result** (DBG `stop`) plays the scene's narration again from its start.

### Checks
- **Tests:**
  - `:core:test`: 371 passed. The 58 new tests are in `MinigameMachineTest` (20), `BallistaGameTest` (13), `BallistaStagingTest` (5), `MinigameRunTest` (8), `MinigameContentTest` (6) and `CreatureTest` (+6).
  - `testDebugUnitTest`: 14 passed.
  - The editor suite: 229 OK, and `--check` passes.
- **Build:** `:app:assembleDebug` builds (578.4 MB), and the packaging check passes (194 assets stored, no LFS pointers).
- **Lint:** `:app:lintDebug` has no errors. Of its 39 warnings, none is in this change's code.
- **Design style:** not run. `verify-design-style.sh` comes with `pico-cli setup`, which isn't on this Mac.
- **Evidence** in `docs/evidence/ballista-phase-2/`:
  - `01_editor_scene3_note.jpg`: the editor's note on Rukul's Wrath's scene 3, with the story valid.
  - `02_offer_in_s3.png` to `06_fallback_cards.png`: the emulator checks below.
  - `07_emulator_checks_log.txt`: their log excerpts.

### On the emulator (2026-11-23)
Installed after the human's gesture checks, and played to s3 by DBG (Rukul's Wrath, Aldric). The log excerpts are in `07_emulator_checks_log.txt`.
1. **The offer.** s3 offers the game from PRESENT (`minigame_offer offered=true`). The console shows the note and "Man the ballista" in place of the cards (`02_offer_in_s3.png`).
2. **`minigame start`.**
   - **The window:** it minimizes (`ok=true hidden=true`), and its ON_STOP is the game's (`minigame_lifecycle action=expected`), with no `run_paused`.
   - **Holds:** the narration stops (`reason=minigame`), the hidden screen's clip waits (`video_hold`) and the props hold (`room_layout_hold`).
   - **Rukul:** he hovers (`directed`).
   - **The game runs:** Rukul glided to the left spot, attacked at 11.5 s, and his fireball left 1.25 s into the breath and burst 1.4 s later (`03_game_running_window_hidden.png`).
3. **`minigame win`.**
   - **The fall:** Rukul falls from where he hung (`directed → fall`).
   - **The window** comes back (`restore ok=true`, with its ON_START 15 ms later, `action=restored`), then `choice_made option=s3-a by=minigame`.
   - **No replay:** at the flip his act goes `fall → down` with the fall still running, so it finishes and nothing replays (`creature_place at=fall`, the thud).
   - **After:** the holds lift, s3-a's clip and narration play, and no cards show (`04_win_rukul_down_window_back.png`).
4. **`minigame lose`.** He goes `directed → hover`, the window comes back, and `choice_made option=s3-c by=minigame`. He hovers through the flip, breathes in DANGER and hovers through LOST. The results show no "A losing choice" note (`05_loss_breath.png`).
5. **`exit_story` mid-game.** `minigame_end reason=run_moved` and `minigame_window action=restore ok=true`, then `room_stage state=closing` 9 ms later. The app ends at the Title.
6. **The fallbacks:**
   - **`minigame_minimize fail`:** `minigame_fallback reason=minimize_failed`, and the cards and REVEAL come back (`06_fallback_cards.png`).
   - **`minigame_enabled off`:** `offered=false reason=disabled`; turned on again mid-choice, it's offered.
   - **`reduce_motion on`:** `reason=reduce_motion`; off again, it's offered.
   - **`room_props off`:** `reason=no_room`, and `minigame start` is refused (`not_offered`).
7. **A card pick** (`choose s3-a`): no act change at the flip, then `roam → fall` at SAFE.
- **Also checked:**
  - **Autoplay:** `autoplay safe` at the offer gives `choice_made option=s3-a by=minigame` at once, without starting the game.
  - **DBG `minigame stop`:** it brings the window back and puts the game back on offer.
  - **Stability:** no crash or ANR after F124's fix.
- **The human pressed "Man the ballista" (21:07).** The press started the game: the window minimized and the game ran for 50 s. Nothing showed, because phase 2 has no ballista, HUD or gestures in the room, and Rukul only hovers. With no way to shoot (`shots=0`), his third (unseen) fireball ended it as a loss; the window came back and s3-c was the pick. To the human it "did nothing". With the emulator's window in front, the game got 53 fps.

### Findings and fixes
- **F124. `StoryDirector` crashed at a run's start** (an NPE in `project()`).
  - **Cause:** its first projection (`_ui = MutableStateFlow(project())`) ran before the new `minigame` field was initialized. The JVM tests don't construct `StoryDirector`.
  - **Fix:** the field is declared first.
- **F125. HMD tracking's first samples after `start()` are an empty pose at the origin (0, 0, 0),** so the game took the player's eyes to be on the floor.
  - **Fix:** `HeadPose` now waits for a head at least 0.3 m up (`MinigameConfig.HEAD_MIN_Y_M`), polling up to 30 times, 50 ms apart.
  - **Result:** the first real pose came 16 polls in, at a height of 1.54 m. The spike read 1.645 m after 500 ms.
- **A refused minimize left the placement running** (a `minigame_place` after the fallback). `Remove` now stops it.
- **Rukul falls where the game left him.** Phase 2 doesn't move him to his spots, so he hovered over the player when the game started and, when it was won, landed 0.9 m in front of them. Phase 3's game flies him out to his spots, about 6 m away.
- **F98, again:** while the emulator's own window wasn't in front, the game got 1–2 frames in 3 s; with it in front, 24 fps for 44 s. Frames are capped at 0.1 s, so on a slow emulator the game runs slow rather than jumping.
- **Narration after a fallback:** the scene's voice plays again from its start when the cards come back, as planned.

### Human checklist
- [ ] **For phase 3's input design**, tell the agent:
  - whether the system glow showed on gaze;
  - and, from a still 2 s pinch on a target, whether `spike_input` logs `down` then `up held_ms≈2000` (S2, for winding by hold).
- [ ] **Headset**, when convenient (this build has phase 1's rig and phase 2's plumbing):
  - the spike's gestures with gaze+pinch, the hand ray and a controller ray;
  - "Man the ballista" pressed with gaze+pinch, the window hiding, and `minigame win|lose` bringing it back;
  - Home while it's hidden, then back;
  - the window brought back by hand mid-game (the run pauses, and Resume hides it again).
- [ ] **Decide on s3's texts** (the plan's "yours, later" 1). Its situation ends "You'll only get one shot.", and three head hits win. A game loss plays s3-c's outcome, "The bolt ricochets off Rukul's armored chest…", which doesn't tell of his fireball. Rewrite them in the editor; `voice/fantasy-castle-defense/s3.mp3` and `s3-c.mp3` then need recording again.
- [ ] Nothing is committed: say when, and whether to start phase 3.

## Ballista mini-game, phase 3: the room build (branch `sergio/feature/ballista-minigame`, 2026-11-23)

### Human request
- "Start phase 3", after "Clicking on man the ballista did nothing for me": phase 2 had no ballista in the room, so its game ran unseen until his third fireball.

### Done
- **The asset: `tools/blender/build_ballista.py`.**
  - **Input and output:** it builds from `design/source/fantasy-castle-defense/ballista.blend`, the human's Tripo model with the arrow removed and the levers and drum separated. It writes `app/src/main/assets/minigame/ballista.glb` (3.4 MB, 69.7k triangles, textures at 2048 px as JPEG) and `ballista.json` (the rig facts), and reloads the source file unchanged.
  - **The split, by face:** the model is one welded mesh on a fixed frame.
    - `ballista_stand`: the base beams, the front posts and their braces.
    - `rear_support`: the rear posts, braces, crossbar and under-lever. The app stretches it upward from the base beams so it stays under the stock's end.
    - `carriage`: the stock, the bow frame and arms, the claw, the `windlass` (both levers) and the `drum`.
  - **Movement:** the whole machine turns on `turntable` (a turntable under the front posts), and the carriage tips about the front posts' top.
  - **Markers:** `muzzle`, `nock_relaxed`, `nock_cocked`, `arm_tip_L/R`, `trigger` and `rear_rest` on the carriage; `grip_L/R` on the windlass.
  - **No clip:** the `wind` clip isn't exported; the app turns the windlass and the drum itself.
  - **Frame and scale:** glTF's frame is the range frame: +y up, the muzzle toward −z, +x to the player's right. The scale is 2.2: the hinge stands 0.63 m up, the groove tilts 8.45° at rest, and the arms reach 2.2 m across.
  - **Checked in Blender:** the GLB, re-imported with the carriage tipped +12° and −6° and the rear support stretched to match, then rendered.
- **Core.**
  - **`BallistaInfo` / `BallistaCodec`:** they read `ballista.json`. `BallistaRig.DEFAULT` and `BallistaConfigCore` hold the same figures, and `BallistaFilesTest` checks that they agree, that the GLB has every node and marker, and that the real rig reaches Rukul's head from every spot.
  - **New geometry for the real rig:**
    - the hinge stands 1.75 m ahead of the player (the handles are 1.14 m behind it);
    - Rukul's spots are 6.5 m out;
    - the pitch runs from 0 to 20°, resting at 8.454°.
  - **Sounds:** `SoundConfigCore.MINIGAME_SOUNDS` lists eight sounds, `ballista_click|lock|load|twang`, `bolt_head|chest` and `fireball_flight|burst`.
- **`ecs/minigame/BallistaRenderer`,** owned by `RoomSession`.
  - **Loading:** it loads the model off the main thread when a story with a ballista scene enters the room.
  - **Placement:** it stands the model where `BallistaStaging` says and fades it in and out.
  - **Each frame:** it turns the turntable and the carriage, turns the windlass and the drum, and stretches the rear support.
  - **Drawn parts:**
    - the string, from the arm tips to the nock drawn back by the windlass;
    - the loaded bolt in the groove and the aim guide's dots;
    - the bolts in flight;
    - his fireballs (an additive core and shell);
    - the hits' flashes (warm on the head, cold off the chest).
  - **Gesture targets** (Interactable + Collision + HoverEffect): the rack (procedural, to the player's right), the levers (a box round each knob, `ShapeResource.offsetByTranslation`) and the trigger (procedural, on the stock's right side).
  - **Sounds:** the machine's at the windlass, a hit's where it struck, each fireball's on itself, and the burst where the fireball ends. The run's pause holds them.
- **`CreatureRenderer.direct`:** while his act is DIRECTED, Rukul stands where the game has him each frame. He switches clips (hover, glide, breath) only when the game's clip changes, and the breath brings his fire and roar.
- **Room.**
  - **`AdventioRoom`:** the three standard-input detectors are aimed at the ballista's parts. A press is tracked per pointer, since a drag can end off the part. Drag deltas go from px to dp to m, then into the range frame.
  - **The HUD:** an `AttachmentPanel` while a game is on.
  - **`BallistaHud`:** in the story's genre theme, on the console's genre panel. It shows the step hint, head hits n / 3, his fire as three pips, a warning while he draws breath, Pause / Resume and Exit story (two taps). A burst tints it once for 0.6 s, never flashing (SP-09).
  - **`RoomSession`:** it owns the renderer, hangs the HUD on the ballista, and passes on Rukul's directed place.
- **`MinigameDirector`.**
  - **Lifecycle:** placing shows the ballista and hangs the HUD; removing fades both. It reads the rig from `ballista.json`.
  - **Each frame:** it updates the renderer, places Rukul, and publishes the HUD's state.
  - **Gestures become inputs:**
    - the rack loads;
    - a grip held winds until it's cocked;
    - dragged once cocked, a grip swings the carriage like a tiller;
    - the trigger fires.
- **`TheaterViewModel`:** the offer waits for the model (`BLOCK_LOADING`), the ballista preloads with a ballista story, and it exposes the HUD's state and routes the gestures.
- **The spike rig is gone:** `RoomSpike.kt`, its hooks and DBG `spike_minigame`. Phase 1's findings and evidence stay.
- **Sounds:** eight `PH_` placeholders (`tools/gen_placeholder_sfx.py`, self-test ok), with volumes in `SoundConfig`.

### Findings
- **F126. A room attachment panel comes out about 1 mm a dp:** the 400 dp HUD was about 0.4 m wide at scale 1, and at scale 6 it filled half the view (`05_hud_and_rack.png`). F122's "tiny" panel was the spike's small layout, not a small scale.
- **F127. The ballista loads in 10–20 s on the emulator,** alongside the room's props. The offer waits for it (`minigame_offer reason=loading` until `ballista_loaded`).
- **F98 and F35, again:** with the emulator's window not in front, the game got about 1 fps. Frames are capped at 0.1 s, so the game ran slow: a 0.4 s bolt took 3 s. The emulator's screenshots lag several seconds, so no screenshot shows a fireball in flight; its launch and burst are in the log.
- **The head pose varies on the emulator:** 1.20, 1.54 and 1.645 m between runs. It's always read after F125's wait.

### Checks
- **Tests:**
  - `:core:test`: 376 passed, including `BallistaFilesTest` (5).
  - `testDebugUnitTest`: 14 passed.
  - The editor suite: 229 OK.
- **Build:** `:app:assembleDebug` builds (582 MB), and the packaging check passes (203 assets stored, no LFS pointers).
- **Lint:** no errors. Of its 39 warnings, the one from this change is `AdventioRoom`'s gesture Modifier factory, the same pattern as the spike's.
- **Design style:** not run; the script isn't on this Mac.
- **On the emulator**, played by DBG (screenshots in `docs/evidence/ballista-phase-3/`):
  1. **The offer:** the room opens, the ballista loads (all nodes found) and s3 offers the game.
  2. **`minigame start`:** the window hides, the ballista stands 1.75 m ahead, the HUD hangs on it, and Rukul hovers at the middle spot about 8 m out (`01_game_started.png`).
  3. **Load and wind:** `minigame_input rack` and `wind:1` load the bolt and half-draw the string, at 12 clicks a turn (`02_loaded_half_wound.png`).
  4. **Cock and aim:** `wind:1` cocks it at 24 clicks with the lock; `aim:head` tips the carriage up, the guide's dots climb toward him, and the string is drawn back in a V to the claw (`03_cocked_aimed_at_head.png`).
  5. **Three shots win:** `fire` gives `minigame_hit part=head hits=1`, and two more shots give `hits=3` and `minigame_over result=win`. Rukul falls from his spot, the ballista fades out, the window comes back, and `choice_made option=s3-a by=minigame` (`04_won_window_back.png`).
  6. **The HUD:** at its final size and place, with the step hints, the hits and his fire's pips (`06_hud_scale1.png`, `08_hud_after_burst.png`).
  7. **His attacks:** he glides between spots and plays the breath clip with his fire; the fireball leaves 1.25 s into it and bursts 1.4 s later.
  8. **Three fireballs lose:** after the third burst, the window comes back with s3-c and Rukul beside the player after his breath (`09_lost_breath.png`).
  - **Memory:** 260 MB total PSS in the room after a game, below F47's 321–361 MB.
  - **Stability:** no crash or ANR.

### The human's check (emulator, 2026-11-23)
- **"Gestures work on the emulator":** loading at the rack, winding by holding a crank handle, aiming by dragging a handle and firing at the trigger, with gaze + pinch in the emulator's eye-gesture mode.

### Not checked yet
- **On the headset:** the fireball and the hit flashes, the sounds, the frame rate, the HMD pose's frame (Stage meters?), Home mid-game, the window brought back by hand mid-game, and Exit from the HUD.
- **Deferred to phase 4:** `tools/blender/rukul_hits.py`, the baked head and chest points. The hit spheres are still the config's (around his mouth).

### Human checklist
- [x] **Emulator** (eye-gesture mode, with the mouse; the human: "Gestures work on the emulator"), on Rukul's Wrath: `story fantasy-castle-defense`, `companion aldric`, `begin`, then play to s3 and press "Man the ballista". Then:
  1. pinch the bolt rack, to your right, to load;
  2. pinch and hold a crank handle until it locks (two turns, about 2 s);
  3. drag a handle to aim (the carriage swings the other way, like a tiller), then pinch the grey trigger on the stock's right side;
  4. try a full win and a full loss.
  - Tell the agent whether the targets glow, whether the hold winds, and how the aiming feels.
- [ ] **Headset:** the same with gaze+pinch, the hand ray and a controller ray. Also:
  - Home mid-game, then back;
  - bring the window back by hand mid-game (the run should pause, and Resume hides it again);
  - Exit story from the HUD (two taps).
- [ ] **Decide on s3's texts** (still open from phase 2).
- [x] Commit phases 1 to 3 (the human: "Commit what we currently have before we make more improvements").
- [ ] Say whether to start phase 4 (tuning, comfort, final sounds, docs).

## Ballista mini-game: the bolts and their rack (branch `sergio/feature/ballista-minigame`, 2026-11-23)

### Human request
- "Lets start with the arrows, they need to be more out of the way from the ballista, otherwise I can trigger the firing mechanism, also, we need to improve the look of the arrows, use the blender MCP if needed". The human's screenshot showed the rack's box bolts right beside the right handle and the trigger.

### Done
- **The models: `tools/blender/build_bolts.py`,** built from nothing in Blender 5.2: `blender --background --factory-startup --python tools/blender/build_bolts.py` (F130).
  - **`bolt.glb`** (222 triangles, 22 KB):
    - **Parts:** an octagonal shaft, a socketed iron bodkin, an iron nock cap, three leather vanes with a swept fletching cut, and cord bindings behind the socket and at both ends of the vanes.
    - **Frame:** centered on its origin, its tip toward +z, one vane straight up. Its length is `ballista.json`'s `boltLengthM` (1.47 m).
  - **`bolt_rack.glb`** (38 KB):
    - **Parts:** a rack with iron bands holding three bolts tip up (nodes `rack_bolt_0..2`, left to right).
    - **Frame and size:** its origin on the floor under its middle, its front toward +z; 0.58 × 0.3 m and 1.54 m tall.
  - **Materials:**
    - **The wood is the ballista's own:** a 222 × 76 px patch of plank grain cut from `ballista.glb`'s base colour (`WOOD_PATCH`). The shafts get a lighter copy (`SHAFT_TINT`), to be easier to follow in flight.
    - **The iron** is only half metallic, so it doesn't go black on PICO with nothing to reflect.
  - **Renders:** in Blender, both models alone and standing with the ballista: from the player's eyes, turned toward the rack, from above and from outside (`blender_*.png`).
- **The rack's place:** (1.85, 1.2) in the range frame, about 73° to the player's right and 1.9 m away, turned to face them (`BallistaStaging.rack`, `rackYawDeg`). At its old spot beside the handles, (0.7, 0.9), the machine swung through it (F128).
  - **The floor outline:** `build_ballista.py` now writes the machine's outline into `ballista.json` (`footprint`): a 31-point convex hull of every vertex seen from above, with the carriage tipped from 0 to 20° and the levers turned a whole turn. The GLB came out byte-identical.
  - **`BallistaFilesTest` keeps the rack clear:**
    1. **Of the swing:** at every yaw within ±34°, the outline stays at least `RACK_SWING_GAP_M` (0.35 m) from the rack's footprint circle. It's 0.40 m.
    2. **Of the controls, as seen from the eyes:** eyes 1.15 to 1.85 m up, every aim, the levers at rest (as at every load). A gaze at any part of the rack passes the grips' and the trigger's targets by at least `RACK_VIEW_GAP_DEG` (2°). It's 3.5°.
    3. **Of the player:** within 80° of straight ahead (`RACK_MAX_TURN_DEG`), clear of where the player stands, and facing them.
  - **Proof:** at the old spot, tests 1 and 2 both fail.
  - **The sizes moved:** the targets' sizes (`GRIP_TARGET_M`, `TRIGGER_*`) and the rack's (`RACK_*`) moved to `BallistaConfigCore`, so the tests can read them.
- **`BallistaRenderer`:**
  - **Loading:** it loads `bolt.glb` and `bolt_rack.glb` with the ballista. Without all three, the game isn't offered and the cards stay.
  - **The bolts:** the loaded bolt is the model itself. The bolts in flight are a pool of four copies, enabled and disabled, never destroyed (F109).
  - **The rack:** one target entity (its whole box) with the model under it, so the hover glow reaches the model. While a bolt is loaded, its place in the rack stands empty, a different place each shot.
  - **Removed:** the procedural box bolts and box rack.
- **Upright bolts:** `Flight.upright(dir)` turns a bolt by a yaw, then a pitch, with no roll. The loaded bolt's top vane stands up out of the groove, and a bolt in flight never spins as its course bends (F129).
- **The HUD's load hint** now reads "Turn to the bolt rack on your right and pinch it to load a bolt."

### Findings
- **F128. Beside the handles, the rack stood inside the ballista's swing.**
  - **The swing:** at full yaw, the machine's outline swept over the rack's spot.
  - **The gaze:** from the eyes, the right grip's target covered the rack, with a 31° overlap.
  - **The result:** a pinch meant for the rack could land on the controls, as the human found.
  - **The fix:** a spot that clears both needs about 70° or more to the right. Closer to straight ahead, the right grip, low and near the player, is in the line of sight to the rack's lower part.
- **F129. A shortest-arc turn rolls a bolt aimed downrange upside down.**
  - **Cause:** `CreatureStaging.fireTurn` turns +z straight onto the aim. For an aim near −z, that's a half turn about a horizontal axis.
  - **Effect:** the loaded bolt's top vane went into the groove, and a bolt's roll would jump as its course crossed −z.
  - **Fix:** `Flight.upright` (yaw, then pitch); `BallistaStagingTest` covers it.
- **F130. Through the Blender MCP, loading a file mid-script breaks the script.**
  - **The context:** after `read_homefile` or `open_mainfile`, the rest of the script has no context for operators ("'Context' object has no attribute 'active_object'").
  - **A new scene doesn't help:** it isn't the context's scene, so a selection export took the open file's ballista along (a 14.5 MB `bolt.glb`).
  - **The workaround:** the bolt and ballista builds run in background Blender. Through the MCP, load a file only in a call of its own.

### Checks
- **Tests:**
  - `:core:test` and `testDebugUnitTest`: 395 passed, including `BallistaFilesTest` (9: the rack's three, and the models' bounds and nodes) and the upright-turn test in `BallistaStagingTest`.
  - **Mutation check:** with the rack moved back to (0.7, 0.9), the swing test and the gaze test both fail.
- **Build:** `:app:assembleDebug` builds (582 MB). The packaging check passes: 205 assets checked, none compressed, no LFS pointers. Both new GLBs are stored and tracked by Git LFS.
- **On the emulator,** played by DBG to s3, then `minigame start` (`docs/evidence/ballista-bolts/`):
  - **Loading:** `ballista_loaded ... bolts=5 rack_bolts=3`.
  - **Before loading:** the forward view shows the ballista's controls with no rack among them, and the new hint (`01_forward_unloaded.png`).
  - **Loaded:** `minigame_input rack` loads. The bolt rests in the groove against the relaxed string, its top vane up (`02_forward_loaded.png`).
  - **Logs:** no crash or ANR, and no Adventio errors (`03_emulator_log.txt`). The `SpatialPack ConvertPositionTo` errors every 2 s are the room's known ones.
  - **Rukul:** he attacked as usual.
- **Seen in passing, not from this change:** `object_sound_missing name=fireball_flight emitter=fireball_2 reason=prepare_failed`. The second fireball flew silent; the first had its sound.
  - **Likely cause:** destroying the first fireball's entity, or closing its controller, released the shared `AudioResource`, as F109 found for materials.

### Not checked yet
- **The rack itself on the emulator:** it stands 73° to the right, outside the emulator's fixed view. pico-cli can't turn the view, and the emulator's window can't be driven in the background, so its look, its facing, its glow and loading from it wait for the human.
- **On the headset:** everything in phase 3's list.

### Human checklist
- [ ] **Emulator,** on Rukul's Wrath at s3: press "Man the ballista", then turn right (about 73°) to the rack. Check that:
  1. it faces you, its wood matches the ballista's, and it holds three bolts;
  2. pinching it (it glows) puts a bolt in the groove and empties its place in the rack;
  3. after winding, aiming and firing, the bolt flies with its vanes upright;
  4. swinging the ballista fully both ways, nothing comes near the rack, and a pinch at the rack never fires.
- [ ] **Say whether the rack's place suits you.** A clean line of sight from you to it needs about 70° or more to your right. Closer to straight ahead, the right crank handle stands in front of its lower part.
- [ ] **Say whether to fix the second fireball's missing flight sound now** or with phase 4's sounds.
- [ ] **Headset:** phase 3's list.

## Ballista mini-game: a true aim path, and hits on his real head (branch `sergio/feature/ballista-minigame`, 2026-11-24)

### Human request
- "The aim path needs some improvements, currently I dont think is accurate and the shots are not hitting the target."
- Asked how much the path should help, the human picked "Ring, no light-up": the ring shows the hit zone at his range, and the player judges it.

### Done
- **The cause:** the game counted hits against the config's guessed spheres, and they sat well below his visible head (F131).
- **The bake: `tools/blender/rukul_hits.py`,** in Blender 5.2: `blender --background --factory-startup --python tools/blender/rukul_hits.py`.
  - **Input:** it imports `creatures/rukul.glb`, the model the app draws, and classes each vertex by its strongest bone (head: `head`, `snout`, `snout.02`; chest: `chest`, `spine.02`).
  - **Sampling:** for `hover`, `glide` and `breath`, at every frame (24 fps), it records each part's centroid in his frame (x, y up, z the way he faces, from his pivot).
  - **Radii and floor:** each part gets one radius per clip, the distance holding 85% of its vertices at its widest frame. It also records his lowest point below the pivot.
  - **Output:** `app/src/main/assets/creatures/rukul.hits.json` (8 KB).

  | Clip | Head centroid | Chest centroid | Radii (head, chest) | Lowest point |
  |---|---|---|---|---|
  | `hover` | (0, 0.50–0.58, 0.64) | (0, 0.17, 0.17) | 0.28, 0.32 m | −1.14 m |
  | `glide` | (0, 0.16–0.18, 0.85) | (0, 0.05, 0.25) | 0.28, 0.32 m | −0.45 m |
  | `breath` | y from 0.14 (lunging) to 0.97 (rearing) | | 0.31, 0.36 m | −1.90 m |

- **Core:**
  - **`HitTrack` is per clip** (`HitClip`): the game takes the clip he plays at its time, round and round a loop, held at the breath's end, blended between frames. A clip without a track (his fall) uses the hover's. `HitTrackCodec` reads the file and refuses one without usable clips.
  - **The fallback:** `HitTrack.DEFAULT` stands in without the file. Its config figures (`HEAD_*`, `CHEST_*`) are now the baked hover means.
  - **`MIDDLE_LIFT_M` went from 0.2 to 0.** With his real head, the raised middle spot needed 18.35–18.8° of the carriage's 20°. At 2.0 m, every spot needs at most 17°.
  - **His height stays:** at the bottom of his bob, his breath reaches 1.7 cm above the floor, so his spots can't come down.
  - **`BallistaGame.guide(state, setup)` returns an `AimGuide`:** 16 dots (`AIM_GUIDE_DOTS`, was 6), evenly spaced in time along the flight, out to where it reaches his range (his head's distance across the floor from the muzzle).
  - **The ring (`AimRing`):** there, centered on the flight and facing along it, with his head sphere's radius plus the bolt's. His head inside it means a hit, where he is now. Short of his range (the floor, the bolt's life), the dots stop and there's no ring.
  - **Near misses:** a bolt keeps its nearest pass to his head sphere's surface, and a miss reports it.
- **App:**
  - **`MinigameDirector`:** it loads `creatures/<model>.hits.json` beside his timing; without it, `minigame_hits_missing` and the default. `minigame_place` adds `hits=file|default`, and misses log `minigame_miss bolt nearest_m`.
  - **`BallistaRenderer`, the dots:** the path's dots keep a constant angular size from the eyes (`GUIDE_DOT_DEG`), so the far ones stay visible.
  - **`BallistaRenderer`, the ring:** 28 dots (`RING_DOTS`), in the path's colour.
  - **Why dots, not a torus:** the 6.1 docs don't say which axis `MeshResource.createTorus` lies around, or whether its radii are edges or centerline and tube.
  - **DBG `minigame_spheres on|off`:** it draws his two hit spheres, see-through, where the game has them (head warm, chest cold). `dump_state` adds `minigame_spheres`.
  - **The HUD's aim hint:** "Drag a handle until his head is inside the ring, then pinch the trigger."

### Findings
- **F131. The game's hit spheres sat about 0.5 m below Rukul's head while he hovers.**
  - **The guess:** the config placed the head at (0, 0.05, 0.85) from his pivot, near his mouth at full fire. That matches only the `glide` clip.
  - **What his rig does:** hovering (most of the game), his head rides at (0, 0.54, 0.64) and his chest at (0, 0.17, 0.17).
  - **The result:** a bolt that visibly passed through his head flew over both spheres.
  - **The constraint:** his joints can't be read at runtime (F119), so the spheres are baked from the skinned mesh per clip and played by the clip's time.

### Checks
- **Tests:** `:core:test` and `testDebugUnitTest`: 406 passed.
  - **`HitTrackTest` (6):** the clip and time lookup, the breath held at its end, the hover used for a clip without a track, the spheres turned with him, the default, and the codec refusing broken files.
  - **`BallistaFilesTest` (12):**
    - the file covers the game's three clips at the clips' own lengths;
    - his head is ahead of his chest, and above it while hovering;
    - his lowest point stays above the floor at every spot;
    - the config's stand-ins are within 5 cm of the baked hover;
    - the real rig reaches his baked head all through the hover loop, from eyes 1.15–1.85 m up, with 2° to spare.
  - **`BallistaGameTest` (15):**
    - the guide's dots lie on the flight, out to his range;
    - the ring sits there with his head sphere's radius;
    - aimed at his head, his head is in the ring and the shot hits;
    - aimed aside by the ring's angular radius and a degree, his head is out of the ring and the shot misses, reporting how close it passed.
  - **Mutation check:** with the old middle lift (0.2 m), the reachability test fails ("eyes 1.15, middle: pitch 18.35").
- **Build:** `:app:assembleDebug` builds. The packaging check passes (205 assets checked, none compressed, no LFS pointers).
- **Lint:** no errors, and the same 39 older warnings, none in the changed files.
- **The director's loaders:** `rig()`, `timing()` and the new `hits()` now rethrow a coroutine's cancellation. Before, a game removed while they read files would have gone on to stand the ballista.
- **On the emulator,** played by DBG to s3, then `minigame start`, `minigame_rukul hold` and `minigame_spheres on` (`docs/evidence/ballista-aim/`):
  - **The track:** `minigame_place ... hits=file`, and all three spots stand at 2.0 m.
  - **The spheres sit on him:** hovering at the middle spot (room mesh off, F132), the head sphere holds his head and the chest sphere his chest (`06_spheres_hover.png`).
  - **The guide:** after `rack`, `wind:2` and `aim:head`, the dotted path climbs from the muzzle to a ring of dots round his head (`07_ring_on_head.png`). `fire` gives `minigame_hit part=head hits=1`.
  - **A near miss:** the same aim swung 4° aside (`tiller:0.08,0`) puts the ring just beside his head (`08_ring_off_head.png`). `fire` gives `minigame_miss nearest_m=0.10`.
  - **Stability:** no crash or ANR, and no Adventio errors (`10_*`, `11_emulator_log_run2.txt`).
  - **The first run** (`01`, `04`, `05`): aimed at him mid-glide and mostly hidden by the apartment's picture; kept for the record.
- **The breath, on the emulator only:** with its window behind others (F98), the game's clock ran at about 0.09× real time, while PICO plays his clips in real time.
  - **What it showed:** his breath clip finished while the game's breath was still rearing, so the head sphere sat about 0.3 m above his head (`09_spheres_breath.png`).
  - **On the headset:** at full frame rate the two clocks agree. Hover and glide barely move his head, so they matched anyway.

### Findings, continued
- **F132. In the emulator's apartment, the room mesh hides Rukul behind the picture above the bed.**
  - **What it covers:** with the mesh occluding, only his wingtips and the top of his head sphere showed above the frame, and the aim guide's far end vanished there too (`01`, `05`).
  - **The labels:** no anchor there is labeled wall art. The occluding anchors are BED, CABINET, CHAIR, LAMP and PLANT, so one of them covers the picture's area.
  - **The workaround:** DBG `room_mesh off` shows him.
  - **Open:** whether a real room's labels do the same is unknown.
- **The fireball's flight sound** (the previous section's `prepare_failed`) didn't come up: the one fireball in these runs launched without it failing.

### Not checked yet
- **Your own aim:** gaze and pinch, dragging a handle to line the ring up with his head.
- **On the headset:** everything here; in particular, whether the breath's head stays in step at full frame rate.

### Human checklist
- [ ] **Emulator:** in the apartment room, send DBG `room_mesh off` first, or he hides behind the picture (F132). At s3, load, wind, then drag a handle until his head is inside the ring and fire. Three head hits win. Say whether the ring sits right and whether hits match what you see.
- [ ] **If anything looks off:** DBG `minigame_spheres on` draws his hit spheres where the game has them.
- [ ] **Headset:** phase 3's list.
- [ ] **Commit** when you're happy.

### The glowing reticle (the human's follow-up)
- **Request:** "I want the reticle to be improved, the current app only uses a bunch of spheres, but the mockup has a more polished glowing circle." The human sent the app's ring of dots beside the web mockup's glowing ring.
- **The mockup's ring:** its `ringTex` is a canvas radial gradient on a sprite that faces the camera, drawn additively and tinted #ffe2a0:
  - clear out to 56% of the radius;
  - a bright warm-gold ring at 71%;
  - an orange halo at 80%, fading out at the edge.
- **The app's, painting:** `ReticleArt` paints the same gradient (`BallistaConfig.RETICLE_STOPS`, `RETICLE_COLORS`) over black at 256 px, off the main thread, into a `TextureResource`.
- **The app's, drawing:**
  - **Mesh and material:** a unit square (`MeshResource.createPlane`, which faces ±z) carries the texture, with an additive unlit material that draws both sides, tinted `RETICLE_TINT`.
  - **Each frame:** it stands at the ring's middle and turns to face the player's eyes (`Flight.upright`). It's scaled so the bright ring lies at the hit zone's radius (`RETICLE_RING_SHARE` 0.714).
  - **Why over black:** with additive blending, black adds nothing and brightness alone is the glow, with no premultiplied alpha in play.
- **The path stops at the ring:** `AimGuide.pathOutsideRing(eye, clear)` drops the dots that look inside the ring from the eyes.
  - **Why angular:** the flight's last stretch comes at the ring from in front, so it looks inside the ring however far in front it stands. A first try that measured 3D distance left those dots in.
- **The ring of 28 dots is gone.** Without the texture (`ballista_reticle_missing`), the path's dots still show the aim.
- **Checks:**
  - **Tests:** 407 unit tests passed. The new path test checks that the kept dots look outside the ring, and that the last stretch, well in front of the ring, is dropped.
  - **Lint:** the same 39 older warnings. Its one new suggestion, the KTX `createBitmap` that `BookArt` already uses, is taken.
  - **Packaging:** the check passes.
  - **On the emulator:** the glowing ring circles his head, his face clear inside it, and the dots stop at its lower edge (`12_reticle_on_head.png`). Swung 4° aside, the ring sits beside his head (`13_reticle_off_head.png`).
- **Seen in passing:** `pico-cli capture screenshot` won't replace an existing file. It fails with "Screenshot output already exists … Pass --replace to replace it", so a run that reuses a name keeps the old image. Capture with `--replace`, or to a new name.

### The flowing aim path (the human's follow-up)
- **Request:** "lets make another improvement, animate the dotted path going up to the reticle".
- **The flow (`BallistaGame.guide`):** point k now stands (k + `lead`) / 16 of the way out to the ring. `lead` runs from 0 to 1 at `AIM_GUIDE_FLOW_HZ` (2) slots a second on the game's clock, so every dot moves on to the next one's place twice a second.
  - **The pause:** the flow freezes with the run's pause, since the game's clock stops.
  - **SP-09:** each spot on the path sees a dot pass twice a second, under the 3 Hz limit.
  - **Reduce Motion:** the game never runs under it, since it isn't offered (D-23).
- **The fades (`AimGuide.dots(eye, clear, edgeFade)`):** each dot carries a scale.
  - **At the muzzle:** the dot leaving it grows in over its first slot.
  - **Without a ring:** the last dot shrinks out over its final slot.
  - **At the ring:** dots shrink away over `RETICLE_EDGE_FADE` (0.6) of the ring's angular radius outside its edge, and none show inside it. The test is by angle from the eyes, as before.
  - **The renderer** sizes each dot's angular size by its scale, so dots never pop in or out. `pathOutsideRing` is gone.
- **Checks:**
  - **Tests:** 408 unit tests passed.
    - **The flow:** a quarter of a slot on, every dot has moved out; a whole slot on, they stand in the same places again; a frame with no time doesn't move them.
    - **The fades:** the first dot's scale is `lead`; none look inside the ring; the last before it shrinks; without a ring the last dot fades out and those between are whole.
    - **The places:** point k sits at (k + `lead`) / 16 of the flight out to the ring.
  - **Build:** the APK builds.
  - **On the emulator:** a 12 s recording (`16_flow.mp4`). With its window behind others, the emulator ran the game's clock at about a tenth of real time (F98), so the flow crawls there; at the headset's frame rate it runs at full speed.
  - **Frames 3 s apart:** the dots climb toward the reticle, a new dot grows in at the muzzle end (`14_flow_frames_muzzle.png`), and the top dot shrinks as it reaches the ring's edge (`15_flow_frames_ring.png`).
- **Seen on the emulator:** the aim was set once, so his head bobs through the ring (about ±12 cm: the game's bob and his clip's). The ring marks where the bolt goes, not where he is.
- **Human checklist:** on the emulator or the headset, watch the path while aiming, and say whether the flow's speed suits you. `AIM_GUIDE_FLOW_HZ` tunes it, up to 3 for SP-09.

### The trigger lever (the human's follow-up)
- **Request:** "Can we also replace this button with a lever?", with a screenshot of the grey box beside the claw.
- **The model: `tools/blender/build_trigger.py`** (Blender 5.2, `--background --factory-startup`; it borrows `build_bolts.py`'s wood and mesh helpers). It writes `trigger.glb` (132 triangles, 16 KB), its origin the pivot:
  - an iron pivot boss along x;
  - an iron arm standing up, raked 14° back toward the player;
  - a wooden handle at its top, out to the right, capped with iron.
- **Its materials:**
  - **The wood:** the ballista's own patch, untinted like its crank handles.
  - **The iron:** the ballista's iron, averaged off its texture's riveted plates (sRGB about 0.40, a linear 0.14). `build_bolts.py`'s flat `IRON`, a linear 0.44, shows nearly white beside the ballista's; the bolts still use it.
- **Why it stands up:** a first version hung down the stock's side, which from the player's eyes left only its boss in sight, under the ballista's right crank handle.
- **The app:** `BallistaRenderer` loads it with the other models (the game needs all four). The grey box and `TRIGGER_COLOR` are gone.
  - **Placement:** a pivot holder stands at `ballista.json`'s trigger point (the stock's top right edge, beside the claw), with the model under it.
  - **Its target:** the box round the lever (`TRIGGER_WIDTH/HEIGHT/DEPTH_M` about `TRIGGER_TARGET_X/Y/Z_M` from the pivot), grown 1.6 times. `BallistaFilesTest` keeps the model inside it.
  - **The pull:** a shot pulls the handle back toward the player and lets it settle (`TriggerPull.angleDeg`: 32° in 0.08 s, then back over 0.4 s). It runs on the game's clock, so it freezes with the run's pause.
- **Checks:**
  - **Tests:** 410 unit tests passed, with the lever inside its target box and the pull's curve (pulled at 0.08 s, halfway back at 0.28 s, at rest at 0.48 s).
  - **Lint:** the same 39 older warnings.
  - **Packaging:** the check passes, with `trigger.glb` stored uncompressed and in Git LFS.
  - **On the emulator:** the lever stands beside the claw, its handle out to the right (`17_trigger_lever.png`). This run's game clock kept real time.
  - **Recorded at 24 fps,** three shots each swing the lever back and settle it within about half a second (`18_trigger_pull_frames.png`, `19_trigger_pulls.mp4`). A screenshot a second after a shot caught it already back at rest.
- **Not checked:** pinching the lever by gaze. DBG `fire` skips the gesture; the target is the lever's box, grown 1.6 times.

### Five lives (the human's follow-up)
- **Request:** "Lets also increase the lived to 5". The player now takes five of Rukul's fireballs before losing: `BallistaConfigCore.BURNS_TO_LOSE` went from 3 to 5. Three head hits still win.
- **What reads it:** the game's loss and the HUD's fire pips (now five), the director's `dump_state` (`burns=n/5`), the offer's text ("its fifth fireball ends the fight") and two code comments.
- **The test:** `BallistaGameTest`'s loss test now counts `BURNS_TO_LOSE` fireballs out, bursts and attacks. It pins five, so a change shows up.
- **Checks:** 410 unit tests passed and the APK builds. On the emulator, a DBG attack's fireball lit the first of five pips, and `dump_state` showed `burns=1/5` (`20_hud_five_lives.png`).
- **Balance:** at 10–13 s between attacks, a game that ends in a loss now runs about a minute, against about 40 s before. Phase 4's tuning can move `ATTACK_MIN_S`/`ATTACK_MAX_S`.

## Rukul's fire and fireball, as textured Spatial Editor particles (branch `sergio/feature/ballista-minigame`, 2026-11-24)

### Human request
- "I need you to improve the quality of Rukuls fire and fireball", with two references:
  - a game-style fireball: white-hot core, flame tongues swept back, sparks, dark smoke trailing, faint speed streaks;
  - a ball of swirling flame filaments, orange-red with darker gaps.
- Their decisions:
  - Spatial Editor particles, not code-drawn sprites;
  - in the mini-game, a short flare at his mouth spits the fireball;
  - the burst at your eyes blooms flames out around you and fades in about 0.6 s, with sparks and smoke and no white flash.
- **Two sessions split the work on this checkout:**
  - one did the textures, the Editor scenes and the packs (this part);
  - the other did the app code, the tests and the checks (the part after it).

### Done: the textures
- **The build:** `tools/blender/build_fire_fx.py` (Blender 5.2, for its numpy; `--background --factory-startup`, about 5 s, seeded) writes into the Editor project's `Sources/Textures/fx/`, in Git LFS through `editor-asset/**/*.png`:

  | File | Frames | Size | What |
  | --- | --- | --- | --- |
  | `fire_puff.png` | 4×4, frame 0 top left | 1024² | one flame puff over its life: a hot core swells into domain-warped licks that lift, thin and break into wisps. Warm white, so each emitter's colour over life colours it |
  | `fire_swirl.png` | 4×4, looping | 1024² | the human's second reference: ridged noise on a turning sphere, twisted into swirls, a hot centre and a ragged rim. Coloured by heat, deep red to white |
  | `smoke_puff.png` | 4×4 | 512² | a billowing grey puff that thins out; its emitter's colour darkens it |
  | `spark.png` | 1 | 64² | a bright dot |
  | `glow.png` | 1 | 128² | a radial falloff (not used yet) |

- **Colour and alpha:** colours are sRGB. The falloff is in alpha only, since PICO's additive blend multiplies colour by alpha (F81). Every texel keeps its colour where its alpha is 0.
- **Contact sheet:** `docs/evidence/rukul-fire/01_textures.png`.
- **Import settings:** the Editor wrote a `.picometa` beside each the first time it listed them (RGBA8, max size 1024, mipmaps on).

### Done: the Editor scenes (Spatial Editor 6.1.7, built in its window by desktop control)
- **Every emitter:** Billboard, Facing Mode Camera Position, Default Unlit. A texture goes in Base Color's texture slot and a flipbook under Texture Animation. Anything not listed is as in the 2026-10-30 recipe ("Rukul in the room").
- **`rukul_fire`** (retuned). Flame, Sparks and Smoke stay at the origin, turned 90° about x so they fire along +z. The bundle now carries the whole breath; the app hides the baked blobs once it loads.

  | | `Flame` | `Sparks` | `Smoke` |
  | --- | --- | --- | --- |
  | Texture | `fire_puff` | `spark` | `smoke_puff` |
  | Texture Animation | 4×4, Play Once, 32 fps | off | 4×4, Play Once, 14 fps |
  | Blending | Add (was Transparent) | Add | Transparent |
  | Sort Order | Unsorted | Unsorted | Decreasing Distance |

- **`fireball`** (new). It holds copies of those three, plus a fourth, under `Root`. The app moves its root along the flight and turns +z along it.

  | | `Body` | `Trail` | `Smoke` | `Sparks` |
  | --- | --- | --- | --- | --- |
  | Copied from | Flame | Flame | Smoke | Sparks |
  | Turned about x | 0° | −90°: fires along −z, behind the ball | −90° | −90° |
  | Simulation Space | Local (stays with the ball) | World | World | World |
  | Shape | sphere 0.08 | cone 0.1, spread 25° | cone 0.06, spread 30° | cone 0.05, spread 60° |
  | Birth rate | 40/s | 140/s | 40/s | 60/s |
  | Lifetime | 0.35–0.5 s | 0.25–0.4 s | 0.6–0.9 s | 0.3–0.6 s |
  | Start speed | 0.05–0.15 m/s | 0.3–0.8 m/s | 0.2–0.5 m/s | 1–2.5 m/s |
  | Start size | 0.30–0.38 m, no size over life | 0.14–0.22 m, Flame's curve | 0.15–0.25 m, Smoke's curve | 0.02–0.045 m |
  | Angular speed | 70°/s | 90°/s | 40°/s | 0 |
  | Texture | `fire_swirl`, 4×4, Looping, 12 fps, start frame 0–15 at random | `fire_puff`, Play Once, 48 fps | `smoke_puff`, Play Once, 22 fps | `spark` |
  | Blending | Add | Add | Transparent, decreasing distance | Add |

- **`fireball_burst`** (new). It holds copies of the fireball's Trail, Sparks and Smoke, under `Root`, turned 90° about x so they fire along +z; the app turns +z away from your eyes.

  | | `Bloom` | `BurstSparks` | `BurstSmoke` |
  | --- | --- | --- | --- |
  | Birth rate | 600/s | 400/s | 150/s |
  | Lifetime | 0.45–0.65 s | 0.4–0.8 s | 0.9–1.3 s |
  | Start speed | 1.5–3 m/s | 3–6 m/s | 0.5–1.5 m/s |
  | Start size | 0.25–0.4 m, Flame's curve (×0.4 to ×2.2) | 0.02–0.045 m | 0.3–0.5 m |
  | Spread | 80° | 85° | 70° |
  | Texture | `fire_puff`, Play Once, 32 fps | `spark` | `smoke_puff`, Play Once, 15 fps |
  | Start Color | `FFA45C`: the gradient's near-white start comes out yellow-orange, so no white flash | white | white |

  - They're looping, continuous emitters: Auto Play and Loop on, no bursts.
  - The app switches `isEmitting` on for `BURST_EMIT_MS` (120 ms): about 72, 48 and 18 particles. Each switch-on spawns a fresh batch.
- **The Editor's previews** (its viewport runs PICO's runtime; screenshots not kept, the emulator's follow):
  - **The breath from the side:** a stream of textured puffs, yellow-white at the mouth, turning orange-red and billowing out to about 1.6 m, sparks falling out of it, faint smoke over its end.
  - **The fireball, standing still:** a spinning ball of swirling flame with flames and sparks round it.
  - **The bloom at its full rate:** fills the view with orange fire.

### Done: the packs
- **`creatures/rukul_fire.bundle`:** 3,658 bytes before, 1.70 MB now with its textures.
- **`minigame/fireball.bundle`:** 3.58 MB, scenes `fireball` and `fireball_burst`. It's in Git LFS through a new `.gitattributes` line, `app/src/main/assets/minigame/*.bundle`.
- **Commands,** run from the repo root with the Editor closed (F40). Both returned SUCCESS, with the usual `UNMANAGED_EDITOR_PACKAGE` warning.
  - `R="$PWD"; pico-cli editor pack --project "$R/editor-asset/src/main/res3d/SpatialPackContent" --scene-files "Sources/Scenes/rukul_fire.usda" --target-app-root "$R" --output-path "$R/app/src/main/assets/creatures/rukul_fire.bundle" --sidecar-dir "$R/editor-asset" --bundle-name rukul_fire --format json`
  - `R="$PWD"; pico-cli editor pack --project "$R/editor-asset/src/main/res3d/SpatialPackContent" --scene-files "Sources/Scenes/fireball.usda,Sources/Scenes/fireball_burst.usda" --target-app-root "$R" --output-path "$R/app/src/main/assets/minigame/fireball.bundle" --sidecar-dir "$R/editor-asset" --bundle-name fireball --format json`
- **Scene lists:** `editor-asset/rukul_fire.scenes.json` and `editor-asset/fireball.scenes.json`.
- **Editor-written files, put back:**
  - `ModelView`;
  - the `.spatialproject` version, which this Mac's Editor 6.1.7 had set to 6.1.7 over 6.1.9;
  - `a9_eye.jpg.picometa`, where it had filled in the image's size.

### Findings
- **F133. The Particle component offers far more than the 2026-10-30 layer used.**
  - **What it offers** (PICO's 6.1 docs and Editor 6.1.7's Inspector): a texture slot, flipbooks (Texture Animation), Facing Mode, Sort Order, ribbon trails, drag, angular speed, a camera fade, and bursts.
  - **Automation still sets none of it.** 6.1.7's script API covers entities, transforms, colours, lights and audio, and the MCP's tools have no particle or component calls. So particles are still set in the Editor's window.
- **F134. Pasting entities copied from another scene puts them at the scene's top level, beside `Root`.**
  - A scene loaded by name brings only its default prim, so they'd be lost. Drag each onto `Root` with a slow press, move and release; a quick drag only selects.
  - Until then, the MCP's `get_scene_info` (which lists `Root`'s children) shows none of them.
- **F135. Driving Editor 6.1.7's window on the Mac:**
  - It ignores background (accessibility) clicks, so it needs full-screen control.
  - Its Inspector scrolls a few pixels per wheel event, whatever the amount asked, so it takes many small scrolls.
  - Dropdown items need a slow press, as in F64.
  - A drag that starts on the bottom panel's tab bar tears that tab out into its own window.
  - The MCP's `get_viewport_screenshot` with `look_at` put the camera about 720 m up; the viewport's Camera Presets fields (position, rotation) work instead.
- **F136. This Mac's Spatial Editor is 6.1.7.** Opening the project rewrote `.spatialproject` from 6.1.9 to 6.1.7 (put back), and the saved scenes say "Spatial Editor V6.1.7". The runtime is unchanged (V6.1.0.0.rls.25).

### Not done in the Editor
- **No hot core emitter for the breath yet.** Near the mouth the Flame's first frames are small, so for about 30 cm the stream starts as a line of separate puffs (Editor preview). A `Core` emitter (a copy of `Flame`: shorter life, larger at birth) can fill that if it shows on the emulator.
- **Not set:** the fireball's optional `Streaks` (ribbon speed lines) and every emitter's Camera Fade.

### Done: the app
- **`ecs/MaterialSlots.kt` (new):** finding a loaded model's materials by name, taken out of `PropDisplays`, which now uses it for its screens and halos.
- **The baked blobs hide (`CreatureRenderer`):**
  - Once `rukul_fire` loads, the model's 7 `Rukul_fire_*` materials (`CreatureConfigCore.FIRE_MATERIAL_PREFIX`) are hidden in place, as `PropDisplays` hides a halo: additive, black, fully metallic and clear (`CreatureConfig.BAKED_FIRE_CLEAR`). What each had is kept, so it can be put back.
  - A slot swap was tried first and dropped: a material swapped out of its slot can't go back (F137).
  - Without the bundle, nothing is hidden and the baked flame burns alone, as before.
  - **DBG `creature_fire_baked on|off`:** draws the blobs again beside the layer, for comparing, or hides them. `dump_state`'s `creature` adds `fire=layer|none,baked=hidden|shown`.
  - **Events:** `creature_fire baked=hidden how=in_place materials of`, `baked=shown reason=dbg|no_layer restored`, `baked=kept reason`.
- **When the breath burns (`FireWindow`, `:core`):**
  - **`STREAM`, the story's:** `fireStartS` to `fireFadeS`, as before.
  - **`FLARE`, the mini-game's spit:** `fireStartS` to `fireFullS` + `CreatureConfigCore.FLARE_TAIL_S` (0.35 s), never past the stream's end. The fireball leaves at `fireFullS`, inside it.
  - **Readings:** `burn()` checks the window between its last two readings of the clip's time, so a reading that jumps right over the flare still lights it for one reading (F138).
  - `creature_fire state=on|off` adds `window=stream|flare`.
- **The flare's aim:**
  - `MinigameDirector` passes the player's eyes (Stage meters) through `RoomSession.directCreature` to `CreatureRenderer.direct(place, clip, target)`.
  - When the breath starts, the fire layer turns from his mouth toward that point (`CreatureStaging.aimToward`, then `fireTurn`), where the fireball flies, not along the story's breath aim, 24° down.
  - The story's breath turns it back along `breath.aim`.
- **The fireball (`BallistaRenderer`):**
  - **Loading:** `preload()` also loads `minigame/fireball.bundle`, with `FIREBALL_POOL` (2) copies of `fireball` (one scene load each, under the ballista's holder) and one `fireball_burst` (under the room's root). All start with `isEmitting` off, since their emitters Auto Play.
  - **A new fireball:**
    - It takes a free copy, stood at its mouth and turned so +z runs along `to − from` (`Flight.upright`), with its flight sound on a voice entity on the copy.
    - The copy follows `ball.at(t)` every frame. It starts emitting the frame after it's placed, so no particles streak from where it last stood.
  - **When it ends:** the copy stops emitting and lingers `FIREBALL_LINGER_MS` (1.2 s) while its world-space trail burns out. A fireball with no free copy falls back to the spheres (`state=pool_empty`).
  - **The burst:**
    - On `BallistaEvent.Burst`, the burst scene stands where the ball ended, turned so its cone's +z points from the eye through it (`BallistaStaging.burstTurn`). It emits for `BURST_EMIT_MS` (120 ms).
    - It hangs under the room's root, so the ballista fading out after a fifth fireball doesn't cut it. The burst sound plays there too.
  - **A pause:** `setPaused` switches the copies in flight off and back on, and stops the burst (D-23).
  - **Fallback:** without the bundle, the two spheres stay (`state=missing reason`).
  - **Events:** `minigame_fireball_fx state=loaded copies particles burst_particles ms`, `on id particles`, `off id`, `burst id at particles`, `pause|resume in_flight`, `pool_empty id`, `missing reason`.
  - **`dump_state`'s `minigame`:** adds `fx=particles|spheres`.
- **Config:** `BallistaConfig.FIREBALL_BUNDLE`, `FIREBALL_SCENE`, `FIREBALL_BURST_SCENE`, `FIREBALL_POOL`, `FIREBALL_LINGER_MS`, `BURST_EMIT_MS`; `CreatureConfig.BAKED_FIRE_CLEAR`; `CreatureConfigCore.FLARE_TAIL_S`, `FIRE_MATERIAL_PREFIX`, `FIRE_MATERIALS`.

### Checks
- **Tests:** `:core:test` 405 and `testDebugUnitTest` 14 pass.
  - **`FireWindowTest` (6, new):**
    - the stream's window;
    - the flare's window, with the fireball leaving inside it;
    - a reading that jumps over the flare still lights it;
    - the flare never outlasts the stream;
    - the flare's aim points from his mouth at the target, at four yaws;
    - a target straight ahead aims along his facing.
  - **`BallistaStagingTest`:** the burst's +z runs from the eye through the burst point.
  - **`CreatureFilesTest`:** the GLB still has the 7 `Rukul_fire_*` materials the app hides.
  - **`BallistaFilesTest`:** `minigame/fireball.bundle` is the bundle, not an LFS pointer, and its scene list holds `fireball` and `fireball_burst`, each with emitters under `Root`.
- **Build and lint:** `:app:assembleDebug` builds. `:app:lintDebug` shows the same 39 older warnings, none in the changed files.
- **Packaging:** `tools/ci/check_apk.py` checked 207 assets: none compressed, no LFS pointers. `pico-cli app bundle verify`: "Verified 5 uncompressed AssetBundle entries".
- **On the emulator, before** (the APK from before this change, `docs/evidence/rukul-fire/`; its window behind others, so about a frame a second, F98):
  - **The story breath** (DBG `creature breath`): the baked blobs reach your eyes as a flat, pale yellow wash across the left of the view, and the old Editor layer adds a few white specks (`02_before_breath.jpg`).
  - **The mini-game** (DBG to s3, `minigame start`, `minigame_rukul attack`): a small pale blob at his mouth, then the two spheres, a yellow core in a pink shell, growing flat to fill the view. Their burst shows nothing (`03_before_fireball.jpg`).
- **On the emulator, after:**
  - **The baked blobs:** `creature_fire baked=hidden how=in_place materials=7 swapped=0 of=7`. DBG `creature_fire_baked on` gave `baked=shown reason=dbg restored=7`, and `off` hid all 7 again.
  - **The story breath:** `creature_fire state=on window=stream`. The one frame inside the 1.5 s fire shows only the layer's sparks round his head, now textured. No frame caught the flame or the smoke (`04_after_breath.jpg`; see "Not checked yet").
  - **The fireball:**
    - `minigame_fireball_fx state=loaded copies=2`, then `state=on id=1 particles=4`, `burst id=1 at=-0.000,1.681,0.991 particles=3` (0.76 m in front of the eyes), `off`.
    - It flies as a ball of swirling flame filaments with flames and sparks round it, growing as it comes (`05_after_fireball.jpg`).
    - With the game's clock slowed and the particles in real time (F98), its trail spreads round him on the emulator; on the headset the two agree.
    - The burst's 120 ms fell between frames.
  - **The flare:** after the fix (F138), `creature_fire state=on window=flare` came before `minigame_fireball id=1 state=out`. Before the fix it never lit there.
  - **A pause mid-flight:** `minigame_fireball_fx state=pause in_flight=1` with the flight sound paused, then `resume in_flight=1`, and the ball flew on to its burst (`06_after_fireball_paused.jpg`).
  - **Stability:** no crash or ANR over four runs.

### Findings, continued
- **F137. A glTF material swapped out of its slot is released: putting it back fails.**
  - **What happened:** `ModelComponent.materials[i] = clear` hid the baked fire. But `materials[i] = original` afterwards left the clear material in place (the emulator, 2026-11-24).
  - **Why:** the original's handle goes when it leaves the slot, as an entity's do when it's destroyed (F109).
  - **The fix:** hide a material in place (blending, colours, metallic, opacity) when it has to come back.
- **F138. With the emulator's window behind others, a clip's reported time moves about a second per drawn frame (F98).**
  - **The effect:** the flare's 0.57 s window fell between two readings and never lit, while the story's 1.55 s stream was caught once.
  - **The fix:** `FireWindow` now checks the interval between readings. That also covers a frame hitch on a headset.
- **F139. At a frame a second, the emulator shows almost nothing of short-lived particles.**
  - **The cause:** the breath's flame puffs live 0.45–0.65 s and the burst emits for 0.12 s, all in real time, so they're born and gone between frames.
  - **What it caught:** the fireball, because the game's clock slows with the frames and kept it in view for many of them.
  - **What's needed:** judging the breath and the burst needs the emulator's window in front, or the headset.

### Not checked yet
- **The breath's look,** in the story and in the mini-game's flare: the flame and smoke streaming from his mouth (F139). The Editor's preview shows them (above).
- **The burst's bloom** round your eyes, its sparks and smoke.
- **Whether the breath needs the `Core` emitter or Camera Fade** (above, "Not done in the Editor").
- **On the headset:** all of it.

### Human checklist
- [ ] **Emulator, with its window in front (F98), or the headset.** Send DBG `room_mesh off` first (F132).
  - In Rukul's Wrath, pick `s1-c` (or DBG `creature breath`) and watch his breath stream at you.
  - At s3, play the ballista and let a fireball reach you: the flare at his mouth, the swirling ball and its trail, then the bloom.
- [ ] **Compare with the old blobs:** DBG `creature_fire_baked on` draws them beside the new layer.
- [ ] **Decide on the Editor extras:** a hot `Core` for the breath, Camera Fade, the fireball's `Streaks`, a use for `glow.png`. The Editor side is a short follow-up.
- [ ] **Commit** when you're happy. Nothing is committed.

## Rukul's Wrath: a new intro and a prelude (branch `sergio/feature/ballista-minigame`, 2026-11-25)

### Human request
- "I want you to help me extend the length of my current story", with their diagram of the new order:
  > Intro (new) → Mini Game 1 → Scenario 1 Prelude → Scenario 1 → 2 → 3 → Mini Game 2 → Outro
  - The diagram's note on the prelude: "Modify so we're not repeating whats said in the intro".
- **Their draft of the new intro:** a royal guard on rounds at Highcrest sees the scout party arrive and meets them at the gates. Their warning is that Rukul is back with a goblin army. The guard sounds the alarm and the castle must get ready for a siege. After it comes the first mini-game, then the prelude, which is the original intro.
- **Their decisions:**
  - **Mini Game 1** is the Gatehouse Lockdown game they're prototyping in the "Gate Mini Game" session, built later. Until it's in the app, the intro goes straight on to the prelude.
  - **When it's built, a loss ends the story like a losing pick:** the companion can rescue you once, otherwise the story ends at the gate.
  - **Mini Game 2** is the ballista, still Scene 3's decision.
  - **The current intro video** moves to the prelude.

### Done
- **The texts** (in both copies, through the content editor's save API):
  - **The intro,** the human's draft with its typos fixed and Rukul as "it", as in the rest of the story:
    > You're a royal guard making your rounds at Highcrest Castle when you notice the scout party arriving in the distance. You meet them at the castle gates, but they come with a warning: Rukul is back, and it has an army of goblins at its side! You sound the alarm. Highcrest must get ready for a siege!
  - **The prelude,** the old intro without what the new one now says (the guard on the walls, the alarm):
    > From the walls, you watch the sunset turn the sky blood red. Out of it comes Rukul, the crimson dragon of legend, flying straight for Highcrest, while below, the goblin army pours out of the forest, beating drums and waving ragged banners. The siege has begun, and the kingdom is counting on you.
  - **The shot briefs:** the intro's new one ("scouts on horseback gallop up to the castle gates at dusk, where a royal guard runs out to meet them") and the prelude's (the old intro's, which matches the clip it took over).
  - **Also:** `swingDuring` gains `prelude`, and the draft note records which parts are whose.
- **Content model (`:core`):**
  - an optional `Story.prelude` (`Prelude(text, video)`);
  - `ContentValidator`: the text and the brief not blank, the brief at most `PRELUDE_VIDEO` (170), and the `prelude` swing moment only in a story with a prelude;
  - `ClipIds.PRELUDE`, listed after the intro.
- **Run flow:**
  - **The phase:** `RunPhase.Prelude` and `BeatKind.PRELUDE` (clip `<story>/prelude`, looped).
  - **The step out of the intro:** `RunEngine.afterIntro` goes to the prelude when `RunScript.prelude` says the story has one, else to scene 1 as before.
  - **Like the intro:** Continue after `INTRO_MIN_MS`, never saved, so Resume still starts at a scene.
  - **The mappers:** `RunUi` shows the prelude's text, `NarrationBeats` plays track `prelude`, `SwingMoments` gives moment `prelude`, and `Autoplay` presses Continue there.
  - **The lobby:** the story card shows the prelude's thumbnail while the intro has only a `PH_` still (`TheaterViewModel.cardThumbnail`).
- **Content editor:**
  - `content_io` places `prelude` after `setting`, and `validate.py` mirrors the rules.
  - `kotlin_facts` reads `PRELUDE` and `PRELUDE_VIDEO` and sends the page the intro's, prelude's and epilogue's names.
  - The shot list gains a `prelude` row, framed and timed like the intro (`PRELUDE` in `CAMERAS` and `BEAT_TIMING`).
  - **Stories tab:** a Prelude card (add, edit, remove; removing also drops its swing moment). The swing ticks and the 3D preview's note name each moment.
- **Media:**
  - The old intro clip moved to `video/fantasy-castle-defense/prelude.{mp4,jpg}`, in Git LFS.
  - The new intro is pending: a labeled `PH_intro.jpg`, plus its line in `pending-clips.txt`.
  - `voice/fantasy-castle-defense/intro.mp3`, which read the old intro, is gone. The intro and the prelude are silent until recorded; the old track is in git history.
- **The gate slot:** nothing plays there yet. The rules for when Gatehouse Lockdown is built are in CLAUDE.md: between the intro and the prelude; a win goes on; a loss works like a losing pick.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 428 pass (`:core` 414, 9 of them new: `PreludeTest`'s 7 and two validator tests; `:app` 14). Lint: 0 errors, the same 39 warnings | — |
| Editor | 232 unit tests pass (3 new, plus the moment lists updated). `serve.py --check` passes. The Stories tab shows the new intro, the Prelude card and a Prelude swing tick, and its preview reads "they swing during Intro, Prelude, Scene 1, …" | — |
| Clips | `tools/clips.py check --story fantasy-castle-defense` passes: 12 clips, 11 final and the intro's still; 10 of 12 beats voiced. `check_apk.py`: no compressed bundle and no LFS pointer | — |
| Emulator | **The intro:** its new text over the placeholder still, with Continue. **The prelude:** the old intro's video, the prelude's text under "Introduction · Normal", and the bell towers swinging on. The log runs INTRO → PRELUDE → PRESENT, with `clip_cued beat=PRELUDE clip=fantasy-castle-defense/prelude` and `narration_missing track=intro` and `track=prelude`. `autoplay safe` played on to WON, Scene 3 picked by the ballista's result, with no crash. The room was refused this time (`room_open_result result=not_allowed`, while another app shared the emulator), so the props stood around the window | 01_intro.png, 02_prelude.png, 03_emulator_log.txt |

### Findings
- **F140. A labeled `PH_` still on this Mac needs Blender.** `tools/gen_placeholder_stills.ps1` needs Windows' PowerShell, and Homebrew's ffmpeg here has no `drawtext`. So `PH_intro.jpg` was rendered by a short background-Blender script: Workbench, flat white text on the genre accent at 60%, with the "PH" tag and the beat line, 640×360, JPEG quality 85.
- **F141. The editor's page keeps the content it loaded.** After a save through its API, a hash change in the browser doesn't reload it. Reload the page, or a Save from it is refused as stale (its fingerprint check).

### Deviations
- **PRD:**
  - FR-06's phase table and FR-15's beat table gain PRELUDE;
  - D-04's clip count per story: Rukul's Wrath has 12;
  - §6.2's schema gains `prelude`;
  - §6.5's inventory gains the prelude row.
- **How the content was written:** through the editor's save API rather than its page, since the page can't edit the draft note. Same validation, normalization and two-copy write.

### Not checked yet
- Resume on the emulator: `PreludeTest` pins that the prelude is never saved, so Resume starts at a scene.
- The Prelude card's add and remove buttons in the page: the content went in through the API.
- The room this run (refused, as above).

### Human checklist
- [ ] Read the new intro and the prelude: they're in the Stories tab, and in Done above.
- [x] Supply the new intro's clip (the scouts arriving at the gates) through the Clips tab; it replaces `PH_intro.jpg`.
- [ ] Record narration for the intro and the prelude (Clips tab).
- [ ] When Gatehouse Lockdown is built, write its loss outcome and clip brief; its rules are above and in CLAUDE.md.

## Gatehouse Lockdown, phase 1: a playable gate in the room (branch `sergio/feature/rukul-story-extension`, 2026-11-25)

### Human request
- "Now lets start adding the mini game": Rukul's Wrath's Mini Game 1, Gatehouse Lockdown, from their prototype (claude.ai/artifact/5Y9m2URRWXxAAjjUj6Ggkd, the "Gate Mini Game" session) and their model `castle_gate_interactive.blend`.
- **The game:** bar the gate in six steps, in order, with the part to use next glowing:
  1. wind the windlass until both leaves close;
  2. slide the top bolt;
  3. lock the upper padlock with the key whose bow shows its symbol (the Moon), from a tray of four;
  4. crank the drawbar across;
  5. lock the lower padlock (the Star);
  6. drop both floor bolts.
- **Their decisions:**
  - a countdown of about 90 s before the goblin army reaches the gate, its drums growing louder; a wrong key costs 5 s; time out and the gate falls;
  - pinch and hold turns the windlass and the crank at a steady speed (gaze and pinch only);
  - when the game can't run (Reduce Motion, or no Full Space room), the story will skip to the prelude (phase 2);
  - **phase 1** is a playable gate in the room, started by a debug command; wiring it into the story is phase 2.

### Done
- **The asset (`tools/blender/build_gate.py`, Blender 5.2 in the background):** it reads `design/source/fantasy-castle-defense/castle_gate.blend` (their model, copied in) and writes `minigame/gate.glb`, `windlass.glb`, `gate_keys.glb` and `gate.json`, plus `docs/evidence/gate/01_build.jpg`.
  - **Triangles:** 159,126 down to 68,385 (gate 45,562, windlass 18,599, keys 4,224). The Tripo meshes are decimated (collapse): the arch and jambs to 0.3, the windlass to 0.2–0.3, the planks and handles to 0.6, the leaves' frames to 0.5 (F145). The code-built lock parts keep every face.
  - **Textures:** the 46 Tripo textures go into two 2048² atlases without a bake (F146), 96% and 99% full. The code-built parts keep their two 512² tiled textures. That's about 48 MB of GPU memory with mipmaps, against about 175 MB. The models are 3.2, 1.6 and 0.26 MB.
  - **The rest:** every node keeps its name, pivot and parent, at scale 1 in meters: the gate 3 m wide and 2.76 m tall, the windlass 1.6 m long, a key 0.155 m in the tray.
  - **`gate.json`:** the nodes the app moves; the prototype's travels and angles in meters; the keyholes; each part's beacon spot and gesture box; and what the models cover on the floor.
- **The rules (`:core`, `minigame/gate/`):**
  - **`GateGame`,** a pure step function like the ballista's:
    - the six steps in order; `Hold` turns the windlass (0.5 turns/s, 2 turns) or the crank (0.6 turns/s, 2 turns) with a ratchet click every 1/12 turn;
    - `Pinch` slides the top bolt, closes a padlock's hasp (then the tray opens) or drops a floor bolt; `PickKey` locks with the right key, or costs 5 s and shakes;
    - the 90 s countdown; every event at its own moment within a frame (a motion ending, a spin filling, the time running out), so a bolt dropping a hair before the time still wins;
    - after the result only the clock runs (the breach, the end's hold).
  - **`GatePoses`:** every node's offset from its rest at any moment: the prototype's START and its tweens; the tray (keys rising, bobbing, a wrong one shaking); the right key's flight (in bow out, a quarter turn, the latch, out and fading); the breach.
  - **Also:** `GateStaging` (where the gate, the windlass, the tray and the drums stand) and `GateCodec` (`gate.json`), with the figures in `GateConfigCore`.
- **The app:**
  - **`GateRenderer`:**
    - loads the three models off the main thread and stands them under one holder in the room, fading in and out;
    - copies the pose onto the nodes every frame;
    - shows the keys in the tray, and puts the reticle's ember ring (no depth test) over the part to use next, pulsing at 0.5 Hz;
    - makes each part and key a gesture target;
    - plays the sounds where they happen.
  - **`GateDirector`:** the lifecycle is `MinigameMachine`'s, as the ballista's is. Its events are renamed `gate_*`, its moment is CHOOSE while a start is asked for, and Reduce Motion or no room blocks it. It:
    - minimizes the window, reads the head pose and stands the gate;
    - steps the game every frame and holds the end for 2.5 s;
    - fades the gate and brings the window back.
  - **`GateHud`,** a panel low on the player's right: the countdown (red from 15 s), the six steps as a ledger, the active step's hint with a meter for the spins, a notice (a wrong key's cost, a part not yet), the end's word, and Pause and Exit story.
  - **Gestures,** through the room's detectors:
    - a press holds the windlass or the crank, and its release lets go;
    - a press pinches any other part or picks a key;
    - a tap does the same unless a press came first.
  - **Sounds:** the `gate_*` placeholders (`gen_placeholder_sfx.py`): the ticks at the windlass and the crank; clicks, clunks, latches, the thud and the chime at the gate; the buzz at the tray; and the drums, a loop that comes from 12 m to 3.5 m behind the gate as the time runs out.
- **DBG:** `gate start|stop|win|lose`; `gate_input wind:hold|wind:release|wind:<turns>|crank:…|top|pad_u|pad_l|floor_l|floor_r|key:<symbol>`. `dump_state` adds `gate=` and `gate_model=`.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 460 pass (`:core` 446, 32 of them new: `GateGameTest` 18, `GatePosesTest` 8, `GateFilesTest` 6; `:app` 14). `ObjectSoundPlanTest` lists the gate's sounds. Lint: 0 errors, the same 39 warnings | — |
| Asset | The contact sheet: the source on top; the built gate, lock and windlass in the middle; the start pose (leaves open toward the player) and the four keys at the bottom | 01_build.jpg |
| Packaging and editor | `check_apk.py`: the new `.glb` and `.wav` files stored, no LFS pointer. `gen_placeholder_sfx.py --self-test` passes. The content editor's `--check` passes, and its unit tests pass | — |
| Emulator: start | `gate start` with Rukul's Wrath's room open: `gate_offer reason=loading`, `gate_loaded`, then the window minimizes and `gate_place` stands the gate 2.8 m ahead toward where the window stood, between the bell towers. The windlass is to the left, and the leaves start open toward the player. 02, 03 and 06 come from the first run, before the HUD moved in from the right edge | 02_start.jpg |
| Emulator: steps | Played through `gate_input`. The leaves shut and the ring moves to the top bolt. The tray opens around the padlock: two keys each side, the lock between them (F144). A wrong key shakes and the HUD says "Wrong key! The goblins gain 5 seconds." The upper padlock locks, and the ring moves to the crank | 03_wound.jpg, 04_tray.jpg, 05_wrong_key.jpg, 06_upper_locked.jpg |
| Emulator: win | At full speed (59 fps), recorded: barred at 29.6 s with 55.4 s left and one wrong key, then the 2.5 s hold. The gate fades, `gate_window action=restore ok=true`, the theater window comes back, and `gate_result result=win`. Every sound played at its place (the log counts them) | 07_barred.jpg, 09_emulator_win_log.txt, 11_play.mp4 |
| Emulator: loss | 15 wrong keys ran the countdown out (`gate_over result=lose left_s=0.00 wrong=15`). The leaves burst open, the HUD reads 0:00 in red with "The gate fell. The goblins are through.", and the window comes back with `gate_result result=lose` | 08_fallen.jpg, 10_emulator_loss_log.txt |
| Emulator: pause, stop, Reduce Motion | With the final APK: DBG `pause` froze the game (`t=8.40` and `left=76.60` in two dumps 4 s apart) and `resume` let it go on. `gate stop` ended it without a result (`gate_end result=none reason=user`) and brought the window back. With `reduce_motion on`, `gate start` was refused (`gate_offer offered=false reason=reduce_motion`). The wrong-key notice still reads "Wrong key! The goblins gain 5 seconds." (now a plurals resource) | — |

### Findings
- **F142. The room needs the emulator to itself.** GlobeHop, left open on the shared emulator, held its Full Space, and the room was refused (`room_open_result result=not_allowed`, as in the prelude's run). `pico-cli app stop com.uaybalam.globehop` freed it.
- **F143. The emulator's background frame rate slows the game tenfold.** With its window behind others (F98) it gave about 1 frame a second. Each frame counts at most `MAX_FRAME_S` (0.1 s), so the game ran at a tenth of real time (`gate_frames fps_real=1.01 game_per_real=0.10`), and the models took 31–37 s to load. In front, it ran at 59 fps, and they loaded in 1.5 s. `gate_frames` gives both figures now.
- **F144. The prototype's tray hid the lock.** Four keys in a row in front of the eyes put a bow over the padlock's symbol from the player's eye. The tray now stands on the line from the eyes to the keyhole, at the lock's height, with a gap between the middle keys (`GateStaging.trayCenter`, `traySlot`; `GatePosesTest` checks both locks).
- **F145. Tripo's riveted bands tear when decimated hard.** At a ratio of 0.25 the leaves' frames turned their iron bands' edges to spikes. At 0.5 they hold.
- **F146. An atlas without a bake.** Tripo gives each part one texture with its UVs in 0..1. So each texture shrinks into a power-of-two tile aligned to its size, and its UVs move into the tile. Mipmaps don't mix two tiles until a tile is one texel, and the colours stay exact. The code-built parts' textures tile (UVs up to ±22), so they keep their own materials.

### Deviations
- **From the plan:** the windlass's atlas is 2048², not 1024², since at 1024 its parts would lose half their resolution again. The windlass stands 1.95 m left and 1.3 m in front of the gate, clear of the left leaf's swing and the jamb (`GateFilesTest`).
- **From the prototype:** no camera moves (the player stays put); the beacons sit in the room, not over a screen; holding replaces dragging; the tray is placed as in F144.
- **Sounds:** eight more positional sounds, placeholders until final ones arrive (`PH_gate_*.wav`).

### Not checked yet
- **Gaze and pinch on the emulator:** its input can't be driven from here, so every step went through `gate_input`.
- **The player bringing the window back by hand mid-game:** `MinigameMachine`'s tests cover it (the run pauses, USER).
- **The story's own flow:** Rukul roams during the game, and the intro waits under the minimized window. Phase 2 gives the game the run's gate slot.
- **The headset:** the gate's size and distance, the drums' rise, the HUD's place.

### Human checklist
- [ ] Play it with gaze and pinch on the emulator or the headset. Begin Rukul's Wrath, then send `gate start` (CLAUDE.md, DBG). Hold the windlass and the crank; pinch the bolt, the padlocks, the keys and the floor bolts.
- [ ] Judge the gate's distance (2.8 m), the windlass's place (left), the tray and the HUD (low right), and the turning speeds.
- [ ] Judge the 90 s countdown: a clean game took 30 s here.
- [ ] Listen to the placeholder sounds and the drums closing in, and supply the final `gate_*` sounds when ready.
- [ ] For phase 2, decide whether Rukul hides while the gate is played (he hasn't arrived yet in the story), and write the gate's loss outcome and clip brief.

## Gatehouse Lockdown, phase 2: the gate's slot in the story (branch `sergio/feature/rukul-story-extension`, 2026-11-25)

### Human request
- "Lets move on to the next phase": the gate takes its place in Rukul's Wrath.
- **Their earlier decisions** (the story extension and phase 1):
  - the gate plays between the intro and the prelude, and a win goes on to the prelude;
  - a loss works like a losing pick: the companion's one rescue (then the prelude), otherwise the story ends at the gate;
  - when it can't run (Reduce Motion, no Full Space room), the story skips to the prelude.
- **Their answers today:**
  - a "Bar the gate" button on the console starts it, like the ballista's;
  - Rukul appears from the prelude on, since he hasn't arrived yet at the gate;
  - Claude drafts the loss text and the clip brief, and they review them.

### Done
- **Content (`:core`):**
  - **The gate block:** an optional story-level `"gate": {"kind": "GATE", "offer", "outcome", "video"}` after `setting` (`StoryGate`).
    - `offer` is the console's text while the gate waits;
    - `outcome` is the text when it falls (DANGER, then the results);
    - `video` is the brief of the loss clip `<story>/gate` (`ClipIds.GATE`, listed after the intro).
  - **`ContentValidator`:** the kind is GATE (`MinigameKind.GATE`), the texts aren't blank, and the limits are `GATE_OFFER` 300, `GATE_OUTCOME` 260 and `GATE_VIDEO` 170. The GATE is never a scene's mini-game.
  - **`creature.arrives`** (default `intro`): the moment a story's creature first shows, which must be the intro, the prelude (in a story with one) or a scene id. `CreatureMoments` gives none before it.
- **The run:**
  - **`RunPhase.Gate`** comes after the intro when the story has a gate (`RunScript.gate`). It has no clip of its own (the intro's keeps looping), no deadline and no Continue, and it's never saved.
  - **`RunAction.GateEnded(WIN | LOSE | SKIPPED)`** counts only in GATE and not while paused (logged `gate_ended`). WIN and SKIPPED go on to the prelude, or scene 1. LOSE enters `Danger(null, "gate")` straight away: there's no card to flip.
  - **The losing chain is reused as it is:** `Danger`, `Rescue` and `Lost` take `scene: Int?`, null meaning the gate. So the gate's loss has DANGER's 3.5 s, GUARD and GAMBLE with their charges and the fail line, the LOSS beat and `run_lost`. A rescue's Continue goes on to the prelude.
  - **Resume:** a GAMBLE roll at the gate is one more random draw before scene 1, so `SnapshotPolicy` allows `MAX_GATE_DRAWS` (1) more in a story with a gate. Without it, scene 1's save would be refused on Resume.
  - **The mappers:**
    - `RunUi` shows the offer and the console's gate row (`MinigameUi` gains its kind), and the outcome in DANGER and in the results, with no losing-card note;
    - `NarrationBeats` plays track `gate` on a loss, once it's recorded; the offer has no voice;
    - `SwingMoments` keeps the intro's moment, so the alarm bells ring on while you bar the gate;
    - `Autoplay` gives the gate's win (safe) or loss (losing) a second after it's offered, without playing it.
- **The app:**
  - **`GateDirector`** is made per run for a story with a gate (`TheaterViewModel.gateFor`). It offers the game while the run waits in GATE, and its result goes to the run as `GateEnded`. "Bar the gate" (`TheaterEvent.StartMinigame` during GATE) starts it.
  - **`StoryDirector`** has a slot of its own for the gate (`setGate`). It holds the clip while the window is hidden, feeds the console's row and holds the narration. It never directs the creature: the ballista's slot would have laid Rukul down after a gate win.
  - **Skips (`GateBlock`):**
    - Reduce Motion, no room (the props around the window), models that failed to load (`GateRenderer.failed`) or a refused minimize skip at once (`gate_skipped reason=`);
    - the room still opening, or the models still loading, show "Readying the gate…" with the button off, for up to `READY_WAIT_MS` (60 s), then skip (`reason=timeout`);
    - a settings change refreshes it.
  - **The console's row** (`StoryConsole.MinigameRow`) reads by kind: "Bar the gate"; "Six steps, in order, before the drums reach the gate. The window waits while you're there."; "Readying the gate…"; "You're at the gate. The window waits until it's barred, or broken."; "The drums fall silent."
  - **DBG:** `gate start` now presses "Bar the gate", so it works only while the run waits at the gate. `gate win|lose|stop` and `gate_input` work as before.
- **Content editor:**
  - `content_io` places `gate` after `setting` and `arrives` after the creature's `model`; `validate.py` mirrors the rules; `kotlin_facts` reads the limits and the kind.
  - The shot list gains a `gate` row after the intro, framed and timed like a DANGER beat (plays once, 4–10 s).
  - **Stories tab:** a Gate card after Setting (add, edit, remove), like the Prelude card. `creature.arrives` has no form, like the rest of the creature block.
- **Rukul's Wrath** (both copies, through the editor's save API):
  - **`creature.arrives`:** `prelude`.
  - **The gate block,** Claude's draft, recorded in the draft note:
    - **The offer:**
      > The scouts' warning rings in your ears as you race to the gatehouse. The great gate still stands wide open, and the goblins' drums already echo from the forest. Wind it shut, bolt it, lock it and bar it, before the army reaches the walls!
    - **The outcome:**
      > The drums thunder closer while the gate still hangs open. Before the last bolt drops, goblins pour through the arch and swarm the courtyard, howling. Highcrest's first defense is broken before the siege has even begun.
    - **The brief:** "goblins shove the half-barred castle gate open at dusk and pour into the torchlit courtyard".
- **Media:**
  - a labeled `PH_gate.jpg` (Blender, F140) stands in until the loss clip arrives;
  - `pending-clips.txt` lists `fantasy-castle-defense/gate`;
  - the shot list has 77 rows, 13 of them Rukul's Wrath's.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 480 pass (`:core` 466, 20 of them new: `GateRunTest` 12, `GateContentTest` 6, one each in `CreatureTest` and `SnapshotPolicyTest`; `:app` 14). Lint: 0 errors, the same 39 warnings | — |
| Editor | 236 unit tests pass (4 new). `serve.py --check` passes. The Stories tab shows the Gate card between Setting and Prelude, with the draft texts and their counters (238/300, 218/260). The Clips tab lists the gate's tile: a placeholder still, DANGER, plays once, 4–10 s | — |
| Clips and packaging | `tools/clips.py check --story fantasy-castle-defense` passes: 13 clips, 11 final, and the intro and the gate on stills. `check_apk.py`: no compressed bundle, no LFS pointer | — |
| Emulator: the way in | Rook. The intro has no Rukul. After Continue, `run_phase from=INTRO to=GATE` and `creature=none`. While the models loaded the button waited (`gate_offer offered=false reason=loading`), then the console showed the offer and "Bar the gate" | 12_gate_offer.jpg |
| Emulator: a win | `gate start` minimized the window and stood the gate. The six steps were played through `gate_input`, with the emulator at 1 fps (F143). On `gate_over result=win` and the hold, the window came back: `gate_ended outcome=win`, then `run_phase from=GATE to=PRELUDE`. The prelude's clip and text played, and Rukul faded in and roamed (`creature_moment from=none to=roam`) | 13_win_prelude.jpg, 22_emulator_runs_log.txt |
| Emulator: losses | **Rook:** DANGER with the gate's outcome over its placeholder still (`clip_cued beat=DANGER clip=fantasy-castle-defense/gate`). Then `rescue kind=GUARD result=saved`, and RESCUE with 0 saves left; Continue went on to the prelude and Rukul. **Aldric:** DANGER, then LOST ("Your story ends here", the outcome, the results' buttons); REVEAL unspent. **Mara, seed 4:** `rescue kind=GAMBLE result=failed`, with LOST's fail line. **Mara, seed 1:** `result=saved`, then the prelude | 14_rook_loss_danger.jpg, 15_rook_rescue.jpg, 16_aldric_lost_results.jpg, 17_mara_gamble_failed.jpg |
| Emulator: Resume | After Mara's saved roll, scene 1's save read `"chargesLeft":0` and `"rngDraws":1`. After DBG `kill_now` and a relaunch, `restore` brought it back (`snapshot_restored scene=0`, `run_phase from=IDLE to=PRESENT`), with Rukul roaming at once | 22_emulator_runs_log.txt |
| Emulator: skips | With `reduce_motion on`: `gate_skipped reason=reduce_motion`, then GATE → PRELUDE in the same millisecond, Rukul perched still. With the room refused (`room_fail not_allowed`; the props around the window): `gate_skipped reason=no_room`, then the prelude | 18_skip_reduce_motion.jpg, 19_skip_no_room.jpg |
| Emulator: the whole opening, recorded | The intro, the offer, the window hiding and the gate in the room with its HUD, then (DBG `gate win`) the window back with the prelude and Rukul flying | 20_opening.mp4, 21_opening_sheet.jpg |
| Emulator: autoplay | `autoplay safe` from the intro: GATE, `gate_ended outcome=win` a second later, the offer withdrawn (`gate_state from=offered to=idle reason=left_scene`), then the prelude, three scenes (Rukul falling on `s3-a`) and WON in 34 s. No crash or ANR all session | 22_emulator_runs_log.txt |
| Memory | TOTAL PSS 359,009 KB on the results after that run: the room, Rukul and the gate's models loaded (debug build) | — |

### Deviations
- **PRD:**
  - FR-06's phase table gains GATE;
  - FR-15's beats: a gate loss plays DANGER and LOSS on the clip `<story>/gate`;
  - D-04's clip count per story: Rukul's Wrath has 13;
  - §6.2's schema gains `gate` and `creature.arrives`;
  - §6.5's inventory gains the gate row.
- **Phase 1's start-anywhere DBG `gate start` is gone:** the gate plays only where the run waits for it.
- **How the content was written:** through the editor's save API, as for the prelude, since the page can't edit the draft note.

### Not checked yet
- **Gaze and pinch on the emulator:** its input can't be driven from here, so every step and the button went through DBG.
- **The wait's timeout:** the 60 s skip (`reason=timeout`) and a refused minimize weren't triggered; the room opened and the models loaded each time.
- **The player bringing the window back by hand mid-game:** `MinigameMachine`'s tests cover it (the run pauses, USER), not tried in the story.
- **The headset.**

### Human checklist
- [ ] Play the opening with gaze and pinch (the emulator's window in front, or the headset): begin Rukul's Wrath, press "Bar the gate" after the intro, bar it, and the prelude follows with Rukul.
- [ ] Let the time run out with each companion: Rook is rescued, Aldric's story ends at the gate, and Mara rolls.
- [ ] Review Claude's draft texts in the content editor's Gate card (Stories tab: the offer, the outcome and the clip brief). Reload the page first (F141).
- [x] Supply the gate's loss clip (goblins pouring through the half-barred gate) through the Clips tab. It replaces `PH_gate.jpg`. Optionally record a `gate` voice track for the loss.
- [ ] Phase 3: tune the gate on the headset (its distance, the countdown, the turning speeds).

## Gatehouse Lockdown, phase 3: live tuning (branch `sergio/feature/rukul-story-extension`, 2026-11-25)

### Human request
- Phase 3 tunes the gate on the headset, starting from the human's playtest. Asked how to start it, they chose "Add live tuning": a debug command that changes the gate's figures without a rebuild, so a headset session can try values.

### Done
- **`GateTuning` (`:core`, `minigame/gate/GateTuning.kt`):** 20 knobs, each GateConfigCore's figure by default.
  - **The countdown:** `time`, `penalty` (a wrong key's cost) and `hurry` (when the countdown turns red).
  - **Turning:** `wind_turns`, `crank_turns`, `wind_speed` and `crank_speed`.
  - **Where things stand:** `ahead` (the gate's distance), `windlass_x`, `windlass_z`, `tray_ahead`, `hud_x`, `hud_y`, `hud_z` and `hud_scale`.
  - **The gesture boxes:** `target_grow`, `target_min` and `key_target_min`.
  - **The drums:** `drums_far` and `drums_near`.
- **`GateTunings.parse`:**
  - `key=value[,key=value…]` sets knobs all or nothing; `reset` brings back the config; `show` changes nothing.
  - Each knob's range is in `GateConfigCore.TUNE_RANGES`. `ahead` starts at 2.1 m, where the open leaves still clear the player by 0.6 m; `GateFilesTest` checks the nearest too.
- **The game's rules:** `GateRules` (the countdown, a wrong key's cost, the turns and speeds) travel in `GateState.rules`, so a game keeps the rules it started with (`GateGame.start(seed, rules)`). The poses turn the drum and the crank by the game's turns.
- **Staging:** `GateStaging.place(…, aheadM)`, `windlass(x, z)`, `trayCenter` and `traySlot(…, aheadM)`, `drums(…, far, near)`, and `GateSetup.trayAheadM`. The HUD's spot and scale moved from `GateConfig` to `GateConfigCore` (`HUD_X_M`, `HUD_Y_M`, `HUD_Z_M`, `HUD_SCALE`).
- **The app:**
  - **`GateDirector`** takes the tuning when it places a game (`gate_place … hud= tuned=`), plays by its rules (`gate_start time_s= tuned=`), and turns the countdown red from its `hurry`.
  - **`GateRenderer.show(placement, tuning)`** moves the windlass, regrows the gesture boxes when their sizes change (a new CollisionComponent each, `gate_aim`) and sets the drums' range.
  - **The HUD's wrong-key notice** reads the game's cost (`GateHudUi.penaltyS`).
- **DBG `gate_tune`** (`TheaterViewModel`, not saved): it logs `gate_tune changed tuned all applies=next_game`, or `gate_tune_rejected arg reason key`. `dump_state` adds `gate_tune=`.
- **Also:** the view model's comment on the gate still described phase 1. Fixed.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 487 pass (`:core` 473, 7 new in `GateTuningTest`, and `GateFilesTest` checks the nearest `ahead`; `:app` 14). Lint: 0 errors, the same 39 warnings. `check_apk.py` passes | — |
| Emulator: the command | `show` listed the 20 values. `bogus=1`, `ahead=1.5` and `drums_near=30` were refused, each with its reason, and changed nothing. A set of 12 knobs applied | 24_tuning_log.txt |
| Emulator: a tuned game | `gate_place` stood the gate 3.4 m ahead, the windlass at (−2.3, 1.6) in the yard, the tray 0.7 m from the eyes and the HUD 1.4 m up. `gate_aim grow=1.60 targets=11`, `gate_start time_s=45.00`, and the HUD hung at 1.25×. A wrong key cost 10 s: 41.06 s were left at the top bolt, 5.25 s were played, then 25.82 s were left | 23_tuned_gate.jpg, 24_tuning_log.txt |
| Emulator: the loop | After `gate_tune hud_scale=1.5,time=120` a game had both. Then `gate stop`, `gate_tune reset` and `gate start`: attempt 2 ran 90 s with the HUD at 1×, `tuned=-`, and the gesture boxes back at 1.3 | 24_tuning_log.txt |
| No crash | No FATAL, ANR or `gate_target_failed`, and the app ran on | — |

### Findings
- **F147. A DBG broadcast can reach the app seconds after it's sent.** In one run `gate_input wind:2` was logged 16 s after `pico-cli shell` sent it, so a timed check (a wrong key's cost before the 45 s ran out) missed. Time such a check from the app's own `debug_cmd` line and the game's `at_s` and `left_s`, not from when the command went out.

### Not checked yet
- **Gaze and pinch on the regrown boxes:** the emulator's input can't be driven from here.
- **The headset:** that's your session.

### Human checklist
- [ ] On the headset (debug build, `pico-cli` connected): begin Rukul's Wrath, Continue, then "Bar the gate".
- [ ] Tune with `gate_tune` (CLAUDE.md, DBG), then `gate stop` and `gate start` to play the new values: the distance, the countdown, the turning speeds, the HUD's place and size, and the gesture boxes.
- [ ] Once the values feel right, send me what `gate_tune show` logs (or `dump_state`'s `gate_tune=`), and they go into `GateConfigCore`.

## Gatehouse Lockdown: the leaves' open edges capped (branch `sergio/feature/rukul-story-extension`, 2026-11-25)

### Human request
- A headset screenshot from beside the open gate: "use the Blender MCP to add a missing face to the door. Currently, when you open it, you can see the inside of the door."
- On the first try (faces stitched onto the frame's edge): "it looks really bad, why can't it be a single piece of geometry with a texture?", about the leaves' edges.
- On the second (one flat plate per leaf): "Better, now move those faces closer to the door to avoid these gaps."

### Done
- **The cause (F148):** each leaf's frame (`LeafL_frame`, `LeafR_frame`, Tripo meshes in `castle_gate.blend`) is an iron front wall and back wall about 0.04 model units (12 cm in the app) apart, the planks between them. Each wall is a thin shell whose edge rounds over into a lip that stands out furthest at its inner rim. Tripo left the frame open between the two rims along the leaf's free edge and its arched top, and on the right leaf down its hinge edge too. The game starts with the leaves 78° open toward the player, so each free edge faces them, and the gate's materials are double-sided: the walls' insides showed through a slot the leaf's full height.
- **The fix:** `tools/blender/cap_gate_leaf_edges.py`, run in the human's Blender through the Blender MCP, then saved. It adds one piece per leaf, `LeafL_edge` and `LeafR_edge`: a ribbon across the gap from rim to rim, along the whole opening.
  - **Rows:** one at every vertex of either rim, walking both rims together, each straight across to the other rim's nearest point. Where one rim runs ahead, its rows share the other's last point as triangles. Left: 254 quads and 6 triangles; right: 310 quads and 18 triangles.
  - **The join:** both long sides run through every rim vertex, tucked 0.0006 units (1.8 mm in the app) straight in behind the rims, so the walls' lips overlap them and no line of sight gets past the join.
  - **Look:** the gate's own iron, `gate_iron` (the lock parts' tiling texture), at their texel density, laid along the ribbon. Shaded smooth, crisp only where it turns more than 30° (the corner where the free edge meets the top).
  - **In the build:** each piece hangs on its leaf like the frame, so it swings with it. It isn't a Tripo part, so `build_gate.py` exports it whole, with no decimation or atlas: `gate.glb` gains 1,152 triangles (46,714) and 49 KB. The frame stays as Tripo made it.
  - **Again:** running the script again rebuilds the pieces from the frames' openings.
- **The tries before, replaced** (F149):
  - **Stitched faces:** 264 and 331 triangles stitched onto the frames' ragged edge vertices, coloured from the frames' own texture, showed the edge's wobble as facets and the borrowed colours as streaks. The model went back to the original.
  - **A flat plate:** one per leaf, just outside the opening's furthest point. It stood up to 6 mm (model) off the lips as they round over toward the faces, which left a wedge open along each side.
- **The source:** the repo's `castle_gate.blend` has the pieces. The human's copy in Downloads (`castle_gate_interactive.blend`) doesn't, so a new copy of the model needs the script first (CLAUDE.md, Tools).

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Rays square-on | Shot at each leaf's free edge and arched top, inside the gap between the walls. Original: none of 2,088 free-edge rays and 3 of 702 top rays stopped at the edge. Final: all of them, in the source and in the built `gate.glb` | 27_leaf_edges_checks.txt |
| Rays at the joins | Slanted rays (10° to 85°) from outside each wall's corner along the free edges, aimed 3 mm past the rim (288 per join). Original and flat plate: rays got into the gap or straight through (the plate: 4 to 43 per join, up to 34 mm deep or through). Final: none gets more than 3 mm past a rim, in the source and in `gate.glb`; what's left stops on the frame's own surfaces right behind the rim | 27_leaf_edges_checks.txt |
| Renders | Blender, the open leaves drawn on both sides as the app draws them: the player's view, the left free edge, its top corner and the right leaf's arched top, original and final; and the slanted joins, flat plate and final | 26_leaf_edges_renders.jpg, 28_leaf_edge_joins.jpg |
| The build | `gate.json` changed only in its triangle counts and size. `gate.glb` has `LeafL_edge` and `LeafR_edge` under their leaves, one `gate_iron` primitive each; the windlass and the keys came out the same | 27_leaf_edges_checks.txt |
| Unit tests | `:core:test` run again after the rebuild: 473 pass, `GateFilesTest` included. `:app` 14 pass. `check_apk.py` passes, and the APK carries the new `gate.glb` | — |
| Emulator | Rukul's Wrath as Rook, Continue, `gate start`: from the player's spot both free edges are continuous iron bands, the riveted rims along their sides (left: phase 1's screenshot from the same spot). No FATAL or ANR | 25_leaf_edges_emulator.jpg, 27_leaf_edges_checks.txt |

### Findings
- **F148. Tripo left the leaves' frames open where they meet.** Shut, a leaf's free edge presses on the other leaf and its top sits under the arch, so the model looked whole. But the game opens the leaves toward the player first, and double-sided materials draw the walls' insides through the gap. A moving part's hidden faces need checking in the pose the player sees.
- **F149. Close a Tripo gap with a separate clean piece on its rims, tucked just behind them.** Faces stitched to Tripo's ragged edge show every wobble as a facet, and its atlas has no texture for a face it never modelled. A flat plate outside the edge leaves a wedge along each side, because the walls' lips round over toward their faces. A ribbon of regular rows from rim to rim, its sides through every rim vertex and tucked straight in behind them, lets the lips overlap it, with a tiling material. Check the join with slanted rays, not only square-on: a ribbon standing 0.3 mm outside the rims passed every square-on ray and still showed a hairline slit at a slant.

### Not checked yet
- **The headset:** your view from beside the open gate, where you saw the gaps.

### Human checklist
- [ ] On the headset: begin Rukul's Wrath, Continue, "Bar the gate", and look at both leaves' free edges and tops from beside the open gate.
- [ ] If the edges should be the lighter worn iron of the bolts (`gate_iron_worn`), it's one name in the script (`MATERIAL`).

## Gatehouse Lockdown: the key tray by the lock (branch `sergio/feature/rukul-story-extension`, 2026-11-25)

### Human request
- A headset screenshot of the key tray standing low between the player and the gate, an arrow drawn from it to the upper padlock: "The position of the keys should be closer to the door."

### Done
- **The tray stands by the lock:** `GateStaging.trayCenter` measures from the keyhole now, `TRAY_OUT_M` (0.4 m) in front of it on the line to the eyes. It used to stand `TRAY_AHEAD_M` (0.55 m) from the eyes on that line, about 2.2 m short of the door.
  - The keys still stand across the line, two each side, so the lock's symbol shows between the middle two (F144). A key's flight to the keyhole is shorter.
  - 0.4 m clears the padlock as it lifts out (0.114 m) and keeps the tray in front of the gate's face (0.38 m, which `GateFilesTest` checks).
  - However far out it's tuned, the tray stays at least `TRAY_NEAREST_EYES_M` (0.3 m) from the eyes, so a gate tuned close can't put it in the player's face.
  - By the lower padlock the tray stands low, so a key rises from the floor at the lowest (`GatePoses`), never through it.
- **Tuning:** DBG `gate_tune`'s `tray_ahead` became `tray_out`, 0.25–2.5 m in front of the lock.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 488 pass (`:core` 474, one new; `:app` 14). `GatePosesTest` checks the tray 0.4 m in front of the keyhole, and the new test opens the lower padlock with the eyes 1.1 m up: no key dips below the floor. `GateTuningTest` uses `tray_out` and checks the 0.3 m stop short of the eyes. Lint: no errors, 40 warnings, none in the gate's files. `check_apk.py` passes | — |
| Emulator | Rukul's Wrath as Rook, `gate_tune wind_speed=5`, `gate start`, the windlass, the top bolt, then the upper padlock. `gate_place … tray=0.044,1.398,-2.352`: the tray 0.45 m in front of the gate (its origin at z −2.8), at the lock's height. The four keys stand by the padlock, its moon between the middle two. No FATAL or ANR | 29_key_tray_by_lock.jpg, 30_key_tray_log.txt |

### Not checked yet
- **The headset:** picking the keys by the door with gaze and pinch. They're about 2.3 m away now, so they look smaller. If they're hard to pick, `key_target_min` and `target_grow` grow their boxes, and `tray_out` moves them.

### Human checklist
- [ ] On the headset: open each padlock and check the keys stand by the lock and are easy to pick. If they should sit nearer or farther, try `gate_tune tray_out=<m>` and send me the value.

## Gatehouse Lockdown: the gate's own clip and voice (branch `sergio/feature/rukul-story-extension`, 2026-11-26)

### Human request
- "The Gate portion should also be accompanied by its own video and voice, similar to scene 3." Until now the gate's offer (the console's text with "Bar the gate") had neither: the intro's clip looped on under it, and nothing read it aloud. The only gate clip and voice, `gate`, are its loss's.

### Done
- **Its own clip:** `<story>/gate-offer` (`ClipIds.GATE_OFFER`) loops while the run waits at the gate, as a scene's clip does (`BeatKind.GATE`, cued on entering GATE). Its brief is the new required field `gate.offerVideo` (after `offer`, at most 170 characters, `ContentLimits.GATE_OFFER_VIDEO`). Play order: intro, gate-offer, gate (the loss), prelude, scenes. Nothing was renamed: the loss keeps `gate`.
- **Its own voice:** track `gate-offer` (`NarrationBeats.of(Gate)`), played once when the gate is offered.
  - "Bar the gate" stops it (`reason=minigame`).
  - The voice stays silent from the game's end until its result reaches the run: the gate settles just before its pick does, and the offer would otherwise start again for an instant (F150).
  - A game stopped without a result offers the gate again, voice and all.
  - "Readying the gate…" (room still opening, models still loading) doesn't hold it: the offer reads while the gate gets ready (`MinigameView.readying`).
  - The hold is now a pure rule in `:core` (`NarrationHold`), tested; StoryDirector's was untested.
- **Content editor:** the Gate card has "Shot brief for the gate's offer clip"; the shot list has a `gate-offer` row (SCENARIO: steady first-person view, loops, 6–10 s) before the loss's; validation, limits and `ClipIds` are mirrored. The Clips tab needed nothing: the new tile takes a voice with "Add voice…" like any other.
- **Rukul's Wrath:** `gate.offerVideo` is my draft, "running across the torchlit courtyard toward the wide-open castle gate at dusk, alarm bells swinging in the towers above" (in the draft note, with the intro's and the offer's rewording), saved through the editor (both copies, `shotlist.csv`, `pending-clips.txt`). The clip and its voice track are yours to supply; until then the labeled `PH_gate-offer.jpg` shows and the offer is silent.
- **Placeholder stills on the Mac:** `tools/blender/ph_still.py` draws one `PH_` still in `gen_placeholder_stills.ps1`'s look (F140). The script lived only in a session's scratchpad until now; PowerShell isn't on the Mac, and its script's clip list has no gate or prelude clips anyway.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 491 pass (`:core` 477, 3 new in `NarrationHoldTest`; `:app` 14). `GateRunTest`: entering GATE cues `gate-offer` with loop and reads `gate-offer`; a win moves both to the prelude's. `GateContentTest`: clip order, `offerVideo`'s rules, and a file without it decodes. Lint: no errors, 39 warnings. `check_apk.py` passes | — |
| Content editor | 236 tests pass; `--check` passes; `tools/clips.py check --story fantasy-castle-defense`: 14 clips, 11 final and 3 stills (intro, gate-offer, gate), no errors. The Gate card shows the new brief with its shot-list preview, and the Clips tab the `gate-offer` tile after the intro's | — |
| Emulator | Rukul's Wrath as Rook, with a temporary copy of the intro's track as `gate-offer.mp3` (deleted afterwards; the APK rebuilt and reinstalled without it). Continue: `clip_cued beat=GATE clip=fantasy-castle-defense/gate-offer loop=true`, the intro's voice stops and the offer's plays. "Bar the gate" stops it (`reason=minigame`). A win goes straight to the prelude with no second `narration_play gate-offer`. `gate stop` mid-game offers the gate again and its voice plays again. A loss cues the `gate` clip (once) and asks for the `gate` track. No FATAL or ANR | 31_gate_offer_clip.jpg, 32_gate_offer_log.txt |

### Findings
- **F150. A voice tied to a phase that a mini-game ends needs holding until the game's result reaches the run.** The gate's machine settles (status null, result set) and publishes that just before its pick reaches the run, so for one step the run is still in GATE with nothing holding the narration, and the offer's track would start again. `NarrationHold` keeps it held while a result waits in GATE, as it already did for a scene game's result in CHOOSE.

### Later the same day: the recordings
- The human added the voice tracks for the gate's offer (`gate-offer`, 11.7 s), the gate's loss (`gate`, 13.2 s) and the prelude, and cut "howling" from the gate's loss text. `tools/clips.py check --story fantasy-castle-defense`: voices on 14 of 14 beats, no errors; the editor's `--check` passes. The rebuilt APK carries them and opened on the emulator without a crash.

### Not checked yet
- **The real clip:** the offer's video isn't supplied yet; its labeled still shows meanwhile.
- **The headset:** hearing the offer read over the alarm bells, and "Bar the gate" cutting it off.

### Human checklist
- [ ] In the content editor's Stories tab, read the offer clip's brief in the Gate card (my draft) and change it if you like; the shot list follows.
- [x] Generate the offer's voice in ElevenLabs (the tagged text from this session) and add it with "Add voice…" on the `gate-offer` tile in the Clips tab.
- [ ] Supply the offer's clip when it's ready (Add video… on the same tile).

## Opening music before the prelude (branch `sergio/feature/opening-music`, 2026-11-26)

### Human request
- "I want to add another piece of music before the prelude. Once the prelude starts the current score can play as normal." Their answers: they'll add the MP3 through the content editor, and the hand-over is a crossfade.

### Done
- **Content:** a story may name `"openingMusic"` (after `music`; the same name rule and folder, `ContentValidator.MUSIC_NAME`, `assets/music/`). Without one, a story plays as before.
- **When it plays (`MusicMoments.opening`, `:core`):** the intro, the gate, and a gate loss, through its results when no one rescues, since the story never started. The score takes over at the prelude, or scene 1 in a story without one. Resume starts at a scene, so only the score plays. A new run (Restart, Play again, Try again) wants the opening again: from the opening it's kept as before (`music_kept`), and from a scene it crossfades back.
- **One track giving way to another is a single `Play`** (`MusicControl`), and the player crossfades it.
- **The player:** `MediaPlayerMusicPlayer` has two slots, each with its own MediaPlayer, track, phase, volume, fade and load id.
  - A new track prepares on the spare slot while the old one plays on; once it's ready, one fades in as the other fades out over `MusicConfig.CROSSFADE_MS` (3 s). The incoming track fades to the ducked level when a voice is speaking, as the prelude's is.
  - A track already fading out (an exit, a Restart's old run) finishes its own fade. A pause during a crossfade finishes it at once; an exit or Music off fades out both; a missing new track lets the old one fade out.
  - Events: `music_crossfade from to ms from_state`, `music_play … from=`, `music_released reason=crossfaded`; `dump_state`'s `music=` adds `,from=<track>` while a crossfade runs.
- **Content editor:** the Music card has a second list, "Opening music (the introduction and the gate)", with its own player and **Add a score…**, which picks the new file there. An `.mp3` dropped on the card becomes the score only of a story without one, so a new track never replaces Stone Against Sky by surprise. A score counts as used (the list, Delete, `--check`) when a story uses it either way. Validation and the field order follow the app's.
- **Rukul's Wrath:** your track, `beneath_the_golden_ramparts`, is its opening music (added and picked in the editor, 2026-11-26).

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 497 pass (`:core` 483, 6 new in `MusicTest`: the opening through the intro and gate, one `Play` at the prelude, a gate loss keeping it, no prelude, Resume and a new run, the opening's phases; `MusicFilesTest`, `ContentValidatorTest` and `ContentCodecTest` cover the field; `:app` 14). Lint: no errors, 39 warnings, none in the music files. `check_apk.py` passes | — |
| Content editor | 237 tests pass (1 new: an opening track counts as used, is saved after the score, and is kept from Delete and the unused warning). `--check` passes. The Music card shows both lists, each with its player | — |
| Emulator | With the Sunlit Grove's score borrowed as Rukul's Wrath's opening music (removed afterwards, the APK rebuilt and reinstalled without it): the opening plays from the intro through the gate; at the prelude `music_crossfade … ms=3000 from_state=playing`, with `dump_state` showing both tracks a second in, then the opening released as crossfaded; Restart from scene 1 crossfades back (`from_state=stopping`); as Aldric, a gate loss keeps the opening through the results; Try again keeps it; `kill_now`, then Resume, plays only the score. No FATAL or ANR | `docs/evidence/music/01_opening_music_log.txt` |

### Findings
- **F151. On the emulator the gate can take half a minute to get ready, and DBG `gate start` before then is refused.** With the emulator's window behind others (F98), the gate's models loaded in 32 s, so a script's `gate start` got `gate_rejected reason=not_offered` and the run sat in GATE. Wait for `gate_offer offered=true` before pressing it.

### Not checked yet
- **By ear:** the crossfade's 3 s and how the two tracks meet; on the emulator only the events were checked.
- **Your track's crossfade:** on the emulator its rebuild checked only that it starts with the intro (`music_play … track=beneath_the_golden_ramparts`); the hand-over at the prelude was checked with the borrowed track.

### Human checklist
- [x] In the content editor's Stories tab, Rukul's Wrath's Music card: **Add a score…** next to "Opening music", pick your MP3, then Save.
- [ ] Win the gate and listen to the hand-over at the prelude. If 3 s feels too short or too long, it's one number: `MusicConfig.CROSSFADE_MS`.

### Rukul's Wrath's final clips (2026-11-27)
- You supplied the intro (the scouts at the gates), the gate's offer and the gate's loss through the Clips tab, replacing `PH_intro.jpg`, `PH_gate-offer.jpg` and `PH_gate.jpg`; `pending-clips.txt` no longer lists them. Every one of its 14 clips is final.
- `tools/clips.py check --story fantasy-castle-defense` passes, with length warnings for `gate` (12.0 s) and `s2-a` (11.5 s) over the shot list's 10 s; the app plays each to its end, so nothing depends on it. The debug APK builds, `check_apk.py` passes, and it launches on the emulator with no FATAL or ANR. The new clips weren't played through in the story.

## Hidden genres and stories (branch `sergio/enh/polish`, 2026-11-27)
You asked to hide the Action section and Red Dust Relay. Those are the three stories without a single clip yet (Avalanche Run, The Night Express and Red Dust Relay); the lobby now offers Fantasy (Rukul's Wrath, The Sunlit Grove) and Sci-Fi (Arcology Nine).

### What changed
- **Content:** `Genre.hidden` and `Story.hidden` (`"hidden": true`, off by default). `genres.json` hides ACTION; `scifi-red-dust.json` hides itself. Both were set through the content editor, so both copies match.
- **The app:** `AssetContentRepository` validates every file as before, then keeps `ContentBundle.shown()`: no hidden genre, no hidden story, no story of a hidden genre. Everything after it sees only what's shown:
  - the Genre and Story pages;
  - the last picks (a last genre of ACTION is dropped, as an unplayable genre always was);
  - Resume (a saved run of a hidden story is cleared as `story_missing`);
  - the won count and the clip report;
  - DBG `genre` and `story`, which now log `debug_rejected cmd arg` for an unknown or hidden id instead of doing nothing silently.
- **Unchanged:** a shown genre whose stories are all hidden stays on the Genre page as Coming soon, like a genre without stories. Hidden content keeps its files, media, voices and shot-list rows, and the APK still carries them.
- **Events:** `content_hidden genres stories shown`, after `content_loaded`, whenever something is hidden.
- **Content editor:**
  - **Lobby tab:** a Genres card with one tick per genre, each row saying what the Genre page shows of it. Save writes `genres.json` (both copies) and refuses any change there but `hidden`.
  - **Story card:** "Hidden from players", written after `difficulty`.
  - **Sidebar:** a hidden story, and a hidden genre's heading, carry a `hidden` tag.
  - **Validation:** `hidden` must be true or false. The lobby's warnings count only shown stories, and "every story is hidden" is a warning.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 502 pass. New: `ContentBundleTest` (4: nothing hidden, a hidden story, a hidden genre with its stories, the rest of the bundle kept) and `ContentCodecTest.hidden_decodes_andDefaultsToShown`. Lint: no errors. `check_apk.py` passes | — |
| Content editor | 241 tests pass. New: hiding and showing a genre and a story writes both copies and takes the flags out again; only `hidden` can change in `genres.json`, and a payload without it keeps the file; `hidden` must be true or false, with the warnings; the field order. `--check` passes | — |
| Editor page | Ticked Action on the Lobby tab ("Left out of the lobby, with its 2 stories") and Red Dust Relay's "Hidden from players", then saved; the sidebar shows both tags | — |
| Emulator | `content_loaded … stories=6`, then `content_hidden genres=ACTION stories=action-avalanche-run,action-night-express,scifi-red-dust shown=3`. The Genre page shows Fantasy and Sci-Fi; Sci-Fi's Story page shows only Arcology Nine. DBG `genre ACTION`, `story scifi-red-dust` and `story action-avalanche-run` are refused. No FATAL or ANR | `docs/evidence/hidden/01_genre_page.jpg`, `02_scifi_story_page.jpg`, `03_hidden_log.txt` |

### Human checklist
- [ ] On the headset, open the book's Genre page (Fantasy and Sci-Fi only) and Sci-Fi's Story page (Arcology Nine only).
- [ ] To bring them back: untick Action on the content editor's Lobby tab, or untick "Hidden from players" on Red Dust Relay's Story card, then Save and rebuild.

## Clips stop on their last frame and fade to gray (branch `sergio/enh/polish`, 2026-11-27)
You asked for the videos to stop on their last frame instead of looping, then turn slowly gray. Your picks: a 5 s fade, the win's epilogue held in colour, danger clips gray too.

### What changed
- **The run:** `Director` cues no loops; every clip plays once. `ClipPlayback` holds it on its last frame and sends the gray:
  - `GrayPrepare` at the clip's first frame;
  - `GrayFade(PlaybackConfig.GRAY_FADE_MS)` when it holds;
  - `GrayClear` at the next cue.
- **Exceptions:** the win's epilogue holds in colour (`ClipCue.grayAtEnd = false`). A held clip cued again without a fade to black, as a Restart from it, replays from its start in colour (`clip_replayed`), so Restart during the intro no longer leaves a gray still. The loss's cue still only fades to black over the held, graying danger clip. `clip_looped` now logs only for a real loop, not a replay's restart.
- **The gray frame (`LastFrames`):** decodes the clip on IO from its last keyframe to its end, with `MediaExtractor` on the asset's file descriptor and the software H.264 decoder. It keeps the last frame's luma plane as a gray bitmap. A frame's luma is exactly its grayscale image, so no colour pass is needed (`Luma` in `:core`, which expands the clips' limited range).
  - **Speed:** 0.17–0.98 s per clip on the emulator. Keyframes are 2.5 s apart, so at most 60 frames get decoded.
  - **Memory:** the last two frames are kept, so a replay finds its frame at once, and a story ending lets them go.
- **The fade:**
  - `ClipController` steps it every 16 ms of real time, standing still while the clip is paused.
  - `ScreenArea` draws the gray frame over the held video, above the thumbnail and under the loss's black, eased.
  - Reduce Motion keeps it: a slow colour change with nothing moving, like the loss's fade to black.
- **No Spatial Editor work:** PICO documents a shader graph on the video's `VideoMaterial`, but a Preview Surface is tone-mapped (F84) and the MCP refuses the Unlit Surface (F85).
- **Content editor:** `BEAT_TIMING` has no loops, so the shot list's `loop` column reads "no" for all 78 clips (`--sync`). The Clips tab says "once", and a voice longer than its clip notes the clip "holds its last frame meanwhile". `gen_placeholder_stills.ps1`'s labels say once.
- **Events:**
  - `clip_held … gray=on|off`;
  - `clip_gray clip state=ready|fading|full|cleared|failed`, with `cached=` on ready;
  - `clip_last_frame path ms size decoder frames range luma` and `clip_last_frame_failed`;
  - `clip_replayed`;
  - `dump_state` adds `clip_gray=<progress>,<none|loading|ready>`.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 513 pass. New in `ClipPlaybackTest`: prepare on the first frame, fade on the hold, a colour hold, replay (also while paused), a clip held after an error loading again, the loss's cue only fading. Also `DirectorTest.onlyTheEpilogue_holdsInColour` and `LumaTest`. Lint: no errors, none in the new files. `check_apk.py` passes | — |
| Content editor | 241 tests pass; `--sync` rewrote `docs/video/shotlist.csv`; `--check` passes | — |
| Emulator | Rukul's Wrath as Rook, by DBG:<ul><li>the gate offer held and was fully gray 5.0 s later;</li><li>the prelude started in colour, its fade frozen at 0.59 by a pause and finished after the resume;</li><li>the danger clip `s1-c` grayed under the rescue line;</li><li>the win's epilogue held in colour.</li></ul>Then Sunlit Grove: Restart from its held intro replayed it, and it grayed again from the kept frame. Every frame decoded with `c2.android.avc.decoder`, its mean luma within 3 of ffmpeg's for the same frame. No FATAL or ANR; 350 MB PSS before leaving the story | `docs/evidence/gray/01_gate_offer_fade.jpg`, `02_danger_gray_rescue.jpg`, `03_win_epilogue_colour.jpg`, `04_gray_log.txt` |

### Findings
- **F152. On the emulator, Android's `MediaMetadataRetriever` returns an all-black frame for these clips.**
  - `getFrameAtIndex(frameCount − 1)` gave a 2560×1440 ARGB_8888 bitmap, opaque, mean luma 0, where ffmpeg measures 73. So the first build faded the held clip to black.
  - Decoding the clip with `MediaExtractor` and the software decoder (`MediaCodec`, flexible YUV) gives the real frame. It is what the app does now, on the headset too.

### Not checked yet
- **The headset:** the decode time there, and how the gray reads in the lenses. The emulator draws the overlay and the panel at the same brightness.

### Human checklist
- [ ] On the headset, let a scene's clip play out: it should stop on its last frame and drain to gray over 5 s. The time is one number, `PlaybackConfig.GRAY_FADE_MS`.
- [ ] Win a story: the epilogue should hold in colour under the results.

## Settings: the Language control hidden (branch `sergio/enh/polish`, 2026-11-27)
You asked to hide the language setting and keep English as the default for now.
- **Before:** the control had no effect. Its value lived only in memory (`SettingsUi.language`), nothing switched the app's language from it, and the app has only English strings (`res/values`). So the app has always shown English, whatever the headset's language.
- **Change:** `SettingsConfig.SHOW_LANGUAGE` (false) leaves the Language section out of the Settings spread's right page, which now holds Screen size, Reset progress and About.
  - The console's heading reads "Sound and comfort" instead of "Sound, comfort and language".
  - `SettingsUi.language` defaults to English (`LANGUAGE_EN`); it goes back to following the headset with the Chinese UI.
  - The control, its strings and `SetLanguage` stay, so turning the flag on brings it back.
- **Checks:** 513 unit tests pass, lint has no errors, and `check_apk.py` passes. On the emulator, DBG `book_jump settings` shows the spread without Language. No FATAL or ANR (`docs/evidence/settings/01_settings_without_language.jpg`).

## Continue waits for the narration (branch `sergio/enh/polish`, 2026-11-27)
You asked for Continue to stay inactive until the narration ends. Your picks: dimmed (not hidden), and only the first time a beat's voice plays in the session.

### What changed
- **The rule (`NarrationGate`, `:core`):** a beat's voice holds Continue while it's still to be heard out (preparing, playing or paused). It's released once the voice finishes, fails or stops, and it never holds on a beat without a voice, with Narration off, or for a missing file. A track heard to its end before in the session doesn't hold it again, so Try again, Play again and Restart unlock Continue after the beat's usual minimum time, as before. The minimum time (`RunEngine.minContinueMs`) still applies on top.
- **The player:** `NarrationPlayer` exposes `voice` (`VoiceStatus`: owner, story, track, pending) and `heard(story, track)`: the tracks that ended on their own, kept in memory for the app's life.
- **The director:** `StoryDirector` re-projects on every change in the voice (`RunUiProjection.project(…, voiceHolds)`), so the dimmed button lights up the moment the voice ends.
  - **Continue while held:** `continueRun()` refuses it (`continue_held run phase track`). DBG `continue` waits the same way.
  - **Autoplay:** waits for the voice, then presses.
  - **Logging and debug:** `continue_ready run phase by=time|voice ms` logs when Continue lights up, and `dump_state` adds `continue_gate=<open|voice|time|paused|none>`.
  - **For quick test runs:** `narration off` keeps the old timing.
- **Unchanged:** the scene's cards don't wait (a pick still stops the situation's voice), and "Bar the gate" doesn't either.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 519 pass. New: `NarrationGateTest` (6: held while pending, paused too; released when finished or stopped; no track; heard before; another run's or track's voice; the projection keeps Continue dimmed past the minimum time). Lint: no errors. `check_apk.py` passes | — |
| Emulator | Rukul's Wrath as Rook from a fresh launch, by DBG:<ul><li>the intro's voice (32.6 s) held Continue (`continue_gate=voice`, DBG `continue` refused, the button dimmed 14 s in) until `narration_finished`, then `continue_ready by=voice`;</li><li>after Restart the intro unlocked at 4.0 s while its voice played again (`by=time`);</li><li>a pause during the prelude's voice kept it held, and it unlocked when the voice ended after the resume;</li><li>with Narration off a safe outcome unlocked at 2.5 s;</li><li>autoplay pressed each Continue right after its voice: three safe outcomes, then the epilogue's 23 s.</li></ul>No FATAL or ANR | `docs/evidence/continue/01_intro_continue_held.jpg`, `02_continue_log.txt` |

### Findings
- **F153. Starting the next voice from inside the narration player's completion callback broke that voice.** Autoplay's Continue ran inside the voice-ended notice, which the player sends from its MediaPlayer's `onCompletion`. So the next beat's track was reset and prepared within that callback.
  - **What broke:** `finished()` then read the old track's duration from the new, still-preparing player. That logged a bogus `narration_finished … duration_ms=0` under the new track and raised error -38, so the next voice (scene 2's and 3's situations, the epilogue) failed and the epilogue's Continue came on its timer.
  - **The fix:** the player now logs and records a finish before it publishes the change. Autoplay's Continue is posted to the main thread instead of running inside the notice. A player's own press never runs inside the callback.

### Human checklist
- [ ] On the headset, play a story from launch: Continue should stay dimmed until each voice ends, and on Try again it should unlock after the usual few seconds.


## Hold the Gate, between scenes 1 and 2 (branch `sergio/enh/polish`, 2026-11-27)
You asked to add the new Hold the Gate mini-game after the first scenario and before the second. The game is your prototype (claude.ai/artifact/ErvyJwx9sbqL4TVVpEnTAf): a ram outside pounds the barred gate for 60 s while you press and hold damaged planks, hinge pins and bolts to hammer them back. Your answers:
- **Rukul stays away:** he fades out when Hold the Gate is offered and comes back at scene 2.
- **A breach plays like Gatehouse Lockdown's loss:** the breach clip plays, then your companion can rescue you once (Rook always, Mara on a coin flip); otherwise the story ends at the gate. After a rescue, scene 2 starts.

### What changed
- **Content (`:core`):** an optional `Story.breach` block (`StoryBreach`: `kind` BREACH, `after` the scene it follows, `offer`, `offerVideo`, `outcome`, `video`), written after `prelude`; `MinigameKind.BREACH`, never a scene's game; `ContentLimits.BREACH_*` (the gate's); clips and voice tracks `breach-offer` and `breach` (`ClipIds`).
- **Run (`:core`):**
  - **The phase:** `RunPhase.Breach(scene)` after the `after` scene's safe outcome or rescue (`RunScript.breachAfter`).
  - **Its result:** `RunAction.BreachEnded(WIN | LOSE | SKIPPED)`, only in BREACH and not while paused. A win or a skip goes to the next scene; a loss to `Danger(scene, "breach")`, and the losing chain does the rest. The breach's rescue (`Rescue(scene, breach = true)`) goes on to the next scene, not back into the breach.
  - **The console:** the breach's beats carry the scene before them but none of its cards, hint, Reveal or losing-choice note (`RunPhase.atBreach`); a "Hold the gate" row while it waits; its header stays "Scene 1 of 3".
  - **Never saved:** Resume replays scene 1; `SnapshotPolicy` allows its one GAMBLE draw for the scenes after it.
  - **The mappers:** `Director` (`BeatKind.BREACH` cues `breach-offer`), `NarrationBeats` and `NarrationHold`, `Autoplay` (`AutoplayMove.Breach`), and `CreatureMoments`: NONE through the breach's beats (`CreatureConfigCore.AWAY_AT_BREACH`). The score keeps playing and the bells swing as in scene 1.
- **The game (`:core`, `minigame/breach/`):** `BreachGame`, a pure, seeded port of the prototype's round (`BreachConfigCore` holds its final TUNING); `BreachPoses` (the leaves' jolt, knocked bolts and drawbar, rising pins, cracks, holes, boards and nails, the axe, beacons under 3 Hz, the hammer's swing); `BreachTuning` (DBG `breach_tune`); `BreachInfo` (`breach.json`); `BreachStaging` (the hammer's grip and turn, the ram behind the gate, the HUD's sight line). A press on a sound part goes to its most damaged neighbour, as the prototype's snap did: breach.json lists the parts whose strike points lie within 0.5 m, or whose boxes overlap, since the drawbar's box covers both leaves' row 2. An upper hinge pin drops out of the bottom of its knuckle as it works loose, where a lower one rises: the arch leaves only 10 to 16 mm above the upper knuckles (F154).
- **The app:** `BreachDirector` (GateDirector's lifecycle on `MinigameMachine`, events `breach_*`), `BreachRenderer` (its own copy of `gate.glb`, barred, with the kit's pieces hung on its nodes), `BreachHud` (above the player's line to the gate: the clock, the integrity bar, the status line, the hammering meter, Pause and Exit; GateHud's meter now shared as `HudMeter`), `StoryDirector.setBreach`, `TheaterViewModel` (DBG `breach`, `breach_input`, `breach_tune`, `dump_state`'s `breach=`, `breach_model=`, `breach_tune=`), `RoomSession`, `AdventioRoom` (gestures and the HUD panel), `StoryConsole` (the row's words by game). `CreatureRenderer` now fades Rukul out as he flies on (`creature_leave`) when his act turns NONE mid-run; it used to remove him at once.
- **Sounds:** `SoundConfigCore.BREACH_SOUNDS`, placeholders `PH_breach_ram|crack|creak|clink|knock|chop|burst.wav` from `tools/gen_placeholder_sfx.py` (after the prototype's synthesised ones), plus the gate's clunk, tick and chime.
- **Content editor:** a Hold the Gate card (add or remove, an "after scene" select, the four texts with counters), `content_io`'s `BREACH` spec, `validate.py`'s mirror, the shot list's two rows after the `after` scene's options, `kotlin_facts` (whose enum reader no longer stops at a `;` inside a comment), tests and the README.
- **The story:** Rukul's Wrath has a breach after `s1`, written through the editor's save (both copies identical). Its texts are Claude's draft, flagged in the story's draft note; its two clips are labelled stills (`PH_breach-offer.jpg`, `PH_breach.jpg`, drawn with `ph_still.py`) until yours arrive. The shot list has 80 rows, Rukul's Wrath 16.
  - **Why you go to the gate** (your requests, later on 2026-11-27):
    - **The offer** is your draft, polished, with one sentence added (the hammer): the goblins push to get through the main gate, and you rush to hold the defenses while the reinforcements gather in the courtyard.
    - **No battering ram:** the breach's outcome and both clip briefs (and so the shot list's rows) no longer mention one, and the outcome says the gate fell before the reinforcements were ready.
    - **The game's own lines:** the console's and the HUD's say the reinforcements are getting ready instead of the garrison coming; "Ram hit!" became "Slam!" and "The ram falls silent." became "The pounding stops.". The code still calls the blows the ram's.
    - The draft note says what's yours.
  - **Your clips and voices** (later on 2026-11-27, through the content editor's Clips tab):
    - `breach-offer` is a new clip (2560×1440, 10.0 s): first-person, running across the courtyard to the gate.
    - `breach` reuses the gate's loss clip (`gate.mp4`, 12.0 s).
    - Their voices run 8.1 s and 10.2 s. The placeholder stills are gone, and all 16 of Rukul's Wrath's beats have a clip and a voice.
    - `tools/clips.py check` passes. It warns that `breach` runs past the shot list's 10 s and that both clips' bitrates are over PERF-08's, which only warn.
- **The kit (`tools/blender/build_breach_kit.py`, a helper's port of the prototype session's scratch script):** it imports the shipped `gate.glb`, measures it, and writes `minigame/breach_kit.glb` (826 KB, 18,443 triangles, one 512² JPEG) and `breach.json`, in about 4 s, byte for byte the same each run.
  - **Measured (gate barred):**
    - The plank faces lie at z −0.055 m.
    - The frame's front is at about 0; a board lies there, 5.5 cm in front of the planks, as in the prototype.
    - The pins sit on the knuckles: their axes are fitted to the barrels and their heights measured on the knuckle tops.
    - The crack centres keep 0.10 m clear of the hardware.
    - The lower panels' centres (pL2, pR2) are moved to the largest free strip, since the drawbar's housings cover row 2.
  - **Neighbours** for the press snap are the parts whose strike points lie within 0.5 m, or whose boxes overlap: the drawbar's box (1.95 m wide) reaches both lower panels.
  - **Checks:** 48,856 slanted rays show the cracks lying on the planks (none sunk at 35°, 12 faces at 60°), and every name round-trips through a re-import.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 582 pass (`:core` 568, `:app` 14).<br>New tests:<ul><li>`BreachGameTest` (21, one per rule);</li><li>`BreachSimTest` (3: an idle player loses at 33.5 s on average, 30–37 s; players reacting in 0.3, 0.8 and 1.5 s all hold, the slowest with 12 % left);</li><li>`BreachPosesTest` (9), `BreachTuningTest` (4), `BreachFilesTest` (6: the kit's nodes and the gate's, the gate's sha256, the knocks against gate.json, the panels on their leaves, the HUD hiding no part from eyes 1.1 to 1.9 m high);</li><li>`BreachRunTest` (14), `BreachContentTest` (5), and cases in `SnapshotPolicyTest`, `ObjectSoundPlanTest` and `AutoplayTest`.</li></ul>Lint: no errors, the same 39 warnings. `check_apk.py`: no compressed bundle, no LFS pointer | — |
| Editor | 247 tests pass (1 skipped, as before). `serve.py --check` passes. `tools/clips.py check --story fantasy-castle-defense`: 16 clips, 14 final and the two new stills. `gen_placeholder_sfx.py --self-test`: ok | — |
| The kit | The build's contact render: the barred gate with every panel at level 3, a board, the axe, the hammer and the pins | `01_build.jpg` |
| Emulator, before the kit | Rukul's Wrath as Rook under autoplay: SAFE → BREACH, Rukul faded out (`creature_leave`), the breach was skipped (`reason=unavailable`, its models missing) → PRESENT(1), and Rukul faded back in; on to WON | `09_emulator_log.txt` |
| Emulator, the game | Rook at the breach:<ul><li>the console showed the offer and "Hold the gate";</li><li>`breach start` minimized the window and stood the barred gate in the room, its HUD above it;</li><li>damage by DBG showed cracks, a hole, beacons by severity and the status line;</li><li>holding the lower left planks swung the hammer at them, and three levels later a board went on ("…boarded up");</li><li>a breach from integrity draining showed the grown hole and "The enemy broke through!", then DANGER, Rook's rescue and scene 2, with Rukul back;</li><li>the clock run out to 60 s held the gate ("Unbreakable") and went on to scene 2;</li><li>a whole round with no input played 12 blows and two axes and was breached at 34.35 s, then rescued.</li></ul>As Aldric, a breach ended the story. No FATAL, ANR or sound over the limit. The emulator gave about 1 frame a second throughout (F155) | `02_offer.jpg` to `08_aldric_lost.jpg`, `09_emulator_log.txt` |

### Findings
- **F154. The arch leaves no room above the upper hinge pins.** Between the upper knuckles' tops and the arch's underside there are only 10 mm (right) and 16 mm (left), and a pin's head is 16 mm tall. A pin rising 3.6 or 7.5 cm, as in the prototype, would go inside the stone. So an upper pin drops out of the bottom of its knuckle as it works loose (`BreachTarget.drops`), while a lower one rises.
- **F155. With the Mac's display asleep, the emulator plays the game at a tenth of real time, even "in front".** The user had been idle for 72 minutes, and `osascript` couldn't make the emulator frontmost (the Claude app stayed so), so it gave about 1 frame a second (`breach_frames fps_real=0.91 game_per_real=0.09`), as in F143. The timed checks ran with the round compressed by DBG instead (`breach_tune repair=0.2`, `breach_input integrity:1` and `time:59.6`); the balance itself is checked on the JVM (`BreachSimTest`).
- **F156. `Entity.clone` returns `Entity?` in SDK 6.1.9.** `BreachRenderer.copy` treats a null as a failed load (`breach_missing`), as PropRenderer falls back to a second load.

### Deviations
- **PRD:** FR-06's phase table and FR-15's beat table gain BREACH; D-04's clip count per story (Rukul's Wrath has 16); §6.2's schema gains `breach`; §6.5's inventory gains the breach's two rows.
- **From the prototype:**
  - **Dropped:** the translucent bruise round a crack, the dust puffs (they'd need hand-made Spatial Editor particles), the camera shake (never in VR) and the torchlight flooding in at the breach.
  - **Moved:** the upper pins drop instead of rising (F154).
  - **Replaced:** the damaged hardware's emissive glow gives way to the beacons, which show the severity.
- **Content:** the story's breach went in through the editor's save, from a script rather than its page (as the prelude's did), so the draft note could say what's Claude's.

### Human checklist
- [ ] Read Hold the Gate's texts in the content editor's Hold the Gate card (Rukul's Wrath): the offer, its clip's brief, the breach's outcome and its clip's brief are Claude's draft.
- [x] Supply the two clips (`breach-offer`, the goblins pounding on the barred gate, no battering ram; `breach`, the gate bursting) and their voices through the Clips tab; they replace `PH_breach-offer.jpg` and `PH_breach.jpg`. Done later on 2026-11-27.
- [ ] On the headset, play a round: the gate's distance, how easily the ray finds the hinge pins and bolts, the difficulty (`breach_tune` changes it live), and the HUD (beside the gate's right jamb since the next section).
- [ ] Check the upper hinges' damage reads well: those pins drop out of the bottom of their knuckles (F154).
- [x] Read scene 2's opening after a breach that Rook rescued: it says the troll smashes through the main gate, which the goblins have just broken. No longer applies: since 2026-11-28 no companion rescues a breach ("Gentler companion abilities").

## Both gate HUDs beside the door (branch `sergio/instructions`, 2026-11-27)
You asked for the instructions panel (HUD) of both gate mini-games to be closer to the door, with a screenshot whose arrow pointed from the panel to the door's right edge.

### What changed
- **Where:** both HUDs stand beside the gate's right jamb, a little in front of it, at (2.0, 1.35, 0.85) m in the yard frame (x right of the gate's middle, y up, z toward the player), turned toward the player as before.
  - Gatehouse Lockdown's hung 1.4 m from the player, low on their right.
  - Hold the Gate's hung above the player's line to the gate, 1.2 m away.
- **Size:** scale 2 instead of 1. The HUD now hangs about 2.8 m from the player instead of 1.2–1.4 m, so it reads about as large as before, and Pause and Exit are as easy to hit.
- **Config:** `GateConfigCore.HUD_*`, with the new `HUD_HALF_WIDTH_M`, `HUD_HALF_HEIGHT_M` and `HUD_CLEAR_EYES_M`. `BreachConfigCore.HUD_*` takes Gatehouse Lockdown's spot and scale, with its own half size.
- **Code:** `GateStaging.hudYawDeg` (both directors' turn, moved into `:core`), `hudCorners` and `onGatePlane`. `BreachStaging.hudShadowTopM` is gone.
- **Live tuning:** DBG `gate_tune` and `breach_tune` still move it (`hud_x`, `hud_y`, `hud_z`, `hud_scale`).

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest :app:assembleDebug :app:lintDebug`: 585 pass (`:core` 571, `:app` 14).<br>New or changed:<ul><li>`GateFilesTest.theHud_standsBesideTheGate_inView`: from eyes 1.1, 1.6 and 1.9 m high, the HUD's corners stand outside the gate's frame and the right leaf's swing, and neither the open right leaf nor the jamb hides them;</li><li>`BreachFilesTest.theHud_hidesNoPart`, rewritten for any spot: the HUD, seen on the gate's plane, overlaps no part's grown box, and the jamb hides none of it;</li><li>`GatePosesTest.aHud_facesTheEyes` and `onGatePlane_projectsFromTheEyes`.</li></ul> | — |
| Build | Lint: 0 errors (39 warnings, as before). `check_apk.py`: ok | — |
| Emulator, Gatehouse Lockdown | `gate start` at the default distance hung the HUD beside the jamb (`gate_place hud=2.000,1.350,-1.950`, `minigame_hud state=hung scale=2.00`); the open right leaf doesn't hide it. From 4 m back (`gate_tune ahead=4`), the whole HUD with the leaves open, then shut after `gate_input wind:2` | `33_hud_beside_gate_open.jpg`, `34_hud_beside_gate_shut.jpg`, `35_hud_from_the_default_spot.jpg`, `36_hud_log.txt` |
| Emulator, Hold the Gate | After `gate win`, the prelude and `s1-a`: `breach start` from 4 m back hung the HUD at the same spot. Two blows by DBG left the damaged hinges' rings in view, and the status line read "Slam! The upper left hinge is working loose." No FATAL or ANR. Afterward: `breach stop`, both tunings reset, `exit_story`, narration back on | `../breach/10_hud_beside_gate.jpg` |

### Findings
- **F157. Beside the door is at the edge of the emulator's view.** From the default spot, 2.8 m from the gate, the gate fills about ±32° of the view and the HUD stands at about 36° to 51° to the right. The emulator shows about ±40°, so it shows only the HUD's left edge (`35_hud_from_the_default_spot.jpg`). The headset's view is wider; there it's a short turn of the head to the right.

### Human checklist
- [ ] On the headset, look at both HUDs beside the gate: how easy they are to read, the head turn, and their size. `gate_tune` and `breach_tune` move them live (`hud_x`, `hud_z`, `hud_scale`); tell me the values that feel right and I'll put them in the config.

## Gentler companion abilities (branch `sergio/instructions`, 2026-11-28)
You found the companions' abilities too strong, and found that they broke the stories' flow. Rook (GUARD) always saved your first losing pick and Mara (GAMBLE) did on a 50/50, both after the danger clip had shown the disaster, and the next scene then carried on as if you'd picked the safe card. They also rescued lost mini-games. Your decisions: Aldric stays as he is; Rook is called before you pick and takes the fall at the flip; Mara buys 15 s in the timed mini-games; nobody rescues after a danger.

### What changed
- **Rook (GUARD, Stunt Double):**
  - **The call:** the console's button, as Aldric's, in CHOOSE and only while the scene's cards are the pick. The use is spent at the press, so a safe pick wastes it. The button reads "Stunt Double ready" until the pick's flip ends.
  - **The catch:** a losing pick ends its flip in RESCUE instead of DANGER. The console reads "Rook Alvarez took the fall with Stunt Double." and his new line, and no clip is cued, so the scene's clip keeps holding.
  - **Picking again:** Continue deals the scene's cards again, the caught one face-up and out of play. The situation's voice doesn't play again; the Hard countdown starts over and never picks the caught card; one catch a scene. He doesn't help in any mini-game.
- **Mara (TIME, Lucky Vector; the kind was GAMBLE):** no button and no uses.
  - **Gatehouse Lockdown:** a 105 s countdown.
  - **Hold the Gate:** a 45 s hold (the reinforcements come sooner), never under 10 s.
  - **Both:** on top of DBG tuning, with a notice on the HUD at the start. Her companion card says when the chosen story has no timed mini-game.
- **Nobody rescues after a danger:** a losing pick Rook didn't catch, or a lost gate, breach or ballista, ends the story.
- **Code:**
  - `:core`: `AbilityKind` (REVEAL, GUARD, TIME; only GUARD `rescues`), `AbilityRules` (`charges(kind, difficulty)`, `canGuard`, `canUse`, `guardReady`, `gateRules`, `breachRules`), `RunState.guardedScene`, `caught` and `pickable`, `RunPhase.Choose(again)`, `Rescue(scene, optionId)`, `Lost` without `gambleFailed`, `MinigameMoments`, `Story.hasTimedGame`, `SnapshotPolicy` (no gate or breach draws), `RunConfig.TIME_BONUS_S`, `BreachConfigCore.MIN_TIME_S`.
  - App: `StoryDirector.useAbility` refuses a press the console doesn't allow (`ability_refused`); `GateDirector` and `BreachDirector` apply Mara's seconds (`bonus_s=`); the console's button, header and rescue row; the companion page; `dump_state` adds `guard=` and `caught=`.
- **Content, through the content editor:** Mara's kind is TIME, with no lines; Rook's rescue line is rewritten (Claude's draft). The frozen test copy was updated by hand (Mara only). The editor knows the new kinds: `kotlin_facts`, `validate` and `content_io`, the Companions and Stories pages, its README and tests.
- **Strings:** the card texts, "Stunt Double ready", the rescue lead-in, the HUD notices (plurals) and the book's guide items.
- **Deviations** (recorded in CLAUDE.md, "Companion abilities"): PRD D-10, D-11, F2, FR-03, FR-05, FR-06, FR-08, §6.3 and the ability texts.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `sh ./gradlew :core:test testDebugUnitTest`: 599 pass (`:core` 585, `:app` 14).<br>New or rewritten:<ul><li>RunEngineTest: Rook's call, catch and second deal; an unused and a spent use; Easy; Hard timeouts caught and never onto the caught card;</li><li>RunUiTest: the caught card face-up, out of play and undimmed; the button's readiness; none for TIME;</li><li>AutoplayTest: no caught pick; every move accepted with Rook called;</li><li>GateRunTest, BreachRunTest: every companion's loss ends the story, and neither draws;</li><li>RunEngineRestoreTest, AbilityRulesTest (the time helpers), MinigameRunTest (a game's loss never caught; the second deal without the game), BreachSimTest (an idle player still loses the 45 s hold), SnapshotPolicyTest, and the narration, music, creature, swing, display and content tests.</li></ul> | — |
| Content editor | Its suite: 249 pass (1 skipped, Windows only). `serve.py --check`: 0 errors, kinds REVEAL, GUARD, TIME | — |
| Build | Lint: 0 errors (39 warnings, as before). `check_apk.py`: ok | — |
| Emulator, the companion page | Rukul's Wrath: Rook's text fits its 3 lines; Mara's reads "Buys you 15 seconds in timed mini-games." The Sunlit Grove adds "This story has none." The guide page names Reveal, Guard and Time | `01_companions_rukuls_wrath.jpg`, `02_companions_sunlit_grove.jpg` |
| Emulator, Rook (The Sunlit Grove, seed 4242) | `ability` → `ability_used kind=GUARD charges_left=0`, the button "Stunt Double ready" (`guard=s1`). `choose s1-b` → `rescue … option=s1-b`, FLIP → RESCUE, no DANGER clip; `continue_ready by=time ms=2501`. Continue → CHOOSE with the trap face-up (`caught=s1-b`); no second `narration_play s1`. `choose s1-b` → `run_ignored`; `s1-a` → SAFE. Scene 2: `ability` → `ability_refused`; `s2-c` → DANGER → LOST | `03_rook_called.jpg`, `04_rook_takes_the_fall.jpg`, `05_rook_cards_again.jpg`, `06_rook_spent_loss.jpg`, `10_log.txt` |
| Emulator, Mara (Rukul's Wrath) | `gate start` → `gate_start time_s=105.00 bonus_s=15`, the HUD at 1:45 with "Lucky Vector bought you 15 more seconds." After a won gate and `s1-a`: `breach start` → `breach_start time_s=45.00 bonus_s=15`, the HUD at 0:45 with "Lucky Vector: the reinforcements come 15 s sooner." (Both from 4 m back, `*_tune ahead=4`, paused for the capture; tunings reset afterward) | `07_mara_gate_105s.jpg`, `08_mara_breach_45s.jpg` |
| Emulator, a lost gate with Rook | `gate_start time_s=90.00 bonus_s=0`; `gate lose` → DANGER → LOST, no `rescue`. No FATAL or ANR in any run; narration back on | `09_rook_gate_loss_ends.jpg` |

### Findings
- **F158. A run's first `gate_offer` can be `offered=false reason=loading`.** While the gate's models load (17 s on the emulator), DBG `gate start` is refused (`gate_rejected reason=not_offered`). A script should wait for `gate_offer offered=true`, as for `breach_offer`.

### Human checklist
- [ ] On the headset, call Rook and pick a trap: do "Stunt Double ready", the rescue row and the second deal read clearly?
- [ ] Play Rukul's Wrath with each companion: how the new odds feel, and whether Mara's 15 s is right in both games (`RunConfig.TIME_BONUS_S`).
- [ ] Read Rook's new rescue line (Claude's draft) in the content editor's Companions tab. Mara's name ("Lucky Vector"), backstory and line are still about luck; give her new copy there if you like.
- [ ] Mara's type label, "Time", is my pick; rename it if you prefer (`ability_kind_time`).

## The Last Word, phase 1: the rules (branch `feature/technomancer/last-word`, 2026-11-29)
Arcology Nine's mini-game at the end of scene 3, when the player faces the console. It's a word-deduction game in Nine's tongue: find the one word that shuts Nine down before you're fluent, then break the glass and pull the lever. Code name `stopword`. The playable prototype is private: claude.ai/artifact/8NktfkvGVPypn38xNfgRre.

### Human request and decisions (2026-11-28 to 2026-11-29)
- **Request:** a hacking game for Arcology Nine only, at the very end, at the console, built like Rukul's Wrath's games. The player guesses the correct sequence from the symbols in the video, and it disables the AI. Models through Blender at the project's quality, reusing what exists. UI from the story's look.
- **No new videos.** The existing clips are cut to fit: scene 3's clip is the offer, `s3-b` from 3.2 s (the slam) is the win, `s3-a` whole is the loss.
- **The player** breaks the glass and pulls the lever.
- **Rescues keep the game's own rule.** When you picked that, a rescue after a loss went straight to the ending. `main` changed the rule the day before ("Gentler companion abilities"): nobody rescues after a danger. So a lost game ends the story with every companion.
- **The tower goes dark** as the lever slams.
- **Start phase 1:** the rules in `:core`, with tests and simulated players. Nothing the player can see.

### Done
- **`:core` `minigame/stopword/`:**
  - **`StopWordBoard`:** a board drawn from the run's seed. One stop word and the false ones, each sharing a set number of places with it, any two differing in at least two.
  - **`StopWordGame`:** a pure step function. Two pinches speak a word, and the second counts no sooner than 0.35 s after the first. Also the scanner (once, strikes out two false words), a truth-teller (off by default), the glass (live until the stop word), and the lever (held down, it springs back when let go). It ends in WIN or LOSE. `StopWordClues` says which words the clues still allow.
  - **`StopWordPoses`, `Cables`, `CableCurve`, `Shards`:** everything that moves, from the state alone: Nine's eye, the cables and their links, the lever, the lamp and the beacon, the slam's dips, and the falling glass.
  - **`StopWordStaging`:** where the console, the lever and the scanner stand, and what the player sees in front of the screen.
  - **`StopWordTuning`:** the knobs for phase 4's DBG `stopword_tune`.
  - **`StopWordInfo`:** reads `nine_console.json` and `nine_glyphs.json`.
- **`StopWordConfigCore`:** every figure. The three levels are the prototype's. Arcology Nine is Normal: 12 words of 5 glyphs, 4 tries, no clock. Hard has 120 s.
- **Models** (made with the prototype, not in the app yet): `tools/blender/build_nine_console.py` writes the console, the lever under glass and a cable to `design/source/scifi-arcology-nine/nine_*`. `nine_glyphs.json` holds the 12 glyphs, traced from scene 3's clip.
- **Prototype page** (private, version 6): a loss ends the story for every companion, and Mara adds 15 s on Hard.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `.\gradlew.bat :core:test testDebugUnitTest`: 677 pass (`:core` 663, `:app` 14), 78 of them new.<br>New:<ul><li>StopWordBoardTest: 1,200 seeds a level; every board is fair and the stop word stands anywhere;</li><li>StopWordGameTest: the two pinches, refusals, scanner, glass, lever, patience, and the same run playing the same;</li><li>StopWordSimTest: the balance below;</li><li>StopWordPosesTest: cables per wrong word, links a pitch apart at every moment, no cable over the words, SP-09's 3 Hz, no shard or cable at the eyes;</li><li>StopWordStagingTest, StopWordTuningTest, StopWordFilesTest</li></ul> | — |
| Simulated players | 4,000 boards a level, share that finds the stop word:<ul><li>Easy: guessing 44.0%, careless 92.2%, deducing 99.0%, deducing and scanning 99.6%;</li><li>Normal: 31.3%, 87.9%, 98.5%, 99.1%;</li><li>Hard: 25.0%, 71.4%, 85.6%, 89.1%</li></ul>Within 2 points of the prototype's 20,000. A careless player ignores the clues on 35% of picks. Hard's clock isn't simulated | `docs/evidence/last-word/02_sim.txt` |
| Build | Lint: 0 errors, 38 warnings. `check_apk.py`: ok | — |
| Content editor | `serve.py --check`: passed (nothing in content changed) | — |
| Prototype page | In the browser pane: a lost game with Rook goes to the results, Mara's Hard clock starts at 135 s, no console errors | — |
| Emulator, headset | Not run: nothing to see yet | — |

### Findings
- **F159. The prototype's cables could hide the words' edges.** From 25 cm to the side, a reared cable's head crossed the outer 3 cm of the words. Its head now rears at 0.77 m to the side instead of 0.55 m. `theCables_neverHideTheWords` checks eyes 1.1 to 1.9 m high and 25 cm either way.
- **F160. A cable's links bunched up halfway through rising.** Its head passed its own neck, and two links came within 0.3 of their pitch. The head now swings over the neck (`CABLE_UNCOIL_M`), and the closest is 0.86.
- **F161. A lunging cable outran its links.** It grew past 26 links and would have floated free of its socket. It now whips straight, and up to 32 links are strung.
- **F162. My first measure of the pedestal left out its hoses.** They make it 0.72 m wide at the back, not 0.57 m. The lever stands at 1.44 m to the side, 5 cm clear of the console's body, instead of 1.38 m. The console's own hoses still run under it on the floor.
- **F163. Lint can crash when sources change while it runs.** One run died inside a lint detector while I was editing. The same run without edits passed.

### Deviations
- The room's lever stands 8 cm further right, 12 cm further back and turned 8° more than on the prototype's page, and the cables rear further out. The page keeps its own framing for a narrow camera.

### Not done
- Everything in the room (phase 2), the story slot, the cut clip and the fallback (phase 3), and headset tuning (phase 4).
- Mara's 15 s and Aldric's Truthsworn in the game are phase 3's, in `AbilityRules`. Truthsworn at the console (striking out one false word for his charge) is Claude's proposal.
- The models' triangles: the console has 46,286 and the lever 18,260. A cable's link has 636 and its head 576, so four reared cables add about 60,000. Together that is about twice PERF-06's 60,000 a story. Phase 2 measures it on the emulator and thins the links if it must.

### Human checklist
- [ ] Say whether Truthsworn should work at the console.
- [ ] Play the private page once more with the new loss (any companion's story ends), and say if it's too harsh for the last scene.
- [ ] Say when to start phase 2.

## The Last Word, phase 2: the console in the room (branch `feature/technomancer/last-word`, 2026-11-29)

### Human request and decisions (2026-11-29)
- **Request:** start phase 2: the console, the lever and the cables in the room.
- As Gatehouse Lockdown's phase 1 did, it's playable in a story's open room by a debug command. Phase 3 gives it scene 3.

### Done
- **Models, thinned:** the hoses, the bolts and the cables have fewer triangles, at the same shapes and textures.

| Part | Phase 1 | Now |
| --- | --- | --- |
| Console | 46,286 | 38,252 |
| Lever | 18,260 | 16,096 |
| Four reared cables | about 60,000 | 25,760 |
| Together | about 125,000 | 80,108 |

  Gatehouse Lockdown's models have 68,385. A cable's links are now two pieces: one in three carries a band of light. The pedestal's lamp has a material of its own, so the app lights it apart from the beacon. The models are in `assets/minigame` (5.5 MB) with `stopword.json`, which names the nodes, the lights and the gesture boxes.
- **`StopWordRenderer`:** stands the console, the lever's pedestal and the four cables under one holder, fading in and out. Each frame it copies the pose onto the models: every cable's links and head, the lever, the pane or its 49 shards, the lamp (red, then green, then dark), the beacon and the console's lights. A blue ring marks the glass and then the lever. A cable lying still costs nothing.
- **`StopWordScreen`:** Nine's screen, drawn on the console's own: Nine's eye, the words, their pips, the answer line, and the bars it breaks up in. Every mark is in Nine's tongue.
- **`StopWordHud`:** the scanner over the screen: fluency, tries, Hard's patience, what to do next, Scan, Pause and Exit story.
- **`StopWordDirector`:** the lifecycle is `MinigameMachine`'s, as the gate's is. It minimizes the window, stands the console, steps the game, holds the end (1.65 s for a win, 2.1 s for a loss) and brings the window back.
- **Gestures:** a pinch chooses a word and another speaks it. A press breaks the glass or uses a pad, and holding the lever brings it down.
- **Sounds:** eight placeholders (`PH_stopword_*.wav`), each from where it happens.
- **DBG:** `stopword`, `stopword_input`, `stopword_tune`; `dump_state` adds three fields. They're in CLAUDE.md, "The Last Word".

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `.\gradlew.bat :core:test testDebugUnitTest`: 690 pass (`:core` 676, `:app` 14), 91 of them The Last Word's. New: StopWordViewTest; StopWordFilesTest over the real models (nodes, lights, targets, triangles); the words' panel and the glass in StopWordStagingTest; the sounds in ObjectSoundPlanTest | — |
| Build | Debug APK builds. Lint: 0 errors, 38 warnings, as before. `check_apk.py`: ok, 253 files stored, no LFS pointer | — |
| Blender | The thinned models rendered beside each other, at the room's spots | `docs/evidence/last-word/03_thinned.jpg` |
| Content editor, sounds | `serve.py --check`: passed. `gen_placeholder_sfx.py --self-test`: ok | — |
| Design-style check | Not run: it comes with `pico-cli setup`, which isn't used on this machine. Sizes and colors are in `StopWordConfig` | — |
| Headset, first game (the human's, DBG `stopword start`, Normal, 2026-11-29) | Installed over the build that was there (`--replace`). Models loaded in 2.3 s, the window hid, both panels hung. Words were pinched, chosen and spoken, the scan struck two, and all four cables and the lunge ran: 69 s at **88.5 fps**. A loss on the fourth word; the window came back. No crash. The stop word, the glass and the lever weren't reached | `docs/evidence/last-word/04_headset_log.txt` |
| Emulator | **Not run** | — |

### Findings
- **F164. A glance can't light the glyphs.** PICO handles hover itself and doesn't tell the app where the player looks, so the shared glyphs light once a word is chosen. The first of the two pinches now does what a glance did in the prototype.

- **F165. The player's eyes were at 0.78 m.** The staging is checked from 1.1 m up. From 0.78 m the scanner's middle is a meter above the eyes and 1.5 m away, about 34° up. Either the player sat low or the Stage's floor was off.
- **F166. The first player guessed after the first clue.** The scan and the first wrong word left three words that could be the stop word (5, 7 and 8). The next two spoken, 2 and 6, were ones the clues had ruled out, and so was the last. The clue stays only as pips, and after 4.5 s the scanner's line goes back to the opening one.
- **F167. The window went to the background 1.2 s after it came back,** and was closed 9 s later (`run_abandoned reason=window_closed`). The log doesn't say whether the player did it.

### Deviations
- Shared glyphs light on choosing, not on looking (F164).
- The scanner is 4 cm higher and has room for three rows.
- A cable has a band of light on every third link instead of every link.

### Not checked
- How the words read at 1.5 m, and the panels' size: a room panel is taken as 1 mm a dp, as the other HUDs are (`words_scale`, `hud_scale` move them).
- The frame rate with four cables up: about 110 pieces move each frame, 130 in the lunge.
- Whether the ray finds the pads, the pane and the lever, and whether the pane's target hides the lever's once it's broken.
- The emission of the lamp and the beacon on PICO's tone mapping.

### Human checklist
- [ ] Say whether I may run it on the emulator (`PICO_6.1`).
- [ ] On the headset: begin Arcology Nine, wait for the room, then `stopword start`. Check the words' size, the two pinches, the lever, the cables, and the comfort of the loss.
- [ ] Say when to start phase 3.

## The Last Word, phase 3: floor 999, in the story (branch `feature/technomancer/last-word`, 2026-11-29)

### Human request and decisions (2026-11-29)
After the first headset game:
- "The game was very good", but it wasn't offered at floor 999. Rewrite the options so the last chapter leads to it.
- It "crashed saying the rendering was too much": find out why.
- Nothing says why the glass can be broken and the lever pulled: there should be a cut before it.
- Extend the story there, for more context. New audio is fine, new videos aren't. Make the audio with Eleven v4.

### Why it stopped (F168)
- **It wasn't a crash.** The app's process went on. PICO OS's `MixedSpaceF2Policy` put up a graphics warning (`signal=low_fps`, dialog `gpu_warning`) 1.1 s after the window came back, and froze the window. It closed 9 s later (`window_closed`), probably from the dialog.
- **Graphics time a frame,** against the 11.1 ms of 90 Hz (the runtime's own `PxrMetric`):

| Moment | Average | Worst |
| --- | --- | --- |
| The room and the window, before the game | 9.7–10.4 ms | 12.1 ms |
| The game, up to two cables | 10.5–10.6 ms | 14.5 ms (as it started) |
| Three or four cables and the lunge | 11.9 ms | 12.8 ms |
| The window back while the console faded | 11.8 ms, 20 late frames that second | 12.0 ms |

- **What fills the room:** the story's two props have 101,807 triangles (PERF-06 allows 60,000 a story, 10,000 a prop). `scifi_towe` alone has 76,005.
- The policy only watches while the room and the window both show, which is why the warning came then and not mid-game.
- **Fixes:**
  - the console fades out in the hold's last 0.75 s, before the window returns, and its cables go at once;
  - a cable's piece is two links, so it takes half the draw calls (a reared cable: 13 pieces, 5,484 triangles);
  - the lunge stops 0.8 m from the eyes instead of 0.45 m, so it covers less of the view;
  - the props without a display aren't drawn while the game is on, and come back 3.5 s after it.
- The share of each part wasn't measured apart. The fix has to be seen on the headset.

### Done
- **The story (Claude's draft, through the editor's save):** scene 3's safe option is "Search the console for a way to stop Nine", with a new outcome, hint and shot brief. Its old outcome is the console's win, word for word. The offer (309 characters) says why the glass is live. The cut (345) says Nine is stunned, the glass is dead and the shutdown is armed.
- **The run:** `RunPhase.Console`, `ConsoleCut` and `ConsoleWon`; `RunAction.ConsoleEnded`; `StoryConsole`, its limits, clips and validation.
- **The game in two parts,** with the cut between them in the window. The beacon is now the alarm: quiet until the shutdown is armed, as in the clip. The lamp still goes from red to green.
- **The tower goes dark** as the lever slams, the decision of 2026-11-29.
- **Clips:** five, cut from the story's own. `tools/clip_cut.py` copies them losslessly. The win's re-encode differs from the original by under 1 of 255 on average in five frames. Four were re-cut the same day (below, "The last chapter's clips").
- **Voice:** `s3-b.mp3` became `console-win.mp3`, whose text it reads. The new `s3-b`, `console-offer` and `console-cut` were made on 2026-11-29 with Eleven v4, the Voice Library's "David - Audiobook & Documentary" and ElevenLabs' `old_radio` filter (the human named the voice and the filter; the preset is Claude's reading of "radio filter"). The story's 11 older tracks have that voice and that narrow radio shape. Measured against them, the new tracks are as close as they are to each other (0.19, 0.25 and 0.30, against a median of 0.19 and at most 0.33); `console-cut`, the urgent one, is 1.7 dB louder than the loudest of the others. The human heard them in the headset game and had no complaint.
- **`s2-a`'s text follows its voice** (the human's request, 2026-11-29): the recorded voice speaks the signature last, so the text now ends "Signed with a company badge number." The voice is unchanged.
- **Content editor:** The Last Word card, validation, shot list, facts and README.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | `.\gradlew.bat :core:test testDebugUnitTest`: 709 pass (`:core` 695, `:app` 14). New: ConsoleRunTest (12), ConsoleContentTest (6) | — |
| Build | Debug APK builds. Lint: 0 errors, 38 warnings, as before. `check_apk.py`: ok, 259 files | — |
| Content editor | Suite: 252 pass. `serve.py --check`: passed, with the triangles warning above | — |
| Clips | `clips.py check --story scifi-arcology-nine`: 14 final, 0 errors. Warnings: the cut clips are shorter than the shot list's 6 s | — |
| Voice | `gen_voice.py --self-test` and `--check`: ok, 3 tracks match the console's words | `docs/voice/scifi-arcology-nine.json` |
| Headset | The warning's log, from phase 2's build | `docs/evidence/last-word/05_gpu_warning.txt` |
| Headset, phase 3 | Played once on Normal and won, words and lever; "This is excellent!" One wrong word. **No graphics warning.** The window came back at 10.7 ms (after the words) and 9.5 ms (after the lever) of GPU time a frame, with no late frames; the words ran at 87.8 fps and the lever at 88.5. A game with three or four cables hasn't been played since | `docs/evidence/last-word/06_headset_phase3.txt` |
| Emulator, phase 3 | **Not run** | — |

### Deviations
- A story's console is a new block beside the gate and the breach; PRD FR-06, FR-15, D-04, §6.2 and §6.5 don't have it.
- `s3-b` and `console-offer` use the first part of `s3-a`, which the losing answer plays whole. `console-offer` and `console-cut` show parts of `s3` again, closer up.
- `s1` is 13.3 s long (the human's request), past the shot list's 10 s: a warning.
- The re-cut clips are 11 to 14 Mbps; the originals are about 10.

### Human checklist
- [x] Listen to the three new voices in the game (2026-11-29; no complaint about them).
- [ ] Read the drafts in the content editor's The Last Word card.
- [x] On the headset: play through floor 999. No warning in one game (2026-11-29).
- [ ] Lose a game on the headset: do four cables and the lunge bring the warning back?
- [ ] Say whether `scifi_towe` may be thinned from 76,005 triangles (sergio-nnz's prop).
- [ ] Say whether Truthsworn should work at the console, and whether the scanner should spell out the clue.

## The Last Word: the last chapter's clips (branch `feature/technomancer/last-word`, 2026-11-29)

### Human request (2026-11-29)
- "The video cuts don't look all that good. Can you please make sure to make the most out of them?" It's mainly the state with "Nine knows the word is in there" and the one before it. "Make the whole flow of them make more sense."
- Floor 9's video feels too quick: slow it down by 25%.
- `s2-a`'s text: move "signed with a company badge number" to the end, as its voice says it. No new voice.

### What was wrong
- All of floor 999's footage starts on the same frame, so `s3-b` and `console-offer` each jumped back to it.
- Both lasted 2.5 s, then held a still through 15 to 20 s of voice, and `console-offer` repeated half of `s3`.

### Done
- **`s3`** (6.7 s, was 5): the console wakes, on to the lever, stopping before its alarm, which the cut brings.
- **`s3-b`, the search** (7.0 s, was 2.5): it opens framed where `s3` ends. The hand reaches, the touch sends out its wave, and lines of writing fill the screen as the view closes in: the "last report".
- **`console-offer`** (9.2 s, was 2.5): the same take goes on. Nine's line floods over the report ("it has buried it among its own") and the view draws back to show the cables rising, and stops before they take the hands. Then the lever under its glass, then Nine's open eye.
- **`console-cut`** (8.9 s, was 5): it opens on that eye, which shrinks shut (its opening, backwards), then dissolves to the lever and its alarm.
- **`s1`, Floor 9** (13.3 s, was 10): the whole clip at 75% speed.
- **Slow motion:** real in-between frames from optical flow. Tested by rebuilding real frames left out (twice the real gap) in 33 places: 2 to 13 dB better than blending in 31, level in one (the fastest whip pan) and 1 dB worse in one (the burst's flash). Where the two warped neighbours disagree too much (3.5% in `s1`, where the whip pan bent the scanner in the hand; 6% elsewhere), the nearer real frame is kept: 8 of `s1`'s frames.
- **Colours:** seven of the new clips' real frames differ from the originals by 0.8 to 1.3 of 255 on average, with no shift.
- **Shot briefs** for `s3-b`, the offer and the cut, through the editor. Thumbnails for all five.
- **`s2-a`'s text** ends "Signed with a company badge number." Its voice is unchanged.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Tool | `build_arcology_clips.py … self-test`: ok | — |
| Clips | `clips.py check --story scifi-arcology-nine`: 14 final, 0 errors; only `s1`'s length is outside its range | `docs/evidence/last-word/07_clips.jpg` |
| Unit tests | 709 pass (`:core` 695, `:app` 14) | — |
| Build | Debug APK builds (758 MB). Lint: 0 errors, 38 warnings. `check_apk.py`: ok, 262 files; it holds the five clips and the moved text | — |
| Content editor | Suite: 252 pass. `serve.py --check`: passed. `gen_voice.py --check`: ok | — |
| Headset | Played with Rook on Normal, in one process; "Awesome":<ul><li>a first run lost on scene 2's losing choice;</li><li>a second run won, words and lever, with two wrong words and two cables.</li></ul>Every re-cut clip prepared in 0.2–0.5 s and played to its end. **No graphics warning and no crash.** Floor 999 ran at 90 fps by the runtime's count, 9.6 to 10.0 ms of GPU time a frame and 12.3 ms at worst. The window came back with no late frames, at 9.7 ms (after the words) and 9.9 ms (after the lever). The game's own count was 87.7 and 87.8 fps | `docs/evidence/last-word/08_headset_clips.txt` |
| Emulator | **Not run** | — |

### Findings
- **F169. The console's and the tower's hum can fail to start.** `object_sound_missing name=a9_hum reason=prepare_failed` came three times in this session and once in each of two earlier ones. The tower's hum missed on its second standing in the same process, and then the console's in that same room. Other sounds kept playing.
  - It's `main`'s `ObjectSounds` (unchanged here): `entity.prepareAudio` gave no controller and nothing tries again. `fireball_flight` failed the same way on 2026-11-23 ("Ballista mini-game: the bolts and their rack", "Seen in passing").
  - The cause isn't known, and it isn't fixed here.

### Human checklist
- [x] Watch floor 9 and floor 999 through on the headset (2026-11-29: "Awesome").
- [ ] Play a game with three or four cables: none has been played since the graphics warning's fixes.

## Room mesh off by default (branch `sergio/vibelab-submission`, 2026-12-02)
The human's report from the headset: the room's scene mesh (Room occlusion, 2026-11-18) hid the mini-games' interactable parts and HUDs, which hurt play. Their decision: turn it off for now and keep the code.

### Done
- **`RoomMeshConfig.MODE`** is `RoomMeshMode.OFF` (was `OCCLUDE`). `RoomMeshSettings()` starts from it, so `RoomOccluder.set` finds nothing to change when a room opens:
  - PICO's mesh tracking never starts;
  - `room_occluder.bundle` isn't loaded;
  - no mesh entity is built, and nothing hides the room's content.
- **Still available:** DBG `room_mesh occlude` (or `wire`) turns it back on for testing, and `room_mesh off` stops it. The user's hands still draw in the room (`RoomConfig.UPPER_LIMB`).
- **CLAUDE.md** says so in Room occlusion and the `room_mesh` command.
- **`docs/SUBMISSION.md`:** the description no longer says real furniture can hide the props (439 words now), and the MR note says the mesh is off.
- **The 1.0.0 release APK** in the submission is rebuilt from `bf77da2` with the mesh off (SHA-256 `4910b4d9…cf08a0b9`), and fields 2 and 18 point at it.

### Checks
| Step | Result | Files |
| --- | --- | --- |
| Unit tests | 709 pass, 0 failures | — |
| Build | Debug APK builds (752.7 MB) | — |
| Emulator, mesh off | Rukul's Wrath begun with DBG: the room opens in Full Space, `room_mesh=off,furniture,-,0,0/0`. No `room_mesh` mode, state, bundle or anchor event, so tracking never started. Gatehouse Lockdown starts, and the whole gate draws over the simulated bedroom | `docs/evidence/mesh-off/01_gate_mesh_off.jpg`, `03_checks.txt` |
| Emulator, the switch | DBG `room_mesh occlude`: tracking starts, the bundle loads, 48 anchors and 35,306 occluding triangles of 96,358 in 30 s, and the room's lamp draws in front of a bell tower. DBG `room_mesh off`: tracking stops, 0 anchors | `docs/evidence/mesh-off/02_mesh_on_lamp_hides_tower.jpg`, `03_checks.txt` |
| Release | `assembleRelease` at `bf77da2`: 1.0.0, not debuggable, v1 + v2 with the release key, `check_apk.py` ok. It installs and launches on the emulator (window in 6.1 s) with no crash, ANR or app error | — |
| Headset | **Not run** | — |

### Human checklist
- [ ] On the headset, play Gatehouse Lockdown, Hold the Gate, the ballista and The Last Word: no part or HUD should be hidden now.
