package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.TestContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * FR-24 over every real story (PRD Phase 4) and the lobby (2026-10-20): each prop is placed, stays inside the window and isn't shrunk past
 * [MIN_FIT], with the front answer either way and nothing behind the window plane (the shipped behind=0). Only
 * validity is checked, so content edits can't break it unfairly. metersPerDp 0.001 and SCALE 1.0, as in
 * PropPlannerTest. A story's props stand in the room (2026-10-28, the human's decision), where a prop may be taller
 * than the window: only the lobby's, which always stand around the window, must fit under its top. Every screen size
 * (2026-11-07) keeps the props inside the window; only the default size must keep them from shrinking past [MIN_FIT],
 * since the wings narrow as the screen grows.
 */
class PropPlannerAllStoriesTest {
    private val catalog = TestContent.catalog
    private val halfWidthDp = TheaterConfigCore.WINDOW_WIDTH_DP / 2f - PropPlanner.EDGE_MARGIN_DP

    /** Every prop set the app places: each story's, then the lobby's. */
    private val sets: List<Pair<String, List<PropRef>>> by lazy { TestContent.stories.map { it.id to it.props } + (LOBBY to TestContent.lobby.props) }

    @Test
    fun everyStory_placesEveryProp_insideTheWindow() {
        assertTrue(TestContent.stories.isNotEmpty())
        for (size in ScreenSize.entries) for ((id, props) in sets) {
            val layout = TheaterLayout.of(size)
            val headroomDp = TheaterConfigCore.WINDOW_HEIGHT_DP / 2f - layout.groundLineYDp - PropPlanner.EDGE_MARGIN_DP
            for (frontAllowed in listOf(true, false)) {
                val constraints = PropConstraints(frontAllowed = frontAllowed, behindAllowed = false)
                val placements = PropPlanner.plan(props, catalog, constraints, METERS_PER_DP, scale = 1f, layout = layout)
                // Room-only props (2026-10-28) don't stand around the window.
                assertEquals("$size $id front=$frontAllowed", props.count { it.theaterSlot != null }, placements.size)
                for (p in placements) {
                    val label = "$size $id front=$frontAllowed ${p.label} ${p.assetId}"
                    val asset = requireNotNull(catalog.asset(p.assetId))
                    val dxDp = p.position.x / METERS_PER_DP
                    assertTrue("$label sticks out sideways", abs(dxDp) + asset.halfWidthFrac * asset.heightDp * p.fit <= halfWidthDp + EPSILON_DP)
                    if (id == LOBBY) assertTrue("$label sticks out of the top", asset.heightDp * p.fit <= headroomDp + EPSILON_DP)
                    if (size == ScreenSize.DEFAULT) assertTrue("$label is shrunk to ${p.fit}", p.fit >= MIN_FIT)
                    assertEquals(label, layout.groundLineYDp * METERS_PER_DP, p.position.y, 1e-6f)
                }
            }
        }
    }

    @Test
    fun withTheShippedAnswers_noPropStandsBehindThePlane() {
        // front=1, behind=0 (CLAUDE.md, Phase 2): content behind the window plane doesn't render.
        val shipped = PropConstraints(frontAllowed = true, behindAllowed = false)
        for (size in ScreenSize.entries) for ((id, props) in sets) {
            for (p in PropPlanner.plan(props, catalog, shipped, METERS_PER_DP, scale = 1f, layout = TheaterLayout.of(size))) {
                assertTrue("$size $id ${p.label} ${p.assetId} at z ${p.position.z}", p.position.z >= 0f)
            }
        }
    }

    private companion object {
        const val METERS_PER_DP = 0.001f
        const val MIN_FIT = 0.6f
        const val EPSILON_DP = 0.01f
        const val LOBBY = "lobby"
    }
}
