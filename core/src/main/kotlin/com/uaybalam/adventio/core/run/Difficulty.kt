package com.uaybalam.adventio.core.run

enum class Difficulty {
    EASY,
    NORMAL,
    HARD,
    ;

    companion object {
        fun parse(value: String): Difficulty? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}
