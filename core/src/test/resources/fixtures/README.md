# Test fixtures: frozen content

A copy of the content and the prop catalog as they were on 2026-10-14:
- `content/genres.json` and `content/companions.json`;
- the six `content/stories/*.json`;
- `props/catalog.json`;
- `content/lobby.json` (added 2026-10-20 with the lobby props: two lantern posts on the flanks).

`Fixtures.kt` loads them from the test classpath.

Tests that rely on particular content use these copies, so editing the real content can't break them. Examples are the Sunlit Grove's losing options, Mara's GAMBLE seeds and the companion order.

`TestContent.kt` still checks the real files in `app/src/main/assets/`.

Neither the content editor (`tools/content_editor`) nor anything else updates these copies. Change them only when a test needs different fixture content.
