package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * DBG `gate_tune` (phase 3, 2026-11-25): the gate's figures changed without a rebuild. Every knob defaults to
 * GateConfigCore's and has a range; an argument sets its knobs all or nothing; and a game, the staging and the tray play
 * with what was tuned.
 */
class GateTuningTest {
    private val default = GateTuning.DEFAULT

    private fun applied(
        arg: String,
        from: GateTuning = default,
    ): GateTune.Applied {
        val tune = GateTunings.parse(from, arg)
        assertTrue("expected $arg to apply, got $tune", tune is GateTune.Applied)
        return tune as GateTune.Applied
    }

    @Test
    fun everyKnob_hasARange_holdingItsDefault() {
        assertEquals(GateConfigCore.TUNE_RANGES.keys, GateTunings.knobs.map { it.key }.toSet())
        assertEquals(GateTunings.knobs.size, GateTunings.knobs.map { it.key }.toSet().size)
        for (knob in GateTunings.knobs) assertTrue("${knob.key}'s default ${knob.get(default)} is outside ${knob.range}", knob.get(default) in knob.range)
        assertEquals(GateRules.DEFAULT, default.rules)
        assertEquals(GateTunings.NONE, GateTunings.describe(default, onlyTuned = true))
    }

    @Test
    fun anArgument_setsItsKnobs() {
        val tune = applied("time=60, Wind_Speed=0.8")
        assertEquals(60f, tune.tuning.timeS, 0f)
        assertEquals(0.8f, tune.tuning.windTurnsPerS, 0f)
        assertEquals(listOf("time", "wind_speed"), tune.changed)
        assertEquals("time=60,wind_speed=0.8", GateTunings.describe(tune.tuning, onlyTuned = true))
        // A knob set to the value it has isn't a change; negative values go through.
        assertEquals(emptyList<String>(), applied("time=60", from = tune.tuning).changed)
        assertEquals(-2.5f, applied("windlass_x=-2.5").tuning.windlassXM, 0f)
    }

    @Test
    fun oneBadPair_changesNothing() {
        assertEquals(GateTune.Refused(GateTunings.REASON_UNKNOWN, "bogus"), GateTunings.parse(default, "time=60,bogus=1"))
        assertEquals(GateTune.Refused(GateTunings.REASON_VALUE, "time"), GateTunings.parse(default, "time=abc"))
        assertEquals(GateTune.Refused(GateTunings.REASON_VALUE, "time"), GateTunings.parse(default, "time="))
        assertEquals(GateTune.Refused(GateTunings.REASON_VALUE, "penalty"), GateTunings.parse(default, "penalty"))
        assertEquals(GateTune.Refused(GateTunings.REASON_VALUE, "time"), GateTunings.parse(default, "time=NaN"))
        assertEquals(GateTune.Refused(GateTunings.REASON_RANGE, "time"), GateTunings.parse(default, "time=5"))
        assertEquals(GateTune.Refused(GateTunings.REASON_RANGE, "ahead"), GateTunings.parse(default, "ahead=1.5"))
        // The drums can't start nearer than they end.
        assertEquals(GateTune.Refused(GateTunings.REASON_DRUMS, "drums_near"), GateTunings.parse(default, "drums_near=20"))
        assertEquals(30f to 20f, applied("drums_far=30,drums_near=20").tuning.let { it.drumsFarM to it.drumsNearM })
    }

    @Test
    fun reset_bringsBackTheConfig_andShowChangesNothing() {
        val tuned = applied("time=60,hud_y=1.4").tuning
        val reset = applied(GateTunings.RESET, from = tuned)
        assertEquals(default, reset.tuning)
        assertEquals(listOf("time", "hud_y"), reset.changed)
        for (arg in listOf(GateTunings.SHOW, GateTunings.NONE, "")) assertEquals(GateTune.Applied(tuned, emptyList()), GateTunings.parse(tuned, arg))
        assertTrue(GateTunings.describe(default).startsWith("time=90,penalty=5,hurry=15,wind_turns=2,"))
    }

