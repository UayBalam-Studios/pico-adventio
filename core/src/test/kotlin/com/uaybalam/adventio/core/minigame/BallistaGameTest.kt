package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.props.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.hypot

/** The ballista game's rules (2026-11-23): winding, firing, hits, his fireballs, and the same game for the same run. */
class BallistaGameTest {
    private val setup = BallistaSetup(eye = Vec3(0f, 1.645f, BallistaConfigCore.AHEAD_M))
    private var state = BallistaGame.start(seed = 4242L, scene = 2)
    private val events = mutableListOf<BallistaEvent>()

    private fun step(
        vararg inputs: BallistaInput,
        dt: Float = FRAME_S,
    ): List<BallistaEvent> =
        BallistaGame.step(state, inputs.toList(), dt, setup).let {
            state = it.state
            events += it.events
            it.events
        }

    /** Steps frame by frame until [done] or [seconds] pass. */
    private fun runUntil(
        seconds: Float,
        done: () -> Boolean,
    ) {
        var left = seconds
        while (left > 0f && !done()) {
            step()
            left -= FRAME_S
        }
    }

    private inline fun <reified T : BallistaEvent> all(): List<T> = events.filterIsInstance<T>()

    /** Loads, cocks, aims at his [part] where he is, and fires; then lets the bolt fly. */
    private fun shootAt(part: HitPart) {
        step(BallistaInput.Rack, BallistaInput.Crank(BallistaConfigCore.TURNS_TO_COCK))
        val aim = assertNotNull(BallistaGame.aimAt(state, setup, part))
        step(BallistaInput.SetAim(aim), BallistaInput.Trigger, dt = 0f)
        runUntil(1.5f) { state.bolts.isEmpty() }
    }

    private fun <T> assertNotNull(value: T?): T {
        assertNotNull("expected a value", value as Any?)
        return value!!
    }

    @Test
    fun twoTurns_are24Clicks_andCockIt() {
        step(BallistaInput.Rack, BallistaInput.Hold(true))
        runUntil(3f) { state.crank.cocked }
        assertTrue(state.crank.cocked)
        assertEquals((1..24).toList(), all<BallistaEvent.Click>().map { it.clicks })
        assertEquals(1, all<BallistaEvent.Cocked>().size)
        // About 1.8 s of holding at 1.1 turns a second.
        assertEquals(BallistaConfigCore.TURNS_TO_COCK / BallistaConfigCore.WIND_TURNS_PER_S, state.timeS, 2 * FRAME_S)
        assertEquals(1f, state.crank.draw, 1e-6f)
    }

    @Test
    fun letGo_theWindlassKeepsItsTurns_andOnlyTurnsForward() {
        step(BallistaInput.Hold(true))
        runUntil(0.5f) { false }
        step(BallistaInput.Hold(false))
        val turns = state.crank.turns
        runUntil(0.5f) { false }
        assertEquals(turns, state.crank.turns, 1e-6f)
        step(BallistaInput.Crank(-1f))
        assertEquals(turns, state.crank.turns, 1e-6f)
        step(BallistaInput.Crank(5f))
        assertTrue(state.crank.cocked)
        assertEquals(BallistaConfigCore.TURNS_TO_COCK, state.crank.turns, 1e-6f)
        assertEquals(BallistaEvent.Rejected("crank", "cocked"), step(BallistaInput.Crank(1f)).single())
    }

    @Test
    fun itWontFire_untilLoadedAndCocked() {
        assertEquals(BallistaEvent.Rejected("trigger", "not_loaded"), step(BallistaInput.Trigger).single())
        step(BallistaInput.Rack)
        assertEquals(BallistaEvent.Rejected("rack", "loaded"), step(BallistaInput.Rack).single())
        assertEquals(BallistaEvent.Rejected("trigger", "not_cocked"), step(BallistaInput.Trigger).single())
        assertEquals(BallistaStep.WIND, state.step)
        step(BallistaInput.Crank(2f))
        assertEquals(BallistaStep.AIM, state.step)
        assertTrue(step(BallistaInput.Trigger, dt = 0f).single() is BallistaEvent.Fired)
        assertFalse(state.loaded)
        assertEquals(0f, state.crank.turns)
        assertEquals(BallistaStep.LOAD, state.step)
        assertEquals(1, state.shots)
    }

    @Test
    fun threeHeadHits_fellHim() {
        step(BallistaInput.RukulHold(true))
        repeat(BallistaConfigCore.HEAD_HITS_TO_WIN) { shootAt(HitPart.HEAD) }
        assertEquals(listOf(1, 2, 3), all<BallistaEvent.Hit>().filter { it.part == HitPart.HEAD }.map { it.hits })
        assertEquals(MinigameResult.WIN, state.result)
        assertEquals(BallistaEvent.Over(MinigameResult.WIN), events.last())
        assertEquals(RukulMove.FELLED, state.rukul.move)
        assertEquals(RukulClips.FALL, BallistaGame.rukul(state, setup).clip)
        // A finished game doesn't change.
        val done = state
        step(BallistaInput.Rack)
        assertEquals(done, state)
    }

