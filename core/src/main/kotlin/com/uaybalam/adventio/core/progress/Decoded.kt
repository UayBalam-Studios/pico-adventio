package com.uaybalam.adventio.core.progress

/** A saved file read back (DATA-03, DATA-04): its value, or why it can't be used. */
sealed interface Decoded<out T> {
    data class Ok<T>(val value: T) : Decoded<T>

    data class Corrupt(val reason: String) : Decoded<Nothing>
}
