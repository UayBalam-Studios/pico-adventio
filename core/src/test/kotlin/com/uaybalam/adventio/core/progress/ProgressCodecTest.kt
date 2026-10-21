package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DATA-03 `progress.json`, without the descoped achievement fields. */
class ProgressCodecTest {
    private val progress =
        Progress(
            runs = 5,
            wins = 3,
            losses = 2,
            completed =
                mapOf(
                    "fantasy-sunlit-grove" to StoryRecord(Difficulty.HARD, wins = 2, firstAtEpochMs = 1_760_000_000_000L),
                    "scifi-red-dust" to StoryRecord(Difficulty.EASY, wins = 1, firstAtEpochMs = 1_760_000_100_000L),
                ),
            last = LastPicks("rook", "SCIFI"),
        )

    @Test
    fun roundTrip() {
        assertEquals(Decoded.Ok(progress), ProgressCodec.decode(ProgressCodec.encode(progress)))
    }

    @Test
    fun emptyProgress_writesEveryCountAndNoLastPicks() {
        val text = ProgressCodec.encode(Progress())
        assertEquals("""{"version":1,"runs":0,"wins":0,"losses":0,"completed":{}}""", text)
        assertEquals(Decoded.Ok(Progress()), ProgressCodec.decode(text))
    }

    @Test
    fun partialLastPicks_roundTrip() {
        val picks = Progress(last = LastPicks(genreId = "SCIFI"))
        assertEquals(Decoded.Ok(picks), ProgressCodec.decode(ProgressCodec.encode(picks)))
    }

    @Test
    fun thePrdExample_withItsAchievementFields_loads() {
        // DATA-03's example file: the descoped fields and an unknown one are ignored.
        val text =
            """{"version":1,"runs":0,"wins":0,"losses":0,"completed":{"fantasy-sunlit-grove":{"best":"NORMAL","wins":1,"firstAtEpochMs":0}},""" +
                """"companionWins":["rook"],"rescues":0,"gambleSaves":0,"achievements":["FIRST_WIN"],"achievementsPending":["FIRST_WIN"],""" +
                """"last":{"difficulty":"NORMAL","companionId":"rook","genreId":"FANTASY"},"later":{"x":1}}"""
        val loaded = (ProgressCodec.decode(text) as Decoded.Ok).value
        assertEquals(StoryRecord(Difficulty.NORMAL, wins = 1, firstAtEpochMs = 0), loaded.completed["fantasy-sunlit-grove"])
        assertEquals(LastPicks("rook", "FANTASY"), loaded.last)
    }

    @Test
    fun aLastDifficulty_fromBeforeTheStoriesHadTheirOwn_isIgnored() {
        // The lobby asked for a difficulty until 2026-10-20; an old file's pick, even an unknown one, is dropped.
        listOf("NORMAL", "EXTREME").forEach { name ->
            val text = """{"version":1,"runs":0,"wins":0,"losses":0,"completed":{},"last":{"difficulty":"$name","companionId":"mara"}}"""
            assertEquals(Decoded.Ok(Progress(last = LastPicks(companionId = "mara"))), ProgressCodec.decode(text))
        }
        val written = ProgressCodec.encode(Progress(last = LastPicks(companionId = "mara")))
        assertEquals("""{"version":1,"runs":0,"wins":0,"losses":0,"completed":{},"last":{"companionId":"mara"}}""", written)
    }

    @Test
    fun brokenFiles_areCorrupt() {
        listOf(
            "",
            "{",
            "[]",
            """{"runs":1}""",
            """{"version":2,"runs":0,"wins":0,"losses":0,"completed":{}}""",
            """{"version":1,"runs":-1,"wins":0,"losses":0,"completed":{}}""",
            """{"version":1,"runs":"many","wins":0,"losses":0,"completed":{}}""",
            """{"version":1,"runs":1,"wins":1,"losses":0,"completed":{"x":{"best":"LEGENDARY","wins":1,"firstAtEpochMs":0}}}""",
            """{"version":1,"runs":1,"wins":1,"losses":0,"completed":{"x":{"best":"normal","wins":1,"firstAtEpochMs":0}}}""",
            """{"version":1,"runs":1,"wins":1,"losses":0,"completed":{"x":{"best":"NORMAL","wins":0,"firstAtEpochMs":0}}}""",
        ).forEach { text -> assertTrue(text, ProgressCodec.decode(text) is Decoded.Corrupt) }
    }
}
