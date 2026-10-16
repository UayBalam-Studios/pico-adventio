package com.uaybalam.adventio.data.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** §6.10: which bundled PNGs count as art, by exact name. */
class ArtIndexTest {
    private val folders =
        mapOf(
            "art/companions" to arrayOf("aldric.png", "Rook.png", "mara.jpg", "notes.txt", "aldric.png.bak"),
            "art/genres" to arrayOf("FANTASY.png", "scifi.png"),
        )

    private val index = ArtIndex.build { dir -> folders[dir] }

    @Test
    fun exactPngNames_areArt() {
        assertEquals("art/companions/aldric.png", index.companion("aldric"))
        assertEquals("art/genres/FANTASY.png", index.genre("FANTASY"))
    }

    @Test
    fun otherCaseOrTypes_andUnknownIds_areNotArt() {
        assertNull(index.companion("rook")) // Rook.png: Android matches names exactly
        assertNull(index.companion("mara")) // not a PNG
        assertNull(index.companion("nobody"))
        assertNull(index.genre("SCIFI")) // scifi.png
        assertNull(index.genre("ACTION"))
    }

    @Test
    fun missingFolders_meanNoArt() {
        val empty = ArtIndex.build { null }
        assertNull(empty.companion("aldric"))
        assertNull(empty.genre("FANTASY"))
    }
}
