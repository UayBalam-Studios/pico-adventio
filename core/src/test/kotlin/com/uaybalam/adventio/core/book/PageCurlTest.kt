package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class PageCurlTest {
    private val w = BookConfigCore.PAGE_W_DP
    private val n = BookConfigCore.CURL_SEGMENTS

    private fun xs(p: FloatArray) = (0..n).map { p[it * 3] }

    private fun zs(p: FloatArray) = (0..n).map { p[it * 3 + 1] }

    @Test
    fun atRest_theLeafLiesOnTheRightPage_andEndsOnTheLeft() {
        val start = PageCurl.profile(0f)
        val end = PageCurl.profile(1f)
        for (i in 0..n) {
            assertEquals(i * w / n, start[i * 3], EPS)
            assertEquals(0f, start[i * 3 + 1], EPS)
            assertEquals(-i * w / n, end[i * 3], EPS)
            assertEquals(0f, end[i * 3 + 1], EPS)
        }
    }

    @Test
    fun theLeaf_neverStretches() {
        for (step in 0..20) {
            val p = PageCurl.profile(step / 20f)
            var length = 0f
            for (i in 1..n) length += hypot(p[i * 3] - p[(i - 1) * 3], p[i * 3 + 1] - p[(i - 1) * 3 + 1])
            assertEquals(w, length, 1e-2f)
        }
    }

    @Test
    fun theLeaf_staysInFrontOfTheSpine_andWithinAPageWidth() {
        for (step in 0..100) {
            val p = PageCurl.profile(step / 100f)
            assertTrue("p=${step / 100f}", zs(p).all { it >= -EPS })
            assertTrue(zs(p).all { it <= w + EPS })
            assertTrue(xs(p).all { it in -w - EPS..w + EPS })
        }
    }

    @Test
    fun midTurn_theLeafCurls_freeEdgeLeadingThenTrailing() {
        val early = PageCurl.profile(0.25f)
        val late = PageCurl.profile(0.75f)
        // Early the free edge has turned further than the spine end (it leads); late it has turned less (it trails).
        assertTrue(early[n * 3 + 2] > early[2])
        assertTrue(late[n * 3 + 2] < late[2])
    }

    @Test
    fun ease_runsZeroToOne() {
        assertEquals(0f, PageCurl.ease(0f), EPS)
        assertEquals(0.5f, PageCurl.ease(0.5f), EPS)
        assertEquals(1f, PageCurl.ease(1f), EPS)
    }

    private companion object {
        const val EPS = 1e-3f
    }
}
