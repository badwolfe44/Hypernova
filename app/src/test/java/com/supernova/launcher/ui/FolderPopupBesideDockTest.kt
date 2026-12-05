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

    // Full screen: the column and a gap on its own side, nothing on the other.
    @Test
    fun aFullScreenCardIsPaddedOnTheColumnsSide() {
        assertEquals(220 to 0, FolderPopup.sidePadding(40, 200, width, gap))
        assertEquals(0 to 220, FolderPopup.sidePadding(1800, 1960, width, gap))
    }
}
