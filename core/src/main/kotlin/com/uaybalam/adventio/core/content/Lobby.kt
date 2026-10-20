package com.uaybalam.adventio.core.content

import kotlinx.serialization.Serializable

/**
 * `content/lobby.json`: the props that stand around the screen on every lobby screen (Title, the setup steps,
 * Settings). A story's props replace them while it runs (the human's decision, 2026-10-20). Same slots and
 * rules as a story's props (SP-05, FR-24); an empty list shows none.
 */
@Serializable
data class Lobby(val version: Int = 1, val props: List<PropRef> = emptyList())
