package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// A folder card opened with a side dock keeps beside the dock's column,
// never over it (feature #20).
class FolderPopupBesideDockTest {

    private val width = 2000
    private val margin = 50
    private val gap = 20
    private val card = 600

    // No side dock: the card sits over its icon, held in the margins, as
    // it always did.
    @Test
    fun withoutASideDockTheCardIsOnlyHeldInsideTheWindow() {
        assertEquals(700, FolderPopup.windowLeft(700, card, width, margin, gap, null))
        assertEquals(margin, FolderPopup.windowLeft(-100, card, width, margin, gap, null))
        assertEquals(width - margin - card, FolderPopup.windowLeft(1900, card, width, margin, gap, null))
    }

    // A folder in a column on the left opens to its right, a gap clear.
    @Test
    fun aFolderInALeftColumnOpensBesideIt() {
        val column = 40 until 200
        // Centred over its dock icon it would cover the column.
        val left = FolderPopup.windowLeft(-180, card, width, margin, gap, column)
        assertEquals(220, left)
        assertTrue(left >= column.last + 1)
    }

    // A folder in a column on the right opens to its left, a gap clear.
    @Test
    fun aFolderInARightColumnOpensBesideIt() {
        val column = 1800 until 1960
        val left = FolderPopup.windowLeft(1580, card, width, margin, gap, column)
        assertEquals(1800 - gap - card, left)
        assertTrue(left + card <= column.first)
    }

    // A folder on the page, clear of the column already, stays over its icon.
    @Test
    fun aFolderOnThePageStaysOverItsIcon() {
        assertEquals(800, FolderPopup.windowLeft(800, card, width, margin, gap, 40 until 200))
        assertEquals(800, FolderPopup.windowLeft(800, card, width, margin, gap, 1800 until 1960))
    }

    // A page folder near the column is pushed off it, not over it.
    @Test
    fun aPageFolderNearTheColumnIsPushedClear() {
        assertEquals(220, FolderPopup.windowLeft(100, card, width, margin, gap, 40 until 200))
        assertEquals(1180, FolderPopup.windowLeft(1300, card, width, margin, gap, 1800 until 1960))
    }

    // The room beside the column is what lies on the page's side of it, a
    // gap clear, inside the window's bars and margins.
    @Test
    fun theRoomBesideAColumnIsThePagesSideOfIt() {
        // A right column: from the room's left to the gap before it.
        assertEquals(1800 - gap - 70, FolderPopup.roomBeside(1800, 1960, 70, 1930, gap))
        // A left column: from the gap after it to the room's right.
        assertEquals(1930 - (200 + gap), FolderPopup.roomBeside(40, 200, 70, 1930, gap))
    }

    // An 800-wide landscape phone with the nav bar on the right (48) and a
    // 72-wide column standing inside it: the screen's width counts the bar,
    // so a grid held only by the column's reserve made a card 696 wide, and
    // kept to its start it ran over the column. Held to the room beside it,
    // the card (grid and 2 x 12 padding) ends a gap short of the column.
    @Test
    fun aCardHeldToTheRoomEndsShortOfARightColumn() {
        val column = 676 until 748
        val rootWidth = 800 - 48
        val grid = FolderPopup.roomBeside(column.first, column.last + 1, 20, rootWidth - 20, 8) - 24
        assertEquals(624, grid)
        val wide = grid + 24
        val left = FolderPopup.windowLeft(20, wide, rootWidth, 20, 8, column)
        assertTrue(left >= 20)
        assertTrue(left + wide <= column.first - 8)
    }

    // A card wider than the room still never covers a right column: it runs
    // over the far margin instead. On the left, it keeps to its start, past
    // the column, as before.
    @Test
    fun aCardTooWideForTheRoomKeepsOffTheColumn() {
        val wide = 1800 - gap - margin + 30
        val left = FolderPopup.windowLeft(900, wide, width, margin, gap, 1800 until 1960)
        assertEquals(1800 - gap - wide, left)
        assertTrue(left + wide <= 1800 - gap)
        assertEquals(220, FolderPopup.windowLeft(900, 1900, width, margin, gap, 40 until 200))
        // Without a column, a card too wide keeps to the margin as it did.
        assertEquals(margin, FolderPopup.windowLeft(900, 1950, width, margin, gap, null))
    }

    // Full screen: the column and a gap on its own side, nothing on the other.
    @Test
    fun aFullScreenCardIsPaddedOnTheColumnsSide() {
        assertEquals(220 to 0, FolderPopup.sidePadding(40, 200, width, gap))
        assertEquals(0 to 220, FolderPopup.sidePadding(1800, 1960, width, gap))
    }
}
