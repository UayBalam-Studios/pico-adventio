package com.uaybalam.adventio.core.video

import org.junit.Assert.assertEquals
import org.junit.Test

/** A held clip's gray (2026-11-27) is its last frame's luma, expanded from the video's range. */
class LumaTest {
    @Test
    fun limitedRange_expandsToFull() {
        assertEquals(0, Luma.gray(16, limited = true))
        assertEquals(255, Luma.gray(235, limited = true))
        assertEquals(128, Luma.gray(126, limited = true))
    }

    @Test
    fun limitedRange_clampsFootroomAndHeadroom() {
        assertEquals(0, Luma.gray(0, limited = true))
        assertEquals(255, Luma.gray(255, limited = true))
    }

    @Test
    fun fullRange_isAsItIs() {
        assertEquals(0, Luma.gray(0, limited = false))
        assertEquals(73, Luma.gray(73, limited = false))
        assertEquals(255, Luma.gray(255, limited = false))
    }

    @Test
    fun table_matchesEveryByte() {
        val table = Luma.table(limited = true)
        assertEquals(256, table.size)
        (0..255).forEach { assertEquals(Luma.gray(it, limited = true), table[it]) }
    }
}
