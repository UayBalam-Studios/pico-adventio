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
| Python | not installed (deferred; see docs/placeholder-assets.md) |
| ffmpeg / ffprobe | not installed (deferred) |
| Git LFS | yes (3.4.0); `git lfs install --local` done; patterns in .gitattributes |

Window size unit: dp. The manifest's `pico.spatial.windowcontainer.defaultsize` is read with `pico.spatial.windowcontainer.defaultsize.unit` = `dp` (template default 1080x640).

Emulator video, per the 6.1 knowledge base ("Understand the differences between the PICO Emulator and the actual device"): the emulator doesn't support 8K or HEVC video. H.264 is not listed, so 720p H.264 is expected to play there. The Phase 1 probe confirms it (D-07, R-02).

To be recorded later:
- METERS_PER_DP: <recorded in Phase 1>.
- Video SOURCE_MODE and HOLD_MODE: <recorded in Phase 1>.
- TheaterConfig.SCALE and the probe answers (front/behind/lit/hold): <recorded at the start of Phase 2 from the Phase 1 human checks>.
- PicoTheme type-role mapping: <recorded in Phase 1>.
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

**Tools.** Python is `python` (or `py -3`) on Windows, not `python3`.
- Placeholder props: `python tools/gen_placeholder_props.py --out app/src/main/assets/props` · `python tools/gen_placeholder_props.py --self-test`
- Clips: `python tools/clips.py shotlist [--self-test]` · `python tools/clips.py probe` · `python tools/clips.py placeholders --story <id> | --companions | --all` · `python tools/clips.py check --all [--report <path>]`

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
- Debug input (debug builds, from Phase 1): `pico-cli shell am broadcast -a com.uaybalam.adventio.DEBUG -p com.uaybalam.adventio --es cmd <cmd> --es arg '<value>'`. docs/PRD.md writes this as "DBG <cmd> [arg]". Confirm the quoting in Phase 1.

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
  - Content in `assets/content/` is copied from docs/content/ and only edited to fix a validation failure (logged).
  - Clip names and lengths come from docs/video/shotlist.csv. Final clips replace `PH_` clips under the same names and must pass `tools/clips.py check`.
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
