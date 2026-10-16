package com.uaybalam.adventio.core.progress

import kotlinx.serialization.Serializable

/**
 * `run.json` (DATA-04): the FR-22 snapshot. A file that doesn't decode, has another version or impossible values
 * is corrupt; whether it fits the loaded content is SnapshotPolicy's call.
 */
object SnapshotCodec {
    const val VERSION = 1

    fun encode(snapshot: RunSnapshot): String = PersistJson.encodeToString(SnapshotFile.serializer(), SnapshotFile.of(snapshot))

    fun decode(text: String): Decoded<RunSnapshot> {
        val file =
            try {
                PersistJson.decodeFromString(SnapshotFile.serializer(), text)
            } catch (e: IllegalArgumentException) {
                return Decoded.Corrupt("unreadable: ${e.message?.lineSequence()?.firstOrNull()}")
            }
        if (file.version != VERSION) return Decoded.Corrupt("version ${file.version}")
        val difficulty = difficultyOf(file.difficulty) ?: return Decoded.Corrupt("difficulty ${file.difficulty}")
        val sane =
            listOf(file.runId, file.storyId, file.companionId).none { it.isBlank() } &&
                file.seed in 0..Int.MAX_VALUE.toLong() &&
                file.scene >= 0 &&
                file.chargesLeft >= 0 &&
                file.rngDraws >= 0 &&
                file.revealedScenes.all { it >= 0 }
        if (!sane) return Decoded.Corrupt("values")
        return Decoded.Ok(
            RunSnapshot(
                runId = file.runId,
                storyId = file.storyId,
                companionId = file.companionId,
                difficulty = difficulty,
                seed = file.seed,
                runNumber = file.runNumber,
                scene = file.scene,
                chargesLeft = file.chargesLeft,
                revealedScenes = file.revealedScenes.toSet(),
                rngDraws = file.rngDraws,
                savedAtEpochMs = file.savedAtEpochMs,
            ),
        )
    }
}

@Serializable
private data class SnapshotFile(
    val version: Int,
    val runId: String,
    val storyId: String,
    val companionId: String,
    val difficulty: String,
    val seed: Long,
    val runNumber: Int,
    val scene: Int,
    val chargesLeft: Int,
    val revealedScenes: List<Int> = emptyList(),
    val rngDraws: Int,
    val savedAtEpochMs: Long,
) {
    companion object {
        fun of(snapshot: RunSnapshot): SnapshotFile =
            SnapshotFile(
                version = SnapshotCodec.VERSION,
                runId = snapshot.runId,
                storyId = snapshot.storyId,
                companionId = snapshot.companionId,
                difficulty = snapshot.difficulty.name,
                seed = snapshot.seed,
                runNumber = snapshot.runNumber,
                scene = snapshot.scene,
                chargesLeft = snapshot.chargesLeft,
                revealedScenes = snapshot.revealedScenes.sorted(),
                rngDraws = snapshot.rngDraws,
                savedAtEpochMs = snapshot.savedAtEpochMs,
            )
    }
}
