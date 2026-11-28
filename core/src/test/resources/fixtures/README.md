# Test fixtures: frozen content

A copy of the content and the prop catalog as they were on 2026-10-14:
- `content/genres.json` and `content/companions.json` (Mara's ability switched by hand to `TIME`, with no lines, on 2026-11-28, when GAMBLE was retired; Rook keeps his old rescue line);
- the six `content/stories/*.json`;
- `props/catalog.json`;
- `content/lobby.json` (added 2026-10-20 with the lobby props: two lantern posts on the flanks).

`variants/fantasy-flexible.json` (2026-10-20) is a variant of the Sunlit Grove for the flexible options and the per-story difficulty: `"difficulty": "HARD"`, scene 1 has two choices (`s1-b` losing, `s1-c` safe), and scene 2 has two losing cards (`s2-b`, `s2-c`). It sits outside `content/` so the content editor's tests, which copy that folder, keep their counts.

`Fixtures.kt` loads them from the test classpath.

Tests that rely on particular content use these copies, so editing the real content can't break them. Examples are the Sunlit Grove's losing options and the companion order.

`TestContent.kt` still checks the real files in `app/src/main/assets/`.

Neither the content editor (`tools/content_editor`) nor anything else updates these copies. Change them only when a test needs different fixture content.
