# Placeholder assets — what each phase needs

ffmpeg wasn't installed on the dev machine until 2026-10-15, when ffmpeg 9.0.2 was installed with winget to remux the fragmented Sunlit Grove clips; `tools/clips.py` still doesn't exist. Python 3.11 was already there (installed by `pico-cli setup` through uv, run as `python3.11`), so the stdlib-only tools run without installing anything. The PRD makes every file below with its own tools:

- `tools/clips.py` (Python 3 + ffmpeg/ffprobe): probe clips, placeholder clips, clip checks.
- `tools/gen_placeholder_props.py` (Python 3 stdlib only): prop GLBs.
- `tools/gen_placeholder_audio.py` (Python 3 stdlib only): sound effects.

To supply the files yourself instead, put them at these exact paths with these specs. Final assets later replace each `PH_` file under the same name without the prefix (PRD §6.5, §6.6, §6.8).

| Phase | Files | PRD tool | Tool needs |
| --- | --- | --- | --- |
| 0 | none | — | — |
| 1 | Done (2026-10-12). Probe clips: replaced by the supplied Sunlit Grove clips (docs/PROGRESS.md, Phase 1). Props: the 10 GLBs + the unlit pine tree, generated with `python3.11 tools/gen_placeholder_props.py` | `clips.py probe`; `gen_placeholder_props.py` | ffmpeg + Python; Python |
| 2 | 19 clips + 19 thumbnails (The Sunlit Grove ×14, companions ×5) | `clips.py placeholders` | ffmpeg + Python |
| 4 | 70 clips + 70 thumbnails (the other 5 stories). Thumbnails done early (2026-10-14): 70 labeled `PH_` stills from `tools/gen_placeholder_stills.ps1`, as for the Sunlit Grove's missing clips. The 70 videos are still needed | `clips.py placeholders --all` | ffmpeg + Python |
| 5 | 6 WAV sound effects | `gen_placeholder_audio.py` | Python |

Checks that also need the tools: `clips.py shotlist --self-test` (Python, Phase 2) and `clips.py check` (ffprobe, Phase 2 and later).

## Clip spec (every `PH_` clip)
- MP4 with the moov atom first (faststart).
- H.264 High profile, yuv420p, 1280×720, constant 24 fps, a keyframe at least every 48 frames, at most 400 kbps overall.
- Silent stereo AAC-LC, 48 kHz.
- Duration = the target length in the tables (±0.5 s).
- Look:
  - Background: the genre accent at 60% brightness. Companion clips use `#7A6FB0` at 60%.
  - Centered white text: the clip id (44 px), `{BEAT} · loop|once · {target}s` (32 px), and the elapsed time `t=3.2` (32 px, updated every frame).
  - A 24 px white square that crosses the bottom edge left to right once per clip duration, so a loop restart is visible.
  - A `PH` tag top-left.
- Thumbnail: frame 0 as a 640×360 JPG at quality 85, next to the clip, same name with `.jpg`.
- Genre accents: the exact hex values are in `genres.json`, which isn't in the repo yet. The Product PRD names them: Fantasy gold, Sci-Fi blue, Action orange.

## Phase 1 — playback probe and prop probe

### Probe clips: `app/src/debug/assets/video/probe/` (debug builds only)
| File | Length | Picture | Audio |
| --- | --- | --- | --- |
| `PH_probe_loop.mp4` | 6 s | ffmpeg `testsrc2` pattern, "LOOP" and a frame counter | 440 Hz tone at −24 dBFS |
| `PH_probe_loop.jpg` | — | frame 0, 640×360 | — |
| `PH_probe_once.mp4` | 4 s | "ONCE" and a frame counter; the last second is a full-frame white "END" card | 660 Hz tone |
| `PH_probe_once.jpg` | — | frame 0, 640×360 | — |

The video spec is the clip spec above (1280×720 H.264, 24 fps). The audio is a tone instead of silence.

### Prop models: `app/src/main/assets/props/`
- glTF 2.0 binary (`.glb`), overall height 1.0 m, pivot at the bottom center (+Y up).
- Built from primitives: boxes, and cylinders and cones with 16 segments. At most 1,000 triangles.
- One material per part with `pbrMetallicRoughness.baseColorFactor`, metallic 0, roughness 0.9, no textures.
- The measured half-width (largest horizontal distance from the pivot ÷ height) must be within ±0.02 of `halfWidthFrac`.
- `PH_pine_tree_unlit.glb` is the pine tree with `KHR_materials_unlit` on every material.
- The Phase 1 prop probe uses `PH_pine_tree.glb`, `PH_pine_tree_unlit.glb` and `PH_cargo_crate.glb`. The other 8 are needed from Phase 2.

Recipes, in normalized units: overall height 1.0; boxes are width × height × depth; "at y" is a part's base height and "at x" its center offset; tilts rotate about the part's base.

One table value doesn't match its recipe: `console_pillar`'s 0.40 × 0.30 body puts its corners at a half-width of 0.25 (0.256 measured), not 0.28. The self-test reports it as a warning. The table value is the larger one, so FR-24's fit rule stays on the safe side (docs/PROGRESS.md, Phase 1).

