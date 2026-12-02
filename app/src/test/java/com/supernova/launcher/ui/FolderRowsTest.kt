package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderRowsTest {

    // No limit (0): as many rows as it needs and the room fits, as it always did.
    @Test
    fun noLimitLeavesItToTheRoom() {
        assertEquals(4, FolderPopup.visibleRowsFor(rowsNeeded = 4, fitInRoom = 9, rowsLimit = 0))
        assertEquals(3, FolderPopup.visibleRowsFor(rowsNeeded = 8, fitInRoom = 3, rowsLimit = 0))
    }

    // A limit caps a long folder, so it pages or scrolls past it.
    @Test
    fun aLimitCapsALongFolder() {
        assertEquals(2, FolderPopup.visibleRowsFor(rowsNeeded = 8, fitInRoom = 5, rowsLimit = 2))
    }

    // A limit never makes a folder taller than it is or than the room.
    @Test
    fun aLimitNeverAddsRows() {
        assertEquals(2, FolderPopup.visibleRowsFor(rowsNeeded = 2, fitInRoom = 5, rowsLimit = 6))
        assertEquals(3, FolderPopup.visibleRowsFor(rowsNeeded = 8, fitInRoom = 3, rowsLimit = 6))
    }

    // Always at least one row, whatever it is asked.
    @Test
    fun atLeastOneRow() {
        assertEquals(1, FolderPopup.visibleRowsFor(rowsNeeded = 0, fitInRoom = 0, rowsLimit = 0))
    }
}
