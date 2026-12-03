# Adventio: VibeLab submission

Answers for the VibeLab submission form, field by field, in the form's order. Paste the text in each code block as it is, or upload the file at the full path given. The *Internal* notes hold the evidence, the limit and the risks; they don't go in the form.

- **Build described:** `app-release.apk`, versionName 1.0.0, a release build signed with Adventio's release key, with the room mesh off, made 2026-12-02 17:55 (UTC−8) from commit `bf77da2` (field 18), SHA-256 `4910b4d9acb2f2ce…cf08a0b9`.
- **Checked:** 2026-11-29, and again on 2026-12-02 for the mesh change, against the APK (aapt2, apksigner), the content files, the code and the git history. Where the docs disagree with the build, the build wins; the notes say where.
- **Reference:** the Neon Marimba file (`D:\UayBalamStudios\Repos\PICOXR-NeonMarimba\docs\SUBMISSION.md`) isn't on this PC (there's no D: drive), so this file follows the structure in the submission prompt.

## Answers

| # | Field | Answer | State |
| --- | --- | --- | --- |
| 1 | Name * | Adventio | Ready |
| 2 | APK Upload * | `app-release.apk` (1.0.0, release build signed with the release key, 745.2 MB) | Ready; see the PICO Store blocker in its note |
| 3 | Category * | Game | Ready (recommended) |
| 4 | Tag * | Casual & Puzzle | Ready (recommended) |
| 5 | Version Number * | 1.0.0 | Ready |
| 6 | Version description * | Section 6 (879 of 1000 characters) | Ready |
| 7 | One-Sentence Description * | Filmed adventures where you pick the next scene, and a wrong pick can end it. (77 of 80) | Ready; no contract line was given |
| 8 | Description * | Section 8 (439 words) | Ready |
| 9 | Icon * | `docs\submission\icon.jpg` (1024×1024 JPEG, 42 KB) | Ready |
| 10 | App Poster * | `docs\submission\poster.jpg` (2560×1440 JPEG, 0.67 MB) | Ready (approved 2026-11-29) |
| 11 | Screenshots * | `docs\submission\screenshot-1-storybook.jpg` to `screenshot-7-arcology-nine.jpg` (seven, 2560×1440 JPEG, 0.39–0.60 MB each) | Ready (approved 2026-11-29) |
| 12 | Video | None | Optional: waiting for your call |
| 13 | Tech Stack * | PICO Spatial SDK (native Android) | Waiting: the option list (only Unity seen) |
| 14 | Features * | MR | Ready |
| 15 | AI IDE Tools * | Claude Code | Waiting: the option list |
| 16 | AI Model * | Claude Opus | Ready |
| 17 | Repository Permissions * | Private | Ready |
| 18 | Commit ID or Git Tag * | bf77da26dcac4c2cb1a903dce89c1e6abf9e02e7 | Ready |

## 1. Name *

```text
Adventio
```

*Internal:* The name the headset shows: aapt2 reads `application-label:'Adventio'`, which is `app_name` in `app/src/main/res/values/strings.xml`. 8 of 30 characters, letters only.

## 2. APK Upload *

Upload (only for review):

```text
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\app\build\outputs\apk\release\app-release.apk
```

