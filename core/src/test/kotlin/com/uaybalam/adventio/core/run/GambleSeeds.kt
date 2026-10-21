package com.uaybalam.adventio.core.run

/**
 * Finds the smallest seeds ≥ 1 for which a GAMBLE companion (mara) on NORMAL who picks scene 0's losing option
 * wins and loses the roll (PRD Phase 2 task 11). The seeds feed RunEngineTest and the emulator steps.
 */
object GambleSeeds {
    data class Seeds(val win: Long, val loss: Long)

    val seeds: Seeds by lazy { find() }

    private fun find(): Seeds {
        var win: Long? = null
        var loss: Long? = null
        var seed = 1L
        while (win == null || loss == null) {
            val driver = RunDriver(companionId = "mara", seed = seed).toFirstChoice()
            val losing = driver.state.script.scenes[0].losingIds.single()
            driver.pick(losing)
            when (driver.phase) {
                is RunPhase.Rescue -> if (win == null) win = seed
                is RunPhase.Lost -> if (loss == null) loss = seed
                else -> error("unexpected phase ${driver.phase} for seed $seed")
            }
            seed++
        }
        return Seeds(win, loss)
    }
}
