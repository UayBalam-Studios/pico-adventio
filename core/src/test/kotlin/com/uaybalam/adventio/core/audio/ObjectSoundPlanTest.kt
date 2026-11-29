package com.uaybalam.adventio.core.audio

import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropSwing
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.SwingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Positional sound (2026-11-18): what each prop and the creature play, and when. */
class ObjectSoundPlanTest {
    private fun asset(
        swing: PropSwing? = null,
        effect: String? = null,
        display: String? = null,
    ) = PropAsset(id = "a", file = "a.glb", heightDp = 100f, halfWidthFrac = 0.5f, swing = swing, effect = effect, display = display)

    @Test
    fun aProp_soundsOnlyWhatMovesOnIt() {
        val bell = ObjectSoundPlan.of(asset(swing = PropSwing("part", 20f, 3f)))
        assertEquals(SoundConfigCore.SWING_BELL, bell.swing)
        assertNull(bell.effect)
        assertNull(bell.display)
        val tree = ObjectSoundPlan.of(asset(effect = "fireflies"))
        assertEquals("fireflies", tree.effect)
        val tower = ObjectSoundPlan.of(asset(display = "a9_display"))
        assertEquals("a9_hum", tower.display)
        assertEquals("a9_power_down", tower.displayOff)
        assertFalse(ObjectSoundPlan.of(asset()).any)
        // An effect or display without a sound of its own stays silent.
        assertNull(ObjectSoundPlan.of(asset(effect = "sparkles")).effect)
    }

    @Test
    fun theBell_ringsWhileItsSwingMoves_notUnderReduceMotion() {
        assertTrue(ObjectSoundPlan.bell(SwingState(wanted = true)))
        assertFalse(ObjectSoundPlan.bell(SwingState(wanted = false)))
        assertFalse(ObjectSoundPlan.bell(SwingState(wanted = true, reduceMotion = true)))
        // A pause holds the bell rather than stopping it (the emitter's pause), so it stays wanted.
        assertTrue(ObjectSoundPlan.bell(SwingState(wanted = true, paused = true)))
    }

    @Test
    fun anEffect_soundsWhileItsParticlesEmit() {
        assertTrue(ObjectSoundPlan.effect(SwingState()))
        assertFalse(ObjectSoundPlan.effect(SwingState(paused = true)))
        assertFalse(ObjectSoundPlan.effect(SwingState(reduceMotion = true)))
    }

    @Test
    fun aDisplay_humsWhileOn_andSoundsItsShutdownOnce() {
        val on = DisplayState(on = true)
        val off = DisplayState(on = false)
        assertTrue(ObjectSoundPlan.hum(on))
        assertFalse(ObjectSoundPlan.hum(off))
        assertTrue(ObjectSoundPlan.shutdown(on, off))
        assertFalse(ObjectSoundPlan.shutdown(off, off))
        assertFalse(ObjectSoundPlan.shutdown(off, on))
        assertFalse(ObjectSoundPlan.shutdown(on, on.copy(paused = true)))
    }

    @Test
    fun theCreaturesWings_soundThroughItsFlyingClips() {
        listOf("roam", "glide", "hover", "breath").forEach { assertTrue(it, ObjectSoundPlan.wings(it)) }
        listOf("fall", "down", null).forEach { assertFalse("$it", ObjectSoundPlan.wings(it)) }
    }

    @Test
    fun soundNames_andTheirFiles() {
        assertEquals("rukul_wings", SoundConfigCore.creatureSound("rukul", SoundConfigCore.WINGS))
        val names = SoundConfigCore.names(listOf("rukul"))
        assertEquals(
            setOf("rukul_wings", "rukul_roar", "rukul_fire", "rukul_thud", "swing_bell", "fireflies", "a9_hum", "a9_power_down") +
                // The ballista mini-game's (2026-11-23).
                setOf("ballista_click", "ballista_lock", "ballista_load", "ballista_twang", "bolt_head", "bolt_chest", "fireball_flight", "fireball_burst") +
                // Gatehouse Lockdown's (2026-11-25).
                setOf("gate_tick", "gate_click", "gate_clunk", "gate_latch", "gate_buzz", "gate_thud", "gate_chime", "gate_drums") +
                // Hold the Gate's (2026-11-27).
                setOf("breach_ram", "breach_crack", "breach_creak", "breach_clink", "breach_knock", "breach_chop", "breach_burst") +
                // The Last Word's (2026-11-29).
                setOf("stopword_pick", "stopword_wrong", "stopword_scan", "stopword_silence", "stopword_cable", "stopword_lunge", "stopword_glass", "stopword_slam"),
            names,
        )
        assertEquals("swing_bell.mp3", SoundConfigCore.fileFor("swing_bell", setOf("swing_bell.mp3", "PH_swing_bell.wav")))
        assertEquals("swing_bell.ogg", SoundConfigCore.fileFor("swing_bell", setOf("swing_bell.ogg", "swing_bell.wav")))
        assertEquals("PH_swing_bell.wav", SoundConfigCore.fileFor("swing_bell", setOf("PH_swing_bell.wav")))
        assertNull(SoundConfigCore.fileFor("swing_bell", setOf("PH_swing_bell.mp3", "Swing_Bell.mp3")))
    }
}