*Internal:*
- **What it is:** a release build. App name Adventio, package `com.uaybalam.adventio`, versionName 1.0.0, versionCode 1, minSdk and targetSdk 35, arm64-v8a only. minSdk 35 means it installs only on PICO OS 6.
- **File:** 745,173,860 bytes (745.2 MB), built 2026-12-02 17:55:05 (UTC−8) by `:app:assembleRelease -Padventio.versionName=1.0.0`, the project's own version property (the one CI uses for tags).
- **SHA-256:** `4910b4d9acb2f2ceaaa6c01867c20e01d7fa6db069f5a6548d3131bccf08a0b9`. Check it before uploading: another release build overwrites this file (a debug build doesn't).
- **Debuggable:** no. The debug-only tools live in the `debug` source set (the DBG command receiver and its manifest entry), and aapt2 finds no debug receiver in this APK. R8 is off (`isMinifyEnabled = false`), as in every build of the project.
- **Signing:**
  - Signed v1 (JAR) and v2 with Adventio's release key: certificate `CN=Uay Balam Studios, O=Uay Balam Studios, C=UK`, SHA-256 `bb7984f1876057fc7e955f13176d8711b96481579eb5e57679543f2f42425342`, RSA 4096, valid until 2054-04-16.
  - `apksigner` verifies it. It reports v1 only when checking as if for older Android (`--min-sdk-version 18`), since minSdk 35 needs only v2.
  - The keystore is `%USERPROFILE%\.android\adventio-release.jks`, outside the repo. The build reads it from `local.properties` (CLAUDE.md, "Release signing").
  - This is the store key: back up the keystore and its password together.
- **Commit:** built from `bf77da26dcac4c2cb1a903dce89c1e6abf9e02e7` (field 18). The only uncommitted file was this one. That commit is `main` (with the submission and the release signing config, merged in pull request 24) plus the room mesh turned off.
- **Checks:**
  - Android lint's release checks (`lintVitalRelease`) passed.
  - `tools/ci/check_apk.py` passed: 297 assets, the 262 of stored types all uncompressed, no Git LFS pointer packed.
  - All 44 clips of the three shown stories are final (`clips_indexed final=44 ph=0 missing=0`).
- **Emulator:**
  - This exact file was installed fresh on Pico_Emulator_6_1 (PICO OS 6.1 emulator) on 2026-12-02 at 17:56 and launched cleanly: window in 6.1 s, content in 97 ms, all 44 clips final, and no crash, ANR or app error. It wasn't played through, and DBG commands don't work on a release build.
  - The mesh-off checks ran on the debug build of the same commit: the room opens with no mesh tracking, and the gate draws whole (`docs/evidence/mesh-off/`).
- **Replaces:**
  - The 2026-11-29 release with the room mesh on (SHA-256 `287ae617…3c33138e`, commit `bc57ae4`).
  - Before that, the copy signed with the debug key (`eabba9aa…4c4d35ab`) and the debug build (`app-debug.apk`, versionName 1.0, SHA-256 `87641048…6c387de27d`).
  - The screenshots come from that debug build, which had the mesh on. None of the seven shows any occlusion.
- **Headset:** no play-through of this exact file is recorded. `docs/PROGRESS.md` records the human watching Arcology Nine's floor 9 and floor 999 on the headset on 2026-11-29 ("Awesome") with an earlier build, and several headset checks are still open: Gatehouse Lockdown's tuning, Hold the Gate, the HUDs beside the gate, Rook's catch, the gray fade and Continue waiting for the narration.
- **Risks:**
  - **PICO Store blocker:**
    - PICO's own `com.pico.spatial.ui:design:6.1.9` declares `<meta-data android:name="pico.spatial.use_experimental_api" android:value="1"/>` in its manifest, beside its `SpatialUIProvider`. Manifest merging copies it into every build (Gradle's manifest-merger report names the source).
    - Of the six PICO 6.1.9 libraries the app uses (core, design, foundation, platform, sense, tracking), only design declares it.
    - PICO's 6.1 docs ("Notes for using experimental APIs") say the Store's review rejects any app with that flag.
    - Nothing in the code seems to need it:
      - The app's own opt-ins are Compose font APIs (`GenreFonts.kt`, `StorybookTheme.kt`).
      - The design library's only experimental marker, in 1 of its 533 classes, is Compose's `ExperimentalComposeUiApi`, in `ScrollIndicatorKt`, which the app doesn't use.
    - The app's manifest can strip it with one line (`<meta-data android:name="pico.spatial.use_experimental_api" tools:node="remove"/>`). Whether PICO's runtime gates anything on the flag only shows by running the app without it, on the emulator and the headset.
  - 745.2 MB is a large upload; ask the client if the form caps APK size.
  - All 39 positional sound effects are generated placeholders (`assets/sfx/PH_*.wav`): Rukul's wings and roar, the bells, the gate's and the console's sounds. The narration, the music and the clips are final.
  - The APK still carries hidden content (the Action genre, Avalanche Run, The Night Express, Red Dust Relay); players can't reach it.

