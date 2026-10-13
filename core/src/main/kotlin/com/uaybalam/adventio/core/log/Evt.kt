package com.uaybalam.adventio.core.log

/** An acceptance event produced by pure code; the app logs it through CyLog. */
data class Evt(val name: String, val fields: List<Pair<String, Any?>> = emptyList()) {
    constructor(name: String, vararg fields: Pair<String, Any?>) : this(name, fields.toList())

    fun format(): String = EvtFormat.format(name, *fields.toTypedArray())
}
