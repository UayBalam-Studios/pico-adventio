package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.LastPicks
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.progress.StoryRecord
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** DATA-03 and DATA-06: `progress.json` on disk. Each check uses a new store, as after a restart. */
class FileProgressStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_760_000_000_000L
    private val progress =
        Progress(
            runs = 2,
            wins = 1,
            losses = 1,
            completed = mapOf("fantasy-sunlit-grove" to StoryRecord(Difficulty.NORMAL, wins = 1, firstAtEpochMs = now)),
            last = LastPicks(Difficulty.NORMAL, "aldric", "FANTASY"),
        )

    private fun store() = FileProgressStore({ folder.root }, { now })

    private fun files(): List<String> = folder.root.list().orEmpty().sorted()

    @Test
    fun noFile_loadsEmptyProgress() {
        assertEquals(Loaded(Progress()), store().load())
    }

    @Test
    fun savedProgress_loadsBack_andNoTempFileIsLeft() {
        store().save(progress)
        assertEquals(Loaded(progress), store().load())
        assertEquals(listOf(FileProgressStore.FILE_NAME), files())
    }

    @Test
    fun aLaterSave_replacesTheFile() {
        store().save(progress)
        val next = progress.copy(runs = 3, losses = 2)
        store().save(next)
        assertEquals(Loaded(next), store().load())
    }

    @Test
    fun aCorruptFile_isKeptAside_andProgressStartsEmpty() {
        File(folder.root, FileProgressStore.FILE_NAME).writeText("{ not json")
        val loaded = store().load()
        assertEquals(Progress(), loaded.value)
        assertTrue(loaded.corrupt)
        val aside = "${FileProgressStore.FILE_NAME}.corrupt-$now"
        assertEquals(listOf(aside), files())
        assertEquals("{ not json", File(folder.root, aside).readText())

        store().save(progress)
        assertEquals(Loaded(progress), store().load())
    }
}
