# Adventio — Progress

PRD: docs/PRD.md (v1.5, saved unchanged on 2026-10-12). Evidence: docs/evidence/phase-N/.

| Phase | Status |
| --- | --- |
| 0 — Environment & scaffold | Done on the emulator (2026-10-12); human device steps pending |
| 1 — Spatial shell & playback probe | Not started |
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
- **K4.** The mockups (claude.ai design link) need a claude.ai sign-in in the browser pane, or an export into docs/ui/mockups/, before the Phase 1 UI work.
- **K5.** The emulator watcher started from Claude's shell may end with that Claude session. Restart it with the CLAUDE.md command.

### Inputs needed
- **Before Phase 1**
  - Placeholders: either supply the Phase 1 files listed in docs/placeholder-assets.md (2 probe clips and 11 prop GLBs), or approve installing Python 3 and ffmpeg.
  - Access to the mockups (K4).
- **Before Phase 2:** `docs/content/genres.json`, `companions.json` and the other 5 stories, plus the v1.5 `docs/video/shotlist.csv` (89 rows, including `fantasy-sunlit-grove`).
- **Hardware:** a PICO Space Pro or remote testing (D-26).

### Human device checklist (PICO Space Pro)
- [ ] If no PICO Space Pro is available, ask PICO for a device or remote testing (SOW §4.4) and record the expected date here; the device steps below wait for it.
- [ ] Record the headset's PICO OS build and display refresh rate in CLAUDE.md.
- [ ] Record whether controllers are available for testing.
- [ ] Install the debug APK on the headset with `pico-cli app install app\build\outputs\apk\debug\app-debug.apk --replace -d <device>` and launch it; the template window appears.
