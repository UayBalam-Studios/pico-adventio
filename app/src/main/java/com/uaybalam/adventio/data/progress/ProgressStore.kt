package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.Decoded
import com.uaybalam.adventio.core.progress.Progress
import com.uaybalam.adventio.core.progress.ProgressCodec
import com.uaybalam.adventio.data.AtomicTextFile
import java.io.File

/** A saved value read back. [corrupt]: the file couldn't be used ([detail] says why) and [value] is the empty default. */
data class Loaded<T>(val value: T, val corrupt: Boolean = false, val detail: String? = null)

/** Where progress lives (TECH-05, DATA-03). Called on IO only; it never logs, the repository does. */
interface ProgressStore {
    fun load(): Loaded<Progress>

    fun save(progress: Progress)
}

/**
 * `filesDir/progress.json` (DATA-03). A corrupt file is renamed `progress.json.corrupt-<epochMs>` and progress
 * starts empty. [dir] is resolved on first use, on IO.
 */
class FileProgressStore(dir: () -> File, private val epochClock: () -> Long) : ProgressStore {
    private val file by lazy { AtomicTextFile(File(dir(), FILE_NAME)) }

    override fun load(): Loaded<Progress> {
        val text = file.read() ?: return Loaded(Progress())
        return when (val decoded = ProgressCodec.decode(text)) {
            is Decoded.Ok -> Loaded(decoded.value)
            is Decoded.Corrupt -> Loaded(Progress(), corrupt = true, detail = "${decoded.reason}; kept as ${file.quarantine(epochClock())}")
        }
    }

    override fun save(progress: Progress) {
        file.write(ProgressCodec.encode(progress))
    }

    companion object {
        const val FILE_NAME = "progress.json"
    }
}
