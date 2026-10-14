package com.uaybalam.adventio.core.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-05. */
class RngTest {
    @Test
    fun sameSeed_sameFirstFiveValues() {
        val a = Rng.seeded(12345L)
        val b = Rng.seeded(12345L)
        assertEquals(List(5) { a.nextLong() }, List(5) { b.nextLong() })
        assertEquals(5, a.draws)
    }

    @Test
    fun seedZero_works_andStateIsNeverZero() {
        val rng = Rng.seeded(0L)
        assertNotEquals(0L, rng.state)
        rng.nextLong()
        assertNotEquals(0L, rng.state)
        // A seed that xors to 0 falls back to state 1 (FR-05).
        assertEquals(1L, Rng.seeded(0x9E3779B97F4A7C15UL.toLong()).state)
    }

    @Test
    fun nextInt3_isUniform() {
        val rng = Rng.seeded(98765L)
        val counts = IntArray(3)
        repeat(10_000) { counts[rng.nextInt(3)]++ }
        counts.forEach { assertTrue("${counts.toList()}", it in 3_000..3_700) }
    }

    @Test
    fun restore_continuesTheSameSequence() {
        val original = Rng.seeded(42L).apply { repeat(7) { nextLong() } }
        val copy = Rng.restore(original.state, original.draws)
        assertEquals(original.nextLong(), copy.nextLong())
        assertEquals(8, copy.draws)
    }
}
