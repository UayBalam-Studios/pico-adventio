package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import kotlin.math.roundToLong

/** One move of the storybook (2026-11-16). The renderer plays a plan's moves one after another. */
sealed interface BookMotion {
    /** The cover swings open onto the spread [to]. */
    data class Open(val to: BookView) : BookMotion

    /** The spread [from] closes under the cover. */
    data class Close(val from: BookView) : BookMotion

    /** A leaf turns from spread [from] to spread [to]: forward (right to left) when [to] comes later in the setup. */
    data class Turn(val from: BookView, val to: BookView) : BookMotion {
        val forward: Boolean get() = to.order > from.order
    }

    /** Reduce motion's page turn (D-23): the pages fade from [from] to [to]. */
    data class Crossfade(val from: BookView, val to: BookView) : BookMotion

    /** The open book tips back about its top edge and drops under the screen. */
    data object LayDown : BookMotion

    /** The lying book slides below the window's bottom edge. */
    data object SlideAway : BookMotion

    /** The book slides back up from below the window, lying. */
    data object SlideBack : BookMotion

    /** The lying book stands up where it stood, open at the blank spread. */
    data object StandUp : BookMotion

    val name: String
        get() =
            when (this) {
                is Open -> "open"
                is Close -> "close"
                is Turn -> if (forward) "turn_forward" else "turn_back"
                is Crossfade -> "crossfade"
                LayDown -> "lay_down"
                SlideAway -> "slide_away"
                SlideBack -> "slide_back"
                StandUp -> "stand_up"
            }
}

/**
 * The moves from one book view to another (2026-11-16, Claude Design's prototype): the cover opens onto a spread or
 * closes over it, spreads turn into each other (crossfade under Reduce motion), Begin story turns to the blank spread,
 * lays the book down and slides it away, and the end of a story slides it back, stands it up and closes it or opens it
 * where the results asked for.
 */
object BookPlan {
    fun motions(
        from: BookView,
        to: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        if (from == to) return emptyList()
        return when {
            to == BookView.AWAY -> away(from, reduceMotion)
            from == BookView.AWAY -> back(to, reduceMotion)
            from == BookView.COVER -> listOf(BookMotion.Open(to))
            to == BookView.COVER -> listOf(BookMotion.Close(from))
            else -> listOf(page(from, to, reduceMotion))
        }
    }

    /** How long [motion] takes: the prototype's times, shortened under Reduce motion (whose turns are already crossfades). */
    fun durationMs(
        motion: BookMotion,
        reduceMotion: Boolean,
    ): Long {
        val base =
            when (motion) {
                is BookMotion.Open -> BookConfigCore.OPEN_MS
                is BookMotion.Close -> BookConfigCore.CLOSE_MS
                is BookMotion.Turn -> BookConfigCore.TURN_MS
                is BookMotion.Crossfade -> return BookConfigCore.CROSSFADE_MS
                BookMotion.LayDown -> BookConfigCore.LAY_DOWN_MS
                BookMotion.SlideAway, BookMotion.SlideBack -> BookConfigCore.SLIDE_MS
                BookMotion.StandUp -> BookConfigCore.STAND_UP_MS
            }
        return if (reduceMotion) (base * BookConfigCore.REDUCED_FACTOR).roundToLong() else base
    }

    /** The video screen's fade: in while the book slides away, out before it slides back; shortened under Reduce motion. */
    fun screenFadeMs(
        fadeIn: Boolean,
        reduceMotion: Boolean,
    ): Long {
        val base = if (fadeIn) BookConfigCore.SCREEN_IN_MS else BookConfigCore.SCREEN_OUT_MS
        return if (reduceMotion) (base * BookConfigCore.REDUCED_FACTOR).roundToLong() else base
    }

    /** Where the book stands after [motions] played from [from]. */
    fun endsAt(
        from: BookView,
        motions: List<BookMotion>,
    ): BookView =
        motions.fold(from) { view, motion ->
            when (motion) {
                is BookMotion.Open -> motion.to
                is BookMotion.Close -> BookView.COVER
                is BookMotion.Turn -> motion.to
                is BookMotion.Crossfade -> motion.to
                BookMotion.LayDown, BookMotion.SlideBack -> BookView.BLANK
                BookMotion.SlideAway -> BookView.AWAY
                BookMotion.StandUp -> BookView.BLANK
            }
        }

    private fun page(
        from: BookView,
        to: BookView,
        reduceMotion: Boolean,
    ): BookMotion = if (reduceMotion) BookMotion.Crossfade(from, to) else BookMotion.Turn(from, to)

    private fun away(
        from: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        val toBlank =
            when (from) {
                BookView.COVER -> listOf(BookMotion.Open(BookView.BLANK))
                BookView.BLANK -> emptyList()
                else -> listOf(page(from, BookView.BLANK, reduceMotion))
            }
        return toBlank + BookMotion.LayDown + BookMotion.SlideAway
    }

    private fun back(
        to: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        val fromBlank =
            when (to) {
                BookView.COVER -> listOf(BookMotion.Close(BookView.BLANK))
                BookView.BLANK -> emptyList()
                else -> listOf(page(BookView.BLANK, to, reduceMotion))
            }
        return listOf(BookMotion.SlideBack, BookMotion.StandUp) + fromBlank
    }
}
