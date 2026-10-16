package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.content.TestContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * FR-24 over every real story (PRD Phase 4): each prop is placed, stays inside the window and isn't shrunk past
 * [MIN_FIT], with the front answer either way and nothing behind the window plane (the shipped behind=0). Only
 * validity is checked, so content edits can't break it unfairly. metersPerDp 0.001 and SCALE 1.0, as in
 * PropPlannerTest.
 */
class PropPlannerAllStoriesTest {
    private val catalog = TestContent.catalog
    private val halfWidthDp = TheaterConfigCore.WINDOW_WIDTH_DP / 2f - PropPlanner.EDGE_MARGIN_DP
    private val headroomDp = TheaterConfigCore.WINDOW_HEIGHT_DP / 2f - TheaterConfigCore.GROUND_LINE_Y_DP - PropPlanner.EDGE_MARGIN_DP

    @Test
    fun everyStory_placesEveryProp_insideTheWindow() {
        assertTrue(TestContent.stories.isNotEmpty())
        for (story in TestContent.stories) {
            for (frontAllowed in listOf(true, false)) {
                val constraints = PropConstraints(frontAllowed = frontAllowed, behindAllowed = false)
                val placements = PropPlanner.plan(story.props, catalog, constraints, METERS_PER_DP, scale = 1f)
                assertEquals("${story.id} front=$frontAllowed", story.props.size, placements.size)
                for (p in placements) {
                    val label = "${story.id} front=$frontAllowed ${p.slot} ${p.assetId}"
                    val asset = requireNotNull(catalog.asset(p.assetId))
                    val dxDp = p.position.x / METERS_PER_DP
                    assertTrue("$label sticks out sideways", abs(dxDp) + asset.halfWidthFrac * asset.heightDp * p.fit <= halfWidthDp + EPSILON_DP)
                    assertTrue("$label sticks out of the top", asset.heightDp * p.fit <= headroomDp + EPSILON_DP)
                    assertTrue("$label is shrunk to ${p.fit}", p.fit >= MIN_FIT)
                    assertEquals(label, TheaterConfigCore.GROUND_LINE_Y_DP * METERS_PER_DP, p.position.y, 1e-6f)
                }
            }
        }
    }

    @Test
    fun withTheShippedAnswers_noPropStandsBehindThePlane() {
        // front=1, behind=0 (CLAUDE.md, Phase 2): content behind the window plane doesn't render.
        val shipped = PropConstraints(frontAllowed = true, behindAllowed = false)
        for (story in TestContent.stories) {
            for (p in PropPlanner.plan(story.props, catalog, shipped, METERS_PER_DP, scale = 1f)) {
                assertTrue("${story.id} ${p.slot} ${p.assetId} at z ${p.position.z}", p.position.z >= 0f)
            }
        }
    }

    private companion object {
        const val METERS_PER_DP = 0.001f
        const val MIN_FIT = 0.6f
        const val EPSILON_DP = 0.01f
    }
}