| File | heightDp | halfWidthFrac | Recipe | Colors |
| --- | --- | --- | --- | --- |
| `PH_pine_tree.glb` | 760 | 0.30 | trunk cylinder r 0.04 h 0.20; cones r 0.30 h 0.40 at y 0.15, r 0.24 h 0.35 at y 0.40, r 0.17 h 0.35 at y 0.65 | trunk #5A3A22, needles #2E5E3A |
| `PH_rock_cluster.glb` | 180 | 1.10 | boxes 1.0×1.0×0.9 at x 0, 0.7×0.7×0.6 at x 0.65 yaw 25°, 0.6×0.5×0.5 at x −0.6 yaw −30° | #6B6B6B |
| `PH_crystal_cluster.glb` | 300 | 0.26 | cones r 0.10 h 1.0 upright; r 0.08 h 0.75 tilted 20° left; r 0.07 h 0.6 tilted 25° right; r 0.06 h 0.5 tilted 15° back | #7FD6E8 |
| `PH_console_pillar.glb` | 420 | 0.28 | body box 0.40×0.80×0.30; screen box 0.36×0.20×0.02 at y 0.80 tilted 30° back | body #2B3440, screen #4FA3D9 |
| `PH_antenna_mast.glb` | 860 | 0.20 | mast cylinder r 0.02 h 1.0; crossbar boxes 0.40×0.02×0.02 at y 0.55, 0.30 at y 0.72, 0.20 at y 0.88 | #9AA3AD |
| `PH_cargo_crate.glb` | 240 | 0.83 | box 1.3×1.0×1.0; lid box 1.32×0.06×1.02 at y 0.94 | crate #8A6D3B, lid #6E5530 |
| `PH_light_post.glb` | 780 | 0.09 | post cylinder r 0.03 h 1.0; light box 0.06×0.60×0.06 at y 0.35, x 0.05 | post #2B2B2B, light #E048C8 |
| `PH_oil_barrel.glb` | 260 | 0.34 | cylinder r 0.33 h 1.0; ring cylinders r 0.34 h 0.03 at y 0.30 and y 0.70 | barrel #3E6E4E, rings #2A4A34 |
| `PH_road_barrier.glb` | 220 | 1.00 | leg boxes 0.10×1.0×0.30 at x ±0.80; board box 2.0×0.40×0.08 at y 0.50 | legs #5A5A5A, board #D9643A |
| `PH_lantern_post.glb` | 720 | 0.10 | post cylinder r 0.03 h 0.85; lantern box 0.14×0.18×0.14 at y 0.82 | post #2B2B2B, lantern #F2C14E |
| `PH_pine_tree_unlit.glb` | 760 | 0.30 | same as `PH_pine_tree.glb`, with `KHR_materials_unlit` | same |

## Phase 2 — The Sunlit Grove and the companions (19 clips + 19 thumbnails)
`app/src/main/assets/video/fantasy-sunlit-grove/PH_<name>.mp4` and `.jpg`. Background: the Fantasy accent at 60%.

| Names | Beat | Loop | Target |
| --- | --- | --- | --- |
| `intro` | SETTING | loop | 8 s |
| `s1`, `s2`, `s3` | SCENARIO | loop | 6 s |
| `s1-a`, `s1-c`, `s2-a`, `s2-b`, `s3-b`, `s3-c` (safe options) | SAFE | loop | 6 s |
| `s1-b`, `s2-c`, `s3-a` (losing options) | DANGER | once | 4 s |
| `epilogue` | EPILOGUE | loop | 8 s |

`app/src/main/assets/video/companions/<id>/PH_<name>.mp4` and `.jpg`. Background: `#7A6FB0` at 60%.

| Files | Beat | Loop | Target |
| --- | --- | --- | --- |
| `aldric/PH_presentation`, `rook/PH_presentation`, `mara/PH_presentation` | PRESENTATION | loop | 6 s |
| `rook/PH_rescue`, `mara/PH_rescue` | RESCUE | once | 4 s |

## Phase 4 — the other five stories (70 clips + 70 thumbnails)
- Same 14 names per story: `intro`, `s1`–`s3`, `s1-a` … `s3-c`, `epilogue`.
- Same beats and lengths as the Sunlit Grove: DANGER (once, 4 s) for the losing option of each scene, SAFE (loop, 6 s) for the other two.
- Each story uses its genre's accent.
- The story files for these five are Claude's drafts in docs/content/stories/ (2026-10-14). Their shot briefs match the v1.4 shot list. They are in the app with labeled `PH_` stills, so only the videos are missing.

| Story id | Genre | Losing options |
| --- | --- | --- |
| `fantasy-glass-wyrm` | Fantasy | s1-c, s2-b, s3-c |
| `scifi-red-dust` | Sci-Fi | s1-c, s2-b, s3-c |
| `scifi-arcology-nine` | Sci-Fi | s1-a, s2-a, s3-a |
| `action-night-express` | Action | s1-c, s2-c, s3-a |
| `action-avalanche-run` | Action | s1-c, s2-c, s3-a |

## Phase 5 — sound effects: `app/src/main/assets/audio/`
16-bit mono 44.1 kHz WAV.

| File | Sound |
| --- | --- |
| `PH_card_flip.wav` | 40 ms click |
| `PH_reveal.wav` | two 120 ms sine tones, 523 → 784 Hz |
| `PH_rescue.wav` | three rising 100 ms tones, 392 / 523 / 659 Hz |
| `PH_win.wav` | major arpeggio 523 / 659 / 784 / 1047 Hz, 90 ms each |
| `PH_lose.wav` | falling tone 330 → 196 Hz over 500 ms |
| `PH_achievement.wav` | 1047 Hz bell, 400 ms decay |
