package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.gesture.DrawerOpening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// A dock of one or two icons: the setting takes it, and the dock's own
// arithmetic holds at that size.
class SmallDockTest {

    private fun docked(rank: Int) =
        LauncherItem(id = "d$rank", itemType = ItemType.APP, container = ContainerType.DOCK, rank = rank)

    @Test
    fun oneAndTwoSlotsAreKept() {
        assertEquals(1, Pref.DOCK_COUNT_MIN)
        assertEquals(1, Pref.dockCount.clamped(1))
        assertEquals(2, Pref.dockCount.clamped(2))
        // Below one is still no dock size.
        assertEquals(1, Pref.dockCount.clamped(0))
    }

    @Test
    fun aOneSlotSideDockIsTheWholeColumn() {
        assertEquals(listOf(0), SideDock.ranksTopDown(0, 1))
        // Its second page is rank 1, page * dockCount + slot.
        assertEquals(listOf(1), SideDock.ranksTopDown(1, 1))
        assertEquals(listOf(5, 4), SideDock.ranksTopDown(4, 2))
        assertEquals(950, SideDock.slotLength(950, 1))
        assertEquals(475, SideDock.slotLength(950, 2))
    }

    // An app opened from the drawer to the dock: the one slot, or the left
    // of the two, and nothing once they are taken.
    @Test
    fun theDrawerFindsTheFreeSlotOfASmallDock() {
        assertEquals(0, DrawerOpening.freeDockRank(emptyList(), 1))
        assertNull(DrawerOpening.freeDockRank(listOf(docked(0)), 1))
        assertEquals(0, DrawerOpening.freeDockRank(emptyList(), 2))
        assertEquals(1, DrawerOpening.freeDockRank(listOf(docked(0)), 2))
        assertNull(DrawerOpening.freeDockRank(listOf(docked(0), docked(1)), 2))
    }

    // A slot as wide as the screen does not make the whole of it a folder
    // drop: the zone stops at four icon boxes' worth of slot.
    @Test
    fun aWideSlotsMergeZoneStaysNearItsIcon() {
        assertEquals(132f, dockMergeZone(1080, 110f, 0.3f), 0.01f)
        assertEquals(132f, dockMergeZone(540, 110f, 0.3f), 0.01f)
    }

    // A dock of three or more slots keeps the zone it had.
    @Test
    fun anOrdinarySlotsMergeZoneIsUnchanged() {
        assertEquals(64.8f, dockMergeZone(216, 110f, 0.3f), 0.01f)
        assertEquals(108f, dockMergeZone(360, 110f, 0.3f), 0.01f)
        assertEquals(64.8f, dockMergeZone(216, 0f, 0.3f), 0.01f)
    }

    // Pages still turn with one slot a page.
    @Test
    fun pagesOfOneSlotStillTurn() {
        assertEquals(1, DockPages.step(0, 2, toRight = true, wrap = false))
    }
}
