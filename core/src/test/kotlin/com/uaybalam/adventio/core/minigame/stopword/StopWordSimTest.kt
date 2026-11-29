package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Last Word's balance, as the prototype's was checked (2026-11-28): simulated players over many boards. A guesser
 * speaks any open word; a careless one reads the clues but ignores them on [CARELESS] of their picks, and scans with two
 * tries left; a deducing one speaks only what the clues allow, with and without the scan.
 */
class StopWordSimTest {
    private enum class Player { GUESSER, CARELESS, DEDUCER, SCANNER }

    @Test
    fun easy_forgives() {
        assertBand(Difficulty.EASY, Player.GUESSER, 0.40..0.48)
        assertBand(Difficulty.EASY, Player.CARELESS, 0.89..0.95)
        assertBand(Difficulty.EASY, Player.DEDUCER, 0.98..1.0)
        assertBand(Difficulty.EASY, Player.SCANNER, 0.985..1.0)
    }

    @Test
    fun normal_rewardsReadingTheClues() {
        assertBand(Difficulty.NORMAL, Player.GUESSER, 0.30..0.37)
        assertBand(Difficulty.NORMAL, Player.CARELESS, 0.84..0.91)
        assertBand(Difficulty.NORMAL, Player.DEDUCER, 0.965..0.995)
        assertBand(Difficulty.NORMAL, Player.SCANNER, 0.975..1.0)
    }

    @Test
    fun hard_canBeLost_evenPlayedWell() {
        assertBand(Difficulty.HARD, Player.GUESSER, 0.22..0.28)
        assertBand(Difficulty.HARD, Player.CARELESS, 0.69..0.76)
        assertBand(Difficulty.HARD, Player.DEDUCER, 0.82..0.89)
        assertBand(Difficulty.HARD, Player.SCANNER, 0.86..0.92)
    }

    /** Nobody who does nothing gets through, and on Hard the patience is what ends it. */
    @Test
    fun anIdlePlayer_neverWins() {
        val hard = StopWordDriver(rules = StopWordRules.of(Difficulty.HARD)).run(StopWordConfigCore.HARD_TIME_S + 1f)
        assertEquals(MinigameResult.LOSE, hard.state.result)
        assertEquals(0, hard.state.spoken.size)
    }

    /** Two minutes are enough for a player who thinks 30 s about each word. */
    @Test
    fun hardsPatience_leavesRoomToThink() {
        val rules = StopWordRules.of(Difficulty.HARD)
        assertTrue(rules.timeS >= 30f * rules.tries)
    }

    private fun assertBand(
        difficulty: Difficulty,
        player: Player,
        band: ClosedFloatingPointRange<Double>,
    ) {
        val won = SEEDS.count { play(it, difficulty, player) }
        val share = won / SEEDS.count().toDouble()
        println("The Last Word, $difficulty, $player: ${"%.1f".format(java.util.Locale.US, share * 100)}%")
        assertTrue("$difficulty $player won ${share * 100}%", share in band)
    }

    /** One game to its stop word or its last try; whether the stop word was found. */
    private fun play(
        seed: Long,
        difficulty: Difficulty,
        player: Player,
    ): Boolean {
        var state = StopWordGame.start(seed, StopWordRules.of(difficulty).copy(confirmS = 0f))
        val mind = Rng.seeded(seed xor MIND_SALT)

        fun input(input: StopWordInput) {
            state = StopWordGame.step(state, listOf(input), 0f).state
        }
        while (state.phase == StopWordPhase.SPEAK) {
            val scans = player == Player.CARELESS || player == Player.SCANNER
            if (scans && state.triesLeft == SCAN_AT && state.scansLeft > 0) input(StopWordInput.Scan)
            val blind = player == Player.GUESSER || (player == Player.CARELESS && mind.nextDouble() < CARELESS)
            val pool = if (blind) state.open else StopWordClues.consistent(state)
            input(StopWordInput.Word(pool[mind.nextInt(pool.size)]))
        }
        return state.phase == StopWordPhase.GLASS
    }

    private companion object {
        val SEEDS = 1L..4000L
        const val CARELESS = 0.35
        const val SCAN_AT = 2
        const val MIND_SALT = 0x5BD1E995L
    }
}
