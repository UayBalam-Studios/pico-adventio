package com.uaybalam.adventio.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A small text file the app saves (DATA-06). It is written to `<name>.tmp`, synced to disk and renamed over the old
 * file, so a crash leaves the old file or the new one, never half of one. Call it on IO only. It uses java.io
 * only, so the stores built on it run in JVM unit tests.
 */
class AtomicTextFile(private val file: File) {
    val name: String get() = file.name

    /** The file's text, or null when there is no file. */
    fun read(): String? = if (file.isFile) file.readText(Charsets.UTF_8) else null

    fun write(text: String) {
        val dir = requireNotNull(file.parentFile) { "no folder for ${file.name}" }
        dir.mkdirs()
        val tmp = File(dir, "${file.name}$TMP_SUFFIX")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    /** Moves an unreadable file aside as `<name>.corrupt-<epochMs>` and returns that name, or null if it couldn't. */
    fun quarantine(epochMs: Long): String? {
        val target = File(file.parentFile, "${file.name}$CORRUPT_SUFFIX$epochMs")
        return if (file.renameTo(target)) target.name else null
    }

    /** True when there was a file and it is gone now. */
    fun delete(): Boolean = file.delete()

    companion object {
        const val TMP_SUFFIX = ".tmp"
        const val CORRUPT_SUFFIX = ".corrupt-"
    }
}