    @Test
    fun aTunedGame_playsByItsRules() {
        val rules = applied("time=30,penalty=12,wind_turns=1,wind_speed=1").tuning.rules
        val run = GateDriver(rules = rules)
        assertEquals(30f, run.state.leftS, 0f)
        run.input(GateInput.Hold(GatePart.WINDLASS, true)).run(0.9f)
        assertTrue(run.state.progress in 0.85f..0.95f)
        run.run(0.15f)
        assertEquals(GateMotion.SHUT, run.state.motion?.motion)
        assertEquals(GateConfigCore.TICKS_PER_TURN, run.named<GateEvent.Tick>().size)
        // The drum turned once, as many times as the windlass takes.
        assertEquals(GateConfigCore.DRUM_SIGN * 360f, GatePoses.of(run.state, GateSetup(Vec3(0f, 1.6f, 2.8f))).drumDeg, 1e-3f)
        val keyed = run.run(GateConfigCore.SHUT_S).slideBolt().openTray(GatePart.PAD_UPPER)
        val before = keyed.state.leftS
        keyed.input(GateInput.PickKey(KeySymbol.entries.first { it != GateKeys.of(GatePart.PAD_UPPER) }))
        assertEquals(before - 12f, keyed.state.leftS, 1e-4f)
    }

    @Test
    fun theStagingAndTheTray_standWhereTuned() {
        val tuning = applied("ahead=3.5,tray_out=0.8,windlass_x=-2.4,windlass_z=1.6").tuning
        val window = RoomPlanner.fallbackPose("test")
        val head = Vec3(0f, 1.6f, 0f)
        val at = GateStaging.place(window, head, tuning.aheadM)
        assertEquals(Vec3(0f, 0f, -3.5f), at.origin)
        assertEquals(3.5f, at.eye.z, 0f)
        assertEquals(Vec3(-2.4f, 0f, 1.6f), tuning.windlass)
        val keyhole = GateRig.DEFAULT.upperKeyhole
        val keyHeight = GateRig.DEFAULT.keyHeightM
        val center = GateStaging.trayCenter(at.eye, keyhole, keyHeight, tuning.trayOutM)
        val fromLock = Vec3(center.x - keyhole.x, center.y + keyHeight / 2f - keyhole.y, center.z - keyhole.z)
        assertEquals(0.8f, sqrt(fromLock.x * fromLock.x + fromLock.y * fromLock.y + fromLock.z * fromLock.z), 1e-4f)
        // The poses lay the tray where the setup says.
        val slot = GateStaging.traySlot(at.eye, keyhole, 0, keyHeight, tuning.trayOutM)
        assertEquals(center.z, slot.z, 1e-5f)
        // Tuned out past where the eyes are, the tray stops TRAY_NEAREST_EYES_M short of them.
        val far = applied("ahead=2.1,tray_out=2.5").tuning
        val near = GateStaging.place(window, head, far.aheadM)
        val c = GateStaging.trayCenter(near.eye, keyhole, keyHeight, far.trayOutM)
        val fromEyes = Vec3(c.x - near.eye.x, c.y + keyHeight / 2f - near.eye.y, c.z - near.eye.z)
        assertEquals(GateConfigCore.TRAY_NEAREST_EYES_M, sqrt(fromEyes.x * fromEyes.x + fromEyes.y * fromEyes.y + fromEyes.z * fromEyes.z), 1e-4f)
    }

    @Test
    fun theDrums_comeInFromWhereTuned() {
        val tuning = applied("drums_far=20,drums_near=5").tuning
        assertEquals(-20f, GateStaging.drums(0f, tuning.drumsFarM, tuning.drumsNearM).z, 1e-5f)
        assertEquals(-5f, GateStaging.drums(1f, tuning.drumsFarM, tuning.drumsNearM).z, 1e-5f)
        assertEquals(-GateConfigCore.DRUMS_FAR_M, GateStaging.drums(0f).z, 1e-5f)
    }
}
