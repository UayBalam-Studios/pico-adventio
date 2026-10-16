package com.uaybalam.adventio.core.progress

import com.uaybalam.adventio.core.run.Difficulty
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `progress.json` (DATA-03) without the descoped achievement fields. Unknown fields are ignored, so a file that
 * still has the PRD's `achievements`, `companionWins`, `rescues` or `gambleSaves` loads. A file that doesn't
 * decode, has another version, a negative count or an unknown difficulty is corrupt.
 */
object ProgressCodec {
    const val VERSION = 1

    fun encode(progress: Progress): String = PersistJson.encodeToString(ProgressFile.serializer(), ProgressFile.of(progress))

    fun decode(text: String): Decoded<Progress> {
        val file =
            try {
                PersistJson.decodeFromString(ProgressFile.serializer(), text)
            } catch (e: IllegalArgumentException) {
                return Decoded.Corrupt("unreadable: ${e.message?.lineSequence()?.firstOrNull()}")
            }
        if (file.version != VERSION) return Decoded.Corrupt("version ${file.version}")
        if (file.runs < 0 || file.wins < 0 || file.losses < 0) return Decoded.Corrupt("negative count")
        val completed = mutableMapOf<String, StoryRecord>()
        for ((storyId, record) in file.completed) {
            val best = difficultyOf(record.best) ?: return Decoded.Corrupt("difficulty ${record.best}")
            if (storyId.isBlank() || record.wins < 1) return Decoded.Corrupt("record $storyId")
            completed[storyId] = StoryRecord(best, record.wins, record.firstAtEpochMs)
        }
        val last = file.last ?: LastPicksFile()
        val lastDifficulty = last.difficulty?.let { difficultyOf(it) ?: return Decoded.Corrupt("difficulty $it") }
        return Decoded.Ok(Progress(file.runs, file.wins, file.losses, completed, LastPicks(lastDifficulty, last.companionId, last.genreId)))
    }
}

/** The JSON settings of the files the app saves: every field written except nulls; unknown fields ignored on read. */
internal val PersistJson =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

/** Saved enum names are exact: `NORMAL`, never `normal`. */
internal fun difficultyOf(name: String): Difficulty? = Difficulty.entries.firstOrNull { it.name == name }

@Serializable
private data class ProgressFile(
    val version: Int,
    val runs: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val completed: Map<String, StoryRecordFile> = emptyMap(),
    val last: LastPicksFile? = null,
) {
    companion object {
        fun of(progress: Progress): ProgressFile =
            ProgressFile(
                version = ProgressCodec.VERSION,
                runs = progress.runs,
                wins = progress.wins,
                losses = progress.losses,
                completed = progress.completed.mapValues { (_, record) -> StoryRecordFile(record.best.name, record.wins, record.firstAtEpochMs) },
                last = progress.last.takeIf { it != LastPicks() }?.let { LastPicksFile(it.difficulty?.name, it.companionId, it.genreId) },
            )
    }
}

@Serializable
private data class StoryRecordFile(val best: String, val wins: Int, val firstAtEpochMs: Long)

@Serializable
private data class LastPicksFile(val difficulty: String? = null, val companionId: String? = null, val genreId: String? = null)
