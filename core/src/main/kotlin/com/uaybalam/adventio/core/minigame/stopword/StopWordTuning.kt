package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Difficulty
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The Last Word's figures a headset session tunes without a rebuild (phase 4), through DBG `stopword_tune`, as GateTuning
 * does for the gate: the game's rules, where the console, the lever and the scanner stand, the scanner's and the
 * words' sizes, and how much the gesture targets grow. A null rule keeps the story's difficulty's. Nothing is saved; a change applies from the next
 * game, and a game plays with the tuning it started with.
 */
data class StopWordTuning(
    val timeS: Float? = null,
    val tries: Int? = null,
    val scans: Int? = null,
    val scanStrikes: Int? = null,
    val confirmS: Float? = null,
    val leverDegPerS: Float = StopWordConfigCore.LEVER_DEG_PER_S,
    val aheadM: Float = StopWordConfigCore.AHEAD_M,
    val leverXM: Float = StopWordConfigCore.LEVER_X_M,
    val leverZM: Float = StopWordConfigCore.LEVER_Z_M,
    val leverYawDeg: Float = StopWordConfigCore.LEVER_YAW_DEG,
    val hudXM: Float = StopWordConfigCore.HUD_X_M,
    val hudYM: Float = StopWordConfigCore.HUD_Y_M,
    val hudZM: Float = StopWordConfigCore.HUD_Z_M,
    val hudScale: Float = StopWordConfigCore.HUD_SCALE,
    val wordsScale: Float = StopWordConfigCore.WORDS_PANEL_SCALE,
    val targetGrow: Float = StopWordConfigCore.TARGET_GROW,
    val targetMinM: Float = StopWordConfigCore.TARGET_MIN_M,
) {
    /** The rules the game plays by at [difficulty]. */
    fun rules(difficulty: Difficulty): StopWordRules {
        val base = StopWordRules.of(difficulty)
        return base.copy(
            timeS = timeS ?: base.timeS,
            tries = tries ?: base.tries,
            scans = scans ?: base.scans,
            scanStrikes = scanStrikes ?: base.scanStrikes,
            confirmS = confirmS ?: base.confirmS,
            leverDegPerS = leverDegPerS,
        )
    }

    /** The lever's floor point in the console frame. */
    val lever: Vec3 get() = StopWordStaging.lever(leverXM, leverZM)

    /** The scanner's spot in the console frame. */
    val hud: Vec3 get() = Vec3(hudXM, hudYM, hudZM)

    companion object {
        val DEFAULT = StopWordTuning()
    }
}

/**
 * One knob of DBG `stopword_tune`: its [key], and how it reads and sets a [StopWordTuning]. A rule's knob reads null until
 * it's tuned. Its range is StopWordConfigCore.TUNE_RANGES'.
 */
class StopWordKnob(
    val key: String,
    val get: (StopWordTuning) -> Float?,
    val set: (StopWordTuning, Float) -> StopWordTuning,
) {
    val range: ClosedFloatingPointRange<Float> get() = requireNotNull(StopWordConfigCore.TUNE_RANGES[key]) { "no range for stopword_tune's $key" }
}

/** What DBG `stopword_tune <arg>` makes of its argument. */
sealed interface StopWordTune {
    /** The tuning to play with from the next game; [changed] are the knobs whose value it changed (none for `show`). */
    data class Applied(val tuning: StopWordTuning, val changed: List<String>) : StopWordTune

    /** Nothing changed, because of [reason] about the knob [key]. */
    data class Refused(val reason: String, val key: String?) : StopWordTune
}

object StopWordTunings {
    const val RESET = "reset"
    const val SHOW = "show"
    const val NONE = "-"

    /** What `show` lists for a rule left to the story's difficulty. */
    const val STORY = "story"

    const val REASON_UNKNOWN = "unknown_key"
    const val REASON_VALUE = "bad_value"
    const val REASON_RANGE = "out_of_range"

    private const val PAIR_SEPARATOR = ","
    private const val KEY_SEPARATOR = "="

