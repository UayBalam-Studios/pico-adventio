package com.uaybalam.adventio.core.log

import org.junit.Assert.assertEquals
import org.junit.Test

class EvtFormatTest {
    @Test
    fun formatsNumbers() {
        assertEquals(
            "EVT theater_opened ms=812 x=0.30",
            EvtFormat.format("theater_opened", "ms" to 812L, "x" to 0.3f),
        )
    }

    @Test
    fun nullRendersDash() {
        assertEquals("EVT run_phase scene=-", EvtFormat.format("run_phase", "scene" to null))
    }

    @Test
    fun quotesSpaces() {
        assertEquals(
            "EVT clip_failed reason=\"no decoder\"",
            EvtFormat.format("clip_failed", "reason" to "no decoder"),
        )
    }
}
