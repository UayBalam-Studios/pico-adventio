package com.uaybalam.adventio.ecs.book

import androidx.annotation.MainThread
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.uaybalam.adventio.core.book.BookPage
import com.uaybalam.adventio.ui.windows.theater.book.PageSide

/** The attachment panels that carry the book's live pages (2026-11-16), one per side. */
const val BOOK_PAGE_LEFT = "book_page_left"
const val BOOK_PAGE_RIGHT = "book_page_right"

/**
 * What the two page panels show (2026-11-16): each side's page, or none while the book is closed, lying or away. A
 * staged page is composed and drawn into its side's layer but not on screen, so a turn can capture it before it shows.
 * [fade] makes the panels crossfade to new pages (Reduce motion's page turn) instead of switching at once.
 */
data class BookPanels(
    val left: BookPage? = null,
    val right: BookPage? = null,
    val stagedLeft: BookPage? = null,
    val stagedRight: BookPage? = null,
    val fade: Boolean = false,
) {
    fun page(side: PageSide): BookPage? = if (side == PageSide.LEFT) left else right

    fun staged(side: PageSide): BookPage? = if (side == PageSide.LEFT) stagedLeft else stagedRight
}

/**
 * The page panels' graphics layers (2026-11-16): each side's live page and staged page record into theirs as they draw,
 * and note which page they drew, so the renderer can capture a page it knows is up to date (F89). Main thread only.
 */
@MainThread
class BookPageLayers {
    private val live = arrayOfNulls<GraphicsLayer>(2)
    private val staged = arrayOfNulls<GraphicsLayer>(2)
    private val liveDrawn = arrayOfNulls<BookPage>(2)
    private val stagedDrawn = arrayOfNulls<BookPage>(2)

    fun register(
        side: PageSide,
        liveLayer: GraphicsLayer,
        stagedLayer: GraphicsLayer,
    ) {
        live[side.ordinal] = liveLayer
        staged[side.ordinal] = stagedLayer
    }

    fun unregister(side: PageSide) {
        live[side.ordinal] = null
        staged[side.ordinal] = null
        liveDrawn[side.ordinal] = null
        stagedDrawn[side.ordinal] = null
    }

    fun onLiveDrawn(
        side: PageSide,
        page: BookPage?,
    ) {
        liveDrawn[side.ordinal] = page
    }

    fun onStagedDrawn(
        side: PageSide,
        page: BookPage?,
    ) {
        stagedDrawn[side.ordinal] = page
    }

    fun live(side: PageSide): GraphicsLayer? = live[side.ordinal]

    fun staged(side: PageSide): GraphicsLayer? = staged[side.ordinal]

    fun liveDrawn(side: PageSide): BookPage? = liveDrawn[side.ordinal]

    fun stagedDrawn(side: PageSide): BookPage? = stagedDrawn[side.ordinal]
}
