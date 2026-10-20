package com.uaybalam.adventio.core.content

import kotlinx.serialization.json.Json

/** Decodes the content files (FR-20). Unknown keys are ignored, so newer files still load. */
object ContentCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun genres(text: String): List<Genre> = json.decodeFromString(GenresFile.serializer(), text).genres

    fun companions(text: String): List<Companion> = json.decodeFromString(CompanionsFile.serializer(), text).companions

    fun story(text: String): Story = json.decodeFromString(Story.serializer(), text)

    fun catalog(text: String): PropCatalog = json.decodeFromString(PropCatalog.serializer(), text)

    fun lobby(text: String): Lobby = json.decodeFromString(Lobby.serializer(), text)
}
