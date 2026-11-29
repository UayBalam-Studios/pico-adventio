package com.uaybalam.adventio.core.content

/**
 * Expected clip ids (FR-16): a story's intro, its gate's offer and loss when it has a gate (2026-11-25), its prelude when
 * it has one (2026-11-25), s1–s3, its option ids, its breach's offer and loss when it has a breach (2026-11-27) and
 * epilogue under `{storyId}/`, and its console game's offer, cut and win when it has one (2026-11-29). Companions have no clips (their entrance and rescue clips are descoped, 2026-10-19).
 */
object ClipIds {
    const val INTRO = "intro"

    /**
     * The gate's offer (the human's request, 2026-11-25: "its own video and voice, similar to scene 3"): the clip that
     * loops while the run waits at the gate, and the offer's voice track.
     */
    const val GATE_OFFER = "gate-offer"

    /** The gate's loss (2026-11-25): its clip, its voice track and the option id the run's DANGER carries. */
    const val GATE = "gate"

    /**
     * The breach's offer (Hold the Gate, 2026-11-27), as the gate's: the clip that plays while the run waits on the game
     * between two scenes, and the offer's voice track.
     */
    const val BREACH_OFFER = "breach-offer"

    /** The breach's loss (2026-11-27): its clip, its voice track and the option id the run's DANGER carries. */
    const val BREACH = "breach"

    /**
     * The console's game (The Last Word, 2026-11-29): its offer's clip and voice while the run waits on the words, the cut's
     * between the words and the lever, and the won game's outcome's. A lost one plays a losing option's.
     */
    const val CONSOLE_OFFER = "console-offer"
    const val CONSOLE_CUT = "console-cut"
    const val CONSOLE_WIN = "console-win"
    const val PRELUDE = "prelude"
    const val EPILOGUE = "epilogue"

    fun storyClip(storyId: String, name: String): String = "$storyId/$name"

    fun story(story: Story): List<String> {
        val names =
            listOf(INTRO) + (if (story.gate != null) listOf(GATE_OFFER, GATE) else emptyList()) + listOfNotNull(story.prelude?.let { PRELUDE }) +
                story.scenes.map { it.id } + story.scenes.flatMap { scene -> scene.options.map { it.id } } +
                (if (story.breach != null) listOf(BREACH_OFFER, BREACH) else emptyList()) +
                (if (story.console != null) listOf(CONSOLE_OFFER, CONSOLE_CUT, CONSOLE_WIN) else emptyList()) + EPILOGUE
        return names.map { storyClip(story.id, it) }
    }
}
