package com.uaybalam.adventio.core.log

import java.util.Locale

/**
 * Formats acceptance events as `EVT <name> key=value ...` (TECH-02): floats and doubles
 * with 2 decimals (Locale.US), null as `-`, strings containing whitespace in quotes.
 */
object EvtFormat {
    fun format(name: String, vararg kv: Pair<String, Any?>): String = buildString {
        append("EVT ").append(name)
        for ((key, value) in kv) {
            append(' ').append(key).append('=').append(render(value))
        }
    }

    private fun render(value: Any?): String = when (value) {
        null -> "-"
        is Float, is Double -> String.format(Locale.US, "%.2f", value)
        is String -> if (value.any(Char::isWhitespace)) "\"$value\"" else value
        else -> value.toString()
    }
}
