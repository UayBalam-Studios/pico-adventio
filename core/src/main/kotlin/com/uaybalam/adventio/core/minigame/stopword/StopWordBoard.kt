package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.Rng

/** A word of Nine's tongue: its glyphs, as indices into nine_glyphs.json's. */
typealias NineWord = List<Int>

/**
 * The rules a game is played by: the words' [length], the glyphs they use ([alphabet]), how many glyphs each false word
 * shares in place with the stop word ([near]; one false word each), the [tries], the [scans] and what one strikes out, the
 * [truths] (a truth-teller's, none by default) and theirs, the clock ([timeS], 0 for none), how long after a word is chosen
 * it can be spoken ([confirmS]; 0 speaks it at the first pinch), and what the screen tells: which glyphs of a spoken word
 * stand in place ([showPlaces]), and which a looked-at word shares with them ([showShared]). StopWordConfigCore's by the
 * story's difficulty; DBG `stopword_tune` changes them for the next game, and a game keeps the rules it started with.
 */
data class StopWordRules(
    val length: Int,
    val alphabet: Int,
    val near: List<Int>,
    val tries: Int,
    val scans: Int = StopWordConfigCore.SCANS,
    val scanStrikes: Int = StopWordConfigCore.SCAN_STRIKES,
    val truths: Int = 0,
    val truthStrikes: Int = StopWordConfigCore.TRUTH_STRIKES,
    val timeS: Float = StopWordConfigCore.NO_CLOCK_S,
    val confirmS: Float = StopWordConfigCore.CONFIRM_MIN_S,
    val leverDegPerS: Float = StopWordConfigCore.LEVER_DEG_PER_S,
    val showPlaces: Boolean = false,
    val showShared: Boolean = true,
) {
    /** The words on the screen: the stop word and the false ones. */
    val words: Int get() = near.size + 1

    val timed: Boolean get() = timeS > 0f

    companion object {
        fun of(difficulty: Difficulty): StopWordRules =
            when (difficulty) {
                Difficulty.EASY ->
                    StopWordRules(
                        length = StopWordConfigCore.EASY_LENGTH,
                        alphabet = StopWordConfigCore.EASY_ALPHABET,
                        near = StopWordConfigCore.EASY_NEAR,
                        tries = StopWordConfigCore.EASY_TRIES,
                        showPlaces = true,
                    )
                Difficulty.NORMAL ->
                    StopWordRules(
                        length = StopWordConfigCore.NORMAL_LENGTH,
                        alphabet = StopWordConfigCore.NORMAL_ALPHABET,
                        near = StopWordConfigCore.NORMAL_NEAR,
                        tries = StopWordConfigCore.NORMAL_TRIES,
                    )
                Difficulty.HARD ->
                    StopWordRules(
                        length = StopWordConfigCore.HARD_LENGTH,
                        alphabet = StopWordConfigCore.HARD_ALPHABET,
                        near = StopWordConfigCore.HARD_NEAR,
                        tries = StopWordConfigCore.HARD_TRIES,
                        timeS = StopWordConfigCore.HARD_TIME_S,
                        showShared = false,
                    )
            }
    }
}

/** The words on the screen, in their shown order, and which of them is the [stop] word. */
data class StopWordBoard(val words: List<NineWord>, val stop: Int) {
    val stopWord: NineWord get() = words[stop]

    /** How many of word [i]'s glyphs stand where the stop word's do. */
    fun inPlace(i: Int): Int = StopWordBoards.inPlace(words[i], stopWord)
}

object StopWordBoards {
    /** How many places hold the same glyph in [a] and [b]. */
    fun inPlace(
        a: NineWord,
        b: NineWord,
    ): Int = a.indices.count { a[it] == b[it] }

    /** The places where [a] and [b] hold the same glyph. */
    fun shared(
        a: NineWord,
        b: NineWord,
    ): List<Int> = a.indices.filter { a[it] == b[it] }

    /** A board by [rules], drawn with [rng]. */
    fun draw(
        rng: Rng,
        rules: StopWordRules,
    ): StopWordBoard {
        val alphabet = rng.shuffled((0 until StopWordConfigCore.GLYPHS).toList()).take(rules.alphabet)
        val stop = word(rng, alphabet, rules.length)
        val words = mutableListOf(stop)
        for (near in rng.shuffled(rules.near)) words += decoy(rng, alphabet, words, near)
        val order = rng.shuffled(words.indices.toList())
        return StopWordBoard(order.map { words[it] }, order.indexOf(0))
    }

    private fun word(
        rng: Rng,
        alphabet: List<Int>,
        length: Int,
    ): NineWord {
        val word = mutableListOf<Int>()
        while (word.size < length) {
            val glyph = alphabet[rng.nextInt(alphabet.size)]
            if (word.count { it == glyph } < StopWordConfigCore.MAX_REPEAT) word += glyph
        }
        return word
    }

    /**
     * A false word sharing exactly [near] places with the stop word (the first of [words]), told apart from every word
     * drawn so far. After DECOY_TRIES, it only has to be a new word, so drawing always ends.
     */
    private fun decoy(
        rng: Rng,
        alphabet: List<Int>,
        words: List<NineWord>,
        near: Int,
    ): NineWord {
        val stop = words.first()
        var tries = 0
        while (true) {
            val kept = rng.shuffled(stop.indices.toList()).take(near).toSet()
            val candidate = stop.indices.map { if (it in kept) stop[it] else other(rng, alphabet, words, it) }
            tries++
            val strict = tries <= StopWordConfigCore.DECOY_TRIES
            val apart = words.all { it.size - inPlace(it, candidate) >= if (strict) StopWordConfigCore.MIN_DIFFERENCE else 1 }
            val plain = candidate.groupingBy { it }.eachCount().values.all { it <= StopWordConfigCore.MAX_REPEAT }
            if (apart && (plain || !strict)) return candidate
        }
    }

    /** A glyph for [place] that isn't the stop word's there: another false word's, or any. */
    private fun other(
        rng: Rng,
        alphabet: List<Int>,
        words: List<NineWord>,
        place: Int,
    ): Int {
        val stop = words.first()[place]
        while (true) {
            val copy = words.size > 1 && rng.nextDouble() < StopWordConfigCore.COPY_SHARE
            val glyph = if (copy) words[1 + rng.nextInt(words.size - 1)][place] else alphabet[rng.nextInt(alphabet.size)]
            if (glyph != stop) return glyph
        }
    }
}