    @Test
    fun hisLastFireball_endsIt_andEveryOneArrives() {
        val lives = BallistaConfigCore.BURNS_TO_LOSE
        assertEquals("five lives (the human's call)", 5, lives)
        runUntil(lives * (BallistaConfigCore.ATTACK_MAX_S + BallistaConfigCore.BREATH_CLIP_S) + 5f) { state.result != null }
        assertEquals(MinigameResult.LOSE, state.result)
        assertEquals(lives, all<BallistaEvent.FireballOut>().size)
        assertEquals((1..lives).toList(), all<BallistaEvent.Burst>().map { it.burns })
        assertEquals(BallistaEvent.Over(MinigameResult.LOSE), events.last())
        // Each one left at the breath's full fire, and burst FIREBALL_FLIGHT_S later.
        assertEquals(lives, all<BallistaEvent.Attack>().size)
    }

    @Test
    fun aChestHit_glancesOff_andBringsHisNextAttackForward() {
        step(BallistaInput.RukulHold(true))
        val before = state.rukul.attackAtS
        step(BallistaInput.Rack, BallistaInput.Crank(2f))
        val aim = assertNotNull(BallistaGame.aimAt(state, setup, HitPart.CHEST))
        step(BallistaInput.SetAim(aim), BallistaInput.Trigger, dt = 0f)
        runUntil(1.5f) { all<BallistaEvent.Hit>().isNotEmpty() }
        val hit = all<BallistaEvent.Hit>().single()
        assertEquals(HitPart.CHEST, hit.part)
        assertEquals(0, state.hits)
        assertEquals(1, state.chestHits)
        assertTrue("the glance flies on, spent", state.bolts.single().spent)
        assertTrue(state.rukul.attackAtS <= state.timeS + BallistaConfigCore.CHEST_HIT_ATTACK_S + 1e-4f)
        assertTrue(state.rukul.attackAtS < before)
        runUntil(3f) { state.bolts.isEmpty() }
        assertTrue("a spent bolt isn't a miss", all<BallistaEvent.Missed>().isEmpty())
    }

    @Test
    fun aMiss_fliesOnAndFades() {
        step(BallistaInput.RukulHold(true), BallistaInput.Rack, BallistaInput.Crank(2f))
        step(BallistaInput.SetAim(Aim(-BallistaConfigCore.YAW_LIMIT_DEG, BallistaConfigCore.PITCH_MAX_DEG)), BallistaInput.Trigger, dt = 0f)
        runUntil(BallistaConfigCore.BOLT_LIFE_S + 0.5f) { state.bolts.isEmpty() }
        assertEquals(1, all<BallistaEvent.Missed>().size)
        assertTrue(all<BallistaEvent.Hit>().isEmpty())
    }

    @Test
    fun aHeadHit_whileHeDrawsBreath_chokesItOff() {
        step(BallistaInput.RukulHold(true), BallistaInput.Rack, BallistaInput.Crank(2f))
        val aim = assertNotNull(BallistaGame.aimAt(state, setup, HitPart.HEAD))
        step(BallistaInput.SetAim(aim), BallistaInput.RukulHold(false), BallistaInput.RukulAttack, dt = FRAME_S)
        assertEquals(RukulMove.BREATH, state.rukul.move)
        step(BallistaInput.Trigger, dt = 0f)
        runUntil(1.5f) { state.bolts.isEmpty() }
        assertEquals(1, all<BallistaEvent.Interrupted>().size)
        assertTrue("no fireball left his mouth", all<BallistaEvent.FireballOut>().isEmpty())
        assertEquals(RukulMove.HOVER, state.rukul.move)
    }

    @Test
    fun heGlides_onlyToANeighbouringSpot() {
        runUntil(40f) { state.result != null }
        val glides = all<BallistaEvent.Glide>()
        assertTrue("he moves about", glides.size >= 3)
        glides.forEach { assertTrue("${it.from} to ${it.to}", it.from == BallistaStaging.MIDDLE || it.to == BallistaStaging.MIDDLE) }
        glides.forEach { assertNotEquals(it.from, it.to) }
    }

    @Test
    fun theSameRun_playsTheSameGame_andAnotherSceneDoesnt() {
        fun play(scene: Int): BallistaState {
            var s = BallistaGame.start(seed = 99L, scene = scene)
            repeat(600) { s = BallistaGame.step(s, emptyList(), FRAME_S, setup).state }
            return s
        }
        assertEquals(play(2), play(2))
        assertNotEquals(BallistaGame.start(99L, 2).rukul, BallistaGame.start(99L, 1).rukul)
    }