    /** Every knob, in the order the logs list them. */
    val knobs: List<StopWordKnob> =
        listOf(
            StopWordKnob("time", { it.timeS }) { t, v -> t.copy(timeS = v) },
            StopWordKnob("tries", { it.tries?.toFloat() }) { t, v -> t.copy(tries = v.roundToInt()) },
            StopWordKnob("scans", { it.scans?.toFloat() }) { t, v -> t.copy(scans = v.roundToInt()) },
            StopWordKnob("scan_strikes", { it.scanStrikes?.toFloat() }) { t, v -> t.copy(scanStrikes = v.roundToInt()) },
            StopWordKnob("confirm", { it.confirmS }) { t, v -> t.copy(confirmS = v) },
            StopWordKnob("lever_speed", { it.leverDegPerS }) { t, v -> t.copy(leverDegPerS = v) },
            StopWordKnob("ahead", { it.aheadM }) { t, v -> t.copy(aheadM = v) },
            StopWordKnob("lever_x", { it.leverXM }) { t, v -> t.copy(leverXM = v) },
            StopWordKnob("lever_z", { it.leverZM }) { t, v -> t.copy(leverZM = v) },
            StopWordKnob("lever_yaw", { it.leverYawDeg }) { t, v -> t.copy(leverYawDeg = v) },
            StopWordKnob("hud_x", { it.hudXM }) { t, v -> t.copy(hudXM = v) },
            StopWordKnob("hud_y", { it.hudYM }) { t, v -> t.copy(hudYM = v) },
            StopWordKnob("hud_z", { it.hudZM }) { t, v -> t.copy(hudZM = v) },
            StopWordKnob("hud_scale", { it.hudScale }) { t, v -> t.copy(hudScale = v) },
            StopWordKnob("words_scale", { it.wordsScale }) { t, v -> t.copy(wordsScale = v) },
            StopWordKnob("target_grow", { it.targetGrow }) { t, v -> t.copy(targetGrow = v) },
            StopWordKnob("target_min", { it.targetMinM }) { t, v -> t.copy(targetMinM = v) },
        )

    private val byKey = knobs.associateBy { it.key }

    /**
     * DBG `stopword_tune`'s argument against [current]: `key=value[,key=value…]` sets those knobs, all or nothing (one bad
     * pair changes none); `reset` brings back StopWordConfigCore's and the story's; `show`, `-` or nothing changes nothing.
     */
    fun parse(
        current: StopWordTuning,
        arg: String,
    ): StopWordTune {
        val text = arg.trim().lowercase(Locale.US)
        if (text == RESET) return StopWordTune.Applied(StopWordTuning.DEFAULT, changed(current, StopWordTuning.DEFAULT))
        if (text.isEmpty() || text == SHOW || text == NONE) return StopWordTune.Applied(current, emptyList())
        var next = current
        for (pair in text.split(PAIR_SEPARATOR)) {
            val parts = pair.split(KEY_SEPARATOR, limit = 2)
            val key = parts[0].trim()
            val knob = byKey[key] ?: return StopWordTune.Refused(REASON_UNKNOWN, key)
            val value = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return StopWordTune.Refused(REASON_VALUE, key)
            if (value !in knob.range) return StopWordTune.Refused(REASON_RANGE, key)
            next = knob.set(next, value)
        }
        return StopWordTune.Applied(next, changed(current, next))
    }

    /** `key=value` for every knob, or with [onlyTuned] for those off the config's ("-" when there are none). */
    fun describe(
        tuning: StopWordTuning,
        onlyTuned: Boolean = false,
    ): String {
        val shown = if (onlyTuned) knobs.filter { it.get(tuning) != it.get(StopWordTuning.DEFAULT) } else knobs
        return if (shown.isEmpty()) NONE else shown.joinToString(PAIR_SEPARATOR) { "${it.key}=${it.get(tuning)?.let(::number) ?: STORY}" }
    }

    /** The knobs whose value differs between [a] and [b]. */
    fun changed(
        a: StopWordTuning,
        b: StopWordTuning,
    ): List<String> = knobs.filter { it.get(a) != it.get(b) }.map { it.key }

    private fun number(value: Float): String = String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
}
