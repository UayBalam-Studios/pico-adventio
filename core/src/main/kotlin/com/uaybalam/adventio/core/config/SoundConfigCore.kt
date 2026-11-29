package com.uaybalam.adventio.core.config

/**
 * Positional sound (2026-11-18): the story's creature and props sound from where they are, through PICO's object audio.
 * Each sound is a file `assets/sfx/<name>.<mp3|ogg|wav>`; until the final one arrives, `sfx/PH_<name>.wav`
 * (tools/gen_placeholder_sfx.py) stands in. Sounds are keyed to what already moves, so content needs no new fields: a
 * creature's `<model>_<kind>`, a swinging part's bell, an effect's or a display's own sound.
 */
object SoundConfigCore {
    const val FOLDER = "sfx"
    const val PLACEHOLDER_PREFIX = "PH_"
    const val PLACEHOLDER_EXTENSION = ".wav"

    /** A final sound's extensions, in the order the app looks for them. */
    val EXTENSIONS = listOf(".mp3", ".ogg", ".wav")

    /** A creature's sounds are `<model>_<kind>`: its wings while it flies, its roar, its fire, its landing. */
    const val WINGS = "wings"
    const val ROAR = "roar"
    const val FIRE = "fire"
    const val THUD = "thud"
    val CREATURE_KINDS = listOf(WINGS, ROAR, FIRE, THUD)

    /** The clips a creature flies in (the fire breath too: he hovers while he breathes), so its wings sound through them. */
    val FLYING_CLIPS = setOf("roam", "glide", "hover", "breath")

    /** Every swinging part rings this while it swings. */
    const val SWING_BELL = "swing_bell"

    /** An effect's sound, by the effect's name, while it emits. */
    val EFFECT_SOUNDS = mapOf("fireflies" to "fireflies")

    /** A display's hum while it's on, and the sound of its shutdown, by the display's name. */
    val DISPLAY_SOUNDS = mapOf("a9_display" to "a9_hum")
    val DISPLAY_OFF_SOUNDS = mapOf("a9_display" to "a9_power_down")

    /**
     * The ballista mini-game's sounds (2026-11-23): the windlass's ratchet click and its lock when cocked, a bolt laid in
     * the groove, the string's release, a bolt striking his head or glancing off his chest, and his fireball flying (a
     * loop) and bursting.
     */
    const val BALLISTA_CLICK = "ballista_click"
    const val BALLISTA_LOCK = "ballista_lock"
    const val BALLISTA_LOAD = "ballista_load"
    const val BALLISTA_TWANG = "ballista_twang"
    const val BOLT_HEAD = "bolt_head"
    const val BOLT_CHEST = "bolt_chest"
    const val FIREBALL_FLIGHT = "fireball_flight"
    const val FIREBALL_BURST = "fireball_burst"
    val MINIGAME_SOUNDS = listOf(BALLISTA_CLICK, BALLISTA_LOCK, BALLISTA_LOAD, BALLISTA_TWANG, BOLT_HEAD, BOLT_CHEST, FIREBALL_FLIGHT, FIREBALL_BURST)

    /**
     * Gatehouse Lockdown's sounds (2026-11-25): the windlass's and the crank's ratchet, a small iron click (a bolt or a
     * key starting), iron home (the drawbar, a bolt, a hasp), a padlock latching, a wrong key, the leaves banging shut (or
     * bursting open), the gate barred, and the goblins' war drums (a loop that comes closer as the time runs out).
     */
    const val GATE_TICK = "gate_tick"
    const val GATE_CLICK = "gate_click"
    const val GATE_CLUNK = "gate_clunk"
    const val GATE_LATCH = "gate_latch"
    const val GATE_BUZZ = "gate_buzz"
    const val GATE_THUD = "gate_thud"
    const val GATE_CHIME = "gate_chime"
    const val GATE_DRUMS = "gate_drums"
    val GATE_SOUNDS = listOf(GATE_TICK, GATE_CLICK, GATE_CLUNK, GATE_LATCH, GATE_BUZZ, GATE_THUD, GATE_CHIME, GATE_DRUMS)

    /**
     * Hold the Gate's own sounds (2026-11-27): the ram's blow behind the gate, planks cracking, a hinge creaking loose,
     * the hammer's clink, a board knocked onto the planks, an axe chopping, and the gate bursting. It also plays the
     * gate's clunk (a bolt knocked out or back), tick (the last seconds) and chime (the gate held).
     */
    const val BREACH_RAM = "breach_ram"
    const val BREACH_CRACK = "breach_crack"
    const val BREACH_CREAK = "breach_creak"
    const val BREACH_CLINK = "breach_clink"
    const val BREACH_KNOCK = "breach_knock"
    const val BREACH_CHOP = "breach_chop"
    const val BREACH_BURST = "breach_burst"
    val BREACH_SOUNDS = listOf(BREACH_RAM, BREACH_CRACK, BREACH_CREAK, BREACH_CLINK, BREACH_KNOCK, BREACH_CHOP, BREACH_BURST)

    /**
     * The Last Word's own sounds (2026-11-29): a word chosen on Nine's screen, a wrong one, the scanner's scratches, the
     * stop word cutting the current, a cable rearing up, the cables lunging, the pane breaking and the lever slammed home.
     * The console hums with the tower's hum, the slam powers it down with the tower's sound, and Nine's patience ticks with
     * the gate's.
     */
    const val STOPWORD_PICK = "stopword_pick"
    const val STOPWORD_WRONG = "stopword_wrong"
    const val STOPWORD_SCAN = "stopword_scan"
    const val STOPWORD_SILENCE = "stopword_silence"
    const val STOPWORD_CABLE = "stopword_cable"
    const val STOPWORD_LUNGE = "stopword_lunge"
    const val STOPWORD_GLASS = "stopword_glass"
    const val STOPWORD_SLAM = "stopword_slam"
    const val STOPWORD_HUM = "a9_hum"
    const val STOPWORD_POWER_DOWN = "a9_power_down"
    val STOPWORD_SOUNDS =
        listOf(STOPWORD_PICK, STOPWORD_WRONG, STOPWORD_SCAN, STOPWORD_SILENCE, STOPWORD_CABLE, STOPWORD_LUNGE, STOPWORD_GLASS, STOPWORD_SLAM)

    fun creatureSound(
        model: String,
        kind: String,
    ): String = "${model}_$kind"

    /** Every sound the app plays for [creatureModels], the props and the mini-games. */
    fun names(creatureModels: Collection<String>): Set<String> =
        creatureModels.flatMap { model -> CREATURE_KINDS.map { creatureSound(model, it) } }.toSet() +
            SWING_BELL + EFFECT_SOUNDS.values + DISPLAY_SOUNDS.values + DISPLAY_OFF_SOUNDS.values + MINIGAME_SOUNDS + GATE_SOUNDS + BREACH_SOUNDS +
            STOPWORD_SOUNDS

    /** A sound's file among [files] (the folder's names): the final one first, then its placeholder; null for none. */
    fun fileFor(
        name: String,
        files: Set<String>,
    ): String? = EXTENSIONS.map { name + it }.firstOrNull { it in files } ?: (PLACEHOLDER_PREFIX + name + PLACEHOLDER_EXTENSION).takeIf { it in files }
}