    @Test
    fun aPausedGame_doesntMove() {
        assertEquals(0f, MinigameClock.dt(lastNanos = 0L, nowNanos = 16_000_000L, playing = false))
        assertEquals(0f, MinigameClock.dt(lastNanos = null, nowNanos = 16_000_000L, playing = true))
        assertEquals(0.016f, MinigameClock.dt(lastNanos = 0L, nowNanos = 16_000_000L, playing = true), 1e-6f)
        assertEquals(BallistaConfigCore.MAX_FRAME_S, MinigameClock.dt(lastNanos = 0L, nowNanos = 2_000_000_000L, playing = true))
        val still = state
        step(dt = 0f)
        assertEquals(still, state)
    }

    @Test
    fun theTiller_swingsAgainstTheHand_andStopsAtTheLimits() {
        val right = Tiller.swing(Aim.REST, dxM = 0.1f, dyM = 0f)
        assertTrue("hands right, muzzle left", right.yawDeg < 0f)
        assertEquals(-Math.toDegrees(0.1 / BallistaConfigCore.HANDLE_BACK_M).toFloat(), right.yawDeg, 1e-3f)
        assertTrue("hands up, muzzle down", Tiller.swing(Aim.REST, 0f, 0.05f).pitchDeg < Aim.REST.pitchDeg)
        assertEquals(-BallistaConfigCore.YAW_LIMIT_DEG, Tiller.swing(Aim.REST, 5f, 0f).yawDeg)
        assertEquals(BallistaConfigCore.PITCH_MAX_DEG, Tiller.swing(Aim.REST, 0f, -5f).pitchDeg)
        assertEquals(BallistaConfigCore.PITCH_MIN_DEG, Tiller.swing(Aim.REST, 0f, 5f).pitchDeg)
    }

    private fun head() = setup.track.spheres(BallistaGame.rukul(state, setup)).first { it.part == HitPart.HEAD }

    private fun across(
        a: Vec3,
        b: Vec3,
    ) = hypot(a.x - b.x, a.z - b.z)

    @Test
    fun theAimGuide_runsOnTheFlight_outToHisRange() {
        step(BallistaInput.RukulHold(true))
        val guide = BallistaGame.guide(state, setup)
        assertEquals(BallistaConfigCore.AIM_GUIDE_DOTS, guide.points.size)
        val start = setup.rig.muzzleAt(state.aim)
        val velocity = state.aim.direction * BallistaConfigCore.BOLT_SPEED_MPS
        val speedAcross = hypot(velocity.x, velocity.z)
        for (p in guide.points) {
            val on = Flight.at(start, velocity, across(p, start) / speedAcross)
            assertEquals("on the flight", 0f, (p - on).length(), 1e-3f)
        }
        val ring = assertNotNull(guide.ring)
        assertEquals("at his head's range", across(head().center, start), across(ring.center, start), 1e-3f)
        assertEquals(head().radius + BallistaConfigCore.BOLT_RADIUS_M, ring.radius, 1e-5f)
        // Point k stands (k + lead) / N of the way out to the ring.
        val reachS = across(ring.center, start) / speedAcross
        guide.points.forEachIndexed { k, p ->
            val at = Flight.at(start, velocity, reachS * (k + guide.lead) / BallistaConfigCore.AIM_GUIDE_DOTS)
            assertEquals("point $k", 0f, (p - at).length(), 1e-3f)
        }
    }

    @Test
    fun theDots_flowTowardTheRing_onTheGamesClock() {
        step(BallistaInput.RukulHold(true), dt = 0f)
        val slotS = 1f / BallistaConfigCore.AIM_GUIDE_FLOW_HZ
        assertEquals(0f, BallistaGame.guide(state, setup).lead, 1e-4f)
        val before = BallistaGame.guide(state, setup).points
        // Exact slices of the slot, each under the game's longest frame.
        repeat(5) { step(dt = slotS / 20f) }
        val quarter = BallistaGame.guide(state, setup)
        assertEquals("a quarter of a slot on", 0.25f, quarter.lead, 1e-3f)
        val start = setup.rig.muzzleAt(state.aim)
        assertTrue("every dot moved out, away from the muzzle", quarter.points.indices.all { across(quarter.points[it], start) > across(before[it], start) })
        repeat(15) { step(dt = slotS / 20f) }
        assertEquals("a whole slot on, the same places again", 0f, BallistaGame.guide(state, setup).lead.let { minOf(it, 1f - it) }, 1e-3f)
        // A pause stops the game's clock, and the flow with it.
        val held = BallistaGame.guide(state, setup).lead
        step(dt = 0f)
        assertEquals(held, BallistaGame.guide(state, setup).lead, 1e-6f)
    }

