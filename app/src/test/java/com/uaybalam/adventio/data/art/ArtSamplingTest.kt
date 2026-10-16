package com.uaybalam.adventio.data.art

import org.junit.Assert.assertEquals
import org.junit.Test

/** §6.10: images decode at the size they're drawn at, never smaller. */
class ArtSamplingTest {
    @Test
    fun aPortrait_shrinksToTheAvatar() {
        assertEquals(4, ArtSampling.inSampleSize(1024, 1024, 208, 208)) // 256 px still covers 208
        assertEquals(2, ArtSampling.inSampleSize(1024, 1024, 300, 300))
    }

    @Test
    fun bothSidesMustStillCover_forACrop() {
        assertEquals(2, ArtSampling.inSampleSize(2000, 1000, 500, 500)) // at 4 the height (250) would be short
    }

    @Test
    fun aSmallImage_orAnUnknownSize_decodesInFull() {
        assertEquals(1, ArtSampling.inSampleSize(640, 360, 1456, 819)) // a clip thumbnail on the screen
        assertEquals(1, ArtSampling.inSampleSize(1024, 1024, 0, 0))
        assertEquals(1, ArtSampling.inSampleSize(-1, -1, 200, 200)) // the header couldn't be read
    }
}
