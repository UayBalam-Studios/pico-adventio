package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.Prelude
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.props.SwingMoments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story's prelude (the human's decision, 2026-11-25): a beat between the intro and scene 1, played like the intro and
 * never saved. A story without one goes from its intro straight to scene 1, as before.
 */
class PreludeTest {
    private val prelude = Prelude("The siege has begun.", "a dragon circles the castle at sunset")
    private val story = Fixtures.sunlitGrove.copy(prelude = prelude, swingDuring = listOf("prelude"))

    @Test
    fun theIntro_leadsToThePrelude_andThePreludeToScene1() {
        val run = RunDriver(story = story).start()
        run.at(RunConfig.INTRO_MIN_MS).press()
        assertEquals(RunPhase.Prelude, run.phase)
        val preludeAt = run.state.phaseAtMs
        run.at(preludeAt + RunConfig.INTRO_MIN_MS - 1).press()
        assertEquals(RunPhase.Prelude, run.phase)
        run.at(preludeAt + RunConfig.INTRO_MIN_MS).press()
        assertEquals(RunPhase.Present(0), run.phase)
        assertEquals(listOf(BeatKind.SETTING, BeatKind.PRELUDE, BeatKind.SCENARIO), run.beats)
        val phases = run.eventsNamed("run_phase").map { RunDriver.fieldOf(it, "from") to RunDriver.fieldOf(it, "to") }
        assertTrue(phases.containsAll(listOf("INTRO" to "PRELUDE", "PRELUDE" to "PRESENT")))
    }

    /** Like the intro, the prelude comes before the first scene starts, so Resume never lands in it (FR-22). */
    @Test
    fun thePrelude_isNeverSaved() {
        val run = RunDriver(story = story).start().proceed()
        assertEquals(RunPhase.Prelude, run.phase)
        assertEquals(emptyList<SceneStart>(), run.saved)
        run.proceed()
        assertEquals(0, run.saved.single().scene)
    }

    @Test
    fun aStoryWithoutAPrelude_goesFromItsIntroToScene1() {
        val run = RunDriver().start().proceed()
        assertEquals(RunPhase.Present(0), run.phase)
    }

    @Test
    fun aWinThroughThePrelude_reachesWon() {
        val run = RunDriver(story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice().pick("s3-b")
        run.proceed().proceed()
        assertEquals(RunPhase.Won, run.phase)
    }

    @Test
    fun theBeat_mapsToItsClip_voiceAndMoment() {
        assertEquals(ClipCue("${story.id}/prelude", loop = false), Director.cue(Beat(BeatKind.PRELUDE), story.id))
        assertEquals("prelude", NarrationBeats.of(RunPhase.Prelude, story))
        assertEquals("prelude", SwingMoments.of(RunPhase.Prelude, story))
        assertTrue(SwingMoments.on(RunPhase.Prelude, story))
    }

    @Test
    fun theConsole_showsThePreludesText_andContinueWaitsLikeTheIntro() {
        val run = RunDriver(story = story).start().proceed()
        assertEquals(prelude.text, RunUiProjection.project(run.state, run.story, run.companion, run.now).narration)
        assertEquals(RunConfig.INTRO_MIN_MS, RunEngine.minContinueMs(RunPhase.Prelude))
        val move = Autoplay.next(run.state, AutoplayMode.SAFE, chooseDelayMs = 1_000)
        assertEquals(AutoplayMove.Continue(run.state.phaseAtMs + RunConfig.INTRO_MIN_MS), move)
    }

    @Test
    fun theClipList_hasThePrelude_afterTheIntro() {
        val ids = ClipIds.story(story).map { it.substringAfter('/') }
        assertEquals(listOf("intro", "prelude", "s1"), ids.take(3))
        assertTrue("prelude" !in ClipIds.story(Fixtures.sunlitGrove).map { it.substringAfter('/') })
    }
}
