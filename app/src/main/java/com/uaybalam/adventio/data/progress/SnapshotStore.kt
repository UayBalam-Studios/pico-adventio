package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.Decoded
import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.progress.SnapshotCodec
import com.uaybalam.adventio.data.AtomicTextFile
import java.io.File

/** Where the run saved for Resume lives (FR-22, DATA-04). Called on IO only; it never logs, the repository does. */
interface SnapshotStore {
    fun load(): Loaded<RunSnapshot?>

    fun save(snapshot: RunSnapshot)

    /** True when there was a saved run to delete. */
    fun clear(): Boolean
}

/** `filesDir/run.json` (DATA-04). A corrupt file is deleted. [dir] is resolved on first use, on IO. */
class FileSnapshotStore(dir: () -> File) : SnapshotStore {
    private val file by lazy { AtomicTextFile(File(dir(), FILE_NAME)) }

    override fun load(): Loaded<RunSnapshot?> {
        val text = file.read() ?: return Loaded(null)
        return when (val decoded = SnapshotCodec.decode(text)) {
            is Decoded.Ok -> Loaded(decoded.value)
            is Decoded.Corrupt -> {
                file.delete()
                Loaded(null, corrupt = true, detail = decoded.reason)
            }
        }
    }

    override fun save(snapshot: RunSnapshot) {
        file.write(SnapshotCodec.encode(snapshot))
    }

    override fun clear(): Boolean = file.delete()

    companion object {
        const val FILE_NAME = "run.json"
    }
}
