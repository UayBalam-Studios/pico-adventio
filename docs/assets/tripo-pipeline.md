# Tripo → Blender → Adventio

This is how a Tripo model becomes an Adventio prop, or a story's creature. The rules are in CLAUDE.md ("Prop models" in the Rules, and "Asset pipeline: Tripo → Blender → Adventio"), PRD §6.6 and PERF-06. The content editor's Props tab checks most of them (tools/content_editor/README.md, "Props"). Each asset gets its own `feature/technomancer/<id>` branch and PR (CLAUDE.md, "Working together").

## What the app takes
- **A prop** is `app/src/main/assets/props/<id>.glb` (Git LFS) plus its row in `props/catalog.json`:
  - binary glTF with everything embedded, 1.0 unit tall, the pivot at the bottom center, +Y up, its front toward +Z (where the viewer stands at yaw 0);
  - no skins, cameras, lights, points, lines or STEP animation, and no separate `.bin` or texture files (the PICO 6.1 loader's rules, which the Props tab checks);
  - PERF-06: at most 10,000 triangles and textures of at most 1024², and at most 60,000 triangles a story.
- **The props already made** are Tripo exports that went straight into the Props tab, with Tripo's 2048² textures (the bell tower's parts have smaller ones). Measured on 2026-11-03:

  | Prop | Triangles | Nodes |
  | --- | --- | --- |
  | `wooden_book_shelf` | 8,649 | 1 |
  | `book_stack` | 9,000 | 2 |
  | `rock_cluster` | 14,550 | 2 |
  | `forest_pine_tree` | 28,439 | 1 |
  | `forest_bush` | 29,282 | 2 |
  | `bell_tower` | 29,314 | 17 (Tripo's segmentation; the bell is `tripo_part_3`) |
  | `pine_tree` | 39,795 | 1 |

  Most are over PERF-06's budgets, and three stories were over 60k already (docs/PROGRESS.md, "Room-only props"). Blender is where a new model gets under them.
- **A creature** (Rukul, on branch `feature/technomancer/rukul` until PR #2 merges) is a skinned model with clips, `assets/creatures/<model>.glb` and `<model>.json`. A build script in `tools/blender/` makes both from the Tripo model, so the Tripo model is tracked: `design/source/<story-id>/<model>_tripo.glb` (Git LFS).

## 1. Write the prompt
Start from:
- the stories that will use it: their genre, setting and shot briefs in `docs/content/stories/<story-id>.json` and `docs/video/shotlist.csv`, so the prop matches the clips behind it;
- for a prop that replaces a placeholder, its catalog row and its recipe and colors in docs/placeholder-assets.md;
- the props already made, in the Props tab's 3D view;
- any reference art, such as `07_Adventio\Content\rukul_reference.png` for Rukul's Wrath.

**Size.** The editor fits every model to 1.0 unit tall, so describe proportions, not meters. Around the window a prop stands `heightDp` × 0.0008 m tall (a 760 dp pine tree is 0.61 m), and in the room 2.5 times that (`RoomConfig.SCALE`). Its width is the catalog's `halfWidthFrac`, the largest horizontal distance from the pivot divided by the height. A slot only takes a prop narrow enough for it: the Props tab shows each placement's fit, and a fit under 0.6 fails `PropPlannerAllStoriesTest`.

**Prompt template:**

> A `<object>` for a `<genre>` story set in `<setting>`: `<main parts, materials and colors>`. About `<proportions, e.g. five times as tall as it is wide>`. `<Style: match the story's clips and the props already made>`, with clean, readable shapes. A single object, upright and centered, its front facing the viewer, standing directly on the ground with nothing under it. No base, pedestal, ground plane or background objects. No people or animals. No text, logos, labels or brand marks.

**Negative prompt,** where Tripo offers one:

> text, logo, watermark, label, brand, base, pedestal, platform, ground, terrain, grass patch, multiple objects, people, animals

**Example,** for `antenna_mast` (860 dp, `halfWidthFrac` 0.20, grey #9AA3AD; Red Dust Relay and Arcology Nine):

> A radio antenna mast for a sci-fi story set at a relay station on Mars: a thin grey steel lattice mast with three crossbars that get shorter toward the top, dusted red at its foot. About two and a half times as tall as it is wide. …

**Rules:**
- Describe one object.
- Never name a brand, a product or another game's characters. No text on the model: the shot briefs keep the same rule.
- A part that will swing, such as a bell, asks for it as a separate piece, and Tripo's segmentation splits it off (step 2).
- A creature stands in a neutral pose with its limbs apart, so Tripo can rig it.

## 2. Generate it in Tripo
Setting names vary between Tripo versions.
- **Mode:** Text to 3D. When text misses the look, use Image to 3D with a reference picture.
- **Mesh:** triangles, as GLB. Quad output comes back as FBX, so don't use it.
- **Face limit:** about 10,000 (PERF-06), or Smart Low Poly for simple shapes. If it fails, generate a standard mesh and decimate it in Blender.
- **Texture:** on. Tripo exports 2048² textures, which Blender brings down to 1024² (step 3).
- **Segmentation:** only for a prop with a moving part. Each piece comes back as its own node (`tripo_part_<n>`); the Props tab's Swing picks one.
- **Rig:** only for a creature. Rukul's model came with Tripo's 51-bone skin, which `build_rukul.py` retargets its clips onto.
- **Candidates:** make a few, and pick the one that reads best from the user's seat, about 2 m away.

**Record each asset** in `design/source/props/<id>/tripo.md`, or beside a creature's Tripo model (both tracked):
- the prompt and the negative prompt;
- the mode and settings, and the Tripo version;
- the date, and which candidate was picked.

**Where the download goes.**
- **A prop:** outside the repo, in `D:\Freelance\PICO_XR_SpatialApps\07_Adventio\Assets\<id>\<id>_tripo.glb`, with its `.blend` beside it. Only the finished model is committed.
- **A creature:** in `design/source/<story-id>/<model>_tripo.glb`, because its build script rebuilds from it. `design/**/*.glb` and `*.blend` are Git LFS patterns on Rukul's branch; until it merges, a branch that commits one adds the same two lines to `.gitattributes`.

## 3. Finish it in Blender
Start Blender with Adventio's bridge (CLAUDE.md, "Asset pipeline"). The `blender` MCP then drives it on port 9877.
- **Import and apply.** Import the GLB and apply its transforms.
- **Size and pivot.** Scale it to 1.0 m tall, with its lowest point at z = 0, centered on x and y. The Props tab fits any upload, but a model that already fits keeps its numbers as exported.
- **Facing.** Blender is Z-up, and glTF's export makes it +Y up. The front faces Blender's −Y, which exports as +Z, toward the viewer at yaw 0 (`build_rukul.py` uses the same frame). Otherwise the Props tab's Facing turns it in 90° steps.
- **Triangles.** Decimate to at most 10,000 while keeping the silhouette. Check the story's total in the Props tab.
- **Textures.** Resize them to 1024² and pack them into the GLB. The Props tab flags textures over 2048 px and files over 10 MB.
- **Moving parts.** A part that swings stays its own named object. The app hangs it on a hinge at the top centre of its own bounds and swings it about the model's x axis.
- **Export.** glTF Binary, +Y up, with no cameras, lights, armature or animation for a prop. A creature's build script exports it instead.
- Save the `.blend` beside the download.

## 4. Bring it into the repo
1. **The content editor.** Serve it from the asset's worktree: `python3.11 -I -B tools/content_editor/serve.py`, or on port 8767 (`--port 8767 --strict-port`) when 8766 is taken. The workspace's `content-editor` launch entries serve the clone that `tools/workspace/setup_workspace.ps1` ran from.
2. **The Props tab.**
   - **+ New prop** for a new id, or the prop's upload to replace its placeholder.
   - Pick the **Facing**, then **Apply**. It writes `props/<id>.glb` and the catalog's `halfWidthFrac`.
   - Set a **Swing** or an **Effect** if the prop has one.
3. **Place it.** A story's Props card (window slots) or Room card (room spots), or the Lobby tab.
4. **Checks:**
   - `python3.11 -I -B tools/content_editor/serve.py --check`, and the editor suite (`python3.11 -I -B -m unittest discover -s tools/content_editor/tests -t tools/content_editor`);
   - `.\gradlew.bat testDebugUnitTest :core:test` (`PropFilesTest`, `PropPlannerAllStoriesTest`) and `:app:lintDebug`;
   - the story's triangles in the Props tab.
5. **On the emulator,** when TechnomancerDev says so: `prop_loaded` logs the model's root, children and size, and `prop_bounds` where each copy stands. Save screenshots in `docs/evidence/<topic>/`.
6. **Commit** `props/<id>.glb` (`git lfs status` lists it as LFS), `catalog.json`, the story files the editor wrote and `tripo.md`. Record it in docs/PROGRESS.md, and open the PR as CLAUDE.md describes.
