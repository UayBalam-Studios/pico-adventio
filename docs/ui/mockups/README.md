# Adventio UI mockups

Exported on 2026-10-12 from the claude.ai design project "Adventio UI mockups design" (Share → Export → Project HTML → Project archive). These are the current pages, turn 3: "PRD v1.5 — bundled clips, 3 companions, The Sunlit Grove".

| File | What it holds |
| --- | --- |
| `Adventio Mockups.dc.html` | Index. It renders `Theater` in every state: 7 setup states (3a–3g) and 11 story states (3h–3r). |
| `Theater.dc.html` | The one theater window (1760×1300 design px): props in the wings, the screen (1120×630), and the glass console with every story state. |
| `Setup.dc.html` | The setup screens shown on the screen region: title, purchase, settings, difficulty, companion, genre, story. |
| `support.js` | The design runtime the pages load. |
| `props/` | Prop renders used by the mockup, made from CC0 Quaternius models (see `props/CREDITS.md`). |

The current pages say "One theater window": setup and story are states of the same window. The screen shows the pick or the clip, and the console always holds navigation and the main action. Adventio follows this layout from Phase 1 (see docs/PROGRESS.md).

The mockups set the layout, states and copy. The PRD's numbers set the geometry: window 2640×1460 dp, screen 1600×900 dp, console 1600 dp wide. Story text comes from `docs/content/`, not from the mockup's sample text.

Not copied: older turns (v1: separate lobby window; v2: PRD v1.2), the Drowned Library prop renders, and copies of the PRD and `docs/ui` images.
