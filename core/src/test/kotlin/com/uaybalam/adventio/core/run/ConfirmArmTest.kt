package com.uaybalam.adventio.core.run

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmArmTest {
    @Test
    fun firstTap_armsOnly() {
        val arm = ConfirmArm(3_000L)
        assertFalse(arm.tap(1_000L))
        assertTrue(arm.isArmed(1_000L))
    }

    @Test
    fun secondTapWithinWindow_confirms() {
        val arm = ConfirmArm(3_000L)
        arm.tap(1_000L)
        assertTrue(arm.tap(1_000L + 2_999L))
        assertFalse(arm.isArmed(1_000L + 2_999L))
    }

    @Test
    fun secondTapAfterWindow_reArms() {
        val arm = ConfirmArm(3_000L)
        arm.tap(1_000L)
        assertFalse(arm.tap(1_000L + 3_001L))
        assertTrue(arm.isArmed(1_000L + 3_001L))
        assertTrue(arm.tap(1_000L + 3_001L + 500L))
    }
}
