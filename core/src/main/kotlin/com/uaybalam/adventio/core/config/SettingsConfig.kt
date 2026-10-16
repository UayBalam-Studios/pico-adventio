package com.uaybalam.adventio.core.config

/** Settings choices (FR-23, UI-07). */
object SettingsConfig {
    /** UI-15 Text size: 100%, 125% and 150% of the body text. */
    val TEXT_SCALES = listOf(1f, 1.25f, 1.5f)
    const val DEFAULT_TEXT_SCALE = 1f

    /** How close a stored text scale must be to one of [TEXT_SCALES] to count as it. */
    const val TEXT_SCALE_TOLERANCE = 0.001f
}
