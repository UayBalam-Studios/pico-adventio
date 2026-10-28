package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.TestContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * Room placement over every real story (branch room-stage-props, 2026-10-26), with the window 1.2–3.5 m away and up to
 * 0.5 m to either side: every prop is placed on the floor, ahead of the user and clear of them, whatever its spot. The
 * default spots also keep every prop out from between the user and the screen, and apart from each other at PICO's
 * usual window. Spots the human sets may break those two (the content editor warns); only validity is checked, so
 * content edits can't break this test unfairly.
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

    /** The slotted props at their slots' default spots; a room-only prop (2026-10-28) has only its own spot. */
    private fun defaults(props: List<PropRef>): List<PropRef> = props.map { if (it.slot != null) it.copy(room = null) else it }

    @Test
    fun everyStory_standsOnTheFloor_aheadOfTheUser_andClearOfThem() {
        assertTrue(TestContent.stories.isNotEmpty())
        for (story in TestContent.stories) {
            for (props in listOf(story.props, defaults(story.props))) {
                for (distance in DISTANCES_M) {
                    for (lateral in LATERALS_M) {
                        val pose = window(lateral, distance)
                        assertEquals(RoomPlanner.SOURCE_WINDOW, pose.source)
                        val placements = RoomPlanner.plan(props, catalog, pose, HEIGHT_SCALE_M)
                        assertEquals(story.id, props.size, placements.size)
                        for (p in placements) {
                            val label = "${story.id} window ${distance}m at $lateral: ${p.label} ${p.assetId}"
                            assertEquals(label, 0f, p.position.y, 0f)
                            // The user stands at the Stage origin, which is z = 0; the window faces +z.
                            assertTrue("$label stands behind the user", p.position.z <= -RoomConfigCore.AHEAD_MARGIN_M + EPSILON_M)
                            val clear = sqrt(p.position.x * p.position.x + p.position.z * p.position.z) - radius(p)
                            assertTrue("$label is $clear m from the user", clear >= RoomConfigCore.USER_CLEARANCE_M - EPSILON_M)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theDefaultSpots_keepThePanelsClear_andThePropsApart() {
        for (story in TestContent.stories) {
            // The slots' default spots only: room-only props stand where the content editor puts them.
            val props = defaults(story.props).filter { it.slot != null }
            for (distance in DISTANCES_M) {
                for (lateral in LATERALS_M) {
                    val pose = window(lateral, distance)
                    for (p in RoomPlanner.plan(props, catalog, pose, HEIGHT_SCALE_M)) {
                        val asset = requireNotNull(catalog.asset(p.assetId))
                        assertFalse("${story.id} window ${distance}m at $lateral: ${p.label} ${p.assetId}", RoomPlanner.blocksPanels(p, asset, pose, PANEL_HALF_WIDTH_M))
                    }
                }
            }
            val placements = RoomPlanner.plan(props, catalog, window(0f, RoomConfigCore.FALLBACK_DISTANCE_M), HEIGHT_SCALE_M)
            for ((i, a) in placements.withIndex()) {
                for (b in placements.drop(i + 1)) {
                    assertTrue("${story.id}: ${a.label} ${a.assetId} and ${b.label} ${b.assetId}", apart(a, b) >= radius(a) + radius(b))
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
