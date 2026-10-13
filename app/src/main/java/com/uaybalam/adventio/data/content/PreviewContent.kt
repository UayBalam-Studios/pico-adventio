package com.uaybalam.adventio.data.content

import com.uaybalam.adventio.core.content.AbilityKind

data class PreviewCompanion(
    val id: String,
    val name: String,
    val title: String,
    val personalityTag: String,
    val personalityLine: String,
    val equipment: String,
    val abilityName: String,
    val abilityKind: AbilityKind,
    val backstory: String,
)

data class PreviewGenre(val id: String, val name: String, val tagline: String)

data class PreviewStory(
    val id: String,
    val genreId: String,
    val title: String,
    val logline: String,
    val thumbnailAsset: String?,
)

/**
 * Hard-coded placeholder content for Phase 1 (PRD Phase 1 task 4). Ids, names and ability names follow
 * §6.3/§6.4; Sir Aldric's copy follows the mockups. Lines marked as placeholders are replaced by
 * docs/content/companions.json in Phase 2.
 */
class PreviewContent {
    val companions =
        listOf(
            PreviewCompanion(
                id = "aldric",
                name = "Sir Aldric",
                title = "the Oathbound Knight",
                personalityTag = "Honorable",
                personalityLine = "Steady, never lies.",
                equipment = "a tower-painted shield",
                abilityName = "Truthsworn",
                abilityKind = AbilityKind.REVEAL,
                backstory = "He swore never to speak a false word, and the oath swore back. Lies show themselves to him.",
            ),
            PreviewCompanion(
                id = "rook",
                name = "Rook Alvarez",
                title = "the Stuntman",
                personalityTag = "Fearless",
                personalityLine = "Placeholder: jumps first, asks later.",
                equipment = "a coil of climbing rope",
                abilityName = "Stunt Double",
                abilityKind = AbilityKind.GUARD,
                backstory = "Placeholder: a film stuntman who has never met a fall he couldn't walk away from.",
            ),
            PreviewCompanion(
                id = "mara",
                name = "Captain Mara Quill",
                title = "the Smuggler Pilot",
                personalityTag = "Cocky",
                personalityLine = "Placeholder: always one lucky break ahead.",
                equipment = "a dented brass compass",
                abilityName = "Lucky Vector",
                abilityKind = AbilityKind.GAMBLE,
                backstory = "Placeholder: she flies by a compass that never stops spinning, and it hasn't failed her yet.",
            ),
        )

    val genres =
        listOf(
            PreviewGenre("FANTASY", "Fantasy", "Old magic, older debts."),
            PreviewGenre("SCIFI", "Sci-Fi", "The future is listening."),
            PreviewGenre("ACTION", "Action", "No time to think. Think anyway."),
        )

    val stories =
        listOf(
            PreviewStory(
                id = "fantasy-sunlit-grove",
                genreId = "FANTASY",
                title = "The Sunlit Grove",
                logline = "The brightest woods have rules. Break one and the forest keeps you forever.",
                thumbnailAsset = "video/fantasy-sunlit-grove/intro.jpg",
            ),
            PreviewStory(
                id = "fantasy-glass-wyrm",
                genreId = "FANTASY",
                title = "The Glass Wyrm's Pass",
                logline = "The only road home crosses the lair of a sleeping crystal dragon.",
                thumbnailAsset = null,
            ),
        )

    /** Launch totals used by the stats line (§6.4, §6.11). */
    val storiesTotal = 6
    val achievementsTotal = 6
    val storiesPerGenre = 2

    fun companion(id: String?): PreviewCompanion? = companions.firstOrNull { it.id == id }

    fun genre(id: String?): PreviewGenre? = genres.firstOrNull { it.id == id }

    fun story(id: String?): PreviewStory? = stories.firstOrNull { it.id == id }

    fun storiesFor(genreId: String?): List<PreviewStory> = stories.filter { it.genreId == genreId }
}