## 3. Category *

```text
Game
```

*Internal:* Recommended: Game. It's a branching story you can win or lose, with a won-stories count and timed challenges. The manifest declares neither `android:appCategory` nor `android:isGame`, so nothing in the APK contradicts it. Games published in mainland China can need extra licensing (a game publication approval); confirm with the client whether that applies.

## 4. Tag *

```text
Casual & Puzzle
```

*Internal:* Recommended: Casual & Puzzle. Stories are short, and each choice is a small puzzle solved by reading the clues, not by reflexes; the mini-games are puzzles too (six steps in order, one word to find). Role-Playing (RPG) doesn't fit (no stats or character growth), and Action & Shooting oversells the ballista. If the full list has Adventure or Interactive story, that would fit better.

## 5. Version Number *

```text
1.0.0
```

*Internal:*
- **Limit:** X.Y.Z, 50 characters or fewer; 5 characters.
- **Source:** the release APK's versionName is `1.0.0` (aapt2), set with `-Padventio.versionName=1.0.0`. Local builds otherwise default to 1.0 (`app/build.gradle.kts`), and versionCode stays 1.
- **No git tag:** none exists for 1.0.0. If you push `v1.0.0`, CI publishes its own `adventio-v1.0.0.apk`, a debug build signed with the Mac's debug key. That's a different file, with a different SHA-256, from the one in field 2.

## 6. Version description *

```text
This build contains three filmed stories: The Sunlit Grove and Rukul's Wrath (Fantasy) and Arcology Nine (Sci-Fi). Each scene plays as a 1440p film on a floating screen, a narrator reads every beat aloud, and each story has its own score. A 3D storybook leads you through genre, story and companion, and each story's props stand on your floor in passthrough. Three companions help: Sir Aldric marks a losing choice, Rook takes the fall for you, and Mara buys extra time. Four hands-on challenges play in your room: barring the castle gate, holding it under attack, a ballista against the dragon Rukul, and The Last Word. Latest changes: The Last Word, Arcology Nine's finale at Nine's console; reworked companions; Hold the Gate between the first two scenes of Rukul's Wrath; Continue waits for the narration to end; clips stop on their last frame and fade to gray; English only.
```

*Internal:*
- **Limit:** 879 of 1000 characters, plain ASCII.
- **Contents:** the three shown stories (`content_hidden ... shown=3`), their 2560×1440 clips, a narration file for every clip (14, 16 and 14), one score per story, `RoomConfig.ENABLED = true` (stories open the room), and the four room games: the gate, the breach, scene 3's ballista and the console.
- **Latest changes:** the merges of 2026-11-27 to 11-29 (pull requests 20 to 23).
- **Left out:** the hidden content, and the sound effects, which are placeholders.

## 7. One-Sentence Description *

```text
Filmed adventures where you pick the next scene, and a wrong pick can end it.
```