    private fun seenFromRingDeg(
        p: Vec3,
        ring: AimRing,
        eye: Vec3,
    ): Double {
        val toDot = p - eye
        val toRing = ring.center - eye
        return Math.toDegrees(acos((toDot.dot(toRing) / (toDot.length() * toRing.length())).coerceIn(-1f, 1f).toDouble()))
    }

    @Test
    fun theDots_fadeInAtTheMuzzle_andShrinkAwayAtTheRing() {
        step(BallistaInput.RukulHold(true))
        val guide = BallistaGame.guide(state, setup).copy(lead = 0.3f)
        val ring = assertNotNull(guide.ring)
        val eye = setup.eye
        val ringDeg = Math.toDegrees(atan(ring.radius / (ring.center - eye).length()).toDouble())
        val dots = guide.dots(eye, clear = 1f, edgeFade = 0.6f)
        assertTrue("some dots show", dots.isNotEmpty() && dots.size < guide.points.size)
        assertEquals("the first fades in, as far along as its slot", 0.3f, dots.first().scale, 1e-4f)
        assertEquals(guide.points.first(), dots.first().at)
        for (dot in dots) assertTrue("a shown dot looks outside the ring", seenFromRingDeg(dot.at, ring, eye) > ringDeg)
        // Coming to the ring they shrink, and the last shown is smaller than a full dot.
        val tail = dots.takeLast(2)
        assertTrue("the last shrinks toward the ring: $tail", tail.last().scale < 1f && tail.last().scale <= tail.first().scale)
        // The flight's last stretch stands well in front of the ring, yet looks inside it: not drawn.
        assertTrue(guide.points.drop(dots.size).any { (it - ring.center).length() > 2f * ring.radius })
        // Without a ring the path ends where the flight does, its last dot fading out.
        val open = guide.copy(ring = null).dots(eye, clear = 1f, edgeFade = 0.6f)
        assertEquals(guide.points.size, open.size)
        assertEquals("the last fades out", 0.7f, open.last().scale, 1e-4f)
        assertTrue("those between are whole", open.drop(1).dropLast(1).all { it.scale == 1f })
    }

    @Test
    fun aimedAtHisHead_theRingHoldsIt_andTheShotHits() {
        step(BallistaInput.RukulHold(true), BallistaInput.Rack, BallistaInput.Crank(BallistaConfigCore.TURNS_TO_COCK))
        step(BallistaInput.SetAim(assertNotNull(BallistaGame.aimAt(state, setup, HitPart.HEAD))), dt = 0f)
        val ring = assertNotNull(BallistaGame.guide(state, setup).ring)
        assertTrue("his head in the ring", (head().center - ring.center).length() < ring.radius)
        step(BallistaInput.Trigger, dt = 0f)
        runUntil(1.5f) { state.bolts.isEmpty() }
        assertEquals(HitPart.HEAD, all<BallistaEvent.Hit>().single().part)
    }

    @Test
    fun aimedOffByMoreThanTheRing_theShotMisses_andSaysByHowMuch() {
        step(BallistaInput.RukulHold(true), BallistaInput.Rack, BallistaInput.Crank(BallistaConfigCore.TURNS_TO_COCK))
        val aim = assertNotNull(BallistaGame.aimAt(state, setup, HitPart.HEAD))
        step(BallistaInput.SetAim(aim), dt = 0f)
        val ring = assertNotNull(BallistaGame.guide(state, setup).ring)
        // Swung aside by the ring's angular radius from the muzzle, and a degree more.
        val range = (ring.center - setup.rig.muzzleAt(aim)).length()
        val off = aim.copy(yawDeg = aim.yawDeg + Math.toDegrees(atan(ring.radius / range).toDouble()).toFloat() + 1f)
        step(BallistaInput.SetAim(off), dt = 0f)
        val offRing = assertNotNull(BallistaGame.guide(state, setup).ring)
        assertTrue("his head outside the ring", (head().center - offRing.center).length() > offRing.radius)
        step(BallistaInput.Trigger, dt = 0f)
        runUntil(BallistaConfigCore.BOLT_LIFE_S + 0.5f) { state.bolts.isEmpty() }
        assertTrue(all<BallistaEvent.Hit>().isEmpty())
        val miss = all<BallistaEvent.Missed>().single()
        assertTrue("just past his head: ${miss.nearestHeadM} m", miss.nearestHeadM > 0f && miss.nearestHeadM < 0.3f)
    }

    private companion object {
        const val FRAME_S = 1f / 60f
    }
}
