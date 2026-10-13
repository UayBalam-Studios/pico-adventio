package com.uaybalam.adventio.core.run

/** Two-tap confirmation: the first tap arms, a second tap within [windowMs] confirms (FR-12, UI-11). */
class ConfirmArm(private val windowMs: Long) {
    private var armedAtMs: Long? = null

    /** Returns true when this tap confirms; otherwise it (re-)arms. */
    fun tap(nowMs: Long): Boolean {
        val armedAt = armedAtMs
        return if (armedAt != null && nowMs - armedAt <= windowMs) {
            armedAtMs = null
            true
        } else {
            armedAtMs = nowMs
            false
        }
    }

    fun isArmed(nowMs: Long): Boolean = armedAtMs?.let { nowMs - it <= windowMs } ?: false

    fun reset() {
        armedAtMs = null
    }
}
