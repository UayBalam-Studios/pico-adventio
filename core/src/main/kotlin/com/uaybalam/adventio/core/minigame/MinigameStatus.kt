package com.uaybalam.adventio.core.minigame

/**
 * Where a scene's mini-game stands (2026-11-23), as the console shows it in place of the scene's cards. The app's
 * MinigameDirector says; none means the game isn't on offer (no room, Reduce Motion, a failed minimize), and the cards
 * show.
 */
enum class MinigameStatus {
    /** Ready to play: the console offers it ("Man the ballista"). */
    OFFERED,

    /** Starting: the window minimizes and the game's pieces fade in. */
    PREPARING,

    /** Being played in the room, the window minimized. */
    RUNNING,

    /** Over: the window comes back, then the result becomes the scene's pick. */
    ENDING,
}
