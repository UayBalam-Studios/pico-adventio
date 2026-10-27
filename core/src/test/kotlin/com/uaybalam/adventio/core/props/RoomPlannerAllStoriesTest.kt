package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.config.RoomLayout
import com.uaybalam.adventio.core.content.TestContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * Room placement over every real story (branch room-stage-props, 2026-10-26), in every layout, with the window 1.2–3.5 m
 * away and up to 0.5 m to either side: every prop is placed on the floor, the window never draws over one, and none
 * stands within the user clearance. At the nominal window, the layouts that put props around the user keep their
 * footprints apart. Only validity is checked, so content edits can't break it unfairly.
 */
class RoomPlannerAllStoriesTest {
    private val catalog = TestContent.catalog

    private fun window(
        lateralM: Float,
        distanceM: Float,
    ): TheaterPose {
        val c = Vec3(lateralM, WINDOW_HEIGHT_M, -distanceM)
        return RoomPlanner.theaterPose(c, Vec3(c.x + 1f, c.y, c.z), Vec3(c.x, c.y, c.z + 1f))
    }

    private fun radius(p: PropPlacement): Float = requireNotNull(catalog.asset(p.assetId)).halfWidthFrac * p.scale

    private fun apart(
        a: PropPlacement,
        b: PropPlacement,
    ): Float {
        val dx = a.position.x - b.position.x
        val dz = a.position.z - b.position.z
        return sqrt(dx * dx + dz * dz)
    }

    @Test
    fun everyStory_standsOnTheFloor_clearOfThePanelsAndTheUser() {
        assertTrue(TestContent.stories.isNotEmpty())
        for (story in TestContent.stories) {
            for (layout in RoomLayout.entries) {
                for (distance in DISTANCES_M) {
                    for (lateral in LATERALS_M) {
                        val pose = window(lateral, distance)
                        assertEquals(RoomPlanner.SOURCE_WINDOW, pose.source)
                        val placements = RoomPlanner.plan(story.props, catalog, pose, layout, HEIGHT_SCALE_M)
                        assertEquals("${story.id} $layout", story.props.size, placements.size)
                        for (p in placements) {
                            val label = "${story.id} $layout window ${distance}m at $lateral: ${p.slot} ${p.assetId}"
                            val asset = requireNotNull(catalog.asset(p.assetId))
                            assertEquals(label, 0f, p.position.y, 0f)
                            assertFalse("$label stands between the user and the panels", RoomPlanner.blocksPanels(p, asset, pose, PANEL_HALF_WIDTH_M))
                            val clear = sqrt(p.position.x * p.position.x + p.position.z * p.position.z) - radius(p)
                            assertTrue("$label is $clear m from the user", clear >= RoomConfigCore.USER_CLEARANCE_M - EPSILON_M)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aroundTheUser_noTwoPropsOverlap() {
        for (story in TestContent.stories) {
            for (layout in listOf(RoomLayout.AROUND_YOU, RoomLayout.ALL_AROUND)) {
                val placements = RoomPlanner.plan(story.props, catalog, window(0f, RoomConfigCore.FALLBACK_DISTANCE_M), layout, HEIGHT_SCALE_M)
                for ((i, a) in placements.withIndex()) {
                    for (b in placements.drop(i + 1)) {
                        assertTrue("${story.id} $layout: ${a.slot} ${a.assetId} and ${b.slot} ${b.assetId}", apart(a, b) >= radius(a) + radius(b))
                    }
                }
            }
        }
    }

    private companion object {
        /** 0.0008 m/dp (the emulator's) × 2.5, the room size. */
        const val HEIGHT_SCALE_M = 0.002f

        /** The screen's and console's half-width: 800 dp at 0.0008 m/dp. */
        const val PANEL_HALF_WIDTH_M = 0.64f
        const val WINDOW_HEIGHT_M = 1.59f
        const val EPSILON_M = 0.001f
        val DISTANCES_M = listOf(1.2f, 1.75f, 2.5f, 3.5f)
        val LATERALS_M = listOf(-0.5f, 0f, 0.5f)
    }
}
