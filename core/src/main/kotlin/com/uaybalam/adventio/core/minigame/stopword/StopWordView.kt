package com.uaybalam.adventio.core.minigame.stopword

/** How a word on Nine's screen looks: it can be chosen, it's on the answer line, it was spoken, or it's scratched out. */
enum class WordLook { OPEN, CHOSEN, SPOKEN, STRUCK, STOP }

/**
 * A word on Nine's screen: its [glyphs], its [look], a spoken word's [pips] (how many of its glyphs stand in place, null
 * for a word never spoken), the places known to be right ([places], Easy's), and the places it shares with the chosen word
 * or, for the chosen word itself, with any spoken one ([shared]).
 */
data class WordView(
    val index: Int,
    val glyphs: NineWord,
    val look: WordLook,
    val pips: Int? = null,
    val places: Set<Int> = emptySet(),
    val shared: Set<Int> = emptySet(),
)

/**
 * What Nine's screen shows (2026-11-29): the [words], the [answer] line (null: nothing chosen, so the screen asks), whether
 * words can be chosen ([open]), and whether the stop word is spoken ([stopped]). No Latin letter: Nine's screen is in Nine's
 * tongue, and the scanner has the words the player reads.
 *
 * PICO doesn't tell the app where the player looks, so the glyphs a word shares with the spoken ones light up once it's
 * chosen (the prototype lit them on a glance).
 */
data class StopWordView(
    val words: List<WordView>,
    val answer: NineWord?,
    val open: Boolean,
    val stopped: Boolean,
) {
    companion object {
        fun of(state: StopWordState): StopWordView {
            val rules = state.rules
            val chosen = state.chosen
            val shared = if (chosen != null && rules.showShared) StopWordClues.sharedWith(state, chosen) else emptyMap()
            val words =
                state.board.words.mapIndexed { i, glyphs ->
                    val spoken = state.spoken.firstOrNull { it.word == i }
                    val look =
                        when {
                            spoken != null -> if (i == state.board.stop) WordLook.STOP else WordLook.SPOKEN
                            state.struck.any { it.word == i } -> WordLook.STRUCK
                            i == chosen -> WordLook.CHOSEN
                            else -> WordLook.OPEN
                        }
                    WordView(
                        index = i,
                        glyphs = glyphs,
                        look = look,
                        pips = spoken?.inPlace?.takeIf { look == WordLook.SPOKEN },
                        places = if (look == WordLook.SPOKEN && rules.showPlaces) StopWordBoards.shared(glyphs, state.board.stopWord).toSet() else emptySet(),
                        shared = if (i == chosen) shared.values.flatten().toSet() else shared[i].orEmpty().toSet(),
                    )
                }
            val stopped = state.spoken.lastOrNull()?.word == state.board.stop
            val answer = if (stopped) state.board.stopWord else chosen?.let { state.board.words[it] }
            return StopWordView(words, answer, open = state.phase == StopWordPhase.SPEAK, stopped = stopped)
        }
    }
}

/** A piece of a glyph's path, in its box. */
sealed interface GlyphStep {
    data class Move(val x: Float, val y: Float) : GlyphStep

    data class Line(val x: Float, val y: Float) : GlyphStep

    /** A quadratic curve by ([cx], [cy]) to ([x], [y]). */
    data class Quad(val cx: Float, val cy: Float, val x: Float, val y: Float) : GlyphStep

    data object Close : GlyphStep
}

/** Reads a glyph's SVG path data: absolute M, L, H, V, Q and Z, as nine_glyphs.json uses. */
object GlyphPaths {
    private val TOKEN = Regex("[MLHVQZ]|-?[0-9]*\\.?[0-9]+")

    fun parse(path: String): List<GlyphStep> {
        val tokens = TOKEN.findAll(path).map { it.value }.toList()
        val steps = mutableListOf<GlyphStep>()
        var i = 0
        var x = 0f
        var y = 0f
        var command = ' '

        fun number(): Float = requireNotNull(tokens.getOrNull(i++)?.toFloatOrNull()) { "a number is missing in $path" }
        while (i < tokens.size) {
            if (tokens[i].length == 1 && tokens[i][0].isLetter()) command = tokens[i++][0]
            when (command) {
                'M' -> {
                    x = number()
                    y = number()
                    steps += GlyphStep.Move(x, y)
                    // Further pairs after a move are lines, as in SVG.
                    command = 'L'
                }
                'L' -> {
                    x = number()
                    y = number()
                    steps += GlyphStep.Line(x, y)
                }
                'H' -> {
                    x = number()
                    steps += GlyphStep.Line(x, y)
                }
                'V' -> {
                    y = number()
                    steps += GlyphStep.Line(x, y)
                }
                'Q' -> {
                    val cx = number()
                    val cy = number()
                    x = number()
                    y = number()
                    steps += GlyphStep.Quad(cx, cy, x, y)
                }
                'Z' -> steps += GlyphStep.Close
                else -> error("unknown command in $path")
            }
        }
        return steps
    }
}
