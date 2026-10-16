package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.run.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** DATA-04 and DATA-06: `run.json`, the run saved for Resume (FR-22). Each check uses a new store, as after a restart. */
class FileSnapshotStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val snapshot =
        RunSnapshot(
            runId = "run-1",
            storyId = "fantasy-sunlit-grove",
            companionId = "aldric",
            difficulty = Difficulty.NORMAL,
            seed = 4242L,
            runNumber = 1,
            scene = 1,
            chargesLeft = 0,
            revealedScenes = setOf(0),
            rngDraws = 0,
            savedAtEpochMs = 1_760_000_000_000L,
        )

    private fun store() = FileSnapshotStore { folder.root }

    @Test
    fun noFile_loadsNothing() {
        assertEquals(Loaded<RunSnapshot?>(null), store().load())
        assertFalse(store().clear())
    }

    @Test
    fun aSavedRun_loadsBack_andClearDeletesIt() {
        store().save(snapshot)
        store().save(snapshot.copy(savedAtEpochMs = snapshot.savedAtEpochMs + 1))
        assertEquals(Loaded<RunSnapshot?>(snapshot.copy(savedAtEpochMs = snapshot.savedAtEpochMs + 1)), store().load())
        assertEquals(listOf(FileSnapshotStore.FILE_NAME), folder.root.list().orEmpty().toList())
        assertTrue(store().clear())
        assertEquals(Loaded<RunSnapshot?>(null), store().load())
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())
    }

    @Test
    fun aCorruptFile_isDeleted() {
        File(folder.root, FileSnapshotStore.FILE_NAME).writeText("""{"version":1}""")
        val loaded = store().load()
        assertNull(loaded.value)
        assertTrue(loaded.corrupt)
        assertFalse(File(folder.root, FileSnapshotStore.FILE_NAME).exists())
    }
}
