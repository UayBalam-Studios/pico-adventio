package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.Fixtures
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.SceneMinigame
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.content.StoryCreature
import com.uaybalam.adventio.core.minigame.GameMoment
import com.uaybalam.adventio.core.minigame.MinigameMoments
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.run.RunDriver.Companion.fieldOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A scene played as a mini-game (2026-11-23), in the run: its result is the scene's pick (`by=minigame`), only as its win or
 * loss; it has no Hard countdown; autoplay gives its result without playing it; and the console shows its row in place of the
 * cards while it's on offer. The Sunlit Grove's s3 as a ballista: s3-b (safe) wins, s3-a (losing) loses.
 */
class MinigameRunTest {
    private val story: Story =
        Fixtures.sunlitGrove.let { grove ->
            grove.copy(
                creature = StoryCreature("rukul", fallOn = listOf("s3-b"), breatheOn = listOf("s3-a")),
                scenes = grove.scenes.mapIndexed { i, s -> if (i == 2) s.copy(minigame = SceneMinigame("BALLISTA", win = "s3-b", lose = "s3-a")) else s },
            )
        }

    private fun toTheGame(
        difficulty: Difficulty? = null,
        companion: String = "aldric",
    ): RunDriver = RunDriver(companion, difficulty, story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").toNextChoice()

    private fun ui(
        run: RunDriver,
        status: MinigameStatus?,
    ): RunUi = RunUiProjection.project(run.state, run.story, run.companion, run.now, status)

    @Test
    fun theGamesWin_isTheScenesPick() {
        val run = toTheGame()
        assertEquals(RunPhase.Choose(2), run.phase)
        run.choose("s3-b", ChoiceBy.MINIGAME)
        assertEquals(RunPhase.Flip(2, "s3-b"), run.phase)
        val made = run.eventsNamed("choice_made").last()
        assertEquals("minigame", fieldOf(made, "by"))
        assertEquals(false, fieldOf(made, "losing"))
        assertEquals(setOf(2), run.state.minigamePicks)
        run.elapse()
        assertEquals(RunPhase.Safe(2, "s3-b"), run.phase)
        run.proceed().proceed()
        assertEquals(RunPhase.Won, run.phase)
    }

    @Test
    fun theGamesLoss_isALosingPick() {
        val run = toTheGame(companion = "mara", difficulty = Difficulty.HARD)
        run.choose("s3-a", ChoiceBy.MINIGAME).elapse()
        assertEquals(RunPhase.Danger(2, "s3-a"), run.phase)
        assertEquals(true, fieldOf(run.eventsNamed("choice_made").last(), "losing"))
    }

    @Test
    fun aGamePick_mustBeItsWinOrLoss_inItsOwnScene() {
        val run = toTheGame()
        run.choose("s3-c", ChoiceBy.MINIGAME)
        assertEquals(RunPhase.Choose(2), run.phase)
        assertEquals("choose", fieldOf(run.eventsNamed("run_ignored").last(), "action"))
        // Scene 1 has no game: a game's pick there is ignored, a card works.
        val first = RunDriver(story = story).toFirstChoice().choose("s1-a", ChoiceBy.MINIGAME)
        assertEquals(RunPhase.Choose(0), first.phase)
        first.choose("s1-a")
        assertEquals(RunPhase.Flip(0, "s1-a"), first.phase)
        assertEquals(emptySet<Int>(), first.state.minigamePicks)
    }

    @Test
    fun theCards_stillWork_whenTheGameCantRun() {
        val run = toTheGame().choose("s3-c")
        assertEquals(RunPhase.Flip(2, "s3-c"), run.phase)
        assertEquals("user", fieldOf(run.eventsNamed("choice_made").last(), "by"))
        assertEquals(emptySet<Int>(), run.state.minigamePicks)
        assertEquals(3, ui(run, null).cards.size)
    }

    @Test
    fun aGameScene_hasNoHardCountdown() {
        val hard = RunDriver(difficulty = Difficulty.HARD, story = story).toFirstChoice()
        assertNotNull("scene 1 counts down on Hard", hard.state.deadlineAtMs)
        val run = toTheGame(Difficulty.HARD)
        assertEquals(RunPhase.Choose(2), run.phase)
        assertNull(run.state.deadlineAtMs)
        assertNull(ui(run, MinigameStatus.OFFERED).timer)
        assertNull(ui(run, null).timer)
    }

    @Test
    fun autoplay_givesTheGamesResult_withoutPlayingIt() {
        val run = toTheGame()
        val win = Autoplay.next(run.state, AutoplayMode.SAFE, RunConfig.AUTOPLAY_CHOOSE_DELAY_MS) as AutoplayMove.Choose
        assertEquals(AutoplayMove.Choose("s3-b", run.state.phaseAtMs + RunConfig.AUTOPLAY_CHOOSE_DELAY_MS, ChoiceBy.MINIGAME), win)
        val loss = Autoplay.next(run.state, AutoplayMode.LOSING, RunConfig.AUTOPLAY_CHOOSE_DELAY_MS) as AutoplayMove.Choose
        assertEquals("s3-a", loss.optionId)
        assertEquals(ChoiceBy.MINIGAME, loss.by)
        // Elsewhere it still picks cards.
        val first = RunDriver(story = story).toFirstChoice()
        assertEquals(ChoiceBy.USER, (Autoplay.next(first.state, AutoplayMode.SAFE, 0L) as AutoplayMove.Choose).by)
    }

    @Test
    fun onOffer_theConsoleShowsTheGame_notTheCards() {
        val run = RunDriver(difficulty = Difficulty.EASY, story = story).toFirstChoice().pick("s1-a").toNextChoice().pick("s2-a").proceed()
        assertEquals(RunPhase.Present(2), run.phase)
        val present = ui(run, MinigameStatus.OFFERED)
        assertEquals(MinigameUi(MinigameKind.BALLISTA, MinigameStatus.OFFERED, enabled = false), present.minigame)
        assertTrue(present.cards.isEmpty())
        run.elapse()
        val choose = ui(run, MinigameStatus.OFFERED)
        assertEquals(MinigameUi(MinigameKind.BALLISTA, MinigameStatus.OFFERED, enabled = true), choose.minigame)
        assertTrue(choose.cards.isEmpty())
        assertFalse("REVEAL waits with the cards", choose.abilityVisible)
        assertEquals("the hint still shows on Easy", run.story.scenes[2].hint, choose.hint)
        // Starting, being played, ending: shown, but no press.
        for (status in listOf(MinigameStatus.PREPARING, MinigameStatus.RUNNING, MinigameStatus.ENDING)) {
            assertEquals(status, ui(run, status).minigame?.status)
            assertFalse(status.name, ui(run, status).minigame!!.enabled)
        }
        // Paused, the button waits.
        run.pause(PauseReason.USER)
        assertFalse(ui(run, MinigameStatus.OFFERED).minigame!!.enabled)
        run.resume(PauseReason.USER)
        // Not on offer: the cards and REVEAL.
        val cards = ui(run, null)
        assertNull(cards.minigame)
        assertEquals(3, cards.cards.size)
        assertTrue(cards.abilityVisible)
    }

    @Test
    fun afterTheGame_itsCardsNeverShow_norALosingChoiceNote() {
        val won = toTheGame().choose("s3-b", ChoiceBy.MINIGAME)
        assertTrue(ui(won, null).cards.isEmpty())
        assertNull(ui(won, MinigameStatus.ENDING).minigame)
        won.elapse()
        assertTrue(ui(won, null).cards.isEmpty())
        val lost = toTheGame(companion = "mara", difficulty = Difficulty.HARD).choose("s3-a", ChoiceBy.MINIGAME).elapse()
        assertEquals(RunPhase.Danger(2, "s3-a"), lost.phase)
        assertNull(ui(lost, null).losingChoice)
        assertTrue(ui(lost, null).cards.isEmpty())
        // A card loss keeps its note.
        val card = toTheGame(companion = "mara", difficulty = Difficulty.HARD).choose("s3-a").elapse()
        assertNotNull(ui(card, null).losingChoice)
    }

    /** Rook doesn't help in mini-games (2026-11-28): a lost game ends the story, even with him called (DBG) before it. */
    @Test
    fun withRookCalled_theGamesLossIsntCaught() {
        val run = toTheGame(companion = "rook").ability()
        assertEquals(2, run.state.guardedScene)
        run.choose("s3-a", ChoiceBy.MINIGAME).elapse()
        assertEquals(RunPhase.Danger(2, "s3-a"), run.phase)
        run.elapse()
        assertEquals(RunPhase.Lost(2, "s3-a"), run.phase)
        assertTrue(run.eventsNamed("rescue").isEmpty())
    }

    /**
     * A catch in the game's scene, while its cards show because the game can't run (2026-11-28): the cards are dealt again,
     * the game isn't offered any more, a game's result is refused there, and autoplay picks a card.
     */
    @Test
    fun aCatchInTheGamesScene_dealsCardsAgain_withoutTheGame() {
        val run = toTheGame(companion = "rook").ability().pick("s3-a")
        assertEquals(RunPhase.Rescue(2, "s3-a"), run.phase)
        run.again()
        assertEquals(RunPhase.Choose(2, again = true), run.phase)
        assertEquals(GameMoment.NONE, MinigameMoments.of(run.phase, 2))
        assertEquals(GameMoment.CHOOSE, MinigameMoments.of(RunPhase.Choose(2), 2))
        assertEquals(GameMoment.PRESENT, MinigameMoments.of(RunPhase.Present(2), 2))
        assertEquals(GameMoment.NONE, MinigameMoments.of(RunPhase.Choose(1), 2))
        run.choose("s3-b", ChoiceBy.MINIGAME)
        assertEquals(RunPhase.Choose(2, again = true), run.phase)
        val move = Autoplay.next(run.state, AutoplayMode.LOSING, RunConfig.AUTOPLAY_CHOOSE_DELAY_MS) as AutoplayMove.Choose
        assertEquals(ChoiceBy.USER, move.by)
        assertTrue(move.optionId != "s3-a")
        assertEquals(3, ui(run, null).cards.size)
        run.pick("s3-b")
        assertEquals(RunPhase.Safe(2, "s3-b"), run.phase)
    }
}