*Internal:* 77 of 80 characters. Your prompt still has the placeholder in place of the contract's one-line description, so this is new wording, built on the app's own lines (the tagline "Pick the next scene!" and the book's "a book of short filmed stories … you decide what happens next"). Send me the contract's line and I'll use it if it fits 80 characters.

## 8. Description *

```text
Filmed adventures where you pick the next scene, and a wrong pick can end it.

WHAT YOU DO
Adventio is a book of short filmed stories. Choose a genre, a story and a companion, and the story begins on a large floating screen in your room. Each scene plays as a film while a narrator reads it aloud, then you choose what happens next from two or three cards. Pick well and the story goes on. Pick wrong and it can end.

THE STORIES
The Sunlit Grove (Fantasy): the brightest woods have rules. Break one and the forest keeps you forever.
Rukul's Wrath (Fantasy): a dragon of legend and a goblin army are coming for your castle, and you're the guard on the wall. Bar the gate, hold it under attack, then man a ballista against Rukul as he flies around your room.
Arcology Nine (Sci-Fi): a rogue AI has turned a city-sized megastructure into a new Babel. The only way out is to shut it down.

YOUR COMPANION
Sir Aldric, the Oathbound Knight, can mark a losing choice. Call Rook Alvarez, the Stuntman, before you pick: if it's wrong, he takes the fall and you choose again. Captain Mara Quill, the Smuggler Pilot, buys you extra time when the clock is running.

MAIN FEATURES
Every scene is a 1440p film with its own narration, and each story has its own music. The lobby is a 3D storybook whose pages turn as you choose. When a story begins, its props stand on your floor in passthrough. Four hands-on challenges come to your room, from barring a castle gate before the drums arrive to finding the one word that stops a rogue AI.

CASUAL AND PUZZLE
Stories are short and easy to pick up. Every choice is a small puzzle: the film, the narration and the hint all hold clues to the safe path. Lose, and you can try again at once or take another companion.

COMFORT AND OPTIONS
You stay where you are: there is no artificial movement, and nothing is locked to your view. Reduce Motion swaps page turns and card flips for fades. Text size goes up to 150 percent, the video screen comes in three sizes, and narration, music and sound effects each have their own switch. Your progress is saved on the headset.

LANGUAGES
English (text and narration).

PLAYERS AND CONTROLS
One player. Look at a button, then pinch to choose it. The challenges work the same way: pinch, hold and drag.

PHOTOSENSITIVITY WARNING
Some scenes show fire, glowing lights and brief flickering screens. If you are sensitive to flashing lights, take care while playing.
```

*Internal:*
- **Limit:** 439 words (prompt: about 350–450; form: 200–1000), 2,430 characters, plain ASCII, no Markdown. It opens with the one-sentence description. The form also takes images; the approved poster and screenshots can go in too.
- **Where each claim comes from:**
  - Loglines: the story files, word for word. Companions: `companions.json` and the 2026-11-28 ability rework.
  - Rook is called before the pick, and Mara's extra time applies to Rukul's Wrath's two timed games.
  - Settings: the Settings page's own strings (Sound effects, Narration, Music, Text size 100/125/150%, Reduce motion "Fades instead of page turns and card flips", Screen size Small/Medium/Large, "Saved on this headset").
  - "Look at a button, then pinch to choose it." is the console's own hint.
  - Props in passthrough: each story's props stand on the floor in the room (`RoomConfig.ENABLED`). The room's mesh occlusion has been off since 2026-12-02 (`RoomMeshConfig.MODE`), so the description no longer says furniture can hide them.
- **Left out on purpose:**
  - Controllers: the system maps controller rays onto gaze and pinch, but no headset test with a controller is recorded.
  - Chinese: the build is English only and the Language setting is hidden.
  - Story lengths: not measured with the games.
  - Sound effects: placeholders.
  - No unreleased headset is named.
- **Docs that disagree with the build:** the PRD's English and Chinese (D-15), Shared Space only, and achievements are all superseded; the build wins.
- **Photosensitivity warning:** precautionary. SP-09 keeps flashes under 3 Hz, but the build has fire, beacons pulsing at 0.5 Hz and Nine's two-dip screen shutdown.

## 9. Icon *

Upload:

```text
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\icon.jpg
```

*Internal:* 1024×1024, JPEG, 42 KB (limit: square, 1024×1024, JPG/JPEG, 4 MB). It's the app's own icon (Claude Design's open book with three ribbons): `design/source/app-icon/icon_flat.svg`, the source of the headset's launcher icon, rendered from vector at 1024×1024 with headless Edge (nothing upscaled). The outer navy disc is extended to the corners (`#1e2a48`), since a JPEG can't be transparent. Saved with 4:4:4 chroma, so the edges stay crisp.

## 10. App Poster *

Upload:

```text
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\poster.jpg
```

*Internal:*
- **File:** 2560×1440 (16:9), JPEG, 0.67 MB (limit: JPG/JPEG/PNG, 5 MB).
- **What it shows:** three panels, one per story. Each is an 853×1440 slice of a frame from that story's own clip, at native pixels, so nothing is upscaled:
  - The Sunlit Grove: the old tree's face (`s3`, at 60%).
  - Rukul's Wrath: Rukul breathing fire over the ballista (`s3-c`, at 60%).
  - Arcology Nine: Nine's eye over the temple crowd (`s2-b`, at 30%).
- **The title block:** the app's emblem, the "Adventio" wordmark and its tagline "Pick the next scene!" (`strings.xml` `tagline`), on the storybook's navy cloth and gold foil (`StorybookTheme` colours). The story names above the panels are in Cinzel. All the fonts are ones the app bundles.
- **Made in:** Claude Design, artboard "App poster" on the canvas "Adventio store art" (https://claude.ai/artifact/CM9FRjfzHiwLVyEt3wz7nQ, private until you share it). The JPEG is rendered from the same layout with headless Edge at exactly 2560×1440, using the app's own font files. The canvas loads the same families from Google Fonts, so small type differences from the JPEG are possible.

## 11. Screenshots *

Upload, in this order:

```text
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-1-storybook.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-2-companions.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-3-scene.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-4-rukul.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-5-hold-the-gate.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-6-ballista.jpg
C:\Users\sergi\Git-Hub-Projects\Pico\pico-adventio\docs\submission\screenshot-7-arcology-nine.jpg
```

*Internal:*
- **Files:** seven, each 2560×1440 (16:9) JPEG, 0.39–0.60 MB (limit: 1–7 images, JPG/JPEG/PNG, 5 MB each).
- **Layout (framed, your option B):** each puts a square crop of a real capture on the right, scaled down ×0.72 to ×0.96 and never up. Beside it is a caption panel in the storybook's navy and gold. The emulator's 2160×2158 display can't give a full-screen 2560×1440 crop without upscaling.
- **How they were captured:**
  - On the PICO emulator (Pico_Emulator_6_1, PICO OS 6.1) on 2026-11-29, running the debug build of `a1817fd` (versionName 1.0, SHA-256 `87641048…6c387de27d`). Its DBG commands staged the states. It has the same app code and content as the release APK in field 2, plus the debug tools. Not on a headset.
  - The room behind the window is the emulator's own simulated environment (a concrete atrium), not a real room.
  - Each state was staged with the debug build's DBG commands (`genre`, `story`, `companion`, `begin`, `continue`, `choose`, `ability`, `restart`, `gate`, `breach`, `breach_input`, `minigame`, `creature`). The captures themselves aren't retouched; only cropped and scaled.
- **Each shot, with its caption:**
  1. The Title: the closed storybook, Play and Settings, the lobby's bookshelf and book stack. "A book of short filmed stories / Open it in your room and choose where the story goes."
  2. The storybook open on its companions page, with Sir Aldric picked and Begin story on the console. "Choose who travels with you / Each brings one ability: spot a trap, take the fall, or buy time."
  3. The Sunlit Grove, scene 1: Sir Aldric's Truthsworn used, the losing card marked DANGER, and the clip still in colour (captured with device-side timing before it ended and turned gray). "Watch the scene. Choose what's next. / Every scene is a film. Pick well, or the story can end."
  4. Rukul's Wrath: Rukul hovering beside the screen during the intro. "A dragon in your room / Rukul flies around your room as the siege of Highcrest Castle plays out." **Staged:** `creature breath` brought him in before his moment in the story (he arrives in the prelude), and his flame isn't visible in the frame.
  5. Hold the Gate: damage set with `breach_input` (one panel broken through, cracks on others). "Mend the gate under attack / The goblins pound on it. Hammer each crack back before the gate gives way." The game's HUD hangs about 48° right of the gate, outside the emulator's view, so it isn't in the shot.
  6. The ballista in scene 3, just after "Man the ballista", with Rukul as the target. "Bring the dragon down / Load a bolt, wind the windlass, aim and fire. Three hits to the head win the fight." Cropped to leave out the HUD, which the capture had cut off at its left edge.
  7. Arcology Nine's intro, with Nine's tower (every screen showing the eye) and the sci-fi console. "Shut down a rogue AI / Climb a city-sized tower where Nine watches you from every screen."
- **Made in:** Claude Design, artboards "Screenshot 1" to "Screenshot 7" on the same canvas. They're exported the same way as the poster, and the captions are live text there.
- **Captured but not used:** Gatehouse Lockdown (the barred gate with its ember ring), the Story page, and Rukul's roam. The Last Word wasn't captured.
- **Risk:** the frames add captions and a border. If the client wants full-screen captures, that needs a larger emulator display (option A) or headset captures.

## 12. Video

Optional. Nothing yet; I'd skip it unless you want one.

*Internal:*
- **If you want one:** two or three clips of about 30 s, recorded on the emulator with `pico-cli capture record`, cropped to 16:9 and scaled down to 1920×1080, H.264 MP4 well under 500 MB.
- **Time:** about 45 minutes.
- **Catch:** the emulator drops to about a frame a second when its window isn't in front (F98), so the window must stay in front while it records.
- **Storage:** the video stays out of git.

## 13. Tech Stack *

```text
PICO Spatial SDK (native Android)
```

*Internal:* Waiting for the option list: you've only seen Unity, and this isn't a Unity app. It's a native Android app: Kotlin 2.1.20 with Jetpack Compose and PICO SpatialUI, on the PICO Spatial SDK 6.1.9 (BOM `com.pico.spatial:bom`), built with Gradle 8.13 and AGP 8.13.2, SDK 35. Pick the option that names the PICO Spatial SDK or native Android; if there's only Unity and Other, pick Other.

## 14. Features *

```text
MR
```

*Internal:*
- **MR:** while a story runs, the app opens a Full Space Stage in passthrough (`openStage(..., StageStyle.Mixed, ...)`, `platform/RoomStageDoor.kt:59`). It shows the player's hands in the room (`RoomConfig.UPPER_LIMB = UpperLimbRenderMode.Visible`). Its scene-mesh occlusion (`MeshTrackingManager`, `ecs/RoomOccluder.kt`) has been off by default since 2026-12-02 (`RoomMeshConfig.MODE`), because it hid the games' interactable parts.
- **Not ticked:**
  - Hand Tracking and Eye Tracking: the app plays on the system's standard gaze-and-pinch input and reads no hand or eye data. The progress notes say: "Only the standard spatial input: gaze + pinch … There is no controller tracking." Tick them only if the client counts system input.
  - Controller: no controller tracking, and no headset test with one.
  - Body Tracking, Face Tracking, Avatar, Mixed Reality Capture: not used.
- **Manifest:** declares no PICO feature or permission beyond the system's own (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`). Its one PICO meta-data entry, the experimental-API flag, comes from PICO's design library (field 2).

## 15. AI IDE Tools *

```text
Claude Code
```

*Internal:*
- **Options:** not seen yet; send me the list.
- **Evidence for Claude Code:**
  - `CLAUDE.md` (Claude Code's project instructions) is at the repo root, and 33 of the 186 commit messages name it.
  - `.claude/` holds Claude Code's settings (attribution off), launch configurations, hooks and skills.
  - `.mcp.json` and the PICO agentic-tools guides come from `pico-cli setup --agent-tool claude-code`.
- **No co-author lines:** 0 of 186 commits have one, because `CLAUDE.md` forbids them, so the commits can't show the tool.
- **No other IDE tools:** nothing points to Cursor, Codex, Copilot or Gemini (0 commits name them, and there are no config files for them).
- **Other AI tools that made content (not IDEs),** in case the client asks: Claude Design (the app icon and the storybook lobby's prototype), ElevenLabs Eleven v4 (Arcology Nine's narration) and Tripo (base 3D models: Rukul, the castle gate, several props).

## 16. AI Model *

```text
Claude Opus
```

*Internal:* From you (2026-11-29): the app was built with Claude Opus, through Claude Code (field 15). The project itself names no model: there are no co-author lines, no `model` setting in `.claude/`, and no model name in any commit message (they only say "Claude"). If the form wants a version, add it. This file was prepared in a session running Claude Opus 5.5.

## 17. Repository Permissions *

```text
Private
```

*Internal:* `UayBalam-Studios/pico-adventio`: GitHub's API answers 404 to an anonymous request, while authenticated `git ls-remote` works, so the repo exists and is private. The GitHub CLI isn't installed on this PC, so I couldn't read the visibility field directly. The reviewers will need access to read the code; ask the client whether to invite an account.

## 18. Commit ID or Git Tag *

```text
bf77da26dcac4c2cb1a903dce89c1e6abf9e02e7
```

*Internal:*
- **The commit:** `bf77da2`, "Turn the room's scene mesh off by default", on branch `sergio/vibelab-submission`.
- **What it holds:** `main` at `fb0b4f7` (pull request 24 merged the submission and the release signing config) plus `RoomMeshConfig.MODE = OFF`, its notes and its evidence. The release APK was built from this commit with only this file uncommitted, so the APK's code is this commit's.
- **This file:** committed right after it, in a commit that changes only documents.
- **On GitHub:** the branch is pushed. Merge it with a merge commit, as earlier pull requests were, not a squash, so this hash stays in `main`'s history.
- **The screenshots:** their debug build was made at `a1817fd`, with no changes.
- **Tags:** none exists.

## Still needs you

1. **PICO Store blocker (field 2):** PICO's own design library declares the experimental-API flag that the Store rejects. Nothing in the code seems to need it; stripping it is a one-line manifest change, then a test run on the emulator and the headset. Tell the client either way.
2. **Pull request:** the room mesh change and this update are on branch `sergio/vibelab-submission` (pull request 24 merged the first part). Open a new pull request, and merge it with a merge commit, not a squash, so field 18's hash stays in `main`'s history.
3. **Option lists:** Tech Stack (only Unity seen), AI IDE Tools (not seen), and the full Tag list if it has Adventure.
4. **One-sentence description (field 7):** the contract's line, if there is one.
5. **With the client:** Game as the category, China's game licensing, the APK's size, and repository access.
6. **On the headset:** a play-through of this exact APK (SHA-256 above), checking that the games' parts and HUDs are no longer hidden; none is recorded.
7. **Sound effects:** all 39 are placeholders. Decide whether to submit with them.
8. **Video (field 12):** whether you want one. The poster and screenshots are approved.
9. **Release key:** back up `%USERPROFILE%\.android\adventio-release.jks` and its password together.

## Couldn't verify

- The repository's visibility field itself (no GitHub CLI): inferred from the anonymous 404.
- Controller input.
- Whether PICO's runtime needs the experimental-API flag for anything the app uses. A static check found nothing; it needs a run without the flag.
- The release-key APK on a headset. It has only launched on the emulator.
- The Neon Marimba reference file (no D: drive).

## Files

- Added: `docs/SUBMISSION.md`, and in `docs/submission/`: `icon.jpg`, `poster.jpg` and `screenshot-1-storybook.jpg` to `screenshot-7-arcology-nine.jpg`.
- Claude Design canvas "Adventio store art" (private): https://claude.ai/artifact/CM9FRjfzHiwLVyEt3wz7nQ.
- Changed:
  - `app/build.gradle.kts` (release signing read from `local.properties`) and `CLAUDE.md` (its notes), committed as `bc57ae4`. The release key is outside the repo.
  - `RoomMeshConfig.kt` (the room mesh off), with its notes and evidence, committed as `bf77da2`.
- On branch `sergio/vibelab-submission`:
  - `bc57ae4` and the commit with this file and the images, merged in pull request 24;
  - then `bf77da2` and the commit with this update.
- Nothing tagged or uploaded to the form, and the APK stays where Gradle wrote it, out of git.
