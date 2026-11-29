package com.uaybalam.adventio.config

/**
 * Positional sound (2026-11-18; SoundConfigCore has the names and files): the creature and the props sound from where
 * they are through PICO's object audio (`ObjectAudioComponent`: mono, louder near, quieter far, with the room's reverb
 * while passthrough is on). Narration and music stay on Android's MediaPlayer (NarrationConfig, MusicConfig).
 */
object SoundConfig {
    /** Each sound's volume (the headset's media volume on top); a sound not listed plays at DEFAULT_VOLUME. */
    const val DEFAULT_VOLUME = 0.8f
    val VOLUMES =
        mapOf(
            "rukul_wings" to 0.7f,
            "rukul_roar" to 1f,
            "rukul_fire" to 1f,
            "rukul_thud" to 1f,
            "ballista_click" to 0.5f,
            "ballista_lock" to 0.8f,
            "ballista_load" to 0.7f,
            "ballista_twang" to 1f,
            "bolt_head" to 1f,
            "bolt_chest" to 0.9f,
            "fireball_flight" to 0.8f,
            "fireball_burst" to 1f,
            "gate_tick" to 0.5f,
            "gate_click" to 0.7f,
            "gate_clunk" to 1f,
            "gate_latch" to 0.8f,
            "gate_buzz" to 0.7f,
            "gate_thud" to 1f,
            "gate_chime" to 0.8f,
            "gate_drums" to 1f,
            "breach_ram" to 1f,
            "breach_crack" to 0.8f,
            "breach_creak" to 0.6f,
            "breach_clink" to 0.45f,
            "breach_knock" to 0.7f,
            "breach_chop" to 0.7f,
            "breach_burst" to 1f,
            "stopword_pick" to 0.5f,
            "stopword_wrong" to 0.9f,
            "stopword_scan" to 0.7f,
            "stopword_silence" to 0.9f,
            "stopword_cable" to 0.7f,
            "stopword_lunge" to 1f,
            "stopword_glass" to 1f,
            "stopword_slam" to 1f,
            "swing_bell" to 0.5f,
            "fireflies" to 0.35f,
            "a9_hum" to 0.45f,
            "a9_power_down" to 0.8f,
        )

    /** While the narration speaks, every sound plays at this share of its volume (the music dips the same way). */
    const val DUCKED_SHARE = 0.4f

    /** The room's reverb on each sound (PICO applies it only with passthrough on), and an all-round source. */
    const val REVERB = 0.6f
    const val DIRECTIVITY_PATTERN = 0f
    const val DIRECTIVITY_SHARPNESS = 1f

    /** PICO gives an app 40 object and ambient controllers; the room keeps some spare. */
    const val MAX_CONTROLLERS = 32

    /** A loop that stops fades out over this long first. */
    const val STOP_FADE_MS = 300L

    /** A flying creature's voice follows him this often. */
    const val FOLLOW_MS = 50L

    /** The fall's landing is watched for this often (the fall clip's time against its impact). */
    const val IMPACT_POLL_MS = 30L
}
