package com.uaybalam.adventio.core.room

import com.uaybalam.adventio.core.config.RoomMeshConfigCore
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The room's world mesh (2026-11-18): which real surfaces hide content, and the triangles that do. */
class RoomMeshTest {
    @Test
    fun furniture_hidesBehindFurnitureAndPeople_neverBehindTheRoomsShell() {
        val keeps = listOf("TABLE", "SOFA", "CHAIR", "BED", "CABINET", "PLANT", "LAMP", "SCREEN", "REFRIGERATOR", "WASHING_MACHINE", "COLUMN", "HUMAN")
        val never = listOf("FLOOR", "CEILING", "WALL", "DOOR", "WINDOW", "OPENING", "CURTAIN", "WALL_ART", "BEAM", "STAIRWAY", "VIRTUAL_WALL", "UNKNOWN")
        keeps.forEach { assertTrue(it, RoomMeshLabels.FURNITURE.keeps(it)) }
        never.forEach { assertFalse(it, RoomMeshLabels.FURNITURE.keeps(it)) }
        assertEquals(RoomMeshConfigCore.FURNITURE_LABELS, keeps.toSet())
    }

    @Test
    fun theComparisonSets_skipOnlyTheFloor_orKeepEverything() {
        assertFalse(RoomMeshLabels.NO_FLOOR.keeps("FLOOR"))
        listOf("WALL", "CEILING", "TABLE", "UNKNOWN").forEach { assertTrue(it, RoomMeshLabels.NO_FLOOR.keeps(it)) }
        listOf("FLOOR", "WALL", "TABLE", "UNKNOWN").forEach { assertTrue(it, RoomMeshLabels.ALL.keeps(it)) }
    }

    @Test
    fun aTriangle_hidesContent_whenTwoOfItsThreeVerticesAreFurniture() {
        // Four vertices along a table's edge: 0 and 1 are the table, 2 and 3 the floor beside it.
        val labels = listOf("TABLE", "TABLE", "FLOOR", "FLOOR")
        val indices = listOf(0, 1, 2, 1, 3, 2)
        val split = requireNotNull(RoomMeshFilter.split(4, indices, labels, RoomMeshLabels.FURNITURE))
        assertArrayEquals(intArrayOf(0, 1, 2), split.kept)
        assertArrayEquals(intArrayOf(1, 3, 2), split.rest)
        assertEquals(1, split.keptTriangles)
        assertEquals(1, split.restTriangles)
    }

    @Test
    fun everyTriangle_goesOneWayOrTheOther() {
        val labels = listOf("SOFA", "WALL", "SOFA", "UNKNOWN", "SOFA", "HUMAN")
        val indices = listOf(0, 1, 2, 2, 3, 4, 3, 4, 5, 1, 3, 5, 0, 2, 4)
        val split = requireNotNull(RoomMeshFilter.split(6, indices, labels, RoomMeshLabels.FURNITURE))
        assertEquals(indices.size / 3, split.keptTriangles + split.restTriangles)
        assertArrayEquals(intArrayOf(0, 1, 2, 2, 3, 4, 3, 4, 5, 0, 2, 4), split.kept)
        assertArrayEquals(intArrayOf(1, 3, 5), split.rest)
    }

    @Test
    fun labelsNotOnePerVertex_keepTheWholeAnchor_onlyWhenEveryLabelHidesContent() {
        val indices = listOf(0, 1, 2)
        val allFurniture = requireNotNull(RoomMeshFilter.split(3, indices, listOf("CHAIR"), RoomMeshLabels.FURNITURE))
        assertArrayEquals(intArrayOf(0, 1, 2), allFurniture.kept)
        val mixed = requireNotNull(RoomMeshFilter.split(3, indices, listOf("CHAIR", "WALL"), RoomMeshLabels.FURNITURE))
        assertEquals(0, mixed.keptTriangles)
        assertArrayEquals(intArrayOf(0, 1, 2), mixed.rest)
        val none = requireNotNull(RoomMeshFilter.split(3, indices, emptyList(), RoomMeshLabels.ALL))
        assertEquals(0, none.keptTriangles)
    }

    @Test
    fun aBrokenIndexList_isRefused() {
        val labels = listOf("TABLE", "TABLE", "TABLE")
        assertNull(RoomMeshFilter.split(3, listOf(0, 1), labels, RoomMeshLabels.ALL))
        assertNull(RoomMeshFilter.split(3, listOf(0, 1, 3), labels, RoomMeshLabels.ALL))
        assertNull(RoomMeshFilter.split(3, listOf(0, -1, 2), labels, RoomMeshLabels.ALL))
    }

    @Test
    fun anEmptyAnchor_hasNothingToHide() {
        val split = requireNotNull(RoomMeshFilter.split(0, emptyList(), emptyList(), RoomMeshLabels.FURNITURE))
        assertEquals(0, split.keptTriangles)
        assertEquals(0, split.restTriangles)
    }

    @Test
    fun bounds_coverOnlyTheVerticesTheTrianglesUse() {
        val xyz =
            floatArrayOf(
                -1f, 0f, 0f,
                1f, 2f, 0f,
                0f, 0f, 4f,
                100f, 100f, 100f,
            )
        val box = requireNotNull(RoomMeshFilter.bounds(xyz, intArrayOf(0, 1, 2)))
        assertEquals(Vec3(0f, 1f, 2f), box.center)
        assertEquals(Vec3(1f, 1f, 2f), box.halfExtent)
        assertNull(RoomMeshFilter.bounds(xyz, IntArray(0)))
    }

    @Test
    fun labelCounts_nameTheCommonestFirst() {
        val labels = List(5) { "WALL" } + List(9) { "TABLE" } + List(2) { "FLOOR" } + List(2) { "CHAIR" } + listOf("LAMP")
        assertEquals("TABLE:9|WALL:5|CHAIR:2|FLOOR:2", RoomMeshFilter.labelCounts(labels))
        assertEquals("", RoomMeshFilter.labelCounts(emptyList()))
    }

    @Test
    fun theBudget_letsAnAnchorGrowOnlyWithinTheMaximum() {
        val budget = RoomMeshBudget(max = 100)
        assertTrue(budget.fits("a", 60))
        budget.set("a", 60)
        assertTrue(budget.fits("b", 40))
        assertFalse(budget.fits("b", 41))
        // An anchor's own count is replaced, not added to.
        assertTrue(budget.fits("a", 100))
        budget.set("b", 40)
        assertEquals(100, budget.total)
        assertEquals(2, budget.anchors)
        budget.remove("a")
        assertEquals(40, budget.total)
        assertTrue(budget.fits("c", 60))
        budget.clear()
        assertEquals(0, budget.total)
    }
}
