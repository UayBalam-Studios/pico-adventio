# Adventio — PRD v1.5
> Human: open Claude Code in an empty repo folder and paste this whole document once. If this PRD has UI references, copy docs/ui/ into the folder first. This PRD also ships its launch content and clip shot list: copy docs/content/ and docs/video/ into the folder too. In later sessions, say: "Continue with the next phase in docs/PRD.md."

## 0. How to execute this PRD (for Claude Code)
1. First session:
   - If docs/PRD.md doesn't exist, save this document there unchanged.
   - Create docs/PROGRESS.md with every phase marked "not started".
   - Run `pico-cli doctor --agent-tool claude-code --project "$(pwd)" --platform spatial --format json`.
   - If the CLI is missing, or the setup-owned checks (plugin installation, project context linkage, MCP resolution) don't pass, do Phase 0 Part A and stop. Otherwise, start Phase 0 Part B.
2. Later sessions: read CLAUDE.md (once it exists), docs/PROGRESS.md, and the next incomplete phase in docs/PRD.md. Work on that phase only.
3. Before coding: restate the phase goal, list the files you'll create or modify, and flag anything ambiguous. Proceed unless something blocks you.
4. Don't add dependencies, change the SDK, Kotlin, AGP, or Gradle versions, add manifest permissions, or break public APIs from earlier phases unless the phase says to. If it's unavoidable, explain why in docs/PROGRESS.md.
5. The PICO Spatial SDK is pre-1.0. Before using any SDK API, confirm it in the installed PICO knowledge base (PICO Skills, MCP docs, API reference, samples) for the version pinned in CLAUDE.md. If it isn't there, stop and report. Never substitute APIs from Meta's Spatial SDK, Android XR (Jetpack XR), or visionOS, even when the names look alike.
6. Use the PICO CLI for the emulator, install, launch, logs, screenshots, recording, and profiling, through its Skills and MCP or the commands recorded in CLAUDE.md. Don't guess subcommands; check `pico-cli <command> --help`.
7. To finish a phase:
   - Build, and get the unit tests passing.
   - Install and launch on the emulator, and run the phase's Emulator verification.
   - Save the screenshots and log excerpts to docs/evidence/phase-N/, and confirm the logs show no crash or ANR.
   - Update docs/PROGRESS.md (what's done, deviations, known issues).
   - Print the Human device checklist, and stop.
8. If a newer PRD version is pasted: replace docs/PRD.md, log the new version in docs/PROGRESS.md, and list which completed phases the changes affect before continuing.

## 1. Product summary
**Pitch:** Adventio is a choose-your-own-adventure game for PICO OS 6. You pick a difficulty, a companion, a genre and a story; a floating theater screen plays every scene as video while you choose one of three paths, and one of them ends your story unless your companion can save you. Story props stand around the screen in 3D. Every video and thumbnail ships inside the app, so it plays offline; there are no accounts and no online services of our own.

**Design pillars:**
1. Every choice picks the next scene. Each of a story's nine options has its own clip, so the screen always shows what you just chose.
2. Text carries the game. Narration and choices live on the console; video never blocks the story, and a missing or failed clip falls back to its thumbnail.
3. Your companion matters. Three companions, three ways to win: see the trap (Reveal), take the hit for you (Guard), or bet on it (Gamble).

**Target user:** PICO owners who like narrative games and short sessions; people giving PICO OS 6 demos.
**Use context:** seated on a couch or at a desk; a story takes 3–5 minutes.
**Session pattern:** 1–4 stories per session; quick retries after a loss.
**Spatial form:** Shared Space only. Launches into a Planar LobbyWindow (menus). "Begin story" opens a second Planar WindowContainer, TheaterWindow: a 16:9 video panel, a console with the narration and the three choice cards, and 3D props standing in transparent side wings and in front of the screen's lower corners, all inside one window. No volumes and no Full Space.
**Reality:** virtual content over passthrough; no MR features (no planes, anchors or scene mesh).
**Input:** gaze + pinch (default); controller ray + trigger; keyboard/mouse as the system pointer. All interaction is 2D UI; props and the video panel take no input.
**Delivery target:** a store-ready build by 25 October 2026 (Statement of Work v0.3, "Adventio — Included in M1"). Phases are sized for one session each, 12–25 October.

## 2. Assumptions & decisions
- D-01 Title "Adventio", tagline "Pick the next scene!". applicationId and namespace `com.uaybalam.adventio`, log tag `Adventio`. The applicationId is permanent after the first Developer Console upload.
- D-02 Scope is the SOW's Adventio M1 list: the lobby flow (title, difficulty, character, genre, story); the theater window (video screen, narration console, three choice cards, pause, restart, exit); the game rules (3 scenes, 3 choices, one losing; abilities, rescues, results, retries); bundled video and thumbnails for every story scene; 3 characters, 6 stories and their props; progress, settings and resume on the headset with text size and reduce motion; a store-ready build with an entitlement check and achievements; marketplace materials. Excluded: accounts, cloud saves, an online story database, voice-over and in-app purchases; also live or generated video at runtime, any network service of our own, Full Space, haptics and text-to-speech.
- D-03 Shared Space, two Planar windows (D-18 sizes). PICO's SpatialVideo sample renders a video panel entity inside a Planar window's SpatialView (0.25 m behind the window plane), so the video panel and the props live in the theater window's own SpatialView and move with it.
- D-04 Video is pre-rendered and bundled: 89 clips. Each story has 14 (intro, three scene clips, one clip per option ×9, epilogue); the companions have 5 (a presentation clip each, a rescue clip for Rook and Mara). Every clip has a first-frame JPG thumbnail. Clip spec, names and lengths: §6.5. `docs/video/shotlist.csv` lists every clip with its asset path, beat, loop flag, target length and a shot brief. The studio produces the final clips with any tool (for example rendered offline with an AI video model) outside this repo; Claude Code generates `PH_` placeholder clips with ffmpeg so missing video never blocks a phase.
- D-05 Playback uses the Spatial SDK's `CypressMediaPlayer` with a `VideoPlayerComponent` on a `MeshResource.createVideoPanel` mesh and a `VideoMaterial`, as PICO's SpatialVideo sample does. One player and one panel entity per theater, sitting behind the transparent 2D screen region. The sample plays an HTTPS URL; how the player opens a packaged clip (an asset URI, an asset file descriptor, or a copy in `filesDir`) is probed in Phase 1 and recorded as `VideoConfig.SOURCE_MODE`.
- D-06 Video never gates the run. Loop clips (intro, scene, safe outcome, epilogue, presentation) loop; once clips (danger outcome, rescue) play once and hold their last frame; the loss keeps the danger clip and fades it to black. While a clip prepares, its thumbnail covers the panel. A clip that is missing, errors or doesn't prepare in time leaves its thumbnail up as a still, and the story continues.
- D-07 Emulator: PICO's sample notes that some emulator hosts report end-of-stream through `onError` and tear the pipeline down. ClipPlayback treats an error after playback started as completion and reloads before looping. If the emulator can't decode video at all, emulator runs switch to `PosterVideoBackend` (thumbnails only) and video acceptance moves to the headset.
- D-08 Game rules from the brief: 3 scenes per story, 3 options per scene, exactly one losing. Option order is shuffled per run with the run's seeded RNG, so screen position never reveals the answer.
- D-09 Difficulties, all available from the start: EASY (ability charges 2, scene hints shown), NORMAL (1), HARD (1, plus a 20 s decision timer; on timeout a random option is chosen).
- D-10 The SOW's "characters" are the companions. Three ship, all available from the start: Sir Aldric (REVEAL), Rook Alvarez (GUARD) and Captain Mara Quill (GAMBLE), one per ability kind. There are no companion unlocks; achievements are the progression hook (D-14).
- D-11 Rescue follows the brief's flow diagram: losing pick → DANGER beat (the losing outcome text and the option's clip) → if GUARD has a charge, or GAMBLE has a charge and wins its roll → RESCUE beat ("Or so you thought — {name} came to your rescue with {ability}." + the rescue line, over the companion's rescue clip) → next scene; otherwise LOST.
- D-12 Launch content: genres Fantasy, Sci-Fi and Action, two stories each: The Sunlit Grove, The Glass Wyrm's Pass, Red Dust Relay, Arcology Nine, The Night Express, Avalanche Run. Content ships as JSON assets behind a `ContentRepository` interface. docs/content/ was validated on 2026-10-12 (6 stories, 3 companions, 89 clip briefs, longest brief 347 characters). Claude Code copies it into assets unchanged; a validation failure is fixed in the smallest possible edit and logged in PROGRESS.md.
- D-13 Each scene's `hint` shows on EASY only. (The hint-giving companions were cut with the roster.)
- D-14 Six achievements (§6.11) are evaluated on the device by a pure `AchievementPolicy`, stored in `progress.json`, and from Phase 6 reported to PICO platform services. Release builds run PICO's entitlement (purchase) check at launch (Phase 6). The platform-services SDK for native PICO OS 6 apps is OQ-01.
- D-15 Languages: English and Simplified Chinese (SOW §9.1). UI strings live in `values/` and `values-zh-rCN/`; story, companion, genre and achievement text comes from the base content plus `content/l10n/zh-Hans/` overlays. Shot briefs stay English (players never see them). The app follows the system locale; Settings → Language overrides it through the platform's per-app locale API. Claude Code drafts the Chinese in Phase 4 and a native speaker reviews it (OQ-02).
- D-16 Props: each story lists up to 6 catalog assets in 6 named slots around the screen (SP-05). The catalog has 10 assets; placeholder GLBs come from `tools/gen_placeholder_props.py` (`PH_` prefix); final art drops in under the same ids without `PH_`.
- D-17 Prop positions are dp offsets from the screen's bottom-center plus z in meters; heights are in dp. Phase 1 records `METERS_PER_DP` (from the SDK's physical length converter) and converts at runtime.
- D-18 TheaterWindow 2640×1460 dp (the width of PICO's SpatialVideo sample window): screen region 1600×900 dp (16:9) top-center; console 1600×528 dp below it with a 32 dp gap; transparent 520 dp wings left and right for props. The video panel entity matches the screen region and sits at `TheaterConfig.VIDEO_Z_M = −0.02` m. Fixed world scale; material background off; one `TheaterConfig.SCALE` factor (1.0) tunes the whole window if the device check finds it too big or small. LobbyWindow 1440×900 dp, default world scale.
- D-19 Lobby navigation is a pure back stack (`LobbyNav` in `:core`) rendered with `when`; no navigation library.
- D-20 Local data only: `filesDir/progress.json`, `filesDir/run.json` (resume snapshot), SharedPreferences `adventio_prefs`. The app has no network code and requests no network permission; Phase 6 adds only what PICO's platform SDK documents as required.
- D-21 Art: optional bundled PNGs under `assets/art/` for companion portraits and genre cards; story cards and Now Playing use the story's intro thumbnail. Anything missing falls back to procedural placeholder art (UI-13). The studio supplies final art (SOW §4.1).
- D-22 SpatialView coordinates: origin at the SpatialView's center (confirm in Phase 1), +x right, +y up, +z toward the viewer, meters.
- D-23 Reduce-motion setting: card flips become crossfades and the beat-to-beat text and thumbnail fades shorten to 0 ms. Clips keep playing (they use only steady or slow camera moves, §6.5).
- D-24 UI references: the three images from the concept brief are in docs/ui/ (§6.7). In the Director diagram, the "API" box is now the bundled `ClipLibrary` and "VideoRenderer" is the video panel. Numbers in this PRD win over pixels.
- D-25 Binary assets: if `git lfs` is installed, Phase 0 tracks `app/src/main/assets/video/**` and `*.glb` with Git LFS. Otherwise final clips aren't committed until LFS is set up (placeholder clips are small) and PROGRESS.md says so.
- D-26 Hardware: PICO Space Pro may arrive late (SOW risk 5). Emulator evidence comes first; the human device checklists run when hardware is available, and PICO is asked for a device or remote testing.
- D-27 No haptics, no text-to-speech and no voice-over.
- D-28 Store-ready means a signed release build plus materials ready for PICO Store submission (icon, screenshots, video, store description, privacy text, in English and Chinese), not a published listing.

## 3. User flows
**F1 First story**
1. The user opens the app. LobbyWindow shows the Title screen: the title, the tagline "Pick the next scene!", Play, Settings, and the stats line "Stories won 0 of 6 · Achievements 0 of 6".
2. Play → Difficulty: three cards (Easy, Normal, Hard) with their rules. The user picks one.
3. Companion: three tiles in a row and a detail pane (portrait, name, title, personality, equipment, ability with its effect at the chosen difficulty, backstory). The user taps a tile, reads, and taps "Choose {name}".
4. Genre: three cards (Fantasy, Sci-Fi, Action) with taglines and "n of 2 won".
5. Story: two cards with the story's thumbnail, title, logline and a completion badge. A bottom bar summarizes "Normal · Sir Aldric · Fantasy" with "Begin story", enabled once a story is selected.
6. Begin story → TheaterWindow opens next to the lobby; the lobby switches to Now Playing. The console shows the story intro; the screen shows the intro thumbnail, then the intro clip starts and loops. Props fade in around the screen.
7. Continue becomes active after 4 s. Continue → the companion beat ("Sir Aldric is with you…") over the companion's presentation clip.
8. Continue → Scene 1: the situation text (plus the hint on Easy) over the scene clip; after 2.5 s the three option cards activate. The user picks a card; it flips (0.9 s).
9. A safe pick shows its outcome line over that option's clip; Continue → Scene 2, and so on.
10. After Scene 3: the epilogue text over the epilogue clip. Continue → Results: "You win: The Sunlit Grove", a banner for each achievement earned in this run, and Play again · Choose another story · Lobby.

**F2 Rescue:** a losing pick → the card flips to "A losing choice" and the console shows the losing outcome text for 3.5 s over the option's danger clip → if the companion can rescue: "Or so you thought — Rook Alvarez came to your rescue with Stunt Double." plus his rescue line over his rescue clip, and Continue → the next scene. GAMBLE companions roll first: a win → rescue; a loss → their fail line, then Lost.

**F3 Loss and retry:** Lost → the danger clip holds and fades to black over 2 s while the console shows the losing outcome and "Your story ends here." with Try again (same story, companion and difficulty; new seed), Change companion (closes the theater, lobby at Companion), Choose another story (closes the theater, lobby at Story) and Lobby.

**F4 Video problems:** a clip that is missing, fails to prepare within 3 s or errors shows its thumbnail as a still; with no thumbnail either, the screen shows the genre backdrop with the story title. Players see no error text; debug builds add a "Clip missing: {id}" chip. The story always continues.

**F5 Pause and exit:** the Pause button (console, top right) → pause menu over the console: Resume, Restart story (tap twice to confirm), Exit story (tap twice). Pausing freezes the video, timers and Hard's countdown. The lobby's Now Playing screen offers "End story" (tap twice) too.

**F6 Interruptions:**
- Theater backgrounded (headset off, app minimized): the run and the video pause at once. On return they resume where they were, unless the user had paused first (then the pause menu stays up).
- TheaterWindow closed with its system close control: the run is abandoned and the lobby returns to Story select. From Phase 3 the run is kept as a resume snapshot.
- Process death mid-run (Phase 3): the next launch shows "Resume: {story} — Scene n of 3" on the Title screen; Resume reopens the theater at the start of that scene with the same companion, difficulty, charges and option order.
- LobbyWindow closed while the theater is open: Phase 1 records the platform behavior; the theater keeps working on its own (its console has every control it needs).
- Recenter: windows are system-managed; the app does nothing.

**F7 Achievements:** the moment a condition in §6.11 is met, the achievement is stored on the headset (`achievement_unlocked`). Results lists every achievement earned during that run, after a win or a loss ("Achievement unlocked: Saved by a Friend"). From Phase 6 each one is also reported to PICO platform services; failed reports retry at the next launch.

**F8 Purchase check (release builds, Phase 6):** at launch the Title screen shows Play disabled with "Checking your purchase…" until PICO's entitlement check answers (at most 10 s). Entitled → Play enables. Not entitled → the Title screen is replaced by "Adventio couldn't verify your purchase." with Close. A service error or timeout → Play enables and the check runs again at the next launch (unless PICO's documentation requires blocking; Phase 6 records the policy).

**F9 Language:** the app starts in the system language when it's Chinese (any `zh` locale) and in English otherwise. Settings → Language (System / English / 简体中文) switches it; the control is disabled while a story is playing.

**Empty, loading and error states:**
- Content still loading at launch (≤ 300 ms): the Title screen shows Play disabled with a small spinner.
- A story file that fails validation is skipped and logged; a genre with no valid stories shows "Coming soon" and is disabled. If companions.json or genres.json fail, the Title screen shows "Content couldn't be loaded. Reinstall the app." and logs the reason.
- The video cache can't be written (storage full, only with `SOURCE_MODE = FILE_COPY`): the run plays with thumbnails only and logs `clips_copied ok=false`.

## 4. Requirements
### FR — Functional
- FR-01 Lobby navigation (`LobbyNav`, pure): routes TITLE, DIFFICULTY, COMPANION, GENRE, STORY, NOW_PLAYING, SETTINGS, and LICENSE_BLOCKED (Phase 6). `push`, `pop` (no-op at TITLE and LICENSE_BLOCKED), `resetTo(route)`. Play → DIFFICULTY; a pick advances to the next route; Back pops. While a run is active the stack is `[NOW_PLAYING]`; when the run ends the stack becomes `[TITLE, DIFFICULTY, COMPANION, GENRE, STORY]` truncated after the route the user asked for (Change companion → COMPANION, Choose another story → STORY, Lobby → TITLE). Every route change emits `lobby_route from to`.
- FR-02 Selection (`LobbySelection`, pure): difficulty, companionId, genreId, storyId. Begin story is enabled only when all four are set and the story passed validation. Changing the genre clears storyId. Defaults: none in Phases 1–2; the last used values from Phase 3.
- FR-03 Difficulty rules (`RunConfig`):

  | Difficulty | Ability charges | Scene hints | Decision timer | GAMBLE win chance |
  | --- | --- | --- | --- | --- |
  | EASY | 2 | shown | none | 0.5 |
  | NORMAL | 1 | hidden | none | 0.5 |
  | HARD | 1 | hidden | 20000 ms | 0.5 |
- FR-04 Run setup: `RunSetup(runId: UUID string, storyId, companionId, difficulty, seed: Long in 0..2_147_483_647, runNumber: Int)`. The seed is `SecureRandom().nextInt() and 0x7fffffff` unless DBG `seed` forced one. Emits `run_started run story companion difficulty seed`.
- FR-05 Deterministic RNG (`Rng`, pure, xorshift64*): state = `seed xor 0x9E3779B97F4A7C15` (if 0, use 1). `nextLong()`: `x = x xor (x ushr 12); x = x xor (x shl 25); x = x xor (x ushr 27); return x * 0x2545F4914F6CDD1D`. `nextInt(bound) = ((nextLong() ushr 33) % bound).toInt()`. `nextDouble() = (nextLong() ushr 11) * 2^-53`. Draw order per run, fixed so a seed reproduces a run: (1) option permutations for scenes 0, 1, 2 (Fisher–Yates: for i in 2 downTo 1, j = nextInt(i + 1), swap); (2) GAMBLE rolls and Hard-timeout picks, drawn when they happen.
- FR-06 Run engine (`RunEngine`, pure reducer `reduce(state, action) -> (state, effects)`; time is passed in). Phases and transitions (`RunConfig` starting values):

  | Phase | Narration | Beat | Leaves when |
  | --- | --- | --- | --- |
  | INTRO | setting.intro | SETTING | Continue, if ≥ `INTRO_MIN_MS = 4000` → COMPANION |
  | COMPANION | companion.presentation | COMPANION | Continue, if ≥ `BEAT_MIN_MS = 2500` → PRESENT(0) |
  | PRESENT(k) | scene.situation (+ hint on EASY, FR-08) | SCENARIO | automatically after `PRESENT_MS = 2500` → CHOOSE(k) |
  | CHOOSE(k) | same | — | Choose(option) or Hard timeout (FR-09) → FLIP(k, o) |
  | FLIP(k, o) | same | — | automatically after `FLIP_MS = 900` → SAFE(k, o) or DANGER(k, o) |
  | SAFE(k, o) | option.outcome | SAFE | Continue, if ≥ `BEAT_MIN_MS` → PRESENT(k + 1), or EPILOGUE after scene 2 |
  | DANGER(k, o) | option.outcome | DANGER | automatically after `DANGER_MS = 3500` → RESCUE(k) or LOST(k) (FR-08) |
  | RESCUE(k) | "Or so you thought — {name} came to your rescue with {ability.name}." + newline + ability.rescueLine | RESCUE | Continue, if ≥ `BEAT_MIN_MS` → PRESENT(k + 1), or EPILOGUE after scene 2 |
  | EPILOGUE | epilogue.text | EPILOGUE | Continue, if ≥ `EPILOGUE_MIN_MS = 4000` → WON |
  | WON | — (Results, UI-12) | — | terminal |
  | LOST(k) | option.outcome (+ newline + ability.failLine after a lost GAMBLE) | LOSS | terminal |

  Actions: Start, Tick, Continue, Choose(optionId), UseAbility, Pause(reason: USER or SYSTEM), Resume(reason), Exit. Effects: `Beat(kind, scene, optionId?)`, `ScheduleTick(atMs)` (the next automatic deadline), `Rescue(kind, saved)`, `Evt`, `Sfx(name)` (Phase 5), `Finished(won, scene?)`. Actions that don't apply to the current phase are ignored and emit `run_ignored action phase` (debug builds only). Every phase change emits `run_phase run from to scene`. The run is paused while at least one pause reason is held: Pause adds its reason, Resume removes it, and the run continues when none remain (`run_paused run reason`, `run_resumed run reason`). While paused, only Resume and Exit apply; when the last reason clears, every pending deadline and phase timestamp shifts by the paused duration.
- FR-07 Options: each scene's cards appear in the permuted order from FR-05 (`options_shown run scene order=<id,id,id>`). In PRESENT the cards are visible and disabled; in CHOOSE they're enabled. Choose on a card emits `choice_made run scene option losing by=user|timeout`.
- FR-08 Abilities and hints (`AbilityRules`, pure; `charges` from FR-03; the console shows charges as pips):
  - REVEAL: in CHOOSE(k), when charges > 0 and scene k isn't revealed yet, UseAbility marks the losing card (UI-10) and spends a charge (`ability_used run kind scene charges_left`).
  - GUARD: when DANGER(k) ends (`DANGER_MS`) with charges > 0, a charge is spent → RESCUE(k) (`rescue run scene kind=GUARD result=saved`, effect `Rescue(GUARD, true)`).
  - GAMBLE: when DANGER(k) ends with charges > 0, a charge is spent and the engine rolls `nextDouble() < 0.5` (FR-03): true → RESCUE(k); false → LOST(k) with the fail line (`rescue … kind=GAMBLE result=saved|failed`, effect `Rescue(GAMBLE, saved)`).
  - Without a rescue (no charge left, or REVEAL) DANGER → LOST(k).
  - Hints: on EASY, the scene's hint shows in PRESENT and CHOOSE of every scene (`hint_shown run scene`, once per scene). On NORMAL and HARD no hint shows.
- FR-09 Hard timer: CHOOSE(k) on HARD sets a deadline `DECISION_MS = 20000` later; the console counts down in whole seconds; at ≤ 5 s the countdown chip switches to its warning style (icon + text). On the deadline, a card is chosen with `nextInt(3)` over the shown order (`choice_made … by=timeout`). Pausing freezes it.
- FR-10 Flip: the chosen card flips over `FLIP_MS` to its back face ("You press on" with a check icon, or "A losing choice" with a warning icon); other cards dim to 40% opacity. All cards are disabled from FLIP until the next CHOOSE.
- FR-11 Results (WON / LOST(k), UI-12): WON offers Play again (same setup, new seed), Choose another story, Lobby. LOST offers Try again (same setup, new seed), Change companion, Choose another story, Lobby. Play again / Try again restart the run inside the open TheaterWindow (`run_restarted old new`); the others close it and route the lobby per FR-01. Achievements earned during the run show above the buttons (UI-16).
- FR-12 Pause: the console's Pause button opens the pause menu (UI-11) → `Pause(USER)`; Resume → `Resume(USER)`; Restart story (two taps within `CONFIRM_ARM_MS = 3000`) → a new run, same setup, new seed; Exit story (two taps) → `run_abandoned run reason=user` and the window closes. Theater background → `Pause(SYSTEM)`; foreground → `Resume(SYSTEM)`, so a user pause persists through a background/foreground cycle. DBG `pause`/`resume` drive the USER intents; DBG `background`/`foreground` drive the SYSTEM ones.
- FR-13 Progress (`ProgressReducer`, pure): on `Finished`: runs + 1; won → wins + 1, `completed[storyId].wins` + 1, `completed[storyId].best` = the higher of the stored and the current difficulty (EASY < NORMAL < HARD), `firstAtEpochMs` set on the story's first win, and the companion id added to `companionWins`; lost → losses + 1. On `Rescue(kind, saved=true)`: rescues + 1, and gambleSaves + 1 when kind is GAMBLE. Emits `story_completed id first difficulty`. Phase 2 keeps progress in memory; Phase 3 persists it.
- FR-14 Achievements (`AchievementPolicy`, pure; `AchievementConfig`): evaluated after every progress change; an id is unlocked at most once; newly unlocked ids are added to `achievements` and `achievementsPending`, and to the current run's `earned` list, and emit `achievement_unlocked id run`.

  | API name | Unlocks when |
  | --- | --- |
  | FIRST_WIN | wins ≥ 1 |
  | RESCUED | rescues ≥ 1 (unlocks during the run, at the RESCUE beat) |
  | LUCKY_BREAK | gambleSaves ≥ 1 (during the run) |
  | HARD_WIN | any `completed[*].best == HARD` |
  | FULL_PARTY | `companionWins` contains every id in `AchievementConfig.FULL_PARTY = ["aldric", "rook", "mara"]` |
  | EVERY_PATH | `completed` contains every id in `AchievementConfig.EVERY_PATH` (the 6 launch story ids, §6.4) |

  The lists are fixed config, not derived from the loaded content, so a phase with fewer stories installed can't unlock EVERY_PATH early. Reset progress (FR-23) never clears achievements.
- FR-15 Director (`Director`, pure): turns each `Beat` into a `ClipCue(clipId, loop, fadeToBlackMs)` using the clip ids from FR-16:

  | Beat | Clip id | Loop | Fade to black |
  | --- | --- | --- | --- |
  | SETTING | `{storyId}/intro` | yes | 0 |
  | COMPANION | `companions/{companionId}/presentation` | yes | 0 |
  | SCENARIO (scene k) | `{storyId}/s{k+1}` | yes | 0 |
  | SAFE (option o) | `{storyId}/{o}` | yes | 0 |
  | DANGER (option o) | `{storyId}/{o}` | no (hold) | 0 |
  | RESCUE | `companions/{companionId}/rescue` | no (hold) | 0 |
  | LOSS (option o) | `{storyId}/{o}` (the clip already showing) | no | `LOSS_FADE_MS = 2000` |
  | EPILOGUE | `{storyId}/epilogue` | yes | 0 |

  Emits `clip_cued run beat clip loop`. The Director never re-cues the clip that is already showing (LOSS only adds the fade).
- FR-16 Clip ids and library: `ClipIds` (pure, `:core`) lists a story's 14 expected ids (`intro`, `s1`–`s3`, the 9 option ids, `epilogue`) and a companion's (`presentation`, plus `rescue` for GUARD and GAMBLE). `ClipLibrary` (`:app`) indexes `assets/video/` at startup on `Dispatchers.IO` with `AssetManager.list`, one directory per story and per companion. For each id, `<name>.mp4` wins over `PH_<name>.mp4`, and `<name>.jpg` over `PH_<name>.jpg`. `resolve(clipId)` returns `ClipAsset(clipId, video?, thumbnail?, placeholder: Boolean)`. Emits `clips_indexed final ph missing ms` (missing = expected ids with no video). A null video emits `clip_missing clip` when cued. Debug builds honor DBG `hide_clip`.
- FR-17 Clip playback (`ClipPlayback`, pure state machine in `:core/video`; `PlaybackConfig`). States: IDLE, PREPARING(cue, deadline), PLAYING(cue, firstFrame), HOLDING(cue, via), FAILED(cue, reason); plus a `paused` flag. Inputs: Cue(cue, asset), Prepared(durationMs), FirstFrame, Completed(viaError), Error(code), Tick(nowMs), Pause, Resume, Stop. Outputs: backend commands Load(source), Play, Pause, Resume, SeekTo(0), Release; overlay commands Thumb(thumbnail, visible, fadeMs) and Black(alpha, fadeMs); EVTs. Rules:
  - Cue with the clip id already in PREPARING, PLAYING or HOLDING → no reload; a `fadeToBlackMs` > 0 → Black(1.0, fadeMs).
  - Cue with a new clip id → Black(0, 0), Thumb(thumbnail, visible, 0); video null → FAILED(MISSING); otherwise Load → PREPARING with deadline now + `PREPARE_TIMEOUT_MS = 3000`.
  - PREPARING + Prepared → Play (deferred until Resume when paused) → PLAYING(false); `clip_prepared clip ms`.
  - PLAYING(false) + FirstFrame → Thumb(hidden, `THUMB_FADE_MS = 150`) → PLAYING(true); `clip_first_frame clip ms` (ms since the cue).
  - PREPARING + Tick past the deadline → FAILED(TIMEOUT); PREPARING + Error → FAILED(ERROR). The thumbnail stays up; `clip_failed clip reason`. A late Prepared or Error for a failed or replaced clip is ignored.
  - PLAYING + Error → handled as Completed(viaError = true) (D-07).
  - PLAYING + Completed, loop clip: clean → SeekTo(0), Play; via error → Load again (the thumbnail stays hidden). `clip_looped clip gap_ms` (gap measured by the backend from completion to the next position > 0).
  - PLAYING + Completed, once clip → HOLDING(via); `clip_held clip via`. Via error (the pipeline was torn down and the panel may go black) → Thumb(visible, 0).
  - Pause → Pause command when PLAYING; Resume → Resume command, or the deferred Play. Both are no-ops in HOLDING and FAILED. `video_paused reason`, `video_resumed`.
  - Stop → Release → IDLE.
- FR-18 Video backends (`:app/data/video`). Interface `VideoBackend`: `load(source: ClipSource)`, `play()`, `pause()`, `resume()`, `seekTo(ms)`, `setVolume(v: Float)`, `release()`, `events: Flow<VideoBackendEvent>` (Prepared, FirstFrame, Completed, Error, LoopGap). `ClipSource` is a sealed type (`AssetUri`, `AssetFd`, `CachedFile`) chosen by `VideoConfig.SOURCE_MODE`.
  - `CypressVideoBackend`: one `CypressMediaPlayer` per theater; registers its callback once; posts every callback to Main and never calls `reset()` inside a callback (the SDK sample's rule); a reload after a previous source does `reset()` → set the data source → `prepareAsync()` → re-apply the volume. First frame = the first `getCurrentPosition() > 0` while playing, polled every `POSITION_POLL_MS = 50` by a Main coroutine that runs only while preparing or before the first frame (and, with `HOLD_MODE = PAUSE_BEFORE_END`, until a once clip reaches `duration − HOLD_GUARD_MS = 100`, where it pauses and reports Completed(viaError = false)). Volume = Video volume ÷ 100.
  - `PosterVideoBackend`: decodes nothing; `load` reports Prepared and never FirstFrame, so the thumbnail stays up for every clip. Used when DBG `video_backend poster` is set or the Phase 1 probe recorded that the emulator can't decode.
- FR-19 Video cache (only when `SOURCE_MODE = FILE_COPY`): at Begin story, on `Dispatchers.IO`, copy the story's 14 clips and the chosen companion's clips from assets to `filesDir/video/<versionCode>/<clipId>.mp4`, skipping files already present with the same size; the theater shows the intro thumbnail meanwhile. At app start, delete `filesDir/video/` folders for other version codes. Emits `clips_copied story count bytes ms ok`.
- FR-20 Content loading (`AssetContentRepository`): at app start, on `Dispatchers.IO`, read `content/genres.json`, `content/companions.json`, every `content/stories/*.json` and `props/catalog.json`, plus the l10n overlays for the current locale (FR-25, Phase 4); decode (`ContentCodec`, kotlinx.serialization, `ignoreUnknownKeys = true`); validate (FR-21). Invalid stories are skipped (`story_invalid id reason`); invalid genres, companions or catalog → `ContentState.Failed` (§3). Exposes `StateFlow<ContentState>` and emits `content_loaded genres companions stories skipped ms`.
- FR-21 Content validation (`ContentValidator`, pure, used at runtime and by unit tests over the real asset files):
  - Structure: unique story, scene and option ids; scene ids `s1`–`s3` in order; option ids start with their scene id and a hyphen (`s1-a`); 3 options per scene; exactly 1 losing option; ≤ 6 props with unique slots from SP-05 and assets from the catalog; the story's genre exists; companion ids, names and ability names unique; ability kinds only REVEAL, GUARD and GAMBLE; GUARD and GAMBLE have `rescueLine` and `videoCue`; GAMBLE has `failLine`; REVEAL has none of them.
  - Length limits (characters, any language): story title 40, logline 110, intro 320, anchor 140, setting.video 170, setting.audio 140, situation 300, scene.video 170, hint 130, option.text 48, option.outcome 260, option.video 170, epilogue.text 320, epilogue.video 170; companion name 24, title 32, backstory 300, personality.tag 16, personality.line 80, equipment.name 40, equipment.visual 90, visual 110, presentation 170, ability.name 24, rescueLine 140, failLine 100, videoCue 80.
  - Overlays (Phase 4): every overlay matches its base file's ids exactly and has every text field listed in FR-25.
  - Clip completeness (unit test only, `ClipCompletenessTest`): every `ClipIds` id of every story and companion present in assets has a video and a thumbnail (final or `PH_`) in `app/src/main/assets/video/`.
  - The shot-brief fields (`anchor`, `setting.video`, `setting.audio`, `scene.video`, `option.video`, `epilogue.video`, companion `visual`, `equipment.visual`, `videoCue`) are never shown to players. `tools/clips.py shotlist` composes them into briefs and checks them (§6.5).
- FR-22 Resume (Phase 3): `RunSnapshot` is written at every phase change from PRESENT(k) onward: runId, storyId, companionId, difficulty, seed, runNumber, scene k, chargesLeft, revealedScenes, rngDraws (the count of FR-05 step-2 draws used), earned (achievement ids earned in this run), savedAtEpochMs. Resume restores the run at PRESENT(k) and replays the RNG to the same draw count. A snapshot older than `RESUME_MAX_AGE_MS = 86_400_000`, or one whose story or companion no longer exists, is discarded (`snapshot_cleared reason`). Snapshots are deleted on WON, LOST, Exit story and Resume.
- FR-23 Settings (`SettingsStore`): Video volume 0–100 (default 80) → `VideoBackend.setVolume`, applied live; Sound effects (default on; Phase 5); Text size 100% / 125% / 150% (default 100%); Reduce motion (default off); Language System / English / 简体中文 (default System; Phase 4, FR-25); Reset progress (two taps; clears runs, wins, losses, completed stories, companionWins, rescues, gambleSaves, last picks and the snapshot, and keeps achievements). Changes emit `settings_changed key value`.
- FR-24 Prop planning (`PropPlanner`, pure): inputs = story props, `PropCatalog`, `PropConstraints(frontAllowed)` from Phase 1, `metersPerDp`, `TheaterConfig.SCALE`. Output = `PropPlacement(asset, x, y, z, yawDeg, scale)` in SpatialView meters (D-22), using SP-05's slot table: x = dx × metersPerDp × SCALE, y = −170 dp × metersPerDp × SCALE (the screen's bottom edge relative to the window center), z from the table, scale = heightDp × metersPerDp × SCALE ÷ the asset's nominal height (1.0 m for PH assets) × fit, where fit = min(1, (1320 − 16 − |dx|) ÷ (halfWidthFrac × heightDp)) keeps the prop inside the window's half-width of 1320 dp with a 16 dp margin (`prop_scaled_to_fit asset slot fit` when fit < 1). When `frontAllowed` is false, FLANK z becomes −0.04 m (behind the video panel) and FRONT moves to dx = ±870 dp, z = −0.04 m.
- FR-25 Localization (Phase 4): the app language comes from the platform's current app locale: a language of `zh` selects the `zh-Hans` overlay; anything else uses the base (English) text. Overlay files mirror the base files with text fields only: genres (`name`, `tagline`), companions (`name`, `title`, `backstory`, `personality.tag`, `personality.line`, `equipment.name`, `presentation`, `ability.name`, `rescueLine`, `failLine`), stories (`title`, `logline`, `setting.intro`, `scenes[].situation`, `scenes[].hint`, `options[].text`, `options[].outcome`, `epilogue.text`). `LocalizedContent` (pure) merges an overlay into the base by id and never changes ids, structure, props, losing flags, shot briefs, accents or styles; a missing overlay file or field makes that object fall back to English and emits `l10n_missing id field`. Settings → Language calls `LocaleManager.setApplicationLocales` (platform API 33+; hidden on lower API levels) with `""`, `"en"` or `"zh-CN"`; the control is disabled while a run is active; content reloads after a locale change. Emits `locale_applied tag ok`.
- FR-26 Entitlement check (Phase 6): `PlatformServices.checkEntitlement()` → ENTITLED, NOT_ENTITLED or ERROR(reason), with `ENTITLEMENT_TIMEOUT_MS = 10000`. Release builds call it once per launch on `Dispatchers.IO` after the SDK initializes; until it answers, the Title screen disables Play and shows "Checking your purchase…". `EntitlementPolicy` (pure): ENTITLED → proceed; NOT_ENTITLED → route LICENSE_BLOCKED (UI-17); ERROR or timeout → proceed and check again at the next launch, unless the PICO documentation requires blocking (`EntitlementConfig.BLOCK_ON_ERROR`, recorded in Phase 6). Debug builds use `FakePlatformServices` (ENTITLED, overridable with DBG `entitlement`). Emits `entitlement_checked result ms`.
- FR-27 Achievement reporting (Phase 6): when an achievement unlocks, and once after the SDK initializes at each launch, every id in `achievementsPending` is sent with `PlatformServices.unlockAchievement(apiName)` on `Dispatchers.IO`. Success (or "already unlocked") removes the id from the pending list and saves progress; any failure keeps it for the next launch. `AchievementReportQueue` (pure) owns the pending-list rules. Emits `achievement_reported id ok code`.
- FR-28 Playback probe (Phase 1, debug only, `ecs/VideoProbe.kt`): for each source mode the knowledge base documents for `CypressMediaPlayer`, in the order ASSET_URI, ASSET_FD, FILE_COPY (modes the docs don't support are skipped and logged): load `PH_probe_loop.mp4` (6 s), measure prepare and first-frame times, let it loop twice and measure the loop gap; then load `PH_probe_once.mp4` (4 s), let it end and record whether completion arrived by callback or by error and whether the position stays at the end. Emits `probe_video mode ok prepared_ms first_frame_ms loop_gap_ms completed_via end_position_ms` per mode. The first mode with ok=true becomes `VideoConfig.SOURCE_MODE` (recorded in CLAUDE.md).

### SP — Spatial
- SP-01 LobbyWindow: the default WindowContainer (from the `planar` template), Planar, 1440×900 dp, `ContentSize` resize with min = max (fixed), default world scale, material background on. Placement: system default at launch.
- SP-02 TheaterWindow: WindowContainer id `theater`, tag `main`, form Planar, default size 2640×1460 dp × `TheaterConfig.SCALE`, `ContentSize` (fixed), `WorldScale.Fixed`, `enableMaterialBackground = false`. Opened with the spatial navigator's open call and a Bundle carrying `run_setup` (JSON of RunSetup), the same pattern as the WelcomeSpace sample's display volume; closed with its close call. Exactly one at a time; Begin story is disabled while it's open. Placement: system default for a newly opened container.
- SP-03 Theater regions (dp, origin top-left of the window, all × SCALE): screen (520, 0, 1600×900), console (520, 932, 1600×528), left wing (0, 0, 520×1460), right wing (2120, 0, 520×1460). The screen region's 2D layer is transparent except for its overlays (UI-08); the console has a 24 dp rounded `Material.Thin` background; the wings are fully transparent.
- SP-04 Video panel (`ecs/VideoPanelAssembler.kt`): one entity in the theater's SpatialView with a `VideoPlayerComponent(player, mesh, material)`: mesh `MeshResource.createVideoPanel(1600 dp, 900 dp, 24 dp)` converted to meters (× METERS_PER_DP × SCALE); material `VideoMaterial` with opaque blending, the mono 2D dimension mode, back-face culling and black as the clear color; position (0, +280 dp × METERS_PER_DP × SCALE, `VIDEO_Z_M = −0.02`), so it fills the screen region from just behind the window plane (the screen region's center is 280 dp above the window's center). Emits `video_panel_created w_m h_m y_m z_m`. The panel takes no input and is destroyed with the window.
- SP-05 Props layer: entities in the same SpatialView. Slots (dx in dp from the screen's center line, z in meters; y = screen bottom edge):

  | Slot | dx (dp) | z (m) |
  | --- | --- | --- |
  | LEFT_FLANK | −930 | +0.06 |
  | RIGHT_FLANK | +930 | +0.06 |
  | LEFT_OUTER | −1120 | −0.12 |
  | RIGHT_OUTER | +1120 | −0.12 |
  | LEFT_FRONT | −760 | +0.16 |
  | RIGHT_FRONT | +760 | +0.16 |

  Props face +z plus their `yawDeg`, fade in over `PROP_FADE_MS = 400` once all are loaded (if an opacity component is confirmed; otherwise they appear), take no input, and are destroyed with the window. At most 6 per story; every prop stays inside the window's rectangle (FR-24's fit rule).
- SP-06 Shared Space etiquette: only the theater makes sound, only while a run is active and the theater is in the foreground (AUD-01); no content outside the windows' bounds; nothing runs in the background except progress and snapshot writes.
- SP-07 Lifecycle:

  | Event | Behavior |
  | --- | --- |
  | Theater backgrounded | `Pause(SYSTEM)`: run timers and the video pause |
  | Theater foregrounded | `Resume(SYSTEM)`: the run and video continue unless a USER pause is held |
  | Theater closed by the system control | Run abandoned (`run_abandoned reason=window_closed`); player released; lobby → STORY |
  | Lobby closed while the theater is open | Recorded in Phase 1; the theater keeps working |
  | Process death | Phases 1–2: run lost. Phase 3+: Resume offer on the Title screen (FR-22) |
  | Recenter | System-managed windows; no app action |
- SP-08 Every interactive target is at least `MIN_TARGET_DP = 56` dp and shows the Spatial UI hover state (`spatialHoverEffect` on custom composables such as option cards and tiles).
- SP-09 Comfort: clips use only steady or slow camera moves and no flashes faster than 3 Hz (§6.5, checked for every final clip in Phase 5); nothing is head-locked; thumbnails fade out over 150 ms; the loss fades to black over 2 s; no UI element flashes faster than 3 Hz.

### UI
Spatial UI components and PicoTheme tokens, no custom palette except the genre accents in `genres.json` (used only for placeholder art, placeholder clips and backdrops). Type roles: display, headline, title, body, label, caption; Phase 1 maps each to the nearest PicoTheme role and records the mapping in CLAUDE.md. Text sizes below are at 100% text size.
- UI-01 Title (LobbyWindow): centered column: title (display role), tagline (title role), primary "Play" (360×72 dp), "Resume: {story} — Scene {n} of 3" secondary button when a snapshot exists (Phase 3), tertiary "Settings", stats line (label role) "Stories won {n} of {total} · Achievements {m} of 6", and from Phase 6 the "Checking your purchase…" caption while FR-26 runs.
- UI-02 Difficulty: three cards 400×460 dp, 32 dp gaps: name (headline), subtitle, and rule rows with icons: Easy "2 ability uses per story" / "Hints in every scene" / "No timer"; Normal "1 ability use per story" / "No timer"; Hard "1 ability use per story" / "20 seconds per choice".
- UI-03 Companion: a left column of three tiles 520×232 dp with 24 dp gaps (portrait 160 dp circle on the left; name and ability name to its right); a detail pane 800 dp wide on the right, 32 dp from the column: portrait 280 dp beside the text block, name (headline), title (body, italic), "{personality.tag} — {personality.line}", "Carries {equipment.name}", ability block (icon, ability name, effect text for the selected difficulty, e.g. "Marks the losing option. 2 uses per story."), backstory (body), and primary "Choose {name}".
- UI-04 Genre: three cards 300×440 dp: art 300×300, name (headline), tagline, "{n} of {total} won"; disabled with "Coming soon" when it has no valid story.
- UI-05 Story: two cards 480×520 dp with a 32 dp gap: the intro thumbnail 480×270 (16:9), title (title role), logline (body, 3 lines), badge "Won on {difficulty}" with a check icon when completed; the selected card shows the PicoTheme selected outline. Bottom bar 72 dp: "{Difficulty} · {Companion} · {Genre}" and primary "Begin story".
- UI-06 Now Playing (lobby during a run): the intro thumbnail 480×270, "Now playing: {title}", "Scene {n} of 3", "End story" (two taps) and "Settings".
- UI-07 Settings (lobby route): Video volume slider with a value label, Sound effects switch (Phase 5), Text size segment control (100% / 125% / 150%), Reduce motion switch, Language segment control (System / English / 简体中文; Phase 4; disabled during a run), "Reset progress" (two taps; caption "Achievements are kept."), About (version name, credits, open-source notices).
- UI-08 Screen region (1600×900 dp, transparent over the video panel). Overlays: thumbnail image filling the region (`ContentScale.Crop`), shown and hidden per FR-17; black overlay whose alpha FR-17 animates for the loss fade; genre backdrop (accent gradient to `#101018`, story title centered, display role) when a cue has neither video nor thumbnail; story title chip top-left (label role, fades out after 4000 ms); debug builds only: "Clip missing: {id}" chip bottom-right (icon + text); Paused overlay: 50% dim with "Paused".
- UI-09 Console (1600×528 dp, `Material.Thin`, 24 dp padding):
  - Header row (56 dp): companion chip (portrait 40 dp, "{name} · {ability.name}", charge pips), center "Scene {n} of 3" with three progress pips, difficulty chip, Hard countdown chip, Pause icon button.
  - Narration block: up to 4 lines, body role at 26 sp; hint line below in italic with a hint icon (Easy only); notice line (rescue and fail lines use body role, bold).
  - Action row (220 dp tall): during PRESENT, CHOOSE and FLIP the three option cards; otherwise a centered primary "Continue" (360×72 dp).
  - REVEAL button: a ButtonChip "Use {ability.name} ({charges} left)" in the header row, shown only for REVEAL companions and enabled only in CHOOSE when FR-08 allows.
- UI-10 Option card (480×200 dp, 24 dp gaps, 16 dp corners): front = option text (body role, centered, 3 lines max); hover lifts with the hover effect; disabled state at 40% opacity; REVEAL mark = warning icon + "Danger" label + an error-colored border (never color alone); FLIP = rotationY 0→180° over 900 ms (crossfade under reduce motion) to the back face per FR-10.
- UI-11 Pause menu: a 560×360 dp popup over the console: "Paused" (headline), Resume (primary), Restart story and Exit story (two-tap, their labels change to "Tap again to restart" / "Tap again to exit" while armed).
- UI-12 Results (console): WON → "You win: {title}" (headline); LOST → "Your story ends here" (headline) above the narration; achievement banners (UI-16); buttons per FR-11 in one row, primary first.
- UI-13 Placeholder art (`PlaceholderArt` composable): a vertical gradient from the accent (genre accent; companions use `#7A6FB0`) to `#101018`, a centered monogram (first letter of the name or title, display role), and the genre glyph (vector drawables `ic_genre_fantasy` crown, `ic_genre_scifi` planet, `ic_genre_action` bolt) at 25% opacity. Used whenever `ArtSource` has no PNG or a story has no intro thumbnail.
- UI-14 All UI strings live in `res/values/strings.xml` (§6.9) and, from Phase 4, `res/values-zh-rCN/strings.xml` with the same keys; story, companion and genre text comes from the content files and overlays; achievement titles and descriptions are strings (§6.11).
- UI-15 Text size multiplies the sp of narration, option text and lobby body text by 1.0 / 1.25 / 1.5; layouts reflow (narration scrolls inside its block at 150%).
- UI-16 Achievement banner (Results): one 96 dp row per achievement earned in the run, at most 3 rows (more collapse into "+{n} more"): trophy icon, "Achievement unlocked: {title}" and the description.
- UI-17 License blocked (Phase 6, LobbyWindow route LICENSE_BLOCKED): centered "Adventio couldn't verify your purchase." (headline), "Check that you're signed in to your PICO account and connected, then open Adventio again." (body), primary "Close" (finishes the app). No Back.

### DATA
- DATA-01 Content assets: `app/src/main/assets/content/genres.json`, `companions.json`, `stories/<id>.json`, from Phase 4 `content/l10n/zh-Hans/{genres.json, companions.json, stories/<id>.json}`, and `app/src/main/assets/props/catalog.json`. Schemas follow docs/content/ exactly (§6.2–§6.4); `version: 1`.
- DATA-02 Video assets: `app/src/main/assets/video/<storyId>/{intro, s1, s2, s3, s1-a … s3-c, epilogue}.{mp4, jpg}` and `app/src/main/assets/video/companions/<companionId>/{presentation, rescue}.{mp4, jpg}`, with `PH_<name>` placeholders under the same folders (§6.5). `mp4` and `jpg` are stored uncompressed in the APK (`noCompress`).
- DATA-03 `filesDir/progress.json` (Phase 3): `{"version":1,"runs":0,"wins":0,"losses":0,"completed":{"<storyId>":{"best":"NORMAL","wins":1,"firstAtEpochMs":0}},"companionWins":["rook"],"rescues":0,"gambleSaves":0,"achievements":["FIRST_WIN"],"achievementsPending":["FIRST_WIN"],"last":{"difficulty":"NORMAL","companionId":"rook","genreId":"FANTASY"}}`. Unknown fields are ignored; a corrupt file is renamed `progress.json.corrupt-<epochMs>` and replaced by an empty progress (`progress_loaded corrupt=true`).
- DATA-04 `filesDir/run.json` (Phase 3): the FR-22 snapshot, `version: 1`.
- DATA-05 SharedPreferences `adventio_prefs`: `video_volume` (80), `sfx` (true), `text_scale` (1.0), `reduce_motion` (false). The language lives in the platform's per-app locale, not in prefs. Debug-only `adventio_debug`: `video_backend` (cypress|poster), `hidden_clip`, `entitlement` (ok|not_entitled|error), `report_fail` (false), the Phase 1 probe answers.
- DATA-06 File writes are atomic (write `*.tmp`, fsync, rename) on `Dispatchers.IO`; reads at startup on IO.
- DATA-07 Video cache `filesDir/video/<versionCode>/` (FR-19), only when `SOURCE_MODE = FILE_COPY`.

### PRIV
- PRIV-01 No accounts of our own, no analytics, no ads, no personal data, no user-entered text and no network code in the app. From Phase 6, PICO's platform SDK uses the player's PICO account for the entitlement check and achievements.
- PRIV-02 Permissions: Phases 0–5 add none (the template's own declarations are kept and recorded). Phase 6 adds only what PICO's platform-services documentation requires, each one recorded in §5.2's table and PROGRESS.md.
- PRIV-03 Store privacy text (Phase 6, English and Chinese): Adventio stores progress and settings only on the headset and collects nothing; PICO platform services process the purchase check and achievements under PICO's privacy policy.

### AUD
- AUD-01 Clip audio (ambience and music, no voice) plays through the video player at Video volume ÷ 100; it pauses with the video; a placeholder clip is silent.
- AUD-02 Sound effects (Phase 5, `SoundPool`, `AudioConfig.MAX_STREAMS = 3`, non-positional): `PH_card_flip.wav` (0.5), `PH_reveal.wav` (0.6), `PH_rescue.wav` (0.7), `PH_win.wav` (0.7), `PH_lose.wav` (0.7), `PH_achievement.wav` (0.7), only when Sound effects is on.
- AUD-03 No other audio. The lobby is silent; UI clicks come from PicoTheme's built-in indication.

### TECH
- TECH-01 Modules: `:app` (Android) and `:core` (pure Kotlin JVM: no Android or PICO imports; depends on the Kotlin stdlib and, from Phase 1, `kotlinx-serialization-json` with the Kotlin serialization plugin).
- TECH-02 Log wrapper `log/CyLog.kt` (tag `Adventio`, message `EVT <name> key=value ...`) over `EvtFormat` in `:core` (Locale.US; floats 2 decimals; strings containing spaces quoted; null → `-`).
- TECH-03 Debug hooks: `platform/DebugHooks.kt` interface in main; `DebugHooksImpl` in `app/src/debug` (receiver, fakes, overrides) and a no-op in `app/src/release`. Debug commands (§5.7) flow through `AppContainer.debugCommands: SharedFlow<DebugCommand>`; ViewModels treat them exactly like UI intents.
- TECH-04 SDK and Android types stay in `:app`. `:core` has its own `Vec3`, `PropPlacement`, `Beat`, `ClipCue`, `VideoCommand` types.
- TECH-05 Interfaces with fakes: `VideoBackend` (Cypress / Poster), `ContentRepository`, `ArtSource`, `ProgressStore`, `SnapshotStore`, `SettingsStore`, `PlatformServices` (Fake / Pico, Phase 6), `Clock`.
- TECH-06 Tools (dev machine; Python 3 and ffmpeg/ffprobe, checked in Phase 0): `tools/gen_placeholder_props.py` (stdlib only, §6.6), `tools/clips.py` (stdlib + the `ffmpeg`/`ffprobe` executables; subcommands `shotlist`, `probe`, `placeholders`, `check`, §6.5), `tools/gen_placeholder_audio.py` (stdlib, Phase 5). Generated outputs are committed.
- TECH-07 Video (SP-04, FR-17, FR-18): every SDK call on `CypressMediaPlayer`, `VideoPlayerComponent`, `MeshResource` and `VideoMaterial` follows the knowledge base for the pinned SDK (threading included); entity and component writes run on Main. The panel is created once per theater; clips switch by reloading the same player, never by creating new entities.
- TECH-08 `ecs/PropRenderer.kt` (PropRenderer in docs/ui/02): loads each catalog GLB with the SDK's model loader off the main thread (if the loader needs a `File`, copy the asset to `filesDir/props/<versionCode>/<file>` once), caches loaded models per asset id (`PROP_CACHE_MAX = 8`), instances repeats by clone if the SDK supports cloning (else loads again; record which), applies FR-24 transforms, and attaches/destroys entities in the TheaterWindow's SpatialView on Main. Emits `props_placed run count front_allowed ms` and `prop_load_failed asset reason` (a failed prop is skipped).
- TECH-09 Release configuration (Phase 6): signing from env vars `ADVENTIO_KEYSTORE_PATH`, `ADVENTIO_KEYSTORE_PASSWORD`, `ADVENTIO_KEY_ALIAS`, `ADVENTIO_KEY_PASSWORD`; the PICO App ID from `pico.appId` in `local.properties` or the env var `ADVENTIO_PICO_APP_ID`, injected where PICO's documentation says (manifest placeholder or BuildConfig). Never in source.
- TECH-10 Debug builds enable StrictMode: thread policy `detectDiskReads().detectDiskWrites().penaltyLog()` and VM policy `detectLeakedClosableObjects().penaltyLog()`.
- TECH-11 The Director diagram (docs/ui/02) maps to code as: Director → `core/director/Director` (pure) driven by `domain/StoryDirector` (app); API → `data/video/ClipLibrary` (bundled clips); VideoRenderer → `domain/ClipController` + `ecs/VideoPanelAssembler`; PropRenderer → `ecs/PropRenderer`; Scene Data → `core/content` (`Story`, `Scene`, `Option`); Companion → `core/content/Companion`.

### PERF
- PERF-01 Cold start to an interactive LobbyWindow ≤ 2.0 s (`launch_window_shown elapsed_ms`).
- PERF-02 Begin story → TheaterWindow composed (`theater_opened ms`) ≤ 1.5 s; intro `clip_first_frame` ≤ 1.0 s after `theater_opened` (with `FILE_COPY`, ≤ 2.0 s the first time a story is played).
- PERF-03 Clip switches: cue → `clip_first_frame` ≤ 500 ms p95 on the headset (the thumbnail covers the gap); loop restart `gap_ms` ≤ 150 ms median.
- PERF-04 Native refresh rate (recorded in Phase 0) with no dropped frames during card flips, overlay fades, prop fade-in and video playback.
- PERF-05 No main-thread task over 16 ms. Content parsing, file I/O, clip indexing and copying, art decoding and model loading run off Main; SDK calls the docs require on Main stay there.
- PERF-06 Props: ≤ 6 per story; ≤ 10k triangles each (PH ≤ 1k); ≤ 60k in total; textures ≤ 1024² (PH use material colors only).
- PERF-07 Memory: Phase 1 baseline (lobby only); theater playing a clip ≤ baseline + 120 MB; growth ≤ 10 MB over 20 consecutive runs.
- PERF-08 Size: all clips and thumbnails ≤ 150 MB; each clip ≤ 2.2 Mbps overall; release APK ≤ 200 MB, or the PICO Store limit if lower (recorded in Phase 6).

## 5. Technical foundation
### 5.1 Stack & versions
> API note: SDK names in this PRD (`WindowContainer`, `Form.Planar`, `WindowContainerSize`, `WorldScale.Fixed`, `ContainerResizeType.ContentSize`, `enableMaterialBackground`, `LocalSpatialNavigator` with `openWindowContainer`/`closeWindowContainer`, `WindowContainerScope.bundle`, `Modifier.windowConstraints`, `SpatialView`, `Entity`, `TransformComponent`, `LocalPhysicalLengthConverter`, `spatialHoverEffect`, `Material.Thin`, `backgroundMaterial`, `SpatialLaunchActivity`, `launch(::mainApp)`, `CypressMediaPlayer`, `CypressMediaPlayerCallback`, `CypressMediaPlayerErrorCode`, `VideoPlayerComponent`, `MeshResource.createVideoPanel`, `VideoMaterial`, `BlendingMode`, `VideoDimensionMode`, `MaterialCullingMode`, `Color4`) were read from PICO's official samples (SpatialVideo, WelcomeSpace, SpatialAudio, SpatialUI) built on Spatial SDK BOM 6.1.9 on 2026-10-07. Model loading (`Entity.load`/`loadSuspend`) and opacity components come from the 6.1.9 API reference. They are concepts to look up, not signatures to copy; the version pinned in Phase 0 wins and rule 5 applies to every one of them. The SpatialVideo sample plays a side-by-side 3D video from an HTTPS URL; the mono `VideoDimensionMode` value and the packaged-file data sources must be confirmed (FR-28).

| Item | Version |
| --- | --- |
| PICO CLI (`@picoxr/pico-cli`) | ≥ 0.5.0; 0.6.0 is current (needs Node.js 20+); exact version recorded in Phase 0 |
| PICO Spatial SDK (BOM `com.pico.spatial:bom`) | Whatever the CLI template installs; record in Phase 0 (samples use 6.1.9) |
| Kotlin / AGP / Gradle wrapper | From the template; record in Phase 0 (samples: Kotlin 2.0.0, AGP 8.8.0) |
| compileSdk / minSdk / targetSdk | From the template; record in Phase 0 (samples: 35 / 26 / 35, arm64-v8a) |
| Jetpack Compose + PICO Spatial UI | From the template BOM; record in Phase 0 |
| `kotlinx-serialization-json` + Kotlin serialization plugin (`:core`) | Added in Phase 1: the newest release whose required Kotlin version ≤ the pinned Kotlin; plugin version = Kotlin version; record in Phase 1 |
| JUnit | The version the template declares; `:core` uses the same |
| PICO platform-services SDK for native Android | Added in Phase 6 only if PICO documents it for PICO OS 6 spatial apps (OQ-01); version from those docs |
| Python 3 (tools) | ≥ 3.9 on the dev machine; record in Phase 0 |
| ffmpeg / ffprobe (tools) | ≥ 6.0 with `libx264`, the `aac` encoder and the `drawtext` filter; record in Phase 0 |
| Git LFS | Optional (D-25); record in Phase 0 |
| PICO Emulator bundle | Matching the SDK major.minor; record in Phase 0 |
| Headset | PICO Space Pro, PICO OS 6; the human records the OS build and refresh rate in Phase 0 |

### 5.2 Project configuration
- applicationId and namespace `com.uaybalam.adventio`; versionCode 1, versionName "1.0.0".
- SDK levels and ABI filter from the template, recorded in Phase 0.
- Manifest spatial declarations (confirm each in the knowledge base for the pinned version): the template's launcher `platform/LaunchActivity` (extends `SpatialLaunchActivity`) with its WindowContainer meta-data (`pico.spatial.windowcontainer.id` `lobby`, `style` 1 = Planar, `defaultsize` `1440x900`, `resizetype` 2 = ContentSize, `materialbackground` 1); the Application class calls `launch(::mainApp)`; `mainApp` declares the default container (LobbyWindow) and `WindowContainer(id = "theater", …)` per SP-02. Keep every other value the template generates.
- `app/build.gradle.kts`: `noCompress` for `mp4`, `jpg` and `glb` (the DSL the pinned AGP documents, e.g. `androidResources { noCompress += listOf(...) }`).
- From Phase 4: `res/xml/locales_config.xml` (`en`, `zh-CN`) referenced by `android:localeConfig` on `<application>`.
- From Phase 6: release signing and the PICO App ID per TECH-09, plus whatever manifest entries PICO's platform-services docs require.
- `local.properties` keys (never committed): `pico.appId` (Phase 6, optional when the env var is set).
- Debug-only `app/src/debug/AndroidManifest.xml`: exported `DebugCommandReceiver` for action `com.uaybalam.adventio.DEBUG`.

**Permissions**
| Permission | Why | When requested | Behavior if denied |
| --- | --- | --- | --- |
| None added in Phases 0–5 | The app reads only its own assets and private files | — | — |
| Only what PICO's platform-services SDK documents (Phase 6) | Entitlement check and achievements | Per PICO's docs (record each one here and in PROGRESS.md) | Per PICO's docs; the entitlement check's ERROR path (FR-26) |
| Anything the template declares | Template default | n/a | Keep; record in PROGRESS.md. Add nothing else. |

### 5.3 Architecture
- Modules: `:app`, `:core`.
- `:core` packages under `com.uaybalam.adventio.core`:
  - `config/` RunConfig, PlaybackConfig (FR-15, FR-17 timings), TheaterConfigCore (dp geometry), ContentLimits, AchievementConfig, EntitlementConfig.
  - `content/` Genre, Companion, Personality, Equipment, Ability, AbilityKind, Story, Setting, Scene, Option, Epilogue, PropRef, Slot, PropCatalog, PropAsset, ContentBundle, ContentCodec, ContentValidator, ValidationError, LocalizedContent (Phase 4), ClipIds.
  - `nav/` LobbyRoute, LobbyNav, LobbySelection.
  - `run/` Difficulty, RunSetup, Rng, RunState, RunPhase, PauseReason, RunAction, RunEffect, RunEngine, AbilityRules, RunUi (projection), ConfirmArm.
  - `director/` BeatKind, Beat, ClipCue, Director.
  - `video/` ClipPlayback, PlaybackState, PlaybackInput, VideoCommand, OverlayCommand, FailReason.
  - `progress/` Progress, ProgressReducer, AchievementId, AchievementPolicy, AchievementReportQueue (Phase 6), ProgressCodec, RunSnapshot, SnapshotCodec.
  - `platform/` EntitlementResult, EntitlementPolicy (Phase 6).
  - `props/` PropPlanner, PropConstraints, PropPlacement, Vec3.
  - `log/` EvtFormat.
- `:app` packages under `com.uaybalam.adventio`:
  - `platform/` AdventioApp (Application), LaunchActivity, MainApp.kt (`mainApp`), AppContainer, DebugHooks.
  - `ui/windows/lobby/` LobbyWindow, LobbyViewModel, TitleScreen, DifficultyScreen, CompanionScreen, GenreScreen, StoryScreen, NowPlayingScreen, SettingsScreen, SettingsViewModel, LicenseBlockedScreen (Phase 6).
  - `ui/windows/theater/` TheaterWindow, TheaterViewModel, ScreenArea, ConsoleArea, OptionCard, PauseMenu, ResultsPanel, AchievementBanner.
  - `ui/common/` PlaceholderArt, ArtImage, TwoTapButton.
  - `ecs/` VideoPanelAssembler, PropRenderer, PropProbe and VideoProbe (Phase 1, debug use).
  - `domain/` StoryDirector (runs RunEngine + Director + ClipController + PropRenderer for one theater), ClipController (runs ClipPlayback over a VideoBackend and exposes the overlay state), RunRegistry (app-scoped `StateFlow<ActiveRun?>` shared by both windows), ProgressRepository.
  - `data/` `content/` AssetContentRepository; `video/` VideoBackend, ClipSource, CypressVideoBackend, PosterVideoBackend, ClipLibrary, ClipCache; `art/` ArtSource, BundledArtSource; `progress/` FileProgressStore, FileSnapshotStore, InMemoryProgressStore; `settings/` PrefsSettingsStore, AppLocales; `platform/` PlatformServices, PicoPlatformServices (Phase 6); `audio/` UiSfx.
  - `config/` UiConfig, TheaterConfig, VideoConfig, AudioConfig.
  - `log/` CyLog.
  - debug source set `debug/`: DebugHooksImpl, DebugCommandReceiver, DebugSettings, FakePlatformServices. Release source set: no-op DebugHooksImpl.
- State: `LobbyViewModel`, `SettingsViewModel` and `TheaterViewModel` expose `StateFlow<…UiState>`. Unidirectional: UI intent or debug command → ViewModel → StoryDirector / repositories → pure reducers → state. `TheaterViewModel` reads the RunSetup from the container bundle (SP-02) and owns one `StoryDirector`; `RunRegistry` lets the lobby show Now Playing and send End story.
- DI: constructor injection; `AppContainer` (created in `AdventioApp.onCreate`) holds appScope, clock, contentRepository, clipLibrary, clipCache, videoBackendFactory, artSource, progressRepository, settingsStore, snapshotStore, platformServices, runRegistry, uiSfx, debugHooks, debugCommands.
- Threading:
  - Main: Compose, SDK entity/component writes, `CypressMediaPlayer` calls and callbacks (posted to Main), reducer and state-machine calls (pure and fast), timers and position polling (`Dispatchers.Main.immediate` delays).
  - `Dispatchers.IO`: content parsing, clip indexing, clip copies (FILE_COPY), file I/O, art and thumbnail decoding, prop asset copies and model loads (unless the SDK's loader dispatches itself), platform-services calls (unless the SDK requires another thread).
  - `:core` has no threading; everything is synchronous and deterministic (time and randomness are inputs).

### 5.4 Container plan and space transitions
| Container | Type | Default size | Placement | Resize policy | On close |
| --- | --- | --- | --- | --- | --- |
| LobbyWindow | Default WindowContainer, Planar | 1440×900 dp | System default at launch | Fixed (ContentSize, min = max) | With no theater open: the app exits. With the theater open: recorded in Phase 1; the theater keeps working |
| TheaterWindow | WindowContainer `theater`, tag `main`, Planar, Fixed world scale, no material background | 2640×1460 dp × SCALE | System default for a new container | Fixed (ContentSize) | Run abandoned (snapshot from Phase 3), player released, props destroyed; lobby → STORY |
| Video panel | Entity with `VideoPlayerComponent` in the theater's SpatialView | 1600×900 dp in meters | SP-04, z −0.02 m | Scales with SCALE | Destroyed with the window |
| Screen overlays | Compose 2D layer over the panel | 1600×900 dp | SP-03 | With the window | With the window |
| Console | Compose 2D layer | 1600×528 dp | SP-03 | With the window | With the window |
| Props | Entities in the theater's SpatialView | Heights 180–860 dp | SP-05 slots | Scale with SCALE | Destroyed with the window |

Space transitions: none. Adventio stays in the Shared Space; there is no Stage or Full Space.

### 5.5 Input map
| Action | Gaze + pinch | Controller | Keyboard/mouse | SDK component | Feedback |
| --- | --- | --- | --- | --- | --- |
| Buttons, cards, tiles, segment controls, switches, sliders (lobby) | Look + pinch | Ray + trigger | Click / drag | Spatial UI Button, SegmentControl, Switch, Slider; custom tiles with `spatialHoverEffect` | Hover state; system click |
| Choose an option | Look + pinch on a card | Ray + trigger | Click | OptionCard (`spatialHoverEffect` + `clickable`) | Hover lift; 900 ms flip; flip sound (Phase 5) |
| Use REVEAL | Pinch the ButtonChip | Ray + trigger | Click | ButtonChip | Danger mark on the losing card |
| Continue | Pinch | Ray + trigger | Click | Button | Narration advances; the next clip starts within 0.5 s |
| Pause, Resume, Restart, Exit | Pinch | Ray + trigger | Click | IconButton, popup buttons | Pause overlay; armed label on the first tap |
| Video volume | Pinch-drag the slider | Ray + trigger-drag | Drag | Slider | Value label; audio level |
| Language, text size | Pinch a segment | Ray + trigger | Click | SegmentControl | Text changes at once |
| Move or close a window | System | System | System | System window controls | System |

All targets are ≥ `MIN_TARGET_DP = 56` dp with the Spatial UI hover state. No custom keyboard shortcuts. Props and the video panel take no input.

### 5.6 Performance budget
| Metric | Budget | Measured by |
| --- | --- | --- |
| Cold start to interactive LobbyWindow | ≤ 2.0 s | `launch_window_shown elapsed_ms` (headset is the gate) |
| Begin story → theater composed | ≤ 1.5 s | `theater_open_requested` → `theater_opened` |
| Theater composed → intro first frame | ≤ 1.0 s (≤ 2.0 s on a story's first FILE_COPY) | `clip_first_frame clip=<story>/intro ms` |
| Clip cue → first frame | ≤ 500 ms p95 | `clip_first_frame ms` over a full story |
| Loop restart gap | ≤ 150 ms median | `clip_looped gap_ms` |
| Frame rate | Native refresh; no dropped frames during flips, fades, prop fade-in, playback | `pico-cli perf` on the headset |
| Main-thread tasks | None > 16 ms | perf trace |
| Props | ≤ 6 per story, ≤ 10k triangles each, ≤ 60k total, textures ≤ 1024² | `props_placed`; GLB stats from the generator |
| Memory | Lobby baseline (Phase 1); theater playing ≤ baseline + 120 MB; ≤ 10 MB growth over 20 runs | `dumpsys meminfo` |
| Clips | ≤ 150 MB total with thumbnails; ≤ 2.2 Mbps each | `tools/clips.py check` |
| APK | ≤ 200 MB, or the PICO Store limit if lower | Phase 6 release checks |
| Network | 0 requests from app code | No network code; Phase 6 platform SDK traffic only |

### 5.7 Data, persistence, network and platform services
- Persistence: DATA-03–DATA-06 (Phase 3). Content and video: DATA-01, DATA-02 (read-only assets), DATA-07 (cache, FILE_COPY only). Network: none from app code. Platform services: PICO entitlement check and achievements (Phase 6, FR-26, FR-27, OQ-01).

**EVT catalog** (logcat tag `Adventio`, message `EVT <name> k=v …`):
- App and lobby: `app_started` · `content_loaded genres companions stories skipped ms` · `story_invalid id reason` · `clips_indexed final ph missing ms` · `launch_window_shown elapsed_ms` · `lobby_route from to` · `difficulty_selected id` · `companion_selected id` · `genre_selected id` · `story_selected id` · `settings_changed key value` · `locale_applied tag ok` (Phase 4) · `l10n_missing id field` (Phase 4) · `lifecycle container=lobby|theater state=background|foreground`
- Theater: `theater_open_requested story companion difficulty` · `theater_opened ms` · `theater_closed reason=user|end|window_closed|system` · `video_panel_created w_m h_m y_m z_m` · `probe_video mode ok prepared_ms first_frame_ms loop_gap_ms completed_via end_position_ms` (Phase 1) · `probe_props front_ok behind_ok lit_ok hold_ok` (Phase 1, entered from the human's answers via DBG `probe_result`) · `props_placed run count front_allowed ms` · `prop_scaled_to_fit asset slot fit` · `prop_load_failed asset reason` · `clips_copied story count bytes ms ok` (FILE_COPY only)
- Run: `run_started run story companion difficulty seed` · `run_phase run from to scene` · `options_shown run scene order` · `choice_made run scene option losing by` · `ability_used run kind scene charges_left` · `hint_shown run scene` · `rescue run scene kind result` · `run_paused run reason` · `run_resumed run reason` · `run_won run story ms` · `run_lost run story scene ms` · `run_restarted old new` · `run_abandoned run reason` · `run_ignored action phase` (debug) · `story_completed id first difficulty`
- Video: `clip_cued run beat clip loop` · `clip_prepared clip ms` · `clip_first_frame clip ms` · `clip_looped clip gap_ms` · `clip_held clip via` · `clip_failed clip reason` · `clip_missing clip` · `video_paused reason` · `video_resumed`
- Progress and achievements: `achievement_unlocked id run` · `progress_loaded runs wins completed achievements corrupt` (Phase 3) · `progress_saved` · `snapshot_saved run scene` · `snapshot_restored run scene` · `snapshot_cleared reason`
- Platform (Phase 6): `platform_init ok ms` · `entitlement_checked result ms` · `achievement_reported id ok code`
- Sound (Phase 5): `sfx_played name`
- Debug builds only: `debug_cmd cmd arg` · `state route run phase scene clip clip_state props charges` · `art_missing kind id` (Phase 4)

**Debug commands** (debug builds): `pico-cli adb:shell "am broadcast -a com.uaybalam.adventio.DEBUG -p com.uaybalam.adventio --es cmd <cmd> --es arg '<value>'"` (confirm the shell subcommand in Phase 0; phases write this as `DBG <cmd> [arg]`).
| cmd | arg | Effect | Phase |
| --- | --- | --- | --- |
| route | title/difficulty/companion/genre/story/settings | Same as navigating there | 1 |
| difficulty | easy/normal/hard | Same as tapping that card | 1 |
| companion | id | Selects and chooses that companion | 1 |
| genre | id | Same as tapping that genre | 1 |
| story | id | Selects that story and its genre | 1 |
| begin | — | Same as Begin story | 1 |
| end_story | — | Same as End story (no confirm) | 1 |
| dump_state | — | Emits `state …` | 1 |
| probe | — | Runs FR-28 in the open theater | 1 |
| probe_result | "front=1 behind=1 lit=1 hold=1" | Records the human's visual answers as `probe_props` and in `adventio_debug` | 1 |
| video_backend | cypress/poster | Backend for later theaters (persisted in `adventio_debug`) | 1 |
| seed | n | Forces the next run's seed | 2 |
| continue | — | Same as Continue | 2 |
| choose | 1/2/3 or option id | Same as tapping that card (position in shown order) | 2 |
| ability | — | Same as the REVEAL button | 2 |
| pause / resume | — | Same as the pause menu (USER) | 2 |
| background / foreground | — | Feeds the SYSTEM pause signals (FR-12, SP-07) | 2 |
| restart | — | Restart story (no confirm) | 2 |
| exit_story | — | Exit story (no confirm) | 2 |
| results | play_again/try_again/change_companion/change_story/lobby | Same as the Results buttons | 2 |
| hide_clip | clip id or "none" | ClipLibrary treats that clip as missing | 2 |
| complete_story | id | Records a win for that story (FR-13) | 2 |
| reset_progress | — | Same as Reset progress (no confirm) | 2 |
| volume | 0–100 | Settings video volume | 3 |
| kill_now | — | `Process.killProcess(myPid())` | 3 |
| autoplay | safe/losing | StoryDirector picks the first safe option (or the losing one) in each scene and presses Continue as soon as it is allowed | 4 |
| locale | system/en/zh-CN | Same as Settings → Language | 4 |
| text_scale | 1.0/1.25/1.5 | Settings text size | 5 |
| reduce_motion | on/off | Settings reduce motion | 5 |
| entitlement | ok/not_entitled/error | FakePlatformServices result from the next launch (persisted) | 6 |
| report_fail | on/off | FakePlatformServices fails achievement reports | 6 |

## 6. Content inventory
### 6.1 Windows and screens
| Item | Kind | Placeholder | Final |
| --- | --- | --- | --- |
| Title, Difficulty, Companion, Genre, Story, Now Playing, Settings, License blocked | LobbyWindow screens (UI-01–UI-07, UI-17) | Spatial UI components, PicoTheme | Same |
| Video panel | TheaterWindow SpatialView entity (SP-04) | `PH_` clips from `tools/clips.py placeholders` | Final clips from the studio (§6.5) |
| Screen overlays (thumbnail, loss fade, backdrop, chips) | TheaterWindow 2D (UI-08) | Compose | Same |
| Console, option cards, pause menu, results, achievement banners | TheaterWindow 2D (UI-09–UI-12, UI-16) | Compose | Same |
| Props | TheaterWindow SpatialView (SP-05) | `PH_<asset>.glb` from `tools/gen_placeholder_props.py` | `<asset>.glb` from the studio |
| Companion portraits, genre art | PNG via `ArtSource` | `PlaceholderArt` (UI-13) | `assets/art/...` PNGs (§6.10) |
| Story card and Now Playing images | The intro clip's thumbnail | `PH_intro.jpg` | `intro.jpg` |

### 6.2 Content files (docs/content/ → `app/src/main/assets/content/`)
docs/content/ holds `genres.json`, `companions.json` and `stories/<id>.json` × 6, validated on 2026-10-12. Schema (all objects carry `"version": 1` at the top level):
- `genres.json`: `{"genres":[{"id","name","tagline","style","accent","order"}]}`. `style` is the shot-brief prefix; `accent` is `#RRGGBB`.
- `companions.json`: `{"companions":[{"id","name","title","backstory","personality":{"tag","line"},"equipment":{"name","visual"},"visual","presentation","ability":{"kind","name","rescueLine"?,"failLine"?,"videoCue"?}}]}`. (v1.2's `unlockOrder` is gone.)
- `stories/<id>.json`: `{"id","genre","title","logline","setting":{"intro","anchor","video","audio"},"props":[{"asset","slot","yawDeg"}],"scenes":[{"id","situation","video","hint","options":[{"id","text","losing","outcome","video"}]}],"epilogue":{"text","video"}}`. `losing: true` marks the losing option (the field was `deadly` before v1.4). Player-facing fields: `title`, `logline`, `intro`, `situation`, `hint`, `text`, `outcome`, `epilogue.text`. Shot-brief fields (never shown): `anchor`, `setting.video`, `setting.audio`, `scenes[].video`, `options[].video`, `epilogue.video`.
- l10n overlays (Phase 4): `content/l10n/zh-Hans/` mirrors the three file kinds with the FR-25 text fields only, keyed by the same ids.

Reference story excerpt (`fantasy-sunlit-grove`, scene 1; the full file is in docs/content/stories/):
```json
{
  "id": "s1",
  "situation": "A wide, babbling brook blocks your path. You can cross via a sturdy bridge made of woven sunbeams, or hop across a series of oversized, perfectly flat lily pads. Downstream, the water runs shallow and clear over smooth stones.",
  "video": "a wide babbling brook crossed by a glowing bridge of woven sunbeams, with giant flat lily pads and a shallow stony ford downstream",
  "hint": "“Nature's stepping stones often have teeth.”",
  "options": [
    { "id": "s1-a", "text": "Walk across the sunbeam bridge", "losing": false,
      "outcome": "The bridge hums warmly under your boots. You cross high above the bubbling water and step down onto soft, sunny moss.",
      "video": "walking across a glowing bridge of woven sunbeams above a sparkling brook" },
    { "id": "s1-b", "text": "Hop across the giant lily pads", "losing": true,
      "outcome": "The lily pads are actually the open mouths of a giant River-Toad. It swallows you whole in a single, wet gulp.",
      "video": "giant lily pads ripple and rise as an enormous green river toad surfaces beneath them" },
    { "id": "s1-c", "text": "Wade across the shallow ford", "losing": false,
      "outcome": "The water is cold and only knee-deep. Tiny silver fish dart around your boots as you splash across to the far bank.",
      "video": "wading through a shallow clear stream over smooth stones as tiny silver fish dart past" }
  ]
}
```

### 6.3 Companions (`companions.json`)
| id | Name, title | Ability (kind) | Personality | Equipment | Clips |
| --- | --- | --- | --- | --- | --- |
| aldric | Sir Aldric, the Oathbound Knight | Truthsworn (REVEAL) | honorable | a tower-painted shield | presentation |
| rook | Rook Alvarez, the Stuntman | Stunt Double (GUARD) | fearless | a coil of climbing rope | presentation, rescue |
| mara | Captain Mara Quill, the Smuggler Pilot | Lucky Vector (GAMBLE) | cocky | a dented brass compass | presentation, rescue |

Ability effect text (UI-03, built from the kind and the selected difficulty's charges n; plurals in `strings.xml`): REVEAL "Marks the losing option. {n} use(s) per story."; GUARD "Saves you from a losing choice. {n} save(s) per story."; GAMBLE "On a losing choice, a 50/50 chance to save you. {n} tr(y/ies) per story."

### 6.4 Launch stories (`stories/`)
| Genre | id | Title | Losing options | Props (slot: asset) |
| --- | --- | --- | --- | --- |
| FANTASY | fantasy-sunlit-grove | The Sunlit Grove | s1-b, s2-c, s3-a | flanks pine_tree ×2; fronts crystal_cluster, lantern_post; outers rock_cluster, pine_tree |
| FANTASY | fantasy-glass-wyrm | The Glass Wyrm's Pass | s1-c, s2-b, s3-c | flanks crystal_cluster ×2; outers pine_tree ×2; fronts rock_cluster ×2 |
| SCIFI | scifi-red-dust | Red Dust Relay | s1-c, s2-b, s3-c | flanks antenna_mast, light_post; fronts cargo_crate, rock_cluster; outers rock_cluster, console_pillar |
| SCIFI | scifi-arcology-nine | Arcology Nine | s1-a, s2-a, s3-a | flanks light_post ×2; fronts console_pillar, cargo_crate; outers antenna_mast ×2 |
| ACTION | action-night-express | The Night Express | s1-c, s2-c, s3-a | flanks lantern_post ×2; fronts oil_barrel, cargo_crate; outers rock_cluster, pine_tree |
| ACTION | action-avalanche-run | Avalanche Run | s1-c, s2-c, s3-a | flanks pine_tree ×2; outers pine_tree ×2; fronts road_barrier, rock_cluster |

`AchievementConfig.EVERY_PATH` is exactly these six ids.

### 6.5 Video clips (`app/src/main/assets/video/`)
**Inventory (89 clips, 518 s in total):**
| Beat | Clip name | Per | Count | Target length | Loop |
| --- | --- | --- | --- | --- | --- |
| SETTING | `intro` | story | 6 | 8 s | yes |
| SCENARIO | `s1`, `s2`, `s3` | story | 18 | 6 s | yes |
| SAFE | the safe option ids (2 per scene) | story | 36 | 6 s | yes |
| DANGER | the losing option id (1 per scene) | story | 18 | 4 s | no (hold the last frame) |
| EPILOGUE | `epilogue` | story | 6 | 8 s | yes |
| PRESENTATION | `presentation` | companion | 3 | 6 s | yes |
| RESCUE | `rescue` | Rook, Mara | 2 | 4 s | no (hold the last frame) |

Paths: story clips `video/<storyId>/<name>.mp4`; companion clips `video/companions/<companionId>/<name>.mp4`; each with `<name>.jpg` beside it. Placeholders are `PH_<name>.mp4` / `PH_<name>.jpg` in the same folder; a final file with the same name wins (FR-16), and Claude Code deletes the `PH_` pair once the final pair passes `tools/clips.py check`.

**Final clip spec** (enforced by `tools/clips.py check`): MP4 with the moov atom first (faststart); H.264 High profile, yuv420p, 1280×720, constant 24 fps, keyframe at least every 48 frames; video ≤ 2.0 Mbps average and ≤ 2.2 Mbps overall; AAC-LC 48 kHz stereo 96 kbps carrying ambience and music only (no voice); integrated loudness −18 LUFS ± 2; duration = target ± 0.5 s; thumbnail = the clip's first frame as a 640×360 JPG (quality 85). Authoring rules (checked by eye in Phase 5): loop clips end on a frame that matches their first frame and their audio loops cleanly; no on-screen text or logos; no flashes faster than 3 Hz; camera moves only steady or slow; no gore, weapons or injury on screen (the shot briefs already avoid them).

**Shot list:** `docs/video/shotlist.csv` (shipped with this PRD; 89 rows; columns `clip_id, file, thumbnail, beat, loop, target_s, brief`) is the studio's production list and the single source of clip names and lengths. `tools/clips.py shotlist` regenerates it from docs/content/:
- Story clips: `"{genre.style}: {camera} of {setting.anchor}. {action, first letter capitalized}."`, where camera is SETTING "slow aerial establishing shot", SCENARIO "steady first-person view", SAFE "steady first-person view moving forward", DANGER "slow first-person push-in", EPILOGUE "slow wide shot", and the action is that beat's `video` field.
- Companion clips: style "Cinematic film portrait, soft warm key light, shallow depth of field", anchor "a softly lit dark studio backdrop with drifting dust motes", camera "steady medium shot"; action PRESENTATION `"{visual}, holding {equipment.visual}, turns toward the camera"`, RESCUE `"{visual} steps in front of the camera, {ability.videoCue}"`.
- Checks: every brief ≤ 450 characters; no whole-word, case-insensitive match of the deny-list: blood, bloody, bleed, bleeding, gore, gory, corpse, corpses, carcass, dead body, bodies, kill, killed, killing, murder, stab, stabbed, shoot, shooting, shot, gun, guns, gunfire, rifle, pistol, knife, knives, sword, wound, wounded, injury, injured, scream, screaming, torture, severed, skull, skeleton, naked, nude, sexual, explicit, suicide, hanged, hanging, noose, drown, drowned, drowning, die, dies, dying, death, dead, weapon, weapons, bomb, explosion, explode, victim, attack, attacks, hurt, pain, violent, violence.
- `--self-test`: the Sunlit Grove `s1` brief equals `Cinematic high-fantasy film, painterly golden light, rich color: steady first-person view of a sunlit enchanted forest of giant trees with shimmering emerald leaves, golden light shafts and drifting pollen. A wide babbling brook crossed by a glowing bridge of woven sunbeams, with giant flat lily pads and a shallow stony ford downstream.` (338 characters); docs/content/ yields 89 rows; the longest brief is 347 characters.

**Placeholder clips** (`tools/clips.py placeholders --story <id> | --companions | --all`, reading the shot list): background = the genre accent at 60% brightness (companion clips `#7A6FB0` at 60%); centered white text: the clip id (44 px), "{BEAT} · loop|once · {target}s" (32 px) and the elapsed time "t=3.2" (32 px, updated every frame); a 24 px white square that crosses the bottom edge left to right once per clip duration (so a loop restart is visible); a "PH" tag top-left; silent stereo AAC 48 kHz; the final spec's container, codec, size, frame rate and duration at no more than 400 kbps; thumbnail from frame 0.

**Probe clips** (`tools/clips.py probe`, Phase 1, debug assets only, `app/src/debug/assets/video/probe/`): `PH_probe_loop.mp4` (6 s, ffmpeg `testsrc2` pattern, "LOOP" and a frame counter, 440 Hz tone at −24 dBFS) and `PH_probe_once.mp4` (4 s, "ONCE" and a frame counter; its last second is a full-frame white "END" card so a held last frame is recognizable; 660 Hz tone), each with a JPG thumbnail.

**`tools/clips.py check [--story <id> | --companions | --all] [--report <path>]`:** for every shot-list row in scope: final present, `PH_` present or missing; ffprobe codec, profile, pixel format, size, frame rate, duration and bitrate against the spec; audio codec, rate and channels; thumbnail present at 640×360; loudness (final clips only, ffmpeg `ebur128`); the total size of `assets/video/` against PERF-08. Prints one row per clip and exits non-zero on any missing clip or spec violation.

### 6.6 Props catalog (`app/src/main/assets/props/catalog.json`) and placeholders
`catalog.json`: `{"version":1,"props":[{"id","heightDp","halfWidthFrac","file","ph"}]}`, nominal model height 1.0 m with the pivot at the bottom center; `halfWidthFrac` is the largest horizontal distance from the pivot in any direction, divided by the height, so it holds at any yaw (FR-24's fit rule). `tools/gen_placeholder_props.py` (Python 3 stdlib only: `struct`, `json`, `math`) writes each `PH_<id>.glb` from primitives (box, cylinder with 16 segments, cone with 16 segments) with one material per part (`pbrMetallicRoughness.baseColorFactor`, metallic 0, roughness 0.9; with `--unlit`, also `KHR_materials_unlit`), plus `--self-test` (re-reads every GLB: magic, version 2, chunk lengths, triangle count ≤ 1000, and the measured half-width within ±0.02 of the table's `halfWidthFrac`). Recipes in normalized units (overall height 1.0; boxes are width × height × depth; "at y" is a part's base height, "at x" its center offset; tilts rotate about the part's base):

| id | heightDp | halfWidthFrac | Placeholder recipe | Colors |
| --- | --- | --- | --- | --- |
| pine_tree | 760 | 0.30 | trunk cylinder r 0.04 h 0.20; cones r 0.30 h 0.40 at y 0.15, r 0.24 h 0.35 at y 0.40, r 0.17 h 0.35 at y 0.65 | trunk #5A3A22, needles #2E5E3A |
| rock_cluster | 180 | 1.10 | boxes (w×h×d) 1.0×1.0×0.9 at x 0, 0.7×0.7×0.6 at x 0.65 yaw 25°, 0.6×0.5×0.5 at x −0.6 yaw −30° | #6B6B6B |
| crystal_cluster | 300 | 0.26 | cones r 0.10 h 1.0 upright; r 0.08 h 0.75 tilted 20° left; r 0.07 h 0.6 tilted 25° right; r 0.06 h 0.5 tilted 15° back | #7FD6E8 |
| console_pillar | 420 | 0.28 | body box 0.40×0.80×0.30; screen box 0.36×0.20×0.02 at y 0.80 tilted 30° back | body #2B3440, screen #4FA3D9 |
| antenna_mast | 860 | 0.20 | mast cylinder r 0.02 h 1.0; crossbars boxes 0.40×0.02×0.02 at y 0.55, 0.30 at y 0.72, 0.20 at y 0.88 | #9AA3AD |
| cargo_crate | 240 | 0.83 | box 1.3×1.0×1.0; lid box 1.32×0.06×1.02 at y 0.94 | crate #8A6D3B, lid #6E5530 |
| light_post | 780 | 0.09 | post cylinder r 0.03 h 1.0; light box 0.06×0.60×0.06 at y 0.35, x 0.05 | post #2B2B2B, light #E048C8 |
| oil_barrel | 260 | 0.34 | cylinder r 0.33 h 1.0; rings cylinders r 0.34 h 0.03 at y 0.30 and y 0.70 | barrel #3E6E4E, rings #2A4A34 |
| road_barrier | 220 | 1.00 | legs boxes 0.10×1.0×0.30 at x ±0.80; board box 2.0×0.40×0.08 at y 0.50 | legs #5A5A5A, board #D9643A |
| lantern_post | 720 | 0.10 | post cylinder r 0.03 h 0.85; lantern box 0.14×0.18×0.14 at y 0.82 | post #2B2B2B, lantern #F2C14E |

### 6.7 UI reference images (docs/ui/)
| File | Shows | Screens / requirements | Phases |
| --- | --- | --- | --- |
| docs/ui/01_theater_mockup.png | The brief's mockup: the video screen with pine trees standing beside and overlapping its lower corners | TheaterWindow layout, SP-03, SP-04, SP-05, UI-08 | 1, 2, 4 |
| docs/ui/02_director_diagram.png | Director → API, VideoRenderer, PropRenderer, Scene Data, Companion (API = the bundled ClipLibrary, VideoRenderer = the video panel; D-24) | TECH-11, FR-15–FR-18 | 2 |
| docs/ui/03_story_flow.png | Introduction → Scenario → three options (Continue / Lose / Continue) → "Does your companion have an ability to save you?" → rescue line → Scenario 2 | FR-06, FR-08, UI-09, UI-10 | 2 |

Claude Code opens the matching image before building or changing those screens. The PRD's numbers win where they disagree with the pixels.

### 6.8 Audio
| Sound | Placeholder | Final |
| --- | --- | --- |
| Story audio | Inside each clip (AUD-01); placeholder clips are silent | The studio's clips (ambience and music, no voice) |
| Card flip, reveal, rescue, win, lose, achievement | `PH_card_flip.wav` (40 ms click), `PH_reveal.wav` (two 120 ms sine tones 523→784 Hz), `PH_rescue.wav` (three rising 100 ms tones 392/523/659 Hz), `PH_win.wav` (major arpeggio 523/659/784/1047 Hz, 90 ms each), `PH_lose.wav` (falling 330→196 Hz over 500 ms), `PH_achievement.wav` (1047 Hz bell, 400 ms decay), 16-bit mono 44.1 kHz from `tools/gen_placeholder_audio.py` (Phase 5) | Same names without `PH_` if delivered |

### 6.9 Strings (`res/values/strings.xml`, en; `res/values-zh-rCN/strings.xml` from Phase 4)
`app_name` Adventio; `tagline` "Pick the next scene!"; `play` Play; `settings` Settings; `resume_story` "Resume: %1$s — Scene %2$d of 3"; `stats_line` "Stories won %1$d of %2$d · Achievements %3$d of %4$d"; `checking_purchase` "Checking your purchase…"; `difficulty_title` "Choose your difficulty"; `easy` Easy; `normal` Normal; `hard` Hard; `rule_uses` "%1$d ability use(s) per story" (plurals); `rule_hints` "Hints in every scene"; `rule_no_timer` "No timer"; `rule_timer` "20 seconds per choice"; `companion_title` "Choose your companion"; `choose_companion` "Choose %1$s"; `carries` "Carries %1$s"; `genre_title` "Choose a genre"; `won_count` "%1$d of %2$d won"; `coming_soon` "Coming soon"; `story_title` "Choose a story"; `won_on` "Won on %1$s"; `begin_story` "Begin story"; `now_playing` "Now playing: %1$s"; `scene_n` "Scene %1$d of 3"; `end_story` "End story"; `tap_again_end` "Tap again to end"; `continue` Continue; `clip_missing_debug` "Clip missing: %1$s"; `paused` Paused; `resume` Resume; `restart_story` "Restart story"; `tap_again_restart` "Tap again to restart"; `exit_story` "Exit story"; `tap_again_exit` "Tap again to exit"; `use_ability` "Use %1$s (%2$d left)"; `danger` Danger; `you_press_on` "You press on"; `losing_choice` "A losing choice"; `rescue_line` "Or so you thought — %1$s came to your rescue with %2$s."; `you_won` "You win: %1$s"; `story_ends` "Your story ends here"; `play_again` "Play again"; `try_again` "Try again"; `change_companion` "Change companion"; `another_story` "Choose another story"; `lobby` Lobby; `achievement_unlocked` "Achievement unlocked: %1$s"; `more_achievements` "+%1$d more"; `set_video_volume` "Video volume"; `set_sfx` "Sound effects"; `set_text_size` "Text size"; `set_reduce_motion` "Reduce motion"; `set_language` Language; `lang_system` System; `lang_en` English; `lang_zh` 简体中文 (the same in both locales); `reset_progress` "Reset progress"; `tap_again_reset` "Tap again to reset"; `reset_keeps_achievements` "Achievements are kept."; `about` About; `license_title` "Adventio couldn't verify your purchase."; `license_body` "Check that you're signed in to your PICO account and connected, then open Adventio again."; `content_failed` "Content couldn't be loaded. Reinstall the app."; `nothing_playing` "Nothing is playing."; `close` Close; ability effect strings per §6.3 as `ability_effect_<kind>` plurals; achievement strings per §6.11 as `ach_<id>_title` and `ach_<id>_desc`.

### 6.10 Art (optional, `app/src/main/assets/art/`)
- `art/companions/<id>.png` (square, ≤ 1024 px) and `art/genres/<id>.png` (square, ≤ 600 px). `BundledArtSource` decodes PNGs and clip thumbnails off Main with `inSampleSize` to the display size; missing files → `PlaceholderArt`.
- The studio supplies the three portraits, three genre images, the 10 prop GLBs and the app icon (SOW §4.1). Until then everything stays placeholder.

### 6.11 Achievements
Configured by the human in the PICO Developer Console in Phase 6 from `docs/store/achievements.md`, which Claude Code writes from this table. The Chinese is a draft for native review (OQ-02).

| API name | Title (en) | Description (en) | Title (zh) | Description (zh) |
| --- | --- | --- | --- | --- |
| FIRST_WIN | First Win | Win any story. | 首胜 | 赢下任意一个故事。 |
| RESCUED | Saved by a Friend | Get rescued by your companion. | 伙伴相救 | 被你的伙伴救下一次。 |
| LUCKY_BREAK | Lucky Break | Win a 50/50 rescue. | 好运降临 | 在五五开的救援中赢下一次。 |
| HARD_WIN | Steel Nerves | Win a story on Hard. | 钢铁神经 | 在困难难度下赢下一个故事。 |
| FULL_PARTY | Full Party | Win a story with each companion. | 全员出动 | 与每位伙伴各赢下一个故事。 |
| EVERY_PATH | Every Path | Win all six stories. | 踏遍每条路 | 赢下全部六个故事。 |

## 7. Phases

### Phase 0 — Environment & scaffold
**Goal:** An empty Adventio spatial app, built from the PICO CLI `planar` template, launches on the emulator and on the headset, and the dev machine can generate placeholder clips.
**Depends on:** —
**Implements:** TECH-01 (`:core` shell), TECH-02, TECH-06 (prerequisites), D-25, DATA-02 (`noCompress`)

**Part A — Claude Code with the human**
1. Run `node --version` (PICO CLI 0.6.0 needs Node.js 20+; the project baseline is 18+), `npm --version`, `git --version` and `python3 --version` (≥ 3.9), and report.
2. Check ffmpeg: `ffmpeg -version`, `ffprobe -version`, `ffmpeg -hide_banner -encoders` (must list `libx264` and `aac`) and `ffmpeg -hide_banner -filters` (must list `drawtext`). If anything is missing, ask the human to approve an install (macOS: `brew install ffmpeg`) and install only after a yes. Check `git lfs version`; if it's missing, ask whether to install it (D-25) and record the answer.
3. Confirm docs/ui/ holds the three PNGs in §6.7, docs/content/ holds `genres.json`, `companions.json` and 6 files in `stories/`, and docs/video/ holds `shotlist.csv` with a header and 89 rows. If anything is missing, ask the human to copy docs/ui/, docs/content/ and docs/video/ from the PRD bundle, and stop.
4. If `pico-cli --version` fails or is < 0.5.0, ask the human to approve `npm install -g @picoxr/pico-cli@latest`. Install only after a yes.
5. Confirm the setup parameters with the human: project = the repo root's absolute path, scope local, platform spatial, agent tool claude-code.
6. Show the complete command and run it only after explicit approval: `pico-cli setup --agent-tool claude-code --platform spatial --scope local --project "<absolute repo path>"` (check `pico-cli setup --help` first, adjust the flags to what it lists, and show the adjusted command before running).
7. Run `pico-cli doctor --agent-tool claude-code --project "$(pwd)" --platform spatial --format json` and summarize each check as pass/warn/fail. Never run a `--fix` without approval.
8. Create docs/PROGRESS.md (all phases "not started") if it doesn't exist. Tell the human to restart Claude Code in the repo, then stop.

**Part B — Claude Code tasks**
0. Repeat Part A step 3 (docs/ui/, docs/content/ and docs/video/ present); if anything is missing, ask the human for it and stop.
1. Run `pico-cli project create --help` and record its templates and options in CLAUDE.md. Create the project with `--template planar`, name `Adventio`, package `com.uaybalam.adventio`, into the sibling directory `../adventio-scaffold`; move its contents into the repo root without touching docs/. Record the exact command in CLAUDE.md.
2. Record in CLAUDE.md: Spatial SDK BOM, Kotlin, AGP, Gradle wrapper, compileSdk/minSdk/targetSdk, ABI filters, PICO CLI version, Python version, ffmpeg version, Git LFS (yes/no). In PROGRESS.md, note whether the BOM differs from 6.1.9.
3. Run `pico-cli emulator doctor --format json`. Install or create the emulator bundle matching the SDK major.minor (per the PICO emulator skill; long downloads are normal). Record the AVD name and bundle version, and, per the PICO knowledge base, whether the emulator decodes H.264 video.
4. Confirm the window size unit from the generated manifest meta-data (expected dp, `pico.spatial.windowcontainer.defaultsize`) and record it in CLAUDE.md.
5. Create CLAUDE.md from Appendix A, or merge into the one the CLI wrote, keeping everything the CLI wrote. Record the exact `pico-cli` forms for install, launch, logcat, screenshot, recording, shell and perf from `--help` (0.6.0 lists `app:install`, `app:launch`, `app:logcat`, `app:watch-crash`, `capture:screenshot`, `capture:record`, `adb:shell`, `device:shell`, `perf doctor|session|trace|live`).
6. Add module `:core` (Kotlin JVM, the pinned Kotlin plugin, JUnit from the template). Include it in `settings.gradle.kts`, make `:app` depend on it, and add `core/src/main/kotlin/com/uaybalam/adventio/core/CoreInfo.kt` (`const val CORE_VERSION = 1`).
7. Create `core/.../log/EvtFormat.kt` (`fun format(name: String, vararg kv: Pair<String, Any?>): String`, TECH-02) and `app/src/main/java/com/uaybalam/adventio/log/CyLog.kt` (`object CyLog { const val TAG = "Adventio"; fun evt(name: String, vararg kv: Pair<String, Any?>) }` → `Log.i(TAG, EvtFormat.format(...))`). Emit `app_started` from the template's Application `onCreate`.
8. `app/build.gradle.kts`: `noCompress` for `mp4`, `jpg` and `glb` (§5.2; confirm the DSL for the pinned AGP).
9. `.gitignore`: .gradle/, build/, */build/, local.properties, .idea/, *.iml, captures/, .cxx/, *.keystore, *.jks, tools/__pycache__/. Keep docs/evidence/ tracked. If Git LFS is installed: run `git lfs install --local` and write `.gitattributes` tracking `app/src/main/assets/video/**/*.mp4`, `app/src/main/assets/video/**/*.jpg` and `app/src/main/assets/props/*.glb`; otherwise note D-25's rule in PROGRESS.md.
10. Build, install and launch on the emulator; capture the evidence below.

**Files:** Create: CLAUDE.md, .gitignore, .gitattributes (if LFS), core/build.gradle.kts, core/src/main/kotlin/com/uaybalam/adventio/core/CoreInfo.kt, core/src/main/kotlin/com/uaybalam/adventio/core/log/EvtFormat.kt, core/src/test/kotlin/com/uaybalam/adventio/core/{CoreSmokeTest,log/EvtFormatTest}.kt, app/src/main/java/com/uaybalam/adventio/log/CyLog.kt / Modify: settings.gradle.kts, app/build.gradle.kts, the template Application class
**Unit tests:**
- `CoreSmokeTest.coreVersionIsOne` → `CORE_VERSION == 1`.
- `EvtFormatTest.formatsNumbers` → `format("theater_opened", "ms" to 812L, "x" to 0.3f)` equals `EVT theater_opened ms=812 x=0.30`.
- `EvtFormatTest.nullRendersDash` → `format("run_phase", "scene" to null)` equals `EVT run_phase scene=-`.
- `EvtFormatTest.quotesSpaces` → `format("clip_failed", "reason" to "no decoder")` equals `EVT clip_failed reason="no decoder"`.

**Emulator verification (Claude Code):**
- Install and launch → logcat contains `Adventio: EVT app_started` → docs/evidence/phase-0/logcat.txt.
- `pico-cli capture:screenshot` into docs/evidence/phase-0/launch.png → the file exists (a black image is acceptable; note it).
- Error-level logcat for the package shows no FATAL or ANR → docs/evidence/phase-0/errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] If no PICO Space Pro is available, ask PICO for a device or remote testing (SOW §4.4) and record the expected date in PROGRESS.md; the device steps below wait for it.
- [ ] Record the headset's PICO OS build and display refresh rate in CLAUDE.md.
- [ ] Record whether controllers are available for testing.
- [ ] Install the debug APK on the headset with the recorded `pico-cli` install command and launch the app; the template window appears.

**Perf gate:** —
**Out of scope:** app UI, containers, video, content, props.

### Phase 1 — Spatial shell & playback probe
**Goal:** On the headset, the lobby walks through every screen with placeholder data; Begin story opens TheaterWindow beside it with its video panel, console and transparent wings; the probe plays test clips on the panel, aligned with the screen region, loops one and holds the other's last frame; placeholder props stand in front of and behind the window plane; the human records the probe answers; closing, reopening, background and process death behave as specified.
**Depends on:** Phase 0
**Implements:** SP-01, SP-02, SP-03, SP-04, SP-05 (probe placement), SP-06, SP-07 (records), SP-08, FR-01, FR-02, FR-17, FR-18, FR-28, UI-01–UI-07 (placeholder data), UI-08 (thumbnail overlay), UI-09 (static layout), UI-14 (en), TECH-03, TECH-04, TECH-07, TECH-10, PERF-01, PERF-02 (theater composed), PERF-07 (baseline)

**Claude Code tasks:**
1. `platform/`: rename the template entry points to `AdventioApp` (Application, calls `launch(::mainApp)`) and `LaunchActivity` (extends `SpatialLaunchActivity`); `MainApp.kt` declares the default container (LobbyWindow, SP-01) and `WindowContainer(id = "theater", …)` per SP-02. Manifest meta-data per §5.2. Confirm the API in the PICO knowledge base for the pinned SDK version first; if it isn't there, stop and report.
2. `platform/AppContainer.kt`, `platform/DebugHooks.kt` (+ release no-op), `domain/RunRegistry.kt` (`StateFlow<ActiveRun?>`); `config/UiConfig.kt` (MIN_TARGET_DP 56, CONFIRM_ARM_MS 3000, UI-01–UI-07 dp values), `config/TheaterConfig.kt` (SP-03 regions, SCALE 1.0, PROP_FADE_MS 400, VIDEO_Z_M −0.02, VIDEO_CORNER_DP 24), `config/VideoConfig.kt` (SOURCE_MODE, HOLD_MODE LAST_FRAME, POSITION_POLL_MS 50, HOLD_GUARD_MS 100), `core/config/TheaterConfigCore.kt` (SP-05 slot table, ground line −170 dp, screen center +280 dp), `core/config/PlaybackConfig.kt` (PREPARE_TIMEOUT_MS 3000, THUMB_FADE_MS 150, LOSS_FADE_MS 2000). Add `kotlinx-serialization-json` and the serialization plugin to `:core` (record versions).
3. `:core`: `nav/{LobbyRoute,LobbyNav,LobbySelection}.kt` (FR-01, FR-02 without validation), `run/ConfirmArm.kt` (pure: `tap(nowMs)` returns true on the second tap within CONFIRM_ARM_MS), `video/{ClipPlayback,PlaybackState,PlaybackInput,VideoCommand,OverlayCommand,FailReason}.kt` (FR-17), `director/ClipCue.kt`.
4. Lobby UI (`ui/windows/lobby/`): LobbyWindow, LobbyViewModel and the seven screens (UI-01–UI-07) over a hard-coded `PreviewContent` (3 difficulties; the 3 companions from §6.3 with their ids and names; the 3 genres with ids FANTASY, SCIFI, ACTION; the 2 Fantasy stories from §6.4 with their ids and titles; colored boxes with monograms for art). Begin story → `theater_open_requested`, opens the theater with a placeholder RunSetup in the Bundle (SP-02), and switches the lobby to NOW_PLAYING via RunRegistry. Record the PicoTheme type-role mapping in CLAUDE.md. Confirm the API (TitleBar, SegmentControl, Slider, Switch, ButtonChip, backgroundMaterial/Material.Thin, spatialHoverEffect) in the PICO knowledge base for the pinned SDK version first; if it isn't there, stop and report.
5. `ui/windows/theater/TheaterWindow.kt` (a `WindowContainerScope` composable, reading `bundle` as WelcomeSpace's display volume does): a Box with the full-window SpatialView (bottom), the transparent screen region with the thumbnail overlay (UI-08), and the console region (static narration "Probe", three disabled placeholder cards, buttons "Run probe" and "Close"). Emits `theater_opened ms`; Close and the system close control emit `theater_closed reason`. Confirm the API in the PICO knowledge base for the pinned SDK version first; if it isn't there, stop and report.
6. Video: `ecs/VideoPanelAssembler.kt` (SP-04), `data/video/{VideoBackend,ClipSource,CypressVideoBackend,PosterVideoBackend}.kt` (FR-18, TECH-07), `domain/ClipController.kt` (runs ClipPlayback on Main over the backend; exposes `StateFlow<ScreenOverlayState>` for the thumbnail and black overlays). Confirm in the PICO knowledge base for the pinned SDK version first, and stop and report if anything is missing: `CypressMediaPlayer` (construction, every documented `setDataSource` form, `prepareAsync`, `play`, `pause`, `resume`, `seekTo`, `setVolume`, `getDuration`, `getCurrentPosition`, `reset`, `close`, callback registration, threading rules, any looping option), `VideoPlayerComponent`, `MeshResource.createVideoPanel`, `VideoMaterial`, and the `VideoDimensionMode` value for mono 2D video. If the docs list a looping option, record it in PROGRESS.md for a later PRD revision; v1.3 loops with SeekTo(0).
7. `tools/clips.py` with the `probe` subcommand (§6.5) → `app/src/debug/assets/video/probe/PH_probe_{loop,once}.{mp4,jpg}`. `ecs/VideoProbe.kt` (FR-28, debug use only, started by "Run probe" or DBG `probe`). Record the chosen `SOURCE_MODE` in CLAUDE.md and `VideoConfig`. If no mode plays on the emulator, record it, set DBG `video_backend poster`, and continue (D-07, R-02).
8. `tools/gen_placeholder_props.py` with all 10 §6.6 recipes, `--unlit` and `--self-test`; run it into `app/src/main/assets/props/` (PH files; `PH_pine_tree_unlit.glb` too) and commit the outputs. `ecs/PropProbe.kt` (debug use only): in the theater's SpatialView, place `PH_pine_tree.glb` at LEFT_FRONT (z = +0.16 m), `PH_pine_tree.glb` at RIGHT_OUTER (z = −0.12 m), `PH_pine_tree_unlit.glb` at RIGHT_FLANK and a 0.05 m `PH_cargo_crate.glb` marker at the SpatialView origin (D-22); read `METERS_PER_DP` from `LocalPhysicalLengthConverter` (convert 1000 dp) and record it in CLAUDE.md; emit `props_placed`. Confirm the model loader, the converter and how a SpatialView's origin is defined in the PICO knowledge base for the pinned SDK version first; if it isn't there, stop and report.
9. Lifecycle: emit `lifecycle container state` for both windows from each container's lifecycle owner. Record in PROGRESS.md: what happens to the theater when the lobby is closed, and whether the system restores TheaterWindow after process death (and with which bundle).
10. Debug source set: `app/src/debug/AndroidManifest.xml`, `debug/DebugHooksImpl.kt`, `debug/DebugCommandReceiver.kt` (parses `cmd`/`arg`, emits `debug_cmd`, pushes to `debugCommands`), `debug/DebugSettings.kt` (`adventio_debug`). Commands: the Phase 1 rows of §5.7. Emit `launch_window_shown elapsed_ms=<SystemClock.elapsedRealtime() − Process.getStartElapsedRealtime()>` when the lobby first composes. Enable TECH-10 StrictMode.
11. Memory baseline: `dumpsys meminfo` (through the recorded shell command) for the app process with the lobby only, and 10 s into the probe's loop clip → docs/evidence/phase-1/meminfo_*.txt; write the TOTAL PSS values into CLAUDE.md.

**Files:**
- Create:
  - app/src/main/java/com/uaybalam/adventio/platform/{AdventioApp,LaunchActivity,MainApp,AppContainer,DebugHooks}.kt
  - app/src/main/java/com/uaybalam/adventio/ui/windows/lobby/{LobbyWindow,LobbyViewModel,TitleScreen,DifficultyScreen,CompanionScreen,GenreScreen,StoryScreen,NowPlayingScreen,SettingsScreen,PreviewContent}.kt
  - app/src/main/java/com/uaybalam/adventio/ui/windows/theater/{TheaterWindow,ScreenArea}.kt
  - app/src/main/java/com/uaybalam/adventio/data/video/{VideoBackend,ClipSource,CypressVideoBackend,PosterVideoBackend}.kt, app/src/main/java/com/uaybalam/adventio/domain/{RunRegistry,ClipController}.kt
  - app/src/main/java/com/uaybalam/adventio/ecs/{VideoPanelAssembler,VideoProbe,PropProbe}.kt
  - app/src/main/java/com/uaybalam/adventio/config/{UiConfig,TheaterConfig,VideoConfig}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/config/{TheaterConfigCore,PlaybackConfig}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/nav/{LobbyRoute,LobbyNav,LobbySelection}.kt, core/.../run/ConfirmArm.kt, core/.../video/{ClipPlayback,PlaybackState,PlaybackInput,VideoCommand,OverlayCommand,FailReason}.kt, core/.../director/ClipCue.kt
  - tools/gen_placeholder_props.py, tools/clips.py, app/src/main/assets/props/PH_*.glb, app/src/debug/assets/video/probe/PH_probe_{loop,once}.{mp4,jpg}
  - app/src/debug/AndroidManifest.xml, app/src/debug/java/com/uaybalam/adventio/debug/{DebugHooksImpl,DebugCommandReceiver,DebugSettings}.kt, app/src/release/java/com/uaybalam/adventio/debug/DebugHooksImpl.kt
  - core/src/test/kotlin/com/uaybalam/adventio/core/{nav/LobbyNavTest,nav/LobbySelectionTest,run/ConfirmArmTest,video/ClipPlaybackTest,config/TheaterGeometryTest}.kt
- Modify: app/src/main/AndroidManifest.xml, app/build.gradle.kts, core/build.gradle.kts, app/src/main/res/values/strings.xml, the template's launcher/Application classes (renamed)

**Unit tests:**
- `LobbyNavTest`: `play_pushesDifficulty`; `pop_atTitle_isNoOp`; `runActive_stackIsNowPlaying`; `runEnded_changeCompanion_stackEndsAtCompanion` (`[TITLE, DIFFICULTY, COMPANION]`).
- `LobbySelectionTest`: `beginEnabled_onlyWithAllFour`; `changingGenre_clearsStory`.
- `ConfirmArmTest`: first tap arms only; second tap at +2999 ms confirms; at +3001 ms re-arms.
- `ClipPlaybackTest`: a new cue → Black(0, 0), Thumb(visible), Load; Prepared → Play; FirstFrame → Thumb(hidden, 150) and `clip_first_frame`; loop + Completed(clean) → SeekTo(0), Play; loop + Completed(viaError) → Load again, thumbnail stays hidden; Error while PLAYING → same as Completed(viaError); once + Completed(clean) → HOLDING, no command; once + Completed(viaError) → HOLDING and Thumb(visible); Error while PREPARING → FAILED(ERROR), thumbnail stays; Tick at +3001 ms while PREPARING → FAILED(TIMEOUT); a cue with a null video → FAILED(MISSING); the same clip id cued while PLAYING → no command; the same id with fadeToBlackMs 2000 → Black(1.0, 2000) only; Pause while PLAYING → Pause, Resume → Resume; Prepared while paused → no Play until Resume; a late Prepared after a new cue is ignored; Stop → Release.
- `TheaterGeometryTest`: with metersPerDp 0.001 and SCALE 1.0, LEFT_FLANK → (−0.930, −0.170, 0.06) and RIGHT_OUTER → (1.120, −0.170, −0.12); the video panel is 1.600 × 0.900 m at (0, 0.280, −0.02); with SCALE 0.8 the x, y and panel size scale by 0.8 and z doesn't.

**Emulator verification (Claude Code):**
- Launch → `launch_window_shown` → docs/evidence/phase-1/01_launch.txt, 01_lobby.png.
- DBG `route difficulty`, `difficulty normal`, `companion aldric`, `genre FANTASY`, `story fantasy-sunlit-grove` → the matching `lobby_route` and selection EVTs → 02_nav.txt, 02_story.png.
- DBG `begin` → `theater_open_requested`, `theater_opened ms`, `video_panel_created w_m=1.60 h_m=0.90` (with the recorded METERS_PER_DP) → 03_theater.txt, 03_theater.png.
- DBG `probe` → one `probe_video` line per documented mode, at least one with `ok=true` → 04_probe.txt, 04_probe_a.png and 04_probe_b.png taken 1 s apart (different frame counters). If no mode is ok on the emulator: DBG `video_backend poster`, reopen the theater, run the probe again and confirm the probe thumbnail shows (screenshot) → 04_probe_poster.png.
- `props_placed count=4` and `METERS_PER_DP` recorded → 05_props.txt, 05_props.png.
- DBG `end_story` → `theater_closed reason=user`, lobby back at STORY → 06_close.txt.
- Background/foreground with the recorded HOME keyevent → `lifecycle … state=background|foreground` for each window → 07_lifecycle.txt (if the keyevent has no effect on PICO OS, record it and move the check to the human steps).
- Process death: background, kill the package through the shell, relaunch → `app_started`, `launch_window_shown`, no crash → 08_process_death.txt.
- Error scan (FATAL/ANR) → 99_errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] Every lobby screen is readable; tiles and cards highlight on hover; Back works on every screen.
- [ ] Begin story opens TheaterWindow near the lobby. Record its apparent size at the default distance; if it's uncomfortably large or small, record a SCALE value (0.6–1.4) to use from Phase 2 (R-07).
- [ ] Run probe: the test pattern plays inside the screen frame and fills it (no visible gap or overlap at the edges), motion is smooth, and the tone comes from the theater. Record how noticeable the loop restart is (none / slight / jarring).
- [ ] The ONCE clip ends on the white "END" card and stays there (hold yes/no; "no" sets `HOLD_MODE = PAUSE_BEFORE_END` from Phase 2; R-03).
- [ ] Props: is the left tree in front of the window plane (overlapping the screen's lower-left corner)? Is the right tree visible behind the plane through the transparent wing? Do the trees look shaded (not black)? Is the unlit tree (right flank) readable (R-05, R-06)? Give the answers to Claude Code at the start of Phase 2; it records them on CLAUDE.md's probe line (DBG `probe_result "front=<0|1> behind=<0|1> lit=<0|1> hold=<0|1>"` replays them in the app).
- [ ] The origin marker sits at the window's center and looks about 5 cm tall (checks METERS_PER_DP and D-22).
- [ ] Close the lobby while the theater is open and record what happens; close the theater with its system control.
- [ ] With Claude Code, record the headset memory baseline in CLAUDE.md.

**Perf gate:** On the headset: `launch_window_shown elapsed_ms` ≤ 2000; `theater_opened` ≤ 1500 ms after the request; the chosen mode's `first_frame_ms` ≤ 500; `loop_gap_ms` ≤ 150 (record the value if it's higher; PERF-03 is gated in Phase 5).
**Stop rule:** if no source mode plays the probe on the headset, or the panel can't be aligned with the screen region by adjusting `VIDEO_Z_M` and the panel offsets in `TheaterConfig`, stop and report (R-01, R-10, OQ-05).
**Out of scope:** real content, the run engine, clip naming, persistence, Chinese.

### Phase 2 — Core vertical slice (placeholder clips)
**Goal:** On the headset (debug build), the user picks a difficulty, any of the three companions, Fantasy and The Sunlit Grove, and plays all three scenes: every beat cuts to its own placeholder clip, abilities work, rescues and losses follow the brief's flow, Results offer Play again with earned achievements, and the story's six props stand around the screen. Progress and achievements live in memory.
**Depends on:** Phase 1
**Implements:** FR-02–FR-16, FR-19 (if FILE_COPY), FR-20, FR-21, FR-24, DATA-01, DATA-02, DATA-07, UI-01–UI-13 and UI-16 with live data, SP-05, SP-09, TECH-05, TECH-08, TECH-11, AUD-01, D-06, D-08–D-14

**Claude Code tasks:**
1. Content: copy `docs/content/genres.json`, `companions.json` and `stories/fantasy-sunlit-grove.json` into `app/src/main/assets/content/` unchanged; write `app/src/main/assets/props/catalog.json` (§6.6). `:core/content/*` models with `@Serializable`, `ContentCodec`, `ContentValidator` (FR-21), `ClipIds` (FR-16) and `config/ContentLimits.kt`; `data/content/AssetContentRepository.kt` (FR-20). Configure `core/build.gradle.kts` so tests get `systemProperty("contentDir", rootProject.file("app/src/main/assets/content").absolutePath)`, and `propsDir` and `videoDir` likewise.
2. `tools/clips.py`: add `shotlist` (with `--self-test`), `placeholders` and `check` (§6.5). Run `shotlist --self-test` and confirm the regenerated docs/video/shotlist.csv is unchanged; generate placeholders for `--story fantasy-sunlit-grove` and `--companions` (19 clips with thumbnails); run `check` on the same scope.
3. `:core/run`: `Difficulty`, `RunConfig` (FR-03, FR-06 timings), `RunSetup`, `Rng` (FR-05), `RunState`, `RunPhase`, `PauseReason`, `RunAction`, `RunEffect`, `RunEngine` (FR-06–FR-10, FR-12), `AbilityRules` (FR-08), `RunUi` (the console projection: narration, hint, notice, cards with enabled/marked/flipped/face, continueEnabled, abilityButton, timerSeconds, scene, charges).
4. `:core/director/{BeatKind,Beat,Director}.kt` (FR-15).
5. `:core/progress/{Progress,ProgressReducer,AchievementId,AchievementPolicy}.kt` and `config/AchievementConfig.kt` (FR-13, FR-14); `:app/data/progress/InMemoryProgressStore.kt`.
6. `data/video/ClipLibrary.kt` (FR-16) and, only if `SOURCE_MODE = FILE_COPY`, `data/video/ClipCache.kt` (FR-19); `HOLD_MODE` from the Phase 1 answer. `domain/StoryDirector.kt` (owns RunEngine, Director, ClipController and PropRenderer for one theater; executes effects; schedules ticks; feeds `Rescue` and `Finished` to ProgressReducer and AchievementPolicy; logs every §5.7 run, video and achievement EVT; registers the active run in RunRegistry; maps theater lifecycle to Pause/Resume(SYSTEM)).
7. `ecs/PropRenderer.kt` (TECH-08) with `:core/props/{PropPlanner,PropConstraints,PropPlacement,Vec3}` (FR-24); set `TheaterConfig.FRONT_ALLOWED` and `TheaterConfig.LIT_PROPS` from the probe answers on CLAUDE.md's probe line (ask the human if the line is still empty; both default to true), select lit or unlit PH variants from `LIT_PROPS` (generate `--unlit` variants of all 10 assets if it's false), and apply the recorded SCALE.
8. Theater UI: `TheaterViewModel` (RunSetup from the bundle; `StateFlow<TheaterUiState>`), `ScreenArea` (UI-08: thumbnail and black overlays from ClipController, backdrop, title chip, debug clip-missing chip, paused dim), `ConsoleArea` (UI-09), `OptionCard` (UI-10, flip with `graphicsLayer` rotationY), `PauseMenu` (UI-11), `ResultsPanel` (UI-12), `AchievementBanner` (UI-16). Open docs/ui/01_theater_mockup.png and docs/ui/03_story_flow.png before building them. Confirm the API in the PICO knowledge base for the pinned SDK version first; if it isn't there, stop and report.
9. Lobby with real content: the three companions with the UI-03 detail pane and §6.3 effect text; genres (Fantasy enabled; the others "Coming soon" until Phase 4); story cards with the intro thumbnail from ClipLibrary; Begin story with a real RunSetup (FR-04); Now Playing with the live scene number; `ui/common/{PlaceholderArt,TwoTapButton}.kt` and the three `ic_genre_*` vector drawables (UI-13). Remove `PreviewContent`.
10. Results routing (FR-11) and End story from the lobby (FR-12 Exit) through RunRegistry; theater close → `run_abandoned reason=window_closed`.
11. Debug commands: the Phase 2 rows of §5.7; `dump_state` adds run, phase, scene, clip, clip state, props count and charges. Add the test helper `GambleSeeds` (core tests) that finds the smallest seeds ≥ 1 for which a GAMBLE companion on NORMAL who picks the losing option of scene 0 wins and loses the roll; write both seeds into PROGRESS.md.

**Files:**
- Create:
  - app/src/main/assets/content/{genres.json,companions.json,stories/fantasy-sunlit-grove.json}, app/src/main/assets/props/catalog.json
  - app/src/main/assets/video/fantasy-sunlit-grove/PH_*.{mp4,jpg} (14 pairs), app/src/main/assets/video/companions/{aldric,rook,mara}/PH_*.{mp4,jpg} (5 pairs)
  - core/src/main/kotlin/com/uaybalam/adventio/core/content/{Genre,Companion,Personality,Equipment,Ability,AbilityKind,Story,Setting,Scene,Option,Epilogue,PropRef,Slot,PropCatalog,PropAsset,ContentBundle,ContentCodec,ContentValidator,ValidationError,ClipIds}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/config/{RunConfig,ContentLimits,AchievementConfig}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/run/{Difficulty,RunSetup,Rng,RunState,RunPhase,PauseReason,RunAction,RunEffect,RunEngine,AbilityRules,RunUi}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/director/{BeatKind,Beat,Director}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/progress/{Progress,ProgressReducer,AchievementId,AchievementPolicy}.kt
  - core/src/main/kotlin/com/uaybalam/adventio/core/props/{PropPlanner,PropConstraints,PropPlacement,Vec3}.kt
  - app/src/main/java/com/uaybalam/adventio/data/content/AssetContentRepository.kt, data/progress/InMemoryProgressStore.kt, data/video/ClipLibrary.kt, data/video/ClipCache.kt (FILE_COPY only)
  - app/src/main/java/com/uaybalam/adventio/domain/StoryDirector.kt, ecs/PropRenderer.kt
  - app/src/main/java/com/uaybalam/adventio/ui/windows/theater/{TheaterViewModel,ConsoleArea,OptionCard,PauseMenu,ResultsPanel,AchievementBanner}.kt
  - app/src/main/java/com/uaybalam/adventio/ui/common/{PlaceholderArt,TwoTapButton}.kt, app/src/main/res/drawable/ic_genre_{fantasy,scifi,action}.xml
  - core/src/test/kotlin/com/uaybalam/adventio/core/{content/ContentCodecTest,content/ContentValidatorTest,content/ClipCompletenessTest,run/RngTest,run/RunEngineTest,run/AbilityRulesTest,run/GambleSeeds,director/DirectorTest,progress/AchievementPolicyTest,progress/ProgressReducerTest,props/PropPlannerTest}.kt, core/src/test/resources/fixtures/*.json
- Modify: core/build.gradle.kts, tools/clips.py, AppContainer.kt, TheaterWindow.kt, ScreenArea.kt, ClipController.kt, CypressVideoBackend.kt, LobbyWindow.kt, LobbyViewModel.kt, every lobby screen, RunRegistry.kt, TheaterConfig.kt, VideoConfig.kt, DebugHooksImpl.kt, DebugCommandReceiver.kt, DebugSettings.kt, strings.xml; delete PreviewContent.kt

**Unit tests:**
- `ContentCodecTest`: the three real asset files decode; an unknown key is ignored.
- `ContentValidatorTest`: the real files pass; fixtures fail with the expected error: two losing options; four options; a 41-character title; asset `castle`; a duplicate slot; GAMBLE without `failLine`; ability kind `WHISPER`; scene id `s4`; option id `x1-a` in scene `s1`.
- `ClipCompletenessTest`: every `ClipIds` id of the stories and companions present in `contentDir` has a video and a thumbnail (final or `PH_`) under `videoDir`.
- `RngTest`: two Rngs with seed 12345 produce the same first 5 `nextLong()` values; seed 0 works (state never 0); 10,000 `nextInt(3)` draws give each value 30–37%.
- `RunEngineTest` (choose by option id, never by position):
  - `intro_continueBlockedUntil4000`; `present_autoAdvancesToChoose_at2500`; `choose_inPresent_isIgnored`.
  - `safePath_allScenes_reachesWon` with `Finished(won=true)` and beats SETTING, COMPANION, SCENARIO×3, SAFE×3, EPILOGUE in order.
  - `losingPick_withRevealCompanion_isLost` (`Finished(won=false)`, LOSS beat).
  - `guard_normal_rescuesOnce_thenLost`; `guard_easy_rescuesTwice`; `rescue_emitsRescueEffect`.
  - `gamble_win_rescues` and `gamble_loss_showsFailLine` (seeds from `GambleSeeds`).
  - `reveal_marksFatal_spendsCharge_oncePerScene`; `reveal_easy_twoScenes`.
  - `hints_easyEveryScene`; `hints_normalAndHardNever`.
  - `hard_timeoutPicksAnOption_byTimeout`; `pause_shiftsHardDeadline` (pause at +10000 for 5000 → deadline +25000).
  - `paused_ignoresContinueAndChoose`; `systemPause_thenUserPause_resumesOnlyWhenBothCleared`.
  - `sameSeedSameChoices_sameEffects` (determinism); `optionOrder_isPermutation`.
- `AbilityRulesTest`: charges and hints per difficulty from FR-03; GAMBLE win chance 0.5.
- `DirectorTest`: every FR-15 row maps to the expected clip id and loop flag for The Sunlit Grove with rook (SETTING → `fantasy-sunlit-grove/intro` loop; SCENARIO scene 1 → `…/s2`; SAFE `s1-a` → `…/s1-a` loop; DANGER `s2-c` → `…/s2-c` once; RESCUE → `companions/rook/rescue` once; EPILOGUE → `…/epilogue`); LOSS after DANGER `s3-a` returns the same clip id with fadeToBlackMs 2000; COMPANION for aldric → `companions/aldric/presentation`.
- `AchievementPolicyTest`: each FR-14 row unlocks from a minimal progress; nothing unlocks twice; FULL_PARTY needs all three ids; EVERY_PATH needs all six configured ids, and five of them plus an unknown id don't unlock it; newly unlocked ids land in `achievementsPending`.
- `ProgressReducerTest`: runs, wins, losses; best difficulty keeps HARD over NORMAL; a GAMBLE rescue increments rescues and gambleSaves; companionWins collects distinct ids.
- `PropPlannerTest`: metersPerDp 0.001, SCALE 1.0 → pine_tree at LEFT_FLANK = (−0.93, −0.17, 0.06) with scale 0.76 (fit 1); pine_tree at RIGHT_OUTER → fit 184 ÷ 228 = 0.807, scale 0.613 and `prop_scaled_to_fit`; frontAllowed false → LEFT_FRONT at (−0.87, −0.17, −0.04) and flanks at z −0.04; SCALE 0.8 → x, y and scale × 0.8.
- Tools: `python3 tools/clips.py shotlist --self-test` passes; `python3 tools/clips.py check --story fantasy-sunlit-grove --companions` exits 0.

**Emulator verification (Claude Code):** between DBG commands, wait for the EVT line that confirms the previous step (for example the next `run_phase`) before sending the next one.
- DBG `seed 4242`, `difficulty normal`, `companion aldric`, `genre FANTASY`, `story fantasy-sunlit-grove`, `begin` → `theater_opened`, `run_started … seed=4242`, `clip_cued beat=SETTING clip=fantasy-sunlit-grove/intro loop=true`, `clip_first_frame` (or, on the poster backend, the thumbnail screenshot), `props_placed count=6` → 01_begin.txt, 01_intro.png.
- DBG `continue` ×2 → `run_phase` INTRO→COMPANION→PRESENT, `clip_cued` COMPANION `companions/aldric/presentation` and SCENARIO `fantasy-sunlit-grove/s1`, `options_shown` → 02_scene1.txt, 02_scene1.png.
- DBG `ability` → `ability_used kind=REVEAL scene=0 charges_left=0`; the screenshot shows the Danger mark → 03_reveal.txt, 03_reveal.png.
- DBG `choose s1-a`, `continue`, `choose s2-a`, `continue`, `choose s3-b`, `continue` → `clip_cued` SAFE for each option, EPILOGUE, `run_won`, `story_completed id=fantasy-sunlit-grove first=true`, `achievement_unlocked id=FIRST_WIN` → 04_win.txt, 04_results.png (banner visible).
- DBG `results play_again` → `run_restarted`, `clip_cued beat=SETTING` → 05_restart.txt.
- DBG `exit_story`, `companion rook`, `begin`, `continue` ×2, `choose s1-a`, `continue`, `choose s2-c` (losing) → `clip_cued beat=DANGER clip=fantasy-sunlit-grove/s2-c loop=false`, `rescue … kind=GUARD result=saved`, `clip_cued beat=RESCUE clip=companions/rook/rescue`, `achievement_unlocked id=RESCUED`; `continue`, `choose s3-a` (losing) → `run_lost`, `clip_cued beat=LOSS` with the same clip (no reload) → 06_guard.txt, 06_rescue.png, 06_lost.png (faded to black).
- DBG `results lobby`, `seed <win seed>`, `companion mara`, `begin`, `continue` ×2, `choose s1-b` → `rescue … kind=GAMBLE result=saved`, `achievement_unlocked id=LUCKY_BREAK`; DBG `exit_story`, `seed <loss seed>`, `begin`, `continue` ×2, `choose s1-b` → `rescue … result=failed`, `run_lost` → 07_gamble.txt.
- DBG `results lobby`, `difficulty hard`, `begin`, `continue` ×2, then wait 21 s in CHOOSE → `choice_made … by=timeout` → 08_timer.txt.
- DBG `exit_story` (or `results lobby` if the run has ended), `hide_clip fantasy-sunlit-grove/s1`, `difficulty normal`, `begin`, `continue` ×2 → `clip_missing clip=fantasy-sunlit-grove/s1`, the debug chip and the run continuing to CHOOSE (screenshot); DBG `hide_clip none` → 09_missing.txt, 09_missing.png.
- DBG `background`, wait 5 s, `foreground` → `run_paused reason=SYSTEM`, `video_paused`, `run_resumed reason=SYSTEM`, `video_resumed` → 10_lifecycle.txt.
- Error scan → 99_errors.txt.

**Human device steps (PICO Space Pro, debug build):**
- [ ] Play The Sunlit Grove on Normal with each companion: each beat cuts to its own placeholder clip with at most a brief still frame; the console is readable; cards highlight on hover and flip.
- [ ] Use Truthsworn (Sir Aldric): the losing card shows the warning icon and "Danger".
- [ ] Rook: pick a losing card; the rescue line and his rescue clip appear and the story continues. Mara: a losing pick sometimes saves you and sometimes ends the story with her fail line.
- [ ] Hard: the countdown is clear; at 5 s the chip changes style; a timeout picks a card.
- [ ] A loss holds the danger clip and fades it to black.
- [ ] The six props stand around the screen like docs/ui/01_theater_mockup.png; none floats or sinks below the screen's bottom edge.
- [ ] Pause freezes the video and the timer; taking the headset off and on resumes where you were; Exit story closes the theater and returns the lobby to Story select.

**Perf gate:** On the headset: cue → `clip_first_frame` ≤ 500 ms p95 over one full story; no dropped frames during card flips and the prop fade-in (`pico-cli perf`); theater memory ≤ baseline + 120 MB.
**Out of scope:** persistence, the other 5 stories, Chinese, art PNGs, sound effects, platform services.

### Phase 3 — Progress, achievements, settings & resume
**Goal:** On the headset, stories won, achievements, settings and the last selections persist across app and headset restarts, and a run interrupted by process death resumes at the start of its scene.
**Depends on:** Phase 2
**Implements:** FR-13 and FR-14 (persisted), FR-22, FR-23 (all but Language and Sound effects), DATA-03, DATA-04, DATA-05, DATA-06, UI-01 (Resume, stats), UI-05 (badges), UI-07, SP-07 (process death)

**Claude Code tasks:**
1. `:core/progress/{ProgressCodec,RunSnapshot,SnapshotCodec}.kt`; extend `Progress` with `achievementsPending` and `last` (DATA-03).
2. `data/progress/{FileProgressStore,FileSnapshotStore}.kt` (atomic writes, corrupt-file handling, IO dispatcher); `domain/ProgressRepository.kt` (`StateFlow<Progress>`, load at startup, save after every `Finished`, every achievement unlock and every selection change); replace InMemoryProgressStore in AppContainer.
3. `RunEngine.restore(snapshot, content)` → PRESENT(k) with charges, revealed scenes, earned achievements and the RNG replayed to `rngDraws`; StoryDirector writes the snapshot at every phase change from PRESENT(0) on and deletes it on WON, LOST and Exit (FR-22).
4. Title: the Resume button when a valid snapshot exists; Resume opens the theater with Bundle `resume=true`; a TheaterWindow restored by the system without a bundle loads the snapshot, or shows "Nothing is playing." with Close.
5. Lobby: defaults from `last`; the stats line (denominators from the loaded content and the 6 achievements); "Won on {difficulty}" badges; genre counts.
6. `data/settings/PrefsSettingsStore.kt` and `ui/windows/lobby/SettingsViewModel.kt`: Video volume (applied live through ClipController), Text size and Reduce motion (stored now, applied in Phase 5), Reset progress (two taps; FR-23 keeps achievements; `settings_changed key=reset_progress`).
7. Debug: `volume`, `kill_now`.

**Files:**
- Create: core/src/main/kotlin/com/uaybalam/adventio/core/progress/{ProgressCodec,RunSnapshot,SnapshotCodec}.kt, app/src/main/java/com/uaybalam/adventio/data/progress/{FileProgressStore,FileSnapshotStore}.kt, app/src/main/java/com/uaybalam/adventio/domain/ProgressRepository.kt, app/src/main/java/com/uaybalam/adventio/data/settings/PrefsSettingsStore.kt, app/src/main/java/com/uaybalam/adventio/ui/windows/lobby/SettingsViewModel.kt, core/src/test/kotlin/com/uaybalam/adventio/core/progress/{ProgressCodecTest,SnapshotCodecTest}.kt, core/src/test/kotlin/com/uaybalam/adventio/core/run/RunEngineRestoreTest.kt
- Modify: Progress.kt, ProgressReducer.kt, RunEngine.kt, StoryDirector.kt, ClipController.kt, AppContainer.kt, TheaterWindow.kt, TheaterViewModel.kt, LobbyViewModel.kt, TitleScreen.kt, GenreScreen.kt, StoryScreen.kt, SettingsScreen.kt, DebugCommandReceiver.kt, strings.xml; delete InMemoryProgressStore.kt (move it to core tests as a fake)

**Unit tests:**
- `ProgressCodecTest`: a round trip with two completed stories, companionWins and pending achievements; an unknown field is ignored; malformed JSON → the corrupt signal.
- `SnapshotCodecTest`: a round trip; a snapshot older than 24 h → discarded; an unknown story id → discarded.
- `RunEngineRestoreTest`: a run interrupted at PRESENT(1) after one REVEAL and restored from its snapshot produces the same option order and the same later GAMBLE roll as the uninterrupted run with the same seed and choices.
- `ProgressReducerTest` additions: Reset progress clears every FR-23 field and keeps `achievements` and `achievementsPending`.

**Emulator verification (Claude Code):**
- Win The Sunlit Grove → `progress_saved`; kill and relaunch → `progress_loaded runs=1 wins=1 completed=1 achievements=1`; the Title stats line and the story badge (screenshots) → 01_persist.txt, 01_title.png, 01_badge.png.
- Mid-run at scene 2: DBG `kill_now`; relaunch → the Title shows "Resume: The Sunlit Grove — Scene 2 of 3" (screenshot); Resume → `snapshot_restored scene=1`, the same `options_shown order` as before the kill → 02_resume.txt, 02_resume.png.
- Write a corrupt `progress.json` through the shell (`run-as` if available; otherwise skip and note) → relaunch → `progress_loaded corrupt=true`, no crash → 03_corrupt.txt.
- DBG `volume 30` and the other settings changes persist across a relaunch (`settings_changed`, prefs dump) → 04_settings.txt. Reset progress → after relaunch `completed=0` and `achievements` unchanged → 05_reset.txt.
- Error scan → 99_errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] Win a story, restart the headset: the story badge, the achievement count, the volume and the last picks are still there.
- [ ] Force-stop the app mid-scene from the system, reopen it: Resume returns to the start of that scene with the same companion and difficulty.
- [ ] Video volume changes the clip audio while a story plays (use a final clip with audio if one has arrived; placeholder clips are silent).
- [ ] Reset progress needs two taps, clears the badges and keeps the achievements.

**Perf gate:** `progress_loaded` ≤ 100 ms after `app_started`; no frame drops while saving.
**Out of scope:** the other 5 stories, Chinese, art, sound effects, platform services, cloud sync, accounts.

### Phase 4 — All content, clips & Chinese
**Goal:** On the headset, all three genres and all six stories are playable with their props and clips (final where the studio has delivered them, placeholders otherwise), every achievement can be earned, and the whole app can be played in English or Simplified Chinese.
**Depends on:** Phase 3
**Implements:** D-12, D-15, D-21, FR-16 and FR-21 over all content, FR-20, FR-23 (Language), FR-25, DATA-01, DATA-02, §6.2–§6.6, §6.10, UI-04 (all genres), UI-13, UI-14 (zh), R-11, R-12

**Claude Code tasks:**
1. Copy the remaining 5 `docs/content/stories/*.json` into `app/src/main/assets/content/stories/` unchanged. Run `ContentValidatorTest` over everything; if a file fails, make the smallest fix and log it in PROGRESS.md.
2. Clips: `python3 tools/clips.py placeholders --all` (fills every id that has no final clip); ask the human whether final clips or art have arrived and, if so, have them copied under the shot-list names (no `PH_`); run `tools/clips.py check --all --report docs/evidence/phase-4/clips_check.txt`; delete the `PH_` pair of every id whose final pair passes; list final vs placeholder counts in PROGRESS.md.
3. `data/art/{ArtSource,BundledArtSource}.kt` and `ui/common/ArtImage.kt` (§6.10): decode PNGs and thumbnails off Main with `inSampleSize`, cache up to 24 bitmaps, fall back to PlaceholderArt; debug builds emit `art_missing kind id` once per id. Wire art into companion tiles and details, the console chip, genre cards, story cards and Now Playing.
4. Enable all genres; story cards per genre; the Title stats and genre counts take their denominators from the loaded content.
5. Debug autoplay: DBG `autoplay safe|losing` (StoryDirector picks the first safe option, or the losing one, in each scene and presses Continue as soon as allowed).
6. Chinese UI: `res/values-zh-rCN/strings.xml` with every key in `values/strings.xml` (§6.9; achievement strings from §6.11). Keep "Adventio" in Latin letters. Write `docs/l10n/glossary.md` first with the fixed Chinese renderings of the genre names, difficulty names, companion names and titles, ability names and the recurring UI terms, and use it everywhere.
7. Chinese content: `app/src/main/assets/content/l10n/zh-Hans/{genres.json, companions.json, stories/<id>.json × 6}` with the FR-25 text fields only, the same ids, natural Simplified Chinese in the same tone, within the FR-21 limits. `:core/content/LocalizedContent.kt` (FR-25) and the overlay rules in `ContentValidator`; `AssetContentRepository` loads the overlay for the current locale and reloads after a locale change. List every translated file in PROGRESS.md for native review (OQ-02).
8. Language setting: `res/xml/locales_config.xml` (`en`, `zh-CN`) and `android:localeConfig`; `data/settings/AppLocales.kt` wraps `LocaleManager.setApplicationLocales`/`getApplicationLocales` (API 33+; the setting is hidden below that); Settings → Language (UI-07), disabled while a run is active; DBG `locale`. Record in PROGRESS.md what a locale change does to open windows on PICO OS 6 (recreated, closed or untouched). If per-app locales have no effect on PICO OS 6, hide the setting, keep following the system locale and record it (R-12).
9. CJK check: screenshots of the Title, Companion, Story, Settings and a console scene in Chinese at 100% text size (150% is checked in Phase 5 once text size applies); if glyphs are missing or replaced by boxes, stop and report (R-11).

**Files:**
- Create: app/src/main/assets/content/stories/*.json (5 files), app/src/main/assets/content/l10n/zh-Hans/{genres.json,companions.json,stories/*.json}, app/src/main/assets/video/**/PH_*.{mp4,jpg} (the remaining pairs), app/src/main/res/values-zh-rCN/strings.xml, app/src/main/res/xml/locales_config.xml, app/src/main/java/com/uaybalam/adventio/data/art/{ArtSource,BundledArtSource}.kt, app/src/main/java/com/uaybalam/adventio/ui/common/ArtImage.kt, app/src/main/java/com/uaybalam/adventio/data/settings/AppLocales.kt, core/src/main/kotlin/com/uaybalam/adventio/core/content/LocalizedContent.kt, core/src/test/kotlin/com/uaybalam/adventio/core/{props/PropPlannerAllStoriesTest,content/LocalizedContentTest}.kt, docs/l10n/glossary.md
- Modify: app/src/main/AndroidManifest.xml, AppContainer.kt, AssetContentRepository.kt, ContentValidator.kt, LobbyViewModel.kt, SettingsViewModel.kt, CompanionScreen.kt, GenreScreen.kt, StoryScreen.kt, NowPlayingScreen.kt, SettingsScreen.kt, ConsoleArea.kt, StoryDirector.kt (autoplay), DebugCommandReceiver.kt, ContentValidatorTest.kt, ClipCompletenessTest.kt, AchievementPolicyTest.kt

**Unit tests:**
- `ContentValidatorTest`: all 6 stories, 3 companions, 3 genres and the zh-Hans overlays pass; an overlay fixture with an extra option id, and one missing `outcome`, fail.
- `ClipCompletenessTest`: all 89 ids resolve to a video and a thumbnail.
- `LocalizedContentTest`: the overlay replaces every FR-25 field and keeps ids, props, losing flags, shot briefs and accents; a missing overlay field falls back to English for that object and reports it.
- `PropPlannerAllStoriesTest`: for every story, with frontAllowed true and false, at SCALE 1.0, every placement after the fit rule stays within ±1304 dp horizontally (|dx| + halfWidthFrac × heightDp × fit) and its top stays ≤ 884 dp above the ground line; no fit is below 0.6 (the launch content's minimum is 0.807, a pine_tree in an OUTER slot).
- `AchievementPolicyTest` additions: `AchievementConfig.EVERY_PATH` equals the ids in `contentDir/stories`; `FULL_PARTY` equals the ids in `companions.json`.
- Tools: `python3 tools/clips.py check --all` exits 0.

**Emulator verification (Claude Code):**
- `content_loaded genres=3 companions=3 stories=6 skipped=0` and `clips_indexed … missing=0` → 01_content.txt.
- DBG `reset_progress`; for each story with rook: `story <id>`, `begin`, `autoplay safe`, and after `run_won` DBG `results lobby` → `run_won` ×6, `props_placed count=6` ×6, no `clip_missing`, `achievement_unlocked id=EVERY_PATH` after the sixth; one screenshot per genre → 02_all_stories.txt, 02_<genre>.png.
- Wins with aldric and mara (any story, `autoplay safe`) → `achievement_unlocked id=FULL_PARTY` → 03_full_party.txt.
- DBG `autoplay losing` with aldric → `run_lost` → 04_loss.txt.
- DBG `locale zh-CN` → `locale_applied tag=zh-CN ok=true`, `content_loaded` again; Chinese screenshots of the Title, Companion, Story, Settings and a console scene at 100% → 05_zh.txt, 05_zh_*.png. DBG `locale system` afterwards.
- `clips_check.txt` from task 2. Error scan → 99_errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] Copy any final clips, portraits, genre art and prop GLBs that have arrived (names from docs/video/shotlist.csv, §6.6 and §6.10) and tell Claude Code; it re-runs the clip check.
- [ ] Play one Sci-Fi story and one Action story end to end; note typos and tone problems in PROGRESS.md.
- [ ] Each genre's props suit it and stand around the screen like the mockup.
- [ ] Switch Language to 简体中文 and back from Settings: all text changes, nothing is clipped, and Chinese glyphs render cleanly.
- [ ] A native Chinese speaker reviews docs/l10n/glossary.md, `values-zh-rCN/strings.xml` and the overlays, and lists fixes in PROGRESS.md (Claude Code applies them in Phase 5).

**Perf gate:** `content_loaded ms` ≤ 300 in either language; `assets/video/` ≤ 150 MB (`clips.py check`); props ≤ 60k triangles per story (PH ≤ 6k).
**Out of scope:** new stories or companions, final art production, platform services, store materials, sound effects.

### Phase 5 — Polish, performance & accessibility
**Goal:** The app meets every §5.6 budget on the headset, passes the accessibility, comfort and edge-case checks, plays its sound effects, and honors text size and reduce motion in both languages.
**Depends on:** Phase 4
**Implements:** AUD-02, AUD-03, UI-15, D-23, SP-08 and SP-09 (audit), PERF-01–PERF-08

**Claude Code tasks:**
1. `tools/gen_placeholder_audio.py` (stdlib `wave`, `math`) → `app/src/main/assets/audio/PH_*.wav` per §6.8; `data/audio/UiSfx.kt` (SoundPool, `AudioConfig.MAX_STREAMS = 3`) hooked to `Sfx` effects (card_flip at FLIP, reveal at REVEAL, rescue at RESCUE, win at WON, lose at LOST, achievement when Results shows a banner); the Sound effects setting; `sfx_played name`.
2. Text size (UI-15) across the console, option cards and lobby body text in both languages; Reduce motion (D-23) for flips and fades; DBG `text_scale`, `reduce_motion`.
3. Transition polish: the thumbnail fade-out, the loss fade, the prop fade-in (if the opacity component is confirmed), and the console's beat-to-beat text cross-fade (200 ms).
4. Apply the native reviewer's Chinese fixes from PROGRESS.md (re-run the validator).
5. Performance: run the PICO performance-analysis skill with `pico-cli perf` on the headset (the human connects it) for (a) the lobby, (b) the theater during flips and clip switches, (c) a full story. Save the reports to docs/evidence/phase-5/perf_*. Fix every main-thread task over 16 ms and every per-frame allocation in card animations and position polling. If cue → first frame misses PERF-03 on the headset, stop and report with the measurements (OQ-07).
6. Memory: `dumpsys meminfo` after 20 consecutive runs (DBG `autoplay safe` in a loop): growth ≤ 10 MB from run 1 to run 20 → docs/evidence/phase-5/meminfo_soak.txt.
7. Edge cases (each with an EVT check or a unit test): double-tap Begin story → one theater; Begin while a theater is open → disabled; rapid Continue taps → one phase change; Choose during FLIP → ignored; Pause during DANGER → the deadline shifts; background during a USER pause → still paused after foreground; theater closed during DANGER → `run_abandoned`, snapshot kept; End story from the lobby during FLIP → clean close; a clip error mid-loop → reload, the run continues; Language disabled during a run; volume 0 → silent clips; a story replayed 3 times → no growing `clip_prepared ms`.
8. Accessibility audit → docs/evidence/phase-5/a11y.md: every target ≥ 56 dp; text uses PicoTheme roles and meets the Spatial UI size and contrast guidance at 100% and 150% in English and Chinese; icon buttons have content descriptions in both languages; Danger, timer warning and the debug chip use icon + text; every control works with gaze + pinch and with a controller alone; the story is fully playable with sound off and with the poster backend (no video).
9. Comfort audit → docs/evidence/phase-5/comfort.md: no head-locked content; no UI flashing faster than 3 Hz; every final clip reviewed against the §6.5 authoring rules (camera steady or slow, no flashes faster than 3 Hz, no on-screen text, loops seamless); list the clips that fail for the studio.
10. `./gradlew :app:lintDebug`: fix errors; list warnings in PROGRESS.md. Strings audit: no hard-coded user-facing strings in Kotlin; `StringsParityTest` passes.

**Files:**
- Create: tools/gen_placeholder_audio.py, app/src/main/assets/audio/PH_{card_flip,reveal,rescue,win,lose,achievement}.wav, app/src/main/java/com/uaybalam/adventio/data/audio/UiSfx.kt, app/src/main/java/com/uaybalam/adventio/config/AudioConfig.kt, app/src/test/java/com/uaybalam/adventio/StringsParityTest.kt, docs/evidence/phase-5/{a11y.md,comfort.md,perf_*}
- Modify: the files the audits flag (list them in PROGRESS.md); StoryDirector.kt, ClipController.kt, ConsoleArea.kt, OptionCard.kt, ScreenArea.kt, SettingsScreen.kt, PrefsSettingsStore.kt, DebugCommandReceiver.kt, values/strings.xml, values-zh-rCN/strings.xml, the zh-Hans overlays

**Unit tests:**
- `RunEngineTest` additions: `doubleChoose_oneFlip`; `continueSpam_onePhaseChange`; `pauseInDanger_shiftsDeadline`; `userPauseSurvivesSystemCycle`.
- `ClipPlaybackTest` additions: an error mid-loop reloads and keeps the thumbnail hidden; three cues of the same story in a row leave no pending command.
- `StringsParityTest` (`:app` JVM test that parses the two XML files): every key in `values/strings.xml` exists in `values-zh-rCN/strings.xml` with the same format arguments, and the reverse.

**Emulator verification (Claude Code):**
- A win with sound effects on → `sfx_played` for card_flip, win and achievement; with them off → none → 01_sfx.txt.
- DBG `reduce_motion on` → a flip becomes a crossfade (two screenshots) → 02_reduce_motion.txt, 02_crossfade_*.png.
- DBG `text_scale 1.5` → console and lobby screenshots in both languages, no clipped text → 03_text_150_*.png.
- Each task-7 edge case → its EVT evidence → 04_edge_cases.txt.
- Soak memory → meminfo_soak.txt. Lint → 05_lint.txt. Error scan → 99_errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] Three full stories in one sitting: no stutter, no crash, no discomfort.
- [ ] Controller only, then hands only: every control works.
- [ ] Text is readable in a bright and a dim room at 100% and 150%, in English and in Chinese.
- [ ] Sound effects are noticeable but quieter than the clip audio.
- [ ] Clip switches feel like cuts, not loading pauses; loops don't jump.
- [ ] Run the perf captures with Claude Code and confirm every §5.6 row.

**Perf gate:** every §5.6 row is met on the headset.
**Out of scope:** new features, platform services, store materials.

### Phase 6 — Platform services & store readiness
**Goal:** A signed release build installs on the headset, passes PICO's entitlement check, reports achievements to PICO, contains no placeholder assets, and ships with its marketplace materials in English and Chinese.
**Depends on:** Phase 5
**Implements:** D-14, D-28, FR-01 (LICENSE_BLOCKED), FR-26, FR-27, UI-17, PRIV-01–PRIV-03, TECH-09, PERF-08, OQ-01, OQ-04, OQ-06 decisions recorded

**Claude Code tasks:**
1. Find PICO's platform-services path for native Android apps on PICO OS 6 in the PICO knowledge base and developer docs: the SDK artifact and version, initialization, the entitlement check, achievement unlock, required manifest entries (App ID), permissions and threading. Record it in CLAUDE.md. If nothing documents it for PICO OS 6 spatial apps, stop and report (OQ-01).
2. `data/platform/{PlatformServices,PicoPlatformServices}.kt` (interface: `init()`, `checkEntitlement()`, `unlockAchievement(apiName)`), `debug/FakePlatformServices.kt` (DBG `entitlement`, `report_fail`); `:core/platform/{EntitlementResult,EntitlementPolicy}.kt`, `:core/config/EntitlementConfig.kt` (`BLOCK_ON_ERROR` per PICO's documented policy, default false), `:core/progress/AchievementReportQueue.kt`. Add the SDK dependency, the App ID injection (TECH-09) and only the manifest entries and permissions PICO documents; record each in §5.2's table and PROGRESS.md. Confirm every API in the PICO knowledge base first; if it isn't there, stop and report.
3. Entitlement flow (FR-26): Play disabled with "Checking your purchase…" until the result; NOT_ENTITLED → `LobbyNav.resetTo(LICENSE_BLOCKED)` and `LicenseBlockedScreen` (UI-17).
4. Achievement reporting (FR-27) at unlock and after init at each launch. `docs/store/achievements.md`: the six API names, titles and descriptions in both languages (§6.11), unlock conditions, and the icon spec the Developer Console asks for.
5. Release build type: enable R8 only if the template or the knowledge base documents keep rules for the pinned SDK (PICO's SpatialVideo sample ships `isMinifyEnabled = true`); keep rules for kotlinx.serialization and the platform SDK per its docs. Otherwise keep minify off and record why.
6. Signing from the TECH-09 env vars; never in source. Without them, build an unsigned release artifact and say so.
7. Confirm in the PICO developer docs whether the store takes an APK or an AAB for PICO OS 6 spatial apps, and its size limit; build that and record the size against PERF-08 (OQ-04). If it's over the limit, stop and report with `clips.py check` totals.
8. Release checks → docs/evidence/phase-6/release_checks.txt: the merged release manifest has no `DebugCommandReceiver` and no permission beyond §5.2's table; the package contains no `app/src/debug` assets (probe clips) and no `adventio_debug` code paths; list every remaining `PH_` asset (clips, thumbnails, props, audio) — store submission needs zero, so each one goes into PROGRESS.md as a blocker for the studio.
9. Store materials in `docs/store/`: `listing.en.md` and `listing.zh.md` (name, 80-character short description, long description, feature bullets, content notes: fantasy, sci-fi and action peril, no gore), `privacy.en.md` and `privacy.zh.md` (PRIV-03), `assets-checklist.md` (icon sizes, screenshot count and resolution, trailer length and format per PICO's listing requirements, recorded from the docs), and `capture-plan.md` (the DBG sequence that stages each screenshot on the headset: Title, Companion, Story, a theater scene with props, a rescue, Results with an achievement; and a 30–60 s trailer recorded with `pico-cli capture:record`).
10. Icon: use the studio's icon from `design/icon/` if present; otherwise generate a placeholder (three diverging paths under an open book, PicoTheme accent on dark) and list it in PROGRESS.md as a blocker.
11. Record in PROGRESS.md the decisions on OQ-01, OQ-02, OQ-03, OQ-04 and OQ-06.

**Files:**
- Create: app/src/main/java/com/uaybalam/adventio/data/platform/{PlatformServices,PicoPlatformServices}.kt, app/src/debug/java/com/uaybalam/adventio/debug/FakePlatformServices.kt, app/src/main/java/com/uaybalam/adventio/ui/windows/lobby/LicenseBlockedScreen.kt, core/src/main/kotlin/com/uaybalam/adventio/core/platform/{EntitlementResult,EntitlementPolicy}.kt, core/src/main/kotlin/com/uaybalam/adventio/core/config/EntitlementConfig.kt, core/src/main/kotlin/com/uaybalam/adventio/core/progress/AchievementReportQueue.kt, core/src/test/kotlin/com/uaybalam/adventio/core/{platform/EntitlementPolicyTest,progress/AchievementReportQueueTest}.kt, docs/store/{achievements,listing.en,listing.zh,privacy.en,privacy.zh,assets-checklist,capture-plan}.md, docs/evidence/phase-6/release_checks.txt
- Modify: app/build.gradle.kts, app/proguard-rules.pro (if R8 is enabled), app/src/main/AndroidManifest.xml, AdventioApp.kt, AppContainer.kt, LobbyNav.kt, LobbyWindow.kt, LobbyViewModel.kt, TitleScreen.kt, ProgressRepository.kt, DebugCommandReceiver.kt, app/src/main/res/mipmap-* (icon), both strings.xml files

**Unit tests:**
- `EntitlementPolicyTest`: ENTITLED → proceed; NOT_ENTITLED → block; ERROR and timeout → proceed with a retry flag when `BLOCK_ON_ERROR` is false, block when it's true.
- `AchievementReportQueueTest`: success and "already unlocked" remove the id; a failure keeps it; an id is never queued twice; the queue is unchanged after a codec round trip.
- `LobbyNavTest` addition: `resetTo(LICENSE_BLOCKED)` makes Back a no-op.
- All existing tests pass on the release variant (`./gradlew testReleaseUnitTest`, plus `:core:test`).

**Emulator verification (Claude Code):**
- Debug build: DBG `entitlement not_entitled`, relaunch → `entitlement_checked result=NOT_ENTITLED`, the UI-17 screen (screenshot) → 01_blocked.txt, 01_blocked.png. DBG `entitlement error`, relaunch → `result=ERROR`, Play enabled → 02_error.txt. DBG `entitlement ok`.
- Debug build: DBG `report_fail on`, win a story → `achievement_reported ok=false`, the id still pending; DBG `report_fail off`, relaunch → `achievement_reported ok=true` → 03_reports.txt.
- Release build: install and launch → `launch_window_shown`, `platform_init`; sending DBG `dump_state` produces no `debug_cmd` line (the receiver is absent) → 04_release.txt.
- Error scan → 99_errors.txt.

**Human device steps (PICO Space Pro):**
- [ ] Create the app in the PICO Developer Console and record the App ID in `local.properties` (`pico.appId`) and CLAUDE.md; configure the six achievements from docs/store/achievements.md; add a test account.
- [ ] Generate a keystore, set the env vars, rebuild signed; install; the purchase check passes on the test account; earn First Win and see it in PICO's achievements UI.
- [ ] Restart the headset: progress, achievements and settings persist; with Wi-Fi off, the app follows the recorded ERROR policy (FR-26), and pending achievements report after reconnecting and relaunching.
- [ ] Review the listings and privacy text in both languages (a native speaker for Chinese); run a store-name and trademark check for "Adventio" (OQ-06).
- [ ] Capture the screenshots and the trailer with Claude Code per docs/store/capture-plan.md, using final clips and art.

**Perf gate:** release cold start ≤ 2.0 s on the headset; package size within PERF-08; `entitlement_checked ms` ≤ 3000 on the headset with Wi-Fi.
**Out of scope:** submitting or publishing the listing, in-app purchases, accounts, cloud saves, voice-over, a Full Space theater mode.

## 8. Risks & open questions
- OQ-01 **Platform services on PICO OS 6.** The SOW's acceptance requires a working purchase check and achievements, but the Spatial SDK samples show no platform-services API, and this PRD couldn't confirm a documented entitlement or achievements API for PICO OS 6 spatial apps. Blocks: Phase 6. Fallback: ask PICO's contact (SOW §4.4) for the supported path for PICO OS 6 spatial apps; until then local achievements keep working, and the release checks list the gap.
- OQ-02 **Chinese localization.** SOW §9.1 assumes English and Chinese for every app, while §4.3 proposes excluding localization. v1.3 includes Chinese with Claude Code's drafts and needs a native-speaker review before submission. Blocks: Phase 6 listing. Fallback: ship English only by deleting `values-zh-rCN/`, the overlays and the Language setting (isolated in Phase 4).
- OQ-03 **Clip production.** 89 final clips (518 s) plus thumbnails are the critical path for 25 October, and the 5-star criteria ("good-looking visuals, high content completeness") depend on them. Open: who renders them, with which tool, and that tool's license for commercial use of its output. Blocks: Phase 6 materials and the rating. Fallback: placeholders keep every phase unblocked; the release checks list every missing clip.
- OQ-04 **Store package and size.** APK or AAB for PICO OS 6 spatial apps, and the store's size limit. Blocks: Phase 6. Fallback: lower the clip bitrate to 1.5 Mbps (about 100 MB of video).
- OQ-05 **Packaged-file playback.** The SpatialVideo sample plays an HTTPS URL; how `CypressMediaPlayer` opens files inside the APK is unconfirmed. Blocks: Phase 1. Fallback: FILE_COPY (FR-19), which costs a one-time copy of about 22 MB per story and up to about 140 MB of cache.
- OQ-06 **Final art and name check.** Three portraits, three genre images, 10 prop GLBs and the icon are needed from the studio; "Adventio" needs a store-name and trademark check. Blocks: Phase 6 listing.
- OQ-07 **Double-buffered clip switching.** If cue → first frame misses PERF-03 on the headset, a second player and panel could prepare the next clip in the background (the next beat is known when Continue is pressed). Blocks: none; a PRD revision if Phase 5 measures a miss.
- OQ-08 **Full Space theater mode.** A Mixed Stage with room-scale props. Blocks: none; a later version.
- R-01 `CypressMediaPlayer` may not play packaged clips inside a Planar window's SpatialView on the headset. Blocks: Phase 1. Fallback: stop; a PRD revision would evaluate Android's `MediaPlayer` on a `TextureView` in an `AndroidView` (unconfirmed in spatial windows).
- R-02 The emulator may not decode H.264. Blocks: Phase 1–5 emulator video checks. Fallback: `PosterVideoBackend` on the emulator; video acceptance on the headset.
- R-03 The last frame may not stay on the panel after `onCompleted`. Blocks: none. Fallback: `HOLD_MODE = PAUSE_BEFORE_END`.
- R-04 Loop restarts by `seekTo(0)` may stutter. Blocks: none. Mitigation: GOP ≤ 48 frames, loop-matched first and last frames, `clip_looped gap_ms` measured; a documented looping option replaces it in a later revision.
- R-05 Planar windows may clip content in front of the window plane. Blocks: Phase 1 probe. Fallback: `frontAllowed = false` (FR-24).
- R-06 Lit placeholder props may render black in a window. Blocks: Phase 1. Fallback: unlit variants; if both fail, stop and report.
- R-07 The theater's physical size at Fixed world scale is unknown. Blocks: Phase 1. Fallback: `TheaterConfig.SCALE`.
- R-08 PICO Space Pro may not be available in time (SOW risk 5). Blocks: human device steps. Fallback: emulator evidence first; ask PICO for a device or remote testing; device checklists run when hardware arrives.
- R-09 Closing the lobby while the theater is open may end the app. Blocks: none. Mitigation: recorded in Phase 1; the theater's console is self-sufficient.
- R-10 The video panel (an entity behind the window plane) may not line up with the 2D screen region, or the 2D layer may hide it. Blocks: Phase 1. Fallback: tune `VIDEO_Z_M` and the panel offsets in `TheaterConfig`; stop and report if no setting works.
- R-11 PicoTheme typography may lack CJK glyphs. Blocks: Phase 4. Fallback: a system CJK font family in the theme's Chinese text styles (a PRD revision if it needs a bundled font).
- R-12 A locale change may recreate or close spatial windows, or per-app locales may not work on PICO OS 6. Blocks: none. Mitigation: Language is disabled during a run; fallback to the system locale.
- R-13 About 150 MB of video makes the APK large and slow to install and copy. Blocks: Phase 6. Mitigation: PERF-08 budgets, `clips.py check` totals, the bitrate fallback in OQ-04.
- R-14 Two weeks for seven phases with one developer. Blocks: the 25 October target. Mitigation: phases sized for one session each; clips and art produced in parallel by the studio; placeholders never block a phase.

## Appendix A — CLAUDE.md
Project: Adventio. A choose-your-own-adventure game for PICO OS 6: each scene plays as a bundled video on a floating theater screen, and one of three choices ends your story unless your companion saves you. Full spec: docs/PRD.md. Progress: docs/PROGRESS.md. Evidence: docs/evidence/.
Stack (recorded in Phase 0): PICO CLI, PICO Spatial SDK, Kotlin, AGP, Gradle, compileSdk/minSdk/targetSdk, emulator image, headset OS version, Python, ffmpeg, Git LFS (yes/no).
Window size unit: dp (manifest `pico.spatial.windowcontainer.defaultsize`, per PICO's samples; confirmed in Phase 0). METERS_PER_DP: <recorded in Phase 1>. Video SOURCE_MODE and HOLD_MODE: <recorded in Phase 1>. TheaterConfig.SCALE and probe answers (front/behind/lit/hold): <recorded at the start of Phase 2 from the Phase 1 human checks>. Platform-services SDK and App ID: <recorded in Phase 6>.
Log tag: Adventio

Commands:
- Build: ./gradlew :app:assembleDebug
- Unit tests: ./gradlew testDebugUnitTest, plus :core:test if the core module exists.
- Lint: ./gradlew :app:lintDebug
- Environment check: pico-cli doctor --agent-tool claude-code --project "$(pwd)" --platform spatial --format json
- Placeholder props: python3 tools/gen_placeholder_props.py --out app/src/main/assets/props · python3 tools/gen_placeholder_props.py --self-test
- Clips: python3 tools/clips.py shotlist [--self-test] · python3 tools/clips.py probe · python3 tools/clips.py placeholders --story <id> | --companions | --all · python3 tools/clips.py check --all [--report <path>]
- Emulator, install, launch, logs, screenshot, recording, profiler (verify each with `--help` in Phase 0 and correct this list; 0.6.0 accepts both `group:cmd` and `group cmd`):
  - Emulator: `pico-cli emulator doctor --format json` · `pico-cli emulator start` · `pico-cli emulator status --format json` · `pico-cli emulator stop`
  - Install: `pico-cli app:install app/build/outputs/apk/debug/app-debug.apk`
  - Launch: `pico-cli app:launch com.uaybalam.adventio`
  - Stop: `pico-cli app:stop com.uaybalam.adventio`
  - Logs: `pico-cli app:logcat --package com.uaybalam.adventio` (errors: add the level filter `--help` lists)
  - Crash watch: `pico-cli app:watch-crash com.uaybalam.adventio`
  - Screenshot: `pico-cli capture:screenshot` (output path per `--help`) → docs/evidence/phase-N/<name>.png
  - Recording: `pico-cli capture:record` → docs/evidence/phase-N/<name>.mp4
  - Profiler: `pico-cli perf doctor` · `pico-cli perf session|trace|live` (options from `--help`)
  - Shell: `pico-cli adb:shell "<command>"` (or `pico-cli device:shell`; never `input tap` for spatial containers)
  - Debug input (debug builds): `pico-cli adb:shell "am broadcast -a com.uaybalam.adventio.DEBUG -p com.uaybalam.adventio --es cmd <cmd> --es arg '<value>'"` (written "DBG <cmd> [arg]" in docs/PRD.md)

Rules:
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
- Project-specific: the app has no network code; only the Phase 6 platform-services SDK talks to PICO. Content in `assets/content/` is copied from docs/content/ and only edited to fix a validation failure (logged). Clip names and lengths come from docs/video/shotlist.csv; final clips replace `PH_` clips under the same names and must pass `tools/clips.py check`. Video plays only through `ClipController` → `VideoBackend`; never create a second player or panel. Never commit final clips without Git LFS (D-25). Chinese text follows docs/l10n/glossary.md.

Definition of done: the app builds, unit tests pass, it installs and launches on the emulator without a crash or ANR, the evidence is saved, docs/PROGRESS.md is updated, and the human checklist is printed.

## Appendix B — Changelog
v1.0 — Initial PRD.
v1.1 — Removed the Horror genre and its three stories (The Sunken Crypt, The Pale Forest, The Blind Observatory). Launch content is now Fantasy, Sci-Fi and Action, 3 stories each (9 stories for 9 unlockable companions). Dropped the `gravestone` prop (used only by Horror; 15 catalog assets) and the `ic_genre_horror` glyph. Affects Phases 0 (content check), 1 (preview genres, prop recipes), 2 (genre glyphs, unlit variants, scope), 3 and 4 (scope), 5 (content counts, tests, verification, human steps) and 7 (store content notes); no phase has started.
v1.2 — Renamed the app to Adventio with the tagline "Pick the next scene!". applicationId, namespace and package paths become `com.uaybalam.adventio`; the log tag, Application class, preferences, bridge, token worker and env-var names follow the new name (D-01); OQ-08 becomes a name and trademark check. Affects Phases 0–7 (paths, commands and identifiers only); no phase has started.
v1.3 — Aligned with the Statement of Work v0.3 (Adventio M1 scope, target 25 October 2026).
- Removed live Reactor Visko Orbis streaming and everything that served it: the WebView, the JS bridge, `web/theater/`, esbuild, the Reactor JS SDK, the fake engine, the token service and Worker, the Director's prompts, the video session state machine, the INTERNET permission, the network security config, the Reactor BuildConfig fields and `local.properties` keys, the "Live AI video" and "Generated sound" settings, and the cost and moderation risks.
- Added 89 bundled clips with thumbnails (D-04, §6.5), the shot list in docs/video/, `tools/clips.py`, and playback through `CypressMediaPlayer` and `VideoPlayerComponent` (D-05–D-07, FR-15–FR-19, SP-04); Phase 1's WebView probe became a playback probe (FR-28).
- Cut the content to 3 companions (Sir Aldric, Rook Alvarez, Captain Mara Quill; REVEAL, GUARD, GAMBLE) and 6 stories (two per genre); removed companion unlocks and the WHISPER, FIRST_WHISPER and TREMOR abilities; scene hints now show on Easy (D-13); the props catalog is 12 assets (dead_tree, banner_pole and street_lamp dropped).
- Added six achievements (FR-14, §6.11), PICO's entitlement check and achievement reporting (FR-26, FR-27, UI-17), English and Simplified Chinese (D-15, FR-25), and store materials in both languages.
- Phases go from 8 to 7: Phase 0 (environment; adds the ffmpeg, Python and Git LFS checks; drops the Reactor key), 1 (shell and playback probe), 2 (vertical slice with placeholder clips), 3 (progress, achievements, settings and resume; was Phase 4), 4 (all content, clips and Chinese; was Phase 5), 5 (polish; was Phase 6), 6 (platform services and store; was Phase 7). Every phase is affected. If v1.2 phases were already completed, delete `web/theater/`, `services/token-worker/`, the WebView and bridge classes, `androidx.webkit`, the INTERNET permission, `network_security_config.xml`, the Reactor BuildConfig fields and the `reactor.*` keys, then redo Phase 1's probe and continue from the first incomplete v1.3 phase.

v1.4 — Win and loss wording. Every "survive/survived" in player-facing text becomes "win/won" ("Stories won 0 of 6", "n of 2 won", "Won on {difficulty}", "You win: {title}"), and every "fatal/deadly" becomes "losing" ("A losing choice", "Marks the losing option"). Renames: content field `deadly` → `losing` (docs/content/ updated and re-validated; the shot list is unchanged); `choice_made` field `fatal` → `losing`; string keys `survived_count` → `won_count`, `survived_on` → `won_on`, `you_survived` → `you_won`, `fatal_choice` → `losing_choice`; achievement API names `FIRST_SURVIVAL` → `FIRST_WIN` (title "First Win") and `HARD_SURVIVAL` → `HARD_WIN`; DBG `autoplay safe|losing`; test `losingPick_withRevealCompanion_isLost`. Red Dust Relay scene 2 now says "the uplink is down". Android's "process death", the logcat FATAL level and the shot-brief deny-list keep their wording. Affects Phases 1 (lobby strings), 2 (content field, events, card and Results text, achievement ids, tests, DBG), 3 (stats line, badges), 4 (content copy, autoplay, Chinese achievement text) and 6 (achievement API names, store docs). If any of these phases is already complete, apply the renames in code, assets and tests before continuing.

v1.5 — The Sunlit Grove (`fantasy-sunlit-grove`) replaces The Drowned Library as the second Fantasy story and as the Phase 2 vertical-slice story. Its three scenes, losing options, hints, intro and epilogue come from the supplied story; a third, safe option was added to each scene (wade across the shallow ford; climb the old oak; ask the tree to choose), with one sentence added to each situation to introduce it, plus outcomes for the safe options, shot briefs and props. docs/content/ and docs/video/shotlist.csv are updated and re-validated (still 6 stories and 89 clips). `stone_pillar` and `brazier` were only used by The Drowned Library, so the props catalog drops to 10 assets. Affects Phases 1 (preview story, DBG ids, prop generator), 2 (content file, placeholder clips, DirectorTest, PropPlannerTest, every option id in the emulator checks), 3 (story name in checks), 4 (EVERY_PATH ids, all-story loop) and 6 (achievement and store copy). If Phase 2 or later is already complete, swap the story file, regenerate its clips and remove the two unused props.
