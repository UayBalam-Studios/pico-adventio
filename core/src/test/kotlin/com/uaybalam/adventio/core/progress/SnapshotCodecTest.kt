package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DATA-04 `run.json`, the FR-22 snapshot. */
class SnapshotCodecTest {
    private val snapshot =
        RunSnapshot(
            runId = "6f1c2a3e-0000-4000-8000-000000000001",
            storyId = "fantasy-sunlit-grove",
            companionId = "mara",
            difficulty = Difficulty.HARD,
            seed = 2_147_483_647L,
            runNumber = 3,
            scene = 2,
            chargesLeft = 0,
            revealedScenes = setOf(1, 0),
            rngDraws = 2,
            savedAtEpochMs = 1_760_000_000_000L,
        )

    private val text = SnapshotCodec.encode(snapshot)

    @Test
    fun roundTrip() {
        assertEquals(Decoded.Ok(snapshot), SnapshotCodec.decode(text))
    }

    @Test
    fun file_hasTheFr22Fields() {
        assertTrue(text, text.startsWith("""{"version":1,"runId":"6f1c2a3e"""))
        assertTrue(text, """"difficulty":"HARD"""" in text)
        assertTrue(text, """"revealedScenes":[0,1]""" in text)
        assertTrue(text, """"rngDraws":2,"savedAtEpochMs":1760000000000}""" in text)
    }

    @Test
    fun unknownFields_areIgnored() {
        val withEarned = text.replace("\"rngDraws\"", "\"earned\":[\"FIRST_WIN\"],\"rngDraws\"")
        assertEquals(Decoded.Ok(snapshot), SnapshotCodec.decode(withEarned))
    }

    @Test
    fun brokenFiles_areCorrupt() {
        listOf(
            "",
            "not json",
            """{"version":1}""",
            text.replace("\"version\":1", "\"version\":2"),
            text.replace("\"HARD\"", "\"hard\""),
            text.replace("\"scene\":2", "\"scene\":-1"),
            text.replace("\"chargesLeft\":0", "\"chargesLeft\":-1"),
            text.replace("\"rngDraws\":2", "\"rngDraws\":-2"),
            text.replace("\"seed\":2147483647", "\"seed\":2147483648"),
            text.replace("\"storyId\":\"fantasy-sunlit-grove\"", "\"storyId\":\" \""),
            text.replace("[0,1]", "[-1]"),
        ).forEach { broken -> assertTrue(broken, SnapshotCodec.decode(broken) is Decoded.Corrupt) }
    }
}
